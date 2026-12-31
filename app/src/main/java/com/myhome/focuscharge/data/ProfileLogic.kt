package com.myhome.focuscharge.data

import java.time.LocalDate

/** 存档上的纯逻辑：记录合并、最近 10 局均值、本地打卡推进。 */
object ProfileLogic {
    private const val MAX_RECENT_RUNS = 10

    /** 合并一局结果；best_time / best_errors 取有效用时最优那局，best_stars 取历史最高。 */
    fun mergeRun(profile: Profile, key: String, run: RunEntry): Profile {
        val previousRuns = profile.recentRuns[key].orEmpty()
        val recent = (previousRuns + run).takeLast(MAX_RECENT_RUNS)
        val recentRuns = profile.recentRuns + (key to recent)
        val avg = recent.map { it.timeSec }.average()
        val existing = profile.records[key]
        val isBetter = existing == null || run.effectiveTimeSec < existing.bestTime
        val record = Record(
            bestTime = if (isBetter) run.effectiveTimeSec else existing?.bestTime ?: run.effectiveTimeSec,
            bestErrors = if (isBetter) run.errors else existing?.bestErrors ?: run.errors,
            bestStars = maxOf(existing?.bestStars ?: 0, run.stars),
            playCount = (existing?.playCount ?: 0) + 1,
            avgTimeLast10 = avg,
            updatedAt = run.at,
        )
        return profile.copy(
            records = profile.records + (key to record),
            recentRuns = recentRuns,
        )
    }

    /** 本地日期打卡：同日不变、连续日 streak+1、断签归 1、时间回拨不变。 */
    fun advanceCheckin(checkin: Checkin, today: String): Checkin {
        val current = runCatching { LocalDate.parse(today) }.getOrNull() ?: return checkin
        if (checkin.lastDate == today) return checkin
        val last = if (checkin.lastDate.isEmpty()) null
        else runCatching { LocalDate.parse(checkin.lastDate) }.getOrNull()
        if (last != null && !current.isAfter(last)) return checkin
        val nextStreak = if (last != null && current.toEpochDay() - last.toEpochDay() == 1L) {
            checkin.streak + 1
        } else {
            1
        }
        return Checkin(days = checkin.days + 1, lastDate = today, streak = nextStreak)
    }

    fun withSettings(profile: Profile, settings: Settings): Profile =
        profile.copy(settings = settings)

    fun unlockTheme(profile: Profile, themeId: String): Profile =
        if (themeId in profile.unlockedThemes) profile
        else profile.copy(unlockedThemes = profile.unlockedThemes + themeId)

    fun unlockPack(profile: Profile, packId: String): Profile =
        if (packId in profile.unlockedPacks) profile
        else profile.copy(unlockedPacks = profile.unlockedPacks + packId)
}
