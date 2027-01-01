package com.myhome.focuscharge.core

/**
 * P13：棋盘整体排布风格。数字格不再永远排成规整方阵，而是按主题/关卡拼成
 * 圆环、蜂巢、花瓣等整体造型；每张卡仍是正方形热区（size 不变），只有中心锚点
 * 从「对齐行列」改为「按造型计算的坐标」，因此点击判定与公平性不受影响。
 */
enum class BoardLayoutStyle(val label: String) {
    /** 规整方阵（历史默认，行列对齐）。 */
    GRID("方阵"),

    /** 数字围成一圈。 */
    RING("圆环"),

    /** 蜂窝六边形错落排布。 */
    HONEYCOMB("蜂巢"),

    /** 五瓣花朵环绕。 */
    PETAL("花瓣"),

    /** 等面积正六边形蜂窝紧密拼成整圆（每块大小一致、无碎边、易点击）。 */
    VORONOI("拼圆");

    companion object {
        private val ALL = values()

        val count: Int get() = ALL.size

        /** 按序号循环取风格：负数也安全（回绕到最后一档）。 */
        fun forIndex(index: Int): BoardLayoutStyle {
            val n = ALL.size
            return ALL[((index % n) + n) % n]
        }

        /**
         * 主题 → 默认棋盘排布风格，切主题即换棋盘造型：
         * 冷色科技/实验室用蜂窝或圆环，纸墨暖色用花瓣，默认暖陶与护眼主题用拼圆，
         * 森林用蜂巢；未知主题回退到 GRID，保持历史观感。
         */
        fun bind(themeId: String): BoardLayoutStyle = when (themeId) {
            "default_dark" -> VORONOI
            "default_light" -> VORONOI
            "lab" -> HONEYCOMB
            "tech" -> HONEYCOMB
            "ink" -> PETAL
            "history" -> PETAL
            "warm_terracotta" -> VORONOI
            "forest" -> HONEYCOMB
            else -> GRID
        }
    }
}
