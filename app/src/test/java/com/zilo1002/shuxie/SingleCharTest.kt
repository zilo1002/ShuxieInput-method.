package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.1.5 单字可打性：常用字与生僻字按读音查询必须在候选内可达；
 * 打词组也要有单个字可选；音节列全部匹配音节可达（不截断 4 个）；
 * 组字拼音显示与输入一致（切分只加分隔符不改字母）。
 */
class SingleCharTest {

    private val syllables = setOf(
        "sheng", "pi", "zi", "shen", "qing", "xin", "ni", "hao",
        "zhan", "wan", "yan", "xian", "xiao", "zhao", "xi", "yi",
        "da", "ben", "miao", "yao", "a", "o", "e"
    )

    private fun engineWith(entries: List<LexEntry>) =
        PinyinEngine(Lexicon.of(entries, syllables))

    @Test
    fun rareCharsReachableBeyondLimit() {
        // pi 音节塞 100 个高频假单字 + 僻在最后：旧版 60 条上限会把僻截掉
        val entries = ArrayList<LexEntry>()
        for (i in 0 until 100) {
            entries += LexEntry("pi", ('\u4E00' + i).toString(), 100000 - i)
        }
        entries += LexEntry("pi", "僻", 325)
        entries += LexEntry("da", "龘", 1)
        entries += LexEntry("yan", "䶮", 10)
        val eng = engineWith(entries)
        val pi = eng.candidates("pi").map { it.word }
        assertTrue("僻必须可达", "僻" in pi)
        assertEquals(101, pi.toSet().size)
        assertTrue("龘必须可达", "龘" in eng.candidates("da").map { it.word })
        assertTrue("䶮必须可达", "䶮" in eng.candidates("yan").map { it.word })
        // 九键同样：74 = pi，全部单字可达
        val t9 = eng.t9Candidates("74").map { it.word }
        assertTrue("九键僻必须可达", "僻" in t9)
    }

    @Test
    fun shengpiziAndPhraseSingles() {
        val eng = engineWith(
            listOf(
                LexEntry("shengpizi", "生僻字", 40000),
                LexEntry("sheng", "生", 90000),
                LexEntry("sheng", "声", 80000),
                LexEntry("shenqingxin", "申请信", 30000),
                LexEntry("shen", "申", 50000),
                LexEntry("shen", "深", 60000),
                LexEntry("nihao", "你好", 70000),
                LexEntry("ni", "你", 200000),
                LexEntry("ni", "呢", 90000)
            )
        )
        val spz = eng.candidates("shengpizi")
        assertEquals("生僻字", spz.first().word)
        // 打词组有单个字可选，且选字只消耗首音节、剩余继续组字
        val single = spz.firstOrNull { it.word == "生" }
        assertTrue("shengpizi 候选应含单字生", single != null)
        assertEquals(5, single!!.consumed)
        val sqx = eng.candidates("shenqingxin")
        assertEquals("申请信", sqx.first().word)
        assertTrue("shenqingxin 候选应含单字申", sqx.any { it.word == "申" })
        val nh = eng.candidates("nihao")
        assertEquals("你好", nh.first().word)
        assertTrue("nihao 候选应含单字你", nh.any { it.word == "你" && it.consumed == 2 })
        // 九键生僻字 743647494
        val t9 = eng.t9Candidates("743647494")
        assertTrue("九键生僻字应在前列", t9.take(5).any { it.word == "生僻字" })
    }

    @Test
    fun syllableOptionsNotTruncatedToFour() {
        val eng = engineWith(listOf(LexEntry("zhan", "占", 50000)))
        val options = eng.t9SyllableOptions("9426")
        // 9426 匹配 zhan/wan/yan/xian/xiao/zhao 等多个音节，全部返回可滚动
        assertTrue("音节选项应多于 4 个，实际 $options", options.size > 4)
        assertTrue("zhan" in options)
        // 每个选项的九键码都必须是已打数字的前缀（不蹦出没打的拼音）
        for (syl in options) {
            val code = Lexicon.t9Code(syl)
            assertTrue("$syl 的码 $code 应为 9426 前缀", "9426".startsWith(code))
        }
    }

    @Test
    fun segmentDisplayMatchesInputLetters() {
        val eng = engineWith(listOf(LexEntry("zhan", "占", 50000)))
        for (input in listOf("zhan", "shengpizi", "nihao", "shenqingxin")) {
            val seg = eng.segment(input)
            val shown = (seg.syllables + listOf(seg.partial).filter { it.isNotEmpty() })
                .joinToString("'")
            // 显示去掉分隔符后必须与输入逐字母一致，不补全不改写
            assertEquals(input, shown.replace("'", ""))
        }
    }
}
