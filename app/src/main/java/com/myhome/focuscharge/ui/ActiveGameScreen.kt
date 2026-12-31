package com.myhome.focuscharge.ui

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myhome.focuscharge.BuildConfig
import com.myhome.focuscharge.core.CardItem
import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import com.myhome.focuscharge.data.Record
import com.myhome.focuscharge.utils.ScreenAdapt
import kotlinx.coroutines.delay

/**
 * 顶栏 + 预览条 + 底部留白占用的高度预算：整局保持不变，
 * 避免阶段切换（预览→对局）或旋屏时卡片尺寸反复跳变。
 */
internal const val BOARD_CHROME_RESERVE_DP = 230

/** 对局页：预览/倒数、棋盘、暂停与结算浮层；干扰层由宿主页叠加在更上层。 */
@Composable
internal fun ActiveGameScreen(
    vm: GameViewModel,
    palette: UiPalette,
    records: Map<String, Record>,
    cellCenters: MutableMap<String, Pair<Int, Int>>,
    callbacks: BoardCallbacks,
    onCellSizePx: (Float) -> Unit,
) {
    // P9：高频快照只在本屏订阅；棋盘用 remember 生成的 @Immutable BoardUi 喂给可整体跳过的 BoardGrid，
    // 每帧只重组头部计时 / 预览倒数（且只在整秒变化时变参），棋盘卡片每帧零重组。
    val s by vm.snapshot.collectAsState()
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val landscape = config.screenWidthDp > config.screenHeightDp
    val layout = ScreenAdapt.compute(
        screenWidthDp = config.screenWidthDp,
        rows = s.rows,
        cols = s.cols,
        minCellDp = vm.minCellDp,
        baseGapDp = vm.cardGapDp,
        horizontalPaddingDp = vm.horizontalPaddingDp,
        screenHeightDp = config.screenHeightDp,
        reservedHeightDp = BOARD_CHROME_RESERVE_DP,
    )
    LaunchedEffect(layout.cellDp, density.density) {
        onCellSizePx(layout.cellDp * density.density)
    }
    LaunchedEffect(s.rows, s.cols, layout.cellDp, layout.gapDp, config.screenWidthDp, config.screenHeightDp) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "FocusChargeE2E",
                "FC_LAYOUT rows=${s.rows} cols=${s.cols} cell=${layout.cellDp} gap=${layout.gapDp} " +
                    "boardW=${layout.boardWidthDp} boardH=${layout.boardHeightDp} " +
                    "w=${config.screenWidthDp} h=${config.screenHeightDp} landscape=$landscape",
            )
        }
    }
    // 进入 PLAYING 以及旋屏导致布局变化后都会重新输出坐标系，供 E2E 继续确定性点击
    LaunchedEffect(s.phase, s.levelId, s.packId, layout.cellDp, layout.gapDp, config.screenWidthDp, config.screenHeightDp) {
        if (BuildConfig.DEBUG && s.phase == GamePhase.PLAYING && s.targetSequence.isNotEmpty()) {
            delay(150)
            val ordered = s.targetSequence.mapNotNull { target ->
                cellCenters[target.id]?.let { "${target.id}@${it.first},${it.second}" }
            }
            if (ordered.size == s.targetSequence.size) {
                Log.d("FocusChargeE2E", "FC_BOARD level=${s.levelId} cells=${ordered.joinToString(" ")}")
            }
        }
    }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    LaunchedEffect(s.levelId, s.packId, layout.cellDp, config.screenWidthDp, config.screenHeightDp) {
        hScroll.scrollTo(0)
        vScroll.scrollTo(0)
    }
    val boardUi = remember(
        s.board, s.rows, s.cols, s.occupiedCellIds, s.hintTargetId, s.phase,
        layout.cellDp, layout.gapDp, layout.boardWidthDp,
    ) {
        BoardUi(
            board = s.board,
            rows = s.rows,
            cols = s.cols,
            occupied = s.occupiedCellIds,
            hintTargetId = s.hintTargetId,
            playing = s.phase == GamePhase.PLAYING,
            cellDp = layout.cellDp,
            gapDp = layout.gapDp,
            boardWidthDp = layout.boardWidthDp,
        )
    }
    val onHint: () -> Unit = remember(vm) { { vm.useHint() } }
    val onPause: () -> Unit = remember(vm) { { vm.pause() } }
    val onRestart: () -> Unit = remember(vm) { { vm.restart() } }
    val onExit: () -> Unit = remember(vm) { { vm.backToIdle() } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GameHeader(
                title = "${s.levelName} ${s.rows}×${s.cols}",
                elapsedInt = s.elapsedSec.toInt(),
                errors = s.errors,
                hintsLeft = s.hintsLeft,
                progressDone = s.targetIndex,
                progressTotal = s.targetSequence.size,
                playing = s.phase == GamePhase.PLAYING,
                palette = palette,
                onHint = onHint,
                onPause = onPause,
                onRestart = onRestart,
                onExit = onExit,
            )

            when (s.phase) {
                GamePhase.PREVIEW, GamePhase.COUNTDOWN -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val prefix = vm.uiTexts["preview_prefix"] as? String ?: "记住顺序："
                        Surface(
                            shape = organicShape("preview-banner", vm.shapeWarpRatio * 0.5f),
                            color = palette.cardNormal,
                            border = BorderStroke(1.5.dp, palette.cardStroke),
                            shadowElevation = 2.dp,
                        ) {
                            if (s.targetSequence.isNotEmpty() && s.targetSequence.all { it.imagePath != null }) {
                                // P8：图标序列预览只展示图标顺序（与棋盘卡片上的图标一致），不占用额外高度
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        prefix,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.accent,
                                    )
                                    s.targetSequence.forEachIndexed { idx, item ->
                                        val bitmap = rememberAssetBitmap(item.imagePath)
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = item.text,
                                                modifier = Modifier.size(28.dp),
                                                contentScale = ContentScale.Fit,
                                            )
                                        } else {
                                            Text(
                                                item.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.accent,
                                            )
                                        }
                                        if (idx != s.targetSequence.lastIndex) {
                                            Text(
                                                "→",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = palette.cardDoneText,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    prefix + s.targetSequence.joinToString(" ") { it.text },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.accent,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        if (s.countdownSec > 0) {
                            Text(
                                s.countdownSec.toString(),
                                style = MaterialTheme.typography.displayMedium,
                                color = palette.targetHighlight,
                            )
                        } else {
                            Text(
                                "预览剩余 ${s.previewRemainingSec.toInt() + 1}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                        }
                    }
                }
                else -> Unit
            }

            // 棋盘：cellDp 恒 >= minCellDp，超宽/超高时双向滚动；卡片轮廓不规则但热区仍为正方形
            BoardGrid(
                ui = boardUi,
                palette = palette,
                callbacks = callbacks,
                warp = vm.shapeWarpRatio,
                hScroll = hScroll,
                vScroll = vScroll,
            )
        }

        when (s.phase) {
            GamePhase.PAUSED -> PausedOverlay(vm, palette)
            GamePhase.RESULT -> ResultOverlay(vm, palette, s, records["${s.packId}:${s.levelId}"])
            else -> Unit
        }
    }
}

