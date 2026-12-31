package com.myhome.focuscharge.core

/** 一次点击的纯判定结果。 */
data class ClickOutcome(
    val hit: Boolean,
    val finished: Boolean,
    val expectedCardId: String?,
)

/** 点击校验只做一件事：clicked.id 是否等于 targetSequence[targetIndex].id。 */
object ClickValidator {
    fun validate(cardId: String, targetIndex: Int, targetSequence: List<CardItem>): ClickOutcome {
        val expected = targetSequence.getOrNull(targetIndex)
        if (expected == null || cardId != expected.id) {
            return ClickOutcome(hit = false, finished = false, expectedCardId = expected?.id)
        }
        val nextIndex = targetIndex + 1
        return ClickOutcome(hit = true, finished = nextIndex >= targetSequence.size, expectedCardId = expected.id)
    }
}
