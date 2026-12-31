package com.myhome.focuscharge.update

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * P10：真实 HTTP 请求路径（抓取 / 302 重定向 / 错误码 / 流式下载 / sha256）。
 * 被测的是生产用的 HttpURLConnection 实现；测试侧用 ServerSocket 起最小 HTTP 服务，
 * 不依赖 com.sun.net.httpserver（Android 单测的 JDK 模块里不含它）。
 */
class HttpUpdateTest {

    private lateinit var server: MiniHttpServer
    private lateinit var base: String
    private lateinit var dir: File
    private val payload = ByteArray(70_000) { (it * 7 % 251).toByte() }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("focus_http_test").toFile()
        server = MiniHttpServer()
        val manifest = """{"version_code":3,"version_name":"1.2.0","apk_url":"app.apk","sha256":"${"b".repeat(64)}","size_bytes":${payload.size},"notes":"ok"}"""
        server.routes = mapOf(
            "/version.json" to Route(200, manifest.toByteArray(Charsets.UTF_8), mapOf("Content-Type" to "application/json; charset=utf-8")),
            "/redirect" to Route(302, ByteArray(0), mapOf("Location" to "/version.json")),
            "/app.apk" to Route(200, payload, mapOf("Content-Type" to "application/octet-stream")),
            "/error" to Route(500, ByteArray(0)),
        )
        base = "http://127.0.0.1:${server.port}"
    }

    @After
    fun tearDown() {
        server.close()
        dir.walkTopDown().sortedByDescending { it.absolutePath }.forEach { it.delete() }
    }

    @Test
    fun `抓取清单支持 200 与 302 重定向`() {
        val fetcher = HttpUpdateFetcher(userAgent = "FocusChargeTest/1.0")
        val direct = fetcher.fetch("$base/version.json")
        assertEquals(3, UpdateManifestParser.parse(direct).versionCode)
        val redirected = fetcher.fetch("$base/redirect")
        assertEquals(3, UpdateManifestParser.parse(redirected).versionCode)
    }

    @Test
    fun `非 2xx 抛 UpdateHttpException`() {
        val fetcher = HttpUpdateFetcher(userAgent = "FocusChargeTest/1.0")
        try {
            fetcher.fetch("$base/error")
            error("应当抛出 HTTP 异常")
        } catch (e: UpdateHttpException) {
            assertEquals(500, e.code)
        }
        try {
            fetcher.fetch("$base/missing")
            error("应当抛出 HTTP 异常")
        } catch (e: UpdateHttpException) {
            assertEquals(404, e.code)
        }
    }

    @Test
    fun `流式下载写盘并通过 sha256 校验`() {
        val downloader = HttpUpdateDownloader(userAgent = "FocusChargeTest/1.0")
        val dest = File(dir, "update/app.apk")
        var lastDone = 0L
        var lastTotal = 0L
        var progressCalls = 0
        downloader.download("$base/app.apk", dest) { done, total ->
            progressCalls++
            lastDone = done
            lastTotal = total
        }
        assertEquals(payload.size.toLong(), dest.length())
        assertTrue(dest.readBytes().contentEquals(payload))
        assertEquals(payload.size.toLong(), lastDone)
        assertEquals(payload.size.toLong(), lastTotal)
        assertTrue("应分块汇报进度", progressCalls >= 2)
        val expected = Sha256.ofFile(dest)
        assertTrue(Sha256.matches(dest, expected))
        assertTrue(Sha256.matches(dest, expected.uppercase()))
        assertFalse(Sha256.matches(dest, "0".repeat(64)))
        // 不残留临时 .part 文件
        assertEquals(listOf("app.apk"), dest.parentFile?.list()?.toList())
    }

    @Test
    fun `下载错误码抛 UpdateHttpException 且不留下半截文件`() {
        val downloader = HttpUpdateDownloader(userAgent = "FocusChargeTest/1.0")
        val dest = File(dir, "update/bad.apk")
        try {
            downloader.download("$base/error", dest) { _, _ -> }
            error("应当抛出 HTTP 异常")
        } catch (e: UpdateHttpException) {
            assertEquals(500, e.code)
        }
        assertFalse(dest.exists())
        assertEquals(emptyList<String>(), dest.parentFile?.list()?.toList() ?: emptyList<String>())
    }

    @Test
    fun `进度回调抛异常会中止下载并清理临时文件`() {
        val downloader = HttpUpdateDownloader(userAgent = "FocusChargeTest/1.0")
        val dest = File(dir, "update/cancel.apk")
        try {
            downloader.download("$base/app.apk", dest) { _, _ -> throw IllegalStateException("取消") }
            error("应当中止下载")
        } catch (e: IllegalStateException) {
            assertEquals("取消", e.message)
        }
        assertFalse(dest.exists())
        assertEquals(emptyList<String>(), dest.parentFile?.list()?.toList() ?: emptyList<String>())
    }

    @Test
    fun `sha256 对已知向量正确`() {
        val f = File(dir, "abc.txt")
        f.writeText("abc", Charsets.UTF_8)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Sha256.ofFile(f))
        assertFalse(Sha256.matches(f, "0".repeat(64)))
        assertFalse(Sha256.matches(File(dir, "missing.txt"), "0".repeat(64)))
    }

    private data class Route(
        val status: Int,
        val body: ByteArray,
        val headers: Map<String, String> = emptyMap(),
    )

    /** 最小 HTTP/1.1 测试服务：每个连接读请求行 → 回固定路由 → 关闭。 */
    private class MiniHttpServer : Closeable {
        private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = server.localPort

        @Volatile
        var routes: Map<String, Route> = emptyMap()

        init {
            thread(isDaemon = true, name = "mini-http-accept") {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true, name = "mini-http-conn") { runCatching { handle(socket) } }
                }
            }
        }

        private fun handle(socket: Socket) {
            socket.use { s ->
                val reader = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val requestLine = reader.readLine() ?: return
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val path = requestLine.split(" ").getOrNull(1)?.substringBefore('?') ?: "/"
                val route = routes[path] ?: Route(404, "not found".toByteArray(Charsets.UTF_8))
                val head = buildString {
                    append("HTTP/1.1 ${route.status} ${reason(route.status)}\r\n")
                    route.headers.forEach { (k, v) -> append("$k: $v\r\n") }
                    append("Content-Length: ${if (route.status == 302) 0 else route.body.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                val out = s.getOutputStream()
                out.write(head.toByteArray(Charsets.ISO_8859_1))
                if (route.status != 302) out.write(route.body)
                out.flush()
            }
        }

        private fun reason(status: Int): String = when (status) {
            200 -> "OK"
            302 -> "Found"
            404 -> "Not Found"
            else -> "Error"
        }

        override fun close() {
            runCatching { server.close() }
        }
    }
}
