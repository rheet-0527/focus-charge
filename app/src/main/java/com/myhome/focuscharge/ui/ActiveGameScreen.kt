package com.myhome.focuscharge.ui

import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myhome.focuscharge.BuildConfig
import com.myhome.focuscharge.core.BoardLayoutStyle
import com.myhome.focuscharge.core.CardItem
import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import com.myhome.focuscharge.core.ShapeStyle
import com.myhome.focuscharge.core.VoronoiCell
import com.myhome.focuscharge.core.VoronoiGeometry
import com.myhome.focuscharge.core.VoronoiHitTest
import com.myhome.focuscharge.core.VoronoiMorph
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
        layout.cellDp, layout.gapDp, layout.boardWidthDp, vm.boardLayoutStyle,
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
            layoutStyle = vm.boardLayoutStyle,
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
                        if (s.manualStart) {
                            Text(
                                "看完顺序后点击开始",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.cardDoneText,
                            )
                            Spacer(Modifier.height(4.dp))
                            OrganicButton(
                                id = "preview-start-btn",
                                text = "开始",
                                palette = palette,
                                modifier = Modifier.width(140.dp),
                                primary = true,
                            ) { vm.startPlaying() }
                        } else if (s.countdownSec > 0) {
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

            // 棋盘：cellDp 恒 >= minCellDp，超宽/超高时双向滚动；卡片视觉轮廓随 ShapeStyle 变化，热区仍为正方形
            BoardGrid(
                ui = boardUi,
                palette = palette,
                callbacks = callbacks,
                warp = vm.shapeWarpRatio,
                style = vm.shapeStyle,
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
    val layoutStyle: BoardLayoutStyle,
)

@Composable
private fun BoardGrid(
    ui: BoardUi,
    palette: UiPalette,
    callbacks: BoardCallbacks,
    warp: Float,
    style: ShapeStyle,
    hScroll: ScrollState,
    vScroll: ScrollState,
) {
    // P13：不规则拼圆走 Voronoi 分支；其余排布风格按锚点放置
    if (ui.layoutStyle == BoardLayoutStyle.VORONOI) {
        VoronoiBoardGrid(
            ui = ui,
            palette = palette,
            callbacks = callbacks,
            hScroll = hScroll,
            vScroll = vScroll,
        )
        return
    }

    // P13：按棋盘排布风格计算每格锚点坐标（方阵 / 圆环 / 蜂巢 / 花瓣），卡片中心落在锚点上
    val anchors = remember(ui.layoutStyle, ui.rows, ui.cols, ui.cellDp, ui.gapDp) {
        BoardAnchors.compute(ui.layoutStyle, ui.rows, ui.cols, ui.cellDp.toFloat(), ui.gapDp.toFloat())
    }
    val (points, boardW, boardH) = anchors
    val contentW = boardW.toInt().coerceAtLeast(ui.cellDp)
    val contentH = boardH.toInt().coerceAtLeast(ui.cellDp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(hScroll)
            .verticalScroll(vScroll),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .width(contentW.dp)
                .height(contentH.dp)
                .padding(bottom = 24.dp),
        ) {
            ui.board.forEachIndexed { index, card ->
                val anchor = points.getOrNull(index) ?: return@forEachIndexed
                // 卡片左上角 = 锚点中心 - 半格；仍用 size(cellDp) 保持正方形热区与判定不变
                Box(
                    modifier = Modifier
                        .offset(
                            x = (anchor.first - ui.cellDp / 2f).dp,
                            y = (anchor.second - ui.cellDp / 2f).dp,
                        )
                        .size(ui.cellDp.dp),
                ) {
                    OrganicBoardCard(
                        id = card.id,
                        text = card.text,
                        imagePath = card.imagePath,
                        done = card.id in ui.occupied,
                        hinted = ui.hintTargetId == card.id,
                        sizeDp = ui.cellDp,
                        warp = warp,
                        style = style,
                        palette = palette,
                        clickable = ui.playing && card.id !in ui.occupied,
                        callbacks = callbacks,
                    )
                }
            }
        }
    }
}

/** P15：方阵 → 拼圆过渡时长（ms）；远小于最短预览 4s，进入对局时动画已收尾、坐标稳定。 */
private const val MORPH_DURATION_MS = 620

