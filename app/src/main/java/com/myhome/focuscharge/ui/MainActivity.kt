package com.myhome.focuscharge.ui

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.myhome.focuscharge.BuildConfig
import com.myhome.focuscharge.data.ProfileStore
import com.myhome.focuscharge.update.AndroidUpdateInstaller
import com.myhome.focuscharge.utils.AndroidHaptics
import com.myhome.focuscharge.utils.AndroidSoundPlayer
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 入口 Activity：只装配依赖并承载 Compose 页面。
 * 旋屏在当前 Activity 内消化（configChanges），路由在 ViewModel 中因此不丢失；
 * 方向由 profile.settings.orientation 驱动：portrait 锁竖屏、landscape 锁横屏、auto 跟随系统。
 */
class MainActivity : ComponentActivity() {
    private var gameViewModel: GameViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 仅 debug：端到端可用 `am start --ei fc_rest_sec N` 缩短休息提醒阈值（正式包忽略）
        val restOverride = if (BuildConfig.DEBUG) {
            intent?.getIntExtra(EXTRA_REST_SEC, -1)?.takeIf { it > 0 }
        } else {
            null
        }
        // 仅 debug：端到端可用 `am start --es fc_unlock_packs pack_ai,...` 预置解锁内容包（正式包忽略）
        val debugUnlockPacks = if (BuildConfig.DEBUG) {
            intent?.getStringExtra(EXTRA_UNLOCK_PACKS).orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        // 仅 debug：端到端可用 `am start --es fc_update_url http://127.0.0.1:端口/version.json` 指向本机更新服务
        val debugUpdateUrl = if (BuildConfig.DEBUG) {
            intent?.getStringExtra(EXTRA_UPDATE_URL)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GameViewModel(
                    assets = assets,
                    store = ProfileStore(filesDir),
                    haptics = AndroidHaptics(this@MainActivity),
                    sound = AndroidSoundPlayer(this@MainActivity),
                    restOverrideSec = restOverride,
                    debugUnlockPacks = debugUnlockPacks,
                    debugUpdateUrl = debugUpdateUrl,
                    updateStoreDir = filesDir,
                    updateCacheDir = cacheDir,
                    updateInstaller = AndroidUpdateInstaller(this@MainActivity),
                ) as T
        }
        val vm = ViewModelProvider(this, factory)[GameViewModel::class.java]
        gameViewModel = vm
        applyOrientation(vm.profile.value.settings.orientation)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.profile.map { it.settings.orientation }.distinctUntilChanged().collect { applyOrientation(it) }
            }
        }
        setContent {
            val theme by vm.theme.collectAsState()
            val palette = remember(theme.id) { UiPalette.fromTheme(theme, vm.disturbColors) }
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = palette.accent,
                    background = palette.bg,
                    surface = palette.cardNormal,
                    onPrimary = palette.cardNormal,
                    onBackground = palette.cardText,
                    onSurface = palette.cardText,
                )
            ) {
                GameHostScreen(vm = vm, palette = palette, onExit = { finish() })
            }
        }
    }

    private fun applyOrientation(mode: String) {
        val target = when (mode) {
            "auto" -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        if (requestedOrientation != target) requestedOrientation = target
    }

    /** App 退到后台时自动暂停对局（仅 PLAYING 生效），避免计时与干扰在后台偷跑。 */
    override fun onStop() {
        super.onStop()
        gameViewModel?.pause()
    }

    /** P10：从系统「安装未知应用」授权页或系统安装器返回时，刷新安装权限状态。 */
    override fun onResume() {
        super.onResume()
        gameViewModel?.onAppResumed()
    }

    companion object {
        /** 仅 debug 端到端使用：`am start -n ... --ei fc_rest_sec 6` 把休息提醒阈值改为秒。 */
        const val EXTRA_REST_SEC = "fc_rest_sec"
        /** 仅 debug 端到端使用：`am start -n ... --es fc_unlock_packs pack_ai,...` 预置解锁内容包。 */
        const val EXTRA_UNLOCK_PACKS = "fc_unlock_packs"
        /** 仅 debug 端到端使用：`am start -n ... --es fc_update_url http://127.0.0.1:端口/version.json` 覆盖更新清单地址。 */
        const val EXTRA_UPDATE_URL = "fc_update_url"
    }
}
