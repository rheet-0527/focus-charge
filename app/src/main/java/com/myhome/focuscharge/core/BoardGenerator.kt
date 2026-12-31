package com.myhome.focuscharge.core

import kotlin.random.Random

/** 棋盘生成：targetSequence + distractors 洗牌，供数字模式与文字模式共用。 */
object BoardGenerator {
    /**
     * 数字模式目标序列：默认 1..count；可按生成器参数指定 start/step 与升降序。
     * id 固定为 t1..tN 并按目标顺序递增，E2E 可按 id 排序驱动点击。
     */
    fun numberTargets(
        count: Int,
        start: Int = 1,
        step: Int = 1,
        descending: Boolean = false,
    ): List<CardItem> {
        require(count > 0) { "目标数量必须为正数" }
        require(step > 0) { "步长必须为正数" }
        val values = (0 until count).map { start + it * step }
        val ordered = if (descending) values.reversed() else values
        return ordered.mapIndexed { index, value ->
            CardItem(id = "t${index + 1}", text = value.toString(), orderIndex = index)
        }
    }

    /** 构造棋盘；id 必须全局唯一，且不允许干扰卡与目标卡文本重复。 */
    fun buildBoard(
        targets: List<CardItem>,
        distractors: List<CardItem>,
        random: Random = Random.Default,
    ): List<CardItem> {
        require(targets.isNotEmpty()) { "目标序列不能为空" }
        val all = targets + distractors
        require(all.map { it.id }.toSet().size == all.size) { "棋盘卡片 id 重复" }
        val targetTexts = targets.map { it.text }.toSet()
        require(distractors.none { it.text in targetTexts }) { "干扰卡文本与目标卡重复" }
        val mutable = all.toMutableList()
        for (i in mutable.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = mutable[i]
            mutable[i] = mutable[j]
            mutable[j] = tmp
        }
        return mutable.toList()
    }

    /** 数字模式棋盘：cellCount 格恰好是 1..cellCount 的乱序排列，无干扰卡。 */
    fun numberBoard(cellCount: Int, random: Random = Random.Default): List<CardItem> =
        buildBoard(numberTargets(cellCount), emptyList(), random)
}
