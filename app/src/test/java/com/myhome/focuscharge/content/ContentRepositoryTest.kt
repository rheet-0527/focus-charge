package com.myhome.focuscharge.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P5：注册表 → manifest → sequences 加载；单包损坏跳过不阻塞；版本门槛与字段解析。 */
class ContentRepositoryTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return dir
    }

    private fun fileSource(): AssetSource = AssetSource { path ->
        val file = File(projectRoot(), "app/src/main/assets/$path")
        if (file.isFile) file.readText(Charsets.UTF_8) else null
    }

    private fun mapSource(files: Map<String, String>): AssetSource = AssetSource { files[it] }

    private fun registry(vararg entries: Pair<String, Int>): String {
        val packs = entries.map { (id, order) ->
            mapOf(
                "pack_id" to id,
                "path" to "content_packs/$id",
                "order" to order,
                "builtin" to true,
            )
        }
        return MiniJsonHelper.stringify(mapOf("version" to "1.0.0", "packs" to packs))
    }

    private fun manifest(
        id: String,
        type: String = "static",
        category: String = "chinese",
        extra: Map<String, Any?> = emptyMap(),
    ): String {
        val base = mutableMapOf<String, Any?>(
            "pack_id" to id,
            "pack_name" to "测试包",
            "pack_version" to "1.0.0",
            "schema_version" to 1,
            "type" to type,
            "category" to category,
            "builtin" to true,
            "unlock" to mapOf("type" to "free"),
        )
        base.putAll(extra)
        return MiniJsonHelper.stringify(base)
    }

    private fun sequencesDoc(
        packId: String,
        seqs: List<Map<String, Any?>>,
        extra: Map<String, Any?> = emptyMap(),
    ): String {
        val doc = mutableMapOf<String, Any?>("schema_version" to 1, "pack_id" to packId, "sequences" to seqs)
        doc.putAll(extra)
        return MiniJsonHelper.stringify(doc)
    }

    private fun seq(id: String, vararg items: String): Map<String, Any?> =
        mapOf("id" to id, "title" to "题-$id", "difficulty" to 2, "items" to items.toList())

    @Test
    fun `真实资产按注册表顺序加载九个包且语文含三首诗`() {
        val repo = ContentRepository.load(fileSource(), "1.0.0")
        assertEquals(emptyList<LoadIssue>(), repo.issues)
        assertEquals(
            listOf(
                "pack_number", "pack_icon_seq", "pack_chinese", "pack_english",
                "pack_science_primary", "pack_grade7", "pack_grade8", "pack_grade9", "pack_ai",
            ),
            repo.packs.map { it.packId },
        )
        val number = repo.pack("pack_number")!!
        assertTrue(number.isGenerated)
        assertEquals("schulte_number", number.manifest.generator?.name)
        assertEquals(1, (number.manifest.generator?.params?.get("start") as Number).toInt())
        val chinese = repo.pack("pack_chinese")!!
        assertEquals(listOf("cn_poem_jingyesi_001", "cn_poem_chunxiao_001", "cn_poem_dengguequelou_001"),
            chinese.sequences.map { it.id })
        val jingYeSi = chinese.sequence("cn_poem_jingyesi_001")!!
        assertEquals("静夜思", jingYeSi.title)
        assertEquals(listOf("床前明月光", "疑是地上霜", "举头望明月", "低头思故乡"), jingYeSi.items.map { it.text })
        assertEquals("ink", jingYeSi.skinTag)
        assertNotNull(jingYeSi.hint)
        val grade7 = repo.pack("pack_grade7")!!
        assertEquals("stars_total", grade7.manifest.unlock["type"])
        assertEquals(30, (grade7.manifest.unlock["value"] as Number).toInt())
        // P8：英语包已填充 10 道短句排序题；icon_lib 也已填充为 27 个图标
        val english = repo.pack("pack_english")!!
        assertEquals(10, english.sequences.size)
        assertEquals("en_daily_routine_001", english.sequences.first().id)
        assertEquals("My Morning", english.sequences.first().title)
        assertEquals(27, repo.iconLibrary.icons.size)
        assertNull(repo.pack("pack_notional"))
    }

    @Test
    fun `单个包损坏只跳过该包不阻塞其他包`() {
        val files = mapOf(
            "config/content_registry.json" to registry("pack_good" to 1, "pack_bad" to 2),
            "content_packs/pack_good/manifest.json" to manifest("pack_good", type = "generated",
                extra = mapOf("generator" to mapOf("name" to "schulte_number", "params" to emptyMap<String, Any?>()))),
            "content_packs/pack_bad/manifest.json" to "{broken",
        )
        val repo = ContentRepository.load(mapSource(files), "1.0.0")
        assertEquals(listOf("pack_good"), repo.packs.map { it.packId })
        assertTrue(repo.issues.any { it.path == "content_packs/pack_bad/manifest.json" && it.reason.contains("JSON") })
    }

    @Test
    fun `静态包缺少题库文件时跳过该包`() {
        val files = mapOf(
            "config/content_registry.json" to registry("pack_good" to 1, "pack_noseq" to 2),
            "content_packs/pack_good/manifest.json" to manifest("pack_good", type = "generated",
                extra = mapOf("generator" to mapOf("name" to "schulte_number"))),
            "content_packs/pack_noseq/manifest.json" to manifest("pack_noseq"),
        )
        val repo = ContentRepository.load(mapSource(files), "1.0.0")
        assertEquals(listOf("pack_good"), repo.packs.map { it.packId })
        assertTrue(repo.issues.any { it.path.endsWith("pack_noseq/sequences.json") && it.reason.contains("不存在") })
    }

    @Test
    fun `min_app_version 按语义版本比较并跳过过低版本`() {
        val files = mapOf(
            "config/content_registry.json" to registry("pack_future" to 1),
            "content_packs/pack_future/manifest.json" to manifest("pack_future", type = "generated",
                extra = mapOf(
                    "min_app_version" to "1.10.0",
                    "generator" to mapOf("name" to "schulte_number"),
                )),
        )
        val tooOld = ContentRepository.load(mapSource(files), "1.9.0")
        assertTrue(tooOld.packs.isEmpty())
        assertTrue(tooOld.issues.any { it.reason.contains(">= 1.10.0") })
        val ok = ContentRepository.load(mapSource(files), "1.10.0")
        assertEquals(listOf("pack_future"), ok.packs.map { it.packId })
        assertEquals(emptyList<LoadIssue>(), ok.issues)
    }

    @Test
    fun `序列级坏数据只跳过坏序列`() {
        val files = mapOf(
            "config/content_registry.json" to registry("pack_x" to 1),
            "content_packs/pack_x/manifest.json" to manifest("pack_x"),
            "content_packs/pack_x/sequences.json" to sequencesDoc(
                "pack_x",
                listOf(
                    seq("ok", "甲", "乙", "丙"),
                    seq("short", "一", "二"),
                    seq("dup", "同", "同", "异"),
                    seq("ok", "重复编号", "丁", "戊"),
                ),
            ),
        )
        val repo = ContentRepository.load(mapSource(files), "1.0.0")
        val pack = repo.pack("pack_x")!!
        assertEquals(listOf("ok"), pack.sequences.map { it.id })
        assertEquals(3, repo.issues.size)
        assertTrue(repo.issues.any { it.reason.contains("3..8") })
        assertTrue(repo.issues.any { it.reason.contains("重复") })
        assertTrue(repo.issues.any { it.reason.contains("id 在包内重复") })
    }

    @Test
    fun `sequences pack_id 与 manifest 不一致时跳过整包`() {
        val files = mapOf(
            "config/content_registry.json" to registry("pack_x" to 1),
            "content_packs/pack_x/manifest.json" to manifest("pack_x"),
            "content_packs/pack_x/sequences.json" to sequencesDoc("pack_other", listOf(seq("ok", "甲", "乙", "丙"))),
        )
        val repo = ContentRepository.load(mapSource(files), "1.0.0")
        assertTrue(repo.packs.isEmpty())
        assertTrue(repo.issues.any { it.reason.contains("pack_id=pack_other") })
    }

    @Test
    fun `缺失注册表返回空仓库且记录问题`() {
        val repo = ContentRepository.load(mapSource(emptyMap()), "1.0.0")
        assertTrue(repo.packs.isEmpty())
        assertTrue(repo.issues.any { it.path == "config/content_registry.json" })
        assertTrue(repo.iconLibrary.isEmpty)
    }

    @Test
    fun `生成包缺少或未知生成器被跳过`() {
        val missing = mapOf(
            "config/content_registry.json" to registry("pack_g1" to 1),
            "content_packs/pack_g1/manifest.json" to manifest("pack_g1", type = "generated"),
        )
        val repo1 = ContentRepository.load(mapSource(missing), "1.0.0")
        assertTrue(repo1.packs.isEmpty())
        assertTrue(repo1.issues.any { it.reason.contains("缺少 generator") })

        val unknown = mapOf(
            "config/content_registry.json" to registry("pack_g2" to 1),
            "content_packs/pack_g2/manifest.json" to manifest("pack_g2", type = "generated",
                extra = mapOf("generator" to mapOf("name" to "magic_grid"))),
        )
        val repo2 = ContentRepository.load(mapSource(unknown), "1.0.0")
        assertTrue(repo2.packs.isEmpty())
        assertTrue(repo2.issues.any { it.reason.contains("不支持的生成器") })
    }

    @Test
    fun `sequence 可选字段与 icon_lib 解析`() {
        val rich = mapOf(
            "id" to "s1",
            "title" to "流程",
            "subtitle" to "按顺序点击",
            "difficulty" to 3,
            "items" to listOf(
                mapOf("text" to "第一步", "image" to "step1.png"),
                "第二步",
                "第三步",
            ),
            "item_type" to "mixed",
            "hint" to "提示语",
            "tips" to listOf("要点一", "要点二"),
            "support_disturb" to false,
            "skin_tag" to "lab",
            "preview_sec" to 6,
            "board_override" to mapOf("rows" to 2, "cols" to 2),
            "tags" to listOf("流程", "实验"),
            "source" to "测试教材",
        )
        val iconIndex = """
            {"version":"1.0.0","groups":[{"group_id":"animal","group_name":"动物","icons":[
              {"id":"cat","name":"小猫","file":"animal/cat.png"}
            ]}]}
        """.trimIndent()
        val files = mapOf(
            "config/content_registry.json" to registry("pack_x" to 1),
            "content_packs/pack_x/manifest.json" to manifest("pack_x"),
            "content_packs/pack_x/sequences.json" to sequencesDoc("pack_x", listOf(rich)),
            "icon_lib/index.json" to iconIndex,
        )
        val repo = ContentRepository.load(mapSource(files), "1.0.0")
        val seq = repo.sequence("pack_x", "s1")!!
        assertEquals("按顺序点击", seq.subtitle)
        assertEquals(3, seq.difficulty)
        assertEquals("mixed", seq.itemType)
        assertEquals("step1.png", seq.items[0].image)
        assertEquals("第二步", seq.items[1].text)
        assertEquals("提示语", seq.hint)
        assertEquals(listOf("要点一", "要点二"), seq.tips)
        assertEquals(false, seq.supportDisturb)
        assertEquals("lab", seq.skinTag)
        assertEquals(6, seq.previewSec)
        assertEquals(BoardOverride(2, 2), seq.boardOverride)
        assertEquals(listOf("流程", "实验"), seq.tags)
        assertEquals("测试教材", seq.source)
        assertEquals(1, repo.iconLibrary.icons.size)
        val icon = repo.iconLibrary.icons.first()
        assertEquals("小猫", icon.name)
        assertEquals("animal/cat.png", icon.file)
        assertEquals("animal", icon.groupId)
    }
}

/** 测试内 JSON 序列化复用生产 MiniJson，避免引入第三方依赖。 */
private object MiniJsonHelper {
    fun stringify(value: Any?): String = com.myhome.focuscharge.utils.MiniJson.stringify(value)
}
