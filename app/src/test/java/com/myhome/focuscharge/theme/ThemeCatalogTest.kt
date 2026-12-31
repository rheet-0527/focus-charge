package com.myhome.focuscharge.theme

import com.myhome.focuscharge.data.Checkin
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.Record
import com.myhome.focuscharge.data.RunEntry
import com.myhome.focuscharge.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private val FREE = listOf("warm_terracotta", "default_dark", "default_light")

/** P7：theme 层解析、解锁评估、当前主题回退与展示选项。 */
class ThemeCatalogTest {

    private fun realCatalog(): ThemeCatalog {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return ThemeCatalog.parse(File(dir, "app/src/main/assets/config/theme_config.json").readText())
    }

    private fun profile(
        stars: Int = 0,
        theme: String = "warm_terracotta",
        unlockedThemes: List<String> = FREE,
        plays: Int = 0,
    ): Profile {
        val records = if (stars == 0 && plays == 0) emptyMap() else mapOf(
            "pack_number:warmup" to Record(
                bestTime = 10.0,
                bestErrors = 0,
                bestStars = stars,
                playCount = plays,
                avgTimeLast10 = 10.0,
                updatedAt = "2026-12-30",
            )
        )
        return Profile(
            settings = Settings(theme = theme),
            records = records,
            checkin = Checkin(streak = 0, days = 0, lastDate = ""),
            unlockedThemes = unlockedThemes,
        )
    }

    @Test
    fun `真实配置解析出 8 套主题并保留默认`() {
        val catalog = realCatalog()
        assertEquals(8, catalog.size)
        assertEquals("warm_terracotta", catalog.defaultId)
        val ink = catalog.find("ink")!!
        assertEquals("水墨国风", ink.name)
        assertEquals("theme/ink", ink.path)
        assertEquals("#EDE7DA", ink.colors["bg"])
        assertEquals("stars_total", ink.unlock["type"])
        assertEquals(10, (ink.unlock["value"] as Number).toInt())
        assertNull(catalog.find("not_exist"))
    }

    @Test
    fun `免费主题默认解锁星数主题按阈值解锁`() {
        val catalog = realCatalog()
        val p0 = profile(stars = 0)
        assertTrue(catalog.isUnlocked(catalog.find("warm_terracotta")!!, p0))
        assertTrue(catalog.isUnlocked(catalog.find("default_dark")!!, p0))
        assertTrue(catalog.isUnlocked(catalog.find("default_light")!!, p0))
        assertFalse(catalog.isUnlocked(catalog.find("ink")!!, p0))
        assertFalse(catalog.isUnlocked(catalog.find("forest")!!, p0))

        assertFalse(catalog.isUnlocked(catalog.find("ink")!!, profile(stars = 9)))
        assertTrue(catalog.isUnlocked(catalog.find("ink")!!, profile(stars = 10)))
        assertFalse(catalog.isUnlocked(catalog.find("lab")!!, profile(stars = 19)))
        assertTrue(catalog.isUnlocked(catalog.find("lab")!!, profile(stars = 20)))
        val high = profile(stars = 60)
        assertTrue(catalog.isUnlocked(catalog.find("tech")!!, high))
        assertTrue(catalog.isUnlocked(catalog.find("history")!!, high))
        assertFalse(catalog.isUnlocked(catalog.find("forest")!!, high))
        assertTrue(catalog.isUnlocked(catalog.find("forest")!!, profile(stars = 80)))
    }

    @Test
    fun `存档已写入 unlocked_themes 的主题直接视为已解锁`() {
        val catalog = realCatalog()
        val p = profile(stars = 0, unlockedThemes = FREE + "forest")
        assertTrue(catalog.isUnlocked(catalog.find("forest")!!, p))
        assertFalse(catalog.isUnlocked(catalog.find("ink")!!, p))
    }

    @Test
    fun `resolve 优先已解锁的所选主题并回退到默认`() {
        val catalog = realCatalog()
        assertEquals("default_dark", catalog.resolve(profile(theme = "default_dark")).id)
        // 所选主题未解锁 → 回退默认主题
        assertEquals("warm_terracotta", catalog.resolve(profile(theme = "ink", stars = 0)).id)
        // 所选主题未知 → 回退默认主题
        assertEquals("warm_terracotta", catalog.resolve(profile(theme = "ghost")).id)
        // 达到阈值后所选主题生效
        assertEquals("ink", catalog.resolve(profile(theme = "ink", stars = 10, unlockedThemes = emptyList())).id)
    }

