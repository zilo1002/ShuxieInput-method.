package com.zilo1002.shuxie.engine

import android.content.Context
import kotlin.math.abs
import kotlin.math.min

/**
 * 笔画词库：assets/strokes.tsv（字 \t 五类笔画序数字串，1 横 2 竖 3 撇 4 捺 5 折），
 * 按词库频率序排列。笔画序由字形中位线几何分类生成，个别笔画可能判错，
 * 查询用加权模糊排序兜住（笔画序个别判错时常用字仍能排到前面）；
 * '0' 为通配位（任意一笔，笔画键的「通配」键），惩罚小于真实错笔。
 */
object StrokeDict {
    data class Entry(val ch: String, val seq: String)

    @Volatile
    private var entries: List<Entry> = emptyList()

    @Volatile
    var loaded: Boolean = false
        private set

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                entries = context.assets.open("strokes.tsv").bufferedReader().useLines { lines ->
                    lines.filter { it.contains('\t') }.map {
                        val p = it.split('\t')
                        Entry(p[0], p[1].trim())
                    }.toList()
                }
            } catch (_: Exception) {
                entries = emptyList()
            }
            loaded = true
        }
    }

    fun bindForTest(list: List<Entry>) {
        entries = list
        loaded = true
    }

    fun query(buffer: String): List<String> {
        if (entries.isEmpty()) return emptyList()
        // 分词隔断 '：两段分别查再拼接成词（长按清空键插入），
        // 如 25'34 出「中国」类两字组合；无隔断时是原来的单字模糊查询。
        if (buffer.contains('\'')) {
            val parts = buffer.split('\'').filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                val head = querySingle(parts[0]).take(3)
                val tail = querySingle(parts[1]).take(3)
                val combos = ArrayList<String>()
                for (h in head) for (tl in tail) combos += h + tl
                val rest = (head + tail).filter { it !in combos }
                return (combos + rest).take(80)
            }
            return querySingle(parts.firstOrNull() ?: "")
        }
        return querySingle(buffer)
    }

    private fun querySingle(buffer: String): List<String> {
        if (buffer.isEmpty()) return emptyList()
        data class Scored(val ch: String, val score: Double)
        val out = ArrayList<Scored>()
        entries.forEachIndexed { idx, e ->
            val m = min(buffer.length, e.seq.length)
            var mism = 0
            var wild = 0
            for (i in 0 until m) {
                if (buffer[i] == '0') wild++
                else if (buffer[i] != e.seq[i]) mism++
            }
            val lenDiff = abs(e.seq.length - buffer.length)
            if (mism * 10 + lenDiff <= 14) {
                // idx（词频序）进评分：常用字的 1~2 笔误差（50 分/笔）
                // 仍能排在靠后生僻字的精确匹配（idx/20，表尾约 200 分）之前，
                // 不再是「错一笔就沉到 80 名开外找不见」。
                val score = mism * 50.0 + wild * 15.0 + lenDiff * 25.0 + idx / 20.0
                out.add(Scored(e.ch, score))
            }
        }
        return out.sortedBy { it.score }.take(80).map { it.ch }
    }
}
