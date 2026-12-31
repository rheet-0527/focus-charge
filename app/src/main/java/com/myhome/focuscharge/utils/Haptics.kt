package com.myhome.focuscharge.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/** 震动抽象：核心层与 UI 层只依赖接口，测试环境注入 NoopHaptics。 */
interface HapticFeedback {
    fun tapCorrect()
    fun tapError()
    fun levelComplete()
}

class AndroidHaptics(context: Context) : HapticFeedback {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    override fun tapCorrect() = vibrate(18L, 90)
    override fun tapError() = vibrate(45L, 180)
    override fun levelComplete() = vibrate(60L, 220)

    private fun vibrate(durationMs: Long, amplitude: Int) {
        val v = vibrator
        if (v == null) {
            Log.w(TAG, "设备无 Vibrator 服务，跳过震动")
            return
        }
        if (!v.hasVibrator()) return
        runCatching {
            v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }.onFailure { exc ->
            // 权限被系统策略拒绝或无震动硬件时绝不能打断对局
            Log.w(TAG, "震动调用失败，已忽略: ${exc.message}")
        }
    }

    private companion object {
        const val TAG = "FocusHaptics"
    }
}

object NoopHaptics : HapticFeedback {
    override fun tapCorrect() = Unit
    override fun tapError() = Unit
    override fun levelComplete() = Unit
}
