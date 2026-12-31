package com.myhome.focuscharge.core

import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.utils.MiniJson

/** 一条成就配置（achievement_config.json 的单项）。 */
data class AchievementDef(
    val id: String,
    val name: String,
    val icon: String,
    val desc: String,
    val condition: Map<String, Any?>,
)

/** 一局通关时的即时上下文：仅用于本次求值，不落盘。 */
data class RunOutcome(
    val packId: String,
    val levelId: String,
    val cellCount: Int,
    val stars: Int,
    val errors: Int,
    val disturbProfile: String,
    val disturbEnabled: Boolean,
)

/**
 * 成就条件求值：纯 Kotlin，不引用 android.*。
 * 条件类型：clear_count / zero_mistake / level_clear / streak_days / pack_clear / stars_total / disturb_clear。
 * 新增成就只需在 achievement_config.json 加一条记录并放一张图标，不改本文件。
 */
object AchievementEvaluator {

    private val LEVEL_CELLS = mapOf(
        "warmup" to 12,
        "easy" to 20,
        "normal" to 25,
        "hard" to 36,
        "expert" to 49,
        "hell" to 64,
    )

    private val DISTURB_RANK = mapOf("none" to 0, "light" to 1, "medium" to 2, "heavy" to 3)

    fun parse(jsonText: String): List<AchievementDef> {
        val root = MiniJson.asObject(MiniJson.parse(jsonText)) ?: return emptyList()
        return MiniJson.asArray(root["achievements"]).orEmpty().mapNotNull { item ->
            val obj = MiniJson.asObject(item) ?: return@mapNotNull null
            val id = MiniJson.asString(obj["id"]) ?: return@mapNotNull null
            val condition = MiniJson.asObject(obj["condition"]) ?: return@mapNotNull null
            AchievementDef(
                id = id,
                name = MiniJson.asString(obj["name"]) ?: id,
                icon = MiniJson.asString(obj["icon"]) ?: "",
                desc = MiniJson.asString(obj["desc"]) ?: "",
                condition = condition,
            )
        }.distinctBy { it.id }
    }

    /** 单条成就是否满足；outcome 为空表示只按存档静态求值（如无新通关的复核）。 */
    fun isSatisfied(
        def: AchievementDef,
        profile: Profile,
        outcome: RunOutcome?,
        packTotals: Map<String, Int>,
    ): Boolean {
        val c = def.condition
        return when (c["type"] as? String) {
            "clear_count" -> totalPlays(profile) >= intOf(c["value"])
            "stars_total" -> totalStars(profile) >= intOf(c["value"])
            "streak_days" -> profile.checkin.streak >= intOf(c["value"])
            "zero_mistake" ->
                outcome != null && outcome.stars >= 1 && outcome.errors == 0 &&
                    outcome.cellCount >= minCells(MiniJson.asString(c["min_level"]) ?: "normal")
            "level_clear" -> {
                val levelId = MiniJson.asString(c["level_id"]) ?: ""
                val clearedNow = outcome != null && outcome.stars >= 1 && outcome.levelId == levelId
                val clearedBefore = (profile.records["pack_number:$levelId"]?.playCount ?: 0) > 0
                clearedNow || clearedBefore
            }
            "pack_clear" -> {
                val packId = MiniJson.asString(c["pack_id"]) ?: ""
                val total = packTotals[packId] ?: 0
                val done = profile.records.entries.count { it.key.startsWith("$packId:") && it.value.playCount > 0 }
                total > 0 && done >= total
            }
            "disturb_clear" -> {
                val minRank = disturbRank(MiniJson.asString(c["min_profile"]) ?: "medium")
                outcome != null && outcome.stars >= 1 && outcome.disturbEnabled &&
                    disturbRank(outcome.disturbProfile) >= minRank
            }
            else -> false
        }
    }

    /** 返回本次新解锁的成就（存档里没有的、且条件满足的），按配置顺序。 */
    fun evaluate(
        profile: Profile,
        defs: List<AchievementDef>,
        outcome: RunOutcome?,
        packTotals: Map<String, Int>,
    ): List<AchievementDef> =
        defs.filter { it.id !in profile.achievements && isSatisfied(it, profile, outcome, packTotals) }

    /** 全部成就的展示态：已解锁日期或 null。 */
    fun progress(defs: List<AchievementDef>, profile: Profile): List<Pair<AchievementDef, String?>> =
        defs.map { it to profile.achievements[it.id] }

    private fun intOf(value: Any?): Int = (value as? Number)?.toInt() ?: 0

    private fun minCells(minLevel: String): Int = LEVEL_CELLS[minLevel] ?: LEVEL_CELLS.getValue("normal")

    private fun disturbRank(profile: String): Int = DISTURB_RANK[profile] ?: 0

    private fun totalPlays(profile: Profile): Int = profile.records.values.sumOf { it.playCount }

    private fun totalStars(profile: Profile): Int = profile.records.values.sumOf { it.bestStars }
}
