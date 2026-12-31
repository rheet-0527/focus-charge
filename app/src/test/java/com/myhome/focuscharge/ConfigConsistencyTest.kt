package com.myhome.focuscharge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P1：守护配置表齐全与版本号唯一来源，防止改版本漏同步。 */
class ConfigConsistencyTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return dir
    }

    @Test
    fun `七张配置表与三份 Schema 齐全`() {
        val configDir = File(projectRoot(), "app/src/main/assets/config")
        val configs = listOf(
            "app_config.json", "content_registry.json", "difficulty_config.json",
            "disturb_config.json", "theme_config.json", "achievement_config.json",
            "ui_config.json"
        )
        configs.forEach { assertTrue("缺少配置表 $it", File(configDir, it).isFile) }
        val schemas = listOf(
            "app_config.schema.json", "manifest.schema.json", "sequence.schema.json"
        )
        schemas.forEach { assertTrue("缺少 Schema $it", File(configDir, "schema/$it").isFile) }
    }

    @Test
    fun `app_config 版本镜像与 build gradle versionName 一致`() {
        val gradle = File(projectRoot(), "app/build.gradle.kts").readText()
        val versionName = Regex("""versionName\s*=\s*"([^"]+)"""").find(gradle)
            ?.groupValues?.get(1) ?: error("build.gradle.kts 缺少 versionName")
        val appConfig = File(projectRoot(), "app/src/main/assets/config/app_config.json").readText()
        val mirrored = Regex(""""app_version"\s*:\s*"([^"]+)"""").find(appConfig)
            ?.groupValues?.get(1) ?: error("app_config.json 缺少 app_version")
        assertEquals(versionName, mirrored)
    }

    @Test
    fun `默认主题为暖色手作且形状配置启用有机轮廓`() {
        val themeText = File(projectRoot(), "app/src/main/assets/config/theme_config.json").readText()
        val defaultId = Regex(""""default"\s*:\s*"([^"]+)"""").find(themeText)?.groupValues?.get(1)
        assertEquals("warm_terracotta", defaultId)
        val uiText = File(projectRoot(), "app/src/main/assets/config/ui_config.json").readText()
        assertTrue(uiText.contains(""""style": "organic""""))
        assertTrue(File(projectRoot(), "app/src/main/assets/theme/warm_terracotta/preview.json").isFile)
        assertTrue(File(projectRoot(), "docs/UI_REDESIGN_PROMPT.md").isFile)
    }
}
