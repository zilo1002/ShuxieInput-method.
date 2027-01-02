package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.KeyboardGeometry
import com.zilo1002.shuxie.ime.KbPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 数字页切符号栏回归（0.1.3.0 真机反馈）：旧代码页面判断数字页优先、
 * 数字页「符」键不清 numericPage，点「符」永远停在数字页。
 * 本组测试锁死三页互切、来路返回、六布局共用入口与高度不变。
 */
class KbPagesTest {

    private fun page(state: KbPages.State, numericMode: Boolean = false) =
        KbPages.resolve(numericMode, state)

    @Test
    fun resolveDefaultsToLetters() {
        assertEquals(KbPages.Page.LETTERS, page(KbPages.State()))
        assertEquals(KbPages.Page.NUMERIC, page(KbPages.State(numericPage = true)))
        assertEquals(KbPages.Page.SYMBOLS, page(KbPages.State(symbolsPage = true)))
        // 宿主数字框强制数字页（无手动标志也成立）
        assertEquals(KbPages.Page.NUMERIC, page(KbPages.State(), numericMode = true))
    }

    @Test
    fun symbolsWinOverNumeric() {
        // 关键修复：两标志同时为真时符号页优先，否则数字页「符」切不过去
        assertEquals(
            KbPages.Page.SYMBOLS,
            page(KbPages.State(numericPage = true, symbolsPage = true))
        )
        assertEquals(
            KbPages.Page.SYMBOLS,
            page(KbPages.State(symbolsPage = true), numericMode = true)
        )
    }

    @Test
    fun numericToSymbolsAndBackToNumeric() {
        // 用户报障路径：字母页 → 数字页 →「符」→ 符号页 → 返回 → 数字页
        var s = KbPages.showNumeric(KbPages.State())
        assertEquals(KbPages.Page.NUMERIC, page(s))
        s = KbPages.showSymbols(s)
        assertEquals(KbPages.Page.SYMBOLS, page(s))
        // 来路保留：返回回数字页，不是字母页
        assertTrue(s.numericPage)
        s = KbPages.backFromSymbols(s)
        assertEquals(KbPages.Page.NUMERIC, page(s))
        s = KbPages.backFromNumeric(s)
        assertEquals(KbPages.Page.LETTERS, page(s))
        assertEquals(KbPages.State(), s)
    }

    @Test
    fun lettersToSymbolsAndBackToLetters() {
        var s = KbPages.showSymbols(KbPages.State())
        assertEquals(KbPages.Page.SYMBOLS, page(s))
        s = KbPages.backFromSymbols(s)
        assertEquals(KbPages.Page.LETTERS, page(s))
    }

    @Test
    fun hostNumericModeSymbolsRoundTrip() {
        // 宿主数字输入框：强制数字页时「符」也能进符号页，返回回数字页
        var s = KbPages.showSymbols(KbPages.State())
        assertEquals(KbPages.Page.SYMBOLS, page(s, numericMode = true))
        s = KbPages.backFromSymbols(s)
        assertEquals(KbPages.Page.NUMERIC, page(s, numericMode = true))
    }

    @Test
    fun showNumericClearsStaleSymbols() {
        // 进数字页一律清符号标志：残留 symbolsPage 不能把人困在符号页
        val s = KbPages.showNumeric(KbPages.State(numericPage = true, symbolsPage = true))
        assertEquals(KbPages.State(numericPage = true), s)
        assertEquals(KbPages.Page.NUMERIC, page(s))
    }

    @Test
    fun backFromNumericClearsBoth() {
        assertEquals(
            KbPages.State(),
            KbPages.backFromNumeric(KbPages.State(numericPage = true, symbolsPage = true))
        )
        assertEquals(
            KbPages.State(),
            KbPages.reset()
        )
    }

    @Test
    fun everyLayoutEntrySharesNumericToSymbolsPath() {
        // 中文九键/全键、英文、德文、日文、韩文、笔画（双拼/五笔走全键底行）
        // 进入数字页后共用同一 buildNumericKeys 的「符」键与同一组纯逻辑，
        // 逐布局名义复走一遍全链：字母 → 数字 → 符号 → 返回数字 → 返回字母。
        val layouts = listOf("九键", "全键", "英文", "德文", "日文", "韩文", "笔画", "双拼", "五笔")
        for (name in layouts) {
            var s = KbPages.State()
            s = KbPages.showNumeric(s)
            assertEquals("$name 应在数字页", KbPages.Page.NUMERIC, page(s))
            s = KbPages.showSymbols(s)
            assertEquals("$name 点符应切符号页", KbPages.Page.SYMBOLS, page(s))
            s = KbPages.backFromSymbols(s)
            assertEquals("$name 返回应回数字页", KbPages.Page.NUMERIC, page(s))
            s = KbPages.backFromNumeric(s)
            assertEquals("$name 再返回应回字母页", KbPages.Page.LETTERS, page(s))
        }
    }

    @Test
    fun pinnedHeightUnchangedAcrossPagesAndScales() {
        // 三页互切在各高度缩放下键盘区总高恒为九键总高（0.1.2.9 锁定口径不回退）
        val states = listOf(
            KbPages.State(),
            KbPages.showNumeric(KbPages.State()),
            KbPages.showSymbols(KbPages.State(numericPage = true)),
            KbPages.showSymbols(KbPages.State())
        )
        for (scale in listOf(0.8f, 1.0f, 1.15f, 1.3f)) {
            val expected = KeyboardGeometry.nineTotalDp(scale)
            for (s in states) {
                assertEquals(
                    expected,
                    KeyboardGeometry.pinnedAreaHeightDp("NONE", s.symbolsPage, false, scale)!!,
                    0.001f
                )
            }
            // 符号面板名下同高不变；快捷翻译细条模式走 NONE 同一口径
            // （旧 TRANSLATE 面板名已取消，不再走锁定分支）
            assertNull(
                KeyboardGeometry.pinnedAreaHeightDp("TRANSLATE", false, false, scale)
            )
            assertEquals(
                expected,
                KeyboardGeometry.pinnedAreaHeightDp("SYMBOLS", true, false, scale)!!,
                0.001f
            )
        }
    }
}
