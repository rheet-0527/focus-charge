package com.myhome.focuscharge.update

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 更新清单抓取抽象（JVM 单测用假实现或本地 HttpServer 注入）。 */
fun interface UpdateFetcher {
    /** 阻塞抓取并返回正文；HTTP 非 2xx 抛 [UpdateHttpException]。 */
    fun fetch(url: String): String
}

/** 更新服务器返回非 2xx 状态码。 */
class UpdateHttpException(val code: Int) : IOException("HTTP $code")

/**
 * 零依赖 HTTP 客户端：HttpURLConnection，跟随 GitHub Releases 的 302 重定向（https 同协议跨域可跟）。
 * 超时保守（连接 8s / 读取 12s）：网络差时宁可本次静默失败，也不拖住后台线程。
 */
class HttpUpdateFetcher(
    private val userAgent: String,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 12_000,
) : UpdateFetcher {

    override fun fetch(url: String): String {
        val conn = URL(url).openConnection() as? HttpURLConnection
            ?: throw IOException("不支持的更新地址")
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("Cache-Control", "no-cache")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw UpdateHttpException(code)
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
