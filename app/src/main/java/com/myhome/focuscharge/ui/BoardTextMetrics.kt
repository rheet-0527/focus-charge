package com.myhome.focuscharge.ui

import kotlin.math.ceil
import kotlin.math.min

/** 棋盘卡片字号计算：纯函数。数字保持原字号，文字按字符数与格子尺寸自适应，避免长条目被裁。 */
object BoardTextMetrics {
    fun fontSizeSp(text: String, cellDp: Int): Float {
        if (text.isEmpty()) return 22f
        if (text.all { it.isDigit() }) return 22f
        val length = text.length
        val lines = when {
            length <= 4 -> 1
            length <= 8 -> 2
            else -> 3
        }
        val charsPerLine = ceil(length.toDouble() / lines).toInt().coerceAtLeast(1)
        val base = when {
            length <= 2 -> 20f
            length <= 4 -> 18f
            length <= 8 -> 14f
            else -> 12f
        }
        val cell = cellDp.coerceAtLeast(1).toFloat()
        val scale = (cell / 96f).coerceIn(0.8f, 1.15f)
        val byWidth = (cell * 0.88f) / charsPerLine
        val byHeight = (cell * 0.78f) / (lines * 1.2f)
        return min(base * scale, min(byWidth, byHeight)).coerceAtLeast(9f)
    }
}
