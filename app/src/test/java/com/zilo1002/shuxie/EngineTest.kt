package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.FuzzySettings
import com.zilo1002.shuxie.engine.Hangul
import com.zilo1002.shuxie.engine.Kana
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.WordSuggester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {

    private val syllables = setOf(
        "ni", "hao", "zhong", "guo", "shu", "ru", "fa", "peng", "you",
        "xie", "shou", "ji", "shui", "jiao", "zi", "zhi", "chi", "ci",
        "wo", "men", "shi", "ren", "min", "ri", "bao"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("nihao", "你好", 1000),
            LexEntry("ni", "你", 5000),
            LexEntry("hao", "好", 4000),
            LexEntry("zhongguo", "中国", 9000),
            LexEntry("zhong", "中", 6000),
            LexEntry("guo", "国", 3000),
            LexEntry("shurufa", "输入法", 800),
            LexEntry("pengyou", "朋友", 2000),
            LexEntry("xiexie", "谢谢", 1500),
            LexEntry("shouji", "手机", 2500),
            LexEntry("shuijiao", "睡觉", 1200),
            LexEntry("ziji", "自己", 1800),
            LexEntry("zhiji", "知己", 300),
            LexEntry("women", "我们", 7000),
            LexEntry("renminribao", "人民日报", 900),
            LexEntry("renmin", "人民", 1600),
            LexEntry("ribao", "日报", 700)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun segmentSplitsSyllables() {
        val seg = engine.segment("nihao")
        assertEquals(listOf("ni", "hao"), seg.syllables)
        assertEquals("", seg.partial)
    }

    @Test
    fun segmentKeepsPartialTail() {
        val seg = engine.segment("nih")
        assertEquals(listOf("ni"), seg.syllables)
        assertEquals("h", seg.partial)
    }

    @Test
    fun exactWordIsTopCandidate() {
        val cands = engine.candidates("nihao")
        assertTrue(cands.isNotEmpty())
        assertEquals("你好", cands[0].word)
    }

    @Test
    fun sentenceConcatenation() {
        val cands = engine.candidates("womenpengyou")
        assertTrue(cands.any { it.word == "我们朋友" && it.consumed == 12 })
    }

    @Test
    fun jianpinInitials() {
        val cands = engine.candidates("nh")
        assertTrue(cands.any { it.word == "你好" })
    }

    @Test
    fun fuzzyZhZ() {
        val fuzzy = FuzzySettings(zhZ = true)
        val cands = engine.candidates("ziji", fuzzy)
        assertTrue(cands.any { it.word == "知己" })
        // 不开模糊音时不应出现
        val plain = engine.candidates("ziji")
        assertTrue(plain.none { it.word == "知己" })
    }

    @Test
    fun typoSwapTolerance() {
        val cands = engine.candidates("niaho")
        assertTrue(cands.any { it.word == "你好" })
    }

    @Test
    fun t9Candidates() {
        // nihao = 64426
        val cands = engine.t9Candidates("64426")
        assertTrue(cands.any { it.word == "你好" })
    }

    @Test
    fun kanaBasic() {
        assertEquals("ありがとう", Kana.finalize("arigatou"))
        assertEquals("がっこう", Kana.finalize("gakkou"))
        assertEquals("かんじ", Kana.finalize("kanji"))
        assertEquals("しんぶん", Kana.finalize("shinbun"))
        assertEquals("にほん", Kana.finalize("nihon"))
        assertEquals("きょう", Kana.finalize("kyou"))
    }

    @Test
    fun kanaPartialRest() {
        val r = Kana.convert("nih")
        assertEquals("に", r.kana)
        assertEquals("h", r.rest)
    }

    @Test
    fun kanaConversionCandidates() {
        val cands = Kana.candidates("かんじ")
        assertTrue(cands.contains("漢字"))
    }

    @Test
    fun hangulComposition() {
        var state = Hangul.State()
        var committed = ""
        // 한 = ㅎㅏㄴ (g k s), 국 = ㄱㅜㄱ (r n r)
        for (key in "gksrnr") {
            val jamo = Hangul.jamoForKey(key)!!
            val r = Hangul.input(state, jamo)
            committed += r.committed
            state = r.state
        }
        assertEquals("한", committed)
        assertEquals("국", state.display())
    }

    @Test
    fun hangulJongMovesToNextSyllable() {
        var state = Hangul.State()
        var committed = ""
        // 먹어: ㅁㅓㄱ + ㅇㅓ -> 머거? 实际 먹어 = 먹+어，终声 ㄱ 在元音前移位
        for (key in "ajrdj") { // ㅁㅓㄱㅇㅓ
            val r = Hangul.input(state, Hangul.jamoForKey(key)!!)
            committed += r.committed
            state = r.state
        }
        assertEquals("먹", committed)
        assertEquals("어", state.display())
    }

    @Test
    fun hangulBackspaceDecomposes() {
        var state = Hangul.State()
        for (key in "gks") {
            state = Hangul.input(state, Hangul.jamoForKey(key)!!).state
        }
        assertEquals("한", state.display())
        state = Hangul.backspace(state)!!
        assertEquals("하", state.display())
        state = Hangul.backspace(state)!!
        assertEquals("ㅎ", state.display())
    }

    @Test
    fun wordSuggesterPrefix() {
        val suggester = WordSuggester.of(
            listOf("hello" to 100L, "help" to 50L, "world" to 80L)
        )
        assertEquals(listOf("hello", "help"), suggester.suggest("hel"))
        assertTrue(suggester.suggest("xyz").isEmpty())
    }
}
