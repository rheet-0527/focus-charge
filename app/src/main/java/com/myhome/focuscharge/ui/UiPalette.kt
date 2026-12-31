package com.myhome.focuscharge.ui

import android.content.res.AssetManager
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.myhome.focuscharge.theme.ThemeDef
import com.myhome.focuscharge.utils.MiniJson

/** UI 取色板：全部来自 theme_config.json 与 ui_config.json.disturb_colors，组件不写死颜色。 */
@Immutable
data class UiPalette(
    val bg: Color,
    val bgHighlight: Color,
    val bgDeep: Color,
    val cardNormal: Color,
    val cardStroke: Color,
    val shadow: Color,
    val cardText: Color,
    val cardDone: Color,
    val cardDoneText: Color,
    val targetHighlight: Color,
    val accent: Color,
    val smokeColor: Color,
    val shellColor: Color,
    val flashColor: Color,
    val driftColor: Color,
) {
    companion object {
        fun fromColors(colors: Map<String, Any?>, disturbColors: Map<String, Any?> = emptyMap()): UiPalette = UiPalette(
            bg = colorOf(colors, "bg"),
            bgHighlight = colorOfOr(colors, "bg_highlight", colorOf(colors, "bg")),
            bgDeep = colorOfOr(colors, "bg_deep", colorOf(colors, "bg")),
            cardNormal = colorOf(colors, "card_normal"),
            cardStroke = colorOfOr(colors, "card_stroke", colorOf(colors, "card_done")),
            shadow = colorOfOr(colors, "shadow", colorOf(colors, "card_done_text")),
            cardText = colorOf(colors, "card_text"),
            cardDone = colorOf(colors, "card_done"),
            cardDoneText = colorOf(colors, "card_done_text"),
            targetHighlight = colorOf(colors, "target_highlight"),
            accent = colorOf(colors, "accent"),
            smokeColor = hex(disturbColors["smoke"], "#A88B6D"),
            shellColor = hex(disturbColors["shell"], "#C85A32"),
            flashColor = hex(disturbColors["flash"], "#FFE0A3"),
            driftColor = hex(disturbColors["drift"], "#D2A876"),
        )

        /** P7：由 theme 层已解析的主题直接构建调色板（主题切换即时生效）。 */
        fun fromTheme(theme: ThemeDef, disturbColors: Map<String, Any?> = emptyMap()): UiPalette =
            fromColors(theme.colors, disturbColors)

        fun load(assets: AssetManager, themeId: String? = null): UiPalette {
            val text = assets.open("config/theme_config.json").bufferedReader().use { it.readText() }
            val root = MiniJson.asObject(MiniJson.parse(text)) ?: error("theme_config 根节点不是对象")
            val chosenId = themeId ?: MiniJson.asString(root["default"]) ?: "warm_terracotta"
            val themes = MiniJson.asArray(root["themes"]).orEmpty()
            val chosen = themes.mapNotNull { MiniJson.asObject(it) }
                .firstOrNull { MiniJson.asString(it["id"]) == chosenId }
                ?: themes.mapNotNull { MiniJson.asObject(it) }.firstOrNull()
                ?: error("theme_config 无可用主题")
            val colors = MiniJson.asObject(chosen["colors"]) ?: error("主题缺少 colors")
            val uiText = assets.open("config/ui_config.json").bufferedReader().use { it.readText() }
            val uiRoot = MiniJson.asObject(MiniJson.parse(uiText)).orEmpty()
            val disturbColors = MiniJson.asObject(uiRoot["disturb_colors"]).orEmpty()
            return fromColors(colors, disturbColors)
        }

        private fun colorOf(colors: Map<String, Any?>, key: String): Color {
            val hex = MiniJson.asString(colors[key]) ?: error("主题缺少颜色 key: $key")
            return hex(hex, "#000000")
        }

        private fun colorOfOr(colors: Map<String, Any?>, key: String, fallback: Color): Color =
            MiniJson.asString(colors[key])?.let { hex(it, "#000000") } ?: fallback

        private fun hex(value: Any?, fallback: String): Color {
            val raw = (MiniJson.asString(value) ?: fallback).removePrefix("#")
            return Color(raw.toLong(16) or 0xFF000000L)
        }
    }
}
