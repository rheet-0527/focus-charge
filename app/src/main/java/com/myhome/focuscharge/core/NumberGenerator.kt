package com.myhome.focuscharge.core

import com.myhome.focuscharge.content.GeneratorSpec
import com.myhome.focuscharge.utils.MiniJson

/** 解析 pack_number.manifest.generator，把生成参数转成目标序列；未配置或未知生成器回退 1..N。 */
object NumberGenerator {
    private const val SCHULTE_NUMBER = "schulte_number"

    fun targets(count: Int, spec: GeneratorSpec?): List<CardItem> {
        if (spec == null || spec.name != SCHULTE_NUMBER) return BoardGenerator.numberTargets(count)
        val params = spec.params
        val start = MiniJson.asInt(params["start"], 1)
        val step = MiniJson.asInt(params["step"], 1).coerceAtLeast(1)
        val descending = MiniJson.asString(params["order"]) == "desc"
        return BoardGenerator.numberTargets(count, start = start, step = step, descending = descending)
    }
}
