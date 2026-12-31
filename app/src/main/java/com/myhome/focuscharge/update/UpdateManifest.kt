package com.myhome.focuscharge.update

import com.myhome.focuscharge.utils.MiniJson

/**
 * 在线升级清单（`version.json`，随 GitHub Release 一起发布）。
 * 字段由 `tools/make_update_manifest.py` 生成，`schema/update_manifest.schema.json` 同源约束。
 */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val notes: String,
)

object UpdateManifestParser {
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val VERSION_NAME = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$")

    /** 解析失败抛 IllegalArgumentException（中文原因，可直接展示给用户）。 */
    fun parse(text: String): UpdateManifest {
        val root = MiniJson.asObject(MiniJson.parse(text))
            ?: throw IllegalArgumentException("更新信息不是 JSON 对象")
        val versionCode = MiniJson.asInt(root["version_code"], 0)
        if (versionCode <= 0) throw IllegalArgumentException("更新信息缺少 version_code")
        val versionName = MiniJson.asString(root["version_name"])?.trim().orEmpty()
        if (!VERSION_NAME.matches(versionName)) throw IllegalArgumentException("更新信息 version_name 不合法")
        val apkUrl = MiniJson.asString(root["apk_url"])?.trim().orEmpty()
        if (apkUrl.isEmpty()) throw IllegalArgumentException("更新信息缺少 apk_url")
        val sha256 = MiniJson.asString(root["sha256"])?.trim()?.lowercase().orEmpty()
        if (!SHA256.matches(sha256)) throw IllegalArgumentException("更新信息 sha256 不是 64 位十六进制")
        val sizeBytes = MiniJson.asInt(root["size_bytes"], 0).toLong()
        if (sizeBytes <= 0) throw IllegalArgumentException("更新信息缺少 size_bytes")
        return UpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            notes = MiniJson.asString(root["notes"]).orEmpty(),
        )
    }

    /**
     * apk_url 支持绝对地址（http/https）或「清单同目录下的文件名」：
     * 清单为 .../releases/latest/download/version.json 时，apk_url=xxx.apk
     * 解析到 .../releases/latest/download/xxx.apk，保证清单与 APK 来自同一发布。
     */
    fun resolveApkUrl(manifestUrl: String, apkUrl: String): String {
        val trimmed = apkUrl.trim()
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) return trimmed
        val base = manifestUrl.substringBefore('?').substringBefore('#')
        val dir = base.substringBeforeLast('/', missingDelimiterValue = "")
        return "$dir/${trimmed.trimStart('/')}"
    }
}
