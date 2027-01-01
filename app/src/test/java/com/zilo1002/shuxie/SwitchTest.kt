package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.KeyboardMode
import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.data.LangSwitch
import com.zilo1002.shuxie.engine.Candidate
import com.zilo1002.shuxie.engine.ComposingCommit
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchTest {

    @Test
    fun toggleChineseEnglishOneTap() {
        // 默认上次外语是英文：中 <-> EN 一下互切
        assertEquals(Lang.EN, LangSwitch.toggleTarget(Lang.ZH, Lang.EN))
        assertEquals(Lang.ZH, LangSwitch.toggleTarget(Lang.EN, Lang.EN))
    }

    @Test
    fun toggleRemembersLastForeign() {
        // 选过德语后，点按在中/德之间互切，不再轮换到日/韩
        assertEquals(Lang.DE, LangSwitch.toggleTarget(Lang.ZH, Lang.DE))
        assertEquals(Lang.ZH, LangSwitch.toggleTarget(Lang.DE, Lang.DE))
        assertEquals(Lang.ZH, LangSwitch.toggleTarget(Lang.JA, Lang.DE))
        assertEquals(Lang.ZH, LangSwitch.toggleTarget(Lang.KO, Lang.JA))
        assertEquals(Lang.JA, LangSwitch.toggleTarget(Lang.ZH, Lang.JA))
    }

    @Test
    fun lastForeignAfterSelect() {
        assertEquals(Lang.DE, LangSwitch.lastForeignAfterSelect(Lang.DE, Lang.EN))
        assertEquals(Lang.KO, LangSwitch.lastForeignAfterSelect(Lang.KO, Lang.DE))
        // 切回中文不忘上次外语
        assertEquals(Lang.DE, LangSwitch.lastForeignAfterSelect(Lang.ZH, Lang.DE))
        // 存坏的值回退英文
        assertEquals(Lang.EN, LangSwitch.lastForeignAfterSelect(Lang.ZH, Lang.ZH))
        assertEquals(Lang.EN, LangSwitch.toggleTarget(Lang.ZH, null))
        assertEquals(Lang.EN, LangSwitch.toggleTarget(Lang.ZH, Lang.ZH))
    }

    @Test
    fun toggleLabelShowsDestination() {
        assertEquals("中/EN", LangSwitch.toggleLabel(Lang.ZH, Lang.EN))
        assertEquals("中/DE", LangSwitch.toggleLabel(Lang.ZH, Lang.DE))
        assertEquals("DE/中", LangSwitch.toggleLabel(Lang.DE, Lang.DE))
        assertEquals("한/中", LangSwitch.toggleLabel(Lang.KO, Lang.KO))
    }

    @Test
    fun panelOptionsCoverAllLanguagesAndModes() {
        assertEquals(
            listOf(Lang.ZH, Lang.EN, Lang.DE, Lang.JA, Lang.KO),
            LangSwitch.panelLanguages
        )
        assertEquals(
            listOf(
                KeyboardMode.NINE, KeyboardMode.FULL, KeyboardMode.SHUANGPIN,
                KeyboardMode.STROKE, KeyboardMode.WUBI
            ),
            LangSwitch.panelModes
        )
    }

    @Test
    fun composingCommitOnSwitch() {
        val cands = listOf(
            Candidate("你好", 5, 10.0, "nihao"),
            Candidate("你", 2, 5.0, "ni")
        )
        // 全键/九键组字中切换：上屏首选汉字，不丢字
        assertEquals("你好", ComposingCommit.chinese("nihao", cands, nineKey = false))
        assertEquals("你好", ComposingCommit.chinese("64426", cands, nineKey = true))
        // 无候选：全键原样上屏拼音，九键不上屏数字串
        assertEquals("xyz", ComposingCommit.chinese("xyz", emptyList(), nineKey = false))
        assertEquals("", ComposingCommit.chinese("999", emptyList(), nineKey = true))
        // 只有部分消耗的候选时不拿它凑数
        val partial = listOf(Candidate("你", 2, 5.0, "ni"))
        assertEquals("nihao", ComposingCommit.chinese("nihao", partial, nineKey = false))
        assertEquals("", ComposingCommit.chinese("64426", partial, nineKey = true))
        assertEquals("", ComposingCommit.chinese("", cands, nineKey = false))
    }

    @Test
    fun sentenceTopIsRealSentenceNotSingleCharSoup() {
        // 回归 0.1.1.1 选词问题：高频单字拼凑曾压过整句
        val syllables = setOf(
            "wo", "xiang", "xi", "a", "en", "qu", "chi", "fan", "ta", "fa",
            "zhong", "guo", "ni", "hao"
        )
        val lexicon = Lexicon.of(
            listOf(
                LexEntry("wo", "我", 200000),
                LexEntry("xiang", "向", 76000),
                LexEntry("xiang", "想", 62000),
                LexEntry("woxiang", "我想", 30000),
                LexEntry("xi", "西", 30000),
                LexEntry("a", "啊", 22000),
                LexEntry("en", "嗯", 20000),
                LexEntry("qu", "去", 90000),
                LexEntry("chi", "她", 47000),
                LexEntry("chi", "吃", 37000),
                LexEntry("fan", "反", 20000),
                LexEntry("fan", "饭", 15000),
                LexEntry("chifan", "吃饭", 20000),
                LexEntry("zhong", "中", 243000),
                LexEntry("guo", "过", 98000),
                LexEntry("guo", "国", 30000),
                LexEntry("zhongguo", "中国", 129000),
                LexEntry("ni", "你", 150000),
                LexEntry("hao", "好", 80000),
                LexEntry("nihao", "你好", 725)
            ),
            syllables
        )
        val engine = PinyinEngine(lexicon)
        assertEquals("我想去吃饭", engine.candidates("woxiangquchifan")[0].word)
        // 精确整词仍压过切分
        assertEquals("中国", engine.candidates("zhongguo")[0].word)
        assertEquals("你好", engine.candidates("nihao")[0].word)
        // 九键整句同样不拼凑；九键/全键切换后候选都正常
        assertEquals("我想去吃饭", engine.t9Candidates("969426478244326")[0].word)
        assertTrue(engine.t9Candidates("64426").any { it.word == "你好" })
        assertTrue(engine.candidates("nihao").any { it.word == "你好" })
    }
}
