package com.myhome.focuscharge.ui

import com.myhome.focuscharge.content.LoadedPack
import com.myhome.focuscharge.content.PackManifest
import com.myhome.focuscharge.content.SequenceDef
import com.myhome.focuscharge.content.SequenceItem
import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.data.Checkin
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.Record
import com.myhome.focuscharge.data.RunEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneOffset

/** P6：首页 / 选包 / 记录页展示逻辑（纯函数，可在 JVM 直接断言）。 */
class ProfilePresentationTest {

    private fun difficulty(): DifficultyMapper {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return DifficultyMapper(File(dir, "app/src/main/assets/config/difficulty_config.json").readText())
    }

    private fun pack(
        id: String,
        name: String,
        type: String = "static",
        sequences: List<SequenceDef> = emptyList(),
        unlock: Map<String, Any?> = mapOf("type" to "free"),
    ): LoadedPack = LoadedPack(
        manifest = PackManifest(
            packId = id,
            packName = name,
            packVersion = "1.0.0",
            schemaVersion = 1,
            type = type,
            category = "test",
            unlock = unlock,
        ),
        sequences = sequences,
    )

    private fun seq(id: String, title: String) = SequenceDef(
        id = id,
        title = title,
        difficulty = 2,
        items = listOf(SequenceItem("a"), SequenceItem("b"), SequenceItem("c")),
    )

    private fun record(time: Double, stars: Int, playCount: Int = 1, errors: Int = 0) = Record(
        bestTime = time,
        bestErrors = errors,
        bestStars = stars,
        playCount = playCount,
        avgTimeLast10 = time,
        updatedAt = "2026-12-30T10:00:00Z",
    )

    private fun run(time: Double, stars: Int, at: String, errors: Int = 0) =
        RunEntry(timeSec = time, errors = errors, stars = stars, effectiveTimeSec = time, at = at)

    @Test
    fun `统计累计星数与完成局数`() {
        val profile = Profile(
            records = mapOf(
                "pack_number:warmup" to record(8.0, 3, playCount = 2),
                "pack_chinese:cn1" to record(9.0, 2, playCount = 3),
            )
        )
        assertEquals(5, ProfilePresentation.totalStars(profile))
        assertEquals(5, ProfilePresentation.totalRuns(profile))
    }

    @Test
    fun `空档案统计为零且无最近训练`() {
        val profile = Profile()
        assertEquals(0, ProfilePresentation.totalStars(profile))
        assertEquals(0, ProfilePresentation.totalRuns(profile))
        assertEquals(emptyList<RecordView>(), ProfilePresentation.recordViews(profile, emptyList(), difficulty()))
        assertEquals(emptyList<RunView>(), ProfilePresentation.recentRunViews(profile, emptyList(), difficulty()))
        assertNull(ProfilePresentation.latestRun(profile, emptyList(), difficulty()))
    }

    @Test
    fun `记录标题按包名与关卡或题目解析`() {
        val packs = listOf(
            pack("pack_number", "数字冲锋", type = "generated"),
            pack("pack_chinese", "语文", sequences = listOf(seq("cn1", "静夜思"))),
        )
        val diff = difficulty()
        assertEquals("数字冲锋 · 热身", ProfilePresentation.recordTitle("pack_number:warmup", packs, diff))
        assertEquals("语文 · 静夜思", ProfilePresentation.recordTitle("pack_chinese:cn1", packs, diff))
        assertEquals("ghost · x", ProfilePresentation.recordTitle("ghost:x", packs, diff))
        assertEquals("语文", ProfilePresentation.recordTitle("pack_chinese", packs, diff))
    }

    @Test
    fun `最佳记录按星级降序与最佳用时升序排列`() {
        val packs = listOf(
            pack("pack_number", "数字冲锋", type = "generated"),
            pack("pack_chinese", "语文", sequences = listOf(seq("cn1", "静夜思"), seq("cn2", "春晓"))),
        )
        val profile = Profile(
            records = mapOf(
                "pack_number:easy" to record(20.0, 2),
                "pack_chinese:cn1" to record(8.0, 3),
                "pack_chinese:cn2" to record(6.0, 3),
                "pack_number:hard" to record(50.0, 1),
            )
        )
        val views = ProfilePresentation.recordViews(profile, packs, difficulty())
        assertEquals(
            listOf("语文 · 春晓", "语文 · 静夜思", "数字冲锋 · 简单", "数字冲锋 · 进阶"),
            views.map { it.title },
        )
    }

