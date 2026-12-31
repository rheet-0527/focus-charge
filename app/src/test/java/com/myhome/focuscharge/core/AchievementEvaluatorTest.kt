package com.myhome.focuscharge.core

import com.myhome.focuscharge.data.Checkin
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P7：成就 7 类条件的边界求值与「只发一次」语义。 */
class AchievementEvaluatorTest {

    private fun realDefs(): List<AchievementDef> {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return AchievementEvaluator.parse(
            File(dir, "app/src/main/assets/config/achievement_config.json").readText()
        )
    }

    private fun record(stars: Int = 0, playCount: Int = 1) = Record(
        bestTime = 20.0,
        bestErrors = 0,
        bestStars = stars,
        playCount = playCount,
        avgTimeLast10 = 20.0,
        updatedAt = "2026-12-30",
    )

    private fun profile(
        records: Map<String, Record> = emptyMap(),
        streak: Int = 0,
        achievements: Map<String, String> = emptyMap(),
    ) = Profile(records = records, checkin = Checkin(days = streak, lastDate = "", streak = streak), achievements = achievements)

    private fun outcome(
        packId: String = "pack_number",
        levelId: String = "warmup",
        cellCount: Int = 12,
        stars: Int = 3,
        errors: Int = 0,
        disturbProfile: String = "none",
        disturbEnabled: Boolean = true,
    ) = RunOutcome(packId, levelId, cellCount, stars, errors, disturbProfile, disturbEnabled)

    @Test
    fun `真实配置解析出 6 条成就并保留条件`() {
        val defs = realDefs()
        assertEquals(6, defs.size)
        assertEquals("first_clear", defs[0].id)
        assertEquals("初次专注", defs[0].name)
        assertEquals("clear_count", defs[0].condition["type"])
        assertEquals("ui/icon/ach_first.png", defs[0].icon)
        assertEquals("pack_grade9", defs.last { it.id == "pack_g9_clear" }.condition["pack_id"])
    }

    @Test
    fun `解析跳过缺少条件的条目`() {
        val json = """{"achievements":[
            {"id":"ok","name":"好","icon":"i.png","desc":"d","condition":{"type":"stars_total","value":1}},
            {"id":"bad","name":"坏","icon":"i.png","desc":"d"},
            {"id":"ok2","name":"好2","icon":"i.png","desc":"d","condition":{"type":"stars_total","value":2}}
        ]}"""
        val defs = AchievementEvaluator.parse(json)
        assertEquals(listOf("ok", "ok2"), defs.map { it.id })
    }

