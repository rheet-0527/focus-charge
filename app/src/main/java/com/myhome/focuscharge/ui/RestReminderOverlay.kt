package com.myhome.focuscharge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.core.RestReminderStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** P12：休息提醒浮层的数据——文案 + 本次轮到的造型。 */
data class RestReminderUi(val message: String, val style: RestReminderStyle)

/**
 * P12：休息提醒浮层——不再是固定方形卡片，而是圆形 / 五瓣花 / 圆角六边形 / 卵石四种造型
 * 按触发序号轮换（主体 + 同心轮廓环 + 环绕圆点 + 胶囊按钮的组合）。
 * 文案与「知道了」按钮保持原样，点按钮关闭，本轮不再重复。
 */
@Composable
internal fun RestReminderOverlay(
    message: String,
    palette: UiPalette,
    style: RestReminderStyle = RestReminderStyle.CIRCLE,
    onDismiss: () -> Unit,
) {
    val shape = restReminderShape(style)
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.bg.copy(alpha = 0.84f)),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(300.dp, minOf(maxWidth, maxHeight) * 0.84f)
        Box(modifier = Modifier.size(side), contentAlignment = Alignment.Center) {
            // 组合装饰：同造型的两圈细轮廓 + 环绕圆点（Canvas，不参与点击与文案）
            Surface(
                modifier = Modifier.size(side),
                shape = shape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.14f)),
            ) {}
            Surface(
                modifier = Modifier.size(side * 0.90f),
                shape = shape,
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.28f)),
            ) {}
            RestReminderDots(style = style, palette = palette, modifier = Modifier.size(side))
            // 主体：随造型变化的有机面板
            Surface(
                modifier = Modifier.size(side * 0.80f),
                shape = shape,
                color = palette.cardNormal,
                border = BorderStroke(1.5.dp, palette.cardStroke),
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 30.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("休息一下", style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.cardDoneText,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = palette.accent,
                        border = BorderStroke(1.5.dp, palette.accent),
                        shadowElevation = 3.dp,
                        onClick = onDismiss,
                    ) {
                        Box(
                            modifier = Modifier.widthIn(min = 104.dp).height(50.dp).padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("知道了", style = MaterialTheme.typography.titleMedium, color = palette.cardNormal)
                        }
                    }
                }
            }
        }
    }
}

/** 各造型的环绕圆点：数量与起始角跟主体造型对应（圆 8、花瓣 5、六边形 6、卵石 3）。 */
@Composable
private fun RestReminderDots(style: RestReminderStyle, palette: UiPalette, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val count = when (style) {
            RestReminderStyle.CIRCLE -> 8
            RestReminderStyle.BLOSSOM -> 5
            RestReminderStyle.HEX -> 6
            RestReminderStyle.PEBBLE -> 3
        }
        val startDeg = when (style) {
            RestReminderStyle.CIRCLE -> 270.0
            RestReminderStyle.BLOSSOM -> 270.0
            RestReminderStyle.HEX -> 270.0
            RestReminderStyle.PEBBLE -> 30.0
        }
        val ring = size.minDimension * 0.465f
        val dotRadius = size.minDimension * if (style == RestReminderStyle.PEBBLE) 0.022f else 0.015f
        val center = Offset(size.width / 2f, size.height / 2f)
        for (i in 0 until count) {
            val angle = Math.toRadians(startDeg + 360.0 * i / count)
            drawCircle(
                color = palette.accent.copy(alpha = 0.5f),
                radius = dotRadius,
                center = Offset(
                    center.x + ring * cos(angle).toFloat(),
                    center.y + ring * sin(angle).toFloat(),
                ),
            )
        }
    }
}

/** P12：造型轮廓缓存——圆形 / 五瓣花 / 圆角六边形 / 卵石（不随每帧重建 Shape 对象）。 */
internal fun restReminderShape(style: RestReminderStyle): Shape = when (style) {
    RestReminderStyle.CIRCLE -> CircleShape
    RestReminderStyle.BLOSSOM -> restBlossomShape
    RestReminderStyle.HEX -> restHexShape
    RestReminderStyle.PEBBLE -> organicShape("rest-pebble", 0.14f)
}

private val restBlossomShape: Shape by lazy {
    GenericShape { size, _ -> appendBlossomPath(this, size) }
}

private val restHexShape: Shape by lazy {
    GenericShape { size, _ -> appendRoundedPolygon(this, size, sides = 6, cornerFraction = 0.20f) }
}

/** 五瓣梅花：半径随 5 倍角余弦平方起伏（0.68R–1.0R），瓣尖圆润、无尖刺；正上方对着一片花瓣。 */
private fun appendBlossomPath(path: Path, size: Size) {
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
private fun appendRoundedPolygon(path: Path, size: Size, sides: Int, cornerFraction: Float) {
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

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
