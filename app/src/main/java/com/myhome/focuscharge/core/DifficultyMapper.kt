package com.myhome.focuscharge.core

import com.myhome.focuscharge.utils.MiniJson

/** 文字模式条目数到难度档位的映射。 */
data class TextLevelMapping(val maxItems: Int, val levelId: String)

/** 解析 difficulty_config.json；纯 Kotlin，可在 JVM 单测直接构造。 */
class DifficultyMapper(jsonText: String) {
    val timePenaltySec: Double
    val levels: List<LevelConfig>
    val textMapping: List<TextLevelMapping>

    init {
        val root = MiniJson.asObject(MiniJson.parse(jsonText))
            ?: throw IllegalArgumentException("difficulty_config 根节点必须是对象")
        timePenaltySec = MiniJson.asDouble(root["time_penalty_sec"], 2.0)
        levels = MiniJson.asArray(root["levels"]).orEmpty().mapNotNull { item ->
            val o = MiniJson.asObject(item) ?: return@mapNotNull null
            val star = MiniJson.asArray(o["star_time"]) ?: return@mapNotNull null
            if (star.size < 2) return@mapNotNull null
            LevelConfig(
                id = MiniJson.asString(o["id"]) ?: return@mapNotNull null,
                name = MiniJson.asString(o["name"]) ?: return@mapNotNull null,
                rows = MiniJson.asInt(o["rows"], 0),
                cols = MiniJson.asInt(o["cols"], 0),
                cellCount = MiniJson.asInt(o["cell_count"], 0),
                starTimeFastSec = MiniJson.asDouble(star[0], 0.0),
                starTimeSlowSec = MiniJson.asDouble(star[1], 0.0),
                disturbProfile = MiniJson.asString(o["disturb_profile"]) ?: "none",
                previewSec = MiniJson.asInt(o["preview_sec"], 4),
            )
        }
        textMapping = MiniJson.asArray(root["text_mapping"]).orEmpty().mapNotNull { item ->
            val o = MiniJson.asObject(item) ?: return@mapNotNull null
            val max = MiniJson.asInt(o["max_items"], 0)
            val id = MiniJson.asString(o["level_id"]) ?: return@mapNotNull null
            if (max <= 0) null else TextLevelMapping(max, id)
        }.sortedBy { it.maxItems }
        require(levels.isNotEmpty()) { "difficulty_config 至少需要一个难度档位" }
    }

    fun level(levelId: String): LevelConfig? = levels.firstOrNull { it.id == levelId }

    /** 文字模式按 items 数量从 text_mapping 升序匹配首个 max_items >= count 的档位。 */
    fun levelForTextItems(itemCount: Int): LevelConfig? {
        val mapped = textMapping.firstOrNull { itemCount <= it.maxItems } ?: return null
        return level(mapped.levelId)
    }
}
