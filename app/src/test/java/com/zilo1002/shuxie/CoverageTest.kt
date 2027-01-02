package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.EmojiData
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.ComposingEdit
import com.zilo1002.shuxie.ime.DropdownLogic
import com.zilo1002.shuxie.ime.VoiceLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.1.4：拼音覆盖补全（多音字词正确拼音、ü 写法、容错、简拼按字数切分）、
 * 候选数量充足（haizini 原例）、下拉栏/工具箱/关闭键盘入口、表情扩充。
 */
class CoverageTest {

    private val syllables = setOf(
        "hai", "zi", "ni", "ying", "mi", "hao", "nv", "lv", "nve", "lve",
        "xi", "an", "xian", "zhong", "guo", "chong", "qing", "liao", "jie",
        "yin", "yue", "er", "m", "n", "ng", "hm", "hng", "yo", "lo",
        "zhi", "chi", "shi", "ri", "a", "o", "e", "wu", "yu", "ya",
        "shen", "xin", "xing", "hang", "bu", "yin", "zou", "ye"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("haizi", "孩子", 60000),
            LexEntry("hai", "还", 157058),
            LexEntry("hai", "海", 9676),
            LexEntry("haizi", "海子", 107),
            LexEntry("haiying", "海鹰", 108),
            LexEntry("gaihang", "该行", 3000),
            LexEntry("gaixing", "改型", 2000),
            LexEntry("haixing", "海兴", 1500),
            LexEntry("haihang", "海航", 2500),
            LexEntry("ni", "你", 234587),
            LexEntry("nihao", "你好", 725),
            LexEntry("mi", "米", 20000),
            LexEntry("nv", "女", 27951),
            LexEntry("lv", "绿", 3701),
            LexEntry("nve", "虐", 152),
            LexEntry("lve", "略", 4740),
            LexEntry("xian", "先", 25558),
            LexEntry("xian", "西安", 2576),
            LexEntry("xi", "西", 18324),
            LexEntry("an", "安", 8837),
            LexEntry("zhongguo", "中国", 129000),
            LexEntry("chongqing", "重庆", 3518),
            LexEntry("liaojie", "了解", 11774),
            LexEntry("yinyue", "音乐", 6216),
            LexEntry("er", "儿", 15411),
            LexEntry("m", "唔", 166),
            LexEntry("n", "嗯", 2213),
            LexEntry("ng", "嗯", 774),
            LexEntry("hm", "噷", 267),
            LexEntry("hng", "哼", 1089),
            LexEntry("yo", "哟", 1341),
            LexEntry("lo", "咯", 148),
            LexEntry("zhi", "知", 30000),
            LexEntry("chi", "吃", 37000),
            LexEntry("shi", "是", 150000),
            LexEntry("ri", "日", 20000),
            LexEntry("shenqingxin", "申请信", 30000),
            LexEntry("shenqing", "申请", 60000),
            LexEntry("xin", "信", 100000),
            LexEntry("xing", "行", 120000),
            LexEntry("hang", "行", 80000),
            LexEntry("buxing", "不行", 50000),
            LexEntry("yinhang", "银行", 60000),
            LexEntry("xingzou", "行走", 30000),
            LexEntry("hangye", "行业", 40000)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun haiziniCandidatesPlentifulAndRelevant() {
        val full = engine.candidates("haizini")
        assertTrue("全键候选应充足，实际 ${full.size}", full.size >= 6)
        assertEquals("孩子你", full.first().word)
        assertTrue(full.take(5).any { it.word == "孩子" })
        assertFalse("海鹰不得进全键前列", full.take(5).any { it.word == "海鹰" })

        val t9 = engine.t9Candidates("4249464")
        assertTrue("九键候选应充足，实际 ${t9.size}", t9.size >= 8)
        assertEquals("孩子你", t9.first().word)
        assertTrue(t9.take(6).any { it.word == "孩子" })
        assertFalse("海鹰不得进九键前列", t9.take(5).any { it.word == "海鹰" })
        assertTrue(
            t9.indexOfFirst { it.word == "海鹰" } >
                t9.indexOfFirst { it.word == "孩子" }
        )
    }

    @Test
    fun polyphoneWordsByCorrectPinyin() {
        assertEquals("重庆", engine.candidates("chongqing").first().word)
        assertEquals("了解", engine.candidates("liaojie").first().word)
        assertEquals("音乐", engine.candidates("yinyue").first().word)
        // 西安要在 xian 候选前列，不能被单字挤掉
        assertTrue(engine.candidates("xian").take(5).any { it.word == "西安" })
    }

    @Test
    fun umlautSpellings() {
        assertEquals("女", engine.candidates("nv").first().word)
        assertEquals("女", engine.candidates("nu").first().word)
        assertEquals("女", engine.candidates("nu:").first().word)
        assertEquals("绿", engine.candidates("lu").first().word)
        assertTrue(engine.candidates("nue").any { it.word == "虐" })
        assertTrue(engine.candidates("lue").any { it.word == "略" })
    }

    @Test
    fun specialSyllables() {
        for ((input, word) in listOf(
            "er" to "儿", "m" to "唔", "n" to "嗯", "ng" to "嗯",
            "hm" to "噷", "hng" to "哼", "yo" to "哟", "lo" to "咯",
            "zhi" to "知", "chi" to "吃", "shi" to "是", "ri" to "日"
        )) {
            assertTrue("$input 应出 $word", engine.candidates(input).any { it.word == word })
        }
    }

    @Test
    fun typoTolerance() {
        // 打错一位、漏一位、多一位、颠倒
        assertEquals("你好", engine.candidates("nihap").first().word)
        assertTrue(engine.candidates("niha").any { it.word == "你好" })
        assertTrue(engine.candidates("nihaoo").any { it.word == "你好" })
        assertTrue(engine.candidates("niaho").any { it.word == "你好" })
    }

    @Test
    fun initialsByCharCount() {
        // 西安 xian 按字数切 xi+an，简拼 xa 要能找到
        assertEquals("xa", lexicon.initialsOf("xian", 2))
        assertTrue(engine.candidates("xa").any { it.word == "西安" })
        assertTrue(engine.candidates("zg").any { it.word == "中国" })
    }

    @Test
    fun shenqingxinAndXing() {
        assertEquals("申请信", engine.candidates("shenqingxin").first().word)
        assertTrue(engine.t9Candidates("74367464946").take(5)
            .any { it.word == "申请信" })
        assertEquals("行", engine.candidates("xing").first().word)
        assertEquals("行", engine.candidates("hang").first().word)
        assertTrue(engine.t9Candidates("9464").take(5).any { it.word == "行" })
        assertTrue(engine.t9Candidates("4264").take(5).any { it.word == "行" })
        assertEquals("不行", engine.candidates("buxing").first().word)
        assertEquals("银行", engine.candidates("yinhang").first().word)
        assertEquals("行走", engine.candidates("xingzou").first().word)
        assertEquals("行业", engine.candidates("hangye").first().word)
    }

    @Test
    fun displaySyllablesMatchCandidate() {
        // 西安显示 xi'an、申请信 shen'qing'xin，切分与候选读音对应
        val xian = engine.candidates("xian").first { it.word == "西安" }
        assertEquals(listOf("xi", "an"), engine.displaySyllables("xian", xian))
        val sqx = engine.candidates("shenqingxin").first()
        assertEquals(
            listOf("shen", "qing", "xin"),
            engine.displaySyllables("shenqingxin", sqx)
        )
    }

    @Test
    fun composingEditSegment() {
        // 全键：haizini 点选 zi 段改成 ji -> haijini，不动其它段
        val segs = ComposingEdit.segments("haizini", listOf("hai", "zi", "ni"))
        assertEquals(3, segs.size)
        assertEquals("zi", segs[1].text)
        val (next, newSeg) = ComposingEdit.replace("haizini", segs[1], "ji")
        assertEquals("haijini", next)
        assertEquals("ji", newSeg.text)
        // 段内退格
        val (next2, seg2) = ComposingEdit.backspaceInSegment(next, newSeg)
        assertEquals("haijni", next2)
        assertEquals("j", seg2.text)
        // 九键：数字段同样替换
        val dsegs = ComposingEdit.segments("4249464", listOf("hai", "zi", "ni"))
        val (dnext, _) = ComposingEdit.replace("4249464", dsegs[1], "54")
        assertEquals("4245464", dnext)
        assertEquals(7, dnext.length)
    }

    @Test
    fun voiceLogic() {
        assertEquals("zh-CN", VoiceLogic.languageTag("ZH"))
        assertEquals("en-US", VoiceLogic.languageTag("EN"))
        assertEquals("de-DE", VoiceLogic.languageTag("DE"))
        assertEquals("ja-JP", VoiceLogic.languageTag("JA"))
        assertEquals("ko-KR", VoiceLogic.languageTag("KO"))
        assertTrue(VoiceLogic.errorMessage(9).contains("麦克风权限"))
        assertTrue(VoiceLogic.errorMessage(7).contains("再说一遍"))
        assertTrue(VoiceLogic.errorMessage(2).contains("网络"))
    }

    @Test
    fun dropdownBarStates() {
        // 无组字：工具栏 + 右上角关闭键盘，无展开按钮
        val idle = DropdownLogic.barState("NONE", false, false)
        assertTrue(idle.showToolbar)
        assertFalse(idle.showCandidateBar)
        assertTrue(idle.closeKeyboardVisible)
        assertTrue(idle.toolboxVisible)
        assertEquals(null, idle.expandLabel)

        // 组字中：候选栏（工具箱在最左）+ 展开图标 + 关闭键盘
        val composing = DropdownLogic.barState("NONE", true, true)
        assertTrue(composing.showCandidateBar)
        assertFalse(composing.showToolbar)
        assertTrue(composing.toolboxVisible)
        assertEquals("展开", composing.expandLabel)
        assertTrue(composing.closeKeyboardVisible)

        // 展开面板打开：候选栏保留，按钮变收起
        val expanded = DropdownLogic.barState("CANDIDATES", true, true)
        assertTrue(expanded.showCandidateBar)
        assertEquals("收起", expanded.expandLabel)
        assertTrue(expanded.toolboxVisible)
        assertTrue(expanded.closeKeyboardVisible)

        // 工具箱打开：回到工具栏行，入口仍在
        val toolbox = DropdownLogic.barState("TOOLBOX", true, true)
        assertTrue(toolbox.showToolbar)
        assertTrue(toolbox.toolboxVisible)
        assertTrue(toolbox.closeKeyboardVisible)
    }

    @Test
    fun toolboxOrderMoreSettingsLast() {
        assertEquals("更多设置", DropdownLogic.TOOLBOX_LABELS.last())
        assertEquals(15, DropdownLogic.TOOLBOX_LABELS.size)
        for (label in listOf(
            "键盘调节", "抬高", "按键反馈", "单手", "夜间", "繁体",
            "皮肤", "中文联想", "游戏小键盘", "游戏模式", "自定义皮肤", "定制工具栏", "帮助与反馈"
        )) {
            assertTrue(label in DropdownLogic.TOOLBOX_LABELS)
        }
    }

    @Test
    fun emojiPlentifulWithCategories() {
        assertTrue("表情应数百个起，实际 ${EmojiData.totalCount}",
            EmojiData.totalCount >= 800)
        val labels = EmojiData.categories.map { it.label }
        for (label in listOf("笑脸", "手势", "爱心", "动物", "食物", "活动", "物品", "颜文字")) {
            assertTrue(label in labels)
        }
        assertTrue(EmojiData.categories.all { it.items.size >= 50 })
        // 每类内无重复项刷数量（跨类少量重复可接受）
        for (cat in EmojiData.categories) {
            assertEquals(cat.items.size, cat.items.distinct().size)
        }
    }
}
