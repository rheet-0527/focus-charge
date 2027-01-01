package com.myhome.focuscharge.core

import com.myhome.focuscharge.TestClock
import com.myhome.focuscharge.content.AssetSource
import com.myhome.focuscharge.content.ContentRepository
import com.myhome.focuscharge.content.IconLibrary
import com.myhome.focuscharge.content.LoadedPack
import com.myhome.focuscharge.content.PackManifest
import com.myhome.focuscharge.content.SequenceDef
import com.myhome.focuscharge.content.SequenceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** P5：文字题档位映射、目标/干扰卡构造与状态机闭环。 */
class SequenceRoundBuilderTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return dir
    }

    private fun mapper(): DifficultyMapper {
        val text = File(projectRoot(), "app/src/main/assets/config/difficulty_config.json").readText(Charsets.UTF_8)
        return DifficultyMapper(text)
    }

    private fun realRepo(): ContentRepository {
        val assets = File(projectRoot(), "app/src/main/assets")
        return ContentRepository.load(
            AssetSource { path ->
                val file = File(assets, path)
                if (file.isFile) file.readText(Charsets.UTF_8) else null
            },
            "1.0.0",
        )
    }

    private fun seq(
        id: String,
        items: List<String>,
        supportDisturb: Boolean = true,
        previewSec: Int? = null,
        override: com.myhome.focuscharge.content.BoardOverride? = null,
    ): SequenceDef = SequenceDef(
        id = id,
        title = "题 $id",
        difficulty = 3,
        items = items.map { SequenceItem(it) },
        supportDisturb = supportDisturb,
        previewSec = previewSec,
        boardOverride = override,
    )

    private fun pack(id: String, category: String, vararg sequences: SequenceDef): LoadedPack =
        LoadedPack(PackManifest(id, id, "1.0.0", 1, "static", category), sequences.toList())

    @Test
    fun `静夜思映射为 3x4 并补齐八张干扰卡`() {
        val repo = realRepo()
        val pack = repo.pack("pack_chinese")!!
        val sequence = pack.sequence("cn_poem_jingyesi_001")!!
        val round = SequenceRoundBuilder.build(pack, sequence, repo.packs, repo.iconLibrary, mapper(), Random(7))

        assertEquals("cn_poem_jingyesi_001", round.level.id)
        assertEquals("静夜思", round.level.name)
        assertEquals(3, round.level.rows)
        assertEquals(4, round.level.cols)
        assertEquals(12, round.level.cellCount)
        assertEquals(15.0, round.level.starTimeFastSec, 1e-9)
        assertEquals(28.0, round.level.starTimeSlowSec, 1e-9)
        assertEquals("none", round.level.disturbProfile)
        assertEquals(3, round.level.previewSec)
        assertTrue(round.level.manualStart)
        assertEquals(0, round.shortfall)

        assertEquals(listOf("t1", "t2", "t3", "t4"), round.targets.map { it.id })
        assertEquals(
            listOf("床前明月光", "疑是地上霜", "举头望明月", "低头思故乡"),
            round.targets.map { it.text },
        )
        assertTrue(round.targets.all { it.kind == CardKind.TARGET })
        assertEquals(listOf(0, 1, 2, 3), round.targets.map { it.orderIndex })

        assertEquals(8, round.distractors.size)
        assertEquals((1..8).map { "x$it" }, round.distractors.map { it.id })
        assertTrue(round.distractors.all { it.kind == CardKind.DISTRACTOR })
        val allTexts = (round.targets + round.distractors).map { it.text }
        assertEquals(12, allTexts.toSet().size)
        assertTrue(allTexts.toSet().containsAll(round.targets.map { it.text }))
        assertTrue(round.distractors.none { it.text in round.targets.map { t -> t.text } })
        assertEquals((round.targets + round.distractors).map { it.id }.toSet().size, 12)
    }

    @Test
    fun `文字题可驱动状态机通关且点干扰卡计失误`() {
        val repo = realRepo()
        val pack = repo.pack("pack_chinese")!!
        val sequence = pack.sequence("cn_poem_jingyesi_001")!!
        val round = SequenceRoundBuilder.build(pack, sequence, repo.packs, repo.iconLibrary, mapper(), Random(11))
        val clock = TestClock()
        val engine = GameEngine(clock)
        val started = engine.start(
            level = round.level,
            packId = "pack_chinese",
            targets = round.targets,
            distractors = round.distractors,
            seed = 2026,
        )
        assertEquals(GamePhase.PREVIEW, started.phase)
        assertEquals("pack_chinese", started.packId)
        assertEquals("cn_poem_jingyesi_001", started.levelId)
        assertEquals(12, started.board.size)
        assertEquals(12, started.board.map { it.id }.toSet().size)
        assertEquals(4, started.targetSequence.size)

        assertTrue(started.manualStart)
        clock.advanceSec(started.previewTotalSec + 5.0)
        assertEquals(GamePhase.PREVIEW, engine.tick().phase)
        assertEquals(GamePhase.PLAYING, engine.startPlaying().phase)

        val wrong = round.distractors.first().id
        val afterError = engine.onCardClick(wrong)
        assertEquals(1, afterError.errors)
        assertEquals(0, afterError.targetIndex)

        var current = afterError
        round.targets.forEach { current = engine.onCardClick(it.id) }
        assertEquals(GamePhase.RESULT, current.phase)
        assertEquals(4, current.targetIndex)
        assertEquals(1, current.errors)
        assertEquals(4, current.targetSequence.size)
        assertTrue(current.stars in 1..3)
    }

    @Test
    fun `干扰卡池不足时返回可用项并给出缺口`() {
        val target = seq("solo", listOf("甲", "乙", "丙", "丁"))
        val pack = pack("pack_solo", "chinese", target)
        val round = SequenceRoundBuilder.build(
            pack, target, listOf(pack), IconLibrary.EMPTY, mapper(), Random(1),
        )
        assertEquals(12, round.level.cellCount)
        assertEquals(4, round.targets.size)
        assertTrue(round.distractors.isEmpty())
        assertEquals(8, round.shortfall)
    }

    @Test
    fun `support_disturb 为 false 时档位取 none`() {
        val target = seq("no_disturb", listOf("一", "二", "三", "四", "五"), supportDisturb = false)
        val pack = pack("pack_a", "chinese", target)
        val round = SequenceRoundBuilder.build(pack, target, listOf(pack), IconLibrary.EMPTY, mapper())
        assertEquals(25, round.level.cellCount)
        assertEquals(5, round.level.rows)
        assertEquals("none", round.level.disturbProfile)
        assertEquals(20, round.shortfall)

        val withDisturb = seq("with_disturb", listOf("一", "二", "三", "四", "五"))
        val level = SequenceRoundBuilder.levelFor(withDisturb, mapper())!!
        assertEquals("light", level.disturbProfile)
    }

    @Test
    fun `board_override 与 preview_sec 覆盖映射档位`() {
        val target = seq(
            "override",
            listOf("一", "二", "三", "四", "五"),
            previewSec = 6,
            override = com.myhome.focuscharge.content.BoardOverride(4, 3),
        )
        val pack = pack("pack_a", "chinese", target)
        val round = SequenceRoundBuilder.build(pack, target, listOf(pack), IconLibrary.EMPTY, mapper())
        assertEquals(4, round.level.rows)
        assertEquals(3, round.level.cols)
        assertEquals(12, round.level.cellCount)
        assertEquals(6, round.level.previewSec)
        assertEquals(7, round.shortfall)
    }

    @Test
    fun `超过映射上限的条目无法匹配档位`() {
        val tooMany = seq("too_many", listOf("1", "2", "3", "4", "5", "6", "7", "8", "9"))
        assertNull(SequenceRoundBuilder.levelFor(tooMany, mapper()))
        val pack = pack("pack_a", "chinese", tooMany)
        var thrown = false
        try {
            SequenceRoundBuilder.build(pack, tooMany, listOf(pack), IconLibrary.EMPTY, mapper())
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }
}