@Composable
private fun rememberAssetBitmap(path: String?): ImageBitmap? {
    if (path == null) return null
    val context = LocalContext.current
    return remember(path) {
        runCatching { context.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    }
}

/** 顶栏：标题 / 用时·失误 / 进度 / 操作芯片。入参均为稳定值且只在整秒或点击时变化，每帧不重组。 */
@Composable
private fun GameHeader(
    title: String,
    elapsedInt: Int,
    errors: Int,
    hintsLeft: Int,
    progressDone: Int,
    progressTotal: Int,
    playing: Boolean,
    palette: UiPalette,
    onHint: () -> Unit,
    onPause: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.cardText,
                modifier = Modifier.weight(1f),
            )
            Text(
                "用时 ${elapsedInt}s · 失误 $errors",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.cardDoneText,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrganicProgress(progressDone, progressTotal, palette)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OrganicChip(id = "hint-chip", text = "提示 $hintsLeft", palette = palette, onClick = onHint)
            if (playing) {
                OrganicChip(id = "pause-chip", text = "暂停", palette = palette, onClick = onPause)
            }
            OrganicChip(id = "restart-chip", text = "重来", palette = palette, onClick = onRestart)
            OrganicChip(id = "exit-chip", text = "退出", palette = palette, onClick = onExit)
        }
    }
}

