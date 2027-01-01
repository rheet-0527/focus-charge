package com.myhome.focuscharge.core

import com.myhome.focuscharge.utils.Clock
import com.myhome.focuscharge.utils.GameTimer
import kotlin.math.ceil
import kotlin.random.Random

/**
 * 序列点击玩法的纯 Kotlin 状态机，不引用 android.*，可在 JVM 单测中直接驱动。
 * 阶段流转：IDLE -> PREVIEW -> (COUNTDOWN 叠加在预览末 3 秒) -> PLAYING -> RESULT，
 * PLAYING 可 PAUSED 往返。预览与倒数不计入成绩用时；计时从 PLAYING 开始。
 */
class GameEngine(
    private val clock: Clock,
    private val timePenaltySec: Double = 2.0,
    private val hintsPerGame: Int = 2,
    private val previewReminder: Boolean = true,
    private val minPreviewSec: Double = 4.0,
    private val random: Random = Random.Default,
) {
    private val timer = GameTimer(clock)

    private var phase = GamePhase.IDLE
    private var level: LevelConfig? = null
    private var packId = ""
    private var targetSequence: List<CardItem> = emptyList()
    private var board: List<CardItem> = emptyList()
    private var targetIndex = 0
    private var errors = 0
    private var hintsLeft = hintsPerGame
    private var occupiedCellIds: Set<String> = emptySet()
    private var hintTargetId: String? = null
    private var eventSeq = 0
    private var lastEvent: GameEvent? = null

    private var phaseStartMs = 0L
    private var previewTotalSec = 0.0
    private var previewRemainingSec = 0.0
    private var previewClamped = false
    private var countdownSec = 0
    private var finalElapsedSec = 0.0
    private var finalEffectiveSec = 0.0
    private var finalStars = 0

    /**
     * 开一局。数字模式默认生成 1..cellCount；文字模式可传入 targets 与 distractors。
     * seed 用于 E2E 与单测复现同一棋盘；不传时用注入的随机源。
     */
    fun start(
        level: LevelConfig,
        packId: String = "pack_number",
        targets: List<CardItem>? = null,
        distractors: List<CardItem> = emptyList(),
        seed: Int? = null,
    ): GameSnapshot {
        require(targets == null || targets.isNotEmpty()) { "目标序列不能为空" }
        val effectiveTargets = targets ?: BoardGenerator.numberTargets(level.cellCount)
        val rng = if (seed == null) random else Random(seed)
        this.level = level
        this.packId = packId
        this.targetSequence = effectiveTargets
        this.board = BoardGenerator.buildBoard(effectiveTargets, distractors, rng)
        require(board.size <= level.rows * level.cols) { "棋盘卡片数超过档位格数" }
        this.targetIndex = 0
        this.errors = 0
        this.hintsLeft = hintsPerGame
        this.occupiedCellIds = emptySet()
        this.hintTargetId = null
        this.previewClamped = level.previewSec.toDouble() < minPreviewSec
        this.previewTotalSec = maxOf(level.previewSec.toDouble(), minPreviewSec)
        this.previewRemainingSec = previewTotalSec
        this.countdownSec = 0
        this.finalElapsedSec = 0.0
        this.finalEffectiveSec = 0.0
        this.finalStars = 0
        this.phaseStartMs = clock.nowMillis()
        this.phase = GamePhase.PREVIEW
        timer.reset()
        emit(GameEventType.PREVIEW_START)
        return snapshot()
    }

    /** 驱动预览、倒数与计时；UI 每帧或定时调用。IDLE 与无档位时直接返回当前快照。 */
    fun tick(): GameSnapshot {
        if (phase == GamePhase.IDLE || level == null) return snapshot()
        when (phase) {
            GamePhase.PREVIEW, GamePhase.COUNTDOWN -> {
                // 学习类关卡：预览阶段停在原地，不自动倒计时，等用户点「开始」
                if (phase == GamePhase.PREVIEW && level?.manualStart == true) return snapshot()
                val elapsed = (clock.nowMillis() - phaseStartMs) / 1000.0
                val remaining = (previewTotalSec - elapsed).coerceAtLeast(0.0)
                previewRemainingSec = remaining
                if (remaining <= 0.0) {
                    countdownSec = 0
                    phase = GamePhase.PLAYING
                    timer.start()
                    emit(GameEventType.PLAY_START)
                } else if (previewReminder && remaining <= 3.0) {
                    val next = ceil(remaining).toInt().coerceIn(1, 3)
                    if (phase != GamePhase.COUNTDOWN || countdownSec != next) {
                        phase = GamePhase.COUNTDOWN
                        countdownSec = next
                        emit(GameEventType.COUNTDOWN_TICK)
                    }
                } else {
                    phase = GamePhase.PREVIEW
                    countdownSec = 0
                }
            }
            else -> Unit
        }
        if (phase == GamePhase.PLAYING) tickPlayClock()
        return snapshot()
    }

    /** 学习类关卡由「开始」按钮触发：预览结束进入 PLAYING 并开始计时。 */
    fun startPlaying(): GameSnapshot {
        if (phase != GamePhase.PREVIEW || level?.manualStart != true) return snapshot()
        countdownSec = 0
        previewRemainingSec = 0.0
        phase = GamePhase.PLAYING
        timer.start()
        emit(GameEventType.PLAY_START)
        return snapshot()
    }

    /**
     * 退出对局：把引擎完整复位到 IDLE（清空档位、棋盘、计时与最后事件）。
     * 仅重置 ViewModel 的快照而不复位引擎时，残留的 tick 循环会把 PLAYING 快照写回，导致对局「回弹」。
     */
    fun reset(): GameSnapshot {
        phase = GamePhase.IDLE
        level = null
        packId = ""
        targetSequence = emptyList()
        board = emptyList()
        targetIndex = 0
        errors = 0
        hintsLeft = hintsPerGame
        occupiedCellIds = emptySet()
        hintTargetId = null
        lastEvent = null
        phaseStartMs = 0L
        previewTotalSec = 0.0
        previewRemainingSec = 0.0
        previewClamped = false
        countdownSec = 0
        finalElapsedSec = 0.0
        finalEffectiveSec = 0.0
        finalStars = 0
        timer.reset()
        return snapshot()
    }

    /** 点击棋盘卡片；仅 PLAYING 生效，命中推进目标，失误计入 errors + 惩罚。 */
    fun onCardClick(cardId: String): GameSnapshot {
        if (phase != GamePhase.PLAYING) return snapshot()
        tickPlayClock()
        val outcome = ClickValidator.validate(cardId, targetIndex, targetSequence)
        hintTargetId = null
        if (outcome.hit) {
            occupiedCellIds += cardId
            targetIndex += 1
            emit(GameEventType.HIT, cardId)
            if (outcome.finished) finish()
        } else {
            errors += 1
            emit(GameEventType.ERROR, cardId)
        }
        return snapshot()
    }

    /** 提示：高亮当前目标卡片，不额外扣星；次数用尽则不生效。 */
    fun useHint(): GameSnapshot {
        if (phase != GamePhase.PLAYING || hintsLeft <= 0) return snapshot()
        hintsLeft -= 1
        hintTargetId = targetSequence.getOrNull(targetIndex)?.id
        emit(GameEventType.HINT, hintTargetId)
        return snapshot()
    }

    fun pause(): GameSnapshot {
        if (phase == GamePhase.PLAYING) {
            timer.pause()
            phase = GamePhase.PAUSED
        }
        return snapshot()
    }

    fun resume(): GameSnapshot {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
            timer.resume()
        }
        return snapshot()
    }

    private fun tickPlayClock() {
        val current = timer.elapsedSec()
        finalElapsedSec = current
        finalEffectiveSec = StarCalculator.effectiveTime(current, errors, timePenaltySec)
        level?.let { finalStars = StarCalculator.stars(finalEffectiveSec, it.starTime) }
    }

    private fun finish() {
        timer.pause()
        phase = GamePhase.RESULT
        countdownSec = 0
        previewRemainingSec = 0.0
        tickPlayClock()
        emit(GameEventType.FINISH)
    }

    private fun emit(type: GameEventType, cardId: String? = null) {
        eventSeq += 1
        lastEvent = GameEvent(eventSeq, type, cardId)
    }

    fun snapshot(): GameSnapshot {
        val cfg = level
        return GameSnapshot(
            phase = phase,
            packId = packId,
            levelId = cfg?.id ?: "",
            levelName = cfg?.name ?: "",
            rows = cfg?.rows ?: 0,
            cols = cfg?.cols ?: 0,
            disturbProfile = cfg?.disturbProfile ?: "none",
            targetSequence = targetSequence,
            board = board,
            targetIndex = targetIndex,
            elapsedSec = finalElapsedSec,
            errors = errors,
            hintsLeft = hintsLeft,
            occupiedCellIds = occupiedCellIds,
            previewTotalSec = previewTotalSec,
            previewRemainingSec = previewRemainingSec,
            previewClamped = previewClamped,
            countdownSec = countdownSec,
            stars = if (phase == GamePhase.RESULT) finalStars else 0,
            effectiveTimeSec = finalEffectiveSec,
            hintTargetId = hintTargetId,
            manualStart = cfg?.manualStart ?: false,
            lastEvent = lastEvent,
        )
    }
}
