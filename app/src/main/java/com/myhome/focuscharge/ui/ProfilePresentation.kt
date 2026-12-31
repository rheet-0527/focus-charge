package com.myhome.focuscharge.ui

import com.myhome.focuscharge.content.LoadedPack
import com.myhome.focuscharge.core.AchievementDef
import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.Record
import com.myhome.focuscharge.data.RunEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 一条最佳记录的展示模型。 */
data class RecordView(val key: String, val title: String, val record: Record)

/** 一条最近训练的展示模型；title 由记录 key 解析而来。 */
data class RunView(val key: String, val title: String, val run: RunEntry)

/** 内容包进度：已玩过关卡数 / 可玩关卡数。 */
data class PackProgress(val played: Int, val total: Int)

/** 一条成就的展示模型：unlockedAt 为空表示尚未达成。 */
data class AchievementView(
    val id: String,
    val name: String,
    val desc: String,
    val icon: String,
    val unlockedAt: String?,
) {
    val unlocked: Boolean get() = !unlockedAt.isNullOrEmpty()
}

/**
 * 首页 / 选包 / 记录页共用的纯展示逻辑，不依赖 Android API。
 * 记录 key 规则沿用 `{pack_id}:{level_id | sequence_id}`。
 */
object ProfilePresentation {
    private const val RECENT_RUN_LIMIT = 10
    private val RUN_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    fun totalStars(profile: Profile): Int = profile.records.values.sumOf { it.bestStars }

    fun totalRuns(profile: Profile): Int = profile.records.values.sumOf { it.playCount }

    /** 内容包解锁条件文案：purchase 等未知类型在 V1.0 一律展示为暂未开放。 */
    fun unlockHint(unlock: Map<String, Any?>): String = when (unlock["type"]) {
        "free" -> "已解锁"
        "stars_total" -> "${(unlock["value"] as? Number)?.toInt() ?: 0}★ 解锁"
        "clear_count" -> "通关 ${(unlock["count"] as? Number)?.toInt() ?: 0} 局解锁"
        else -> "暂未开放"
    }

    /** 记录 key → 「包名 · 关卡/题目名」；找不到配置时保留原始 id，不吞信息。 */
    fun recordTitle(key: String, packs: List<LoadedPack>, difficulty: DifficultyMapper?): String {
        val separator = key.indexOf(':')
        val packId = if (separator > 0) key.substring(0, separator) else key
        val itemId = if (separator > 0) key.substring(separator + 1) else ""
        val pack = packs.firstOrNull { it.manifest.packId == packId }
        val packName = pack?.manifest?.packName ?: packId.ifEmpty { "未知内容" }
        val itemName = when {
            pack == null -> itemId
            pack.isGenerated -> difficulty?.level(itemId)?.name ?: itemId
            else -> pack.sequence(itemId)?.title ?: itemId
        }
        return if (itemName.isEmpty()) packName else "$packName · $itemName"
    }

    /** 最佳记录列表：星级降序、最佳有效用时升序、标题排序，顺序稳定可断言。 */
    fun recordViews(profile: Profile, packs: List<LoadedPack>, difficulty: DifficultyMapper?): List<RecordView> =
        profile.records.entries
            .map { (key, record) -> RecordView(key, recordTitle(key, packs, difficulty), record) }
            .sortedWith(
                compareByDescending<RecordView> { it.record.bestStars }
                    .thenBy { it.record.bestTime }
                    .thenBy { it.title }
            )

    /** 最近训练：合并各关键字的最近局，按完成时间倒序，最多 limit 条。 */
    fun recentRunViews(
        profile: Profile,
        packs: List<LoadedPack>,
        difficulty: DifficultyMapper?,
        limit: Int = RECENT_RUN_LIMIT,
    ): List<RunView> {
        if (limit <= 0) return emptyList()
        return profile.recentRuns.entries
            .flatMap { (key, runs) -> runs.map { RunView(key, recordTitle(key, packs, difficulty), it) } }
            .sortedWith(
                compareByDescending<RunView> { parseInstant(it.run.at) }
                    .thenByDescending { it.run.at }
                    .thenBy { it.title }
            )
            .take(limit)
    }

    /** 首页「最近训练」卡片。 */
    fun latestRun(profile: Profile, packs: List<LoadedPack>, difficulty: DifficultyMapper?): RunView? =
        recentRunViews(profile, packs, difficulty, 1).firstOrNull()

    /** 内容包进度：生成型包按难度档位计，静态包按题目数计，只有完成过至少一局才算已玩。 */
    fun packProgress(profile: Profile, pack: LoadedPack, difficulty: DifficultyMapper?): PackProgress {
        val keys: List<String> = if (pack.isGenerated) {
            difficulty?.levels?.map { "${pack.packId}:${it.id}" }.orEmpty()
        } else {
            pack.sequences.map { "${pack.packId}:${it.id}" }
        }
        val played = keys.count { (profile.records[it]?.playCount ?: 0) > 0 }
        return PackProgress(played = played, total = keys.size)
    }

    /** P7：成就墙列表（顺序与 achievement_config.json 一致），已解锁带达成日期。 */
    fun achievementViews(profile: Profile, defs: List<AchievementDef>): List<AchievementView> =
        defs.map { AchievementView(it.id, it.name, it.desc, it.icon, profile.achievements[it.id]) }

    /** P7：已解锁徽章数。 */
    fun unlockedAchievementCount(profile: Profile, defs: List<AchievementDef>): Int =
        defs.count { profile.achievements.containsKey(it.id) }

    /** 秒数统一一位小数展示；不依赖系统 Locale，保证单测稳定。 */
    fun formatSeconds(sec: Double): String = String.format(Locale.US, "%.1fs", sec)

    /** ISO-8601 时间戳 → 本地时区「MM-dd HH:mm」；解析失败保留原文。 */
    fun formatRunAt(at: String, zone: ZoneId = ZoneId.systemDefault()): String = runCatching {
        Instant.parse(at).atZone(zone).format(RUN_TIME_FORMAT)
    }.getOrDefault(at)

    private fun parseInstant(at: String): Instant =
        runCatching { Instant.parse(at) }.getOrNull() ?: Instant.EPOCH
}
