package com.zilo1002.shuxie.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/** 英文/德文前缀联想（词表按词频排序，来源见 docs/DATA_SOURCES.md）。 */
class WordSuggester private constructor(private val words: List<Pair<String, Long>>) {
    private val sorted: List<Pair<String, Long>> = words.sortedBy { it.first }

    fun suggest(prefix: String, limit: Int = 12): List<String> {
        val p = prefix.lowercase()
        if (p.isEmpty()) return emptyList()
        var lo = sorted.binarySearchBy(p) { it.first }
        if (lo < 0) lo = -lo - 1
        val hits = ArrayList<Pair<String, Long>>()
        var i = lo
        while (i < sorted.size && sorted[i].first.startsWith(p)) {
            hits += sorted[i]
            i++
        }
        return hits.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    companion object {
        fun load(input: InputStream): WordSuggester {
            val list = ArrayList<Pair<String, Long>>()
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).forEachLine { line ->
                val p = line.split('\t')
                if (p.size >= 2) list += p[0] to (p[1].toLongOrNull() ?: 0L)
            }
            return WordSuggester(list)
        }

        fun of(words: List<Pair<String, Long>>): WordSuggester = WordSuggester(words)
    }
}

/**
 * 外文键盘拼写模式（纯逻辑，可单元测试）：开 = 打字母先组字、出拼写
 * 候选/补全，点候选或空格上屏；关 = 字母直接上屏，不组字、不出候选。
 * 宿主声明了不建议候选（密码框等）时，无论开关都不出候选。
 */
object ForeignSpell {
    /** 关：字母直接上屏。 */
    fun directCommit(spellOn: Boolean): Boolean = !spellOn

    /** 开且宿主允许建议时才出拼写候选。 */
    fun shouldSuggest(spellOn: Boolean, noSuggestions: Boolean): Boolean =
        spellOn && !noSuggestions

    /** 拼写模式与逗号合在同一个键上：长按逗号键切换开/关（纯逻辑）。 */
    fun toggle(spellOn: Boolean): Boolean = !spellOn

    /**
     * 逗号键面小字状态：不另加键、不占第三行格子，主字仍是逗号，
     * 小字只标当前拼写状态（如「拼写开」），让用户看得出开关。
     */
    fun commaKeySub(spellOn: Boolean): String =
        if (spellOn) "拼写开" else "拼写关"
}

/** 简体 -> 繁体（字级映射，数据来源 OpenCC，Apache-2.0）。 */
class S2T private constructor(private val map: Map<Char, Char>) {
    fun convert(text: String): String =
        text.map { map[it] ?: it }.joinToString("")

    companion object {
        fun load(text: String): S2T {
            // 先剥空白：文件尾随换行或将来改成每行一对时，不让空白把配对整体错位
            val clean = text.filter { !it.isWhitespace() }
            val map = HashMap<Char, Char>()
            var i = 0
            while (clean.length - i > 1) {
                map[clean[i]] = clean[i + 1]
                i += 2
            }
            return S2T(map)
        }
    }
}
