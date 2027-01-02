package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.CandidatePaging
import com.zilo1002.shuxie.engine.PinyinEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.1.3.2 单字候选全量回归（真实词库，0.1.3.3 补性能口径）：
 * 九键前缀音节码走加载时预计算表（逐键不重算全部音节码）、展开面板
 * 分段渲染（候选可达两千多条时不一次性建全部 View），重复调用结果
 * 一致且全部候选仍可达。
 * 用户实机报「整理/zhengli 有词组没有单独的字」——展开候选里找不到「整」。
 * 根因：多音节主路径（全键 candidates 多音节段、九键 t9Candidates 主路径）
 * 没有首音节单字全量保底，只靠分段候选 take(8~10) 与 60 条上限截断；
 * 隔断/锁定/单音节路径本来就有保底。修复后每个音节在首段为它时，
 * 单字候选必须完整可达（按词频、去重），点选只消耗首音节不破坏尾巴。
 */
class SinglesExpandTest {

    private val lexicon: Lexicon by lazy {
        val assets = File("src/main/assets")
        Lexicon.load(
            File(assets, "lexicon.tsv").inputStream(),
            File(assets, "boost.tsv").inputStream(),
            File(assets, "syllables.txt").readText(),
            File(assets, "cedict.tsv").inputStream(),
            File(assets, "unihan.tsv").inputStream()
        )
    }
    private val eng: PinyinEngine by lazy { PinyinEngine(lexicon) }

    @Test
    fun zhengSinglesReachableAndTailPreserved() {
        // 全键：zhengli / zhengshang 都必须能找到「整」，且只消耗 zheng
        for (input in listOf("zhengli", "zhengshang")) {
            val cands = eng.candidates(input)
            val words = cands.map { it.word }
            assertTrue("$input 应含「整」", "整" in words)
            val zhengChar = cands.first { it.word == "整" }
            assertEquals("$input 点「整」只消耗 zheng", 5, zhengChar.consumed)
            assertEquals(
                "$input 点「整」后尾巴不破坏",
                input.drop(5), input.substring(zhengChar.consumed)
            )
            assertEquals("$input 候选无重复", words.size, words.toSet().size)
        }
        // 九键：同样两例，整的码长 94364 = 5 位，只消耗首音节码
        for (input in listOf("zhengli", "zhengshang")) {
            val digits = Lexicon.t9Code(input)
            val cands = eng.t9Candidates(digits)
            val words = cands.map { it.word }
            assertTrue("九键 $input 应含「整」", "整" in words)
            val zhengChar = cands.first { it.word == "整" }
            assertEquals("九键 $input 点「整」只消耗首音节码", 5, zhengChar.consumed)
            assertEquals(
                "九键 $input 点「整」后数字尾巴不破坏",
                digits.drop(5), digits.substring(zhengChar.consumed)
            )
            assertEquals("九键 $input 候选无重复", words.size, words.toSet().size)
        }
    }

    @Test
    fun everySyllableSinglesReachableAsFirstSyllable() {
        // 全量口径（全键）：每个有单字的音节，构造首段为该音节的多音节
        // 输入，断言该音节全部单字在候选里可达且无重复。
        val syllables = lexicon.syllables.filter { lexicon.singleChars(it).isNotEmpty() }
        assertTrue("有单字的音节数应足够多", syllables.size > 400)
        var checked = 0
        val failures = ArrayList<String>()
        for (syl in syllables) {
            // 选一个能让切分首段恰为 syl 的第二音节（真实组字前提）
            val second = listOf("men", "a", "guo", "i")
                .firstOrNull { eng.segment(syl + it).syllables.firstOrNull() == syl }
            if (second == null) {
                failures += "$syl: 找不到首段为自身的测试输入"
                continue
            }
            val words = eng.candidates(syl + second).map { it.word }
            val missing = lexicon.singleChars(syl).map { it.word }.filter { it !in words }
            if (missing.isNotEmpty()) {
                failures += "$syl 缺 ${missing.size} 字，样例 ${missing.take(5)}"
            }
            if (words.size != words.toSet().size) {
                failures += "$syl 候选有重复"
            }
            checked++
        }
        assertTrue("全音节单字可达（已查 $checked 个音节）：${failures.take(10)}", failures.isEmpty())
    }

