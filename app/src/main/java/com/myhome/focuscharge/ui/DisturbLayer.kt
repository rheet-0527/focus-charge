package com.myhome.focuscharge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import com.myhome.focuscharge.disturb.DisturbFrame
import kotlin.math.PI
import kotlin.math.sin

/**
 * 干扰粒子渲染层：独立 Canvas 不注册任何 pointerInput，事件自然穿透到下层卡片；
 * 不参与命中判定，也不改变卡片坐标（Compose 1.6 无 Modifier.pointerEvents）。
 * 烟雾锚定到 A11yGuard 允许的未点击卡中心；炮弹、闪光、飘尘均为暖色手作质感。
 */
@Composable
fun DisturbLayer(
    frame: DisturbFrame,
    cellCenters: Map<String, Pair<Int, Int>>,
    palette: UiPalette,
    cellSizePx: Float,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            // P9：独立硬件层，粒子每帧重绘时只重录本层，不连累背景与棋盘
            .graphicsLayer()
            .onGloballyPositioned { coords -> origin = coords.localToWindow(Offset.Zero) }
    ) {
        frame.smoke.forEach { puff ->
            val center = cellCenters[puff.cellId]?.let {
                Offset(it.first - origin.x, it.second - origin.y)
            } ?: return@forEach
            val envelope = sin(PI * puff.ageSec / puff.lifeSec).toFloat().coerceIn(0f, 1f)
            val alpha = (puff.opacity * envelope).coerceIn(0f, 0.5f)
            if (alpha <= 0f) return@forEach
            val path = Path().apply {
                appendOrganicBlob(this, center.x, center.y, cellSizePx * puff.radiusRatio, "smoke-${puff.id}")
            }
            drawPath(path, color = palette.smokeColor.copy(alpha = alpha))
        }

        frame.flash?.let { pulse ->
            val envelope = sin(PI * pulse.ageSec / pulse.durationSec).toFloat().coerceIn(0f, 1f)
            val alpha = (pulse.alpha * envelope).coerceIn(0f, 0.2f)
            if (alpha > 0f) {
                drawRect(color = palette.flashColor.copy(alpha = alpha), size = size)
            }
        }

        frame.drift.forEach { mote ->
            drawCircle(
                color = palette.driftColor.copy(alpha = mote.alpha.coerceIn(0f, 0.35f)),
                radius = mote.radiusPx,
                center = Offset(mote.x * size.width, mote.y * size.height),
            )
        }

        frame.shells.forEach { shell ->
            val p = shell.progress.coerceIn(0.0, 1.0).toFloat()
            val head = Offset(
                (shell.fromX + (shell.toX - shell.fromX) * p) * size.width,
                (shell.fromY + (shell.toY - shell.fromY) * p) * size.height,
            )
            if (shell.trailEnabled) {
                val tailP = (p - 0.16f).coerceAtLeast(0f)
                val tail = Offset(
                    (shell.fromX + (shell.toX - shell.fromX) * tailP) * size.width,
                    (shell.fromY + (shell.toY - shell.fromY) * tailP) * size.height,
                )
                drawLine(
                    color = palette.shellColor.copy(alpha = 0.45f),
                    start = tail,
                    end = head,
                    strokeWidth = 7f,
                )
            }
            drawCircle(color = palette.shellColor, radius = 10f, center = head)
        }
    }
}
