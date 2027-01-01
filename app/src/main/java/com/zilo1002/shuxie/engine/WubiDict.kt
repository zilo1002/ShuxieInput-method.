package com.zilo1002.shuxie.engine

import android.content.Context

/**
 * 五笔86码表：assets/wubi.tsv（编码 \t 词，按权重降序，前 9 万条）。
 * 查询：精确编码在前，其后再按编码前缀补全；z 为万能键（任意一码）。
 */
object WubiDict {
    data class Entry(val code: String, val word: String)

    @Volatile
    private var entries: List<Entry> = emptyList()

    @Volatile
    private var byCode: Map<String, List<String>> = emptyMap()

    @Volatile
    private var sortedByCode: List<Entry> = emptyList()

    @Volatile
    var loaded: Boolean = false
        private set

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val list = context.assets.open("wubi.tsv").bufferedReader().useLines { lines ->
                    lines.filter { it.contains('\t') }.map {
                        val p = it.split('\t')
                        Entry(p[0].trim(), p[1].trim())
                    }.toList()
                }
                bind(list)
            } catch (_: Exception) {
                bind(emptyList())
            }
        }
    }

    fun bind(list: List<Entry>) {
        entries = list
        byCode = list.groupBy({ it.code }, { it.word })
        sortedByCode = list.sortedBy { it.code }
        loaded = true
    }

    fun query(rawCode: String): List<String> {
        val code = rawCode.lowercase()
        if (code.isEmpty() || entries.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()
        if ('z' !in code) {
            byCode[code]?.forEach { result.add(it) }
            val idx = sortedByCode.binarySearchBy(code) { it.code }
            var i = if (idx >= 0) idx else -idx - 1
            while (i < sortedByCode.size && result.size < 80) {
                val e = sortedByCode[i]
                if (!e.code.startsWith(code)) break
                result.add(e.word)
                i++
            }
        } else {
            for (e in entries) {
                if (result.size >= 80) break
                if (e.code.length < code.length) continue
                var ok = true
                for (j in code.indices) {
                    if (code[j] != 'z' && code[j] != e.code[j]) { ok = false; break }
                }
                if (ok) result.add(e.word)
            }
        }
        return result.take(80)
    }
}
