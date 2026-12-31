package com.myhome.focuscharge.update

import com.myhome.focuscharge.utils.MiniJson
import java.io.File

/** 更新检查的本地节流状态：上次成功检查时间 + 用户点「稍后」跳过的版本号。 */
data class UpdatePrefsState(
    val lastCheckMs: Long = 0L,
    val skippedVersionCode: Int = 0,
)

/**
 * 存放在 `filesDir/update_state.json` 的小状态文件（不进存档 schema）。
 * 读写失败一律回退默认值：更新状态丢了最多多查一次，不能影响主流程。
 */
class UpdatePrefs(private val file: File) {

    fun load(): UpdatePrefsState {
        val text = runCatching { if (file.isFile) file.readText(Charsets.UTF_8) else null }.getOrNull()
            ?: return UpdatePrefsState()
        val root = runCatching { MiniJson.asObject(MiniJson.parse(text)) }.getOrNull()
            ?: return UpdatePrefsState()
        return UpdatePrefsState(
            lastCheckMs = MiniJson.asDouble(root["last_check_ms"], 0.0).toLong().coerceAtLeast(0L),
            skippedVersionCode = MiniJson.asInt(root["skipped_version_code"], 0).coerceAtLeast(0),
        )
    }

    fun save(state: UpdatePrefsState) {
        runCatching {
            file.parentFile?.mkdirs()
            val body = MiniJson.stringify(
                mapOf(
                    "last_check_ms" to state.lastCheckMs,
                    "skipped_version_code" to state.skippedVersionCode,
                )
            )
            file.writeText(body + "\n", Charsets.UTF_8)
        }
    }
}
