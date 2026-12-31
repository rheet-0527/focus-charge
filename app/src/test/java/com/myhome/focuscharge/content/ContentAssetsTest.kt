package com.myhome.focuscharge.content

import com.myhome.focuscharge.core.CardKind
import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.core.SequenceRoundBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * P8：守护正式内容包与 icon_lib 题库——全部静态包非空、真实仓库零加载问题、
 * 每道题都能铺满棋盘（无干扰卡缺口）、AI 通识覆盖 llm-radar 的 15 个方向、图标题透传 imagePath。
 */
class ContentAssetsTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return dir
    }

    private fun assetsDir(): File = File(projectRoot(), "app/src/main/assets")

    private fun repo(): ContentRepository {
        val assets = assetsDir()
        return ContentRepository.load(
            AssetSource { path ->
                val file = File(assets, path)
                if (file.isFile) file.readText(Charsets.UTF_8) else null
            },
            "1.0.0",
        )
    }

    private fun mapper(): DifficultyMapper =
        DifficultyMapper(File(assetsDir(), "config/difficulty_config.json").readText(Charsets.UTF_8))

    private val expectedStaticPacks = listOf(
        "pack_icon_seq", "pack_chinese", "pack_english", "pack_science_primary",
        "pack_grade7", "pack_grade8", "pack_grade9", "pack_ai",
    )

    @Test
    fun `正式资产加载 9 个包零问题且 icon_lib 有 27 个图标`() {
        val repo = repo()
        assertTrue("内容加载出现 issues: ${repo.issues}", repo.issues.isEmpty())
        assertEquals(9, repo.packs.size)
        assertEquals(27, repo.iconLibrary.icons.size)
        assertEquals(4, repo.iconLibrary.icons.map { it.groupId }.toSet().size)
        repo.iconLibrary.icons.forEach { icon ->
            assertTrue("图标文件缺失: ${icon.file}", File(assetsDir(), "icon_lib/${icon.file}").isFile)
            assertTrue("图标名称不能为空", icon.name.isNotBlank())
        }
    }

    @Test
    fun `所有静态包非空且合计 81 道题`() {
        val repo = repo()
        expectedStaticPacks.forEach { pid ->
            val pack = repo.pack(pid)
            assertNotNull("缺少内容包 $pid", pack)
            assertTrue("$pid 题库为空", pack!!.sequences.isNotEmpty())
        }
        val total = repo.packs.filter { it.isStatic }.sumOf { it.sequences.size }
        assertEquals(81, total)
        val ai = repo.pack("pack_ai")!!
        assertEquals(30, ai.sequences.size)
    }

    @Test
    fun `AI 通识题目覆盖 llm-radar 十五个方向并含存储与内存生态`() {
        val repo = repo()
        val ai = repo.pack("pack_ai")!!
        val directions = listOf(
            "大模型基础", "显存与硬件", "部署架构", "算子优化", "并发与容量", "模型调优",
            "稳定性排障", "数据处理实战", "RAG与检索实战", "知识库与推理", "提示词工程",
            "Agent与智能体", "多模态", "推荐系统", "评估与监控",
        )
        val covered = ai.sequences.flatMap { it.tags }.toSet()
        val missing = directions.filter { it !in covered }
        assertTrue("AI 通识缺少方向: $missing", missing.isEmpty())
        val storage = ai.sequences.filter { it.id.startsWith("ai_storage_") }
        val legacy = ai.sequences.filterNot { it.id.startsWith("ai_storage_") }
        assertEquals("llm-radar 十五方向题应为 20 道", 20, legacy.size)
        assertEquals("存储与内存生态题应为 10 道", 10, storage.size)
        legacy.forEach { seq ->
            assertTrue("${seq.id} 缺少 llm-radar 来源标注", seq.source?.startsWith("llm-radar 知识点") == true)
        }
        storage.forEach { seq ->
            assertTrue(
                "${seq.id} 缺少 AI 通识课来源标注",
                seq.source?.startsWith("AI 通识课·存储与内存生态") == true,
            )
            assertTrue("${seq.id} 缺少「存储与内存」标签", "存储与内存" in seq.tags)
        }
        ai.sequences.forEach { seq ->
            assertTrue("${seq.id} 题量应在 4..6 之间", seq.items.size in 4..6)
        }
        val ids = ai.sequences.map { it.id }
        assertEquals("AI 题目 id 不能重复", ids.size, ids.toSet().size)
    }

    @Test
    fun `图标序列每项都有 icon_lib 图片且轮次透传 imagePath`() {
        val repo = repo()
        val pack = repo.pack("pack_icon_seq")!!
        assertTrue(pack.sequences.isNotEmpty())
        pack.sequences.forEach { seq ->
            assertEquals("image", seq.itemType)
            seq.items.forEach { item ->
                val image = item.image
                assertNotNull("${seq.id} 缺 image", image)
                assertTrue("${seq.id} image 应位于 icon_lib: $image", image!!.startsWith("icon_lib/"))
                assertTrue("${seq.id} 图片不存在: $image", File(assetsDir(), image).isFile)
            }
        }
        val seq = pack.sequence("icon_life_plant_001")!!
        val round = SequenceRoundBuilder.build(pack, seq, repo.packs, repo.iconLibrary, mapper(), Random(42))
        assertEquals(5, round.targets.size)
        assertEquals(25, round.level.cellCount)
        assertEquals(0, round.shortfall)
        assertTrue(round.targets.all { it.kind == CardKind.TARGET && it.imagePath?.startsWith("icon_lib/") == true })
        assertEquals("种子", round.targets.first().text)
        assertEquals("icon_lib/life/seed.png", round.targets.first().imagePath)
        // 干扰卡来自包内其他题与 icon_lib，全部带可直接渲染的图片路径
        assertEquals(20, round.distractors.size)
        assertTrue(round.distractors.all { it.imagePath?.startsWith("icon_lib/") == true })
        val allTexts = (round.targets + round.distractors).map { it.text }
        assertEquals(25, allTexts.toSet().size)
    }

    @Test
    fun `所有静态题都能铺满棋盘且目标不重复`() {
        val repo = repo()
        val mapper = mapper()
        var checked = 0
        repo.packs.filter { it.isStatic }.forEach { pack ->
            pack.sequences.forEach { seq ->
                val round = SequenceRoundBuilder.build(pack, seq, repo.packs, repo.iconLibrary, mapper, Random(42))
                assertEquals("${pack.packId}:${seq.id} 干扰卡不足", 0, round.shortfall)
                assertEquals("${pack.packId}:${seq.id} 棋盘格数", round.level.cellCount, round.targets.size + round.distractors.size)
                val texts = (round.targets + round.distractors).map { it.text }
                assertEquals("${pack.packId}:${seq.id} 卡片文本重复", round.level.cellCount, texts.toSet().size)
                val ids = (round.targets + round.distractors).map { it.id }
                assertEquals("${pack.packId}:${seq.id} 卡片 id 重复", round.level.cellCount, ids.toSet().size)
                checked += 1
            }
        }
        assertEquals(81, checked)
    }
}
