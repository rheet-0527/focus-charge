package com.myhome.focuscharge.utils

/**
 * 零依赖最小 JSON 编解码器：纯 Kotlin，可在 JVM 单测里直接跑。
 * 解析结果为 Map<String, Any?> / List<Any?> / String / Double / Boolean / null。
 */
object MiniJson {
    private const val MAX_DEPTH = 32

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue(0)
        parser.skipWhitespace()
        if (parser.pos != text.length) {
            throw IllegalArgumentException("JSON 尾部存在多余内容，位置 ${parser.pos}")
        }
        return value
    }

    fun asObject(value: Any?): Map<String, Any?>? = (value as? Map<*, *>)?.mapNotNull { (k, v) ->
        (k as? String)?.to(v)
    }?.toMap()

    fun asArray(value: Any?): List<Any?>? = value as? List<*>

    fun asString(value: Any?): String? = value as? String

    fun asInt(value: Any?, default: Int): Int = when (value) {
        is Double -> if (value.isFinite() && value == value.toInt().toDouble()) value.toInt() else default
        is Int -> value
        is Long -> value.toInt()
        else -> default
    }

    fun asDouble(value: Any?, default: Double): Double = when (value) {
        is Double -> value
        is Int -> value.toDouble()
        is Long -> value.toDouble()
        else -> default
    }

    fun asBool(value: Any?, default: Boolean): Boolean = value as? Boolean ?: default

    fun stringify(value: Any?, indent: Int = 2): String {
        val sb = StringBuilder()
        write(value, sb, indent, 0)
        return sb.toString()
    }

    private fun write(value: Any?, sb: StringBuilder, indent: Int, depth: Int) {
        if (depth > MAX_DEPTH) throw IllegalArgumentException("JSON 嵌套超过 $MAX_DEPTH 层")
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(value)
            is String -> writeString(value, sb)
            is Number -> writeNumber(value, sb)
            is Map<*, *> -> {
                if (value.isEmpty()) {
                    sb.append("{}")
                    return
                }
                val nl = if (indent > 0) "\n" else ""
                val comma = if (indent > 0) ",\n" else ","
                sb.append('{').append(nl)
                value.entries.forEachIndexed { index, (k, v) ->
                    if (index > 0) sb.append(comma)
                    appendIndent(sb, indent, depth + 1)
                    writeString((k as? String) ?: "", sb)
                    sb.append(if (indent > 0) ": " else ":")
                    write(v, sb, indent, depth + 1)
                }
                sb.append(nl)
                appendIndent(sb, indent, depth)
                sb.append('}')
            }
            is Iterable<*> -> {
                val list = value.toList()
                if (list.isEmpty()) {
                    sb.append("[]")
                    return
                }
                val nl = if (indent > 0) "\n" else ""
                val comma = if (indent > 0) ",\n" else ","
                sb.append('[').append(nl)
                list.forEachIndexed { index, item ->
                    if (index > 0) sb.append(comma)
                    appendIndent(sb, indent, depth + 1)
                    write(item, sb, indent, depth + 1)
                }
                sb.append(nl)
                appendIndent(sb, indent, depth)
                sb.append(']')
            }
            else -> throw IllegalArgumentException("不支持的 JSON 类型: ${value::class.java.name}")
        }
    }

    private fun appendIndent(sb: StringBuilder, indent: Int, depth: Int) {
        repeat(indent * depth) { sb.append(' ') }
    }

    private fun writeString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                0x0C.toChar() -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private fun writeNumber(n: Number, sb: StringBuilder) {
        val d = n.toDouble()
        if (!d.isFinite()) throw IllegalArgumentException("JSON 不允许 NaN / Infinity")
        if (d == d.toLong().toDouble() && d in -1e15..1e15 && n !is Float) {
            sb.append(d.toLong())
        } else {
            sb.append(d)
        }
    }

    private class Parser(private val text: String) {
        var pos = 0
            private set

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\r\n") pos++
        }

        fun parseValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw IllegalArgumentException("JSON 嵌套超过 $MAX_DEPTH 层")
            skipWhitespace()
            if (pos >= text.length) throw IllegalArgumentException("JSON 意外结束，位置 $pos")
            return when (text[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("非法 JSON 字符 '${text[pos]}'，位置 $pos")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            if (!text.startsWith(word, pos)) {
                throw IllegalArgumentException("非法字面量，位置 $pos")
            }
            pos += word.length
            return result
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= text.length || text[pos] != '"') {
                    throw IllegalArgumentException("对象键必须为字符串，位置 $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= text.length || text[pos] != ':') {
                    throw IllegalArgumentException("对象键后缺少冒号，位置 $pos")
                }
                pos++
                map[key] = parseValue(depth)
                skipWhitespace()
                when (text.getOrNull(pos)) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("对象缺少逗号或右括号，位置 $pos")
                }
            }
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue(depth))
                skipWhitespace()
                when (text.getOrNull(pos)) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("数组缺少逗号或右括号，位置 $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                when {
                    ch == '"' -> return sb.toString()
                    ch == '\\' -> {
                        if (pos >= text.length) throw IllegalArgumentException("转义未结束")
                        when (val esc = text[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append(0x0C.toChar())
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) throw IllegalArgumentException("\\u 转义不完整")
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("非法 \\u 转义: $hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("非法转义 \\$esc")
                        }
                    }
                    ch.code < 0x20 -> throw IllegalArgumentException("字符串含未转义控制字符")
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("字符串未闭合")
        }

        private fun parseNumber(): Double {
            val start = pos
            if (text[pos] == '-') pos++
            if (pos >= text.length) throw IllegalArgumentException("数字不完整")
            if (text[pos] == '0') {
                pos++
            } else if (text[pos] in '1'..'9') {
                while (pos < text.length && text[pos] in '0'..'9') pos++
            } else {
                throw IllegalArgumentException("非法数字，位置 $pos")
            }
            if (text.getOrNull(pos) == '.') {
                pos++
                if (text.getOrNull(pos) !in '0'..'9') throw IllegalArgumentException("小数点后缺少数字")
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (text.getOrNull(pos) == 'e' || text.getOrNull(pos) == 'E') {
                pos++
                if (text.getOrNull(pos) == '+' || text.getOrNull(pos) == '-') pos++
                if (text.getOrNull(pos) !in '0'..'9') throw IllegalArgumentException("指数缺少数字")
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            return text.substring(start, pos).toDoubleOrNull()
                ?: throw IllegalArgumentException("非法数字 ${text.substring(start, pos)}")
        }
    }
}
