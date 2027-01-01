package com.myhome.focuscharge.ui

import android.content.res.AssetManager
import android.util.Log
import androidx.lifecycle.ViewModel
import com.myhome.focuscharge.BuildConfig
import com.myhome.focuscharge.content.AssetSource
import com.myhome.focuscharge.content.ContentRepository
import com.myhome.focuscharge.core.AchievementDef
import com.myhome.focuscharge.core.AchievementEvaluator
import com.myhome.focuscharge.core.BoardLayoutStyle
import com.myhome.focuscharge.core.DifficultyMapper
import com.myhome.focuscharge.core.GameEngine
import com.myhome.focuscharge.core.GameEvent
import com.myhome.focuscharge.core.GameEventType
import com.myhome.focuscharge.core.GamePhase
import com.myhome.focuscharge.core.GameSnapshot
import com.myhome.focuscharge.core.NumberGenerator
import com.myhome.focuscharge.core.RestReminder
import com.myhome.focuscharge.core.RestReminderStyle
import com.myhome.focuscharge.core.RunOutcome
import com.myhome.focuscharge.core.SequenceRoundBuilder
import com.myhome.focuscharge.core.ShapeStyle
import com.myhome.focuscharge.core.UnlockEvaluator
import com.myhome.focuscharge.data.Profile
import com.myhome.focuscharge.data.ProfileLogic
import com.myhome.focuscharge.data.ProfileStore
import com.myhome.focuscharge.data.RunEntry
import com.myhome.focuscharge.data.Settings
import com.myhome.focuscharge.disturb.DisturbConfig
import com.myhome.focuscharge.disturb.DisturbFrame
import com.myhome.focuscharge.disturb.DisturbScheduler
import com.myhome.focuscharge.theme.ThemeCatalog
import com.myhome.focuscharge.theme.ThemeDef
import com.myhome.focuscharge.update.HttpUpdateDownloader
import com.myhome.focuscharge.update.HttpUpdateFetcher
import com.myhome.focuscharge.update.UpdateController
import com.myhome.focuscharge.update.UpdateInstaller
import com.myhome.focuscharge.update.UpdatePrefs
import com.myhome.focuscharge.update.UpdateState
import com.myhome.focuscharge.utils.Clock
import com.myhome.focuscharge.utils.HapticFeedback
import com.myhome.focuscharge.utils.MiniJson
import com.myhome.focuscharge.utils.SoundEffect
import com.myhome.focuscharge.utils.SoundSink
import com.myhome.focuscharge.utils.SystemElapsedClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random

/** 最近一次开局意图，用于「重来 / 再来一局」在数字与文字模式间正确分派。 */
private sealed interface Launch {
    data class Number(val levelId: String) : Launch
    data class Text(val packId: String, val sequenceId: String) : Launch
}