/** 棋盘静态状态（每帧不变的字段打包）：remember 复用同一实例 + @Immutable 让 BoardGrid 整棵跳过。 */
@Immutable
internal data class BoardUi(
    val board: List<CardItem>,
    val rows: Int,
    val cols: Int,
    val occupied: Set<String>,
    val hintTargetId: String?,
    val playing: Boolean,
    val cellDp: Int,
    val gapDp: Int,
    val boardWidthDp: Int,
)

@Composable
private fun BoardGrid(
    ui: BoardUi,
    palette: UiPalette,
    callbacks: BoardCallbacks,
    warp: Float,
    hScroll: ScrollState,
    vScroll: ScrollState,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(hScroll)
            .verticalScroll(vScroll),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.width(ui.boardWidthDp.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ui.gapDp.dp),
        ) {
            for (r in 0 until ui.rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(ui.gapDp.dp)) {
                    for (c in 0 until ui.cols) {
                        val index = r * ui.cols + c
                        val card = ui.board.getOrNull(index)
                        if (card == null) {
                            Spacer(Modifier.size(ui.cellDp.dp))
                        } else {
                            OrganicBoardCard(
                                id = card.id,
                                text = card.text,
                                imagePath = card.imagePath,
                                done = card.id in ui.occupied,
                                hinted = ui.hintTargetId == card.id,
                                sizeDp = ui.cellDp,
                                warp = warp,
                                palette = palette,
                                clickable = ui.playing && card.id !in ui.occupied,
                                callbacks = callbacks,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganicBoardCard(
    id: String,
    text: String,
    imagePath: String?,
    done: Boolean,
    hinted: Boolean,
    sizeDp: Int,
    warp: Float,
    palette: UiPalette,
    clickable: Boolean,
    callbacks: BoardCallbacks,
) {
    val background = when {
        done -> palette.cardDone
        hinted -> palette.targetHighlight.copy(alpha = 0.28f)
        else -> palette.cardNormal
    }
    val foreground = if (done) palette.cardDoneText else palette.cardText
    val outline = if (hinted) palette.targetHighlight else palette.cardStroke
    val icon = rememberAssetBitmap(imagePath)
    val textStyle = if (text.isNotEmpty() && text.all { it.isDigit() }) {
        MaterialTheme.typography.titleLarge
    } else {
        val fontSp = BoardTextMetrics.fontSizeSp(text, sizeDp)
        MaterialTheme.typography.titleLarge.copy(fontSize = fontSp.sp, lineHeight = (fontSp * 1.14f).sp)
    }
    Surface(
        modifier = Modifier
            .size(sizeDp.dp)
            .onGloballyPositioned { coords ->
                val p = coords.localToWindow(Offset.Zero)
                val sz = coords.size
                callbacks.onCardPositioned(id, (p.x + sz.width / 2f).toInt(), (p.y + sz.height / 2f).toInt())
            },
        shape = organicShape(id, warp),
        color = background,
        border = BorderStroke(1.5.dp, outline),
        shadowElevation = 3.dp,
        onClick = { if (clickable) callbacks.onCardClick(id) },
        enabled = clickable,
    ) {
        if (icon != null) {
            // P8：图标卡——上方图标 + 下方文字标签，字号随格子尺寸收敛避免挤压图标
            val labelSp = (sizeDp * 0.14f).coerceIn(11f, 15f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Image(
                    bitmap = icon,
                    contentDescription = text,
                    modifier = Modifier.size((sizeDp * 0.40f).dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = labelSp.sp, lineHeight = (labelSp * 1.1f).sp),
                    color = foreground,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = text,
                    style = textStyle,
                    color = foreground,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PausedOverlay(vm: GameViewModel, palette: UiPalette) {
    Box(
        modifier = Modifier.fillMaxSize().background(palette.bg.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.padding(24.dp),
            shape = organicShape("pause-panel", vm.shapeWarpRatio * 0.5f),
            color = palette.cardNormal,
            border = BorderStroke(1.5.dp, palette.cardStroke),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("已暂停", style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
                Spacer(Modifier.height(8.dp))
                Text(
                    "用时与进度已保留，继续后接着当前目标点击",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.cardDoneText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                OrganicButton(
                    id = "resume-btn",
                    text = "继续训练",
                    palette = palette,
                    modifier = Modifier.fillMaxWidth(),
                    primary = true,
                ) { vm.resume() }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OrganicButton(id = "pause-restart-btn", text = "重新开始", palette = palette, modifier = Modifier.weight(1f)) {
                        vm.restart()
                    }
                    OrganicButton(id = "pause-exit-btn", text = "退出对局", palette = palette, modifier = Modifier.weight(1f)) {
                        vm.backToIdle()
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultOverlay(
    vm: GameViewModel,
    palette: UiPalette,
    s: GameSnapshot,
    best: Record?,
) {
    val hint = vm.content.sequence(s.packId, s.levelId)?.hint
    val newAchievements by vm.newAchievements.collectAsState()
    Box(
        modifier = Modifier.fillMaxSize().background(palette.bg.copy(alpha = 0.74f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.padding(24.dp),
            shape = organicShape("result-panel", vm.shapeWarpRatio * 0.5f),
            color = palette.cardNormal,
            border = BorderStroke(1.5.dp, palette.cardStroke),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("完成！", style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
                Spacer(Modifier.height(8.dp))
                Text(
                    "★".repeat(s.stars) + "☆".repeat(3 - s.stars),
                    style = MaterialTheme.typography.displaySmall,
                    color = palette.targetHighlight,
                )
                Spacer(Modifier.height(8.dp))
                val praiseKey = when (s.stars) {
                    3 -> "result_3star"
                    2 -> "result_2star"
                    else -> "result_1star"
                }
                Text(
                    vm.uiTexts[praiseKey] as? String ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.accent,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "原始用时 ${ProfilePresentation.formatSeconds(s.elapsedSec)} · 失误 ${s.errors} 次\n" +
                        "有效用时 ${ProfilePresentation.formatSeconds(s.effectiveTimeSec)}（含 +${vm.difficulty.timePenaltySec.toInt()}s/次）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.cardText,
                    textAlign = TextAlign.Center,
                )
                if (best != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "本档最佳 ${ProfilePresentation.formatSeconds(best.bestTime)} · ${best.bestStars}★ · 共 ${best.playCount} 局",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                    )
                }
                if (!hint.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "提示：$hint",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.cardDoneText,
                        textAlign = TextAlign.Center,
                    )
                }
                if (newAchievements.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "新成就：${newAchievements.joinToString("、") { it.name }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.accent,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OrganicChip(id = "replay-btn", text = "再来一局", palette = palette, active = true) {
                        vm.restart()
                    }
                    OrganicChip(id = "back-btn", text = "返回选关", palette = palette) {
                        vm.backToIdle()
                    }
                }
            }
        }
    }
}

/** P7：休息提醒浮层——连续训练到阈值后弹出一次，点「知道了」关闭，本轮不再重复。 */
@Composable
internal fun RestReminderOverlay(
    message: String,
    palette: UiPalette,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().background(palette.bg.copy(alpha = 0.80f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.padding(24.dp),
            shape = organicShape("rest-panel", 0.06f),
            color = palette.cardNormal,
            border = BorderStroke(1.5.dp, palette.cardStroke),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("休息一下", style = MaterialTheme.typography.headlineSmall, color = palette.cardText)
                Spacer(Modifier.height(8.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.cardDoneText,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                OrganicButton(
                    id = "rest-ok-btn",
                    text = "知道了",
                    palette = palette,
                    modifier = Modifier.fillMaxWidth(),
                    primary = true,
                    onClick = onDismiss,
                )
            }
        }
    }
}
