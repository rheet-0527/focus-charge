package com.myhome.focuscharge.utils

import android.content.Context
import android.media.SoundPool
import android.util.Log

/** 音效枚举与文件名一一对应；P7 产出 assets/sound 下的 ogg 文件后自动生效。 */
enum class SoundEffect(val fileName: String) {
    CLICK_OK("click_ok.ogg"),
    CLICK_ERROR("click_error.ogg"),
    GAME_START("game_start.ogg"),
    GAME_END("game_end.ogg"),
    STAR_1("star_1.ogg"),
    STAR_2("star_2.ogg"),
    STAR_3("star_3.ogg"),
    SHELL_PASS("shell_pass.ogg"),
    COUNTDOWN_TICK("countdown_tick.ogg"),
}

interface SoundSink {
    fun play(effect: SoundEffect)
    fun release()
}

class AndroidSoundPlayer(context: Context) : SoundSink {
    private val pool = SoundPool.Builder().setMaxStreams(4).build()
    private val ids = HashMap<SoundEffect, Int>()

    init {
        SoundEffect.entries.forEach { effect ->
            runCatching {
                context.assets.openFd("sound/${effect.fileName}").use { fd ->
                    ids[effect] = pool.load(fd, 1)
                }
            }.onFailure { exc ->
                // 资源缺失时记录具体文件名，不静默失败，也不阻塞启动
                Log.w(TAG, "音效缺失 ${effect.fileName}: ${exc.message}")
            }
        }
    }

    override fun play(effect: SoundEffect) {
        ids[effect]?.let { pool.play(it, 1f, 1f, 0, 0, 1f) }
    }

    override fun release() = pool.release()

    private companion object {
        const val TAG = "FocusSound"
    }
}

object NoopSoundSink : SoundSink {
    override fun play(effect: SoundEffect) = Unit
    override fun release() = Unit
}
