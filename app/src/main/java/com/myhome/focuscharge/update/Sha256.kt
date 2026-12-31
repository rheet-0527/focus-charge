package com.myhome.focuscharge.update

import java.io.File
import java.security.MessageDigest

/** 安装包完整性校验：下载完成后必须与清单里的 sha256 完全一致才会交给系统安装器。 */
object Sha256 {
    private val HEX = "0123456789abcdef".toCharArray()

    fun ofFile(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) digest.update(buf, 0, n)
            }
        }
        return toHex(digest.digest())
    }

    fun matches(file: File, expectedHex: String): Boolean {
        if (!file.isFile) return false
        return runCatching { ofFile(file).equals(expectedHex.trim(), ignoreCase = true) }.getOrDefault(false)
    }

    fun toHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(out)
    }
}
