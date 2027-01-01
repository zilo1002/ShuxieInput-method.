package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.KeyboardChoice
import com.zilo1002.shuxie.data.KeyboardMode
import com.zilo1002.shuxie.data.KeyboardSelect
import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.data.LangSwitch
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.SeparatorInput
import com.zilo1002.shuxie.engine.T9Filter
import com.zilo1002.shuxie.ime.KeyboardGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.1.3「正常输入法」标准：九键音节筛选、分词键、键盘选择面板、
 * 中英互切记中文键盘类型、整句首选、九键几何平均对齐。
 */
class NormalImeTest {

    private val syllables = setOf(
        "ni", "mi", "m", "n", "o", "hao", "jue", "de", "zhe", "yang",
        "kan", "ma", "xi", "an", "xian", "zhong", "guo", "wo", "xiang",
        "qu", "chi", "fan", "ta", "fa", "a", "en"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("ni", "你", 150000),
            LexEntry("mi", "迷", 20000),
            LexEntry("nihao", "你好", 725),
            LexEntry("hao", "好", 80000),
            LexEntry("jue", "觉", 30000),
            LexEntry("juede", "觉得", 15995),
            LexEntry("de", "的", 200000),
            LexEntry("zhe", "这", 90000),
            LexEntry("zheyang", "这样", 48926),
            LexEntry("yang", "样", 40000),
            LexEntry("haokan", "好看", 1113),
            LexEntry("kan", "看", 60000),
            LexEntry("ma", "吗", 50000),
            LexEntry("xian", "先", 25558),
            LexEntry("xian", "西安", 2576),
            LexEntry("xi", "西", 18324),
            LexEntry("an", "安", 8837),
            LexEntry("an", "按", 21008),
            LexEntry("zhongguo", "中国", 129000),
            LexEntry("zhong", "中", 243000),
            LexEntry("guo", "国", 98000),
            LexEntry("wo", "我", 200000),
            LexEntry("xiang", "想", 62000),
            LexEntry("woxiang", "我想", 30000),
            LexEntry("qu", "去", 90000),
            LexEntry("chifan", "吃饭", 20000),
            LexEntry("chi", "吃", 37000),
            LexEntry("fan", "饭", 15000)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    // ---- A. 九键音节筛选列 ----

    @Test
    fun t9SyllableOptionsForNi() {
        // 打 64：左列应给出 mi/ni/m/n 这类可点选音节（完整音节在前）
        val options = engine.t9SyllableOptions("64")
        assertTrue(options.containsAll(listOf("mi", "ni", "m", "n")))
        // 全部匹配音节返回、左列滚动到达，不再截断 4 个
        assertTrue(options.indexOf("ni") < options.indexOf("n"))
    }

    @Test
    fun t9SyllableOptionsOrderStableWhileTyping() {
        // 打字途中顺序恒定：数字变长后新音节会加入，但两边共有的音节
        // 相对顺序绝不互换（实机反馈乱跳）
        val one = engine.t9SyllableOptions("6")
        val two = engine.t9SyllableOptions("64")
        val three = engine.t9SyllableOptions("644")
        assertEquals(two.filter { it in one }, one.filter { it in two })
        assertEquals(three.filter { it in two }, two.filter { it in three })
    }

    @Test
    fun t9LockSyllableFiltersCandidates() {
        // 64 锁定 ni：候选只剩 ni 开头，「迷」(mi) 被过滤
        val locked = engine.t9Candidates("64", lockedSyllables = listOf("ni"))
        assertEquals("你", locked[0].word)
        assertFalse(locked.any { it.word == "迷" })
        // 锁定 mi 则相反
        val lockedMi = engine.t9Candidates("64", lockedSyllables = listOf("mi"))
        assertEquals("迷", lockedMi[0].word)
        // 锁定 ni 后继续打 hao：你好仍在候选前列
        val continued = engine.t9Candidates("64426", lockedSyllables = listOf("ni"))
        assertTrue(continued.any { it.word == "你好" })
        assertFalse(continued.any { it.word == "迷" })
    }

    @Test
    fun t9FilterLockRules() {
        assertEquals("426", T9Filter.remainingDigits("64426", listOf("ni")))
        assertEquals("", T9Filter.remainingDigits("64", listOf("ni")))
        // 退格删到锁定段以内，锁定自动解除
        assertEquals(emptyList<String>(), T9Filter.pruneLocks("6", listOf("ni")))
        assertEquals(listOf("ni"), T9Filter.pruneLocks("644", listOf("ni")))
        // 再点一次已锁定音节解除锁定
        assertEquals(listOf("ni"), T9Filter.toggleLock(emptyList(), "ni"))
        assertEquals(emptyList<String>(), T9Filter.toggleLock(listOf("ni"), "ni"))
        assertEquals(listOf("ni", "hao"), T9Filter.toggleLock(listOf("ni"), "hao"))
        // 选词按消耗清锁定：边界消耗保留后续锁定，切进音节中间则全部解除
        assertEquals(
            listOf("tao", "jin"),
            T9Filter.dropConsumed(listOf("lang", "tao", "jin"), 4)
        )
        assertEquals(
            listOf("jin"),
            T9Filter.dropConsumed(listOf("lang", "tao", "jin"), 7)
        )
        assertEquals(
            emptyList<String>(),
            T9Filter.dropConsumed(listOf("lang", "tao"), 2)
        )
        assertEquals(
            listOf("ni"),
            T9Filter.dropConsumed(listOf("ni"), 0)
        )
        assertEquals(
            emptyList<String>(),
            T9Filter.dropConsumed(listOf("ni"), 2)
        )
    }

    // ---- B. 分词键 ----

    @Test
    fun separatorFullKeyChangesSegmentation() {
        // 无分词：先；手动分词 xi'an：西安
        assertEquals("先", engine.candidates("xian")[0].word)
        assertEquals("西安", engine.candidates("xi'an")[0].word)
        assertEquals("你好", engine.candidates("ni'hao")[0].word)
        // 插入规则：空组字/已隔断不重复插
        assertEquals("xi'", SeparatorInput.insertFull("xi"))
        assertEquals("", SeparatorInput.insertFull(""))
        assertEquals("xi'", SeparatorInput.insertFull("xi'"))
    }

    @Test
    fun separatorNineKeyChangesCandidates() {
        // 九键 9426 无分词首选先；2 位后分词（xi|an）首选西安
        val separated = engine.t9Candidates("9426", separators = setOf(2))
        assertEquals("西安", separated[0].word)
        assertEquals(setOf(2), SeparatorInput.insertNine(emptySet(), 2))
        assertEquals(emptySet<Int>(), SeparatorInput.insertNine(emptySet(), 0))
        // 退格后超出范围的隔断作废
        assertEquals(emptySet<Int>(), SeparatorInput.pruneNine(setOf(2), 2))
        assertEquals(setOf(2), SeparatorInput.pruneNine(setOf(2), 4))
    }

    // ---- C. 键盘选择面板 ----

    @Test
    fun keyboardPanelChoices() {
        // 已实现项可解析；未实现项返回 null（提示即将推出，不假装可用）
        assertEquals(
            KeyboardMode.NINE,
            KeyboardSelect.resolve(KeyboardChoice.PINYIN_NINE, KeyboardMode.FULL)?.mode
        )
        assertEquals(
            Lang.ZH,
            KeyboardSelect.resolve(KeyboardChoice.PINYIN_FULL, KeyboardMode.NINE)?.lang
        )
        assertTrue(
            KeyboardSelect.resolve(KeyboardChoice.MULTILINGUAL, KeyboardMode.NINE)
                ?.openLanguagePanel == true
        )
        // 五种新键盘（手写/笔画/五笔/双拼）已全部接真实现，可解析、不再「即将推出」
        for (choice in listOf(
            KeyboardChoice.HANDWRITING_HALF, KeyboardChoice.HANDWRITING_FULL,
            KeyboardChoice.STROKE, KeyboardChoice.WUBI, KeyboardChoice.SHUANGPIN
        )) {
            assertTrue(choice.implemented)
            assertTrue(KeyboardSelect.resolve(choice, KeyboardMode.NINE) != null)
        }
        // 当前项高亮判定
        assertEquals(
            KeyboardChoice.PINYIN_NINE,
            KeyboardSelect.currentChoice(Lang.ZH, KeyboardMode.NINE)
        )
        assertEquals(
            KeyboardChoice.ENGLISH_FULL,
            KeyboardSelect.currentChoice(Lang.EN, KeyboardMode.NINE)
        )
        assertEquals(
            KeyboardChoice.MULTILINGUAL,
            KeyboardSelect.currentChoice(Lang.DE, KeyboardMode.FULL)
        )
    }

    // ---- F. 中英互切记住中文键盘类型 ----

    @Test
    fun toggleRemembersChineseKeyboardMode() {
        // 中文九键 -> 点按切英文（模式不动）-> 再点按回中文，仍是九键
        var mode = KeyboardMode.NINE
        var lang = Lang.ZH
        lang = LangSwitch.toggleTarget(lang, Lang.EN)
        assertEquals(Lang.EN, lang)
        // 英文全键选择也不覆盖中文模式
        val en = KeyboardSelect.resolve(KeyboardChoice.ENGLISH_FULL, mode)!!
        assertEquals(Lang.EN, en.lang)
        assertEquals(KeyboardMode.NINE, en.mode)
        lang = LangSwitch.toggleTarget(lang, Lang.EN)
        assertEquals(Lang.ZH, lang)
        assertEquals(KeyboardMode.NINE, mode)
        mode = KeyboardMode.FULL
        assertEquals(
            KeyboardMode.FULL,
            KeyboardSelect.resolve(KeyboardChoice.ENGLISH_FULL, mode)?.mode
        )
    }

    // ---- E. 整句首选（视频句）----

    @Test
    fun sentenceFromVideoIsTopCandidate() {
        // 「你觉得这样好看吗」连打整句拼音，首选就是整句
        assertEquals(
            "你觉得这样好看吗",
            engine.candidates("nijuedezheyanghaokanma")[0].word
        )
        // 中途每一步首选也对
        assertEquals("你觉得", engine.candidates("nijuede")[0].word)
        assertEquals("你觉得这样", engine.candidates("nijuedezheyang")[0].word)
        // 九键连打同样整句首选（ni64 jue583 de33 zhe943 yang926 hao426 kan526 ma62 连打）
        assertEquals(
            "你觉得这样好看吗",
            engine.t9Candidates("6458333943926442652662")[0].word
        )
        // 日常句回归
        assertEquals("我想去吃饭", engine.candidates("woxiangquchifan")[0].word)
        assertEquals("中国", engine.candidates("zhongguo")[0].word)
    }

    // ---- 九键/全键几何平均对齐 ----

    @Test
    fun nineKeyGeometryIsEvenGrid() {
        val w = KeyboardGeometry.NINE_COLUMN_WEIGHTS
        assertEquals(5, w.size)
        // 中间三列严格等宽
        assertEquals(w[1], w[2])
        assertEquals(w[2], w[3])
        // 左列略窄、右列略宽，总宽 5.0
        assertTrue(w[0] < w[1])
        assertTrue(w[4] > w[1])
        assertEquals(5.0f, w.sum(), 0.001f)
        // 跨行键高 = 行键高之和 + 行间间距（回车跨2行、左列跨3行严丝合缝）
        assertEquals(
            KeyboardGeometry.KEY_HEIGHT_DP * 2 + KeyboardGeometry.GAP_DP,
            KeyboardGeometry.keyHeightDp(2), 0.001f
        )
        assertEquals(
            KeyboardGeometry.KEY_HEIGHT_DP * 3 + KeyboardGeometry.GAP_DP * 2,
            KeyboardGeometry.keyHeightDp(3), 0.001f
        )
        // 全键底行权重合计与其它行一致（10），左右边缘对齐
        assertEquals(
            KeyboardGeometry.FULL_ROW_TOTAL_WEIGHT,
            KeyboardGeometry.FULL_BOTTOM_WEIGHTS.sum(), 0.001f
        )
    }
}
