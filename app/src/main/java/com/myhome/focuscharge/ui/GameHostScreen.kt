package com.myhome.focuscharge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import com.myhome.focuscharge.core.GamePhase
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive

/**
 * 棋盘卡片回调集合：@Stable 且整局复用同一实例，
 * 保证每帧重绘时棋盘子树的入参引用不变、可被 Compose 整体跳过（P9）。
 */
@Stable
internal class BoardCallbacks(
    val onCardClick: (String) -> Unit,
    val onCardPositioned: (String, Int, Int) -> Unit,
)

/**
 * 应用根宿主：暖陶背景 + 静态页面导航（首页/选包/包详情/记录/设置）+ 对局页 + 独立干扰粒子层。
 * 对局期间导航栈保持不动，退出对局自然回到发起关卡的包详情页。
 *
 * P9 性能：本函数只读低频状态（阶段 / 档位 id / 存档 / 导航 / 休息提醒）；高频的每帧快照由
 * ActiveGameScreen 自行订阅，干扰帧由 DisturbOverlay 自行订阅，背景只订阅抖动分量。
 * tick 由 vsync 帧驱动（withFrameNanos，约 60Hz），每帧只重组「头部计时 + 粒子层」，棋盘整体跳过。
 */
@Composable
fun GameHostScreen(
    vm: GameViewModel,
    palette: UiPalette,
    onExit: () -> Unit,
) {
    // StateFlow 不是 Compose 快照状态：必须经 collectAsState 订阅，再用 map+distinctUntilChanged 只取低频字段，
    // 否则每帧快照都会让整个宿主重建（或根本不触发重组）
    val phaseFlow = remember(vm) { vm.snapshot.map { it.phase }.distinctUntilChanged() }
    val levelFlow = remember(vm) { vm.snapshot.map { it.levelId }.distinctUntilChanged() }
    val phase by phaseFlow.collectAsState(initial = vm.snapshot.value.phase)
    val levelId by levelFlow.collectAsState(initial = vm.snapshot.value.levelId)
    val profile by vm.profile.collectAsState()
    val nav by vm.nav.collectAsState()
    val restReminder by vm.restReminder.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val cellCenters = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    var cellSizePx by remember { mutableStateOf(0f) }

    val callbacks = remember(vm, cellCenters) {
        BoardCallbacks(
            onCardClick = { id -> vm.onCardClick(id) },
            onCardPositioned = { id, x, y ->
                val pos = x to y
                if (cellCenters[id] != pos) cellCenters[id] = pos
            },
        )
    }
    val onCellSizePx: (Float) -> Unit = remember { { value -> cellSizePx = value } }

    BackHandler(enabled = true) {
        val snap = vm.snapshot.value
        when {
            snap.phase == GamePhase.PLAYING -> vm.pause()
            snap.phase == GamePhase.PAUSED -> vm.resume()
            snap.phase != GamePhase.IDLE -> vm.backToIdle()
            nav.canGoBack -> vm.navigateBack()
            else -> onExit()
        }
    }
    LaunchedEffect(phase) {
        // 学习类关卡预览阶段不自动倒计时，等「开始」按下（phase 变为 PLAYING）再启动帧驱动
        val manualPreview = phase == GamePhase.PREVIEW && vm.snapshot.value.manualStart
        if (!manualPreview && (phase == GamePhase.PREVIEW || phase == GamePhase.COUNTDOWN || phase == GamePhase.PLAYING)) {
            // 跟随屏幕刷新（MuMu 60Hz）逐帧驱动：预览倒数、正计时与干扰粒子都按真实时间推进
            while (isActive) {
                withFrameNanos { }
                vm.tick()
            }
        }
    }
    LaunchedEffect(levelId, phase) {
        if (phase == GamePhase.IDLE || phase == GamePhase.PREVIEW) {
            cellCenters.clear()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GameBackdrop(vm = vm, palette = palette)
        if (phase != GamePhase.IDLE) {
            ActiveGameScreen(
                vm = vm,
                palette = palette,
                records = profile.records,
                cellCenters = cellCenters,
                callbacks = callbacks,
                onCellSizePx = onCellSizePx,
            )
        } else {
            when (val screen = nav.current) {
                AppScreen.Home -> HomeScreen(vm, palette, profile)
                AppScreen.Packs -> PackSelectScreen(vm, palette, profile)
                is AppScreen.PackDetail -> PackDetailScreen(vm, palette, profile, screen.packId)
                AppScreen.Records -> RecordScreen(vm, palette, profile)
                AppScreen.Settings -> SettingsScreen(vm, palette, profile)
                AppScreen.Themes -> ThemesScreen(vm, palette, profile)
                AppScreen.Achievements -> AchievementsScreen(vm, palette, profile)
            }
        }
        // 独立 PassThrough 粒子层：不抢点击、不改命中坐标；自行订阅干扰帧，每帧只重绘本层
        DisturbOverlay(vm = vm, cellCenters = cellCenters, palette = palette, cellSizePx = cellSizePx)
        // P7：休息提醒浮层（非对局内常驻，点「知道了」或退出对局关闭）
        restReminder?.let { reminder ->
            RestReminderOverlay(
                message = reminder.message,
                palette = palette,
                style = reminder.style,
                onDismiss = { vm.dismissRestReminder() },
            )
        }
        // P10：在线升级浮层（只在非对局状态显示，开始对局时自动隐藏、回到空闲再出现）
        if (phase == GamePhase.IDLE) {
            UpdateOverlay(
                state = updateState,
                palette = palette,
                onDownload = { vm.startUpdateDownload() },
                onInstall = { vm.installUpdate() },
                onCancelDownload = { vm.cancelUpdateDownload() },
                onDismiss = { vm.dismissUpdate() },
                onRetry = { vm.retryUpdate() },
            )
        }
    }
}

/** 背景层每帧只重算一次 shake 入参；没有炮弹抖动时 WarmBackdrop 入参相等被跳过，不重绘。 */
@Composable
private fun GameBackdrop(vm: GameViewModel, palette: UiPalette) {
    val frame by vm.disturbFrame.collectAsState()
    WarmBackdrop(palette = palette, blobCount = vm.backdropBlobs, shake = frame.shake)
}

@Composable
private fun DisturbOverlay(
    vm: GameViewModel,
    cellCenters: Map<String, Pair<Int, Int>>,
    palette: UiPalette,
    cellSizePx: Float,
) {
    val frame by vm.disturbFrame.collectAsState()
    DisturbLayer(frame = frame, cellCenters = cellCenters, palette = palette, cellSizePx = cellSizePx)
}
