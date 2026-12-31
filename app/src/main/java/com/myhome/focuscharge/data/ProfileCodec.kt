package com.myhome.focuscharge.data

import com.myhome.focuscharge.utils.MiniJson

/** save/profile.json 编解码：缺字段深度合并默认值，损坏时由调用方决定是否回退。 */
object ProfileCodec {
    private val FREE_THEMES = listOf("warm_terracotta", "default_dark", "default_light")
    private val FREE_PACKS = listOf("pack_number", "pack_icon_seq", "pack_chinese", "pack_english")

    fun defaults(today: String): Profile = Profile(
        schemaVersion = 1,
        player = PlayerInfo("玩家", today),
        settings = Settings(),
        records = emptyMap(),
        achievements = emptyMap(),
        checkin = Checkin(0, "", 0),
        unlockedThemes = FREE_THEMES,
        unlockedPacks = FREE_PACKS,
        recentRuns = emptyMap(),
    )

    /** 致命损坏（非 JSON / 根非对象 / schema_version 非法）时抛异常，供 Store 备份现场。 */
    fun decodeOrThrow(text: String, today: String): Profile {
        val root = MiniJson.asObject(MiniJson.parse(text))
            ?: throw IllegalArgumentException("存档根对象不是 JSON object")
        val version = MiniJson.asInt(root["schema_version"], -1)
        require(version >= 1) { "非法 schema_version=$version" }
        // Schema 只增不改：更高版本的存档仍按已知字段读取，未识别字段自动忽略
        val player = MiniJson.asObject(root["player"])?.let { p ->
            PlayerInfo(
                nickname = MiniJson.asString(p["nickname"]) ?: "玩家",
                createdAt = MiniJson.asString(p["created_at"]) ?: today,
            )
        } ?: PlayerInfo("玩家", today)

        val settings = MiniJson.asObject(root["settings"])?.let { s ->
            Settings(
                sound = MiniJson.asBool(s["sound"], true),
                vibration = MiniJson.asBool(s["vibration"], true),
                disturbEnabled = MiniJson.asBool(s["disturb_enabled"], true),
                quality = validQuality(MiniJson.asString(s["quality"])),
                theme = MiniJson.asString(s["theme"]) ?: "warm_terracotta",
                orientation = validOrientation(MiniJson.asString(s["orientation"])),
            )
        } ?: Settings()

        val records = MiniJson.asObject(root["records"]).orEmpty().mapNotNull { (key, value) ->
            val r = MiniJson.asObject(value) ?: return@mapNotNull null
            key to Record(
                bestTime = MiniJson.asDouble(r["best_time"], 0.0),
                bestErrors = MiniJson.asInt(r["best_errors"], 0),
                bestStars = MiniJson.asInt(r["best_stars"], 0),
                playCount = MiniJson.asInt(r["play_count"], 0),
                avgTimeLast10 = MiniJson.asDouble(r["avg_time_last10"], 0.0),
                updatedAt = MiniJson.asString(r["updated_at"]) ?: today,
            )
        }.toMap()

        val achievements = MiniJson.asObject(root["achievements"]).orEmpty()
            .mapNotNull { (k, v) -> MiniJson.asString(v)?.let { k to it } }
            .toMap()

        val checkin = MiniJson.asObject(root["checkin"])?.let { c ->
            Checkin(
                days = MiniJson.asInt(c["days"], 0),
                lastDate = MiniJson.asString(c["last_date"]) ?: "",
                streak = MiniJson.asInt(c["streak"], 0),
            )
        } ?: Checkin(0, "", 0)

        val recentRuns = MiniJson.asObject(root["recent_runs"]).orEmpty().mapNotNull recentRuns@{ (key, value) ->
            val list = MiniJson.asArray(value) ?: return@recentRuns null
            val runs = list.mapNotNull { item ->
                val r = MiniJson.asObject(item) ?: return@mapNotNull null
                RunEntry(
                    timeSec = MiniJson.asDouble(r["time_sec"], 0.0),
                    errors = MiniJson.asInt(r["errors"], 0),
                    stars = MiniJson.asInt(r["stars"], 0),
                    effectiveTimeSec = MiniJson.asDouble(r["effective_time_sec"], 0.0),
                    at = MiniJson.asString(r["at"]) ?: today,
                )
            }
            key to runs.takeLast(10)
        }.toMap()

        return Profile(
            schemaVersion = version,
            player = player,
            settings = settings,
            records = records,
            achievements = achievements,
            checkin = checkin,
            unlockedThemes = readStringList(root["unlocked_themes"]) ?: FREE_THEMES,
            unlockedPacks = readStringList(root["unlocked_packs"]) ?: FREE_PACKS,
            recentRuns = recentRuns,
        )
    }

    /** 容错入口：解析失败直接回退默认存档，不抛给调用方。 */
    fun decode(text: String, today: String): Profile =
        runCatching { decodeOrThrow(text, today) }.getOrElse { defaults(today) }

    fun encode(profile: Profile): String {
        val root = LinkedHashMap<String, Any?>()
        root["schema_version"] = profile.schemaVersion
        root["player"] = linkedMapOf(
            "nickname" to profile.player.nickname,
            "created_at" to profile.player.createdAt,
        )
        root["settings"] = linkedMapOf(
            "sound" to profile.settings.sound,
            "vibration" to profile.settings.vibration,
            "disturb_enabled" to profile.settings.disturbEnabled,
            "quality" to profile.settings.quality,
            "theme" to profile.settings.theme,
            "orientation" to profile.settings.orientation,
        )
        root["records"] = profile.records.entries.associate { (k, r) ->
            k to linkedMapOf(
                "best_time" to r.bestTime,
                "best_errors" to r.bestErrors,
                "best_stars" to r.bestStars,
                "play_count" to r.playCount,
                "avg_time_last10" to r.avgTimeLast10,
                "updated_at" to r.updatedAt,
            )
        }
        root["achievements"] = profile.achievements
        root["checkin"] = linkedMapOf(
            "days" to profile.checkin.days,
            "last_date" to profile.checkin.lastDate,
            "streak" to profile.checkin.streak,
        )
        root["unlocked_themes"] = profile.unlockedThemes
        root["unlocked_packs"] = profile.unlockedPacks
        root["recent_runs"] = profile.recentRuns.entries.associate { (k, runs) ->
            k to runs.map { run ->
                linkedMapOf(
                    "time_sec" to run.timeSec,
                    "errors" to run.errors,
                    "stars" to run.stars,
                    "effective_time_sec" to run.effectiveTimeSec,
                    "at" to run.at,
                )
            }
        }
        return MiniJson.stringify(root) + "\n"
    }

    private fun validQuality(value: String?): String =
        if (value in setOf("low", "mid", "high")) value!! else "mid"

    private fun validOrientation(value: String?): String =
        if (value in setOf("portrait", "landscape", "auto")) value!! else "portrait"

    private fun readStringList(value: Any?): List<String>? {
        val arr = MiniJson.asArray(value) ?: return null
        return arr.mapNotNull { MiniJson.asString(it) }
    }
}
