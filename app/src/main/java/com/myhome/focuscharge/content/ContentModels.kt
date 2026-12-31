package com.myhome.focuscharge.content

/** 资源读取抽象：Android 端读 AssetManager，JVM 单测用内存 Map 替身。 */
fun interface AssetSource {
    fun read(path: String): String?
}

/** 加载过程中被跳过/降级的项；不阻塞启动，由上层统一记日志。 */
data class LoadIssue(val path: String, val reason: String)

data class BoardOverride(val rows: Int, val cols: Int)

/** 序列中的一项：文本必填；图标类可只给 image，text 作为无障碍/点击校验文本。 */
data class SequenceItem(val text: String, val image: String? = null)

/** 一条文字题（sequence），字段对齐 config/schema/sequence.schema.json。 */
data class SequenceDef(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val difficulty: Int,
    val items: List<SequenceItem>,
    val itemType: String = "text",
    val hint: String? = null,
    val tips: List<String> = emptyList(),
    val supportDisturb: Boolean = true,
    val skinTag: String? = null,
    val previewSec: Int? = null,
    val boardOverride: BoardOverride? = null,
    val tags: List<String> = emptyList(),
    val source: String? = null,
)

/** 生成型内容包（如数字冲锋）的参数。 */
data class GeneratorSpec(
    val name: String,
    val params: Map<String, Any?> = emptyMap(),
    val hintTemplate: String? = null,
)

/** 内容包清单，字段对齐 config/schema/manifest.schema.json。 */
data class PackManifest(
    val packId: String,
    val packName: String,
    val packVersion: String,
    val schemaVersion: Int,
    val type: String,
    val category: String,
    val description: String? = null,
    val grade: String? = null,
    val builtin: Boolean = true,
    val defaultTheme: String? = null,
    val sequenceFile: String? = null,
    val unlock: Map<String, Any?> = emptyMap(),
    val generator: GeneratorSpec? = null,
    val minAppVersion: String? = null,
)

/** 成功加载的内容包：manifest + 静态包的题目列表。 */
data class LoadedPack(
    val manifest: PackManifest,
    val sequences: List<SequenceDef> = emptyList(),
) {
    val packId: String get() = manifest.packId
    val isGenerated: Boolean get() = manifest.type == "generated"
    val isStatic: Boolean get() = manifest.type == "static"

    fun sequence(id: String): SequenceDef? = sequences.firstOrNull { it.id == id }
}

data class IconEntry(
    val id: String,
    val name: String,
    val file: String,
    val groupId: String,
    val groupName: String,
)

/** icon_lib/index.json 的内存形态；空库等价于没有第三优先级干扰源。 */
class IconLibrary(val icons: List<IconEntry> = emptyList()) {
    val isEmpty: Boolean get() = icons.isEmpty()
    val names: Set<String> get() = icons.map { it.name }.toSet()

    companion object {
        val EMPTY = IconLibrary()
    }
}

/** 干扰卡候选；imagePath 为 assets 相对路径（图标库）或包内相对路径。 */
data class DistractorCandidate(val text: String, val imagePath: String? = null)