/**
 * P18：等面积六边形蜂窝拼圆的棋盘。每块都是全等正六边形，按同心环均匀拼成圆形轮廓，
 * 大小完全一致、边缘无碎块；数字放在每块形心，块间留统一细缝。
 *
 * P15：棋盘首次出现时先以规整方阵呈现，再在 [MORPH_DURATION_MS] 内聚拢成蜂窝拼圆
 * （中心从方阵格中心移到形心、每个顶点从正方形边界半径过渡到多边形半径）；
 * 点击命中按「点落在哪块多边形内」统一判定（[VoronoiHitTest]），缝隙与外圈圆弧
 * 退化到最近形心，上报坐标仍是形心。
 */
@Composable
private fun VoronoiBoardGrid(
    ui: BoardUi,
    palette: UiPalette,
    callbacks: BoardCallbacks,
    hScroll: ScrollState,
    vScroll: ScrollState,
) {
    val n = ui.board.size
    // 圆直径取屏幕可用尺寸的 0.78 倍（留边距），保证整圆完整落在屏幕内
    val config = LocalConfiguration.current
    val diameterDp = (minOf(config.screenWidthDp, config.screenHeightDp) * 0.78f).coerceAtLeast(80f)
    // 按当前棋盘生成确定性分割（同一 board 尺寸/种子复现）
    val voronoi = remember(n, diameterDp) {
        VoronoiGeometry.partition(n, diameterDp, seed = n * 31 + ui.cols)
    }
    // P15：过渡起点——居中于圆容器的方阵（方阵超过圆直径时整体等比缩小，起点不越界）
    val grid = remember(ui.rows, ui.cols, ui.cellDp, ui.gapDp, diameterDp) {
        VoronoiMorph.gridLayout(ui.rows, ui.cols, ui.cellDp.toFloat(), ui.gapDp.toFloat(), diameterDp)
    }
    // 预计算每块多边形的极坐标顶点，逐帧只做半径与位置插值
    val polars = remember(voronoi) { voronoi.cells.map { VoronoiMorph.polarOf(it) } }
    // P15：首次组合（进入对局 / 主题切到拼圆）从方阵聚拢成拼圆；之后点击/计时等重组保持终态
    val morph = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        morph.snapTo(0f)
        morph.animateTo(1f, tween(durationMillis = MORPH_DURATION_MS, easing = FastOutSlowInEasing))
    }
    val progress = morph.value
    val currentUi by rememberUpdatedState(ui)
    val currentCallbacks by rememberUpdatedState(callbacks)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(hScroll)
            .verticalScroll(vScroll),
        contentAlignment = Alignment.Center,
    ) {
        // 统一大画布：直径 diameter 的方形容器，多边形坐标相对它绝对定位。
        // P15：点击命中改为「点落在哪块多边形内」统一判定（原来的正方形热区在 12 块时相互
        // 重叠，命中只取决于绘制顺序，会点中相邻块判失误）。
        Box(
            modifier = Modifier
                .size(voronoi.diameter.dp)
                .pointerInput(voronoi) {
                    detectTapGestures { offset ->
                        val u = currentUi
                        if (!u.playing) return@detectTapGestures
                        val index = VoronoiHitTest.find(
                            voronoi.cells,
                            offset.x / density,
                            offset.y / density,
                            maxDistance = diameterDp * 0.16f,
                        )
                        val card = u.board.getOrNull(index) ?: return@detectTapGestures
                        if (card.id !in u.occupied) currentCallbacks.onCardClick(card.id)
                    }
                },
        ) {
            // 柔和圆形底晕：藏在蜂窝簇后方，衬托整体圆形感而不再露出空 crescent
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = palette.cardDone.copy(alpha = 0.12f * progress),
                    radius = size.minDimension * 0.40f,
                    center = center,
                )
            }
            // 所有块的多边形画在同一个 Canvas 上（绝对坐标，scale = size/diameter）
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sx = size.width / diameterDp
                val sy = size.height / diameterDp
                ui.board.forEachIndexed { index, card ->
                    val cell = voronoi.cells.getOrNull(index) ?: return@forEachIndexed
                    val polar = polars.getOrNull(index) ?: return@forEachIndexed
                    val from = grid.centers.getOrNull(index) ?: cell.centroid
                    val done = card.id in ui.occupied
                    val hinted = ui.hintTargetId == card.id
                    val fill = when {
                        done -> palette.cardDone
                        hinted -> palette.targetHighlight.copy(alpha = 0.5f)
                        else -> palette.cardNormal
                    }
                    val stroke = if (hinted) palette.targetHighlight else palette.cardStroke
                    val pts = VoronoiMorph.vertices(polar, from, grid.cell, progress)
                    val path = Path()
                    pts.forEachIndexed { i, p ->
                        val x = p.first * sx
                        val y = p.second * sy
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, color = fill)
                    drawPath(path, color = stroke, style = Stroke(width = 1.2f))
                }
            }
            // 每个块：数字 Text 定位到中心（随过渡从方阵格中心移到形心）+ 上报中心坐标
            ui.board.forEachIndexed { index, card ->
                val cell = voronoi.cells.getOrNull(index) ?: return@forEachIndexed
                val polar = polars.getOrNull(index) ?: return@forEachIndexed
                val from = grid.centers.getOrNull(index) ?: cell.centroid
                val at = VoronoiMorph.center(polar, from, progress)
                val done = card.id in ui.occupied
                val foreground = if (done) palette.cardDoneText else palette.cardText
                // 块内文本框限制在多边形内切圆内，长文本/图标不越界串到相邻块
                val cellSizeDp = remember(cell) { voronoiCellSizeDp(cell) }
                val hotSize = cellSizeDp.coerceAtLeast(34f)
                val icon = rememberAssetBitmap(card.imagePath)
                Box(
                    modifier = Modifier
                        .size(hotSize.dp)
                        .offset(
                            x = (at.first - hotSize / 2f).dp,
                            y = (at.second - hotSize / 2f).dp,
                        )
                        .onGloballyPositioned { coords ->
                            val p = coords.localToWindow(Offset.Zero)
                            callbacks.onCardPositioned(
                                card.id,
                                (p.x + coords.size.width / 2f).toInt(),
                                (p.y + coords.size.height / 2f).toInt(),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        val iconDp = (cellSizeDp * 0.46f).coerceIn(18f, 46f)
                        val labelSp = (cellSizeDp * 0.16f).coerceIn(9f, 13f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                bitmap = icon,
                                contentDescription = card.text,
                                modifier = Modifier.size(iconDp.dp),
                                contentScale = ContentScale.Fit,
                            )
                            Text(
                                text = card.text,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = labelSp.sp,
                                    lineHeight = (labelSp * 1.1f).sp,
                                ),
                                color = foreground,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                            )
                        }
                    } else {
                        val isNumber = card.text.isNotEmpty() && card.text.all { it.isDigit() }
                        val fontSp = if (isNumber) 20f else BoardTextMetrics.fontSizeSp(card.text, cellSizeDp.toInt())
                        Text(
                            text = card.text,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = fontSp.sp,
                                lineHeight = (fontSp * 1.12f).sp,
                            ),
                            color = foreground,
                            textAlign = TextAlign.Center,
                            maxLines = if (isNumber) 1 else 3,
                        )
                    }
                }
            }
        }
    }
}

/** 多边形内切圆直径（相对中心的最小边长距离的两倍），用于约束块内文字/图标尺寸。 */
private fun voronoiCellSizeDp(cell: VoronoiCell): Float {
    val (cx, cy) = cell.centroid
    val pts = cell.polygon
    if (pts.size < 3) return 32f
    var best = Float.MAX_VALUE
    for (i in pts.indices) {
        val ax = pts[i].first
        val ay = pts[i].second
        val bx = pts[(i + 1) % pts.size].first
        val by = pts[(i + 1) % pts.size].second
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq <= 1e-6f) 0f else (((cx - ax) * dx + (cy - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val px = ax + t * dx
        val py = ay + t * dy
        val d = kotlin.math.hypot((cx - px).toDouble(), (cy - py).toDouble()).toFloat()
        if (d < best) best = d
    }
    return (best * 2f).coerceAtLeast(24f)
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
    style: ShapeStyle,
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
        shape = shapeFor(style, id, warp),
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
