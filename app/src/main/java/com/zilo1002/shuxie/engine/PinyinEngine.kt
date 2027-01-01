package com.zilo1002.shuxie.engine

import kotlin.math.ln

/** 候选词。[consumed] 表示选它会消耗多少个输入字母（整句连拼时可能小于输入长度）。 */
data class Candidate(
    val word: String,
    val consumed: Int,
    val score: Double,
    val pinyin: String = ""
)

/** 模糊音开关。 */
data class FuzzySettings(
    val zhZ: Boolean = false,
    val chC: Boolean = false,
    val shS: Boolean = false,
    val nL: Boolean = false,
    val inIng: Boolean = false,
    val enEng: Boolean = false,
    val anAng: Boolean = false,
    val fH: Boolean = false
) {
    fun anyEnabled(): Boolean =
        zhZ || chC || shS || nL || inIng || enEng || anAng || fH
}

/** 个人词库对候选的调整：置顶、降权、删除、学习词频。 */
interface PersonalAdjuster {
    /** 返回附加分；返回 null 表示该词已被用户删除，不要出现。 */
    fun adjust(word: String, pinyin: String): Double?
    /** 用户自造词（拼音 -> 词），参与候选。 */
    fun userWords(pinyin: String): List<Pair<String, Int>>
    fun userWordsByInitials(initials: String): List<Pair<String, Int>>
}

object NoPersonal : PersonalAdjuster {
    override fun adjust(word: String, pinyin: String): Double? = 0.0
    override fun userWords(pinyin: String): List<Pair<String, Int>> = emptyList()
    override fun userWordsByInitials(initials: String): List<Pair<String, Int>> = emptyList()
}

/**
 * 拼音候选引擎：精确词、整句连拼（DP 切分）、简拼、模糊音、补全、容错。
 * 纯逻辑，无 Android 依赖，可单元测试。
 */
