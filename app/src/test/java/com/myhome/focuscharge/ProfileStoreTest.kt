package com.myhome.focuscharge

import com.myhome.focuscharge.data.ProfileCodec
import com.myhome.focuscharge.data.ProfileLogic
import com.myhome.focuscharge.data.ProfileStore
import com.myhome.focuscharge.data.RunEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 存档落盘：首启创建、往返、覆盖写原子替换、损坏备份与回退。 */
class ProfileStoreTest {
    private val today = "2026-12-30"
    private lateinit var dir: File

    private fun setUpDir() {
        dir = Files.createTempDirectory("focus_store_test").toFile()
    }

    private fun tearDownDir() {
        dir.walkTopDown().sortedByDescending { it.absolutePath }.forEach { it.delete() }
    }

    @Test
    fun `首启自动创建 profile json 并可往返`() {
        setUpDir()
        try {
            val store = ProfileStore(dir) { today }
            assertFalse(store.path().isFile)
            val first = store.load()
            assertTrue(store.path().isFile)
            assertEquals(ProfileCodec.defaults(today), first)

            val updated = ProfileLogic.mergeRun(
                first, "pack_number:normal", RunEntry(40.0, 1, 2, 42.0, today)
            )
            store.save(updated)
            assertEquals(updated, store.load())
            assertFalse(File(store.path().parentFile, "profile.json.tmp").exists())
        } finally {
            tearDownDir()
        }
    }

    @Test
    fun `覆盖写不残留临时文件且内容完整`() {
        setUpDir()
        try {
            val store = ProfileStore(dir) { today }
            store.load()
            for (i in 1..3) {
                val p = ProfileLogic.mergeRun(
                    store.load(), "pack_number:easy", RunEntry(30.0 + i, 0, 3, 30.0 + i, today)
                )
                store.save(p)
            }
            val text = store.path().readText(Charsets.UTF_8)
            assertTrue(text.contains("\"avg_time_last10\""))
            assertEquals(3, ProfileCodec.decodeOrThrow(text, today)
                .records["pack_number:easy"]?.playCount)
            assertFalse(File(store.path().parentFile, "profile.json.tmp").exists())
        } finally {
            tearDownDir()
        }
    }

    @Test
    fun `损坏存档留 corrupt 备份并回退默认`() {
        setUpDir()
        try {
            val store = ProfileStore(dir) { today }
            store.load()
            val garbage = "{\"schema_version\":1,\"broken\":"
            store.path().writeText(garbage, Charsets.UTF_8)
            val recovered = store.load()
            assertEquals(ProfileCodec.defaults(today), recovered)
            val backups = store.path().parentFile!!.listFiles { f ->
                f.name.startsWith("profile.json.corrupt-")
            }.orEmpty()
            assertEquals(1, backups.size)
            assertEquals(garbage, backups[0].readText(Charsets.UTF_8))
        } finally {
            tearDownDir()
        }
    }
}
