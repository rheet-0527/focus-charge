package com.myhome.focuscharge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import com.myhome.focuscharge.disturb.ShakeOffset
import kotlin.math.cos
import kotlin.math.sin

/** 暖色渐变 + 确定性柔光斑；抖动只施加在背景，绝不移动卡片热区。 */
@Composable
fun WarmBackdrop(
    palette: UiPalette,
    blobCount: Int = 5,
    shake: ShakeOffset = ShakeOffset(),
) {
    Canvas(
        modifier = Modifier.fillMaxSize().graphicsLayer()
    ) {
        val dx = shake.dx * size.width
        val dy = shake.dy * size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.bgHighlight, palette.bg, palette.bgDeep),
                center = Offset(size.width * 0.32f + dx, size.height * 0.22f + dy),
                radius = size.maxDimension * 1.25f,
            ),
            size = size,
        )
        for (i in 0 until blobCount) {
            val angle = i * 1.37f + 0.4f
            val cx = size.width * (0.5f + 0.36f * cos(angle)) + dx * 0.6f
            val cy = size.height * (0.48f + 0.34f * sin(angle)) + dy * 0.6f
            drawCircle(
                color = (if (i % 2 == 0) palette.bgHighlight else palette.bgDeep).copy(alpha = 0.22f),
                radius = size.minDimension * (0.18f + (i % 3) * 0.06f),
                center = Offset(cx, cy),
            )
        }
    }
}
