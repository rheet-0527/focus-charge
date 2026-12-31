package com.myhome.focuscharge

import com.myhome.focuscharge.utils.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 最小 JSON 编解码器：覆盖往返、转义、数字与恶意输入拒绝。 */
class MiniJsonTest {

    @Test
    fun `嵌套对象数组中文与转义往返一致`() {
        val original = linkedMapOf<String, Any?>(
            "中文键" to "床前明月光\n\"静夜思\"\\路径\t${0x0C.toChar()}",
            "num" to -12.5,
            "int" to 42,
            "bool" to true,
            "nil" to null,
            "list" to listOf(1, "二", linkedMapOf("k" to false)),
        )
        val text = MiniJson.stringify(original)
        val parsed = MiniJson.asObject(MiniJson.parse(text)) ?: error("根不是对象")
        assertEquals("床前明月光\n\"静夜思\"\\路径\t${0x0C.toChar()}", parsed["中文键"])
        assertEquals(-12.5, MiniJson.asDouble(parsed["num"], 0.0), 0.0)
        assertEquals(42, MiniJson.asInt(parsed["int"], -1))
        assertEquals(true, parsed["bool"])
        assertEquals(null, parsed["nil"])
        assertEquals(3, MiniJson.asArray(parsed["list"])?.size)
        assertEquals("{\"a\":1,\"b\":[2,3]}", MiniJson.stringify(
            linkedMapOf("a" to 1, "b" to listOf(2, 3)), indent = 0
        ))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝尾部残留内容`() {
        MiniJson.parse("{\"a\":1} trailing")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝未转义控制字符`() {
        MiniJson.parse("{\"a\":\"line\nbreak\"}")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `拒绝超深嵌套`() {
        val deep = "[".repeat(40) + "1" + "]".repeat(40)
        MiniJson.parse(deep)
    }

    @Test
    fun `类型读取辅助对非法值回退默认`() {
        assertEquals(7, MiniJson.asInt("nope", 7))
        assertEquals(1.25, MiniJson.asDouble("nope", 1.25), 0.0)
        assertEquals(true, MiniJson.asBool("nope", true))
        assertTrue(MiniJson.asObject("[1,2]") == null)
    }
}
