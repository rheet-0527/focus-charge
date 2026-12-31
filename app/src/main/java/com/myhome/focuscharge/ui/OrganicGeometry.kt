package com.myhome.focuscharge.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 确定性有机轮廓几何：沿「圆角矩形周长」生成每卡独有的手作陶片顶点。
 * 与纯椭圆不同，宽卡片不会被过度内切，文字与内边距始终完整可见；
 * 顶点扰动受 warpRatio 限制，不自交、不越界。纯 Kotlin 可在 JVM 单测。
 */
object OrganicGeometry {

    fun seedOf(id: String): Int = id.hashCode() * 31 + 0x5F3759DF

    fun vertexCount(seed: Int, min: Int = 7, max: Int = 9): Int =
        min + kotlin.math.abs(seed % (max - min + 1))

    /** 顺时针沿周长生成 16 个有机顶点：4 个圆角各 3 点 + 4 条边各 1 点。 */
    fun vertices(
        id: String,
        width: Float,
        height: Float,
        warpRatio: Float = 0.1f,
    ): List<Offset> {
        require(width > 0f && height > 0f) { "宽高必须为正" }
        val rng = DeterministicRng(seedOf(id))
        val warp = warpRatio.coerceIn(0f, 0.15f)
        val short = min(width, height)
        val margin = short * 0.03f
        val baseRadius = short * (0.16f + rng.nextFloat() * 0.06f)
        val wobble = warp * short * 0.45f
        val pts = ArrayList<Offset>(16)

        // 每个角独立半径（含偶发的「切角」），使 64 张卡各异而不规则
        fun cornerRadius(): Float {
            val cut = rng.nextFloat() < 0.22f
            return (if (cut) baseRadius * 0.45f else baseRadius * (0.85f + rng.nextFloat() * 0.55f))
                .coerceIn(short * 0.06f, short * 0.34f)
        }

        fun arc(edgeX: Float, edgeY: Float, sx: Float, sy: Float, startDeg: Double) {
            val r = cornerRadius()
            val cx = edgeX + sx * r
            val cy = edgeY + sy * r
            for (k in 0..2) {
                val angle = (startDeg + 90.0 * k / 2.0) * PI / 180.0
                val localR = r * (1f + (rng.nextFloat() - 0.5f) * warp * 1.6f)
                pts.add(
                    Offset(
                        (cx + (cos(angle) * localR).toFloat()).coerceIn(margin, width - margin),
                        (cy + (sin(angle) * localR).toFloat()).coerceIn(margin, height - margin),
                    )
                )
            }
        }

        // 顺时针：左上(180°) -> 上边 -> 右上(270°) -> 右边 -> 右下(0°) -> 下边 -> 左下(90°) -> 左边
        arc(margin, margin, 1f, 1f, 180.0)
        pts.add(Offset(width * (0.42f + rng.nextFloat() * 0.16f), (margin + (rng.nextFloat() - 0.5f) * wobble).coerceIn(0f, height)))
        arc(width - margin, margin, -1f, 1f, 270.0)
        pts.add(Offset((width - margin + (rng.nextFloat() - 0.5f) * wobble).coerceIn(0f, width), height * (0.42f + rng.nextFloat() * 0.16f)))
        arc(width - margin, height - margin, -1f, -1f, 0.0)
        pts.add(Offset(width * (0.42f + rng.nextFloat() * 0.16f), (height - margin + (rng.nextFloat() - 0.5f) * wobble).coerceIn(0f, height)))
        arc(margin, height - margin, 1f, -1f, 90.0)
        pts.add(Offset((margin + (rng.nextFloat() - 0.5f) * wobble).coerceIn(0f, width), height * (0.42f + rng.nextFloat() * 0.16f)))
        return pts
    }

    /** 用二次贝塞尔平滑连接相邻顶点中点，得到无尖刺的鹅卵石 / 陶片轮廓。 */
    fun smoothMidpoints(points: List<Offset>): List<Pair<Offset, Offset>> {
        val n = points.size
        return (0 until n).map { i ->
            val current = points[i]
            val next = points[(i + 1) % n]
            Offset((current.x + next.x) * 0.5f, (current.y + next.y) * 0.5f) to current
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
