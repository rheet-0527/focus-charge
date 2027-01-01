package com.myhome.focuscharge.core

/** 卡片种类：目标卡参与顺序点击；干扰卡只占格，不参与命中判定。 */
enum class CardKind { TARGET, DISTRACTOR }

/** 一局状态机的阶段。 */
enum class GamePhase { IDLE, PREVIEW, COUNTDOWN, PLAYING, PAUSED, RESULT }

/** 一次性事件类型，UI 依据 seq 去重后触发震动与音效。 */
enum class GameEventType { PREVIEW_START, COUNTDOWN_TICK, PLAY_START, HIT, ERROR, HINT, FINISH }

/** 棋盘上的一张卡片；数字模式 id 为 t1..tN，文字模式为 sequence 条目 id。 */
data class CardItem(
    val id: String,
    val text: String,
    val imagePath: String? = null,
    val kind: CardKind = CardKind.TARGET,
    val orderIndex: Int = -1,
)

/** 供 UI 消费的一次性事件；seq 单调递增，避免重组时重复播反馈。 */
data class GameEvent(val seq: Int, val type: GameEventType, val cardId: String? = null)

/** 核心层对外发布的不可变快照；UI 只订阅它，不直接改核心状态。 */
data class GameSnapshot(
    val phase: GamePhase,
    val packId: String,
    val levelId: String,
    val levelName: String,
    val rows: Int,
    val cols: Int,
    val disturbProfile: String,
    val targetSequence: List<CardItem>,
    val board: List<CardItem>,
    val targetIndex: Int,
    val elapsedSec: Double,
    val errors: Int,
    val hintsLeft: Int,
    val occupiedCellIds: Set<String>,
    val previewTotalSec: Double,
    val previewRemainingSec: Double,
    val previewClamped: Boolean,
    val countdownSec: Int,
    val stars: Int,
    val effectiveTimeSec: Double,
    val hintTargetId: String? = null,
    val manualStart: Boolean = false,
    val lastEvent: GameEvent? = null,
) {
    val isFinished: Boolean get() = phase == GamePhase.RESULT
}

/** 难度档位配置，字段一一对应 difficulty_config.json.levels。 */
data class LevelConfig(
    val id: String,
    val name: String,
    val rows: Int,
    val cols: Int,
    val cellCount: Int,
    val starTimeFastSec: Double,
    val starTimeSlowSec: Double,
    val disturbProfile: String,
    val previewSec: Int,
    /** 学习类题目：进入后停留在预览，等用户点「开始」再进入 PLAYING，不自动倒计时。 */
    val manualStart: Boolean = false,
) {
    init {
        require(rows > 0 && cols > 0 && cellCount > 0) { "行列与格子数必须为正数" }
        require(starTimeFastSec <= starTimeSlowSec) { "三星阈值不能大于二星阈值" }
    }

    val starTime: Pair<Double, Double> get() = starTimeFastSec to starTimeSlowSec
}

/** 解锁条件；purchase 在 V1.0 一律视为未解锁。 */
data class UnlockRule(val type: String, val packId: String = "", val count: Int = 0, val value: Int = 0)
