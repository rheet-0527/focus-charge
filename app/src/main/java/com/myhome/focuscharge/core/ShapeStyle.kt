package com.myhome.focuscharge.core

/**
 * P13：可交互元素的形状风格。棋盘数字格、选项芯片、关卡卡不再固定为正方形，
 * 而是按「主题绑定」或「轮换」切换为圆形 / 六边形 / 五瓣花 / 卵石 / 有机圆角（方）等真实轮廓。
 *
 * 注意：形状只作用于视觉外轮廓（Surface.shape），点击热区仍由外接正方形（Modifier.size）
 * 控制，保证公平与易点，不改变任何布局、文案、判定与颜色语义。
 */
enum class ShapeStyle(val label: String) {
    /** 有机圆角矩形（历史默认，带手作毛边）。 */
    SQUARE("有机圆角"),

    /** 正圆。 */
    CIRCLE("圆形"),

    /** 圆角正六边形（顶点朝上）。 */
    HEX("六边形"),

    /** 五瓣梅花。 */
    BLOSSOM("花瓣"),

    /** 不规则卵石。 */
    PEBBLE("卵石");

    companion object {
        private val ALL = values()

        val count: Int get() = ALL.size

        /** 按序号循环取风格：负数也安全（回绕到最后一档）。 */
        fun forIndex(index: Int): ShapeStyle {
            val n = ALL.size
            return ALL[((index % n) + n) % n]
        }

        /**
         * 主题 → 默认形状风格。切主题即换形状，融入现有主题系统：
         * 圆/几何冷色系用 CIRCLE/HEX/BLOSSOM，纸墨暖色系用 PEBBLE/SQUARE。
         * 暖陶默认也换成卵石，未知主题回退到 SQUARE（有机圆角）。
         */
        fun bind(themeId: String): ShapeStyle = when (themeId) {
            "default_dark" -> CIRCLE
            "default_light" -> CIRCLE
            "lab" -> HEX
            "tech" -> BLOSSOM
            "forest" -> HEX
            "warm_terracotta" -> PEBBLE
            "ink" -> PEBBLE
            "history" -> PEBBLE
            else -> SQUARE
        }
    }
}