class PinyinEngine(
    private val lexicon: Lexicon,
    private val personal: PersonalAdjuster = NoPersonal
) {
    /**
     * 把输入切成音节序列（DP，优先音节数少、每段都是合法音节）。
     * 末尾允许一个不完整音节（某个合法音节的前缀），用 [Segmentation.partial] 表示。
     */
    data class Segmentation(val syllables: List<String>, val partial: String)

    fun segment(input: String): Segmentation {
        val n = input.length
        // dp[i] = 前 i 个字母的最优切分（音节数越少越好）
        val dp = arrayOfNulls<List<String>>(n + 1)
        dp[0] = emptyList()
        for (i in 1..n) {
            var best: List<String>? = null
            for (len in 1..minOf(6, i)) {
                val prev = dp[i - len] ?: continue
                val syl = input.substring(i - len, i)
                if (syl in lexicon.syllables) {
                    val cand = prev + syl
                    if (best == null || cand.size < best.size) best = cand
                }
            }
            dp[i] = best
        }
        if (dp[n] != null) return Segmentation(dp[n]!!, "")
        // 找最长的可切分前缀，剩余作 partial
        for (i in n - 1 downTo 0) {
            val pre = dp[i] ?: continue
            val rest = input.substring(i)
            if (lexicon.syllables.any { it.startsWith(rest) }) {
                return Segmentation(pre, rest)
            }
        }
        return Segmentation(emptyList(), input)
    }

    /** 生成候选。输入为小写字母（可含 v 表示 ü）。 */
    fun candidates(
        rawInput: String,
        fuzzy: FuzzySettings = FuzzySettings(),
        limit: Int = 60
    ): List<Candidate> {
        val input = rawInput.lowercase().filter { it in 'a'..'z' }
        if (input.isEmpty()) return emptyList()
        val pool = LinkedHashMap<String, Candidate>()

        fun offer(word: String, consumed: Int, baseScore: Double, pinyin: String) {
            if (word.isEmpty()) return
            val adj = personal.adjust(word, pinyin) ?: return
            val score = baseScore + adj
            val old = pool[word]
            if (old == null || score > old.score) {
                pool[word] = Candidate(word, consumed, score, pinyin)
            }
        }

        // 1. 精确整词 + 用户词
        for (e in lexicon.exact(input)) {
            offer(e.word, input.length, Lexicon.score(e.freq) + 6.0, e.pinyin)
        }
        for ((w, f) in personal.userWords(input)) {
            offer(w, input.length, Lexicon.score(f) + 9.0, input)
        }

        // 2. 整句连拼：DP 在词库上切分整串，取最优组合
        sentenceCandidates(input).forEach { offer(it.word, it.consumed, it.score, it.pinyin) }

        // 3. 简拼：输入全部是声母首字母时，按首字母索引
        if (input.length >= 2) {
            for (e in lexicon.byInitials(input)) {
                offer(e.word, input.length, Lexicon.score(e.freq) + 2.0, e.pinyin)
            }
            for ((w, f) in personal.userWordsByInitials(input)) {
                offer(w, input.length, Lexicon.score(f) + 6.0, input)
            }
        }

        // 4. 补全：更长的词
        for (e in lexicon.completions(input, 30)) {
            offer(e.word, input.length, Lexicon.score(e.freq) - 1.0, e.pinyin)
        }

        // 5. 模糊音变体
        if (fuzzy.anyEnabled()) {
            for (variant in fuzzyVariants(input, fuzzy)) {
                for (e in lexicon.exact(variant)) {
                    offer(e.word, input.length, Lexicon.score(e.freq) + 3.0, e.pinyin)
                }
                sentenceCandidates(variant).take(5).forEach {
                    offer(it.word, input.length, it.score - 2.0, it.pinyin)
                }
            }
        }

        // 6. 容错：相邻字母打颠倒
        if (pool.size < 5 && input.length >= 3) {
            for (i in 0 until input.length - 1) {
                val swapped = input.substring(0, i) + input[i + 1] + input[i] +
                    input.substring(i + 2)
                for (e in lexicon.exact(swapped)) {
                    offer(e.word, input.length, Lexicon.score(e.freq) + 1.0, e.pinyin)
                }
            }
        }

        return pool.values.sortedByDescending { it.score }.take(limit)
    }

    /**
     * 整句连拼：用词库词对整串做 DP 切分，返回最优整句候选与“首词”候选。
     * 首词候选 consumed < 输入长度，选后剩余拼音继续组字。
     */
    fun sentenceCandidates(input: String): List<Candidate> {
        val n = input.length
        if (n < 4) return emptyList()
        // best[i] = 前 i 个字母的最优 (分数, 词序列)
        val bestScore = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val bestWords = arrayOfNulls<List<String>>(n + 1)
        bestScore[0] = 0.0
        bestWords[0] = emptyList()
        for (i in 0 until n) {
            if (bestWords[i] == null) continue
            // 词的拼音长度上限：5 字词约 25 字母
            for (len in 2..minOf(25, n - i)) {
                val sub = input.substring(i, i + len)
                val hits = lexicon.exact(sub)
                if (hits.isEmpty()) continue
                val top = hits.first()
                // 每多切一刀罚分，鼓励长词
                val s = bestScore[i] + Lexicon.score(top.freq) - 2.5
                if (s > bestScore[i + len]) {
                    bestScore[i + len] = s
                    bestWords[i + len] = bestWords[i]!! + top.word
                }
            }
            // 单字兜底
            for (len in 1..minOf(6, n - i)) {
                val sub = input.substring(i, i + len)
                val hits = lexicon.exact(sub).filter { it.word.length == 1 }
                if (hits.isEmpty()) continue
                val top = hits.first()
                val s = bestScore[i] + Lexicon.score(top.freq) * 0.6 - 3.5
                if (s > bestScore[i + len]) {
                    bestScore[i + len] = s
                    bestWords[i + len] = bestWords[i]!! + top.word
                }
            }
        }
        val out = ArrayList<Candidate>()
        val full = bestWords[n]
        if (full != null && full.size >= 2) {
            out += Candidate(full.joinToString(""), n, bestScore[n] + 5.0, input)
        }
        // 首词候选：最长前缀词
        for (len in minOf(20, n - 1) downTo 3) {
            val sub = input.substring(0, len)
            val hits = lexicon.exact(sub)
            if (hits.isNotEmpty()) {
                val top = hits.first()
                out += Candidate(top.word, len, Lexicon.score(top.freq) + 1.0, sub)
                break
            }
        }
        return out
    }

    /**
     * 九键候选：digits 为 2-9 数字串。
     * 精确词 + 前缀补全（输入中途）+ 数字串连拼切分，三路一起给候选；
     * 只查精确词会在打字中途（如 nihao 打到 644）候选为空，只剩数字组字。
     */
    fun t9Candidates(digits: String, limit: Int = 60): List<Candidate> {
        if (digits.isEmpty() || digits.any { it !in '2'..'9' }) return emptyList()
        val pool = LinkedHashMap<String, Candidate>()
        fun offer(word: String, consumed: Int, baseScore: Double, pinyin: String) {
            if (word.isEmpty()) return
            val adj = personal.adjust(word, pinyin) ?: return
            val score = baseScore + adj
            val old = pool[word]
            if (old == null || score > old.score) {
                pool[word] = Candidate(word, consumed, score, pinyin)
            }
        }
        // 1. 精确整词
        for (e in lexicon.byT9(digits)) {
            offer(e.word, digits.length, Lexicon.score(e.freq) + 6.0, e.pinyin)
        }
        // 2. 前缀补全：更长的词，九键码以 digits 开头；码越长罚分越多
        for (e in lexicon.t9Completions(digits, 60)) {
            val extra = Lexicon.t9Code(e.pinyin).length - digits.length
            offer(e.word, digits.length, Lexicon.score(e.freq) + 2.5 - extra * 0.8, e.pinyin)
        }
        // 3. 连拼切分：数字串切成几段精确词，整句候选 + 首词候选
        t9SentenceCandidates(digits).forEach {
            offer(it.word, it.consumed, it.score, it.pinyin)
        }
        return pool.values.sortedByDescending { it.score }.take(limit)
    }

    /** 九键连拼：DP 把数字串切成精确词段，返回整句候选与首词候选。 */
    fun t9SentenceCandidates(digits: String): List<Candidate> {
        val n = digits.length
        if (n < 4) return emptyList()
        val bestScore = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val bestWords = arrayOfNulls<List<Pair<String, String>>>(n + 1)
        bestScore[0] = 0.0
        bestWords[0] = emptyList()
        for (i in 0 until n) {
            val prev = bestWords[i] ?: continue
            for (len in 2..minOf(16, n - i)) {
                val hits = lexicon.byT9(digits.substring(i, i + len))
                if (hits.isEmpty()) continue
                val top = hits.first()
                // 切分计分必须打折：多段常见字分数相加会虚高，
                // 否则 xin+ni+huo 这类拼凑会压过「中国」这样的精确整词。
                val s = bestScore[i] + Lexicon.score(top.freq) * 0.55 - 4.0
                if (s > bestScore[i + len]) {
                    bestScore[i + len] = s
                    bestWords[i + len] = prev + (top.word to top.pinyin)
                }
            }
        }
        val out = ArrayList<Candidate>()
        val full = bestWords[n]
        if (full != null && full.size >= 2) {
            out += Candidate(
                full.joinToString("") { it.first }, n, bestScore[n] + 3.0,
                full.joinToString("") { it.second }
            )
        }
        // 首词候选：最长前缀段（选后剩余数字继续组字）
        for (len in minOf(16, n - 1) downTo 2) {
            val hits = lexicon.byT9(digits.substring(0, len))
            if (hits.isNotEmpty()) {
                val top = hits.first()
                // 首词只消耗部分数字，排序必须低于整串精确词，
                // 否则「你」会压过打完 64426 的「你好」。
                out += Candidate(
                    top.word, len, Lexicon.score(top.freq) * 0.8 - 2.0, top.pinyin
                )
                break
            }
        }
        return out
    }

    /** 按模糊音规则生成变体拼音（最多 24 个）。 */
    fun fuzzyVariants(input: String, fuzzy: FuzzySettings): List<String> {
        val rules = ArrayList<Pair<String, String>>()
        if (fuzzy.zhZ) { rules += "zh" to "z"; rules += "z" to "zh" }
        if (fuzzy.chC) { rules += "ch" to "c"; rules += "c" to "ch" }
        if (fuzzy.shS) { rules += "sh" to "s"; rules += "s" to "sh" }
        if (fuzzy.nL) { rules += "n" to "l"; rules += "l" to "n" }
        if (fuzzy.inIng) { rules += "ing" to "in"; rules += "in" to "ing" }
        if (fuzzy.enEng) { rules += "eng" to "en"; rules += "en" to "eng" }
        if (fuzzy.anAng) { rules += "ang" to "an"; rules += "an" to "ang" }
        if (fuzzy.fH) { rules += "f" to "h"; rules += "h" to "f" }

        val out = LinkedHashSet<String>()
        // 单处替换
        for ((from, to) in rules) {
            var idx = input.indexOf(from)
            while (idx >= 0 && out.size < 24) {
                // 避免把 zh 里的 z 再单独替换造成 zz 之类
                val variant = input.substring(0, idx) + to + input.substring(idx + from.length)
                if (variant != input) out += variant
                idx = input.indexOf(from, idx + 1)
            }
        }
        // 全串替换（整串都是模糊音时）
        for ((from, to) in rules) {
            if (input.contains(from) && out.size < 24) {
                out += input.replace(from, to)
            }
        }
        out.remove(input)
        return out.toList()
    }

    companion object {
        fun logScore(freq: Int): Double = ln(freq.toDouble() + 1.0)
    }
}

/**
 * 九键按键状态规则（纯逻辑，可单元测试；IME 服务层按此执行）：
 * 点按数字键进组合态出候选，绝不直接上屏数字；
 * 长按数字键才上屏数字本身，并清空当前组合。
 */
object T9Input {
    data class Result(val composing: String, val commit: String = "")

    fun onDigit(composing: String, digit: Char): Result =
        if (digit in '2'..'9') Result(composing + digit) else Result(composing)

    fun onBackspace(composing: String): Result = Result(composing.dropLast(1))

    fun onLongPressDigit(digit: Char): Result = Result("", digit.toString())

    /** 空格：有候选选第一个；无候选且无组合时上屏空格；有组合无候选时不吞字、不上屏数字串。 */
    fun onSpace(composing: String, candidates: List<Candidate>): Result = when {
        candidates.isNotEmpty() && composing.isNotEmpty() -> {
            val cand = candidates[0]
            Result(composing.drop(cand.consumed.coerceIn(0, composing.length)), cand.word)
        }
        composing.isEmpty() -> Result("", " ")
        else -> Result(composing)
    }
}
