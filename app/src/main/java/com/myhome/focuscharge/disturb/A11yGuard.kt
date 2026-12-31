package com.myhome.focuscharge.disturb

import kotlin.math.min

/**
 * 干扰层出口的硬约束守卫，纯函数、可 JVM 单测。
 * 三条硬限：烟雾不透明度 ≤ a11y.smoke_max_opacity_limit、同时覆盖的未点击卡片 ≤ avoid_cover_cells(2)、
 * 炮弹实例 ≤ 1 且不改变命中判定；关闭干扰（profile=none）时零产出。
 */
object A11yGuard {

    fun sanitize(
        frame: DisturbFrame,
        occupiedCellIds: Set<String>,
        config: DisturbConfig,
        profile: String,
    ): DisturbFrame {
        if (profile == "none" || frame.isEmpty) return DisturbFrame.EMPTY

        val maxOpacity = min(config.smokeOpacityMax, config.smokeMaxOpacityLimit)
        val covered = LinkedHashSet<String>()
        val safeSmoke = ArrayList<SmokePuff>()
        for (puff in frame.smoke) {
            if (safeSmoke.size >= config.smokeMaxConcurrent) break
            val opacity = puff.opacity.coerceIn(0f, maxOpacity)
            if (opacity <= 0f) continue
            val key = puff.cellId ?: "unanchored#${puff.id}"
            val isUnclicked = puff.cellId == null || puff.cellId !in occupiedCellIds
            if (isUnclicked && key !in covered && covered.size >= config.avoidCoverCells) continue
            if (isUnclicked) covered.add(key)
            safeSmoke.add(puff.copy(opacity = opacity))
        }

        val safeShells = frame.shells.take(min(config.shellMaxConcurrent, 1))

        val safeFlash = frame.flash?.let { pulse ->
            val alpha = pulse.alpha.coerceIn(0f, min(config.flashAlpha, 0.2f))
            if (alpha > 0f) pulse.copy(alpha = alpha) else null
        }

        val limit = config.shellShakeAmplitude
        val safeShake = ShakeOffset(
            dx = frame.shake.dx.coerceIn(-limit, limit),
            dy = frame.shake.dy.coerceIn(-limit, limit),
        )

        val safeDrift = frame.drift.take(24).map { it.copy(alpha = it.alpha.coerceIn(0f, 0.35f)) }

        return DisturbFrame(safeSmoke, safeShells, safeFlash, safeShake, safeDrift)
    }
}
