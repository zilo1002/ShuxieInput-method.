package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.ComposingEdit
import com.zilo1002.shuxie.engine.FullSlideOptions
import com.zilo1002.shuxie.engine.T9LongPress
import com.zilo1002.shuxie.ime.SkinBgStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 0.1.2.6 回归：九键/全键长按单键滑选（选字母只进当前段、选数字直接上屏、
 * 长句尾巴不破坏）+ 皮肤视频背景截取区间（钳制、最长 30 秒、拒绝越界）。
 */
class SlideSkinTest {

    @Test
    fun nineOptionsOrderMatchesReferenceVideo() {
        // 参考视频：长按 2 键是 A B C 2 a b c（数字居中），3 键同理
        assertEquals(
            listOf("A", "B", "C", "2", "a", "b", "c"),
            T9LongPress.options('2', "ABC")
        )
        assertEquals(
            listOf("P", "Q", "R", "S", "7", "p", "q", "r", "s"),
            T9LongPress.options('7', "PQRS")
        )
        assertTrue(T9LongPress.isDigitPick("2", '2'))
        assertTrue(!T9LongPress.isDigitPick("A", '2'))
        assertTrue(!T9LongPress.isDigitPick("3", '2'))
    }

    @Test
    fun letterMapsBackToItsPhoneDigit() {
        assertEquals('2', T9LongPress.digitForLetter('A'))
        assertEquals('2', T9LongPress.digitForLetter('c'))
        assertEquals('7', T9LongPress.digitForLetter('s'))
        assertEquals('9', T9LongPress.digitForLetter('Z'))
        assertNull(T9LongPress.digitForLetter('1'))
        assertNull(T9LongPress.digitForLetter('@'))
        assertEquals('6', T9LongPress.letterDigit("m"))
        assertNull(T9LongPress.letterDigit("2"))
        assertNull(T9LongPress.letterDigit("ab"))
    }

    @Test
    fun letterAppendKeepsTailAndLaterSegments() {
        // 长串 74649（qing + 半截），点第一段滑选字母追加一字：尾巴数字原样保留在后
        val composing = "74649"
        val seg = ComposingEdit.Segment(0, 4, "qing")
        val (next, newSeg) = T9LongPress.applyLetterDigit(composing, seg, false, '6')
        assertEquals("746469", next)
        assertEquals(0, newSeg.start)
        assertEquals(5, newSeg.end)
        // 首次替换：整段换成这一字，后段不动
        val (next2, newSeg2) = T9LongPress.applyLetterDigit(composing, seg, true, '6')
        assertEquals("69", next2)
        assertEquals(0, newSeg2.start)
        assertEquals(1, newSeg2.end)
        // 改中间段：前面数字串不动
        val mid = ComposingEdit.Segment(4, 5, "m")
        val (next3, _) = T9LongPress.applyLetterDigit(composing, mid, false, '6')
        assertEquals("746496", next3)
    }

    @Test
    fun fullOptionsFollowKeyCornerLabels() {
        assertEquals(listOf("Q", "1", "q"), FullSlideOptions.options('q', english = true))
        assertEquals(listOf("P", "0", "p"), FullSlideOptions.options('p', english = true))
        assertEquals(listOf("H", "'", "h"), FullSlideOptions.options('h', english = true))
        assertEquals(listOf("S", "@", "s"), FullSlideOptions.options('s', english = true))
        // 中文全拼主行不给符号角标（避免打断组字）
        assertEquals(listOf("S", "s"), FullSlideOptions.options('s', english = false))
        // 德语变音在数字角标之后、小写之前
        assertEquals(
            listOf("A", "ä", "à", "a"),
            FullSlideOptions.options('a', english = true, accents = listOf("ä", "à"))
        )
    }

    @Test
    fun videoTrimRangeClampsAndCapsAtThirtySeconds() {
        assertEquals(10 to 15, SkinBgStore.normalizeRange(100, 10, 15))
        assertEquals(0 to 10, SkinBgStore.normalizeRange(100, -5, 10))
        assertEquals(95 to 100, SkinBgStore.normalizeRange(100, 95, 1000))
        assertEquals(0 to 30, SkinBgStore.normalizeRange(100, 0, 30))
        try {
            SkinBgStore.normalizeRange(100, 10, 50)
            fail("超过 30 秒片段应拒绝，不得静默截断冒充保存")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("30") == true)
        }
        try {
            SkinBgStore.normalizeRange(0, 0, 1)
            fail("读不到时长应拒绝")
        } catch (e: IllegalArgumentException) {
            // 预期
        }
    }
}
