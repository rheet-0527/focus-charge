package com.myhome.focuscharge.ui

import com.myhome.focuscharge.core.BoardLayoutStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * P13：棋盘锚点几何。给定格数 N、格子边长 cell、间距 gap、风格，返回每格中心
 * 的相对坐标（相对棋盘左上角，dp）。顺序与 board 列表索引一致（第 i 张卡 → anchors[i]）。
 *
 * 所有坐标确定性强，可 JVM 单测；只提供「位置」，不参与点击判定。
 */
object BoardAnchors {

    /** 按风格算锚点；GRID 走方阵，其余为造型锚点。返回 (锚点列表, 棋盘宽, 棋盘高)。 */
    fun compute(
        style: BoardLayoutStyle,
        rows: Int,
        cols: Int,
        cell: Float,
        gap: Float,
    ): Triple<List<Pair<Float, Float>>, Float, Float> {
        val n = rows * cols
        return when (style) {
            BoardLayoutStyle.GRID -> grid(rows, cols, cell, gap)
            BoardLayoutStyle.RING -> ring(n, cell, gap)
            BoardLayoutStyle.HONEYCOMB -> honeycomb(rows, cols, cell, gap)
            BoardLayoutStyle.PETAL -> petal(n, cell, gap)
            // 拼圆由 VoronoiBoardGrid 单独渲染，此处回退方阵（不会被走到）
            BoardLayoutStyle.VORONOI -> grid(rows, cols, cell, gap)
        }
    }

    /** 方阵：第 r 行第 c 列，中心 = (c*(cell+gap)+cell/2, r*(cell+gap)+cell/2)。 */
    private fun grid(rows: Int, cols: Int, cell: Float, gap: Float): Triple<List<Pair<Float, Float>>, Float, Float> {
        val anchors = ArrayList<Pair<Float, Float>>(rows * cols)
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = c * (cell + gap) + cell / 2f
            val y = r * (cell + gap) + cell / 2f
            anchors.add(x to y)
        }
        val w = cols * cell + (cols - 1) * gap
        val h = rows * cell + (rows - 1) * gap
        return Triple(anchors, w, h)
    }

    /** 圆环：N 个格均匀分布在圆周上，第 i 个角度从正上方起顺时针。 */
    private fun ring(n: Int, cell: Float, gap: Float): Triple<List<Pair<Float, Float>>, Float, Float> {
        // 圆周半径要保证相邻格中心距离 >= cell + gap（不重叠）
        val chord = cell + gap
        val radius = (chord / (2 * sin(PI / n))).toFloat()
        val cx = radius + cell / 2f
        val cy = radius + cell / 2f
        val anchors = (0 until n).map { i ->
            val a = -PI / 2 + 2 * PI * i / n
            (cx + radius * cos(a)).toFloat() to (cy + radius * sin(a)).toFloat()
        }
        val w = radius * 2 + cell
        val h = radius * 2 + cell
        return Triple(anchors, w, h)
    }

    /** 蜂巢：奇数行偏移半格，形成六边形错落；用紧凑水平间距。 */
    private fun honeycomb(rows: Int, cols: Int, cell: Float, gap: Float): Triple<List<Pair<Float, Float>>, Float, Float> {
        val hStep = cell * 0.82f + gap
        val anchors = ArrayList<Pair<Float, Float>>(rows * cols)
        for (r in 0 until rows) for (c in 0 until cols) {
            val offset = if (r % 2 == 1) (cell + gap) / 2f else 0f
            val x = offset + c * (cell + gap) + cell / 2f
            val y = r * hStep + cell / 2f
            anchors.add(x to y)
        }
        val w = cols * (cell + gap) + (cell + gap) / 2f
        val h = rows * hStep + cell
        return Triple(anchors, w, h)
    }

    /** 花瓣：中心一格外加 k 片花瓣（每片 2 格），共 N 格；N 需适配（不足时其余排回方阵）。 */
    private fun petal(n: Int, cell: Float, gap: Float): Triple<List<Pair<Float, Float>>, Float, Float> {
        // 花瓣数：优先 5 瓣，格数不足则减少
        val petals = when {
            n >= 11 -> 5
            n >= 9 -> 4
            n >= 7 -> 3
            else -> 0
        }
        if (petals == 0) {
            // 太少格无法成花，退化为圆环
            return ring(n, cell, gap)
        }
        val centerCount = 1
        val perPetal = (n - centerCount) / petals
        // 简单起见：中心 1 格 + 每瓣 perPetal 格沿半径方向排布
        val anchors = ArrayList<Pair<Float, Float>>(n)
        val outer = cell + gap
        // 中心
        val cx = cell * (petals + 1) + gap * petals + cell / 2f
        val cy = cell * (petals + 1) + gap * petals + cell / 2f
        anchors.add(cx to cy)
        var idx = 1
        for (p in 0 until petals) {
            val a = -PI / 2 + 2 * PI * p / petals
            for (k in 1..perPetal) {
                val r = outer * k
                val x = cx + r * cos(a).toFloat()
                val y = cy + r * sin(a).toFloat()
                anchors.add(x to y)
                idx++
            }
        }
        // 剩余格（若 n 不能被整除）补在中心附近方阵式
        while (idx < n) {
            anchors.add(cx + (idx - 1) * outer to cy + (idx - 1) * outer)
            idx++
        }
        val span = (petals + 1) * outer + cell
        return Triple(anchors, span, span)
    }
}
