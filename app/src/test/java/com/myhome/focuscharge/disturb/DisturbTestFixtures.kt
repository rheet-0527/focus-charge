package com.myhome.focuscharge.disturb

import com.myhome.focuscharge.core.CardItem
import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import java.io.File

object DisturbTestFixtures {

    fun config(): DisturbConfig {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return DisturbConfig.parse(
            File(dir, "app/src/main/assets/config/disturb_config.json").readText()
        )
    }

    fun playingSnapshot(
        profile: String = "heavy",
        cellCount: Int = 16,
        occupied: Set<String> = emptySet(),
        phase: GamePhase = GamePhase.PLAYING,
    ): GameSnapshot {
        val cards = (1..cellCount).map { CardItem(id = "t$it", text = "$it") }
        return GameSnapshot(
            phase = phase,
            packId = "pack_number",
            levelId = "hell",
            levelName = "地狱",
            rows = 4,
            cols = 4,
            disturbProfile = profile,
            targetSequence = cards,
            board = cards,
            targetIndex = occupied.size,
            elapsedSec = 0.0,
            errors = 0,
            hintsLeft = 2,
            occupiedCellIds = occupied,
            previewTotalSec = 4.0,
            previewRemainingSec = 0.0,
            previewClamped = false,
            countdownSec = 0,
            stars = 0,
            effectiveTimeSec = 0.0,
        )
    }
}
