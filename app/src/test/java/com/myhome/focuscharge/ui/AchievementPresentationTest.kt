package com.myhome.focuscharge.ui

import com.myhome.focuscharge.core.AchievementDef
import com.myhome.focuscharge.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** P7：成就墙展示逻辑（纯函数）。 */
class AchievementPresentationTest {

    private val defs = listOf(
        AchievementDef("first_clear", "初次专注", "ui/icon/ach_first.png", "完成第一局训练", mapOf("type" to "clear_count", "value" to 1)),
        AchievementDef("hell_clear", "地狱挑战者", "ui/icon/ach_hell.png", "完成一次地狱难度", mapOf("type" to "level_clear", "level_id" to "hell")),
        AchievementDef("streak_7", "坚持一周", "ui/icon/ach_streak7.png", "连续打卡 7 天", mapOf("type" to "streak_days", "value" to 7)),
    )

    @Test
    fun `成就列表保持配置顺序并标注解锁日期`() {
        val profile = Profile(achievements = mapOf("first_clear" to "2026-12-30", "streak_7" to "2026-12-29"))
        val views = ProfilePresentation.achievementViews(profile, defs)
        assertEquals(listOf("first_clear", "hell_clear", "streak_7"), views.map { it.id })
        assertTrue(views[0].unlocked)
        assertEquals("2026-12-30", views[0].unlockedAt)
        assertFalse(views[1].unlocked)
        assertNull(views[1].unlockedAt)
        assertEquals("ui/icon/ach_hell.png", views[1].icon)
        assertTrue(views[2].unlocked)
        assertEquals(2, ProfilePresentation.unlockedAchievementCount(profile, defs))
    }

    @Test
    fun `空存档全部未解锁且计数为零`() {
        val views = ProfilePresentation.achievementViews(Profile(), defs)
        assertEquals(3, views.size)
        assertTrue(views.none { it.unlocked })
        assertEquals(0, ProfilePresentation.unlockedAchievementCount(Profile(), defs))
    }

    @Test
    fun `存档中不在配置里的成就 id 不计入展示与计数`() {
        val profile = Profile(achievements = mapOf("ghost" to "2026-12-30", "first_clear" to "2026-12-30"))
        val views = ProfilePresentation.achievementViews(profile, defs)
        assertEquals(3, views.size)
        assertEquals(1, ProfilePresentation.unlockedAchievementCount(profile, defs))
    }
}
