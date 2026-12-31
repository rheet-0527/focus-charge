package com.myhome.focuscharge.disturb

import com.myhome.focuscharge.utils.MiniJson
import kotlin.math.max
import kotlin.math.min

/** 单个干扰档位的强度系数，全部在 [0, 1.5] 内，由 profile × quality 缩放得到。 */
data class DisturbIntensity(
    val smoke: Double = 0.0,
    val shell: Double = 0.0,
    val flash: Double = 0.0,
    val shake: Double = 0.0,
    val drift: Double = 0.2,
)

/** disturb_config.json 的类型化镜像；纯 Kotlin，不依赖 android.*。 */
data class DisturbConfig(
    val profiles: Map<String, DisturbIntensity>,
    val smokeOpacityMax: Float,
    val smokeLifeSec: Pair<Double, Double>,
    val smokeSpawnGapSec: Pair<Double, Double>,
    val smokeSizeRatio: Pair<Double, Double>,
    val smokeMaxConcurrent: Int,
    val avoidCoverCells: Int,
    val shellSpeedRng: Pair<Double, Double>,
    val shellSpawnGapSec: Pair<Double, Double>,
    val shellTrailEnabled: Boolean,
    val shellShakeAmplitude: Float,
    val shellShakeDurationSec: Double,
    val shellMaxConcurrent: Int,
    val flashIntervalSec: Pair<Double, Double>,
    val flashAlpha: Float,
    val flashDurationSec: Double,
    val driftCount: Int,
    val driftSpeed: Float,
    val driftAlpha: Float,
    val quality: Map<String, Double>,
    val minTextContrast: Double,
    val doneTextContrastMin: Double,
    val smokeMaxOpacityLimit: Float,
) {
    fun intensity(profile: String, quality: String = "mid"): DisturbIntensity {
        val base = profiles[profile] ?: DisturbIntensity()
        val q = this.quality[quality] ?: 1.0
        return DisturbIntensity(
            smoke = base.smoke * q,
            shell = base.shell * q,
            flash = base.flash * q,
            shake = base.shake * q,
            drift = base.drift * q,
        )
    }

    companion object {
        fun parse(json: String): DisturbConfig {
            val root = MiniJson.asObject(MiniJson.parse(json)) ?: error("disturb_config.json 根节点不是对象")
            val profiles = MiniJson.asObject(root["profiles"]).orEmpty().mapValues { (_, v) ->
                val p = MiniJson.asObject(v).orEmpty()
                DisturbIntensity(
                    smoke = MiniJson.asDouble(p["smoke"], 0.0),
                    shell = MiniJson.asDouble(p["shell"], 0.0),
                    flash = MiniJson.asDouble(p["flash"], 0.0),
                    shake = MiniJson.asDouble(p["shake"], 0.0),
                    drift = MiniJson.asDouble(p["drift"], 0.0),
                )
            }
            val smoke = MiniJson.asObject(root["smoke"]).orEmpty()
            val shell = MiniJson.asObject(root["shell"]).orEmpty()
            val flash = MiniJson.asObject(root["flash"]).orEmpty()
            val drift = MiniJson.asObject(root["drift"]).orEmpty()
            val a11y = MiniJson.asObject(root["a11y"]).orEmpty()
            return DisturbConfig(
                profiles = profiles,
                smokeOpacityMax = MiniJson.asDouble(smoke["opacity_max"], 0.45).toFloat(),
                smokeLifeSec = range(smoke["life_sec"], 2.0, 4.0),
                smokeSpawnGapSec = range(smoke["spawn_gap_sec"], 3.0, 6.0),
                smokeSizeRatio = range(smoke["size_ratio"], 0.25, 0.5),
                smokeMaxConcurrent = max(1, MiniJson.asInt(smoke["max_concurrent"], 3)),
                avoidCoverCells = max(0, MiniJson.asInt(smoke["avoid_cover_cells"], 2)),
                shellSpeedRng = range(shell["speed_rng"], 0.9, 1.4),
                shellSpawnGapSec = range(shell["spawn_gap_sec"], 4.0, 8.0),
                shellTrailEnabled = MiniJson.asBool(shell["trail_enabled"], true),
                shellShakeAmplitude = MiniJson.asDouble(shell["shake_amplitude"], 0.02).toFloat(),
                shellShakeDurationSec = MiniJson.asDouble(shell["shake_duration_sec"], 0.3),
                shellMaxConcurrent = max(1, MiniJson.asInt(shell["max_concurrent"], 1)),
                flashIntervalSec = range(flash["interval_sec"], 5.0, 9.0),
                flashAlpha = MiniJson.asDouble(flash["alpha"], 0.15).toFloat(),
                flashDurationSec = MiniJson.asDouble(flash["duration_sec"], 0.2),
                driftCount = max(0, MiniJson.asInt(drift["count"], 6)),
                driftSpeed = MiniJson.asDouble(drift["speed"], 0.3).toFloat(),
                driftAlpha = MiniJson.asDouble(drift["alpha"], 0.25).toFloat(),
                quality = MiniJson.asObject(root["quality"]).orEmpty()
                    .mapValues { (_, v) -> MiniJson.asDouble(v, 1.0) },
                minTextContrast = MiniJson.asDouble(a11y["min_text_contrast"], 4.5),
                doneTextContrastMin = MiniJson.asDouble(a11y["done_text_contrast_min"], 3.0),
                smokeMaxOpacityLimit = MiniJson.asDouble(a11y["smoke_max_opacity_limit"], 0.5).toFloat(),
            )
        }

        private fun range(value: Any?, fallbackMin: Double, fallbackMax: Double): Pair<Double, Double> {
            val list = MiniJson.asArray(value)
            if (list == null || list.size < 2) return fallbackMin to fallbackMax
            val a = MiniJson.asDouble(list[0], fallbackMin)
            val b = MiniJson.asDouble(list[1], fallbackMax)
            return min(a, b) to max(a, b)
        }
    }
}

/** 一团烟雾：锚定到某张未点击卡（cellId），只影响绘制，不影响命中。 */
data class SmokePuff(
    val id: Int,
    val cellId: String?,
    val radiusRatio: Float,
    val opacity: Float,
    val bornSec: Double,
    val lifeSec: Double,
    val ageSec: Double,
)

/** 一发掠过棋盘的暖铜炮弹，坐标为棋盘归一化 [0,1]。 */
data class ShellProjectile(
    val id: Int,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float,
    val progress: Double,
    val trailEnabled: Boolean,
)

/** 柔和闪光脉冲；alpha 受 a11y 硬限约束。 */
data class FlashPulse(val id: Int, val alpha: Float, val ageSec: Double, val durationSec: Double)

/** 抖动偏移，只作用于背景与粒子，绝不移动卡片热区。 */
data class ShakeOffset(val dx: Float = 0f, val dy: Float = 0f) {
    val active: Boolean get() = dx != 0f || dy != 0f
}

/** 暖金飘尘，坐标棋盘归一化 [0,1]。 */
data class DriftMote(val id: Int, val x: Float, val y: Float, val radiusPx: Float, val alpha: Float)

/** 一帧干扰渲染快照。 */
data class DisturbFrame(
    val smoke: List<SmokePuff> = emptyList(),
    val shells: List<ShellProjectile> = emptyList(),
    val flash: FlashPulse? = null,
    val shake: ShakeOffset = ShakeOffset(),
    val drift: List<DriftMote> = emptyList(),
) {
    val isEmpty: Boolean get() = smoke.isEmpty() && shells.isEmpty() && flash == null && !shake.active && drift.isEmpty()

    companion object {
        val EMPTY = DisturbFrame()
    }
}
