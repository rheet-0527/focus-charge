package com.myhome.focuscharge.core

/** 星级计算：有效用时 = 原始用时 + 失误数 × 惩罚系数。 */
object StarCalculator {
    fun effectiveTime(elapsedSec: Double, errors: Int, penaltySec: Double): Double {
        require(elapsedSec >= 0.0 && errors >= 0 && penaltySec >= 0.0) { "计时、失误与惩罚系数不得为负" }
        return elapsedSec + errors * penaltySec
    }

    /** 阈值含边界：effective <= fast 得 3 星，<= slow 得 2 星，否则 1 星。 */
    fun stars(effectiveTimeSec: Double, starTime: Pair<Double, Double>): Int = when {
        effectiveTimeSec <= starTime.first -> 3
        effectiveTimeSec <= starTime.second -> 2
        else -> 1
    }
}
