package com.myhome.focuscharge.core

import com.myhome.focuscharge.data.Profile

/** 统一解锁条件求值：free / clear_count / stars_total；purchase 与未知类型一律未解锁。 */
object UnlockEvaluator {
    fun ruleFrom(jsonObject: Map<String, Any?>): UnlockRule = UnlockRule(
        type = (jsonObject["type"] as? String) ?: "purchase",
        packId = (jsonObject["pack_id"] as? String) ?: "",
        count = (jsonObject["count"] as? Number)?.toInt() ?: (jsonObject["value"] as? Number)?.toInt() ?: 0,
        value = (jsonObject["value"] as? Number)?.toInt() ?: 0,
    )

    fun isUnlocked(rule: UnlockRule, profile: Profile): Boolean = when (rule.type) {
        "free" -> true
        "clear_count" -> {
            val completed = if (rule.packId.isEmpty()) {
                profile.records.values.sumOf { it.playCount }
            } else {
                profile.records.entries
                    .filter { it.key.startsWith("${rule.packId}:") }
                    .sumOf { it.value.playCount }
            }
            completed >= rule.count
        }
        "stars_total" -> profile.records.values.sumOf { it.bestStars } >= rule.value
        else -> false
    }

    /** P8：内容包解锁——存档 unlocked_packs 已命中（含默认免费包）或解锁规则即时满足。 */
    fun isPackUnlocked(packId: String, rule: UnlockRule, profile: Profile): Boolean =
        packId in profile.unlockedPacks || isUnlocked(rule, profile)
}
