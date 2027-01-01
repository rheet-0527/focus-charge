package com.myhome.focuscharge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myhome.focuscharge.update.UpdateFormat
import com.myhome.focuscharge.update.UpdateState

/**
 * P10：在线升级浮层（仅在阶段 IDLE 时由 GameHostScreen 挂载，不打断对局）。
 * 所有状态都是 UpdateState 的只读渲染，交互全部回调给 ViewModel → UpdateController。
 */
@Composable
internal fun UpdateOverlay(
    state: UpdateState,
    palette: UiPalette,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    if (state == UpdateState.Idle) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg.copy(alpha = 0.80f))
            // 吃掉底层点击：浮层打开时不允许点到下面的首页/设置控件
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            shape = organicShape("update-panel", 0.06f),
            color = palette.cardNormal,
            border = BorderStroke(1.5.dp, palette.cardStroke),
            shadowElevation = 6.dp,
        ) {
            Column(
                // 更新说明可能很长（大字体/窄屏时甚至超过一屏）：内容区可滚动，
                // 避免后面的按钮被压成 0 高度导致绘制异常。
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (state) {
                    UpdateState.Idle -> Unit
                    UpdateState.Checking -> CheckingContent(palette)
                    is UpdateState.UpToDate -> UpToDateContent(state.versionName, palette, onDismiss)
                    is UpdateState.Available -> AvailableContent(state, palette, onDownload, onDismiss)
                    is UpdateState.Downloading -> DownloadingContent(state, palette, onCancelDownload)
                    is UpdateState.Ready -> ReadyContent(state, palette, onInstall, onDismiss)
                    is UpdateState.Failed -> FailedContent(state, palette, onRetry, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun CheckingContent(palette: UiPalette) {
    OverlayTitle("正在检查更新", palette)
    Spacer(Modifier.height(8.dp))
    OverlayBody("正在连接更新服务器，请稍候…", palette)
}

@Composable
private fun UpToDateContent(versionName: String, palette: UiPalette, onDismiss: () -> Unit) {
    OverlayTitle("已是最新版本", palette)
    Spacer(Modifier.height(8.dp))
    OverlayBody("当前版本 v$versionName，已是最新。", palette)
    Spacer(Modifier.height(18.dp))
    OrganicButton(
        id = "update-uptodate-btn",
        text = "知道了",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        primary = true,
        onClick = onDismiss,
    )
}

@Composable
private fun AvailableContent(
    state: UpdateState.Available,
    palette: UiPalette,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val m = state.manifest
    OverlayTitle("发现新版本 v${m.versionName}", palette)
    Spacer(Modifier.height(8.dp))
    if (m.notes.isNotBlank()) {
        // 长说明限高并内部滚动，保证「立即更新 / 稍后」按钮始终可见
        OverlayBody(m.notes, palette, scrollable = true)
        Spacer(Modifier.height(8.dp))
    }
    OverlayBody(
        "安装包 ${UpdateFormat.formatBytes(m.sizeBytes)} · 下载后校验 SHA-256，再交给系统安装",
        palette,
    )
    Spacer(Modifier.height(18.dp))
    OrganicButton(
        id = "update-download-btn",
        text = "立即更新",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        primary = true,
        onClick = onDownload,
    )
    Spacer(Modifier.height(10.dp))
    OrganicButton(
        id = "update-later-btn",
        text = "稍后",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        onClick = onDismiss,
    )
}

@Composable
private fun DownloadingContent(
    state: UpdateState.Downloading,
    palette: UiPalette,
    onCancelDownload: () -> Unit,
) {
    val percent = UpdateFormat.percent(state.downloaded, state.total)
    OverlayTitle("正在下载 v${state.manifest.versionName}", palette)
    Spacer(Modifier.height(14.dp))
    Surface(
        modifier = Modifier.fillMaxWidth().height(10.dp),
        shape = organicShape("update-progress-track", 0.04f),
        color = palette.cardDone,
        border = BorderStroke(1.dp, palette.cardStroke),
    ) {
        Box(
            Modifier
                .fillMaxWidth((percent / 100f).coerceIn(0f, 1f))
                .height(10.dp)
                .background(palette.accent),
        )
    }
    Spacer(Modifier.height(10.dp))
    OverlayBody(
        "已下载 $percent% · ${UpdateFormat.formatBytes(state.downloaded)} / ${UpdateFormat.formatBytes(state.total)}",
        palette,
    )
    Spacer(Modifier.height(18.dp))
    OrganicButton(
        id = "update-cancel-btn",
        text = "取消下载",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        onClick = onCancelDownload,
    )
}

@Composable
private fun ReadyContent(
    state: UpdateState.Ready,
    palette: UiPalette,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val m = state.manifest
    OverlayTitle("安装包已就绪", palette)
    Spacer(Modifier.height(8.dp))
    OverlayBody(
        "v${m.versionName} 已通过 SHA-256 校验（${UpdateFormat.formatBytes(m.sizeBytes)}）。" +
            if (state.needsPermission) "系统需要先允许「焦点冲锋」安装未知应用，授权后返回本页继续。"
            else "点击安装后请在系统界面确认。",
        palette,
    )
    Spacer(Modifier.height(18.dp))
    OrganicButton(
        id = "update-install-btn",
        text = if (state.needsPermission) "去开启安装权限" else "立即安装",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        primary = true,
        onClick = onInstall,
    )
    Spacer(Modifier.height(10.dp))
    OrganicButton(
        id = "update-ready-later-btn",
        text = "稍后",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        onClick = onDismiss,
    )
}

@Composable
private fun FailedContent(
    state: UpdateState.Failed,
    palette: UiPalette,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayTitle(if (state.manifest == null) "检查更新失败" else "更新失败", palette)
    Spacer(Modifier.height(8.dp))
    OverlayBody(state.message, palette)
    Spacer(Modifier.height(18.dp))
    OrganicButton(
        id = "update-retry-btn",
        text = if (state.manifest == null) "重新检查" else "重试",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        primary = true,
        onClick = onRetry,
    )
    Spacer(Modifier.height(10.dp))
    OrganicButton(
        id = "update-failed-close-btn",
        text = "关闭",
        palette = palette,
        modifier = Modifier.fillMaxWidth(),
        onClick = onDismiss,
    )
}

@Composable
private fun OverlayTitle(text: String, palette: UiPalette) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = palette.cardText, textAlign = TextAlign.Center)
}

@Composable
private fun OverlayBody(text: String, palette: UiPalette, scrollable: Boolean = false) {
    val style = MaterialTheme.typography.bodyMedium
    val color = palette.cardDoneText
    if (scrollable) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Text(text, style = style, color = color, textAlign = TextAlign.Center)
        }
    } else {
        Text(text, style = style, color = color, textAlign = TextAlign.Center)
    }
}
