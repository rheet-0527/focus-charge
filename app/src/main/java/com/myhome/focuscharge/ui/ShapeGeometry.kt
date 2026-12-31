package com.myhome.focuscharge.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import com.myhome.focuscharge.core.ShapeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * P13：可交互元素的真实形状几何。把 P12 里休息提醒用到的圆形 / 五瓣花 / 圆角多边形 / 卵石
 * 提升为通用能力，供棋盘数字格、选项芯片、关卡卡复用。
 *
 * 所有路径确定性强、无尖刺、顶点朝上，可 JVM 单测；只产生 Shape，不参与布局与点击判定。
 */

/** 由形状风格得到 Surface 可用的 Shape；SQUARE 走既有有机圆角（id 保证每卡各异），其余为真实几何。 */
internal fun shapeFor(style: ShapeStyle, id: String, warp: Float): Shape = when (style) {
    ShapeStyle.SQUARE -> organicShape(id, warp)
    ShapeStyle.CIRCLE -> CircleShape
    ShapeStyle.HEX -> roundedPolygonShape(sides = 6, cornerFraction = 0.20f)
    ShapeStyle.BLOSSOM -> blossomShape
    ShapeStyle.PEBBLE -> organicShape("pebble-$id", warp.coerceAtLeast(0.14f))
}

private val blossomShape: Shape by lazy {
    GenericShape { size, _ -> appendBlossomPath(this, size) }
}

private val hexShape: Shape by lazy {
    GenericShape { size, _ -> appendRoundedPolygon(this, size, sides = 6, cornerFraction = 0.20f) }
}

private fun roundedPolygonShape(sides: Int, cornerFraction: Float): Shape = when (sides) {
    6 -> hexShape
    else -> GenericShape { size, _ -> appendRoundedPolygon(this, size, sides, cornerFraction) }
}

/** 五瓣梅花：半径随 5 倍角余弦平方起伏（0.68R–1.0R），瓣尖圆润、无尖刺；正上方对着一片花瓣。 */
internal fun appendBlossomPath(path: Path, size: Size) {
    val r = size.minDimension * 0.5f * 0.985f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val steps = 240
    for (i in 0 until steps) {
        val t = 2.0 * PI * i / steps
        val wave = cos(2.5 * (t - 1.5 * PI))
        val factor = 0.68 + 0.32 * wave * wave
        val x = cx + (r * factor).toFloat() * cos(t).toFloat()
        val y = cy + (r * factor).toFloat() * sin(t).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

/** 圆角正多边形：顶点处沿两边各切 cornerFraction，用二次贝塞尔把尖角磨圆；顶点朝上。 */
internal fun appendRoundedPolygon(path: Path, size: Size, sides: Int, cornerFraction: Float) {
    val r = size.minDimension * 0.5f * 0.985f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val pts = List(sides) { i ->
        val a = -PI / 2.0 + 2.0 * PI * i / sides
        Offset(cx + (r * cos(a)).toFloat(), cy + (r * sin(a)).toFloat())
    }
    for (i in 0 until sides) {
        val prev = pts[(i + sides - 1) % sides]
        val cur = pts[i]
        val next = pts[(i + 1) % sides]
        val p1 = lerpOffset(cur, prev, cornerFraction)
        val p2 = lerpOffset(cur, next, cornerFraction)
        if (i == 0) path.moveTo(p1.x, p1.y) else path.lineTo(p1.x, p1.y)
        path.quadraticBezierTo(cur.x, cur.y, p2.x, p2.y)
    }
    path.close()
}

internal fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
