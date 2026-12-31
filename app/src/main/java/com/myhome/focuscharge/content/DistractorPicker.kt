package com.myhome.focuscharge.content

import kotlin.random.Random

/**
 * 文字模式干扰卡选取，严格按优先级：
 * 1. 同包其他 sequence 的 items（当前 sequence 的 items 因属于目标文本被剔除）
 * 2. 同 category 的其他内容包
 * 3. icon_lib 的图标名（带 imagePath）
 * 目标文本、重复文本一律不取；池不足时返回全部可用项，由调用方决定留空格并告警。
 */
object DistractorPicker {
    fun pick(
        targetTexts: Set<String>,
        currentPack: LoadedPack,
        allPacks: List<LoadedPack>,
        iconLibrary: IconLibrary,
        count: Int,
        random: Random = Random.Default,
    ): List<DistractorCandidate> {
        if (count <= 0) return emptyList()
        val chosen = LinkedHashMap<String, DistractorCandidate>()

        fun draw(pool: List<DistractorCandidate>) {
            if (chosen.size >= count) return
            val allowed = pool
                .filter { it.text.isNotBlank() && it.text !in targetTexts && it.text !in chosen }
                .distinctBy { it.text }
                .shuffled(random)
            for (candidate in allowed) {
                if (chosen.size >= count) break
                chosen[candidate.text] = candidate
            }
        }

        draw(packCandidates(currentPack))
        if (chosen.size < count) {
            val category = currentPack.manifest.category
            draw(
                allPacks
                    .filter { it.packId != currentPack.packId && it.manifest.category == category }
                    .flatMap { packCandidates(it) }
            )
        }
        if (chosen.size < count) {
            draw(iconLibrary.icons.map { DistractorCandidate(it.name, "icon_lib/${it.file}") })
        }
        return chosen.values.toList()
    }

    private fun packCandidates(pack: LoadedPack): List<DistractorCandidate> =
        pack.sequences.flatMap { seq ->
            seq.items.map { item -> DistractorCandidate(item.text, item.image) }
        }
}
