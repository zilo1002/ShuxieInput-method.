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

/** 简体 -> 繁体（字级映射，数据来源 OpenCC，Apache-2.0）。 */
class S2T private constructor(private val map: Map<Char, Char>) {
    fun convert(text: String): String =
        text.map { map[it] ?: it }.joinToString("")

    companion object {
        fun load(text: String): S2T {
            val map = HashMap<Char, Char>()
            var i = 0
            while (i + 1 < text.length) {
                map[text[i]] = text[i + 1]
                i += 2
            }
            return S2T(map)
        }
    }
}
