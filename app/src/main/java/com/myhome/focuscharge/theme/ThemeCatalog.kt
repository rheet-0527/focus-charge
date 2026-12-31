package com.myhome.focuscharge.theme

import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.utils.MiniJson

/** 一套主题皮肤：颜色表只保留字符串色值，UI 层再转成颜色，便于 JVM 纯函数单测。 */
data class ThemeDef(
    val id: String,
    val name: String,
    val path: String,
    val colors: Map<String, String>,
    val unlock: Map<String, Any?>,
)

/** 主题选择页的一条展示数据（纯数据）。 */
data class ThemeOption(
    val id: String,
    val name: String,
    val unlocked: Boolean,
    val selected: Boolean,
    val unlockHint: String,
    val swatches: List<String>,
)

/**
 * 主题目录：解析 theme_config.json，统一负责解锁判断、当前主题解析与「新解锁」发现。
 * 纯 Kotlin，不引用 android.*；解锁语义与 core.UnlockEvaluator 对齐（free / clear_count / stars_total）。
 */
class ThemeCatalog(
    val themes: List<ThemeDef>,
    val defaultId: String,
) {
    val size: Int get() = themes.size

    fun find(id: String): ThemeDef? = themes.firstOrNull { it.id == id }

    fun isUnlocked(theme: ThemeDef, profile: Profile): Boolean =
        if (theme.id in profile.unlockedThemes) true else satisfies(theme.unlock, profile)

    /** 当前已满足的全部主题 id（按配置顺序）。 */
    fun unlockedIds(profile: Profile): List<String> =
        themes.filter { isUnlocked(it, profile) }.map { it.id }

    /** 已满足解锁条件、但尚未写入存档 unlocked_themes 的主题 id（用于落盘）。 */
    fun newlyUnlocked(profile: Profile): List<String> =
        themes.filter { it.id !in profile.unlockedThemes && satisfies(it.unlock, profile) }.map { it.id }

    /** 当前应使用的主题：settings.theme 存在且已解锁 → 用它；否则 default → 否则首个已解锁 → 否则首个。 */
    fun resolve(profile: Profile): ThemeDef {
        val requested = find(profile.settings.theme)
        if (requested != null && isUnlocked(requested, profile)) return requested
        val fallback = find(defaultId)
        if (fallback != null && isUnlocked(fallback, profile)) return fallback
        return themes.firstOrNull { isUnlocked(it, profile) } ?: themes.firstOrNull() ?: FALLBACK
    }

    /** 主题列表展示数据：解锁态、选中态、解锁条件文案与 4 色预览。 */
    fun options(profile: Profile): List<ThemeOption> {
        val current = resolve(profile)
        return themes.map { theme ->
            val unlocked = isUnlocked(theme, profile)
            ThemeOption(
                id = theme.id,
                name = theme.name,
                unlocked = unlocked,
                selected = theme.id == current.id,
                unlockHint = if (unlocked) "" else unlockHint(theme.unlock),
                swatches = listOf("bg", "card_normal", "accent", "target_highlight").mapNotNull { theme.colors[it] },
            )
        }
    }

    companion object {
        private val FALLBACK = ThemeDef(
            id = "warm_terracotta",
            name = "暖陶手作",
            path = "theme/warm_terracotta",
            colors = mapOf(
                "bg" to "#EFDCC2",
                "card_normal" to "#FFF8EC",
                "card_text" to "#3A2718",
                "card_done" to "#E8D3B6",
                "card_done_text" to "#7A6049",
                "target_highlight" to "#D96B38",
                "accent" to "#B8532A",
            ),
            unlock = mapOf("type" to "free"),
        )

        fun parse(jsonText: String): ThemeCatalog {
            val root = MiniJson.asObject(MiniJson.parse(jsonText)) ?: error("theme_config 根节点不是对象")
            val themes = MiniJson.asArray(root["themes"]).orEmpty().mapNotNull { item ->
                val obj = MiniJson.asObject(item) ?: return@mapNotNull null
                val id = MiniJson.asString(obj["id"]) ?: return@mapNotNull null
                val name = MiniJson.asString(obj["name"]) ?: id
                val colors = MiniJson.asObject(obj["colors"]).orEmpty()
                    .mapNotNull { (k, v) -> MiniJson.asString(v)?.let { k to it } }
                    .toMap()
                if (colors.isEmpty()) return@mapNotNull null
                ThemeDef(
                    id = id,
                    name = name,
                    path = MiniJson.asString(obj["path"]) ?: "theme/$id",
                    colors = colors,
                    unlock = MiniJson.asObject(obj["unlock"]) ?: mapOf("type" to "free"),
                )
            }.distinctBy { it.id }
            val defaultId = MiniJson.asString(root["default"]) ?: themes.firstOrNull()?.id ?: FALLBACK.id
            return ThemeCatalog(
                themes = themes.ifEmpty { listOf(FALLBACK) },
                defaultId = defaultId,
            )
        }

        /** 解锁条件判断：与 core.UnlockEvaluator 同口径（此处只依赖 data.Profile 避免 theme → core 反向依赖）。 */
        fun satisfies(unlock: Map<String, Any?>, profile: Profile): Boolean = when (unlock["type"] as? String) {
            "free" -> true
            "stars_total" -> profile.records.values.sumOf { it.bestStars } >= ((unlock["value"] as? Number)?.toInt() ?: 0)
            "clear_count" -> {
                val packId = MiniJson.asString(unlock["pack_id"]) ?: ""
                val count = (unlock["count"] as? Number)?.toInt()
                    ?: (unlock["value"] as? Number)?.toInt() ?: 0
                val played = if (packId.isEmpty()) {
                    profile.records.values.sumOf { it.playCount }
                } else {
                    profile.records.entries.filter { it.key.startsWith("$packId:") }.sumOf { it.value.playCount }
                }
                played >= count
            }
            else -> false
        }

        /** 解锁条件文案：与选包页口径一致，未知类型显示「暂未开放」。 */
        fun unlockHint(unlock: Map<String, Any?>): String = when (unlock["type"] as? String) {
            "stars_total" -> "累计 ${(unlock["value"] as? Number)?.toInt() ?: 0} 星解锁"
            "clear_count" -> "累计通关 ${(unlock["count"] as? Number)?.toInt() ?: (unlock["value"] as? Number)?.toInt() ?: 0} 局解锁"
            else -> "暂未开放"
        }
    }
}
