package com.myhome.focuscharge.data

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/**
 * 唯一触碰应用私有数据目录的层：filesDir/save/profile.json。
 * 写入走「临时文件 + 同目录原子替换」；损坏文件先留 .corrupt 副本再回退默认。
 */
class ProfileStore(
    private val dir: File,
    private val today: () -> String = { LocalDate.now().toString() },
) {
    private val file = File(dir, "save/profile.json")

    fun path(): File = file

    fun load(): Profile = synchronized(this) {
        if (!file.isFile) {
            val defaults = ProfileCodec.defaults(today())
            saveLocked(defaults)
            return defaults
        }
        val text = file.readText(Charsets.UTF_8)
        val decoded = runCatching { ProfileCodec.decodeOrThrow(text, today()) }
        if (decoded.isSuccess) {
            return decoded.getOrThrow()
        }
        // 致命损坏：留证据副本，不静默覆盖
        val backup = File(file.parentFile, "profile.json.corrupt-${System.currentTimeMillis()}")
        backup.writeText(text, Charsets.UTF_8)
        val defaults = ProfileCodec.defaults(today())
        saveLocked(defaults)
        return defaults
    }

    fun save(profile: Profile) = synchronized(this) {
        saveLocked(profile)
    }

    private fun saveLocked(profile: Profile) {
        val parent = file.parentFile ?: error("存档目录为空")
        if (!parent.exists() && !parent.mkdirs()) error("无法创建存档目录 ${parent.path}")
        val tmp = File(parent, "profile.json.tmp")
        tmp.writeText(ProfileCodec.encode(profile), Charsets.UTF_8)
        runCatching {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { exc ->
            // Windows 个别文件系统不支持 ATOMIC_MOVE；同目录 REPLACE_EXISTING 仍可避免写一半
            // （File.renameTo 在 Windows 遇已存在目标会返回 false，故不用 renameTo）
            if (exc is AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } else {
                throw exc
            }
        }
    }
}
