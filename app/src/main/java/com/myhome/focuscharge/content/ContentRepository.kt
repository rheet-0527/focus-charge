package com.myhome.focuscharge.content

import com.myhome.focuscharge.utils.MiniJson

/**
 * 内容包仓库：唯一入口为 config/content_registry.json，按 order 加载 pack_*。
 * 单个包/单条序列解析失败只跳过该项并写入 issues，不阻塞启动。
 */
class ContentRepository(
    val packs: List<LoadedPack>,
    val iconLibrary: IconLibrary,
    val issues: List<LoadIssue>,
) {
    fun pack(packId: String): LoadedPack? = packs.firstOrNull { it.packId == packId }

    fun sequence(packId: String, sequenceId: String): SequenceDef? = pack(packId)?.sequence(sequenceId)

    private data class RegistryEntry(
        val packId: String,
        val path: String,
        val order: Int,
        val builtin: Boolean,
    )

    companion object {
        private const val REGISTRY_PATH = "config/content_registry.json"
        private const val ICON_INDEX_PATH = "icon_lib/index.json"
        private val SUPPORTED_GENERATORS = setOf("schulte_number")
        private val ITEM_TYPES = setOf("text", "image", "mixed")

        fun load(source: AssetSource, appVersion: String): ContentRepository {
            val issues = mutableListOf<LoadIssue>()
            val iconLibrary = loadIconLibrary(source, issues)
            val registryText = source.read(REGISTRY_PATH)
            if (registryText == null) {
                issues += LoadIssue(REGISTRY_PATH, "注册表不存在")
                return ContentRepository(emptyList(), iconLibrary, issues)
            }
            val registry = parseObject(registryText, REGISTRY_PATH, issues)
                ?: return ContentRepository(emptyList(), iconLibrary, issues)
            val entries = parseRegistryEntries(registry, issues)
            val packs = entries.mapNotNull { entry -> loadPack(source, entry, appVersion, issues) }
            return ContentRepository(packs, iconLibrary, issues)
        }

        private fun parseRegistryEntries(registry: Map<String, Any?>, issues: MutableList<LoadIssue>): List<RegistryEntry> {
            val raw = MiniJson.asArray(registry["packs"])
            if (raw == null) {
                issues += LoadIssue(REGISTRY_PATH, "packs 必须为数组")
                return emptyList()
            }
            val entries = mutableListOf<RegistryEntry>()
            val seen = mutableSetOf<String>()
            raw.forEachIndexed { index, item ->
                val where = "$REGISTRY_PATH#packs[$index]"
                val obj = MiniJson.asObject(item)
                if (obj == null) {
                    issues += LoadIssue(where, "条目必须为对象")
                    return@forEachIndexed
                }
                val packId = MiniJson.asString(obj["pack_id"])?.trim().orEmpty()
                val path = MiniJson.asString(obj["path"])?.trim().orEmpty().trimEnd('/')
                if (packId.isEmpty() || path.isEmpty()) {
                    issues += LoadIssue(where, "缺少 pack_id 或 path")
                    return@forEachIndexed
                }
                if (!seen.add(packId)) {
                    issues += LoadIssue(where, "pack_id 重复：$packId")
                    return@forEachIndexed
                }
                entries += RegistryEntry(
                    packId = packId,
                    path = path,
                    order = MiniJson.asInt(obj["order"], index + 1),
                    builtin = MiniJson.asBool(obj["builtin"], true),
                )
            }
            return entries.sortedBy { it.order }
        }

        private fun loadPack(
            source: AssetSource,
            entry: RegistryEntry,
            appVersion: String,
            issues: MutableList<LoadIssue>,
        ): LoadedPack? {
            val manifestPath = "${entry.path}/manifest.json"
            val manifestText = source.read(manifestPath)
            if (manifestText == null) {
                issues += LoadIssue(manifestPath, "manifest.json 不存在")
                return null
            }
            val manifestObj = parseObject(manifestText, manifestPath, issues) ?: return null
            val manifest = try {
                parseManifest(manifestObj, entry)
            } catch (e: IllegalArgumentException) {
                issues += LoadIssue(manifestPath, e.message ?: "manifest 解析失败")
                return null
            }
            val minVersion = manifest.minAppVersion
            if (!minVersion.isNullOrBlank() && !SemVer.isAtLeast(appVersion, minVersion)) {
                issues += LoadIssue(manifestPath, "需要应用版本 >= $minVersion（当前 $appVersion）")
                return null
            }
            return when (manifest.type) {
                "generated" -> {
                    val generator = manifest.generator
                    if (generator == null) {
                        issues += LoadIssue(manifestPath, "生成型内容包缺少 generator")
                        return null
                    }
                    if (generator.name !in SUPPORTED_GENERATORS) {
                        issues += LoadIssue(manifestPath, "不支持的生成器 ${generator.name}")
                        return null
                    }
                    LoadedPack(manifest)
                }
                "static" -> loadStaticPack(source, entry, manifest, issues)
                else -> {
                    issues += LoadIssue(manifestPath, "未知内容包类型 ${manifest.type}")
                    null
                }
            }
        }

        private fun loadStaticPack(
            source: AssetSource,
            entry: RegistryEntry,
            manifest: PackManifest,
            issues: MutableList<LoadIssue>,
        ): LoadedPack? {
            val seqFile = manifest.sequenceFile?.takeIf { it.isNotBlank() } ?: "sequences.json"
            val seqPath = "${entry.path}/$seqFile"
            val seqText = source.read(seqPath)
            if (seqText == null) {
                issues += LoadIssue(seqPath, "题库文件不存在")
                return null
            }
            val seqObj = parseObject(seqText, seqPath, issues) ?: return null
            val docPackId = MiniJson.asString(seqObj["pack_id"])
            if (docPackId != manifest.packId) {
                issues += LoadIssue(seqPath, "pack_id=$docPackId 与 manifest 不一致")
                return null
            }
            val rawSeqs = MiniJson.asArray(seqObj["sequences"]).orEmpty()
            val sequences = mutableListOf<SequenceDef>()
            val seenIds = mutableSetOf<String>()
            rawSeqs.forEachIndexed { index, raw ->
                val where = "$seqPath#sequences[$index]"
                val def = try {
                    parseSequence(raw)
                } catch (e: IllegalArgumentException) {
                    issues += LoadIssue(where, e.message ?: "序列解析失败")
                    null
                }
                if (def != null) {
                    if (seenIds.add(def.id)) {
                        sequences += def
                    } else {
                        issues += LoadIssue("$seqPath#${def.id}", "sequence id 在包内重复，已跳过")
                    }
                }
            }
            return LoadedPack(manifest, sequences)
        }

        private fun parseManifest(obj: Map<String, Any?>, entry: RegistryEntry): PackManifest {
            val packId = MiniJson.asString(obj["pack_id"])?.trim().orEmpty()
            require(packId.isNotEmpty()) { "缺少 pack_id" }
            require(packId == entry.packId) { "manifest.pack_id=$packId 与注册表 ${entry.packId} 不一致" }
            val packName = MiniJson.asString(obj["pack_name"])?.trim().orEmpty()
            require(packName.isNotEmpty()) { "缺少 pack_name" }
            val packVersion = MiniJson.asString(obj["pack_version"])?.trim().orEmpty()
            require(packVersion.isNotEmpty()) { "缺少 pack_version" }
            val schemaVersion = MiniJson.asInt(obj["schema_version"], 0)
            require(schemaVersion >= 1) { "schema_version 必须 >= 1" }
            val type = MiniJson.asString(obj["type"])?.trim().orEmpty()
            require(type == "generated" || type == "static") { "未知内容包类型 $type" }
            val category = MiniJson.asString(obj["category"])?.trim().orEmpty()
            require(category.isNotEmpty()) { "缺少 category" }
            val unlock = MiniJson.asObject(obj["unlock"]) ?: mapOf("type" to "free")
            val generator = MiniJson.asObject(obj["generator"])?.let { gen ->
                val name = MiniJson.asString(gen["name"])?.trim().orEmpty()
                require(name.isNotEmpty()) { "generator 缺少 name" }
                GeneratorSpec(
                    name = name,
                    params = MiniJson.asObject(gen["params"]) ?: emptyMap(),
                    hintTemplate = MiniJson.asString(gen["hint_template"]),
                )
            }
            return PackManifest(
                packId = packId,
                packName = packName,
                packVersion = packVersion,
                schemaVersion = schemaVersion,
                type = type,
                category = category,
                description = MiniJson.asString(obj["description"])?.trim()?.takeIf { it.isNotEmpty() },
                grade = MiniJson.asString(obj["grade"])?.trim()?.takeIf { it.isNotEmpty() },
                builtin = MiniJson.asBool(obj["builtin"], entry.builtin),
                defaultTheme = MiniJson.asString(obj["default_theme"])?.trim()?.takeIf { it.isNotEmpty() },
                sequenceFile = MiniJson.asString(obj["sequence_file"])?.trim()?.takeIf { it.isNotEmpty() },
                unlock = unlock,
                generator = generator,
                minAppVersion = MiniJson.asString(obj["min_app_version"])?.trim()?.takeIf { it.isNotEmpty() },
            )
        }

        private fun parseSequence(raw: Any?): SequenceDef {
            val obj = MiniJson.asObject(raw) ?: throw IllegalArgumentException("序列条目必须为对象")
            val id = MiniJson.asString(obj["id"])?.trim().orEmpty()
            require(id.isNotEmpty()) { "缺少 id" }
            val title = MiniJson.asString(obj["title"])?.trim().orEmpty()
            require(title.isNotEmpty()) { "缺少 title" }
            val difficulty = MiniJson.asInt(obj["difficulty"], 0)
            require(difficulty in 1..5) { "difficulty 应在 1..5，实际 $difficulty" }
            val rawItems = MiniJson.asArray(obj["items"]) ?: throw IllegalArgumentException("缺少 items")
            require(rawItems.size in 3..8) { "items 数量应在 3..8，实际 ${rawItems.size}" }
            val items = rawItems.mapIndexed { index, item ->
                when (item) {
                    is String -> {
                        val text = item.trim()
                        require(text.isNotEmpty()) { "items[$index] 为空" }
                        SequenceItem(text)
                    }
                    is Map<*, *> -> {
                        val itemObj = MiniJson.asObject(item) ?: throw IllegalArgumentException("items[$index] 无法解析")
                        val text = MiniJson.asString(itemObj["text"])?.trim().orEmpty()
                        val image = MiniJson.asString(itemObj["image"])?.trim()?.takeIf { it.isNotEmpty() }
                        require(text.isNotEmpty() || image != null) { "items[$index] 缺少 text/image" }
                        SequenceItem(text.ifEmpty { image.orEmpty() }, image)
                    }
                    else -> throw IllegalArgumentException("items[$index] 类型不支持")
                }
            }
            val texts = items.map { it.text }
            require(texts.toSet().size == texts.size) { "items 存在重复文本" }
            val override = MiniJson.asObject(obj["board_override"])?.let { bo ->
                val rows = MiniJson.asInt(bo["rows"], 0)
                val cols = MiniJson.asInt(bo["cols"], 0)
                require(rows in 1..8 && cols in 1..8) { "board_override 行列应在 1..8" }
                require(rows * cols >= items.size) { "board_override 格子数少于 items 数量" }
                BoardOverride(rows, cols)
            }
            val previewSec = MiniJson.asInt(obj["preview_sec"], 0).takeIf { it in 3..30 }
            return SequenceDef(
                id = id,
                title = title,
                subtitle = MiniJson.asString(obj["subtitle"])?.trim()?.takeIf { it.isNotEmpty() },
                difficulty = difficulty,
                items = items,
                itemType = MiniJson.asString(obj["item_type"])?.takeIf { it in ITEM_TYPES } ?: "text",
                hint = MiniJson.asString(obj["hint"])?.trim()?.takeIf { it.isNotEmpty() },
                tips = MiniJson.asArray(obj["tips"]).orEmpty()
                    .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } },
                supportDisturb = MiniJson.asBool(obj["support_disturb"], true),
                skinTag = MiniJson.asString(obj["skin_tag"])?.trim()?.takeIf { it.isNotEmpty() },
                previewSec = previewSec,
                boardOverride = override,
                tags = MiniJson.asArray(obj["tags"]).orEmpty()
                    .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } },
                source = MiniJson.asString(obj["source"])?.trim()?.takeIf { it.isNotEmpty() },
            )
        }

        private fun parseObject(text: String, path: String, issues: MutableList<LoadIssue>): Map<String, Any?>? {
            val parsed = try {
                MiniJson.parse(text)
            } catch (e: Exception) {
                issues += LoadIssue(path, "JSON 解析失败：${e.message}")
                return null
            }
            val obj = MiniJson.asObject(parsed)
            if (obj == null) {
                issues += LoadIssue(path, "根节点必须为对象")
                return null
            }
            return obj
        }

        private fun loadIconLibrary(source: AssetSource, issues: MutableList<LoadIssue>): IconLibrary {
            val text = source.read(ICON_INDEX_PATH) ?: return IconLibrary.EMPTY
            val obj = parseObject(text, ICON_INDEX_PATH, issues) ?: return IconLibrary.EMPTY
            val groups = MiniJson.asArray(obj["groups"]) ?: return IconLibrary.EMPTY
            val icons = mutableListOf<IconEntry>()
            for (rawGroup in groups) {
                val group = MiniJson.asObject(rawGroup) ?: continue
                val groupId = MiniJson.asString(group["group_id"])?.trim().orEmpty()
                val groupName = MiniJson.asString(group["group_name"])?.trim().orEmpty()
                val rawIcons = MiniJson.asArray(group["icons"]) ?: continue
                for (rawIcon in rawIcons) {
                    val icon = MiniJson.asObject(rawIcon) ?: continue
                    val id = MiniJson.asString(icon["id"])?.trim().orEmpty()
                    val name = MiniJson.asString(icon["name"])?.trim().orEmpty()
                    val file = MiniJson.asString(icon["file"])?.trim().orEmpty()
                    if (id.isNotEmpty() && name.isNotEmpty() && file.isNotEmpty()) {
                        icons += IconEntry(id, name, file, groupId, groupName)
                    }
                }
            }
            return IconLibrary(icons)
        }
    }
}