    @Test
    fun `最近训练合并各关并按时间倒序截断`() {
        val packs = listOf(
            pack("pack_number", "数字冲锋", type = "generated"),
            pack("pack_chinese", "语文", sequences = listOf(seq("cn1", "静夜思"))),
        )
        val profile = Profile(
            recentRuns = mapOf(
                "pack_number:warmup" to listOf(
                    run(8.0, 3, "2026-12-30T09:00:00Z"),
                    run(7.0, 3, "2026-12-30T11:00:00Z"),
                ),
                "pack_chinese:cn1" to listOf(
                    run(6.5, 2, "2026-12-30T11:00:00.500Z"),
                    run(9.0, 1, "2026-12-30T08:00:00Z"),
                ),
            )
        )
        val diff = difficulty()
        val views = ProfilePresentation.recentRunViews(profile, packs, diff, limit = 10)
        assertEquals(
            listOf("11:00:00.500Z", "11:00:00Z", "09:00:00Z", "08:00:00Z"),
            views.map { it.run.at.substringAfter("T") },
        )
        assertEquals("语文 · 静夜思", views.first().title)
        val latest = ProfilePresentation.latestRun(profile, packs, diff)
        assertEquals(6.5, latest?.run?.timeSec)
        assertEquals(2, ProfilePresentation.recentRunViews(profile, packs, diff, limit = 2).size)
        assertEquals(emptyList<RunView>(), ProfilePresentation.recentRunViews(profile, packs, diff, limit = 0))
    }

    @Test
    fun `内容包进度生成包按档位静态包按题目统计`() {
        val diff = difficulty()
        val numberPack = pack("pack_number", "数字冲锋", type = "generated")
        val chinesePack = pack("pack_chinese", "语文", sequences = listOf(seq("cn1", "静夜思"), seq("cn2", "春晓")))
        val profile = Profile(
            records = mapOf(
                "pack_number:warmup" to record(8.0, 3),
                "pack_number:hell" to record(80.0, 2),
                "pack_chinese:cn1" to record(7.0, 3),
                "pack_chinese:cn_missing" to record(5.0, 3),
            )
        )
        val numberProgress = ProfilePresentation.packProgress(profile, numberPack, diff)
        assertEquals(2, numberProgress.played)
        assertEquals(6, numberProgress.total)
        val chineseProgress = ProfilePresentation.packProgress(profile, chinesePack, diff)
        assertEquals(1, chineseProgress.played)
        assertEquals(2, chineseProgress.total)
        val empty = ProfilePresentation.packProgress(Profile(), chinesePack, diff)
        assertEquals(0, empty.played)
        assertTrue(ProfilePresentation.packProgress(Profile(), pack("pack_english", "英语", sequences = emptyList()), diff).total == 0)
    }

    @Test
    fun `解锁条件文案覆盖全部类型`() {
        assertEquals("已解锁", ProfilePresentation.unlockHint(mapOf("type" to "free")))
        assertEquals("30★ 解锁", ProfilePresentation.unlockHint(mapOf("type" to "stars_total", "value" to 30.0)))
        assertEquals("通关 10 局解锁", ProfilePresentation.unlockHint(mapOf("type" to "clear_count", "count" to 10)))
        assertEquals("暂未开放", ProfilePresentation.unlockHint(mapOf("type" to "purchase", "sku" to "x")))
        assertEquals("暂未开放", ProfilePresentation.unlockHint(emptyMap()))
    }

    @Test
    fun `时间与用时格式化稳定`() {
        assertEquals("12-30 13:55", ProfilePresentation.formatRunAt("2026-12-30T13:55:03Z", ZoneOffset.UTC))
        assertEquals("2026-12-30", ProfilePresentation.formatRunAt("2026-12-30", ZoneOffset.UTC))
        assertEquals("8.2s", ProfilePresentation.formatSeconds(8.24))
        assertEquals("12.0s", ProfilePresentation.formatSeconds(12.0))
    }

    @Test
    fun `连续打卡展示字段可直接来自存档`() {
        val profile = Profile(checkin = Checkin(days = 3, lastDate = "2026-12-30", streak = 2))
        assertEquals(3, profile.checkin.days)
        assertEquals(2, profile.checkin.streak)
        assertEquals("2026-12-30", profile.checkin.lastDate)
    }
}
