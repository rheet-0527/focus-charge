package com.myhome.focuscharge.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * P14：不规则多边形拼圆的棋盘分割。把 N 个数字块用「有机 Voronoi」分割成一个
 * 完整的圆形——每块大小不一、边缘弯曲、紧密无缝（贴合的碎纸片 / 马赛克感），
 * 数字放在每块的形心。纯 Kotlin，确定性（种子可复现），JVM 可单测。
 *
 * 点击判定不依赖几何（只认卡片 id + 中心坐标），因此这里的多边形只负责「画」。
 */

/** 一块分割区域：形心（放数字） + 多边形顶点（相对圆形包围盒左上角，dp）。 */
data class VoronoiCell(
    val index: Int,
    val centroid: Pair<Float, Float>,
    val polygon: List<Pair<Float, Float>>,
)

/** 圆内撒点 + 网格 Voronoi 分割的结果。 */
data class VoronoiBoard(
    val cells: List<VoronoiCell>,
    val diameter: Float,
)

object VoronoiGeometry {

    /**
     * 在直径 diameter 的圆内生成 n 个有机分割块。
     * @param seed 确定性种子；同一 seed 生成相同分割。
     * @param gridStep 采样网格步长（越小越精细、边界越平滑，但更慢）；默认按直径自适应。
     */
    fun partition(n: Int, diameter: Float, seed: Int = 42, gridStep: Float? = null): VoronoiBoard {
        require(n >= 1) { "块数必须为正" }
        require(diameter > 0f) { "直径必须为正" }
        val r = diameter / 2f
        val cx = r
        val cy = r

        // 1) 泊松盘采样（Bridson 算法）撒点：点之间最小间距 r，分布均匀、无簇拥，
        //    使 Voronoi 单元大小更均匀（避免中心大、边缘碎）。全部落在圆内。
        val rng = DeterministicRng(seed)
        val radius = (diameter / kotlin.math.sqrt(n.toFloat())) * 0.62f // 泊松盘最小间距
        val seeds = bridsonPoissonDisk(n, cx, cy, r, radius, rng)
        // 若采样未能填满 n 个（极端情况），用均匀圆内撒点补足
        while (seeds.size < n) {
            val ang = rng.nextFloat() * 2f * kotlin.math.PI.toFloat()
            val rad = r * kotlin.math.sqrt(rng.nextFloat())
            seeds.add((cx + rad * kotlin.math.cos(ang)) to (cy + rad * kotlin.math.sin(ang)))
        }
        // 只取前 n 个（泊松盘可能多采，也可能少，这里保证恰好 n）
        while (seeds.size > n) seeds.removeAt(seeds.size - 1)

        // 2) 网格采样：每个采样点（在圆内）归属最近种子
        val step = (gridStep ?: (diameter / 96f)).coerceAtLeast(diameter / 256f)
        val cols = (diameter / step).toInt().coerceIn(2, 192)
        val rows = cols
        val cellW = diameter / cols
        val cellH = diameter / rows
        // assign[r][c] = 种子下标
        val assign = Array(rows) { IntArray(cols) }
        // 采样点坐标
        for (gr in 0 until rows) {
            for (gc in 0 until cols) {
                val sx = gc * cellW + cellW / 2f
                val sy = gr * cellH + cellH / 2f
                // 圆外点标记 -1
                if (hypot((sx - cx).toDouble(), (sy - cy).toDouble()) > r) {
                    assign[gr][gc] = -1
                    continue
                }
                var best = 0
                var bd = Float.MAX_VALUE
                for (si in seeds.indices) {
                    val d = hypot((sx - seeds[si].first).toDouble(), (sy - seeds[si].second).toDouble()).toFloat()
                    if (d < bd) { bd = d; best = si }
                }
                assign[gr][gc] = best
            }
        }

        // 3) 聚合每块：形心 = 采样点均值；边界 = 属于该块、且与异类/圆外相邻的采样点的凸包
        val cells = (0 until n).map { si ->
            val pts = ArrayList<Pair<Float, Float>>()
            var sumX = 0f
            var sumY = 0f
            var cnt = 0
            for (gr in 0 until rows) for (gc in 0 until cols) {
                if (assign[gr][gc] == si) {
                    val sx = gc * cellW + cellW / 2f
                    val sy = gr * cellH + cellH / 2f
                    sumX += sx; sumY += sy; cnt++
                    // 边界点：四邻域有异类或圆外
                    val isBoundary = (gr == 0 || assign[gr - 1][gc] != si) ||
                        (gr == rows - 1 || assign[gr + 1][gc] != si) ||
                        (gc == 0 || assign[gr][gc - 1] != si) ||
                        (gc == cols - 1 || assign[gr][gc + 1] != si)
                    if (isBoundary) pts.add(sx to sy)
                }
            }
            val centroid = if (cnt > 0) (sumX / cnt) to (sumY / cnt) else seeds[si]
            VoronoiCell(si, centroid, hull(pts, centroid))
        }
        return VoronoiBoard(cells, diameter)
    }

