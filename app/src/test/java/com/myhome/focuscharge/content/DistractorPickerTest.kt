package com.myhome.focuscharge.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** P5：干扰卡优先级（同包 → 同类目 → icon_lib）、去重、排除目标文本与池不足降级。 */
class DistractorPickerTest {

    private fun seq(id: String, vararg items: String): SequenceDef =
        SequenceDef(id = id, title = id, difficulty = 2, items = items.map { SequenceItem(it) })

    private fun pack(id: String, category: String, vararg seqs: SequenceDef): LoadedPack =
        LoadedPack(PackManifest(id, id, "1.0.0", 1, "static", category), seqs.toList())

    private val icons = IconLibrary(
        listOf(
            IconEntry("cat", "小猫", "animal/cat.png", "animal", "动物"),
            IconEntry("dog", "小狗", "animal/dog.png", "animal", "动物"),
        )
    )

    @Test
    fun `按同包再同类目再图标库顺序补足`() {
        val current = pack("pack_a", "chinese", seq("target", "A", "B", "C"), seq("other", "D", "E"))
        val sameCategory = pack("pack_b", "chinese", seq("b1", "F", "G"))
        val otherCategory = pack("pack_c", "english", seq("c1", "H", "I"))
        val packs = listOf(current, sameCategory, otherCategory)

        val four = DistractorPicker.pick(setOf("A", "B", "C"), current, packs, icons, count = 4, random = Random(1))
        assertEquals(setOf("D", "E", "F", "G"), four.map { it.text }.toSet())
        assertEquals(4, four.map { it.text }.toSet().size)

        val six = DistractorPicker.pick(setOf("A", "B", "C"), current, packs, icons, count = 6, random = Random(2))
        assertEquals(setOf("D", "E", "F", "G", "小猫", "小狗"), six.map { it.text }.toSet())
        val iconCandidate = six.first { it.text == "小猫" }
        assertEquals("icon_lib/animal/cat.png", iconCandidate.imagePath)

        val eight = DistractorPicker.pick(setOf("A", "B", "C"), current, packs, icons, count = 8, random = Random(3))
        assertEquals(6, eight.size)
        assertTrue(eight.none { it.text == "H" || it.text == "I" })
    }

    @Test
    fun `剔除目标文本与重复文本`() {
        val current = pack(
            "pack_a", "chinese",
            seq("target", "A", "B", "C", "D"),
            seq("other", "D", "E", "E"),
        )
        val sameCategory = pack("pack_b", "chinese", seq("b1", "D", "F"))
        val picked = DistractorPicker.pick(
            setOf("A", "B", "C", "D"),
            current,
            listOf(current, sameCategory),
            IconLibrary.EMPTY,
            count = 5,
            random = Random(5),
        )
        assertEquals(listOf("E", "F").toSet(), picked.map { it.text }.toSet())
        assertEquals(2, picked.size)
    }

    @Test
    fun `池不足时返回全部可用不重复项`() {
        val current = pack("pack_a", "chinese", seq("target", "A", "B", "C"), seq("other", "D"))
        val picked = DistractorPicker.pick(
            setOf("A", "B", "C"),
            current,
            listOf(current),
            IconLibrary.EMPTY,
            count = 8,
            random = Random(9),
        )
        assertEquals(listOf("D"), picked.map { it.text })
    }

    @Test
    fun `相同随机种子结果可复现`() {
        val current = pack(
            "pack_a", "chinese",
            seq("target", "A", "B", "C"),
            seq("other", "丁", "戊", "己", "庚", "辛"),
        )
        val a = DistractorPicker.pick(setOf("A", "B", "C"), current, listOf(current), icons, 4, Random(77))
        val b = DistractorPicker.pick(setOf("A", "B", "C"), current, listOf(current), icons, 4, Random(77))
        assertEquals(a.map { it.text }, b.map { it.text })
    }

    @Test
    fun `非正数数量返回空列表`() {
        val current = pack("pack_a", "chinese", seq("target", "A", "B", "C"), seq("other", "D"))
        assertTrue(DistractorPicker.pick(setOf("A"), current, listOf(current), icons, 0).isEmpty())
        assertTrue(DistractorPicker.pick(setOf("A"), current, listOf(current), icons, -3).isEmpty())
    }
}
