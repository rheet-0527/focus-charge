package com.myhome.focuscharge.core

import com.myhome.focuscharge.content.DistractorPicker
import com.myhome.focuscharge.content.IconLibrary
import com.myhome.focuscharge.content.LoadedPack
import com.myhome.focuscharge.content.SequenceDef
import kotlin.random.Random

/** 一条文字题构造完成的对局输入：档位映射结果 + 目标卡 + 干扰卡。 */
data class TextRound(
    val level: LevelConfig,
    val targets: List<CardItem>,
    val distractors: List<CardItem>,
) {
    /** 因干扰卡池不足而留空的格数；> 0 时由上层记录告警。 */
    val shortfall: Int get() = (level.cellCount - targets.size - distractors.size).coerceAtLeast(0)
}

/**
 * 文字模式回合构造（纯 Kotlin）：
 * items 数量经 difficulty_config.text_mapping 映射档位，board_override 可覆盖行列；
 * 目标 id 固定 t1..tN，干扰卡 id 固定 x1..xM，确保与棋盘洗牌、点击校验和 E2E 坐标日志一致。
 */
object SequenceRoundBuilder {
    fun levelFor(sequence: SequenceDef, mapper: DifficultyMapper): LevelConfig? {
        val base = mapper.levelForTextItems(sequence.items.size) ?: return null
        val rows = sequence.boardOverride?.rows ?: base.rows
        val cols = sequence.boardOverride?.cols ?: base.cols
        if (rows <= 0 || cols <= 0 || rows * cols < sequence.items.size) return null
        return LevelConfig(
            id = sequence.id,
            name = sequence.title,
            rows = rows,
            cols = cols,
            cellCount = rows * cols,
            starTimeFastSec = base.starTimeFastSec,
            starTimeSlowSec = base.starTimeSlowSec,
            disturbProfile = if (sequence.supportDisturb) base.disturbProfile else "none",
            previewSec = sequence.previewSec ?: base.previewSec,
            manualStart = true,
        )
    }

    fun build(
        pack: LoadedPack,
        sequence: SequenceDef,
        allPacks: List<LoadedPack>,
        iconLibrary: IconLibrary,
        mapper: DifficultyMapper,
        random: Random = Random.Default,
    ): TextRound {
        val level = requireNotNull(levelFor(sequence, mapper)) {
            "无法为序列 ${sequence.id} 匹配棋盘规格（items=${sequence.items.size}）"
        }
        val targets = sequence.items.mapIndexed { index, item ->
            CardItem(
                id = "t${index + 1}",
                text = item.text,
                imagePath = item.image,
                kind = CardKind.TARGET,
                orderIndex = index,
            )
        }
        val need = (level.cellCount - targets.size).coerceAtLeast(0)
        val picked = DistractorPicker.pick(
            targetTexts = sequence.items.map { it.text }.toSet(),
            currentPack = pack,
            allPacks = allPacks,
            iconLibrary = iconLibrary,
            count = need,
            random = random,
        )
        val distractors = picked.mapIndexed { index, candidate ->
            CardItem(
                id = "x${index + 1}",
                text = candidate.text,
                imagePath = candidate.imagePath,
                kind = CardKind.DISTRACTOR,
                orderIndex = -1,
            )
        }
        return TextRound(level = level, targets = targets, distractors = distractors)
    }
}
