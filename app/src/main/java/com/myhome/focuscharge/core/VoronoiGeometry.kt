package com.myhome.focuscharge.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * P18：等面积六边形蜂窝拼圆棋盘。把 N 个数字块排成「正六边形晶格」的紧凑圆润簇：
 * 在若干晶格原点偏移与旋转角中挑出轮廓最圆的 N 格，再整体等比缩放进圆形画布，
 * 块间留统一细缝，最后按种子做整体旋转。
 *
 * 与 P14 的泊松盘随机 Voronoi 相比：
 * - 每一块都是**全等的正六边形**（面积比 1.00，内切圆半径完全相同），不存在碎边小块、
 *   细长条或尖角块，边缘块和中心块一样大、一样好点；
 * - 块间用统一的细缝（[GAP_RATIO] × 直径）分隔，缝隙落在 [VoronoiHitTest] 的最近形心
 *   兜底范围内，不会误触相邻块；
 * - 确定性几何：相同 n / diameter / seed 得到完全相同的拼圆。纯 Kotlin，JVM 可单测。
 */
data class VoronoiCell(
    val index: Int,
    val centroid: Pair<Float, Float>,
    val polygon: List<Pair<Float, Float>>,
)

/** 圆内蜂窝分割的结果：每块多边形坐标相对圆形包围盒左上角，单位 dp。 */
data class VoronoiBoard(
    val cells: List<VoronoiCell>,
    val diameter: Float,
)

object VoronoiGeometry {

    private const val HEX_SIDES = 6
    private const val CIRCLE_SIDES = 72
    private const val RAYS = 36
    /** 蜂窝簇占圆直径的比例，留出均匀外边距。 */
    private const val CLUSTER_FILL = 0.97f
    /** 统一细缝占圆直径的比例。 */
    private const val GAP_RATIO = 0.008f
    private val SQRT3: Float = sqrt(3f)

    /**
     * 在直径 diameter 的圆内生成 n 个等面积蜂窝块。
     * @param seed 确定性种子；控制蜂窝整体旋转角，不影响均匀性。
     * @param gridStep 兼容旧调用签名；等面积晶格不再需要网格采样。
     */
    @Suppress("UNUSED_PARAMETER")
    fun partition(n: Int, diameter: Float, seed: Int = 42, gridStep: Float? = null): VoronoiBoard {
        require(n >= 1) { "块数必须为正" }
        require(diameter > 0f) { "直径必须为正" }
        val r = diameter / 2f
        val cx = r
        val cy = r

        // 单块退化为完整圆，保持历史契约
        if (n == 1) {
            val pts = (0 until CIRCLE_SIDES).map { k ->
                val a = 2f * PI.toFloat() * k / CIRCLE_SIDES
                (cx + r * cos(a)) to (cy + r * sin(a))
            }
            return VoronoiBoard(listOf(VoronoiCell(0, cx to cy, pts)), diameter)
        }

        // 1) 挑出轮廓最圆润的 n 个晶格中心（等面积全等六边形）
        val centers = bestHexPatch(n, seed)
        val rawPolys = centers.map { (x, y) -> hexVertices(x, y) }

        // 2) 以蜂窝簇外接矩形中心为基准居中
        val xs = rawPolys.flatMap { poly -> poly.map { it.first } }
        val ys = rawPolys.flatMap { poly -> poly.map { it.second } }
        val ox = (xs.min() + xs.max()) / 2f
        val oy = (ys.min() + ys.max()) / 2f
        val normCenters = centers.map { (x, y) -> (x - ox) to (y - oy) }
        val normPolys = rawPolys.map { poly -> poly.map { (x, y) -> (x - ox) to (y - oy) } }
        val maxR = normPolys.maxOf { poly ->
            poly.maxOf { (x, y) -> hypot(x.toDouble(), y.toDouble()) }
        }.toFloat()
        val scale = (r * CLUSTER_FILL) / maxR

        // 3) 统一内缩形成细缝：归一化正六边形内切半径 = 0.5，缩放后 = 0.5 * scale
        val inradius = 0.5f * scale
        val gap = diameter * GAP_RATIO
        val inset = (1f - gap / (2f * inradius)).coerceIn(0.6f, 1f)
        val cells = normCenters.indices.map { i ->
            val (mx, my) = normCenters[i]
            val pts = normPolys[i].map { (x, y) ->
                (cx + (mx + (x - mx) * inset) * scale) to (cy + (my + (y - my) * inset) * scale)
            }
            VoronoiCell(i, (cx + mx * scale) to (cy + my * scale), pts)
        }
        return VoronoiBoard(cells, diameter)
    }

