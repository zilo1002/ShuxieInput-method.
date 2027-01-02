package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.ime.KeyboardGeometry
import com.zilo1002.shuxie.ime.TranslateLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateTest {

    @Test
    fun detectByScript() {
        assertEquals(Lang.ZH, TranslateLogic.detectSource("你好世界"))
        // 日文带汉字时假名优先，不误判中文
        assertEquals(Lang.JA, TranslateLogic.detectSource("こんにちは世界"))
        assertEquals(Lang.JA, TranslateLogic.detectSource("カタカナ"))
        assertEquals(Lang.KO, TranslateLogic.detectSource("안녕하세요"))
        assertEquals(Lang.KO, TranslateLogic.detectSource("ㅋㅋ"))
    }

    @Test
    fun detectLatinByDictionaries() {
        assertEquals(Lang.EN, TranslateLogic.detectSource("hello, thank you very much"))
        assertEquals(Lang.DE, TranslateLogic.detectSource("hallo, danke, das ist gut"))
        // 变音符号直接判德语
        assertEquals(Lang.DE, TranslateLogic.detectSource("schön"))
        assertEquals(Lang.DE, TranslateLogic.detectSource("Grüße"))
        // 没有常见词的拉丁串默认英文
        assertEquals(Lang.EN, TranslateLogic.detectSource("xyzq"))
    }

    @Test
    fun detectEmptyOrNoScript() {
        assertNull(TranslateLogic.detectSource(""))
        assertNull(TranslateLogic.detectSource("   "))
        assertNull(TranslateLogic.detectSource("12345"))
        assertNull(TranslateLogic.detectSource("!?.,"))
    }

    @Test
    fun pairLabelsAndPlaceholdersMatchVideo() {
        // 「选择语言」弹窗三项（视频原样）
        assertEquals("中英互译", TranslateLogic.pairLabel(Lang.EN))
        assertEquals("中日互译", TranslateLogic.pairLabel(Lang.JA))
        assertEquals("中韩互译", TranslateLogic.pairLabel(Lang.KO))
        assertEquals("德", TranslateLogic.shortName(Lang.DE))
        assertEquals("德→日", TranslateLogic.directionLabel(Lang.DE, Lang.JA))
        assertEquals("输入要翻译的德文", TranslateLogic.sourcePlaceholder(Lang.DE))
        // 细条语言对标签
        assertEquals("中⇄英", TranslateLogic.pairShort(Lang.EN))
        assertEquals("中⇄日", TranslateLogic.pairShort(Lang.JA))
        assertEquals("中⇄韩", TranslateLogic.pairShort(Lang.KO))
        // 源文框占位语（视频：英文、韩文两版可见，日文版同式）
        assertEquals("输入要翻译的中文或英文", TranslateLogic.placeholder(Lang.EN))
        assertEquals("输入要翻译的中文或日文", TranslateLogic.placeholder(Lang.JA))
        assertEquals("输入要翻译的中文或韩文", TranslateLogic.placeholder(Lang.KO))
        assertEquals(listOf(Lang.EN, Lang.DE, Lang.JA, Lang.KO), TranslateLogic.PAIR_OTHERS)
    }

    @Test
    fun sanitizePairDefaultsToEnglish() {
        assertEquals("en", TranslateLogic.sanitizePair(null))
        assertEquals("en", TranslateLogic.sanitizePair(""))
        assertEquals("de", TranslateLogic.sanitizePair("de"))
        assertEquals("en", TranslateLogic.sanitizePair("zh"))
        assertEquals("en", TranslateLogic.sanitizePair("auto"))
        assertEquals("ja", TranslateLogic.sanitizePair("ja"))
        assertEquals("ko", TranslateLogic.sanitizePair("ko"))
        assertEquals(Lang.DE, TranslateLogic.pairOther("de"))
        assertEquals(Lang.JA, TranslateLogic.pairOther("ja"))
        assertEquals(Lang.EN, TranslateLogic.pairOther("xx"))
    }

    @Test
    fun pairDirectionBothWaysInPair() {
        // 中文源文 → 中译外（视频三段演示全是这个方向）
        assertEquals(
            Lang.ZH to Lang.EN,
            TranslateLogic.pairDirection(Lang.EN, "你看快捷翻译是这样的", Lang.ZH)
        )
        assertEquals(
            Lang.ZH to Lang.JA,
            TranslateLogic.pairDirection(Lang.JA, "你看快捷翻译是这样的", Lang.ZH)
        )
        assertEquals(
            Lang.ZH to Lang.KO,
            TranslateLogic.pairDirection(Lang.KO, "你看快捷翻译是这样的", Lang.ZH)
        )
        // 对方语言源文 → 外译中
        assertEquals(
            Lang.EN to Lang.ZH,
            TranslateLogic.pairDirection(Lang.EN, "look at the quick translation", Lang.ZH)
        )
        assertEquals(
            Lang.JA to Lang.ZH,
            TranslateLogic.pairDirection(Lang.JA, "こんにちは世界", Lang.ZH)
        )
        assertEquals(
            Lang.KO to Lang.ZH,
            TranslateLogic.pairDirection(Lang.KO, "안녕하세요 세계", Lang.ZH)
        )
    }

    @Test
    fun pairDirectionFallbacks() {
        // 判不出（纯数字/符号）：当前键盘语言就是对方语言时按外译中，否则中译外
        assertEquals(
            Lang.EN to Lang.ZH,
            TranslateLogic.pairDirection(Lang.EN, "12345", Lang.EN)
        )
        assertEquals(
            Lang.ZH to Lang.EN,
            TranslateLogic.pairDirection(Lang.EN, "12345", Lang.ZH)
        )
        assertEquals(
            Lang.ZH to Lang.JA,
            TranslateLogic.pairDirection(Lang.JA, "", Lang.ZH)
        )
        // 对子之外的第三语言：含汉字按中译外、拉丁串按外译中（英德粗判不串语言对）
        assertEquals(
            Lang.KO to Lang.ZH,
            TranslateLogic.pairDirection(Lang.KO, "hello world today", Lang.ZH)
        )
    }

    @Test
    fun requiredPairsSupportedAndSameLangBlocked() {
        val required = listOf(
            Lang.ZH to Lang.EN, Lang.EN to Lang.ZH,
            Lang.ZH to Lang.JA, Lang.JA to Lang.ZH,
            Lang.ZH to Lang.KO, Lang.KO to Lang.ZH
        )
        for ((s, t) in required) {
            assertTrue(TranslateLogic.supportedPair(s, t))
            assertNull(TranslateLogic.problem(s, t, "测试 test"))
            assertTrue(TranslateLogic.mlKitCode(s) != TranslateLogic.mlKitCode(t))
        }
        for (l in Lang.entries) {
            assertEquals(
                TranslateLogic.Problem.SAME_LANG,
                TranslateLogic.problem(l, l, "abc")
            )
        }
    }

    @Test
    fun everySelectableLanguageCanBeSourceAndTarget() {
        for (source in Lang.entries) {
            for (target in Lang.entries) {
                if (source == target) continue
                val direction = TranslateLogic.selectedDirection(
                    source.code, target, "sample", Lang.ZH
                )
                assertEquals(source to target, direction)
                assertTrue(TranslateLogic.supportedPair(direction.first, direction.second))
                assertNull(TranslateLogic.problem(direction.first, direction.second, "sample"))
            }
        }
    }

    @Test
    fun automaticSourceUsesGermanJapaneseAndReversesWhenNeeded() {
        assertEquals(
            Lang.DE to Lang.JA,
            TranslateLogic.selectedDirection("auto", Lang.JA, "Grüße", Lang.DE)
        )
        assertEquals(
            Lang.JA to Lang.ZH,
            TranslateLogic.selectedDirection("auto", Lang.JA, "こんにちは", Lang.ZH)
        )
        assertEquals(
            Lang.ZH to Lang.JA,
            TranslateLogic.selectedDirection("auto", Lang.JA, "你好", Lang.ZH)
        )
    }

    @Test
    fun problemChecks() {
        assertEquals(
            TranslateLogic.Problem.EMPTY,
            TranslateLogic.problem(Lang.ZH, Lang.EN, "")
        )
        assertEquals(
            TranslateLogic.Problem.EMPTY,
            TranslateLogic.problem(Lang.ZH, Lang.EN, "   ")
        )
        assertEquals(
            TranslateLogic.Problem.TOO_LONG,
            TranslateLogic.problem(Lang.ZH, Lang.EN, "字".repeat(2001))
        )
        // 边界：恰好 2000 字可翻
        assertNull(TranslateLogic.problem(Lang.ZH, Lang.EN, "字".repeat(2000)))
    }

    @Test
    fun pinnedHeights() {
        for (scale in listOf(0.8f, 1.0f, 1.15f, 1.3f)) {
            val nine = KeyboardGeometry.nineTotalDp(scale)
            // 无面板普通键盘（符号页开/关都不变、非手写）恒为九键总高；
            // 快捷翻译细条模式走 NONE 普通键盘同一口径，键盘区不抬高
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("NONE", false, false, scale)!!, 0.001f)
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("NONE", true, false, scale)!!, 0.001f)
            // 符号面板恒为九键总高
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("SYMBOLS", false, false, scale)!!, 0.001f)
            // 手写不锁定
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("NONE", false, true, scale))
            // 其它面板不锁定；旧 TRANSLATE 面板名已取消（细条不是面板），同理不锁定
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("TOOLBOX", false, false, scale))
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("LANG", false, false, scale)!!, 0.001f)
            // 语音面板钉九键总高（0.1.3.5：面板严格留在键盘区内，不再撑出范围）
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("VOICE", false, false, scale)!!, 0.001f)
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("TRANSLATE", false, false, scale))
        }
        // scale=1 时就是四行键高加行距：52*4 + 5*4 = 228
        assertEquals(228f, KeyboardGeometry.nineTotalDp(1.0f), 0.001f)
    }
}
