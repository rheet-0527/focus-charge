package com.myhome.focuscharge.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 安装包下载抽象；`onProgress` 里抛异常即中止下载（取消用）。 */
fun interface UpdateDownloader {
    /** 阻塞把 url 下载到 dest（先写独立临时文件再改名，不会留下半个 dest）；progress 为累计字节与总字节。 */
    fun download(url: String, dest: File, onProgress: (done: Long, total: Long) -> Unit)
}

/** 零依赖 HTTP 下载：流式写盘、不缓存重定向；失败不抛残留文件（由调用方兜底清理）。 */
class HttpUpdateDownloader(
    private val userAgent: String,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 20_000,
) : UpdateDownloader {

    override fun download(url: String, dest: File, onProgress: (Long, Long) -> Unit) {
        val conn = URL(url).openConnection() as? HttpURLConnection
            ?: throw IOException("不支持的下载地址")
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/octet-stream")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw UpdateHttpException(code)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: 0L
            val dir = dest.parentFile ?: throw IOException("下载目录为空")
            if (!dir.exists() && !dir.mkdirs()) throw IOException("无法创建下载目录")
            // 每次下载用独立临时文件：旧任务被取消后尚未退出时，也不会和新任务抢同一个 .tmp
            val tmp = File.createTempFile("update-", ".part", dir)
            try {
                var done = 0L
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n == 0) continue
                            output.write(buf, 0, n)
                            done += n
                            onProgress(done, if (total > 0) total else done)
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) throw IOException("保存安装包失败")
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        } finally {
            conn.disconnect()
        }
    }
}
