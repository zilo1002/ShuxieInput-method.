package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.engine.ForeignSpell
import com.zilo1002.shuxie.engine.FullSlideOptions
import com.zilo1002.shuxie.engine.Kana
import com.zilo1002.shuxie.ime.FullKeyboardLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 德文/日文全键回归（0.1.3.0 真机反馈「德文，日文键盘全键不对」）：
 * 逐键核对行序、数字角标、变音滑选与日文罗马字路径，键位以本组断言为准。
 */
class FullKeyboardTest {

    @Test
    fun germanRowsAreQwertz() {
        val rows = FullKeyboardLayout.renderedLetterRows(Lang.DE)
        assertEquals(listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"), rows)
        assertEquals(listOf(10, 9, 7), rows.map { it.length })
        assertEquals(
            ('a'..'z').toSet(),
            rows.joinToString("").toCharArray().toSet()
        )
        assertEquals("qwertzuiop", FullKeyboardLayout.topRow(Lang.DE))
    }

    @Test
    fun japaneseRowsAreRomajiQwerty() {
        val rows = FullKeyboardLayout.renderedLetterRows(Lang.JA)
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), rows)
        assertEquals(listOf(10, 9, 7), rows.map { it.length })
        assertEquals(
            ('a'..'z').toSet(),
            rows.joinToString("").toCharArray().toSet()
        )
        // 日文罗马字全键与英文骨架同行序（无独立日文九键，九键只属中文）
        assertEquals(
            FullKeyboardLayout.renderedLetterRows(Lang.EN),
            FullKeyboardLayout.renderedLetterRows(Lang.JA)
        )
    }

    @Test
    fun germanDigitCornersFollowTopRowPosition() {
        val top = FullKeyboardLayout.topRow(Lang.DE)
        // 第一行从左到右 1-0：z 是第 6 位，必须带 6（旧代码写死 QWERTY 串
        // 导致 z 无角标、第三行 y 反被误配成 6）
        assertEquals("6", FullSlideOptions.secondary('z', english = true, topRow = top))
        assertEquals("7", FullSlideOptions.secondary('u', english = true, topRow = top))
        assertEquals("0", FullSlideOptions.secondary('p', english = true, topRow = top))
        assertEquals(null, FullSlideOptions.secondary('y', english = true, topRow = top))
        assertEquals(
            listOf("Z", "6", "z"),
            FullSlideOptions.options('z', english = true, topRow = top)
        )
        assertEquals(
            listOf("Y", "y"),
            FullSlideOptions.options('y', english = true, topRow = top)
        )
        // 英文回归：行序不变话，y=6、z 无数字
        assertEquals("6", FullSlideOptions.secondary('y', english = true))
        assertEquals(null, FullSlideOptions.secondary('z', english = true))
    }

    @Test
    fun germanAccentsViaSlideOptions() {
        // ä/ö/ü/ß 与 é 等变音字母走长按滑选（既定口径）：顺序 大写,变音,数字角标,小写
        assertEquals(
            listOf("A", "ä", "à", "á", "â", "a"),
            FullSlideOptions.options(
                'a', english = true, accents = listOf("ä", "à", "á", "â"),
                topRow = FullKeyboardLayout.topRow(Lang.DE)
            )
        )
        assertEquals(
            listOf("S", "ß", "@", "s"),
            FullSlideOptions.options(
                's', english = true, accents = listOf("ß"),
                topRow = FullKeyboardLayout.topRow(Lang.DE)
            )
        )
        assertEquals(
            listOf("U", "ü", "ù", "ú", "û", "7", "u"),
            FullSlideOptions.options(
                'u', english = true, accents = listOf("ü", "ù", "ú", "û"),
                topRow = FullKeyboardLayout.topRow(Lang.DE)
            )
        )
    }

    @Test
    fun japaneseSlideDigitsOnTopRowOnly() {
        // 日文罗马字：第一行长按出数字（与英文骨架一致），主行/第三行不套英文符号角标
        val top = FullKeyboardLayout.topRow(Lang.JA)
        assertEquals(
            listOf("Q", "1", "q"),
            FullSlideOptions.options('q', english = false, topRow = top)
        )
        assertEquals(
            listOf("S", "s"),
            FullSlideOptions.options('s', english = false, topRow = top)
        )
        assertEquals(
            listOf("Z", "z"),
            FullSlideOptions.options('z', english = false, topRow = top)
        )
    }

    @Test
    fun japaneseRomajiToKanaIncludingUppercase() {
        // shift 进组字的大写罗马字同样转假名（shift 只切档位、不改转换结果）
        assertEquals("こんにちは", Kana.convert("konnichiha").kana)
        assertEquals("こんにちは", Kana.convert("KONNICHIHA").kana)
        assertEquals("ありがとう", Kana.finalize("Arigatou"))
        // 促音与ん的既有口径不回退
        assertEquals("がっこう", Kana.finalize("gakkou"))
        assertEquals("こんばんは", Kana.finalize("konbanha"))
        // nn 连写：第二个 n 起音节时不吞声母（旧规则会把 konnichiha 转成「こんいちは」），
        // 词尾的 nn 仍整体读作一个ん
        assertEquals("へんな", Kana.finalize("henna"))
        assertEquals("おんなのこ", Kana.finalize("onnanoko"))
        assertEquals("かん", Kana.finalize("kann"))
        assertEquals("かんじ", Kana.finalize("kanji"))
    }

    @Test
    fun commaSpellToggleOnlyForeignLogic() {
        // 拼写模式纯逻辑：长按逗号切换、小字标开/关（服务层只在英文/德文
        // 底行逗号键挂长按，日文/中文/韩文逗号键不挂、句号键永不挂）
        assertEquals(false, ForeignSpell.toggle(true))
        assertEquals(true, ForeignSpell.toggle(false))
        assertEquals("拼写开", ForeignSpell.commaKeySub(true))
        assertEquals("拼写关", ForeignSpell.commaKeySub(false))
        assertTrue(ForeignSpell.shouldSuggest(spellOn = true, noSuggestions = false))
        assertFalse(ForeignSpell.shouldSuggest(spellOn = false, noSuggestions = false))
        assertTrue(ForeignSpell.directCommit(spellOn = false))
        assertFalse(ForeignSpell.directCommit(spellOn = true))
    }

    @Test
    fun germanUmlautsAreInActualLongPressCandidatePath() {
        val cases = listOf('a' to "ä", 'o' to "ö", 'u' to "ü", 's' to "ß")
        for ((base, accent) in cases) {
            val options = FullSlideOptions.options(
                base, english = true,
                accents = FullKeyboardLayout.longPressAccents(Lang.DE, base),
                topRow = FullKeyboardLayout.topRow(Lang.DE)
            )
            assertTrue("$base long-press must expose $accent", options.contains(accent))
            assertTrue("service commit path must recognize $accent",
                FullKeyboardLayout.isGermanAccent(Lang.DE, base, accent))
            assertFalse("non-German keyboard must not get German accent candidates",
                FullKeyboardLayout.longPressAccents(Lang.JA, base).contains(accent))
        }
    }

}
