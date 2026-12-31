package com.myhome.focuscharge.content

/** 轻量语义版本比较：按点分数字段逐段比较，缺失段补 0，忽略 - / + 后缀。 */
object SemVer {
    fun compare(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val diff = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    fun isAtLeast(current: String, required: String): Boolean = compare(current, required) >= 0

    private fun parse(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { part -> part.toIntOrNull() ?: 0 }
}