/** 对局唯一协调者：UI 只发意图与订阅 StateFlow，核心状态改由 GameEngine 负责。 */
class GameViewModel(
    assets: AssetManager,
    private val store: ProfileStore,
    private val haptics: HapticFeedback,
    private val sound: SoundSink,
    private val clock: Clock = SystemElapsedClock,
    /** 仅 debug 端到端用于缩短休息提醒阈值（秒）；正式运行传 null，走 app_config.rest_reminder_min。 */
    restOverrideSec: Int? = null,
    /** 仅 debug 端到端用于预置已解锁内容包（`am start --es fc_unlock_packs pack_ai,...`）；正式运行传空。 */
    debugUnlockPacks: List<String> = emptyList(),
    /** 仅 debug 端到端用于把更新清单地址指到本机测试服务（`am start --es fc_update_url http://…`）；正式运行传 null。 */
    debugUpdateUrl: String? = null,
    /** P10：更新状态文件目录（filesDir）；为 null 时不启用在线升级（仅 JVM 测试/未接线场景）。 */
    updateStoreDir: File? = null,
    /** P10：安装包缓存目录（cacheDir，下载到 cacheDir/update）。 */
    updateCacheDir: File? = null,
    /** P10：系统安装器入口（AndroidUpdateInstaller）。 */
    updateInstaller: UpdateInstaller? = null,
) : ViewModel() {

    val difficulty: DifficultyMapper = DifficultyMapper(
        assets.open("config/difficulty_config.json").bufferedReader().use { it.readText() }
    )
    val appConfig: Map<String, Any?> = MiniJson.asObject(
        MiniJson.parse(assets.open("config/app_config.json").bufferedReader().use { it.readText() })
    ) ?: emptyMap()
    val content: ContentRepository = ContentRepository.load(
        AssetSource { path ->
            runCatching { assets.open(path).bufferedReader().use { it.readText() } }.getOrNull()
        },
        BuildConfig.VERSION_NAME,
    )
    private val uiRoot: Map<String, Any?> = MiniJson.asObject(
        MiniJson.parse(assets.open("config/ui_config.json").bufferedReader().use { it.readText() })
    ) ?: emptyMap()
    val uiTexts: Map<String, Any?> = MiniJson.asObject(uiRoot["texts"]) ?: emptyMap()
    private val uiLayout: Map<String, Any?> = MiniJson.asObject(uiRoot["layout"]) ?: emptyMap()
    private val uiShape: Map<String, Any?> = MiniJson.asObject(uiRoot["shape"]) ?: emptyMap()
    val disturbConfig: DisturbConfig = DisturbConfig.parse(
        assets.open("config/disturb_config.json").bufferedReader().use { it.readText() }
    )
    private val scheduler = DisturbScheduler(disturbConfig)
    private val _disturbFrame = MutableStateFlow(DisturbFrame.EMPTY)
    val disturbFrame: StateFlow<DisturbFrame> = _disturbFrame.asStateFlow()

    /** P7：主题目录（theme_config.json）与干扰粒子配色（ui_config.disturb_colors）。 */
    val themeCatalog: ThemeCatalog = ThemeCatalog.parse(
        assets.open("config/theme_config.json").bufferedReader().use { it.readText() }
    )
    val disturbColors: Map<String, Any?> = MiniJson.asObject(uiRoot["disturb_colors"]) ?: emptyMap()

    /** P7：成就定义（achievement_config.json）与各内容包可玩关卡总数（pack_clear 判定用）。 */
    val achievementDefs: List<AchievementDef> = AchievementEvaluator.parse(
        assets.open("config/achievement_config.json").bufferedReader().use { it.readText() }
    )
    private val packTotals: Map<String, Int> = content.packs.associate { pack ->
        pack.manifest.packId to if (pack.isGenerated) difficulty.levels.size else pack.sequences.size
    }

    /** P7：休息提醒文案与阈值（默认 app_config.rest_reminder_min 分钟；debug E2E 可用秒级覆盖）。 */
    val restReminderText: String =
        MiniJson.asString(uiTexts["rest_reminder"]) ?: "已经练了 5 分钟，休息一下眼睛吧"
    private val restTracker = RestReminder(
        (restOverrideSec ?: (MiniJson.asInt(appConfig["rest_reminder_min"], 5) * 60)).toDouble()
    )

    private val timePenaltySec = difficulty.timePenaltySec
    private val hintsPerGame = MiniJson.asInt(appConfig["hint_per_game"], 2)
    private val previewReminder = MiniJson.asBool(appConfig["preview_sec_reminder"], true)
    private val minPreviewSec = 4.0
    private val engine = GameEngine(
        clock = clock,
        timePenaltySec = timePenaltySec,
        hintsPerGame = hintsPerGame,
        previewReminder = previewReminder,
        minPreviewSec = minPreviewSec,
    )

    private val _snapshot = MutableStateFlow(engine.snapshot())
    val snapshot: StateFlow<GameSnapshot> = _snapshot.asStateFlow()

    private val _profile = MutableStateFlow(store.load())
    val profile: StateFlow<Profile> = _profile.asStateFlow()

    private val _nav = MutableStateFlow(NavState())
    val nav: StateFlow<NavState> = _nav.asStateFlow()

    /** P7：当前生效主题（由 settings.theme 经 ThemeCatalog.resolve 解析，含锁定/未知回退）。 */
    private val _theme = MutableStateFlow(themeCatalog.resolve(_profile.value))
    val theme: StateFlow<ThemeDef> = _theme.asStateFlow()

    /** P7：本次结算新解锁的成就，供结算浮层展示；新开局/退出对局清空。 */
    private val _newAchievements = MutableStateFlow<List<AchievementDef>>(emptyList())
    val newAchievements: StateFlow<List<AchievementDef>> = _newAchievements.asStateFlow()

    /** P7/P12：休息提醒浮层文案与本次造型；null 表示未触发或已关闭。 */
    private val _restReminder = MutableStateFlow<RestReminderUi?>(null)
    val restReminder: StateFlow<RestReminderUi?> = _restReminder.asStateFlow()
    private var restReminderCount = 0

    /** P10：在线升级。更新地址来自 app_config.update_manifest_url（debug 端到端可用 fc_update_url 覆盖）。 */
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val updateController: UpdateController? =
        if (updateStoreDir != null && updateCacheDir != null && updateInstaller != null) {
            val url = (debugUpdateUrl?.takeIf { BuildConfig.DEBUG && it.isNotBlank() })
                ?: MiniJson.asString(appConfig["update_manifest_url"])
            val userAgent = "FocusCharge/${BuildConfig.VERSION_NAME}"
            UpdateController(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                manifestUrl = url,
                fetcher = HttpUpdateFetcher(userAgent = userAgent),
                downloader = HttpUpdateDownloader(userAgent = userAgent),
                installer = updateInstaller,
                prefs = UpdatePrefs(File(updateStoreDir, "update_state.json")),
                apkDir = File(updateCacheDir, "update"),
                scope = updateScope,
                logger = { msg -> if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_UPDATE $msg") },
            )
        } else {
            null
        }
    private val _updateIdle = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = updateController?.state ?: _updateIdle

    private var dispatchedEventSeq = -1
    private var savedEventSeq = -1
    private var disturbLogTick = 0
    private var lastLaunch: Launch? = null

    init {
        content.issues.forEach { issue ->
            Log.w(TAG, "内容跳过 ${issue.path}：${issue.reason}")
        }
        // P8：仅 debug 包生效——E2E 可预置解锁指定内容包（追加写入 unlocked_packs 并落盘）
        if (BuildConfig.DEBUG && debugUnlockPacks.isNotEmpty()) {
            val current = _profile.value
            val merged = (current.unlockedPacks + debugUnlockPacks).distinct()
            if (merged.size != current.unlockedPacks.size) {
                val updated = current.copy(unlockedPacks = merged)
                store.save(updated)
                _profile.value = updated
                Log.d("FocusChargeE2E", "FC_PACK_UNLOCK debug=${debugUnlockPacks.joinToString(",")}")
            }
        }
        // P10：启动静默检查更新（后台网络 + 6 小时节流；有新版本才在首页弹浮层，失败不打扰）
        updateController?.checkOnLaunch()
    }

    fun checkUpdateManual() {
        updateController?.checkManual()
    }

    fun startUpdateDownload() {
        updateController?.download()
    }

    fun installUpdate() {
        updateController?.install()
    }

    fun cancelUpdateDownload() {
        updateController?.cancelDownload()
    }

    fun dismissUpdate() {
        updateController?.dismiss()
    }

    fun retryUpdate() {
        updateController?.retry()
    }

    /** 从系统授权页/安装器返回时刷新安装权限状态。 */
    fun onAppResumed() {
        updateController?.onAppResume()
    }

    val appVersion: String get() = BuildConfig.VERSION_NAME
    val minCellDp: Int get() = MiniJson.asInt(appConfig["min_cell_dp"], 44)
    val cardGapDp: Int get() = MiniJson.asInt(uiLayout["card_gap_dp"], 8)
    val cardCornerDp: Int get() = MiniJson.asInt(uiLayout["card_corner_dp"], 10)
    val shapeWarpRatio: Float get() = MiniJson.asDouble(uiShape["warp_ratio"], 0.1).toFloat()
    val backdropBlobs: Int get() = MiniJson.asInt(uiShape["backdrop_blobs"], 5)
    val horizontalPaddingDp: Int = 16

    /** P13：可交互元素的形状风格，由当前主题绑定（切主题即换形状），未知主题回退有机圆角。 */
    val shapeStyle: ShapeStyle get() = ShapeStyle.bind(_theme.value.id)

    /** P13：棋盘整体排布风格，由当前主题绑定（切主题即换棋盘造型），未知主题回退方阵。 */
    val boardLayoutStyle: BoardLayoutStyle get() = BoardLayoutStyle.bind(_theme.value.id)

    /** 数字模式：从 pack_number.generator 读取参数生成 1..N 目标，默认 1..N。 */
    fun startLevel(levelId: String, seed: Int? = null) {
        val level = difficulty.level(levelId) ?: error("未知难度档位: $levelId")
        val spec = content.pack("pack_number")?.manifest?.generator
        val targets = NumberGenerator.targets(level.cellCount, spec)
        val next = engine.start(level, packId = "pack_number", targets = targets, seed = seed)
        lastLaunch = Launch.Number(levelId)
        applyStarted(next, level.previewSec)
    }

    /** 文字模式：校验解锁 → 构造目标/干扰卡与档位 → 开局。返回是否成功进入对局。 */
    fun startSequence(packId: String, sequenceId: String, seed: Int? = null): Boolean {
        val pack = content.pack(packId) ?: return false
        val sequence = pack.sequence(sequenceId) ?: return false
        if (!isPackUnlocked(packId)) return false
        val rng = if (seed == null) Random.Default else Random(seed)
        val round = runCatching {
            SequenceRoundBuilder.build(pack, sequence, content.packs, content.iconLibrary, difficulty, rng)
        }.getOrNull() ?: return false
        if (round.shortfall > 0) {
            Log.w(
                TAG,
                "序列 $sequenceId 干扰卡不足：棋盘 ${round.level.cellCount} 格，目标 ${round.targets.size}，" +
                    "干扰 ${round.distractors.size}，留空 ${round.shortfall} 格",
            )
        }
        val next = engine.start(
            round.level,
            packId = packId,
            targets = round.targets,
            distractors = round.distractors,
            seed = seed,
        )
        lastLaunch = Launch.Text(packId, sequenceId)
        applyStarted(next, round.level.previewSec)
        if (BuildConfig.DEBUG) {
            Log.d(
                "FocusChargeE2E",
                "FC_ROUND pack=$packId sequence=$sequenceId items=${round.targets.size} " +
                    "distractors=${round.distractors.size} cells=${round.level.cellCount}",
            )
        }
        return true
    }

    /** 学习类关卡：点「开始」从预览进入 PLAYING。 */
    fun startPlaying() {
        val next = engine.startPlaying()
        if (next.phase == GamePhase.PLAYING) {
            _snapshot.value = next
            dispatchFeedback(next.lastEvent)
        }
    }

    /** 重来当前关卡/题目：数字模式按档位、文字模式按包+序列重新开局。 */
    fun restart() {
        if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_RESTART")
        when (val launch = lastLaunch) {
            is Launch.Number -> startLevel(launch.levelId)
            is Launch.Text -> startSequence(launch.packId, launch.sequenceId)
            null -> Unit
        }
    }

    private fun applyStarted(next: GameSnapshot, configuredPreviewSec: Int) {
        if (next.previewClamped) {
            Log.i(TAG, "预览时间由 ${configuredPreviewSec}s 钳制到 ${next.previewTotalSec}s (level=${next.levelId})")
        }
        dispatchedEventSeq = -1
        savedEventSeq = -1
        scheduler.reset()
        restTracker.reset()
        _restReminder.value = null
        _newAchievements.value = emptyList()
        _disturbFrame.value = DisturbFrame.EMPTY
        _snapshot.value = next
        if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_START level=${next.levelId}")
        dispatchFeedback(next.lastEvent)
    }

    fun tick() {
        // 已退出对局（IDLE）：忽略残留回调，避免把引擎里的旧对局重新写回快照
        if (_snapshot.value.phase == GamePhase.IDLE) return
        val next = engine.tick()
        _snapshot.value = next
        val prevFrame = _disturbFrame.value
        val frame = computeDisturb(next)
        _disturbFrame.value = frame
        val settings = _profile.value.settings
        if (prevFrame.shells.isNotEmpty() && frame.shells.isEmpty() &&
            next.phase == GamePhase.PLAYING && settings.sound && settings.disturbEnabled
        ) {
            sound.play(SoundEffect.SHELL_PASS)
        }
        val active = next.phase == GamePhase.PREVIEW ||
            next.phase == GamePhase.COUNTDOWN ||
            next.phase == GamePhase.PLAYING
        if (restTracker.tick(clock.nowMillis().toDouble(), active)) {
            val style = RestReminderStyle.forIndex(restReminderCount++)
            _restReminder.value = RestReminderUi(message = restReminderText, style = style)
            if (BuildConfig.DEBUG) {
                Log.d(
                    "FocusChargeE2E",
                    "FC_REST sec=${"%.1f".format(restTracker.elapsedSec)} triggered style=${style.name}",
                )
            }
        }
        dispatchFeedback(next.lastEvent)
    }

    fun onCardClick(cardId: String) {
        val next = engine.onCardClick(cardId)
        _snapshot.value = next
        _disturbFrame.value = computeDisturb(next)
        dispatchFeedback(next.lastEvent)
        if (BuildConfig.DEBUG && next.lastEvent != null) {
            Log.d(TAG, "FC_EVENT seq=${next.lastEvent.seq} type=${next.lastEvent.type} card=$cardId")
        }
    }

    fun useHint() {
        _snapshot.value = engine.useHint()
    }

    fun pause() {
        restTracker.tick(clock.nowMillis().toDouble(), active = false)
        _snapshot.value = engine.pause()
    }

    /** 关闭休息提醒浮层；本轮不再重复弹出，退出对局或重新开局后清零。 */
    fun dismissRestReminder() {
        _restReminder.value = null
    }

    fun resume() {
        _snapshot.value = engine.resume()
    }

    /** 静态页面导航：对局中不改变栈，退出对局自然回到发起页。 */
    fun navigateTo(screen: AppScreen) {
        _nav.value = AppNavigator.open(_nav.value, screen)
    }

    /** 返回上一页；已在根页时返回 false，由宿主决定是否退出应用。 */
    fun navigateBack(): Boolean {
        val next = AppNavigator.back(_nav.value)
        if (next == _nav.value) return false
        _nav.value = next
        return true
    }

    /** 设置写入口：合并 → 原子落盘 → 刷新 StateFlow；干扰相关字段改动立即反映到粒子层。 */
    fun updateSettings(transform: (Settings) -> Settings) {
        val current = _profile.value
        val updated = current.copy(settings = transform(current.settings))
        if (updated == current) return
        store.save(updated)
        _profile.value = updated
        syncTheme(updated)
        _disturbFrame.value = computeDisturb(_snapshot.value)
    }

    /** P7：切换主题（仅已解锁主题可生效）；返回是否接受。 */
    fun setTheme(themeId: String): Boolean {
        val target = themeCatalog.find(themeId) ?: return false
        if (!themeCatalog.isUnlocked(target, _profile.value)) return false
        updateSettings { it.copy(theme = themeId) }
        return true
    }

    /** 主题解析结果变化时同步并打点（E2E 断言主题切换生效）。 */
    private fun syncTheme(profile: Profile) {
        val resolved = themeCatalog.resolve(profile)
        if (_theme.value.id != resolved.id) {
            _theme.value = resolved
            if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_THEME id=${resolved.id}")
        }
    }

    fun toggleSound() = updateSettings { it.copy(sound = !it.sound) }

    fun toggleVibration() = updateSettings { it.copy(vibration = !it.vibration) }

    /** 干扰总开关：关闭后零粒子零抖动，切后台/重启后保持。 */
    fun toggleDisturb() = updateSettings { it.copy(disturbEnabled = !it.disturbEnabled) }

    fun setQuality(quality: String) {
        if (quality in VALID_QUALITIES) updateSettings { it.copy(quality = quality) }
    }

    fun setOrientation(orientation: String) {
        if (orientation in VALID_ORIENTATIONS) updateSettings { it.copy(orientation = orientation) }
    }

    private fun computeDisturb(s: GameSnapshot): DisturbFrame {
        val settings = _profile.value.settings
        val frame = scheduler.tick(
            nowSec = clock.nowMillis() / 1000.0,
            snapshot = s,
            quality = settings.quality,
            masterEnabled = settings.disturbEnabled,
        )
        if (BuildConfig.DEBUG && !frame.isEmpty && ++disturbLogTick % DISTURB_LOG_EVERY_TICKS == 0) {
            Log.d(
                "FocusChargeE2E",
                "FC_DISTURB profile=${s.disturbProfile} smoke=${frame.smoke.size} " +
                    "shells=${frame.shells.size} flash=${frame.flash != null} " +
                    "shake=${frame.shake.active} drift=${frame.drift.size}",
            )
        }
        return frame
    }

    fun backToIdle() {
        if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_IDLE")
        dispatchedEventSeq = -1
        savedEventSeq = -1
        scheduler.reset()
        restTracker.reset()
        _restReminder.value = null
        _newAchievements.value = emptyList()
        _disturbFrame.value = DisturbFrame.EMPTY
        // 引擎必须一起复位：只改快照的话，下一帧 tick 会把引擎里的 PLAYING 状态写回来
        _snapshot.value = engine.reset()
    }

    /** 统一走 UnlockEvaluator 评估 manifest.unlock（存档 unlocked_packs 命中或规则满足）；未注册的包视为未解锁。 */
    fun isPackUnlocked(packId: String, profile: Profile = _profile.value): Boolean {
        val pack = content.pack(packId) ?: return false
        return UnlockEvaluator.isPackUnlocked(packId, UnlockEvaluator.ruleFrom(pack.manifest.unlock), profile)
    }

    private fun dispatchFeedback(event: GameEvent?) {
        if (event == null || event.seq == dispatchedEventSeq) return
        dispatchedEventSeq = event.seq
        val settings = _profile.value.settings
        when (event.type) {
            GameEventType.PREVIEW_START -> {
                if (settings.sound) sound.play(SoundEffect.GAME_START)
            }
            GameEventType.HIT -> {
                if (settings.sound) sound.play(SoundEffect.CLICK_OK)
                if (settings.vibration) haptics.tapCorrect()
            }
            GameEventType.ERROR -> {
                if (settings.sound) sound.play(SoundEffect.CLICK_ERROR)
                if (settings.vibration) haptics.tapError()
            }
            GameEventType.FINISH -> {
                if (settings.sound) {
                    sound.play(SoundEffect.GAME_END)
                    sound.play(
                        when {
                            _snapshot.value.stars >= 3 -> SoundEffect.STAR_3
                            _snapshot.value.stars == 2 -> SoundEffect.STAR_2
                            else -> SoundEffect.STAR_1
                        }
                    )
                }
                if (settings.vibration) haptics.levelComplete()
                saveResultIfNeeded(_snapshot.value, event)
            }
            GameEventType.COUNTDOWN_TICK -> {
                if (settings.sound) sound.play(SoundEffect.COUNTDOWN_TICK)
            }
            else -> Unit
        }
    }

    private fun saveResultIfNeeded(s: GameSnapshot, event: GameEvent) {
        if (event.seq == savedEventSeq) return
        savedEventSeq = event.seq
        val key = "${s.packId}:${s.levelId}"
        val run = RunEntry(
            timeSec = s.elapsedSec,
            errors = s.errors,
            stars = s.stars,
            effectiveTimeSec = s.effectiveTimeSec,
            at = Instant.now().toString(),
        )
        val today = LocalDate.now().toString()
        val merged = ProfileLogic.mergeRun(_profile.value, key, run)
        val checkin = ProfileLogic.advanceCheckin(merged.checkin, today)
        var updated = merged.copy(checkin = checkin)
        // P7：关卡通关后把新满足条件的主题写入 unlocked_themes，并求值成就
        val newThemes = themeCatalog.newlyUnlocked(updated)
        if (newThemes.isNotEmpty()) {
            updated = updated.copy(unlockedThemes = (updated.unlockedThemes + newThemes).distinct())
            if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_THEME_UNLOCK ids=${newThemes.joinToString(",")}")
        }
        // P8：星数/通关数达标后把新解锁的内容包写入 unlocked_packs（以后不会回锁）
        val newPacks = content.packs
            .map { it.manifest }
            .filter { manifest ->
                manifest.packId !in updated.unlockedPacks &&
                    UnlockEvaluator.isUnlocked(UnlockEvaluator.ruleFrom(manifest.unlock), updated)
            }
            .map { it.packId }
        if (newPacks.isNotEmpty()) {
            updated = updated.copy(unlockedPacks = (updated.unlockedPacks + newPacks).distinct())
            if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_PACK_UNLOCK ids=${newPacks.joinToString(",")}")
        }
        val outcome = RunOutcome(
            packId = s.packId,
            levelId = s.levelId,
            cellCount = s.rows * s.cols,
            stars = s.stars,
            errors = s.errors,
            disturbProfile = s.disturbProfile,
            disturbEnabled = _profile.value.settings.disturbEnabled,
        )
        val newlyEarned = AchievementEvaluator.evaluate(updated, achievementDefs, outcome, packTotals)
        if (newlyEarned.isNotEmpty()) {
            updated = updated.copy(achievements = updated.achievements + newlyEarned.associate { it.id to today })
            _newAchievements.value = newlyEarned
            if (BuildConfig.DEBUG) Log.d("FocusChargeE2E", "FC_ACH unlock=${newlyEarned.joinToString(",") { it.id }}")
        }
        store.save(updated)
        _profile.value = updated
        syncTheme(updated)
    }

    override fun onCleared() {
        updateScope.cancel()
        sound.release()
    }

    private companion object {
        const val TAG = "FocusChargeVM"
        // P9：tick 由 vsync 帧驱动（约 60Hz），调试干扰日志按 30 帧（约 0.5s）节流一次
        const val DISTURB_LOG_EVERY_TICKS = 30
        val VALID_QUALITIES = setOf("low", "mid", "high")
        val VALID_ORIENTATIONS = setOf("portrait", "landscape", "auto")
    }
}