    /** 平顶正六边形顶点（外接圆半径 = 1 / √3，保证相邻六边形恰好共边）。 */
    private fun hexVertices(cx: Float, cy: Float): List<Pair<Float, Float>> {
        val a = 1f / SQRT3
        return (0 until HEX_SIDES).map { k ->
            val angle = PI.toFloat() * k / 3f
            (cx + a * cos(angle)) to (cy + a * sin(angle))
        }
    }

    /** 枚举晶格原点偏移与旋转，挑出「圆形覆盖率」最高的紧凑簇；种子决定最终整体旋转角。 */
    private fun bestHexPatch(n: Int, seed: Int): List<Pair<Float, Float>> {
        val offsets = floatArrayOf(0f, 0.25f, 0.5f)
        var best = emptyList<Pair<Float, Float>>()
        var bestScore = -1f
        for (ox in offsets) for (oy in offsets) for (ri in 0 until 6) {
            val rot = ri * PI.toFloat() / 18f
            val candidate = nearestLattice(n, ox, oy, rot)
            val score = circularity(candidate)
            if (score > bestScore) {
                bestScore = score
                best = candidate
            }
        }
        val seedRot = (((seed % 12) + 12) % 12) * (PI.toFloat() / 36f)
        val cosR = cos(seedRot)
        val sinR = sin(seedRot)
        return best.map { (x, y) -> (x * cosR - y * sinR) to (x * sinR + y * cosR) }
    }

    /** 取离晶格原点 (ox, oy) 最近的 n 个格心，并按给定角度旋转。 */
    private fun nearestLattice(n: Int, ox: Float, oy: Float, rot: Float): List<Pair<Float, Float>> {
        val k = n / 2 + 6
        val cosR = cos(rot)
        val sinR = sin(rot)
        val pts = ArrayList<Triple<Float, Float, Float>>(k * k * 4)
        for (q in -k..k) for (r in -k..k) {
            val lx = q + r * 0.5f - ox
            val ly = r * SQRT3 / 2f - oy
            val x = lx * cosR - ly * sinR
            val y = lx * sinR + ly * cosR
            pts.add(Triple(x, y, x * x + y * y))
        }
        return pts.sortedBy { it.third }.take(n).map { it.first to it.second }
    }

    /**
     * 圆形覆盖率评分：从簇心发出 36 条射线，统计每条射线被六边形覆盖的最远距离；
     * 最小覆盖率权重 2 倍（消除明显缺口），平均覆盖率权重 1 倍（整体饱满）。
     */
    private fun circularity(centers: List<Pair<Float, Float>>): Float {
        val polys = centers.map { (x, y) -> hexVertices(x, y) }
        val xs = polys.flatMap { it.map { p -> p.first } }
        val ys = polys.flatMap { it.map { p -> p.second } }
        val ox = (xs.min() + xs.max()) / 2f
        val oy = (ys.min() + ys.max()) / 2f
        val shifted = polys.map { poly -> poly.map { (x, y) -> (x - ox) to (y - oy) } }
        val shiftedCenters = centers.map { (x, y) -> (x - ox) to (y - oy) }
        val maxR = shifted.maxOf { poly -> poly.maxOf { (x, y) -> hypot(x.toDouble(), y.toDouble()) } }.toFloat()
        val scale = CLUSTER_FILL / maxR
        val gap = 2f * GAP_RATIO
        val inset = (1f - gap / scale).coerceIn(0.6f, 1f)
        val scaled = shifted.mapIndexed { i, poly ->
            val (mx, my) = shiftedCenters[i]
            poly.map { (x, y) ->
                ((mx + (x - mx) * inset) * scale) to ((my + (y - my) * inset) * scale)
            }
        }
        var minCov = Float.MAX_VALUE
        var sumCov = 0f
        for (k in 0 until RAYS) {
            val a = 2f * PI.toFloat() * k / RAYS
            val ux = cos(a)
            val uy = sin(a)
            var best = 0f
            for (poly in scaled) {
                for (i in poly.indices) {
                    val (x0, y0) = poly[i]
                    val (x1, y1) = poly[(i + 1) % poly.size]
                    val dx = x1 - x0
                    val dy = y1 - y0
                    val den = ux * (-dy) - uy * (-dx)
                    if (abs(den) < 1e-6f) continue
                    val t = (x0 * (-dy) - y0 * (-dx)) / den
                    val s = (ux * y0 - uy * x0) / den
                    if (t >= 0f && s in 0f..1f && t > best) best = t
                }
            }
            val cov = best / CLUSTER_FILL
            if (cov < minCov) minCov = cov
            sumCov += cov
        }
        return 2f * minCov + sumCov / RAYS
    }
}