    /**
     * Bridson 泊松盘采样：在圆心 (cx,cy)、半径 r 的圆内，采出间距 >= radius 的均匀点集。
     * 相比「随机撒点 + 排斥」，分布更均匀（蓝色噪声），Voronoi 单元大小更接近。
     */
    private fun bridsonPoissonDisk(
        target: Int,
        cx: Float,
        cy: Float,
        r: Float,
        radius: Float,
        rng: DeterministicRng,
    ): ArrayList<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        val cellSize = radius / kotlin.math.sqrt(2f)
        val gridW = kotlin.math.ceil(2f * r / cellSize).toInt().coerceAtLeast(1)
        val gridH = kotlin.math.ceil(2f * r / cellSize).toInt().coerceAtLeast(1)
        val grid = Array(gridW * gridH) { -1 }
        val active = ArrayList<Int>()

        fun inCircle(px: Float, py: Float): Boolean =
            hypot((px - cx).toDouble(), (py - cy).toDouble()) <= r

        fun farEnough(px: Float, py: Float): Boolean {
            val gx = ((px - (cx - r)) / cellSize).toInt().coerceIn(0, gridW - 1)
            val gy = ((py - (cy - r)) / cellSize).toInt().coerceIn(0, gridH - 1)
            for (dx in -2..2) for (dy in -2..2) {
                val nx = gx + dx
                val ny = gy + dy
                if (nx !in 0 until gridW || ny !in 0 until gridH) continue
                val idx = grid[ny * gridW + nx]
                if (idx >= 0) {
                    val s = out[idx]
                    if (hypot((s.first - px).toDouble(), (s.second - py).toDouble()) < radius) return false
                }
            }
            return true
        }

        // 第一个点：圆心附近随机
        var first = false
        var guard = 0
        while (!first && guard < 200) {
            guard++
            val ang = rng.nextFloat() * 2f * kotlin.math.PI.toFloat()
            val rr = r * 0.5f * rng.nextFloat()
            val px = cx + rr * kotlin.math.cos(ang)
            val py = cy + rr * kotlin.math.sin(ang)
            if (inCircle(px, py)) {
                out.add(px to py)
                val gx = ((px - (cx - r)) / cellSize).toInt().coerceIn(0, gridW - 1)
                val gy = ((py - (cy - r)) / cellSize).toInt().coerceIn(0, gridH - 1)
                grid[gy * gridW + gx] = 0
                active.add(0)
                first = true
            }
        }
        if (!first) {
            out.add(cx to cy)
            active.add(0)
        }

        var iter = 0
        while (active.isNotEmpty() && out.size < target && iter < target * 60) {
            iter++
            val ai = (rng.nextFloat() * active.size).toInt().coerceIn(0, active.size - 1)
            val base = out[active[ai]]
            var placed = false
            for (t in 0 until 30) {
                val ang = rng.nextFloat() * 2f * kotlin.math.PI.toFloat()
                val dist = radius * (1f + rng.nextFloat())
                val px = base.first + dist * kotlin.math.cos(ang)
                val py = base.second + dist * kotlin.math.sin(ang)
                if (inCircle(px, py) && farEnough(px, py)) {
                    out.add(px to py)
                    val gx = ((px - (cx - r)) / cellSize).toInt().coerceIn(0, gridW - 1)
                    val gy = ((py - (cy - r)) / cellSize).toInt().coerceIn(0, gridH - 1)
                    grid[gy * gridW + gx] = out.size - 1
                    active.add(out.size - 1)
                    placed = true
                    break
                }
            }
            if (!placed) active.removeAt(ai)
        }
        return out
    }

    /** 极角排序 + 简单多边形（保持边界点原有网格顺序已足够，这里用凸包兜底避免自交）。 */
    private fun hull(pts: List<Pair<Float, Float>>, center: Pair<Float, Float>): List<Pair<Float, Float>> {
        if (pts.size < 3) return pts
        // 按相对形心的极角排序，形成简单多边形（对凸的 Voronoi 单元足够）
        return pts.sortedBy { p ->
            kotlin.math.atan2((p.second - center.second).toDouble(), (p.first - center.first).toDouble())
        }
    }

    private class DeterministicRng(seed: Int) {
        private var state = (seed xor -1640531527).toLong()
        fun nextFloat(): Float {
            state = state * 6364136223846793005L + 1442695040888963407L
            return ((state ushr 33) and 0xFFFFFFFFL).toFloat() / 0x100000000L
        }
    }
}
