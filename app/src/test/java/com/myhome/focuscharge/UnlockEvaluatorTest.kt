package com.myhome.focuscharge

import com.myhome.focuscharge.core.UnlockEvaluator
import com.myhome.focuscharge.data.PlayerInfo
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** P3：统一解锁条件求值，purchase 与未知类型在 V1.0 一律未解锁。 */
class UnlockEvaluatorTest {
    private fun profile(): Profile {
        val rec = Record(
            bestTime = 20.0, bestErrors = 0, bestStars = 3,
            playCount = 4, avgTimeLast10 = 20.0, updatedAt = "2026-12-30",
        )
        return Profile(
            player = PlayerInfo("tester", "2026-12-30"),
            records = mapOf(
                "pack_number:warmup" to rec,
                "pack_chinese:cn_poem" to rec.copy(bestStars = 2, playCount = 3),
            ),
        )
    }

    @Test
    fun `free 恒解锁 purchase 恒锁定`() {
        assertTrue(UnlockEvaluator.isUnlocked(UnlockRuleOf("free"), profile()))
        assertFalse(UnlockEvaluator.isUnlocked(UnlockRuleOf("purchase", value = 1), profile()))
        assertFalse(UnlockEvaluator.isUnlocked(UnlockRuleOf("unknown"), profile()))
    }

    @Test
    fun `clear_count 按指定包累计完成局数`() {
        val p = profile()
        assertTrue(UnlockEvaluator.isUnlocked(UnlockRuleOf("clear_count", packId = "pack_number", count = 4), p))
        assertFalse(UnlockEvaluator.isUnlocked(UnlockRuleOf("clear_count", packId = "pack_number", count = 5), p))
        assertTrue(UnlockEvaluator.isUnlocked(UnlockRuleOf("clear_count", count = 7), p))
        assertFalse(UnlockEvaluator.isUnlocked(UnlockRuleOf("clear_count", count = 8), p))
    }

    @Test
    fun `stars_total 按历史最高星数汇总`() {
        val p = profile() // 3 + 2 = 5
        assertTrue(UnlockEvaluator.isUnlocked(UnlockRuleOf("stars_total", value = 5), p))
        assertFalse(UnlockEvaluator.isUnlocked(UnlockRuleOf("stars_total", value = 6), p))
    }

    @Test
    fun `ruleFrom 解析 clear_count 的 pack_id 与 count`() {
        val rule = UnlockEvaluator.ruleFrom(
            mapOf("type" to "clear_count", "pack_id" to "pack_number", "count" to 10.0)
        )
        assertEquals("clear_count", rule.type)
        assertEquals("pack_number", rule.packId)
        assertEquals(10, rule.count)
    }

    @Test
    fun `isPackUnlocked 同时接受存档 unlocked_packs 与规则即时满足`() {
        val p = profile() // 3 + 2 = 5 星
        val needTen = UnlockRuleOf("stars_total", value = 10)
        assertFalse(UnlockEvaluator.isPackUnlocked("pack_ai", needTen, p))
        assertTrue(UnlockEvaluator.isPackUnlocked("pack_ai", UnlockRuleOf("stars_total", value = 5), p))
        // 存档已解锁的包即使规则未满足也保持解锁（不会回锁）
        assertTrue(
            UnlockEvaluator.isPackUnlocked(
                "pack_ai", needTen, p.copy(unlockedPacks = listOf("pack_ai")),
            )
        )
        // 免费包默认在 unlocked_packs 中，不依赖规则类型
        assertTrue(
            UnlockEvaluator.isPackUnlocked(
                "pack_number", UnlockRuleOf("purchase", value = 1), p.copy(unlockedPacks = listOf("pack_number")),
            )
        )
    }

    private fun UnlockRuleOf(
        type: String,
        packId: String = "",
        count: Int = 0,
        value: Int = 0,
    ) = com.myhome.focuscharge.core.UnlockRule(type, packId, count, value)
}
