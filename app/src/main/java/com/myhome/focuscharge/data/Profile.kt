package com.myhome.focuscharge.data

/** 玩家基本信息。 */
data class PlayerInfo(val nickname: String, val createdAt: String)

/** 用户设置：字段与 save/profile.json.settings 一一对应，均为真实生效项。 */
data class Settings(
    val sound: Boolean = true,
    val vibration: Boolean = true,
    val disturbEnabled: Boolean = true,
    val quality: String = "mid",
    val theme: String = "warm_terracotta",
    val orientation: String = "portrait",
)

/** 单局结果；effectiveTimeSec 为含失误惩罚的有效用时，用于最佳成绩与星级比较。 */
data class RunEntry(
    val timeSec: Double,
    val errors: Int,
    val stars: Int,
    val effectiveTimeSec: Double,
    val at: String,
)

/** 最佳成绩汇总；bestTime 存有效用时，avgTimeLast10 存最近 10 局原始用时均值。 */
data class Record(
    val bestTime: Double,
    val bestErrors: Int,
    val bestStars: Int,
    val playCount: Int,
    val avgTimeLast10: Double,
    val updatedAt: String,
)

/** 本地打卡状态。 */
data class Checkin(val days: Int, val lastDate: String, val streak: Int)

/** 本地存档根对象，对应 save/profile.json。 */
data class Profile(
    val schemaVersion: Int = 1,
    val player: PlayerInfo = PlayerInfo("玩家", ""),
    val settings: Settings = Settings(),
    val records: Map<String, Record> = emptyMap(),
    val achievements: Map<String, String> = emptyMap(),
    val checkin: Checkin = Checkin(0, "", 0),
    val unlockedThemes: List<String> = emptyList(),
    val unlockedPacks: List<String> = emptyList(),
    val recentRuns: Map<String, List<RunEntry>> = emptyMap(),
)
