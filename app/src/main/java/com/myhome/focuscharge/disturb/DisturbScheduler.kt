package com.myhome.focuscharge.disturb

import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 干扰调度器：只读 GameSnapshot + disturb_config.json，按物理时间推进粒子状态。
 * 纯 Kotlin、可注入 Random，可在 JVM 单测中确定性验证；出口统一经 A11yGuard 硬限。
 */
class DisturbScheduler(
    val config: DisturbConfig,
    private val random: Random = Random.Default,
) {
    private var entitySeq = 0
    private var lastTickSec: Double? = null
    private var lastSmokeSpawnSec = Double.NEGATIVE_INFINITY
    private var lastShellSpawnSec = Double.NEGATIVE_INFINITY
    private var lastFlashSec = Double.NEGATIVE_INFINITY
    private var shakeEndSec = 0.0
    private var shakeAmplitude = 0f
    private val puffs = ArrayList<SmokePuff>()
    private val shells = ArrayList<ShellProjectile>()
    private var flash: FlashPulse? = null
    private val driftSeeds = ArrayList<Triple<Float, Float, Float>>()

    fun reset() {
        lastTickSec = null
        lastSmokeSpawnSec = Double.NEGATIVE_INFINITY
        lastShellSpawnSec = Double.NEGATIVE_INFINITY
        lastFlashSec = Double.NEGATIVE_INFINITY
        shakeEndSec = 0.0
        shakeAmplitude = 0f
        puffs.clear()
        shells.clear()
        flash = null
        driftSeeds.clear()
    }

    fun tick(
        nowSec: Double,
        snapshot: GameSnapshot,
        quality: String = "mid",
        masterEnabled: Boolean = true,
    ): DisturbFrame {
        val profile = if (masterEnabled) snapshot.disturbProfile else "none"
        if (snapshot.phase != GamePhase.PLAYING || profile == "none") {
            if (snapshot.phase != GamePhase.PAUSED) reset()
            lastTickSec = nowSec
            return DisturbFrame.EMPTY
        }
        val prev = lastTickSec
        lastTickSec = nowSec
        val dt = if (prev == null) 0.0 else (nowSec - prev).coerceIn(0.0, 0.5)
        val intensity = config.intensity(profile, quality)

        advanceSmoke(nowSec, dt, snapshot, intensity)
        advanceShells(nowSec, dt, intensity)
        advanceFlash(nowSec, dt, intensity)
        val shake = shakeAt(nowSec)
        val drift = buildDrift(nowSec, intensity)

        val raw = DisturbFrame(
            smoke = puffs.toList(),
            shells = shells.toList(),
            flash = flash,
            shake = shake,
            drift = drift,
        )
        return A11yGuard.sanitize(raw, snapshot.occupiedCellIds, config, profile)
    }

    private fun advanceSmoke(nowSec: Double, dt: Double, s: GameSnapshot, i: DisturbIntensity) {
        puffs.removeAll { it.ageSec + dt >= it.lifeSec }
        for (idx in puffs.indices) {
            val p = puffs[idx]
            puffs[idx] = p.copy(ageSec = p.ageSec + dt)
        }
        if (i.smoke <= 0.0 || s.board.isEmpty()) return
        val span = config.smokeSpawnGapSec.second - config.smokeSpawnGapSec.first
        val gap = (config.smokeSpawnGapSec.first + random.nextDouble(span)) / (0.6 + 0.8 * i.smoke)
        if (nowSec - lastSmokeSpawnSec < gap) return
        val candidates = s.board.filter { it.id !in s.occupiedCellIds }
        if (candidates.isEmpty()) return
        lastSmokeSpawnSec = nowSec
        val cell = candidates[random.nextInt(candidates.size)]
        val life = sample(config.smokeLifeSec)
        val sizeRatio = sample(config.smokeSizeRatio).toFloat()
        val baseOpacity = min(config.smokeOpacityMax, config.smokeMaxOpacityLimit) *
            min(1.0, 0.5 + 0.5 * i.smoke).toFloat()
        puffs.add(
            SmokePuff(
                id = nextId(),
                cellId = cell.id,
                radiusRatio = sizeRatio,
                opacity = baseOpacity,
                bornSec = nowSec,
                lifeSec = life,
                ageSec = 0.0,
            )
        )
    }

    private fun advanceShells(nowSec: Double, dt: Double, i: DisturbIntensity) {
        if (i.shell <= 0.0) {
            shells.clear()
            return
        }
        shells.indices.forEach { idx ->
            val sh = shells[idx]
            shells[idx] = sh.copy(progress = sh.progress + dt * sh.speedFactor * 0.45)
        }
        val finished = shells.filter { it.progress >= 1.0 }
        shells.removeAll { it.progress >= 1.0 }
        if (finished.isNotEmpty() && i.shake > 0.0) {
            shakeEndSec = nowSec + config.shellShakeDurationSec
            shakeAmplitude = config.shellShakeAmplitude * min(1.5, i.shake).toFloat()
        }
        if (shells.isNotEmpty()) return
        val span = config.shellSpawnGapSec.second - config.shellSpawnGapSec.first
        val gap = max(2.5, (config.shellSpawnGapSec.first + random.nextDouble(span)) / (0.6 + 0.8 * i.shell))
        if (nowSec - lastShellSpawnSec < gap) return
        lastShellSpawnSec = nowSec
        val fromLeft = random.nextBoolean()
        val fromX = if (fromLeft) 0f else 1f
        val toX = 1f - fromX
        shells.add(
            ShellProjectile(
                id = nextId(),
                fromX = fromX,
                fromY = random.nextFloat(),
                toX = toX,
                toY = random.nextFloat(),
                progress = 0.0,
                trailEnabled = config.shellTrailEnabled,
            )
        )
    }

    private fun advanceFlash(nowSec: Double, dt: Double, i: DisturbIntensity) {
        flash?.let { f ->
            val age = f.ageSec + dt
            flash = if (age >= f.durationSec) null else f.copy(ageSec = age)
        }
        if (i.flash <= 0.0 || flash != null) return
        val span = config.flashIntervalSec.second - config.flashIntervalSec.first
        val gap = max(2.5, (config.flashIntervalSec.first + random.nextDouble(span)) / (0.6 + 0.8 * i.flash))
        if (nowSec - lastFlashSec < gap) return
        lastFlashSec = nowSec
        flash = FlashPulse(
            id = nextId(),
            alpha = config.flashAlpha * min(1.0, i.flash).toFloat(),
            ageSec = 0.0,
            durationSec = config.flashDurationSec,
        )
    }

    private fun shakeAt(nowSec: Double): ShakeOffset {
        if (nowSec > shakeEndSec || shakeAmplitude <= 0f) return ShakeOffset()
        return ShakeOffset(
            dx = (sin(nowSec * 42.0) * shakeAmplitude).toFloat(),
            dy = (cos(nowSec * 37.0) * shakeAmplitude).toFloat(),
        )
    }

    private fun buildDrift(nowSec: Double, i: DisturbIntensity): List<DriftMote> {
        val count = (config.driftCount * min(1.5, i.drift)).roundToInt().coerceIn(0, 24)
        while (driftSeeds.size < count) {
            driftSeeds.add(Triple(random.nextFloat(), random.nextFloat(), random.nextFloat()))
        }
        if (driftSeeds.size > count) repeat(driftSeeds.size - count) { driftSeeds.removeAt(driftSeeds.lastIndex) }
        val speed = config.driftSpeed * 0.05
        return driftSeeds.mapIndexed { index, (x0, y0, seed) ->
            val x = ((x0 + nowSec * speed * (0.6 + seed)).rem(1.0) + 1.0).rem(1.0).toFloat()
            val y = ((y0 - nowSec * speed * (0.4 + seed)).rem(1.0) + 1.0).rem(1.0).toFloat()
            DriftMote(
                id = index,
                x = x,
                y = y,
                radiusPx = (2.0f + seed * 3.0f),
                alpha = (config.driftAlpha * min(1.0, i.drift)).toFloat(),
            )
        }
    }

    private fun sample(range: Pair<Double, Double>): Double =
        range.first + random.nextDouble(range.second - range.first)

    private fun nextId(): Int = ++entitySeq

    private val ShellProjectile.speedFactor: Double
        get() = config.shellSpeedRng.first +
            (config.shellSpeedRng.second - config.shellSpeedRng.first) * ((id % 7) / 7.0)
}
