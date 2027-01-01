package com.zilo1002.shuxie.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlin.math.ln

/** 一条词库记录：拼音（无声调，ü 写作 v）、词、词频。 */
data class LexEntry(val pinyin: String, val word: String, val freq: Int)

/**
 * 离线词库。数据来源与许可见 docs/DATA_SOURCES.md。
 * 索引：精确拼音、拼音前缀（排序键二分）、首字母（简拼）、九键数字串。
 */
class Lexicon private constructor(
    val entries: List<LexEntry>,
    val syllables: Set<String>
) {
    private val byPinyin: Map<String, List<LexEntry>>
    private val sortedPinyins: List<String>
    private val byInitials: Map<String, List<LexEntry>>
    private val byT9: Map<String, List<LexEntry>>
    private val sortedT9Codes: List<String>

    init {
        byPinyin = entries.groupBy { it.pinyin }
            .mapValues { (_, v) -> v.sortedByDescending { it.freq } }
        sortedPinyins = byPinyin.keys.sorted()
        // 首字母/九键码按拼音缓存：不同拼音数远少于词条数，避免逐条重复切分
        val initialsCache = HashMap<String, String>()
        val t9Cache = HashMap<String, String>()
        byInitials = entries.groupBy { initialsCache.getOrPut(it.pinyin) { initialsOf(it.pinyin) } }
            .mapValues { (_, v) -> v.sortedByDescending { it.freq }.take(60) }
        byT9 = entries.groupBy { t9Cache.getOrPut(it.pinyin) { t9Code(it.pinyin) } }
            .mapValues { (_, v) -> v.sortedByDescending { it.freq }.take(80) }
        sortedT9Codes = byT9.keys.sorted()
    }

    fun exact(pinyin: String): List<LexEntry> = byPinyin[pinyin].orEmpty()

    /** 拼音以 [prefix] 开头、且更长的词（补全候选）。 */
    fun completions(prefix: String, limit: Int = 40): List<LexEntry> {
        if (prefix.isEmpty()) return emptyList()
        var lo = sortedPinyins.binarySearch(prefix)
        if (lo < 0) lo = -lo - 1
        val out = ArrayList<LexEntry>()
        var i = lo
        while (i < sortedPinyins.size && out.size < limit * 3) {
            val py = sortedPinyins[i]
            if (!py.startsWith(prefix)) break
            if (py.length > prefix.length) out += byPinyin[py].orEmpty().take(3)
            i++
        }
        return out.sortedByDescending { it.freq }.take(limit)
    }

    fun byInitials(initials: String): List<LexEntry> = byInitials[initials].orEmpty()

    /**
     * 拼音以 [prefix] 开头的全部词条（按词频降序，最多 [limit] 条）。
     * 九键音节筛选锁定首音节后，用它找「拼音以锁定音节开头」的词，
     * 再按九键码过滤；靠排序拼音二分定位，不全表扫描。
     */
    fun pinyinPrefixEntries(prefix: String, limit: Int = 2000): List<LexEntry> {
        if (prefix.isEmpty()) return emptyList()
        var lo = sortedPinyins.binarySearch(prefix)
        if (lo < 0) lo = -lo - 1
        val out = ArrayList<LexEntry>()
        var i = lo
        while (i < sortedPinyins.size && out.size < limit * 2) {
            val py = sortedPinyins[i]
            if (!py.startsWith(prefix)) break
            out += byPinyin[py].orEmpty()
            i++
        }
        return out.sortedByDescending { it.freq }.take(limit)
    }

    fun byT9(digits: String): List<LexEntry> = byT9[digits].orEmpty()

    /**
     * 九键码以 [digits] 开头、且更长的词（输入中途的补全候选）。
     * 九键打字中途数字串往往没有精确词（如 nihao 打到 644 时），
     * 必须靠前缀补全给候选，否则候选栏为空、只剩数字组字。
     */
    fun t9Completions(digits: String, limit: Int = 60): List<LexEntry> {
        if (digits.isEmpty()) return emptyList()
        var lo = sortedT9Codes.binarySearch(digits)
        if (lo < 0) lo = -lo - 1
        val out = ArrayList<LexEntry>()
        var i = lo
        while (i < sortedT9Codes.size && out.size < limit * 4) {
            val code = sortedT9Codes[i]
            if (!code.startsWith(digits)) break
            if (code.length > digits.length) out += byT9[code].orEmpty().take(3)
            i++
        }
        return out.sortedByDescending { it.freq }.take(limit)
    }

    /** 把无空格拼音切成音节（贪心最长匹配，仅用于算首字母）。 */
    fun splitSyllables(pinyin: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < pinyin.length) {
            var matched: String? = null
            val maxLen = minOf(6, pinyin.length - i)
            for (len in maxLen downTo 1) {
                val s = pinyin.substring(i, i + len)
                if (s in syllables) { matched = s; break }
            }
            if (matched == null) {
                out += pinyin.substring(i)
                break
            }
            out += matched
            i += matched.length
        }
        return out
    }

    fun initialsOf(pinyin: String): String =
        splitSyllables(pinyin).joinToString("") { it.take(1) }

    companion object {
        private val T9 = mapOf(
            'a' to '2', 'b' to '2', 'c' to '2',
            'd' to '3', 'e' to '3', 'f' to '3',
            'g' to '4', 'h' to '4', 'i' to '4',
            'j' to '5', 'k' to '5', 'l' to '5',
            'm' to '6', 'n' to '6', 'o' to '6',
            'p' to '7', 'q' to '7', 'r' to '7', 's' to '7',
            't' to '8', 'u' to '8', 'v' to '8',
            'w' to '9', 'x' to '9', 'y' to '9', 'z' to '9'
        )

        fun t9Code(pinyin: String): String {
            val sb = StringBuilder(pinyin.length)
            for (c in pinyin) sb.append(T9[c] ?: c)
            return sb.toString()
        }

        fun score(freq: Int): Double = ln(freq.toDouble() + 1.0)

        /** 从 assets 的 lexicon.tsv + boost.tsv + syllables.txt 构建。 */
        fun load(lexiconStream: InputStream, boost: InputStream?, syllableText: String): Lexicon {
            val map = HashMap<Pair<String, String>, Int>()
            fun readInto(reader: BufferedReader) {
                reader.forEachLine { line ->
                    // 手工切 tab，避免每行 split 分配数组（10 万行量级）
                    val t1 = line.indexOf('\t')
                    if (t1 <= 0) return@forEachLine
                    val t2 = line.indexOf('\t', t1 + 1)
                    if (t2 <= t1) return@forEachLine
                    val freq = line.substring(t2 + 1).trim().toIntOrNull()
                        ?: return@forEachLine
                    val key = line.substring(0, t1) to line.substring(t1 + 1, t2)
                    val old = map[key]
                    if (old == null || freq > old) map[key] = freq
                }
            }
            // 自动识别 gzip 或纯文本
            val pushback = java.io.PushbackInputStream(lexiconStream, 2)
            val magic = ByteArray(2)
            val read = pushback.read(magic)
            if (read > 0) pushback.unread(magic, 0, read)
            val stream: InputStream =
                if (read == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
                    GZIPInputStream(pushback)
                } else pushback
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
                .use { readInto(it) }
            if (boost != null) {
                BufferedReader(InputStreamReader(boost, Charsets.UTF_8)).use { readInto(it) }
            }
            val entries = map.entries.map { (k, f) -> LexEntry(k.first, k.second, f) }
            val syllables = syllableText.lineSequence().map { it.trim() }
                .filter { it.isNotEmpty() }.toSet()
            return Lexicon(entries, syllables)
        }

        /** 单元测试用：直接用内存数据构建。 */
        fun of(entries: List<LexEntry>, syllables: Set<String>): Lexicon =
            Lexicon(entries, syllables)
    }
}
