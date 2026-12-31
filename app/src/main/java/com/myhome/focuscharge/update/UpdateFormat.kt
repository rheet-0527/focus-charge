package com.myhome.focuscharge.update

import java.util.Locale

/** 更新相关展示格式化（纯函数，单测覆盖）。 */
object UpdateFormat {
    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        return String.format(Locale.US, "%.1f MB", kb / 1024.0)
    }

    fun percent(done: Long, total: Long): Int {
        if (total <= 0) return 0
        return ((done.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }
}
