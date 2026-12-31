package com.myhome.focuscharge

import com.myhome.focuscharge.data.ProfileCodec
import com.myhome.focuscharge.data.ProfileLogic
import com.myhome.focuscharge.data.RunEntry
import com.myhome.focuscharge.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 存档编解码：往返、缺字段合并、字段类型容错与致命损坏回退。 */
class ProfileCodecTest {
    private val today = "2026-12-30"

    @Test
    fun `完整存档编解码往返一致`() {
        var profile = ProfileCodec.defaults(today)
        profile = ProfileLogic.advanceCheckin(profile.checkin, today).let { profile.copy(checkin = it) }
        profile = ProfileLogic.mergeRun(profile, "pack_number:normal", RunEntry(38.6, 0, 3, 38.6, today))
        profile = profile.copy(
            settings = Settings(quality = "high", theme = "ink"),
            achievements = mapOf("first_clear" to today),
        )
        val decoded = ProfileCodec.decodeOrThrow(ProfileCodec.encode(profile), today)
        assertEquals(profile, decoded)
        assertEquals(38.6, decoded.records["pack_number:normal"]?.bestTime ?: 0.0, 1e-9)
        assertEquals(mapOf("first_clear" to today), decoded.achievements)
    }

    @Test
    fun `缺字段深度合并默认值且保留已识别字段`() {
        val partial = """{"schema_version":1,"settings":{"quality":"low"},"player":{"nickname":"小明"}}"""
        val decoded = ProfileCodec.decodeOrThrow(partial, today)
        assertEquals("小明", decoded.player.nickname)
        assertEquals("low", decoded.settings.quality)
        assertTrue(decoded.settings.sound)
        assertEquals(3, decoded.unlockedThemes.size)
        assertEquals(4, decoded.unlockedPacks.size)
        assertEquals(today, decoded.player.createdAt)
    }

    @Test
    fun `字段类型错误回退默认而非崩溃`() {
        val brokenFields = """{"schema_version":1,"settings":{"quality":"ultra","sound":"yes"},"checkin":{"days":"bad"}}"""
        val decoded = ProfileCodec.decodeOrThrow(brokenFields, today)
        assertEquals("mid", decoded.settings.quality)
        assertTrue(decoded.settings.sound)
        assertEquals(0, decoded.checkin.days)
    }

    @Test
    fun `更高 schema_version 仍读取已知字段`() {
        val future = """{"schema_version":2,"settings":{"vibration":false},"new_field":{"x":1}}"""
        val decoded = ProfileCodec.decodeOrThrow(future, today)
        assertFalse(decoded.settings.vibration)
        assertEquals(2, decoded.schemaVersion)
    }

    @Test
    fun `致命损坏 decode 回退默认且 decodeOrThrow 抛异常`() {
        val garbage = "{not-json"
        assertEquals(ProfileCodec.defaults(today), ProfileCodec.decode(garbage, today))
        var threw = false
        try {
            ProfileCodec.decodeOrThrow(garbage, today)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
