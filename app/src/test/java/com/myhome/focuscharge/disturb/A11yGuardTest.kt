package com.myhome.focuscharge.disturb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class A11yGuardTest {

    private val config = DisturbTestFixtures.config()

    private fun denseFrame(): DisturbFrame = DisturbFrame(
        smoke = (1..6).map { idx ->
            SmokePuff(
                id = idx,
                cellId = "t$idx",
                radiusRatio = 0.4f,
                opacity = 0.95f,
                bornSec = 0.0,
                lifeSec = 3.0,
                ageSec = 1.0,
            )
        },
        shells = (1..3).map {
            ShellProjectile(it, 0f, 0.5f, 1f, 0.5f, 0.3, true)
        },
        flash = FlashPulse(1, 0.9f, 0.0, 0.2),
        shake = ShakeOffset(0.8f, -0.7f),
        drift = (1..30).map { DriftMote(it, 0.5f, 0.5f, 3f, 0.9f) },
    )

    @Test
    fun `关闭干扰时任何输入都被清零`() {
        val out = A11yGuard.sanitize(denseFrame(), emptySet(), config, "none")
        assertTrue(out.isEmpty)
    }

    @Test
    fun `烟雾透明度硬限零点五且并发覆盖未点击卡不超过两张`() {
        val out = A11yGuard.sanitize(denseFrame(), emptySet(), config, "heavy")
        assertTrue(out.smoke.isNotEmpty())
        assertTrue(out.smoke.all { it.opacity <= config.smokeMaxOpacityLimit + 1e-6f })
        assertEquals(config.avoidCoverCells, out.smoke.size)
        val covered = out.smoke.mapNotNull { it.cellId }.distinct().count { it !in emptySet<String>() }
        assertTrue("覆盖 $covered 张未点击卡", covered <= config.avoidCoverCells)
    }

    @Test
    fun `已点击卡片不占用遮挡预算`() {
        val occupied = (1..4).map { "t$it" }.toSet()
        val out = A11yGuard.sanitize(denseFrame(), occupied, config, "heavy")
        val unclickedCovered = out.smoke.mapNotNull { it.cellId }
            .distinct().count { it !in occupied }
        assertTrue(unclickedCovered <= config.avoidCoverCells)
        assertEquals(config.smokeMaxConcurrent, out.smoke.size)
    }

    @Test
    fun `炮弹最多单发且闪光与抖动受硬限`() {
        val out = A11yGuard.sanitize(denseFrame(), emptySet(), config, "heavy")
        assertEquals(1, out.shells.size)
        val pulse = out.flash
        assertTrue(pulse != null && pulse.alpha <= config.flashAlpha + 1e-6f)
        assertTrue(abs(out.shake.dx) <= config.shellShakeAmplitude + 1e-6f)
        assertTrue(abs(out.shake.dy) <= config.shellShakeAmplitude + 1e-6f)
        assertTrue(out.drift.all { it.alpha <= 0.35f })
    }
}
