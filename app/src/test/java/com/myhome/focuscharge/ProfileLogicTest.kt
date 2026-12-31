package com.myhome.focuscharge

import com.myhome.focuscharge.data.Checkin
import com.myhome.focuscharge.data.ProfileCodec
import com.myhome.focuscharge.data.ProfileLogic
import com.myhome.focuscharge.data.RunEntry
import org.junit.Assert.assertEquals
import org.junit.Test

/** 记录合并、10 局均值与打卡推进的业务逻辑。 */
class ProfileLogicTest {
    private val today = "2026-12-30"

    @Test
    fun `更优有效用时刷新最佳并保留历史最高星级`() {
        var p = ProfileCodec.defaults(today)
        val key = "pack_number:normal"
        p = ProfileLogic.mergeRun(p, key, RunEntry(40.0, 1, 2, 42.0, "2026-12-28"))
        p = ProfileLogic.mergeRun(p, key, RunEntry(50.0, 0, 3, 50.0, "2026-12-29"))
        val rec = p.records[key]!!
        assertEquals(3, rec.bestStars)
        assertEquals(42.0, rec.bestTime, 1e-9) // 有效用时更优的仍是第一局
        assertEquals(1, rec.bestErrors)
        assertEquals(2, rec.playCount)
        assertEquals(45.0, rec.avgTimeLast10, 1e-9) // 原始用时均值
        assertEquals("2026-12-29", rec.updatedAt)
    }

    @Test
    fun `recent_runs 只保留最近十条`() {
        var p = ProfileCodec.defaults(today)
        for (i in 1..13) {
            p = ProfileLogic.mergeRun(p, "pack_number:easy", RunEntry(i.toDouble(), 0, 3, i.toDouble(), today))
        }
        val runs = p.recentRuns["pack_number:easy"]!!
        assertEquals(10, runs.size)
        assertEquals(4.0, runs.first().timeSec, 1e-9)
        assertEquals(13.0, runs.last().timeSec, 1e-9)
        assertEquals(8.5, p.records["pack_number:easy"]!!.avgTimeLast10, 1e-9)
        assertEquals(13, p.records["pack_number:easy"]!!.playCount)
    }

    @Test
    fun `打卡同日不变连续日递增断签归一时间回拨不变`() {
        val start = Checkin(5, "2026-12-28", 3)
        assertEquals(start, ProfileLogic.advanceCheckin(start, "2026-12-28"))
        assertEquals(Checkin(6, "2026-12-29", 4), ProfileLogic.advanceCheckin(start, "2026-12-29"))
        assertEquals(Checkin(6, "2026-12-30", 1), ProfileLogic.advanceCheckin(start, "2026-12-30"))
        assertEquals(start, ProfileLogic.advanceCheckin(start, "2026-12-20"))
        assertEquals(Checkin(1, today, 1), ProfileLogic.advanceCheckin(Checkin(0, "", 0), today))
    }

    @Test
    fun `设置与解锁辅助不产生重复项`() {
        val p = ProfileCodec.defaults(today)
        val unlocked = ProfileLogic.unlockPack(ProfileLogic.unlockTheme(p, "ink"), "pack_number")
        assertEquals(4, unlocked.unlockedThemes.size)
        assertEquals(4, unlocked.unlockedPacks.size)
    }
}