    @Test
    fun `默认主题本身被锁定或不存在时回退到首个已解锁主题`() {
        val json = """
            {"default":"locked_default","themes":[
              {"id":"locked_default","name":"锁","path":"theme/x","colors":{"bg":"#000000","card_normal":"#111111","card_text":"#FFFFFF","card_done":"#222222","card_done_text":"#CCCCCC","target_highlight":"#FF0000","accent":"#00FF00"},"unlock":{"type":"stars_total","value":99}},
              {"id":"free_one","name":"免费","path":"theme/y","colors":{"bg":"#FFFFFF","card_normal":"#FFFFFF","card_text":"#000000","card_done":"#EEEEEE","card_done_text":"#555555","target_highlight":"#FF8800","accent":"#AA3300"},"unlock":{"type":"free"}}
            ]}
        """.trimIndent()
        val catalog = ThemeCatalog.parse(json)
        assertEquals("free_one", catalog.resolve(profile(theme = "locked_default", unlockedThemes = emptyList())).id)
    }

    @Test
    fun `newlyUnlocked 只返回尚未落盘的已满足主题`() {
        val catalog = realCatalog()
        val p = profile(stars = 20, unlockedThemes = FREE)
        assertEquals(listOf("ink", "lab"), catalog.newlyUnlocked(p))
        val stored = profile(stars = 20, unlockedThemes = FREE + "ink")
        assertEquals(listOf("lab"), catalog.newlyUnlocked(stored))
        assertEquals(emptyList<String>(), catalog.newlyUnlocked(profile(stars = 0, unlockedThemes = FREE)))
    }

    @Test
    fun `options 给出选中态解锁态提示与四色预览`() {
        val catalog = realCatalog()
        val p = profile(stars = 10, theme = "default_dark")
        val options = catalog.options(p)
        assertEquals(8, options.size)
        val selected = options.filter { it.selected }
        assertEquals(listOf("default_dark"), selected.map { it.id })
        val ink = options.first { it.id == "ink" }
        assertTrue(ink.unlocked)
        assertEquals("", ink.unlockHint)
        assertEquals(4, ink.swatches.size)
        val lab = options.first { it.id == "lab" }
        assertFalse(lab.unlocked)
        assertEquals("累计 20 星解锁", lab.unlockHint)
        val unlockedCount = options.count { it.unlocked }
        assertEquals(4, unlockedCount)
    }

    @Test
    fun `解析时跳过缺色主题并按 id 去重`() {
        val json = """
            {"default":"a","themes":[
              {"id":"a","name":"A","path":"theme/a","colors":{"bg":"#101010","card_normal":"#202020","card_text":"#FFFFFF","card_done":"#303030","card_done_text":"#CCCCCC","target_highlight":"#FF0000","accent":"#00FF00"},"unlock":{"type":"free"}},
              {"id":"b","name":"缺颜色","path":"theme/b","colors":{}},
              {"id":"a","name":"重复","path":"theme/a2","colors":{"bg":"#000000","card_normal":"#202020","card_text":"#FFFFFF","card_done":"#303030","card_done_text":"#CCCCCC","target_highlight":"#FF0000","accent":"#00FF00"},"unlock":{"type":"free"}}
            ]}
        """.trimIndent()
        val catalog = ThemeCatalog.parse(json)
        assertEquals(1, catalog.size)
        assertEquals("A", catalog.find("a")!!.name)
        assertEquals("free", catalog.find("a")!!.unlock["type"])
    }

    @Test
    fun `未知解锁类型不视为免费`() {
        assertFalse(ThemeCatalog.satisfies(mapOf("type" to "purchase"), profile(stars = 100, unlockedThemes = emptyList())))
        assertFalse(ThemeCatalog.satisfies(mapOf("type" to "mystery"), profile()))
        assertTrue(ThemeCatalog.satisfies(mapOf("type" to "clear_count", "value" to 3), profile(plays = 3)))
        assertFalse(ThemeCatalog.satisfies(mapOf("type" to "clear_count", "value" to 3), profile(plays = 2)))
        assertEquals("暂未开放", ThemeCatalog.unlockHint(mapOf("type" to "purchase")))
        assertEquals("累计通关 3 局解锁", ThemeCatalog.unlockHint(mapOf("type" to "clear_count", "count" to 3)))
    }
}
