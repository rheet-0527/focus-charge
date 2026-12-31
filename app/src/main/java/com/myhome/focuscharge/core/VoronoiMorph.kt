package com.myhome.focuscharge.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * P15：方阵 → 拼圆的过渡几何（纯 Kotlin，确定性，JVM 可单测）。
 *
 * 过渡的中间形态由两部分插值得到：
 * 1. **位置**：每块的中心从「方阵格中心」（居中在直径 diameter 的圆容器内）线性移动到
 *    Voronoi 块的形心；
 * 2. **形状**：每个顶点沿「相对形心的极角方向」移动，半径从该方向上的正方形边界
 *    半径（即 t=0 时得到一个边长 square 的正方形）线性过渡到原多边形半径（t=1 时
 *    完全等于原多边形）。
 *
 * 于是 t=0 呈现规整方阵、t=1 呈现紧密拼圆，中间过程像方块被「融化/聚拢」成圆。
 * 只负责「画」，不影响点击判定（判定只认卡片 id 与上报坐标）。
 */

/** 方阵过渡起点：每格中心（圆容器坐标系，dp）+ 缩放后的格边长。 */
data class MorphGrid(
    val centers: List<Pair<Float, Float>>,
    val cell: Float,
)

/** 一块 Voronoi 多边形的极坐标表示（相对形心），供逐帧插值复用，避免重复三角函数。 */
class PolarPolygon internal constructor(
    val centroid: Pair<Float, Float>,
    internal val cosines: FloatArray,
    internal val sines: FloatArray,
    internal val radii: FloatArray,
)

object VoronoiMorph {

    /**
     * 把 rows×cols 方阵居中放进直径 diameter 的圆容器：返回每格中心坐标。
     * 方阵超出圆直径时整体等比缩小（cell / gap 一起缩），保证起点不越界。
     */
    fun gridLayout(
        rows: Int,
        cols: Int,
        cell: Float,
        gap: Float,
        diameter: Float,
    ): MorphGrid {
        val r = rows.coerceAtLeast(1)
        val c = cols.coerceAtLeast(1)
        val w = c * cell + (c - 1) * gap
        val h = r * cell + (r - 1) * gap
        val scale = minOf(1f, diameter / w.coerceAtLeast(1f), diameter / h.coerceAtLeast(1f))
        val sc = cell * scale
        val sg = gap * scale
        val ox = diameter / 2f - (w * scale) / 2f
        val oy = diameter / 2f - (h * scale) / 2f
        val out = ArrayList<Pair<Float, Float>>(r * c)
        for (row in 0 until r) for (col in 0 until c) {
            out.add(
                (ox + col * (sc + sg) + sc / 2f) to (oy + row * (sc + sg) + sc / 2f),
            )
        }
        return MorphGrid(out, sc)
    }

    /** 预计算一块多边形的极坐标顶点（角度余弦/正弦 + 半径），供每帧插值。 */
    fun polarOf(cell: VoronoiCell): PolarPolygon {
        val n = cell.polygon.size
        val cosines = FloatArray(n)
        val sines = FloatArray(n)
        val radii = FloatArray(n)
        cell.polygon.forEachIndexed { i, p ->
            val dx = p.first - cell.centroid.first
            val dy = p.second - cell.centroid.second
            val theta = atan2(dy.toDouble(), dx.toDouble())
            cosines[i] = cos(theta).toFloat()
            sines[i] = sin(theta).toFloat()
            radii[i] = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        }
        return PolarPolygon(cell.centroid, cosines, sines, radii)
    }

    /**
     * 过渡进度 t（0=方阵，1=拼圆）下某块多边形的顶点（圆容器绝对坐标，dp）。
     * @param fromCenter 该块对应的方阵格中心，来自 [gridLayout]
     * @param square t=0 时的正方形边长（一般取 [MorphGrid.cell]）
     */
    fun vertices(
        polar: PolarPolygon,
        fromCenter: Pair<Float, Float>,
        square: Float,
        t: Float,
    ): List<Pair<Float, Float>> {
        val tt = t.coerceIn(0f, 1f)
        val cx = fromCenter.first + (polar.centroid.first - fromCenter.first) * tt
        val cy = fromCenter.second + (polar.centroid.second - fromCenter.second) * tt
        val half = (square / 2f).coerceAtLeast(0.5f)
        val n = polar.radii.size
        val out = ArrayList<Pair<Float, Float>>(n)
        for (i in 0 until n) {
            val c = polar.cosines[i]
            val s = polar.sines[i]
            // 角度方向上正方形边界的半径：正方形半边长 / max(|cos|,|sin|)
            val m = max(abs(c), abs(s)).coerceAtLeast(1e-4f)
            val squareR = half / m
            val rr = squareR + (polar.radii[i] - squareR) * tt
            out.add((cx + rr * c) to (cy + rr * s))
        }
        return out
    }

    /** 某块在进度 t 时的中心（位置插值），同时用作数字与点击热区的位置。 */
    fun center(polar: PolarPolygon, fromCenter: Pair<Float, Float>, t: Float): Pair<Float, Float> {
        val tt = t.coerceIn(0f, 1f)
        return (fromCenter.first + (polar.centroid.first - fromCenter.first) * tt) to
            (fromCenter.second + (polar.centroid.second - fromCenter.second) * tt)
    }
}
