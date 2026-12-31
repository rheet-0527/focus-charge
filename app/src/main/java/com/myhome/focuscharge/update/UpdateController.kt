package com.myhome.focuscharge.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 在线升级状态机：UI 只渲染这些状态，全部迁移都在 [UpdateController] 内完成。 */
sealed interface UpdateState {
    /** 无浮层。 */
    object Idle : UpdateState

    /** 手动检查中（静默检查不显示）。 */
    object Checking : UpdateState

    /** 手动检查结果：已是最新。 */
    data class UpToDate(val versionName: String) : UpdateState

    /** 发现新版本，等待用户点「立即更新」。 */
    data class Available(val manifest: UpdateManifest) : UpdateState

    /** 下载中；downloaded/total 为字节。 */
    data class Downloading(val manifest: UpdateManifest, val downloaded: Long, val total: Long) : UpdateState

    /** 安装包已下载并通过 sha256 校验；needsPermission=true 时须先去系统授权「安装未知应用」。 */
    data class Ready(val manifest: UpdateManifest, val apkPath: String, val needsPermission: Boolean) : UpdateState

    /** 检查或下载失败；manifest!=null 表示是下载/安装阶段失败（可重试下载），null 表示检查阶段失败。 */
    data class Failed(val message: String, val manifest: UpdateManifest?) : UpdateState
}

/** 下载中被用户取消：onProgress 回调里抛出以跳出阻塞读循环。 */
private class UpdateCancelled : Exception()

/** 安装包校验不通过（大小 / sha256 不符）。 */
private class UpdateVerificationException(message: String) : Exception(message)

/**
 * 在线升级协调者（纯 JVM 可测）：
 * - 静默检查：启动时调用，6 小时内不重复，网络失败静默跳过，有新版本才提示，用户点过「稍后」的版本不再提示；
 * - 手动检查：设置页「检查更新」，总是请求并给出结果；
 * - 下载：先看缓存文件是否已通过 sha256（重进不再下），再流式下载 + 节流刷新进度；
 * - 安装：校验 → 权限不足先跳系统授权页 → 调起系统安装器（应用内不能静默安装）。
 */
