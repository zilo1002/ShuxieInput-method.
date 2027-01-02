package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.ComposingEdit
import com.zilo1002.shuxie.engine.ForeignSpell
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.SeparatorInput
import com.zilo1002.shuxie.engine.StrokeDict
import com.zilo1002.shuxie.engine.T9Filter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.2.5 长句回归：视频复现「qing'xie'mo'shi 长串里锁 pin 后尾巴被吃掉、
 * 左列乱跳」+ 点段修改。三条路径都断言尾巴不变：
 * 点中间一段改它 / 左列选音节（锁定）/ 连续打长句。
 * 数字串 746494366744 = qing(7464) xie(943) mo(66) shi(744)。
 */
class LongSentenceTest {

    private val syllables = setOf(
        "qing", "xie", "mo", "shi", "pin", "qin", "ni", "hao", "i", "a", "in"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("pin", "拼", 5000),
            LexEntry("pin", "品", 9000),
            LexEntry("pin", "平", 8000),
            LexEntry("qing", "倾", 3000),
            LexEntry("xie", "斜", 4000),
            LexEntry("mo", "模", 3000),
            LexEntry("shi", "式", 6000),
            LexEntry("qingxiemoshi", "倾斜模式", 20000),
            LexEntry("i", "咦", 100),
            LexEntry("ni", "你", 9000),
            LexEntry("hao", "好", 8000),
            LexEntry("nihao", "你好", 7000)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun lockedFirstSyllableKeepsTailCandidates() {
        // 视频路径：长串里点左列锁 pin，后面 9 位数字必须还有能拼上的候选，
        // 不是只剩 pin 单字、尾巴看起来被吃掉。
        val cands = engine.t9Candidates(
            "746494366744", lockedSyllables = listOf("pin")
        )
        assertTrue("锁定后候选为空", cands.isNotEmpty())
        assertTrue(
            "锁定后候选拼音必须以 pin 开头: ${cands.take(5)}",
            cands.all { it.pinyin.startsWith("pin") }
        )
        assertTrue(
            "必须有覆盖尾巴的组合候选（consumed 打满 12 位）: ${cands.take(8)}",
            cands.any { it.consumed >= 12 && it.word.length >= 2 }
        )
    }

    @Test
    fun lockedWithSeparatorKeepsTail() {
        // 锁定 + 分词隔断并存：锁定优先，隔断只作用于锁定后的尾巴，
        // 不走「分词优先」把锁定丢弃后从头重解尾巴。
        val cands = engine.t9Candidates(
            "746494366744", lockedSyllables = listOf("pin"),
            separators = setOf(7)
        )
        assertTrue(cands.isNotEmpty())
        assertTrue(
            "锁定+隔断时候选必须仍以 pin 开头: ${cands.take(5)}",
            cands.all { it.pinyin.startsWith("pin") }
        )
        assertTrue(
            "隔断后尾巴仍须有组合候选: ${cands.take(8)}",
            cands.any { it.consumed > 3 }
        )
    }

    @Test
    fun canLockValidatesAgainstDigits() {
        // 与当前段数字对得上的才可锁；对不上的（旧左列残留音节）拒绝
        assertTrue(T9Filter.canLock("746494366744", emptyList(), "pin"))
        assertTrue(T9Filter.canLock("746494366744", emptyList(), "qing"))
        assertFalse(T9Filter.canLock("746494366744", emptyList(), "xie"))
        assertTrue(T9Filter.canLock("746494366744", listOf("qing"), "xie"))
        assertFalse(T9Filter.canLock("746494366744", listOf("pin"), "xie"))
        assertTrue(T9Filter.canLock("746494366744", listOf("pin"), "i"))
    }

    @Test
    fun pruneForEditKeepsEarlierLocks() {
        // 点段修改：只保留完全在编辑段之前的锁定，段内及之后作废
        assertEquals(
            listOf("qing"),
            T9Filter.pruneForEdit(listOf("qing", "xie", "mo"), 4)
        )
        assertEquals(
            listOf("qing", "xie"),
            T9Filter.pruneForEdit(listOf("qing", "xie", "mo"), 7)
        )
        assertEquals(
            emptyList<String>(),
            T9Filter.pruneForEdit(listOf("qing", "xie"), 0)
        )
        assertEquals(
            listOf("qing", "xie", "mo"),
            T9Filter.pruneForEdit(listOf("qing", "xie", "mo"), 12)
        )
    }

    @Test
    fun separatorAdjustOnSegmentReplace() {
        // 改 [4,7) 第一段长度 +1：段首隔断不动，段内作废，尾巴隔断平移
        assertEquals(
            setOf(4, 8, 11),
            SeparatorInput.adjustForReplacement(setOf(4, 7, 10), 4, 7, 1)
        )
        // 段内退格 -1：段尾隔断跟到新段尾
        assertEquals(
            setOf(4, 6),
            SeparatorInput.adjustForReplacement(setOf(4, 5, 7), 4, 7, -1)
        )
    }

    @Test
    fun segmentsSkipLiteralSeparator() {
        // 全键 xi'an：音节按不带隔断的文本给，区间必须跳过字面 '
        val segs = ComposingEdit.segments("xi'an", listOf("xi", "an"))
        assertEquals(2, segs.size)
        assertEquals(0, segs[0].start)
        assertEquals(2, segs[0].end)
        assertEquals(3, segs[1].start)
        assertEquals(5, segs[1].end)
        assertEquals("an", segs[1].text)
        // 改第一段，隔断与第二段原样
        val (next0, _) = ComposingEdit.replace("xi'an", segs[0], "xie")
        assertEquals("xie'an", next0)
        // 改第二段，隔断与第一段原样
        val (next1, _) = ComposingEdit.replace("xi'an", segs[1], "ang")
        assertEquals("xi'ang", next1)
    }

    @Test
    fun longStringMiddleEditKeepsTail() {
        // 点中间一段修改：尾巴逐字不变
        val segs = ComposingEdit.segments(
            "746494366744", listOf("qing", "xie", "mo", "shi")
        )
        assertEquals(4, segs.size)
        val (next, newSeg) = ComposingEdit.replace("746494366744", segs[1], "54")
        assertEquals("74645466744", next)
        assertEquals("66744", next.substring(newSeg.end))
        // 段内退格同样不动尾巴
        val (next2, seg2) = ComposingEdit.backspaceInSegment(next, newSeg)
        assertEquals("7464566744", next2)
        assertEquals("66744", next2.substring(seg2.end))
    }

    @Test
    fun pinnedDisplayPartsRespectEditRange() {
        // 编辑段边界钉住：各部分数字位之和恒等于总长，编辑段独占 [起,止)
        val parts = engine.t9DisplayParts(
            "746494366744", locked = listOf("pin"),
            editStart = 3, editEnd = 6
        )
        assertEquals(12, parts.sumOf { it.digitLength })
        assertTrue(parts.first().locked)
        assertEquals("pin", parts.first().text)
        var pos = 0
        val ranges = parts.map { val r = pos to (pos + it.digitLength); pos = r.second; r }
        assertTrue("编辑段 [3,6) 必须独占一段: $ranges", ranges.contains(3 to 6))
        // 锁定在前、编辑后段：锁定保留，编辑段不被重切吞并
        val parts2 = engine.t9DisplayParts(
            "746494366744", locked = listOf("qing"),
            editStart = 7, editEnd = 9
        )
        assertEquals(12, parts2.sumOf { it.digitLength })
        assertTrue(parts2.first().locked)
        assertEquals("qing", parts2.first().text)
        var pos2 = 0
        val ranges2 = parts2.map { val r = pos2 to (pos2 + it.digitLength); pos2 = r.second; r }
        assertTrue("编辑段 [7,9) 必须独占一段: $ranges2", ranges2.contains(7 to 9))
    }

    @Test
    fun continuousLongTypingKeepsFullCandidate() {
        // 连续打满长串：整串候选存在且消耗全部数字（无锁定无改段路径）
        val cands = engine.t9Candidates("746494366744")
        assertTrue(
            "长串整句候选应消耗全部 12 位: ${cands.take(5)}",
            cands.any { it.consumed >= 12 && it.pinyin == "qingxiemoshi" }
        )
        // 显示切分覆盖全部数字位
        val parts = engine.t9DisplayParts("746494366744", candidates = cands)
        assertEquals(12, parts.sumOf { it.digitLength })
    }

    @Test
    fun foreignSpellTruthTable() {
        // 开：出候选（除非宿主禁建议）；关：直接上屏
        assertFalse(ForeignSpell.directCommit(true))
        assertTrue(ForeignSpell.directCommit(false))
        assertTrue(ForeignSpell.shouldSuggest(true, false))
        assertFalse(ForeignSpell.shouldSuggest(true, true))
        assertFalse(ForeignSpell.shouldSuggest(false, false))
    }

    @Test
    fun foreignSpellCommaLongPressToggle() {
        // 0.1.2.8 纠正：拼写模式不再单独占第三行键，合并到外文逗号键长按切换。
        // 短按仍是逗号（onPunctuation 路径不变，此处锁纯逻辑真值表）：
        // 长按翻转开关、键面小字随之变「拼写开/关」，主字始终是逗号语义。
        assertTrue(ForeignSpell.toggle(true) == false)
        assertTrue(ForeignSpell.toggle(false) == true)
        assertEquals("拼写开", ForeignSpell.commaKeySub(true))
        assertEquals("拼写关", ForeignSpell.commaKeySub(false))
        // 切到关：字母直接上屏、不出候选；再切回开：恢复组字出候选
        assertTrue(ForeignSpell.directCommit(ForeignSpell.toggle(true)))
        assertFalse(ForeignSpell.directCommit(ForeignSpell.toggle(false)))
        assertFalse(ForeignSpell.shouldSuggest(ForeignSpell.toggle(true), false))
        assertTrue(ForeignSpell.shouldSuggest(ForeignSpell.toggle(false), false))
        // 连按两次回到原状态（长按误触后可再长按切回）
        assertTrue(ForeignSpell.toggle(ForeignSpell.toggle(true)) == true)
    }

    @Test
    fun foreignSpellToggleDoesNotTouchComposing() {
        // 回归：切拼写开关只是纯状态翻转，不改动正在组的字串/改段结果/长句尾巴。
        // 服务层长按动作先把 composing 原样上屏再切状态；逻辑层这里断言
        // ComposingEdit 产出的长串在开关任意状态下都原样保留（含尾巴段）。
        val seg = ComposingEdit.Segment(4, 7, "xie")
        val (edited, newSeg) = ComposingEdit.replace("746494366744", seg, "mo")
        assertEquals("7464mo66744", edited)
        assertEquals("66744", edited.substring(newSeg.end))
        // 开关翻转前后同一字串不变（toggle 不接受也不返回字串，天然不碰尾巴）
        val before = edited
        ForeignSpell.toggle(true); ForeignSpell.toggle(false)
        assertEquals(before, edited)
        // 长句尾巴候选在两种拼写状态下都不受逗号键逻辑影响（该逻辑只在外文走）
        assertTrue(engine.t9Candidates("746494366744").any { it.consumed >= 12 })
    }

    @Test
    fun strokeSeparatorCombinesSegments() {
        StrokeDict.bindForTest(
            listOf(
                StrokeDict.Entry("中", "25"),
                StrokeDict.Entry("人", "34"),
                StrokeDict.Entry("大", "134")
            )
        )
        // 分词隔断：两段分别查字再拼接
        assertTrue(StrokeDict.query("25'34").contains("中人"))
        // 无隔断仍是原来的单字查询；尾巴隔断不影响
        assertEquals("中", StrokeDict.query("25").first())
        assertTrue(StrokeDict.query("25'").contains("中"))
    }

    @Test
    fun syllableOptionsLengthDescendingSinglesLast() {
        // 拼音列规则：无「全部」项（选项全是真音节）、按字母长度从长到短、
        // 单字母排在最下；同长度按词频次级（相对顺序不随已打位数变）
        val opts = engine.t9SyllableOptions("746494366744")
        assertTrue("左列选项不该出现全部项: $opts", "全部" !in opts)
        assertTrue("选项应全是音节表内的音节: $opts",
            opts.all { it in syllables })
        val lens = opts.map { it.length }
        assertEquals(lens, lens.sortedDescending())
        // 锁定 pin 后针对剩余数字，同样长度降序
        val opts2 = engine.t9SyllableOptions("746494366744", listOf("pin"))
        assertEquals(opts2.map { it.length }, opts2.map { it.length }.sortedDescending())
        // 单字母在末尾：464 开头有两字母 in 与单字母 i，i 必须排最后
        val opts3 = engine.t9SyllableOptions("464")
        assertTrue("464 的选项应含 in 与 i: $opts3", "in" in opts3 && "i" in opts3)
        assertEquals("i", opts3.last())
        assertEquals(1, opts3.last().length)
    }

    @Test
    fun lockedMiddleSyllableKeepsTail() {
        // 长句中段选拼音：先锁 qing，再点左列选 xie（第二段），
        // 后面 mo'shi 的数字与候选必须原样保留
        assertTrue(T9Filter.canLock("746494366744", listOf("qing"), "xie"))
        val cands = engine.t9Candidates(
            "746494366744", lockedSyllables = listOf("qing", "xie")
        )
        assertTrue(
            "中段锁定后候选须以 qingxie 开头: ${cands.take(5)}",
            cands.isNotEmpty() && cands.first().pinyin.startsWith("qingxie")
        )
        assertTrue(
            "尾巴 mo'shi 须仍有覆盖到第 12 位的候选: ${cands.take(8)}",
            cands.any { it.consumed >= 12 }
        )
        // 选项针对锁定后剩余数字给（mo 段），不回头改前面已锁段
        val opts = engine.t9SyllableOptions(
            "746494366744", listOf("qing", "xie")
        )
        assertTrue("锁定两段后选项应是尾巴段音节: $opts", "mo" in opts)
    }
}
