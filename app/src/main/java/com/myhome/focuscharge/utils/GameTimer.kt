package com.myhome.focuscharge.utils

/** 可注入时钟，使计时逻辑在 JVM 单测中确定性可跑。 */
interface Clock {
    fun nowMillis(): Long
}

/** 生产时钟：单调时钟，不受系统时间回拨影响。 */
object SystemElapsedClock : Clock {
    override fun nowMillis(): Long = android.os.SystemClock.elapsedRealtime()
}

/** 对局计时器：支持开始、暂停、继续、重置，暂停期间不计入用时。 */
class GameTimer(private val clock: Clock) {
    private var startedAt = 0L
    private var accumulated = 0L
    private var running = false

    val isRunning: Boolean get() = running

    fun start() {
        accumulated = 0L
        startedAt = clock.nowMillis()
        running = true
    }

    fun pause() {
        if (running) {
            accumulated += (clock.nowMillis() - startedAt).coerceAtLeast(0L)
            running = false
        }
    }

    fun resume() {
        if (!running) {
            startedAt = clock.nowMillis()
            running = true
        }
    }

    fun reset() {
        accumulated = 0L
        running = false
    }

    fun elapsedSec(): Double {
        val active = if (running) (clock.nowMillis() - startedAt).coerceAtLeast(0L) else 0L
        return (accumulated + active) / 1000.0
    }
}
