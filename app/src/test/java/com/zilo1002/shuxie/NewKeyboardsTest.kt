package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.KeyboardChoice
import com.zilo1002.shuxie.data.KeyboardMode
import com.zilo1002.shuxie.data.KeyboardSelect
import com.zilo1002.shuxie.engine.HandwritingData
import com.zilo1002.shuxie.engine.Shuangpin
import com.zilo1002.shuxie.engine.StrokeDict
import com.zilo1002.shuxie.engine.WubiDict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewKeyboardsTest {

    private val syllableSet = setOf(
        "zhong", "shuang", "pin", "xue", "wen", "jian", "wei", "an", "ai", "ang",
        "eng", "er", "ou", "ao", "a", "e", "o", "guo", "bo", "shui", "lv", "yu",
        "ju", "qu", "xu", "kuai", "huai", "jiang", "qiang", "xiang", "chuang",
        "chuai", "shuai", "wu", "lve", "jue", "chun", "lun", "jun", "xiong",
        "qiong", "song", "long", "hua", "gua", "jue"
    )

    @Test
    fun shuangpinConvertCommonCodes() {
        Shuangpin.syllables = syllableSet
        assertEquals("zhong", Shuangpin.convert("vs"))
        assertEquals("shuang", Shuangpin.convert("ul"))
        assertEquals("pin", Shuangpin.convert("pb"))
        assertEquals("xue", Shuangpin.convert("xt"))
        assertEquals("wen", Shuangpin.convert("wf"))
        assertEquals("jian", Shuangpin.convert("jm"))
        assertEquals("wei", Shuangpin.convert("ww"))
        assertEquals("guo", Shuangpin.convert("go"))
        assertEquals("bo", Shuangpin.convert("bo"))
        assertEquals("shui", Shuangpin.convert("uv"))
        assertEquals("lv", Shuangpin.convert("lv"))
        assertEquals("yu", Shuangpin.convert("yv"))
        assertEquals("kuai", Shuangpin.convert("kk"))
        assertEquals("jiang", Shuangpin.convert("jl"))
        assertEquals("chuang", Shuangpin.convert("il"))
        // 空声母两键补齐
        assertEquals("an", Shuangpin.convert("an"))
        assertEquals("ai", Shuangpin.convert("ai"))
        assertEquals("ang", Shuangpin.convert("ah"))
        assertEquals("eng", Shuangpin.convert("eg"))
        assertEquals("er", Shuangpin.convert("er"))
        assertEquals("ao", Shuangpin.convert("ao"))
        assertEquals("a", Shuangpin.convert("aa"))
        // 多音节连打 + 尾单键按声母
        assertEquals("zhongwen", Shuangpin.convert("vswf"))
        assertEquals("zh", Shuangpin.convert("v"))
    }

    @Test
    fun shuangpinEncodeRoundTrip() {
        Shuangpin.syllables = syllableSet
        assertEquals("vs", Shuangpin.encodeSyllable("zhong"))
        assertEquals("ul", Shuangpin.encodeSyllable("shuang"))
        assertEquals("xt", Shuangpin.encodeSyllable("xue"))
        assertEquals("yv", Shuangpin.encodeSyllable("yu"))
        assertEquals("lv", Shuangpin.encodeSyllable("lv"))
        assertEquals("go", Shuangpin.encodeSyllable("guo"))
        assertEquals("ah", Shuangpin.encodeSyllable("ang"))
        for (s in syllableSet) {
            assertEquals("roundtrip $s", s, Shuangpin.convert(Shuangpin.encode(s)))
        }
    }

    @Test
    fun shuangpinLuoAndZeroSyllables() {
        // luo 旧解码被 lo 截胡（罗/洛/落/lo 型音节打不出），改声母定韵母优先
        Shuangpin.syllables = syllableSet + setOf(
            "lo", "luo", "tuo", "duo", "suo", "huo", "ruo", "zuo", "cuo",
            "shuo", "zhuo", "chuo", "m", "n", "hm", "hng"
        )
        assertEquals("luo", Shuangpin.convert("lo"))
        assertEquals("tuo", Shuangpin.convert("to"))
        assertEquals("shuo", Shuangpin.convert("uo"))
        assertEquals("huo", Shuangpin.convert("ho"))
        assertEquals("bo", Shuangpin.convert("bo"))
        // 空声母单字/特殊音节两键补齐（mm/nn/hm/hn 在小鹤里不表 mian/niao/hian/hiao）
        assertEquals("m", Shuangpin.convert("mm"))
        assertEquals("n", Shuangpin.convert("nn"))
        assertEquals("hm", Shuangpin.convert("hm"))
        assertEquals("hng", Shuangpin.convert("hn"))
        for (s in listOf(
            "luo", "tuo", "duo", "suo", "huo", "ruo", "zuo", "cuo",
            "shuo", "zhuo", "chuo", "m", "n", "hm", "hng"
        )) {
            assertEquals("roundtrip $s", s, Shuangpin.convert(Shuangpin.encode(s)))
        }
    }

    @Test
    fun strokeQueryRanksExactFirst() {
        StrokeDict.bindForTest(
            listOf(
                StrokeDict.Entry("一", "1"),
                StrokeDict.Entry("二", "11"),
                StrokeDict.Entry("人", "34"),
                StrokeDict.Entry("大", "134"),
                StrokeDict.Entry("中", "2512"),
                StrokeDict.Entry("天", "1134")
            )
        )
        assertEquals("一", StrokeDict.query("1").first())
        assertEquals("人", StrokeDict.query("34").first())
        assertEquals("天", StrokeDict.query("1134").first())
        assertTrue(StrokeDict.query("2512").contains("中"))
        assertTrue(StrokeDict.query("").isEmpty())
        // 第一笔判错也应靠后但仍在候选里（模糊兜底）
        assertTrue(StrokeDict.query("24").contains("人"))
        // 通配键 0：任意一笔都能命中（30 -> 34 的人）
        assertTrue(StrokeDict.query("30").contains("人"))
        assertEquals("人", StrokeDict.query("30").first())
        assertTrue(StrokeDict.query("0").contains("一"))
    }

    @Test
    fun wubiCompletionFollowsTableOrder() {
        WubiDict.bind(
            listOf(
                WubiDict.Entry("ggll", "一"),
                WubiDict.Entry("gggg", "五"),
                WubiDict.Entry("g", "一")
            )
        )
        // 打到 gg（一的全码 ggll 中途）：补全按词表频率序，「一」在「五」前；
        // 旧逻辑按编码字母序会把五（gggg）排到一（ggll）前面。
        assertEquals("一", WubiDict.query("gg").first())
        // 极点/Rime 86 版标准码向量：的 rqy、中 khk
        WubiDict.bind(
            listOf(
                WubiDict.Entry("rqy", "的"),
                WubiDict.Entry("khk", "中"),
                WubiDict.Entry("khlg", "中国")
            )
        )
        assertEquals("的", WubiDict.query("rqy").first())
        assertEquals("中", WubiDict.query("khk").first())
        assertTrue(WubiDict.query("kh").contains("中国"))
    }

    @Test
    fun wubiQueryExactPrefixAndWildcard() {
        WubiDict.bind(
            listOf(
                WubiDict.Entry("r", "的"),
                WubiDict.Entry("rqy", "的"),
                WubiDict.Entry("hhg", "上"),
                WubiDict.Entry("hhgg", "上"),
                WubiDict.Entry("a", "工")
            )
        )
        assertEquals("的", WubiDict.query("r").first())
        assertTrue(WubiDict.query("hh").contains("上"))
        assertEquals("上", WubiDict.query("hhg").first())
        // z 万能键：单 z 匹配任意首码词（按权重序）
        assertTrue(WubiDict.query("z").contains("的"))
        assertTrue(WubiDict.query("").isEmpty())
    }

    @Test
    fun handwritingRecognizesSyntheticStrokes() {
        fun line(x0: Int, y0: Int, x1: Int, y1: Int): IntArray {
            val arr = IntArray(16)
            for (k in 0 until 8) {
                arr[k * 2] = x0 + (x1 - x0) * k / 7
                arr[k * 2 + 1] = y0 + (y1 - y0) * k / 7
            }
            return arr
        }
        HandwritingData.bindForTest(
            listOf(
                HandwritingData.Template("一", line(0, 128, 255, 128), 1),
                HandwritingData.Template("丨", line(128, 0, 128, 255), 1)
            )
        )
        val horiz = HandwritingData.recognizePoints(
            listOf(listOf(30f to 128f, 220f to 128f))
        )
        assertEquals("一", horiz.first())
        val vert = HandwritingData.recognizePoints(
            listOf(listOf(128f to 30f, 128f to 220f))
        )
        assertEquals("丨", vert.first())
    }

    @Test
    fun fiveKeyboardsResolveAndHighlight() {
        assertEquals(
            KeyboardMode.SHUANGPIN,
            KeyboardSelect.resolve(KeyboardChoice.SHUANGPIN, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            KeyboardMode.STROKE,
            KeyboardSelect.resolve(KeyboardChoice.STROKE, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            KeyboardMode.WUBI,
            KeyboardSelect.resolve(KeyboardChoice.WUBI, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            KeyboardMode.HANDWRITING_HALF,
            KeyboardSelect.resolve(KeyboardChoice.HANDWRITING_HALF, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            KeyboardMode.HANDWRITING_FULL,
            KeyboardSelect.resolve(KeyboardChoice.HANDWRITING_FULL, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            KeyboardChoice.WUBI,
            KeyboardSelect.currentChoice(
                com.zilo1002.shuxie.data.Lang.ZH, KeyboardMode.WUBI
            )
        )
        assertEquals(
            KeyboardChoice.HANDWRITING_FULL,
            KeyboardSelect.currentChoice(
                com.zilo1002.shuxie.data.Lang.ZH, KeyboardMode.HANDWRITING_FULL
            )
        )
        for (choice in KeyboardChoice.entries) {
            assertTrue("$choice 应已实现", choice.implemented)
        }
    }
}