    @Test
    fun everySyllableSinglesReachableT9() {
        // 全量口径（九键）：每个有单字的音节接第二音节 men 组字，
        // 该音节全部单字必须在候选里可达且无重复。
        val syllables = lexicon.syllables.filter { lexicon.singleChars(it).isNotEmpty() }
        var checked = 0
        val failures = ArrayList<String>()
        for (syl in syllables) {
            val digits = Lexicon.t9Code(syl) + Lexicon.t9Code("men")
            val words = eng.t9Candidates(digits).map { it.word }
            val missing = lexicon.singleChars(syl).map { it.word }.filter { it !in words }
            if (missing.isNotEmpty()) {
                failures += "$syl 缺 ${missing.size} 字，样例 ${missing.take(5)}"
            }
            if (words.size != words.toSet().size) {
                failures += "$syl 候选有重复"
            }
            checked++
        }
        assertTrue("九键全音节单字可达（已查 $checked 个音节）：${failures.take(10)}", failures.isEmpty())
    }
    @Test
    fun singlesFallbackDeterministicAndBounded() {
        // 重复调用（连打每个数字键都重算候选）结果必须一致，不随调用次序漂移
        val full1 = eng.candidates("zhengli").map { it.word }
        val full2 = eng.candidates("zhengli").map { it.word }
        assertEquals(full1, full2)
        val digits = Lexicon.t9Code("zhengli")
        val t91 = eng.t9Candidates(digits).map { it.word }
        val t92 = eng.t9Candidates(digits).map { it.word }
        assertEquals(t91, t92)
        // 候选总量有界：主路径上限 60 + 单字保底（九键前缀码命中音节单字
        // 之和为数千量级，但不随输入变长无界叠加到整库 5 万级）
        assertTrue("全键候选量应有界，实测 ${full1.size}", full1.size in 1..2000)
        assertTrue("九键候选量应有界，实测 ${t91.size}", t91.size in 1..4000)
        // 前缀音节码预计算口径：zhengli 的前缀码含整码 94364、按码长降序、结果稳定
        val prefs = lexicon.t9PrefixCodes(digits)
        assertTrue("94364" in prefs)
        assertEquals(prefs.map { it.length }.sortedDescending(), prefs.map { it.length })
        assertEquals(prefs, lexicon.t9PrefixCodes(digits))
        // 展开面板分段口径：首段只渲一段、逐段推进最终覆盖全部行
        assertEquals(
            CandidatePaging.ROWS_PER_CHUNK,
            CandidatePaging.nextRenderedRows(0, 5000)
        )
        var rendered = 0
        var guard = 0
        while (rendered < 5000 && guard++ < 1000) {
            rendered = CandidatePaging.nextRenderedRows(rendered, 5000)
        }
        assertEquals(5000, rendered)
        assertEquals(0, CandidatePaging.nextRenderedRows(0, 0))
    }

    @Test
    fun panelChunkingAndPrefixPrecomputeWired() {
        val svc = File(
            "src/main/java/com/zilo1002/shuxie/ime/ShuxieImeService.kt"
        ).readText()
        assertTrue(svc.contains("CandidatePaging.nextRenderedRows"))
        assertTrue(svc.contains("加载更多候选"))
        val lex = File(
            "src/main/java/com/zilo1002/shuxie/engine/Lexicon.kt"
        ).readText()
        assertTrue(lex.contains("syllableT9CodesDesc"))
        assertTrue(lex.contains("fun t9PrefixCodes"))
    }

}
