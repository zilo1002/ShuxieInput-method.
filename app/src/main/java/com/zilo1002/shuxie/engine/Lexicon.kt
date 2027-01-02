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
    // 单字全量索引（不截断）：生僻字也要可达，常用在前、生僻在后。
    // byT9 每码只留 80 条会把生僻单字截掉，单字另建索引绕开截断。
    private val singlesByPinyin: Map<String, List<LexEntry>>
    private val singlesByT9: Map<String, List<LexEntry>>
    // 全部音节的九键码（去重、按码长降序），加载时算一次：九键多音节单字
    // 保底每次按键都要找数字串的前缀音节码，逐键重算全部音节码纯属浪费。
    private val syllableT9CodesDesc: List<String>
    private val byFreqDesc: List<LexEntry>

    init {
        // 词条按词频降序排一次，三组索引 groupBy 后天然保持词频序，
        // 不再每组重复排序（词库扩到 16.8 万条后加载时间的主要来源）。
        val byFreq = entries.sortedByDescending { it.freq }
        byFreqDesc = byFreq
        byPinyin = byFreq.groupBy { it.pinyin }
        sortedPinyins = byPinyin.keys.sorted()
        // 首字母/九键码按拼音缓存：不同拼音数远少于词条数，避免逐条重复切分
        val initialsCache = HashMap<String, String>()
        val t9Cache = HashMap<String, String>()
        byInitials = byFreq.groupBy {
            initialsCache.getOrPut(it.pinyin + "/" + charCount(it.word)) {
                initialsOf(it.pinyin, charCount(it.word))
            }
        }.mapValues { (_, v) -> v.take(60) }
        byT9 = byFreq.groupBy { t9Cache.getOrPut(it.pinyin) { t9Code(it.pinyin) } }
            .mapValues { (_, v) -> v.take(80) }
        sortedT9Codes = byT9.keys.sorted()
        val singles = byFreq.filter { charCount(it.word) == 1 }
        singlesByPinyin = singles.groupBy { it.pinyin }
        singlesByT9 = singles.groupBy { t9Cache.getOrPut(it.pinyin) { t9Code(it.pinyin) } }
        syllableT9CodesDesc = syllables.map { t9Code(it) }.distinct()
            .sortedByDescending { it.length }
    }

    /** 某音节的全部单字（词频降序，不截断），含生僻字。 */
    fun singleChars(pinyin: String): List<LexEntry> = singlesByPinyin[pinyin].orEmpty()

    /** 九键码对应的全部单字（词频降序，不截断），含生僻字。 */
    fun singleCharsByT9(digits: String): List<LexEntry> =
        singlesByT9[digits].orEmpty()

    /** 中文联想：以刚上屏词为前缀的词条（词频序、去重、排除自身），见 AssociationLogic。 */
    fun wordsWithPrefix(prefix: String, limit: Int = 12): List<String> =
        AssociationLogic.nextWords(prefix, byFreqDesc.map { it.word }, limit)

    /** 数字串的全部前缀音节码（码长降序；直接来自加载时预计算表，逐键不重算）。 */
    fun t9PrefixCodes(digits: String): List<String> =
        syllableT9CodesDesc.filter { it.length <= digits.length && digits.startsWith(it) }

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

    /**
     * 按字数切音节算首字母（简拼索引）：西安 xian 必须切成 xi+an（首字母 xa），
     * 贪心最长匹配会切成一个音节 xian，简拼 xa 就找不到西安。
     * 能切成恰好 [charCount] 个音节时用该切分，否则退回贪心。
     */
    /**
     * 把拼音切成恰好 [charCount] 个音节（组字区显示用）：
     * 西安 xian 显示 xi'an 而不是一整段 xian，方案 fangan 显示 fang'an。
     * 切不出来返回 null。
     */
    fun segmentExact(pinyin: String, charCount: Int): List<String>? {
        if (charCount <= 0) return null
        val n = pinyin.length
        val dp = Array(n + 1) { arrayOfNulls<List<String>>(charCount + 1) }
        dp[0][0] = emptyList()
        for (i in 0 until n) {
            for (k in 0 until charCount) {
                val cur = dp[i][k] ?: continue
                // 长音节优先：fang'an 优先于 fan'gan（同为 2 段时先到先得）
                for (len in minOf(6, n - i) downTo 1) {
                    val syl = pinyin.substring(i, i + len)
                    if (syl in syllables && dp[i + len][k + 1] == null) {
                        dp[i + len][k + 1] = cur + syl
                    }
                }
            }
        }
        return dp[n][charCount]
    }

    fun initialsOf(pinyin: String, charCount: Int): String {
        if (charCount <= 1) return pinyin.take(1)
        // 贪心切分音节数已等于字数时直接用，避免逐词 DP 拖慢词库加载
        val greedy = splitSyllables(pinyin)
        if (greedy.size == charCount) {
            return greedy.joinToString("") { it.take(1) }
        }
        // dp[i][k] = 前 i 个字母切成 k 个音节的首字母串
        val n = pinyin.length
        val dp = Array(n + 1) { arrayOfNulls<String>(charCount + 1) }
        dp[0][0] = ""
        for (i in 0 until n) {
            for (k in 0 until charCount) {
                val cur = dp[i][k] ?: continue
                for (len in 1..minOf(6, n - i)) {
                    val syl = pinyin.substring(i, i + len)
                    if (syl in syllables && dp[i + len][k + 1] == null) {
                        dp[i + len][k + 1] = cur + syl[0]
                    }
                }
            }
        }
        return dp[n][charCount] ?: initialsOf(pinyin)
    }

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

        /** 字数（码点数）：扩展区生僻字是代理对，String.length 为 2 也算单字。 */
        fun charCount(word: String): Int =
            word.codePointCount(0, word.length)

        /**
         * 从 assets 构建：lexicon.tsv + cedict.tsv（CC-CEDICT 派生，CC BY-SA 4.0，
         * 单独文件隔离许可）+ unihan.tsv（Unihan 单字读音）+ boost.tsv + syllables.txt。
         */
        fun load(
            lexiconStream: InputStream,
            boost: InputStream?,
            syllableText: String,
            cedictStream: InputStream? = null,
            unihanStream: InputStream? = null
        ): Lexicon {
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
            if (cedictStream != null) {
                BufferedReader(InputStreamReader(cedictStream, Charsets.UTF_8))
                    .use { readInto(it) }
            }
            if (unihanStream != null) {
                // Unihan 单字读音补充（生僻字，词频 1，排序靠后）
                BufferedReader(InputStreamReader(unihanStream, Charsets.UTF_8))
                    .use { readInto(it) }
            }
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
