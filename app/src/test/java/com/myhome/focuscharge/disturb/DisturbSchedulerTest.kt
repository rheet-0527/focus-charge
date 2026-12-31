package com.myhome.focuscharge.disturb

import com.myhome.focuscharge.core.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DisturbSchedulerTest {

    private val config = DisturbTestFixtures.config()

    @Test
    fun `关闭干扰或主开关关闭时零产出`() {
        val scheduler = DisturbScheduler(config, Random(11))
        val noneSnap = DisturbTestFixtures.playingSnapshot(profile = "none")
        val enabledSnap = DisturbTestFixtures.playingSnapshot(profile = "heavy")
        for (sec in 0..60) {
            val t = sec.toDouble()
            assertTrue(scheduler.tick(t, noneSnap).isEmpty)
            assertTrue(scheduler.tick(t, enabledSnap, masterEnabled = false).isEmpty)
        }
    }

    @Test
    fun `预览与结算阶段零干扰`() {
        val scheduler = DisturbScheduler(config, Random(12))
        for (phase in listOf(GamePhase.PREVIEW, GamePhase.COUNTDOWN, GamePhase.RESULT, GamePhase.IDLE)) {
            val snap = DisturbTestFixtures.playingSnapshot(profile = "heavy", phase = phase)
            for (sec in 0..30) {
                assertTrue(scheduler.tick(sec.toDouble(), snap).isEmpty)
            }
        }
    }

    @Test
    fun `地狱档连续推进会产生四类干扰且每帧都满足硬限`() {
        val scheduler = DisturbScheduler(config, Random(42))
        val snap = DisturbTestFixtures.playingSnapshot(profile = "heavy")
        var sawSmoke = false
        var sawShell = false
        var sawFlash = false
        var sawShake = false
        for (step in 0..600) {
            val frame = scheduler.tick(step * 0.1, snap)
            assertTrue(frame.smoke.all { it.opacity <= config.smokeMaxOpacityLimit + 1e-6f })
            assertTrue(frame.smoke.mapNotNull { it.cellId }.distinct().size <= config.avoidCoverCells)
            assertTrue(frame.shells.size <= 1)
            val pulse = frame.flash
            assertTrue(pulse == null || pulse.alpha <= config.flashAlpha + 1e-6f)
            sawSmoke = sawSmoke || frame.smoke.isNotEmpty()
            sawShell = sawShell || frame.shells.isNotEmpty()
            sawFlash = sawFlash || frame.flash != null
            sawShake = sawShake || frame.shake.active
        }
        assertTrue("未产生烟雾", sawSmoke)
        assertTrue("未产生炮弹", sawShell)
        assertTrue("未产生闪光", sawFlash)
        assertTrue("未产生抖动", sawShake)
    }

    @Test
    fun `相同种子产生完全一致的帧序列`() {
        val snap = DisturbTestFixtures.playingSnapshot(profile = "medium")
        val a = DisturbScheduler(config, Random(2026))
        val b = DisturbScheduler(config, Random(2026))
        for (step in 0..200) {
            val t = step * 0.1
            assertEquals(a.tick(t, snap), b.tick(t, snap))
        }
    }

    @Test
    fun `重置后回到干净状态且画质档位影响飘尘数量`() {
        val snap = DisturbTestFixtures.playingSnapshot(profile = "heavy")
        val low = DisturbScheduler(config, Random(7))
        val high = DisturbScheduler(config, Random(7))
        val lowFrame = low.tick(0.5, snap, quality = "low")
        val highFrame = high.tick(0.5, snap, quality = "high")
        assertTrue(lowFrame.drift.size < highFrame.drift.size)
        low.reset()
        assertTrue(low.tick(0.6, snap).drift.size <= highFrame.drift.size)
    }
}
