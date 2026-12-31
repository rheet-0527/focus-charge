package com.myhome.focuscharge.core

/**
 * P12：休息提醒的造型。每次弹窗按触发序号轮换（圆形 → 花瓣 → 六边形 → 卵石），
 * 不再固定为同一张方形卡片；纯 Kotlin 枚举，JVM 单测可验证轮换顺序。
 */
enum class RestReminderStyle(val label: String) {
    CIRCLE("圆形"),
    BLOSSOM("花瓣"),
    HEX("六边形"),
    PEBBLE("卵石");

    companion object {
        private val ALL = values()

        val count: Int get() = ALL.size

        /** 按触发序号循环取造型：负数也安全（回绕到最后一档）。 */
        fun forIndex(index: Int): RestReminderStyle {
            val n = ALL.size
            return ALL[((index % n) + n) % n]
        }
    }
}
