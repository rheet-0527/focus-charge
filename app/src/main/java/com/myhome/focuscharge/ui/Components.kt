package com.myhome.focuscharge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.core.ShapeStyle

/** 暖陶手作通用组件：有机轮廓芯片 / 卡片 / 按钮 / 页头，全部从 palette 取色。 */
@Composable
internal fun OrganicChip(
    id: String,
    text: String,
    palette: UiPalette,
    active: Boolean = false,
    style: ShapeStyle = ShapeStyle.SQUARE,
    onClick: () -> Unit,
) {
    Surface(
        shape = shapeFor(style, id, 0.07f),
        color = if (active) palette.accent else palette.cardNormal,
        border = BorderStroke(1.dp, if (active) palette.accent else palette.cardStroke),
        shadowElevation = 1.dp,
        onClick = onClick,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) palette.cardNormal else palette.cardDoneText,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
internal fun RowScope.OrganicProgress(done: Int, total: Int, palette: UiPalette, style: ShapeStyle = ShapeStyle.SQUARE) {
    val fraction = if (total == 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    Surface(
        modifier = Modifier.weight(1f).height(10.dp),
        shape = shapeFor(style, "progress-track", 0.04f),
        color = palette.cardDone,
        border = BorderStroke(1.dp, palette.cardStroke),
    ) {
        Box(
            Modifier.fillMaxWidth(fraction).background(palette.targetHighlight)
        )
    }
}

/** 统一有机轮廓卡片；onClick 为空时渲染为静态信息卡，不注册点击行为。 */
@Composable
internal fun OrganicCard(
    id: String,
    palette: UiPalette,
    modifier: Modifier = Modifier,
    warpRatio: Float = 0.07f,
    style: ShapeStyle = ShapeStyle.SQUARE,
    color: Color = palette.cardNormal,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = shapeFor(style, id, warpRatio)
    val border = BorderStroke(1.5.dp, palette.cardStroke)
    if (onClick != null) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = border,
            shadowElevation = 3.dp,
            enabled = enabled,
            onClick = onClick,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = border,
            shadowElevation = 3.dp,
            content = content,
        )
    }
}

/** 大按钮：primary 用赤陶强调色 + 浅色文字，其余与常规卡片一致。 */
@Composable
internal fun OrganicButton(
    id: String,
    text: String,
    palette: UiPalette,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    style: ShapeStyle = ShapeStyle.SQUARE,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shapeFor(style, id, 0.07f),
        color = if (primary) palette.accent else palette.cardNormal,
        border = BorderStroke(1.5.dp, if (primary) palette.accent else palette.cardStroke),
        shadowElevation = if (primary) 4.dp else 2.dp,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = if (primary) palette.cardNormal else palette.cardText,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 二级页页头：左侧返回芯片 + 标题/副标题。 */
@Composable
internal fun ScreenHeader(
    title: String,
    palette: UiPalette,
    backText: String,
    onBack: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrganicChip(id = "back-$backText", text = backText, palette = palette, onClick = onBack)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = palette.cardText)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.cardDoneText)
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, palette: UiPalette, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = palette.accent, modifier = modifier)
}

/** 空态 / 提示文案卡片。 */
@Composable
internal fun HintCard(id: String, text: String, palette: UiPalette, warpRatio: Float, style: ShapeStyle = ShapeStyle.SQUARE) {
    OrganicCard(
        id = id,
        palette = palette,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        warpRatio = warpRatio * 0.5f,
        style = style,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.cardDoneText,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
        )
    }
}