    @Test
    fun `clear_count 按累计局数判定`() {
        val def = AchievementDef("first_clear", "初次专注", "", "", mapOf("type" to "clear_count", "value" to 1))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(), emptyMap()))
        assertTrue(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_number:warmup" to record(playCount = 1))),
                outcome(),
                emptyMap(),
            )
        )
        val need3 = AchievementDef("x", "x", "", "", mapOf("type" to "clear_count", "value" to 3))
        assertFalse(
            AchievementEvaluator.isSatisfied(need3, profile(records = mapOf("a:b" to record(playCount = 2))), null, emptyMap())
        )
        assertTrue(
            AchievementEvaluator.isSatisfied(need3, profile(records = mapOf("a:b" to record(playCount = 3))), null, emptyMap())
        )
    }

    @Test
    fun `stars_total 按最佳星级求和`() {
        val def = AchievementDef("s", "s", "", "", mapOf("type" to "stars_total", "value" to 6))
        val twoStars = mapOf("a:b" to record(stars = 3), "a:c" to record(stars = 2))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(records = twoStars), null, emptyMap()))
        val three = twoStars + ("a:d" to record(stars = 1))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(records = three), null, emptyMap()))
    }

    @Test
    fun `streak_days 按连续打卡天数判定`() {
        val def = AchievementDef("streak_7", "坚持一周", "", "", mapOf("type" to "streak_days", "value" to 7))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(streak = 6), null, emptyMap()))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(streak = 7), null, emptyMap()))
    }

    @Test
    fun `zero_mistake 要求本次零失误且棋盘不小于 min_level`() {
        val def = AchievementDef("z", "零失误", "", "", mapOf("type" to "zero_mistake", "min_level" to "normal"))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(), outcome(cellCount = 25, errors = 0), emptyMap()))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(), outcome(cellCount = 64, errors = 0), emptyMap()))
        // 3x4 热身 12 格低于 5x5
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(cellCount = 12, errors = 0), emptyMap()))
        // 有失误不算
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(cellCount = 25, errors = 1), emptyMap()))
        // 无通关上下文（无新通关）不算，即使历史最佳失误为 0
        assertFalse(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_number:normal" to record(stars = 3))),
                null,
                emptyMap(),
            )
        )
        // 未完成（0 星）不算
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(cellCount = 25, stars = 0, errors = 0), emptyMap()))
    }

    @Test
    fun `level_clear 认本次通关或历史 hell 记录`() {
        val def = AchievementDef("hell_clear", "地狱挑战者", "", "", mapOf("type" to "level_clear", "level_id" to "hell"))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(), outcome(levelId = "hell", cellCount = 64, stars = 1), emptyMap()))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(levelId = "expert", cellCount = 49), emptyMap()))
        assertTrue(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_number:hell" to record(stars = 1))),
                outcome(levelId = "warmup"),
                emptyMap(),
            )
        )
        // 其它包的 sequence 恰好叫 hell 不算
        assertFalse(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_chinese:hell" to record())),
                null,
                emptyMap(),
            )
        )
    }

    @Test
    fun `pack_clear 需要该包可玩关卡全部有记录且总数大于 0`() {
        val def = AchievementDef("g9", "九年级", "", "", mapOf("type" to "pack_clear", "pack_id" to "pack_grade9"))
        val totals = mapOf("pack_grade9" to 2)
        assertFalse(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_grade9:a" to record())),
                null,
                totals,
            )
        )
        assertTrue(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_grade9:a" to record(), "pack_grade9:b" to record(playCount = 2))),
                null,
                totals,
            )
        )
        // 其它包的记录不计数
        assertFalse(
            AchievementEvaluator.isSatisfied(
                def,
                profile(records = mapOf("pack_grade9:a" to record(), "pack_grade8:b" to record())),
                null,
                totals,
            )
        )
        // 空包（总数 0）永远不解锁，避免「0/0 全通关」
        assertFalse(
            AchievementEvaluator.isSatisfied(def, profile(), null, mapOf("pack_grade9" to 0)),
        )
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), null, emptyMap()))
    }

    @Test
    fun `disturb_clear 要求开启干扰且关卡干扰档达到阈值`() {
        val def = AchievementDef("d", "干扰通关", "", "", mapOf("type" to "disturb_clear"))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "medium", disturbEnabled = true), emptyMap()))
        assertTrue(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "heavy", disturbEnabled = true), emptyMap()))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "light", disturbEnabled = true), emptyMap()))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "none", disturbEnabled = true), emptyMap()))
        // 设置里关掉干扰后，哪怕关卡本身是 heavy 也不算
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "heavy", disturbEnabled = false), emptyMap()))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(disturbProfile = "heavy", stars = 0), emptyMap()))

        val heavyOnly = AchievementDef("h", "重干扰", "", "", mapOf("type" to "disturb_clear", "min_profile" to "heavy"))
        assertFalse(AchievementEvaluator.isSatisfied(heavyOnly, profile(), outcome(disturbProfile = "medium"), emptyMap()))
        assertTrue(AchievementEvaluator.isSatisfied(heavyOnly, profile(), outcome(disturbProfile = "heavy"), emptyMap()))
    }

    @Test
    fun `未知条件类型不满足`() {
        val def = AchievementDef("x", "x", "", "", mapOf("type" to "future_type"))
        assertFalse(AchievementEvaluator.isSatisfied(def, profile(), outcome(), emptyMap()))
    }

    @Test
    fun `evaluate 只返回新解锁项并按配置顺序`() {
        val defs = realDefs()
        val fresh = profile(records = mapOf("pack_number:warmup" to record(stars = 3, playCount = 1)))
        val newly = AchievementEvaluator.evaluate(fresh, defs, outcome(), mapOf("pack_number" to 6))
        assertEquals(listOf("first_clear"), newly.map { it.id })

        val already = fresh.copy(achievements = mapOf("first_clear" to "2026-12-29"))
        val none = AchievementEvaluator.evaluate(already, defs, outcome(), mapOf("pack_number" to 6))
        assertEquals(emptyList<String>(), none.map { it.id })

        // 一次满足两条：首次通关 + 5x5 零失误
        val two = AchievementEvaluator.evaluate(
            fresh,
            defs,
            outcome(levelId = "normal", cellCount = 25, errors = 0, stars = 2),
            mapOf("pack_number" to 6),
        )
        assertEquals(listOf("first_clear", "zero_mistake_25"), two.map { it.id })
    }

    @Test
    fun `progress 返回每条成就的解锁日期或空`() {
        val defs = realDefs()
        val p = profile(achievements = mapOf("first_clear" to "2026-12-30", "hell_clear" to "2026-12-29"))
        val progress = AchievementEvaluator.progress(defs, p)
        assertEquals(6, progress.size)
        assertEquals("2026-12-30", progress.first { it.first.id == "first_clear" }.second)
        assertEquals("2026-12-29", progress.first { it.first.id == "hell_clear" }.second)
        assertTrue(progress.first { it.first.id == "streak_7" }.second == null)
    }
}
