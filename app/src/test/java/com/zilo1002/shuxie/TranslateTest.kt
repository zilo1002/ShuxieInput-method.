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
    fun resolveSourceManualWinsAutoFallsBack() {
        // 手动锁定的源语言优先于检测
        assertEquals(
            Lang.EN,
            TranslateLogic.resolveSource("en", "こんにちは", Lang.ZH)
        )
        // 自动检测
        assertEquals(
            Lang.ZH,
            TranslateLogic.resolveSource("auto", "你好世界", Lang.EN)
        )
        // 判不出回退当前键盘语言
        assertEquals(
            Lang.KO,
            TranslateLogic.resolveSource("auto", "12345", Lang.KO)
        )
        assertEquals(
            Lang.JA,
            TranslateLogic.resolveSource(null, "", Lang.JA)
        )
        // 非法代码当自动
        assertEquals(
            Lang.ZH,
            TranslateLogic.resolveSource("fr", "你好", Lang.EN)
        )
    }

    @Test
    fun suggestedTargetAndCycles() {
        assertEquals(Lang.EN, TranslateLogic.suggestedTarget(Lang.ZH))
        assertEquals(Lang.ZH, TranslateLogic.suggestedTarget(Lang.EN))
        assertEquals(Lang.ZH, TranslateLogic.suggestedTarget(Lang.DE))
        assertEquals(Lang.ZH, TranslateLogic.suggestedTarget(Lang.JA))
        assertEquals(Lang.ZH, TranslateLogic.suggestedTarget(Lang.KO))

        // 源语言循环：自动→中→英→德→日→韩→自动
        assertEquals("zh", TranslateLogic.cycleSource("auto"))
        assertEquals("en", TranslateLogic.cycleSource("zh"))
        assertEquals("de", TranslateLogic.cycleSource("en"))
        assertEquals("ja", TranslateLogic.cycleSource("de"))
        assertEquals("ko", TranslateLogic.cycleSource("ja"))
        assertEquals("auto", TranslateLogic.cycleSource("ko"))
        assertEquals("zh", TranslateLogic.cycleSource("fr"))
        assertEquals("zh", TranslateLogic.cycleSource(null))

        // 目标语言循环五种并回绕
        assertEquals("en", TranslateLogic.cycleTarget("zh", Lang.EN))
        assertEquals("zh", TranslateLogic.cycleTarget("ko", Lang.EN))
        assertEquals("de", TranslateLogic.cycleTarget("", Lang.EN))
        assertEquals("en", TranslateLogic.cycleTarget("xx", Lang.ZH))
    }

    @Test
    fun sanitize() {
        assertEquals("auto", TranslateLogic.sanitizeSource(null))
        assertEquals("auto", TranslateLogic.sanitizeSource(""))
        assertEquals("auto", TranslateLogic.sanitizeSource("fr"))
        assertEquals("de", TranslateLogic.sanitizeSource("de"))
        assertEquals("en", TranslateLogic.sanitizeTarget(null, Lang.EN))
        assertEquals("ja", TranslateLogic.sanitizeTarget("ja", Lang.EN))
        assertEquals("中文", TranslateLogic.langLabel(Lang.ZH))
        assertEquals("Deutsch", TranslateLogic.langLabel(Lang.DE))
        assertEquals("自动", TranslateLogic.sourceLabel("auto"))
    }

    @Test
    fun swapResolvesAutoAndKeepsPair() {
        // 源=自动（中文文本）→ 实际语言 ZH，与目标 EN 互换为 EN←ZH
        assertEquals(
            "en" to "zh",
            TranslateLogic.swap("auto", "en", "你好世界", Lang.ZH)
        )
        // 已锁定的直接互换
        assertEquals(
            "en" to "de",
            TranslateLogic.swap("de", "en", "hallo welt", Lang.ZH)
        )
        assertEquals(
            "zh" to "en",
            TranslateLogic.swap("en", "zh", "hello world", Lang.EN)
        )
        // 互换后源语言（新值）应等于互换前的目标语言：再互换一次回到原对
        val once = TranslateLogic.swap("auto", "en", "你好世界", Lang.ZH)
        val twice = TranslateLogic.swap(once.first, once.second, "你好世界", Lang.ZH)
        assertEquals("zh" to "en", twice)
        // 目标未选（空）按建议：当前中文键盘建议英文
        assertEquals(
            "en" to "zh",
            TranslateLogic.swap("zh", "", "你好", Lang.ZH)
        )
    }

    @Test
    fun requiredPairsSupportedAndSameLangBlocked() {
        val required = listOf(
            Lang.ZH to Lang.EN, Lang.EN to Lang.ZH,
            Lang.EN to Lang.DE, Lang.DE to Lang.EN,
            Lang.EN to Lang.JA, Lang.JA to Lang.EN,
            Lang.EN to Lang.KO, Lang.KO to Lang.EN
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
    fun takeSourceOrder() {
        // 当前组字优先
        assertEquals("你好", TranslateLogic.takeSource("你好", "选中文字"))
        // 组字为空才取选区
        assertEquals("选中文字", TranslateLogic.takeSource("", "选中文字"))
        assertEquals("选中文字", TranslateLogic.takeSource(null, "选中文字"))
        assertEquals("选中文字", TranslateLogic.takeSource("   ", "选中文字"))
        // 都没有
        assertEquals("", TranslateLogic.takeSource("", ""))
        assertEquals("", TranslateLogic.takeSource(null, null))
        assertEquals("", TranslateLogic.takeSource("", null))
    }

    @Test
    fun planInsertWholeAndTail() {
        // 整段消耗：剩余清空、锁定全清、隔断全清
        val whole = TranslateLogic.planInsert(
            "qingxie", 7, listOf("qing", "xie"), setOf(4)
        )
        assertEquals("", whole.remaining)
        assertEquals(emptyList<String>(), whole.locked)
        assertEquals(emptySet<Int>(), whole.separators)

        // 消耗落在锁定边界：边界后的锁定与尾巴保留，隔断平移
        val tail = TranslateLogic.planInsert(
            "langtaojin", 4, listOf("lang", "tao", "jin"), setOf(4, 7)
        )
        assertEquals("taojin", tail.remaining)
        assertEquals(listOf("tao", "jin"), tail.locked)
        assertEquals(setOf(3), tail.separators)

        // 消耗切进锁定音节中间：锁定整体解除，尾巴原样保留
        val mid = TranslateLogic.planInsert(
            "langtaojin", 2, listOf("lang", "tao"), emptySet()
        )
        assertEquals("ngtaojin", mid.remaining)
        assertEquals(emptyList<String>(), mid.locked)

        // 消耗计数钳制：超过组字长度按全段、负数按 0
        assertEquals("", TranslateLogic.planInsert("nihao", 99, emptyList(), emptySet()).remaining)
        assertEquals("nihao", TranslateLogic.planInsert("nihao", -1, emptyList(), emptySet()).remaining)

        // 源文来自选区（无组字消耗）：原组字不动
        val fromSelection = TranslateLogic.planInsert("nihao", 0, emptyList(), emptySet())
        assertEquals("nihao", fromSelection.remaining)
    }

    @Test
    fun pinnedHeights() {
        for (scale in listOf(0.8f, 1.0f, 1.15f, 1.3f)) {
            val nine = KeyboardGeometry.nineTotalDp(scale)
            // 无面板普通键盘（符号页开/关都不变、非手写）恒为九键总高
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("NONE", false, false, scale)!!, 0.001f)
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("NONE", true, false, scale)!!, 0.001f)
            // 快捷翻译面板恒为九键总高（面板任何状态都走这一口径）
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("TRANSLATE", false, false, scale)!!, 0.001f)
            assertEquals(nine, KeyboardGeometry.translatePanelHeightDp(scale), 0.001f)
            // 符号面板恒为九键总高
            assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("SYMBOLS", false, false, scale)!!, 0.001f)
            // 手写不锁定
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("NONE", false, true, scale))
            // 其它面板不锁定
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("TOOLBOX", false, false, scale))
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("LANG", false, false, scale))
            assertNull(KeyboardGeometry.pinnedAreaHeightDp("VOICE", false, false, scale))
        }
        // scale=1 时就是四行键高加行距：52*4 + 5*4 = 228
        assertEquals(228f, KeyboardGeometry.nineTotalDp(1.0f), 0.001f)
    }
}
