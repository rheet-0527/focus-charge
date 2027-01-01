package com.myhome.focuscharge

import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.core.GameEngine
import com.myhome.focuscharge.core.GameEventType
import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import com.myhome.focuscharge.core.LevelConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** P3：状态机全流程、预览钳制、倒数叠加、失误惩罚、提示与暂停。 */
class GameEngineTest {
    private fun level(id: String): LevelConfig {
        var dir = File(System.getProperty("user.dir") ?: error("缺少 user.dir"))
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile!!
        }
        return DifficultyMapper(
            File(dir, "app/src/main/assets/config/difficulty_config.json").readText(Charsets.UTF_8)
        ).level(id)!!
    }

    private fun enterPlaying(clock: TestClock, engine: GameEngine, level: LevelConfig): GameSnapshot {
        val started = engine.start(level, seed = 2026)
        clock.advanceSec(started.previewTotalSec)
        val playing = engine.tick()
        assertEquals(GamePhase.PLAYING, playing.phase)
        return playing
    }

    private fun clickAll(engine: GameEngine, snapshot: GameSnapshot): GameSnapshot {
        var current = snapshot
        snapshot.targetSequence.forEach { current = engine.onCardClick(it.id) }
        return current
    }

    @Test
    fun `warmup 预览钳制到 4 秒且倒数叠加在末 3 秒`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val warmup = level("warmup")
        assertEquals(3, warmup.previewSec)
        val started = engine.start(warmup, seed = 1)
        assertEquals(4.0, started.previewTotalSec, 1e-9)
        assertTrue(started.previewClamped)
        assertEquals(GamePhase.PREVIEW, started.phase)

        clock.advanceSec(0.9)
        assertEquals(GamePhase.PREVIEW, engine.tick().phase)
        clock.advanceSec(0.1)
        val c3 = engine.tick()
        assertEquals(GamePhase.COUNTDOWN, c3.phase)
        assertEquals(3, c3.countdownSec)
        assertEquals(0.0, c3.elapsedSec, 1e-9)

        clock.advanceSec(1.5)
        assertEquals(2, engine.tick().countdownSec)
        clock.advanceSec(1.0)
        assertEquals(1, engine.tick().countdownSec)
        clock.advanceSec(0.5)
        val playing = engine.tick()
        assertEquals(GamePhase.PLAYING, playing.phase)
        assertEquals(0, playing.countdownSec)
        assertEquals(0.0, playing.elapsedSec, 1e-9)
    }

    @Test
    fun `六档预览均钳制到至少 4 秒`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        listOf("warmup", "easy", "normal", "hard", "expert", "hell").forEach { id ->
            val lv = level(id)
            val s = engine.start(lv, seed = 1)
            assertTrue("$id 预览必须 >= 4 秒", s.previewTotalSec >= 4.0)
            assertEquals(lv.previewSec < 4, s.previewClamped)
        }
    }

    @Test
    fun `按序点完所有目标进入结算且命中数正确`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val lv = level("warmup")
        val playing = enterPlaying(clock, engine, lv)
        clock.advanceSec(10.0)
        engine.tick()
        val s = clickAll(engine, playing)
        assertEquals(GamePhase.RESULT, s.phase)
        assertEquals(s.targetSequence.size, s.targetIndex)
        assertEquals(s.targetSequence.size, s.occupiedCellIds.size)
        assertEquals(10.0, s.elapsedSec, 1e-6)
        assertEquals(10.0, s.effectiveTimeSec, 1e-6)
        assertEquals(3, s.stars)
        assertEquals(GameEventType.FINISH, s.lastEvent?.type)
    }

    @Test
    fun `失误累计惩罚并降低星级`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val lv = level("warmup") // star_time [15, 28]
        val playing = enterPlaying(clock, engine, lv)
        repeat(6) { engine.onCardClick("t12") }
        clock.advanceSec(10.0)
        engine.tick()
        val s = clickAll(engine, playing)
        assertEquals(6, s.errors)
        assertEquals(22.0, s.effectiveTimeSec, 1e-6)
        assertEquals(2, s.stars)
    }

    @Test
    fun `暂停期间计时冻结恢复后继续`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        enterPlaying(clock, engine, level("normal"))
        clock.advanceSec(2.0)
        engine.tick()
        val paused = engine.pause()
        assertEquals(GamePhase.PAUSED, paused.phase)
        clock.advanceSec(30.0)
        assertEquals(2.0, engine.tick().elapsedSec, 1e-9)
        engine.resume()
        clock.advanceSec(3.0)
        assertEquals(5.0, engine.tick().elapsedSec, 1e-9)
    }

    @Test
    fun `提示高亮当前目标且受每局次数限制`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val started = engine.start(level("easy"), seed = 9)
        assertEquals(GamePhase.PREVIEW, started.phase)
        assertEquals(started, engine.onCardClick("t1")) // 预览阶段点击无效
        assertEquals(0, engine.snapshot().errors)
        clock.advanceSec(started.previewTotalSec)
        engine.tick()
        val first = engine.useHint()
        assertEquals(1, first.hintsLeft)
        assertEquals(first.targetSequence[0].id, first.hintTargetId)
        engine.onCardClick(first.targetSequence[0].id)
        assertNull(engine.snapshot().hintTargetId)
        val second = engine.useHint()
        assertEquals(0, second.hintsLeft)
        assertEquals(second.targetSequence[1].id, second.hintTargetId)
        assertEquals(0, engine.useHint().hintsLeft)
    }

    @Test
    fun `确定性种子下六档均可完整通关`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        listOf("warmup", "easy", "normal", "hard", "expert", "hell").forEach { id ->
            val started = engine.start(level(id), seed = 77)
            clock.advanceSec(started.previewTotalSec)
            val playing = engine.tick()
            val result = clickAll(engine, playing)
            assertEquals("$id 未进入结算", GamePhase.RESULT, result.phase)
            assertEquals(level(id).cellCount, result.targetSequence.size)
            assertFalse(result.occupiedCellIds.isEmpty())
            assertEquals(0, result.errors)
            assertTrue(result.stars in 1..3)
        }
    }

    @Test
    fun `对局中复位到 IDLE 后 tick 与点击不再驱动旧对局`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val lv = level("warmup")
        val playing = enterPlaying(clock, engine, lv)
        clock.advanceSec(1.0)
        engine.tick()
        assertEquals(GamePhase.PLAYING, engine.snapshot().phase)

        val idle = engine.reset()
        assertEquals(GamePhase.IDLE, idle.phase)
        assertEquals("", idle.levelId)
        assertTrue(idle.board.isEmpty())
        assertNull(idle.lastEvent)

        // 复位后继续 tick / 点击，仍保持 IDLE 且不再产生事件或计时
        clock.advanceSec(5.0)
        repeat(20) {
            val s = engine.tick()
            assertEquals(GamePhase.IDLE, s.phase)
            assertTrue(s.board.isEmpty())
            assertNull(s.lastEvent)
            assertEquals(0.0, s.elapsedSec, 1e-9)
        }
        val clicked = engine.onCardClick(playing.targetSequence[0].id)
        assertEquals(GamePhase.IDLE, clicked.phase)
        assertEquals(0, clicked.targetIndex)
        assertNull(clicked.lastEvent)

        // 复位后可重新开局
        val again = engine.start(lv, seed = 2026)
        assertEquals(GamePhase.PREVIEW, again.phase)
        assertEquals(lv.id, again.levelId)
        assertFalse(again.board.isEmpty())
    }

    @Test
    fun `结算后复位同样回到 IDLE`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val lv = level("warmup")
        val playing = enterPlaying(clock, engine, lv)
        clock.advanceSec(8.0)
        engine.tick()
        assertEquals(GamePhase.RESULT, clickAll(engine, playing).phase)

        assertEquals(GamePhase.IDLE, engine.reset().phase)
        assertEquals(GamePhase.IDLE, engine.tick().phase)
    }

    @Test
    fun `学习类关卡预览不自动倒计时必须点开始`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val manual = level("warmup").copy(manualStart = true)
        val started = engine.start(manual, seed = 1)
        assertEquals(GamePhase.PREVIEW, started.phase)
        assertTrue(started.manualStart)
        clock.advanceSec(30.0)
        val waiting = engine.tick()
        assertEquals(GamePhase.PREVIEW, waiting.phase)
        assertEquals(0, waiting.countdownSec)
        assertEquals(0.0, waiting.elapsedSec, 1e-9)

        val playing = engine.startPlaying()
        assertEquals(GamePhase.PLAYING, playing.phase)
        assertEquals(0.0, playing.elapsedSec, 1e-9)
        assertEquals(GameEventType.PLAY_START, playing.lastEvent?.type)
        clock.advanceSec(2.0)
        engine.tick()
        assertEquals(2.0, engine.snapshot().elapsedSec, 1e-6)
        assertEquals(GamePhase.PLAYING, engine.startPlaying().phase)
    }

    @Test
    fun `数字关卡没有手动开始前停留在预览`() {
        val clock = TestClock()
        val engine = GameEngine(clock)
        val started = engine.start(level("warmup"), seed = 1)
        assertFalse(started.manualStart)
        assertEquals(GamePhase.PREVIEW, engine.startPlaying().phase)
    }
}