class UpdateController(
    private val currentVersionCode: Int,
    private val currentVersionName: String,
    private val manifestUrl: String?,
    private val fetcher: UpdateFetcher,
    private val downloader: UpdateDownloader,
    private val installer: UpdateInstaller,
    private val prefs: UpdatePrefs,
    private val apkDir: File,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val minSilentIntervalMs: Long = SILENT_INTERVAL_MS,
    private val logger: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val prefsLock = Any()
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    /** 下载代次：取消后旧任务即使还在阻塞读里，下一次 onProgress 也会发现代次变了并中止。 */
    private var downloadGeneration = 0L

    /** 启动时静默检查（不显示「检查中」「已是最新」，失败也不打扰）。 */
    fun checkOnLaunch() {
        startCheck(silent = true)
    }

    /** 设置页手动检查：下载进行中时不打断。 */
    fun checkManual() {
        if (_state.value is UpdateState.Downloading) return
        startCheck(silent = false)
    }

    fun download() {
        val available = _state.value as? UpdateState.Available ?: return
        val manifest = available.manifest
        val base = manifestUrl?.takeIf { it.isNotBlank() }
        if (base == null) {
            _state.value = UpdateState.Failed("未配置更新地址", manifest)
            return
        }
        val apkUrl = UpdateManifestParser.resolveApkUrl(base, manifest.apkUrl)
        downloadJob?.cancel()
        val generation = ++downloadGeneration
        val dest = File(apkDir, "update-${manifest.versionCode}.apk")
        downloadJob = scope.launch {
            var lastStep = -1L
            try {
                val cached = withContext(ioDispatcher) {
                    dest.isFile && dest.length() == manifest.sizeBytes && Sha256.matches(dest, manifest.sha256)
                }
                if (cached) {
                    markReady(manifest, dest)
                    return@launch
                }
                _state.value = UpdateState.Downloading(manifest, 0L, manifest.sizeBytes)
                logger("download start url=$apkUrl size=${manifest.sizeBytes}")
                withContext(ioDispatcher) {
                    apkDir.mkdirs()
                    apkDir.listFiles()?.forEach { f -> if (f.name.startsWith("update-")) f.delete() }
                    downloader.download(apkUrl, dest) { done, total ->
                        if (generation != downloadGeneration || _state.value !is UpdateState.Downloading) {
                            throw UpdateCancelled()
                        }
                        val denom = if (total > 0) total else manifest.sizeBytes
                        val step = if (denom <= 0) done else done * 50 / denom
                        if (step != lastStep) {
                            lastStep = step
                            _state.value = UpdateState.Downloading(manifest, done.coerceAtMost(denom), denom)
                        }
                    }
                }
                if (generation != downloadGeneration) return@launch
                withContext(ioDispatcher) {
                    if (dest.length() != manifest.sizeBytes) throw UpdateVerificationException("安装包大小不符")
                    if (!Sha256.matches(dest, manifest.sha256)) throw UpdateVerificationException("安装包校验失败（SHA-256 不一致）")
                }
                if (generation != downloadGeneration) return@launch
                markReady(manifest, dest)
            } catch (c: CancellationException) {
                throw c
            } catch (e: UpdateCancelled) {
                // 用户取消：cancelDownload() 已把状态改回 Available
            } catch (e: Exception) {
                if (generation != downloadGeneration) return@launch
                logger("download failed msg=${e.message}")
                dest.delete()
                _state.value = UpdateState.Failed(describeDownloadError(e), manifest)
            }
        }
    }

    /**
     * 安装已就绪的安装包：先复核文件完好 → 权限不足跳系统授权页（状态转 needsPermission）→
     * 调起系统安装器。系统界面取消后回到应用仍是 Ready，可再次点「立即安装」。
     */
    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return
        val file = File(ready.apkPath)
        if (!Sha256.matches(file, ready.manifest.sha256)) {
            _state.value = UpdateState.Failed("安装包已失效，请重新下载", ready.manifest)
            return
        }
        if (!installer.canInstall()) {
            installer.openInstallPermissionSettings()
            _state.value = ready.copy(needsPermission = true)
            logger("install need_permission")
            return
        }
        val launched = runCatching { installer.install(file) }.getOrDefault(false)
        if (launched) {
            logger("install launched version=${ready.manifest.versionName}")
            _state.value = ready.copy(needsPermission = false)
        } else {
            _state.value = UpdateState.Failed("无法打开系统安装器", ready.manifest)
        }
    }

    /** 从系统授权页返回时刷新权限状态：已授权则「去开启安装权限」变回「立即安装」。 */
    fun onAppResume() {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (ready.needsPermission && installer.canInstall()) {
            _state.value = ready.copy(needsPermission = false)
            logger("install permission granted")
        }
    }

    fun cancelDownload() {
        val downloading = _state.value as? UpdateState.Downloading ?: return
        downloadJob?.cancel()
        _state.value = UpdateState.Available(downloading.manifest)
        logger("download cancelled")
    }

    /** 关闭浮层：发现新版本或已下载就绪时记下跳过版本，静默检查不再重复提示（手动检查不受影响）。 */
    fun dismiss() {
        when (val s = _state.value) {
            is UpdateState.Downloading -> {
                cancelDownload()
                return
            }
            is UpdateState.Available -> markSkipped(s.manifest.versionCode)
            is UpdateState.Ready -> markSkipped(s.manifest.versionCode)
            else -> Unit
        }
        if (_state.value != UpdateState.Idle) logger("dismissed")
        _state.value = UpdateState.Idle
    }

    /** 失败浮层的「重试 / 重新检查」：下载类失败回到下载，检查类失败重新检查。 */
    fun retry() {
        val failed = _state.value as? UpdateState.Failed ?: return
        if (failed.manifest != null) {
            _state.value = UpdateState.Available(failed.manifest)
            download()
        } else {
            checkManual()
        }
    }

    private fun startCheck(silent: Boolean) {
        val url = manifestUrl?.takeIf { it.isNotBlank() }
        if (url == null) {
            if (!silent) _state.value = UpdateState.Failed("未配置更新地址", null)
            return
        }
        checkJob?.cancel()
        checkJob = scope.launch {
            if (!silent) _state.value = UpdateState.Checking
            logger("check start source=${if (silent) "launch" else "manual"} url=$url")
            try {
                val outcome = withContext(ioDispatcher) { fetchOutcome(url, silent) }
                when (outcome) {
                    Outcome.Skipped -> logger("check skipped")
                    Outcome.UpToDate -> {
                        // 静默检查「已是最新」不弹窗，只有手动检查才展示结果
                        if (!silent) _state.value = UpdateState.UpToDate(currentVersionName)
                        logger("up_to_date current=$currentVersionCode silent=$silent")
                    }
                    is Outcome.Available -> {
                        _state.value = UpdateState.Available(outcome.manifest)
                        logger("available version=${outcome.manifest.versionName} code=${outcome.manifest.versionCode}")
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                logger("check failed msg=${e.message}")
                if (!silent) _state.value = UpdateState.Failed(describeCheckError(e), null)
            }
        }
    }

    private fun fetchOutcome(url: String, silent: Boolean): Outcome {
        val now = nowMs()
        val stored = synchronized(prefsLock) { prefs.load() }
        if (silent && (now - stored.lastCheckMs) in 0 until minSilentIntervalMs) return Outcome.Skipped
        val manifest = UpdateManifestParser.parse(fetcher.fetch(url))
        synchronized(prefsLock) {
            prefs.save(prefs.load().copy(lastCheckMs = now))
        }
        return when {
            manifest.versionCode <= currentVersionCode -> Outcome.UpToDate
            silent && manifest.versionCode == stored.skippedVersionCode -> Outcome.Skipped
            else -> Outcome.Available(manifest)
        }
    }

    private fun markReady(manifest: UpdateManifest, dest: File) {
        val needs = !installer.canInstall()
        _state.value = UpdateState.Ready(manifest, dest.absolutePath, needsPermission = needs)
        logger("ready version=${manifest.versionName} needsPermission=$needs")
    }

    private fun markSkipped(versionCode: Int) {
        synchronized(prefsLock) {
            val cur = prefs.load()
            if (cur.skippedVersionCode != versionCode) prefs.save(cur.copy(skippedVersionCode = versionCode))
        }
    }

    private fun describeCheckError(e: Exception): String = when (e) {
        is UpdateHttpException -> "服务器返回 HTTP ${e.code}"
        is UnknownHostException -> "网络不可用，无法连接更新服务器"
        is SocketTimeoutException -> "连接更新服务器超时"
        is IllegalArgumentException -> e.message?.takeIf { it.isNotBlank() } ?: "更新信息格式错误"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "检查更新失败"
    }

    private fun describeDownloadError(e: Exception): String = when (e) {
        is UpdateHttpException -> "下载失败：服务器返回 HTTP ${e.code}"
        is UnknownHostException -> "网络不可用，无法下载安装包"
        is SocketTimeoutException -> "下载安装包超时"
        else -> e.message?.takeIf { it.isNotBlank() } ?: "下载安装包失败"
    }

    private sealed interface Outcome {
        object Skipped : Outcome
        object UpToDate : Outcome
        data class Available(val manifest: UpdateManifest) : Outcome
    }

    companion object {
        /** 静默检查节流：6 小时。 */
        const val SILENT_INTERVAL_MS: Long = 6 * 60 * 60 * 1000L
    }
}
