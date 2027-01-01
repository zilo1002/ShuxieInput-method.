package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.PairSymbols
import com.zilo1002.shuxie.ime.Symbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairSymbolsTest {

    @Test
    fun openersInsertPair() {
        for (opener in listOf(
            '（', '［', '｛', '(', '[', '{', '「', '『', '〈', '《',
            '〖', '〔', '【', '“', '‘', '«', '‹', '<'
        )) {
            assertEquals(
                "$opener 应补右半边",
                PairSymbols.Decision.INSERT_PAIR,
                PairSymbols.decide(opener, null, null)
            )
            assertTrue("$opener 应有配对右半边", PairSymbols.pairFor(opener) != null)
        }
    }

    @Test
    fun closersSkipOnlyWhenMatchingAhead() {
        assertEquals(
            PairSymbols.Decision.SKIP_OVER,
            PairSymbols.decide('）', '（', '）')
        )
        assertEquals(
            PairSymbols.Decision.INSERT_RAW,
            PairSymbols.decide('）', null, 'x')
        )
        assertEquals(
            PairSymbols.Decision.INSERT_RAW,
            PairSymbols.decide('x', null, null)
        )
        assertEquals(
            PairSymbols.Decision.INSERT_RAW,
            PairSymbols.decide('。', null, null)
        )
    }

    @Test
    fun asciiQuoteRespectsWordContext() {
        // 空位引号成对；don 后面的撇号是缩写不补对
        assertEquals(
            PairSymbols.Decision.INSERT_PAIR,
            PairSymbols.decide('"', null, null)
        )
        assertEquals(
            PairSymbols.Decision.INSERT_RAW,
            PairSymbols.decide('\'', 'n', null)
        )
        assertEquals(
            PairSymbols.Decision.INSERT_RAW,
            PairSymbols.decide('\'', null, 't')
        )
        // 对子已补在后面时再打引号只跳过
        assertEquals(
            PairSymbols.Decision.SKIP_OVER,
            PairSymbols.decide('"', '"', '"')
        )
    }

    @Test
    fun emptyPairBackspace() {
        assertTrue(PairSymbols.isEmptyPair('（', '）'))
        assertTrue(PairSymbols.isEmptyPair('《', '》'))
        assertTrue(PairSymbols.isEmptyPair('"', '"'))
        assertFalse(PairSymbols.isEmptyPair('（', 'x'))
        assertFalse(PairSymbols.isEmptyPair(null, '）'))
        assertFalse(PairSymbols.isEmptyPair('（', null))
    }

    @Test
    fun coversSymbolPanelPairs() {
        // 符号面板里现有的成对符号都应被自动补全覆盖
        val panel = Symbols.PANEL_ALL.toSet()
        for (opener in listOf(
            '（', '【', '《', '「', '『', '〈', '〖', '〔', '“', '‘',
            '(', '[', '{', '<'
        )) {
            assertTrue("面板应含左半边 $opener", opener in panel)
            assertTrue(
                "面板配对应覆盖 $opener",
                PairSymbols.pairFor(opener) != null
            )
        }
        for (closer in listOf(
            '）', '】', '》', '」', '』', '〉', '〗', '〕', '”', '’',
            ')', ']', '}', '>'
        )) {
            assertTrue("面板应含右半边 $closer", closer in panel)
        }
    }
}
