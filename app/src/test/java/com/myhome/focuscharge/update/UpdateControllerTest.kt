package com.myhome.focuscharge.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** P10：在线升级状态机（静默/手动检查、节流、跳过、下载校验、权限、取消、重试、缓存复用）。 */
class UpdateControllerTest {

    private lateinit var dir: File
    private lateinit var apkDir: File
    private lateinit var prefsFile: File
    private lateinit var scope: CoroutineScope

    private val payload = ByteArray(40_000) { (it % 251).toByte() }
    private val payloadSha = Sha256.toHex(MessageDigest.getInstance("SHA-256").digest(payload))

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("focus_update_test").toFile()
        apkDir = File(dir, "cache/update")
        prefsFile = File(dir, "update_state.json")
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        scope.cancel()
        dir.walkTopDown().sortedByDescending { it.absolutePath }.forEach { it.delete() }
    }

    // ------------------------------------------------------------ fakes

    private class FakeFetcher(var responder: () -> String) : UpdateFetcher {
        var calls = 0
        var lastUrl = ""
        override fun fetch(url: String): String {
            calls++
            lastUrl = url
            return responder()
        }
    }

    private class FakeDownloader(private val payload: ByteArray) : UpdateDownloader {
        var calls = 0
        var fail: (() -> Exception)? = null
        var served: ByteArray = payload
        var onBeforeProgress: (() -> Unit)? = null
        override fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
            calls++
            fail?.let { throw it() }
            onBeforeProgress?.invoke()
            val total = served.size.toLong()
            val half = served.size / 2
            onProgress(half.toLong(), total)
            dest.writeBytes(served)
            onProgress(total, total)
        }
    }

    private class FakeInstaller(var canInstallFlag: Boolean = true) : UpdateInstaller {
        var permissionOpens = 0
        var installs = mutableListOf<File>()
        var installResult = true
        override fun canInstall(): Boolean = canInstallFlag
        override fun openInstallPermissionSettings() {
            permissionOpens++
        }
        override fun install(apkFile: File): Boolean {
            installs += apkFile
            return installResult
        }
    }

    private fun manifestJson(
        code: Int = 3,
        name: String = "1.2.0",
        sha: String = payloadSha,
        size: Int = payload.size,
        notes: String = "测试更新",
    ): String = """
        {"version_code": $code, "version_name": "$name", "apk_url": "focus-charge-test.apk",
         "sha256": "$sha", "size_bytes": $size, "notes": "$notes"}
    """.trimIndent()

    private fun manifest(code: Int = 3, name: String = "1.2.0", sha: String = payloadSha): UpdateManifest =
        UpdateManifest(code, name, "focus-charge-test.apk", sha, payload.size.toLong(), "测试更新")

    private fun controller(
        fetcher: UpdateFetcher,
        downloader: UpdateDownloader = FakeDownloader(payload),
        installer: UpdateInstaller = FakeInstaller(),
        now: Long = BASE_NOW,
        manifestUrl: String? = MANIFEST_URL,
        sc: CoroutineScope = scope,
        io: CoroutineDispatcher = Dispatchers.Unconfined,
    ): UpdateController = UpdateController(
        currentVersionCode = 2,
        currentVersionName = "1.1.0",
        manifestUrl = manifestUrl,
        fetcher = fetcher,
        downloader = downloader,
        installer = installer,
        prefs = UpdatePrefs(prefsFile),
        apkDir = apkDir,
        scope = sc,
        nowMs = { now },
        ioDispatcher = io,
        minSilentIntervalMs = UpdateController.SILENT_INTERVAL_MS,
    )

    // ------------------------------------------------------------ 检查

    @Test
    fun `启动静默检查发现新版本并记录检查时间`() {
        val fetcher = FakeFetcher { manifestJson() }
        val c = controller(fetcher)
        c.checkOnLaunch()
        assertEquals(UpdateState.Available(manifest()), c.state.value)
        assertEquals("$MANIFEST_URL", fetcher.lastUrl)
        assertEquals(1, fetcher.calls)
        assertEquals(BASE_NOW, UpdatePrefs(prefsFile).load().lastCheckMs)
    }

    @Test
    fun `静默检查六小时内不重复请求`() {
        val fetcher = FakeFetcher { manifestJson() }
        controller(fetcher, now = BASE_NOW).checkOnLaunch()
        assertEquals(1, fetcher.calls)

        val later = controller(fetcher, now = BASE_NOW + 60 * 60 * 1000L)
        later.checkOnLaunch()
        assertEquals(1, fetcher.calls)
        assertEquals(UpdateState.Idle, later.state.value)

        // 超过 6 小时重新请求
        val after = controller(fetcher, now = BASE_NOW + 7 * 60 * 60 * 1000L)
        after.checkOnLaunch()
        assertEquals(2, fetcher.calls)
        assertEquals(UpdateState.Available(manifest()), after.state.value)
    }

    @Test
    fun `用户稍后后静默检查不再提示同一版本而手动检查仍提示`() {
        val fetcher = FakeFetcher { manifestJson() }
        val c = controller(fetcher, now = BASE_NOW)
        c.checkOnLaunch()
        assertEquals(UpdateState.Available(manifest()), c.state.value)
        c.dismiss()
        assertEquals(UpdateState.Idle, c.state.value)
        assertEquals(3, UpdatePrefs(prefsFile).load().skippedVersionCode)

        val later = controller(fetcher, now = BASE_NOW + 7 * 60 * 60 * 1000L)
        later.checkOnLaunch()
        assertEquals(2, fetcher.calls)
        assertEquals(UpdateState.Idle, later.state.value)

        later.checkManual()
        assertEquals(UpdateState.Available(manifest()), later.state.value)
    }

    @Test
    fun `没有新版本时静默不弹窗手动显示已是最新`() {
        val fetcher = FakeFetcher { manifestJson(code = 2, name = "1.1.0") }
        val c = controller(fetcher)
        c.checkOnLaunch()
        assertEquals(UpdateState.Idle, c.state.value)

        c.checkManual()
        assertEquals(UpdateState.UpToDate("1.1.0"), c.state.value)
        c.dismiss()
        assertEquals(UpdateState.Idle, c.state.value)
    }

    @Test
    fun `检查失败静默不打扰手动给出中文原因`() {
        val fetcher = FakeFetcher { throw UpdateHttpException(500) }
        val c = controller(fetcher)
        c.checkOnLaunch()
        assertEquals(UpdateState.Idle, c.state.value)
        assertEquals(0L, UpdatePrefs(prefsFile).load().lastCheckMs)

        c.checkManual()
        assertEquals(UpdateState.Failed("服务器返回 HTTP 500", null), c.state.value)
        // 失败后重试会重新检查
        fetcher.responder = { manifestJson() }
        c.retry()
        assertEquals(UpdateState.Available(manifest()), c.state.value)
        assertEquals(3, fetcher.calls)
    }

    @Test
    fun `畸形清单手动检查给出格式原因且不写检查时间`() {
        val c = controller(FakeFetcher { "{oops" })
        c.checkManual()
        val failed = c.state.value as UpdateState.Failed
        assertTrue(failed.message.isNotEmpty())
        assertNull(failed.manifest)
        assertEquals(0L, UpdatePrefs(prefsFile).load().lastCheckMs)
    }

    @Test
    fun `未配置更新地址时手动检查直接失败且不发请求`() {
        val fetcher = FakeFetcher { manifestJson() }
        val c = controller(fetcher, manifestUrl = "  ")
        c.checkManual()
        assertEquals(UpdateState.Failed("未配置更新地址", null), c.state.value)
        assertEquals(0, fetcher.calls)
        c.checkOnLaunch()
        assertEquals(0, fetcher.calls)
    }

    // ------------------------------------------------------------ 下载与安装

    @Test
    fun `下载校验通过后进入就绪并可调起安装`() {
        val downloader = FakeDownloader(payload)
        val installer = FakeInstaller()
        val c = controller(FakeFetcher { manifestJson() }, downloader, installer)
        c.checkOnLaunch()
        c.download()

        val ready = c.state.value as UpdateState.Ready
        assertEquals(3, ready.manifest.versionCode)
        assertFalse(ready.needsPermission)
        val apk = File(ready.apkPath)
        assertTrue(apk.isFile)
        assertEquals(payload.size, apk.length().toInt())
        assertEquals(payloadSha, Sha256.ofFile(apk))
        assertEquals(1, downloader.calls)

        c.install()
        assertEquals(listOf(apk), installer.installs)
        assertEquals(UpdateState.Ready(manifest(), apk.absolutePath, false), c.state.value)
    }

    @Test
    fun `下载过程中进度状态按节流推进到 100 百分比`() {
        val observed = mutableListOf<UpdateState>()
        lateinit var c: UpdateController
        val downloader = object : UpdateDownloader {
            override fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
                onProgress(10_000, 40_000)
                observed += c.state.value
                onProgress(20_000, 40_000)
                observed += c.state.value
                dest.writeBytes(payload)
                onProgress(40_000, 40_000)
                observed += c.state.value
            }
        }
        c = controller(FakeFetcher { manifestJson() }, downloader)
        c.checkOnLaunch()
        c.download()
        assertEquals(UpdateState.Downloading(manifest(), 10_000, 40_000), observed[0])
        assertEquals(UpdateState.Downloading(manifest(), 20_000, 40_000), observed[1])
        assertEquals(UpdateState.Downloading(manifest(), 40_000, 40_000), observed[2])
        assertEquals(25, UpdateFormat.percent(10_000, 40_000))
        assertEquals(UpdateState.Ready(manifest(), File(apkDir, "update-3.apk").absolutePath, false), c.state.value)
    }

    @Test
    fun `已下载且校验通过的文件直接复用不再发起下载`() {
        val downloader = FakeDownloader(payload)
        val first = controller(FakeFetcher { manifestJson() }, downloader)
        first.checkOnLaunch()
        first.download()
        assertEquals(1, downloader.calls)

        // 模拟下次冷启动：已过静默节流窗口，重新检查后命中本地缓存直接进入就绪
        val second = controller(FakeFetcher { manifestJson() }, downloader, now = BASE_NOW + 7 * 60 * 60 * 1000L)
        second.checkOnLaunch()
        second.download()
        val ready = second.state.value as UpdateState.Ready
        assertEquals(3, ready.manifest.versionCode)
        assertEquals(1, downloader.calls)
    }

    @Test
    fun `sha256 不一致进入失败并清理残留文件`() {
        val wrong = ByteArray(payload.size) { 7 }
        val downloader = FakeDownloader(payload).apply { served = wrong }
        val c = controller(FakeFetcher { manifestJson() }, downloader)
        c.checkOnLaunch()
        c.download()
        assertEquals(UpdateState.Failed("安装包校验失败（SHA-256 不一致）", manifest()), c.state.value)
        assertFalse(File(apkDir, "update-3.apk").exists())
    }

    @Test
    fun `大小不一致同样拦截`() {
        val downloader = FakeDownloader(payload).apply { served = ByteArray(100) }
        val c = controller(FakeFetcher { manifestJson() }, downloader)
        c.checkOnLaunch()
        c.download()
        assertEquals(UpdateState.Failed("安装包大小不符", manifest()), c.state.value)
        assertFalse(File(apkDir, "update-3.apk").exists())
    }

    @Test
    fun `下载 HTTP 错误给出原因且重试可成功`() {
        val downloader = FakeDownloader(payload).apply { fail = { UpdateHttpException(404) } }
        val c = controller(FakeFetcher { manifestJson() }, downloader)
        c.checkOnLaunch()
        c.download()
        assertEquals(UpdateState.Failed("下载失败：服务器返回 HTTP 404", manifest()), c.state.value)

        downloader.fail = null
        c.retry()
        assertTrue(c.state.value is UpdateState.Ready)
        assertEquals(2, downloader.calls)
    }

    @Test
    fun `未授权安装时先跳系统授权页返回后刷新为可安装`() {
        val installer = FakeInstaller(canInstallFlag = false)
        val c = controller(FakeFetcher { manifestJson() }, installer = installer)
        c.checkOnLaunch()
        c.download()
        val ready = c.state.value as UpdateState.Ready
        assertTrue(ready.needsPermission)
        assertTrue(installer.installs.isEmpty())

        c.install()
        assertEquals(1, installer.permissionOpens)
        assertTrue(installer.installs.isEmpty())
        assertEquals(ready.copy(needsPermission = true), c.state.value)

        // 用户从系统授权页返回
        installer.canInstallFlag = true
        c.onAppResume()
        val resumed = c.state.value as UpdateState.Ready
        assertFalse(resumed.needsPermission)
        c.install()
        assertEquals(listOf(File(ready.apkPath)), installer.installs)
    }

    @Test
    fun `系统安装器无法调起时给出失败`() {
        val installer = FakeInstaller().apply { installResult = false }
        val c = controller(FakeFetcher { manifestJson() }, installer = installer)
        c.checkOnLaunch()
        c.download()
        c.install()
        assertEquals(UpdateState.Failed("无法打开系统安装器", manifest()), c.state.value)
    }

    @Test
    fun `就绪后安装包被删除时拒绝安装并提示重新下载`() {
        val installer = FakeInstaller()
        val c = controller(FakeFetcher { manifestJson() }, installer = installer)
        c.checkOnLaunch()
        c.download()
        val ready = c.state.value as UpdateState.Ready
        File(ready.apkPath).delete()
        c.install()
        assertTrue(installer.installs.isEmpty())
        assertEquals(UpdateState.Failed("安装包已失效，请重新下载", manifest()), c.state.value)
    }

    @Test
    fun `下载中取消回到可更新状态且旧任务不再改写状态`() {
        val started = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val downloader = object : UpdateDownloader {
            override fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
                started.countDown()
                // 模拟阻塞读：取消时协程被 cancel，但阻塞调用要等下一次 onProgress 才感知
                gate.await(5, TimeUnit.SECONDS)
                onProgress(10_000, 40_000)
                dest.writeBytes(payload)
                onProgress(40_000, 40_000)
            }
        }
        val asyncScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val c = controller(
                FakeFetcher { manifestJson() },
                downloader,
                sc = asyncScope,
                io = Dispatchers.IO,
            )
            c.checkOnLaunch()
            waitUntil { c.state.value is UpdateState.Available }
            c.download()
            assertTrue("下载未开始", started.await(3, TimeUnit.SECONDS))
            waitUntil { c.state.value is UpdateState.Downloading }

            c.cancelDownload()
            assertEquals(UpdateState.Available(manifest()), c.state.value)
            gate.countDown()
            Thread.sleep(300)
            // 旧任务被代次与状态双重拦截，不得把状态改成 Ready/Failed
            assertEquals(UpdateState.Available(manifest()), c.state.value)
            assertFalse(File(apkDir, "update-3.apk").exists())
        } finally {
            asyncScope.cancel()
        }
    }

    @Test
    fun `下载中手动检查被忽略`() {
        val started = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val downloader = object : UpdateDownloader {
            override fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
                started.countDown()
                gate.await(5, TimeUnit.SECONDS)
                dest.writeBytes(payload)
                onProgress(payload.size.toLong(), payload.size.toLong())
            }
        }
        val fetcher = FakeFetcher { manifestJson() }
        val asyncScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val c = controller(fetcher, downloader, sc = asyncScope, io = Dispatchers.IO)
            c.checkOnLaunch()
            waitUntil { c.state.value is UpdateState.Available }
            c.download()
            assertTrue(started.await(3, TimeUnit.SECONDS))
            val callsBefore = fetcher.calls
            c.checkManual()
            assertEquals(callsBefore, fetcher.calls)
            gate.countDown()
            waitUntil { c.state.value is UpdateState.Ready }
        } finally {
            asyncScope.cancel()
        }
    }

    private fun waitUntil(timeoutMs: Long = 3_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(5)
        }
        throw AssertionError("等待状态超时")
    }

    companion object {
        private const val BASE_NOW = 2_000_000_000_000L
        private const val MANIFEST_URL = "https://example.test/releases/latest/download/version.json"
    }
}
