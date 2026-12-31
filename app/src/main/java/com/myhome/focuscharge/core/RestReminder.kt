package com.myhome.focuscharge.core

/**
 * 休息提醒计时：只在「对局活跃期」（预览 / 倒数 / 对局）累计真实经过时间，
 * 首次跨过阈值时返回 true（一轮只提醒一次），退出对局由调用方 reset()。
 * 纯 Kotlin，时间由调用方传入，可在 JVM 单测里精确驱动。
 */
class RestReminder(thresholdSec: Double) {

    private val thresholdMs: Double = thresholdSec.coerceAtLeast(0.0) * 1000.0
    private var activeMs: Double = 0.0
    private var lastMs: Double? = null
    private var reminded: Boolean = false

    val elapsedSec: Double get() = activeMs / 1000.0
    val isReminded: Boolean get() = reminded

    /**
     * active=true 时累计与上次调用之间的间隔（单次最多计 MAX_GAP_MS，防止从暂停恢复时一次性灌入）；
     * active=false 表示当前不在活跃期，断开计时链但不重置累计值。
     * @return 本次调用是否刚好触发提醒。
     */
    fun tick(nowMs: Double, active: Boolean): Boolean {
        if (!active) {
            lastMs = null
            return false
        }
        lastMs?.let { prev -> activeMs += (nowMs - prev).coerceIn(0.0, MAX_GAP_MS) }
        lastMs = nowMs
        if (!reminded && activeMs >= thresholdMs) {
            reminded = true
            return true
        }
        return false
    }

    /** 新一轮对局 / 退出对局时清零。 */
    fun reset() {
        activeMs = 0.0
        lastMs = null
        reminded = false
    }

    private companion object {
        const val MAX_GAP_MS = 2000.0
    }
}
