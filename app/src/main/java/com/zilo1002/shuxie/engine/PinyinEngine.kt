package com.zilo1002.shuxie.engine

import kotlin.math.ln

/** 候选词。[consumed] 表示选它会消耗多少个输入字母（整句连拼时可能小于输入长度）。 */
data class Candidate(
    val word: String,
    val consumed: Int,
    val score: Double,
    val pinyin: String = ""
)

/** 展开候选面板的分段渲染口径（纯逻辑）：九键多音节单字保底后候选
 * 可达两千多条（数字串前缀码命中多个音节、每个音节单字数百），展开时
 * 一次性逐个建 View 会冻住键盘；面板首段只渲一段行数，点「加载更多」
 * 再往下追加——全部候选仍可达、单字不截断，只把建 View 的量摊开。 */
object CandidatePaging {
    const val ROWS_PER_CHUNK = 48

    fun nextRenderedRows(current: Int, totalRows: Int): Int {
        val start = current.coerceIn(0, totalRows.coerceAtLeast(0))
        return minOf(totalRows.coerceAtLeast(0), start + ROWS_PER_CHUNK)
    }
}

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
    /** 中文联想：转发词库前缀查询（见 AssociationLogic）。 */
    fun wordsWithPrefix(prefix: String, limit: Int = 12): List<String> =
        lexicon.wordsWithPrefix(prefix, limit)

    /**
     * 把输入切成音节序列（DP，优先音节数少、每段都是合法音节）。
     * 末尾允许一个不完整音节（某个合法音节的前缀），用 [Segmentation.partial] 表示。
     */
    data class Segmentation(val syllables: List<String>, val partial: String)

    /** 九键组字拼音显示的一段：[locked] 为用户点选锁定的音节，[digitLength] 对应数字位数。 */
    data class T9DisplayPart(val text: String, val locked: Boolean, val digitLength: Int)

    /**
     * 九键组字拼音显示（搜狗惯例）：显示与已打数字串匹配的最佳切分拼音，
     * 如 23744 -> ce'shi、64426 -> ni'hao，绝不显示原始数字串。
     * 切分跟随当前首选候选的读音（候选变、拼音行实时变），但只截取到
     * 已打位数——预测的后半截不冒充已输入；已锁定音节单独标记，
     * 与未锁定段视觉区分。无候选可用时按音节表对数字串做最佳切分兜底，
     * 实在切不出的尾巴才原样显示数字（无匹配音节时不编造拼音）。
     */
    fun t9DisplayParts(
        digits: String,
        locked: List<String> = emptyList(),
        candidates: List<Candidate> = emptyList(),
        separators: Set<Int> = emptySet(),
        editStart: Int = -1,
        editEnd: Int = -1
    ): List<T9DisplayPart> {
        if (digits.isEmpty()) return emptyList()
        // 点段修改中：按被编辑段的边界钉住切分——锁定段只保留完全在编辑段
        // 之前的，前段与后段各自独立切分，编辑段独占一段；不跟随首选候选
        // 重排。否则每次按键后按新首选重切会移动该段起止位置，替换落到
        // 错误数字上、尾巴拼音被改写或丢失（长句实机复现的根因之一）。
        if (editStart >= 0) {
            val es = editStart.coerceIn(0, digits.length)
            val ee = editEnd.coerceIn(es, digits.length)
            val effLocked = ArrayList<String>()
            var acc = 0
            for (syl in locked) {
                val cl = Lexicon.t9Code(syl).length
                if (acc + cl > es) break
                effLocked += syl
                acc += cl
            }
            val parts = ArrayList<T9DisplayPart>()
            effLocked.forEach {
                parts += T9DisplayPart(it, true, Lexicon.t9Code(it).length)
            }
            if (es > acc) parts += t9FallbackParts(digits.substring(acc, es))
            if (ee > es) {
                val segText = t9FallbackParts(digits.substring(es, ee))
                    .joinToString("'") { it.text }
                parts += T9DisplayPart(segText, false, ee - es)
            }
            if (digits.length > ee) parts += t9FallbackParts(digits.substring(ee))
            return parts
        }
        val lockedParts = locked.map { T9DisplayPart(it, true, it.length) }
        val lockedLen = T9Filter.lockedCodeLength(locked).coerceAtMost(digits.length)
        val remaining = digits.drop(lockedLen)
        if (remaining.isEmpty()) return lockedParts
        val lockedPinyin = locked.joinToString("")
        // 跟随首选：取第一个消耗全部数字、读音与数字串匹配的候选
        val top = candidates.firstOrNull { cand ->
            cand.consumed >= digits.length && cand.pinyin.isNotEmpty() &&
                cand.pinyin.startsWith(lockedPinyin) &&
                Lexicon.t9Code(cand.pinyin).startsWith(digits)
        }
        if (top != null) {
            val restPinyin = top.pinyin.drop(lockedPinyin.length)
                .take(remaining.length)
            if (restPinyin.isNotEmpty() &&
                Lexicon.t9Code(restPinyin) == remaining.take(restPinyin.length)
            ) {
                val validSeps = separators
                    .filter { it in (lockedLen + 1) until digits.length }
                    .map { it - lockedLen }.sorted()
                val slices = if (validSeps.isEmpty() ||
                    restPinyin.length < remaining.length
                ) {
                    listOf(restPinyin)
                } else {
                    val bounds = listOf(0) + validSeps + listOf(restPinyin.length)
                    bounds.zipWithNext { a, b -> restPinyin.substring(a, b) }
                }
                val parts = ArrayList<T9DisplayPart>()
                for (slice in slices) {
                    val seg = segment(slice)
                    val pieces = seg.syllables +
                        listOf(seg.partial).filter { it.isNotEmpty() }
                    if (pieces.joinToString("") == slice) {
                        pieces.forEach { parts += T9DisplayPart(it, false, it.length) }
                    } else {
                        parts += T9DisplayPart(slice, false, slice.length)
                    }
                }
                // 候选读音比已打位数短（极少数）：剩余数字按音节表切分补齐
                val covered = parts.sumOf { it.digitLength }
                if (covered < remaining.length) {
                    parts += t9FallbackParts(remaining.drop(covered))
                }
                return lockedParts + parts
            }
        }
        return lockedParts + t9FallbackParts(remaining)
    }

    /** 无候选读音可用时，按音节表把数字串切成音节（覆盖最长、段数最少）。 */
    private fun t9FallbackParts(digits: String): List<T9DisplayPart> {
        val n = digits.length
        // dp[i] = 前 i 位数字的最佳切分（音节列表）
        val dp = arrayOfNulls<List<String>>(n + 1)
        dp[0] = emptyList()
        for (i in 1..n) {
            var best: List<String>? = null
            for (len in 1..minOf(6, i)) {
                val prev = dp[i - len] ?: continue
                val code = digits.substring(i - len, i)
                val syl = lexicon.syllables.filter {
                    it.length == len && Lexicon.t9Code(it) == code &&
                        (it.any { c -> c in "aeiouv" } || it.length == 1)
                }.maxByOrNull { lexicon.exact(it).firstOrNull()?.freq ?: 0 }
                    ?: continue
                val cand = prev + syl
                if (best == null || cand.size < best.size) best = cand
            }
            dp[i] = best
        }
        for (i in n downTo 0) {
            val pre = dp[i] ?: continue
            val parts = pre.map { T9DisplayPart(it, false, it.length) }.toMutableList()
            if (i < n) parts += T9DisplayPart(digits.substring(i), false, n - i)
            return parts
        }
        return listOf(T9DisplayPart(digits, false, n))
    }

    /** 九键组字拼音显示字符串，如 ce'shi。 */
    fun t9DisplayPinyin(
        digits: String,
        locked: List<String> = emptyList(),
        candidates: List<Candidate> = emptyList(),
        separators: Set<Int> = emptySet(),
        editStart: Int = -1,
        editEnd: Int = -1
    ): String = t9DisplayParts(digits, locked, candidates, separators, editStart, editEnd)
        .joinToString("'") { it.text }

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

    /**
     * 补全候选降权：已有消耗全部输入的整词/整句候选时，读音比输入更长
     * 的补全词（如 zheshinizuode 的「这是你做的时」）不许排到前面——
     * 用户已经打完这句，多出来的字是预测不是输入。打字中途无整词时
     * 补全照常在前（如 2374 的测试）。
     */
    /**
     * 单字保底：词组之后必须有单字可选（Lee 实机：bi ci 展开全是词组）。
     * 前 12 个候选里至少 3 个单字，不够就把最高分单字提到第 6/9/12 位（插入位置已计入先插入的单字），
     * 其余顺序不变；选单字后剩余拼音继续组字（consumed 为首段长度）。
     */
    fun ensureSingles(ranked: List<Candidate>): List<Candidate> {
        if (ranked.size <= 3) return ranked
        val singles = ranked.filter { Lexicon.charCount(it.word) == 1 }
        if (singles.isEmpty()) return ranked
        val head = ranked.take(12)
        val have = head.count { Lexicon.charCount(it.word) == 1 }
        if (have >= 3) return ranked
        val promote = singles.filter { it !in head }.take(3 - have)
        if (promote.isEmpty()) return ranked
        val rest = ranked.filter { it !in promote }
        val out = ArrayList<Candidate>()
        var pi = 0
        rest.forEachIndexed { idx, cand ->
            out += cand
            if ((idx == 4 || idx == 6 || idx == 8) && pi < promote.size) {
                out += promote[pi++]
            }
        }
        while (pi < promote.size) out += promote[pi++]
        return out
    }

    private fun demoteCompletions(
        pool: Collection<Candidate>,
        inputLength: Int
    ): List<Candidate> {
        val hasExact = pool.any {
            it.consumed >= inputLength && it.pinyin.length == inputLength
        }
        if (!hasExact) return pool.toList()
        return pool.map {
            when {
                // 补全多余字：预测不压整句
                it.consumed >= inputLength && it.pinyin.length > inputLength ->
                    // 补全罚分按多出的字母数算：只差一个 g 的「看环境」
                    // (kanhuanjin->kanhuanjing) 不该和多两个字的预测同罚
                    it.copy(
                        score = it.score -
                            minOf(7.0, 2.0 + (it.pinyin.length - inputLength) * 1.5)
                    )
                // 分段候选（只消耗前段）：整句/整词在前，分段在后，
                // 不许单个「这」压过「这是你做的」整句首选
                it.consumed < inputLength ->
                    it.copy(score = it.score - 2.2)
                else -> it
            }
        }
    }

    /** 生成候选。输入为小写字母（可含 v 表示 ü）。 */
    fun candidates(
        rawInput: String,
        fuzzy: FuzzySettings = FuzzySettings(),
        limit: Int = 60
    ): List<Candidate> {
        // 分词键插入的隔断（'）必须影响切分：xi'an 应出「西安」而不是「先」
        if (rawInput.contains('\'')) return separatedCandidates(rawInput.lowercase(), limit)
        // ü 的各种打法归一：u: / ü -> v（词库里 ü 写作 v）
        val normalized = rawInput.lowercase().replace("u:", "v").replace('ü', 'v')
        val input = normalized.filter { it in 'a'..'z' }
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
            // 多字整词加分：xian 时「西安」不能被一排高频单字挤出前列
            offer(
                e.word, input.length,
                Lexicon.score(e.freq) + 6.0 + (e.word.length - 1) * 1.5, e.pinyin
            )
        }
        for ((w, f) in personal.userWords(input)) {
            offer(w, input.length, Lexicon.score(f) + 9.0, input)
        }

        // 1b. ü 的 u 写法：nu/lu/nue/lue 也要能打女/绿/虐/略
        for (variant in uVariants(input)) {
            for (e in lexicon.exact(variant)) {
                offer(e.word, input.length, Lexicon.score(e.freq) + 5.0, e.pinyin)
            }
        }

        // 2. 整句连拼：DP 在词库上切分整串，取最优组合（多条切分路径）
        sentenceCandidates(input).forEach { offer(it.word, it.consumed, it.score, it.pinyin) }

        // 2b. 分段词候选：输入前段的整词（选后剩余拼音继续组字）。
        // 只给整句+首词时 haizini 只有两三个候选；孩子/海子/还/海 这类
        // 分段词必须多路召回，候选栏和展开面板才有得选。
        prefixCandidates(input).forEach { offer(it.word, it.consumed, it.score, it.pinyin) }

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
        for (e in lexicon.completions(input, 40)) {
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

        // 5b. 尾音节近似容错（不依赖模糊音开关）：in/ing、en/eng、an/ang
        // 差一位是最高频的打错（如想打看环境打成 kanhuanjin），整句与整词
        // 都要能召回正确词，罚分低于精确候选、不压过拼音全对的候选。
        for (variant in nearTailVariants(input)) {
            for (e in lexicon.exact(variant).take(3)) {
                offer(e.word, input.length, Lexicon.score(e.freq) + 2.0, e.pinyin)
            }
            sentenceCandidates(variant).take(3).forEach {
                offer(it.word, input.length, it.score - 2.5, it.pinyin)
            }
        }

        // 6. 容错：打错一位（换/漏/多/颠倒一个字母）也要出候选，
        // 如 nihap -> 你好。只在候选很少时生成编辑距离 1 的变体查精确词，
        // 变体数约 26*(2n+1)，n<=16 时千次内 map 查询，不拖慢打字。
        if (pool.size < 8 && input.length in 3..16) {
            for (variant in editOneVariants(input)) {
                for (e in lexicon.exact(variant).take(3)) {
                    offer(e.word, input.length, Lexicon.score(e.freq) + 3.0, e.pinyin)
                }
            }
        }

        // 先保单字再截断：分段单字衰减后可能掉出 limit，截断后再保就保不回来
        val ranked = ensureSingles(
            demoteCompletions(pool.values, input.length)
                .sortedByDescending { it.score }
        ).take(limit)
        // 单音节输入：该音节全部单字都要可达（展开候选里找得到），
        // 常用字已在前列，生僻字按词频排在后面补齐，不被 60 条上限截掉。
        if (lexicon.singleChars(input).isNotEmpty()) {
            val seen = ranked.map { it.word }.toSet()
            val rest = lexicon.singleChars(input)
                .filter { it.word !in seen }
                .map {
                    Candidate(
                        it.word, input.length,
                        Lexicon.score(it.freq) - 4.0, it.pinyin
                    )
                }
            if (rest.isNotEmpty()) return ranked + rest
        }
        // 多音节输入：首音节全部单字可达（与隔断/锁定路径同一保底）。
        // 只靠分段候选的 take(10) 与 60 条上限，打词组时常用单字（如
        // zhengli/zhengshang 的「整」）会被截出展开候选，表现为「有词组
        // 没有单独的字」。这里按词频补齐首音节全部单字并去重，consumed
        // 只消耗首音节，后面的拼音尾巴原样保留继续组字。
        val firstSyllable = segment(input).syllables.firstOrNull()
        if (firstSyllable != null && firstSyllable.length < input.length) {
            val seen = ranked.map { it.word }.toSet()
            val rest = lexicon.singleChars(firstSyllable)
                .filter { it.word !in seen }
                .map {
                    Candidate(
                        it.word, firstSyllable.length,
                        Lexicon.score(it.freq) - 4.0, it.pinyin
                    )
                }
            if (rest.isNotEmpty()) return ranked + rest
        }
        return ranked
    }

    /**
     * 组字区拼音切分显示：优先按首选候选的字数切（西安 xi'an、申请信
     * shen'qing'xin），候选对不上时退回普通音节切分。
     * 保证显示的拼音段与候选读音对应，不出现切分错位。
     */
    fun displaySyllables(input: String, top: Candidate?): List<String> {
        if (input.isEmpty()) return emptyList()
        if (top != null && top.pinyin.length == input.length &&
            top.word.length > 1
        ) {
            lexicon.segmentExact(input, top.word.length)?.let { return it }
        }
        val seg = segment(input)
        return seg.syllables + listOf(seg.partial).filter { it.isNotEmpty() }
    }

    /** ü 的 u 写法变体：nu->nv、lu->lv、nue->nve、lue->lve（及连拼中的对应段）。 */
    fun uVariants(input: String): List<String> {
        val out = LinkedHashSet<String>()
        for ((from, to) in listOf("nue" to "nve", "lue" to "lve", "nu" to "nv", "lu" to "lv")) {
            var idx = input.indexOf(from)
            while (idx >= 0) {
                out += input.substring(0, idx) + to + input.substring(idx + from.length)
                idx = input.indexOf(from, idx + 1)
            }
        }
        out.remove(input)
        return out.toList()
    }

    /** 编辑距离 1 的全部变体：删一位、换一位、插一位、相邻颠倒。 */
    fun editOneVariants(input: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (i in input.indices) {
            out += input.removeRange(i, i + 1)
            for (c in 'a'..'z') {
                if (c != input[i]) out += input.substring(0, i) + c + input.substring(i + 1)
            }
            if (i < input.length - 1) {
                out += input.substring(0, i) + input[i + 1] + input[i] +
                    input.substring(i + 2)
            }
        }
        for (i in 0..input.length) {
            for (c in 'a'..'z') out += input.substring(0, i) + c + input.substring(i)
        }
        out.remove(input)
        return out
    }

    /**
     * 分段词候选：输入每个前缀段的整词（消耗部分输入）+ 首音节单字。
     * 计分低于整句/整词、高于低频拼凑词，保证 haizini 前列是
     * 孩子你/孩子/海子/还/海 这类相关词，而不是候选只有两三个。
     */
    fun prefixCandidates(input: String): List<Candidate> {
        val n = input.length
        if (n < 3) return emptyList()
        val out = ArrayList<Candidate>()
        for (len in 2 until n) {
            // 长串里 2-3 字母的短前缀词（阿哥/避恶类）与整串无关，不占位
            if (len < 4 && n > 6) continue
            val sub = input.substring(0, len)
            for (e in lexicon.exact(sub).filter { it.word.length > 1 }.take(4)) {
                out += Candidate(
                    e.word, len,
                    Lexicon.score(e.freq) * 0.75 + len.toDouble() / n * 2.0 -
                        (n - len) * 0.2 + maxOf(0, n - len - 3) * 0.5, e.pinyin
                )
            }
        }
        // 首音节单字：打词组也要有单个字可选（选字后剩余拼音继续组字）。
        // 给足数量并抬分，保证进候选前列之后、展开里找得到。
        val first = segment(input).syllables.firstOrNull()
        if (first != null && first.length < n) {
            for (e in lexicon.singleChars(first).take(10)) {
                out += Candidate(
                    e.word, first.length,
                    Lexicon.score(e.freq) * 0.70 - maxOf(0, n - first.length - 2) * 0.55, e.pinyin
                )
            }
        }
        return out
    }

    /**
     * 整句连拼：用词库词对整串做 DP 切分，返回最优整句候选与“首词”候选。
     * 首词候选 consumed < 输入长度，选后剩余拼音继续组字。
     */
    fun sentenceCandidates(input: String): List<Candidate> {
        val n = input.length
        if (n < 4) return emptyList()
        // K-best DP：每个位置保留多条切分路径，只留最优一条时
        // haizini 只有「孩子你」一个整句候选，候选栏空空荡荡。
        data class Path(val score: Double, val words: List<String>)
        val best = Array(n + 1) { mutableListOf<Path>() }
        best[0] += Path(0.0, emptyList())
        for (i in 0 until n) {
            if (best[i].isEmpty()) continue
            for (len in 1..minOf(25, n - i)) {
                val sub = input.substring(i, i + len)
                val hits = lexicon.exact(sub)
                if (hits.isEmpty()) continue
                // 多字词取前 3 个同音词、单字取前 2 个，给切分留替代路径
                val options = hits.filter { it.word.length > 1 }.take(3) +
                    hits.filter { it.word.length == 1 }.take(6)
                for (top in options) {
                    val segScore = if (top.word.length == 1) {
                        Lexicon.score(top.freq) * 0.6 - WORD_PENALTY - 1.0
                    } else segmentScore(top)
                    for (path in best[i]) {
                        best[i + len] += Path(path.score + segScore, path.words + top.word)
                    }
                }
                best[i + len] = best[i + len]
                    .sortedByDescending { it.score }
                    .distinctBy { it.words }
                    .take(8)
                    .toMutableList()
            }
        }
        val out = ArrayList<Candidate>()
        best[n].filter { it.words.size >= 2 }.take(8).forEachIndexed { idx, path ->
            // 次选切分路径逐条降分，拼凑路径（还自溺类）不进前列；
            // 含「是/的/了」等虚词单字的拼凑（如 ceshi 的侧是/测是）再罚，
            // 有整词时不许压过整词与正常词组。
            val functionPenalty = path.words.count { it in FUNCTION_SINGLE_CHARS } * 8.0
            out += Candidate(
                path.words.joinToString(""), n,
                sentenceScore(path.score, path.words.size) - idx * 1.8 -
                    functionPenalty, input
            )
        }
        // 首词候选：最长前缀词。只消耗部分输入，排序低于整句/整词候选，
        // 否则打完整句时首选只剩第一个词。
        for (len in minOf(20, n - 1) downTo 3) {
            val sub = input.substring(0, len)
            val hits = lexicon.exact(sub)
            if (hits.isNotEmpty()) {
                val top = hits.first()
                out += Candidate(top.word, len, Lexicon.score(top.freq) * 0.75, sub)
                break
            }
        }
        return out
    }

    /**
     * 整句切分中一段的分数：ln(词频) 减去每词固定罚分，多字词再给长度奖励。
     * 罚分必须足够大：旧计分（每词只罚 2.5）下，把整句切成一串高频单字
     * （如「我西啊嗯去她法嗯」）总分反而最高，整句首选全是拼凑字。
     * 参数用 20 句日常句子拼音在真实词库上模拟调过（见 0.1.1.2 记录）。
     */
    private fun segmentScore(entry: LexEntry): Double =
        Lexicon.score(entry.freq) - WORD_PENALTY + (entry.word.length - 1) * WORD_LENGTH_BONUS

    /** 整句候选的最终分数：与精确整词（ln 词频 + 6）同一量级比较。 */
    private fun sentenceScore(dpScore: Double, wordCount: Int): Double =
        SENTENCE_BASE + dpScore / maxOf(1, wordCount)

    /**
     * 带分词隔断的候选（全键分词键）：按隔断切段，每段独立取词再组合；
     * 整串精确词若字数正好等于段数（如 xi'an 的「西安」）大幅加分，
     * 保证手动分词真的改变结果，而不是摆设。
     */
    fun separatedCandidates(rawInput: String, limit: Int = 60): List<Candidate> {
        val segments = rawInput.split('\'').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()
        if (segments.size == 1) return candidates(segments[0], limit = limit)
        val concat = segments.joinToString("")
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
        // 整串精确词：字数与段数一致说明切分正好对上，优先
        for (e in lexicon.exact(concat)) {
            val bonus = if (e.word.length == segments.size) 14.0 else 4.0
            offer(e.word, rawInput.length, Lexicon.score(e.freq) + bonus, concat)
        }
        // 逐段组合：每段取精确词（末段可补全），DP 拼整句
        var combos = listOf("" to 0.0)
        segments.forEachIndexed { index, seg ->
            val options = ArrayList<Pair<String, Double>>()
            for (e in lexicon.exact(seg).take(6)) {
                options += e.word to segmentScore(e)
            }
            sentenceCandidates(seg).take(2).forEach {
                options += it.word to (it.score - SENTENCE_BASE)
            }
            if (options.isEmpty() && index == segments.lastIndex) {
                for (e in lexicon.completions(seg, 10)) {
                    options += e.word to (segmentScore(e) - 2.0)
                }
            }
            if (options.isEmpty()) {
                // 某段无词：保留拼音本身占位，不让整串候选消失
                options += seg to -20.0
            }
            combos = combos.flatMap { (word, score) ->
                options.map { (w, s) -> (word + w) to (score + s) }
            }.sortedByDescending { it.second }.take(40)
        }
        for ((word, score) in combos) {
            offer(word, rawInput.length, sentenceScore(score, segments.size) + 6.0, concat)
        }
        // 首段候选：选后剩余段继续组字
        for (e in lexicon.exact(segments[0]).take(3)) {
            offer(
                e.word, segments[0].length + 1,
                Lexicon.score(e.freq) * 0.75, segments[0]
            )
        }
        val rankedSep = pool.values.sortedByDescending { it.score }.take(limit)
        // 首段全部单字可达（与普通路径同一保底，不被 limit 截掉）
        val seenSep = rankedSep.map { it.word }.toSet()
        val firstSingles = lexicon.singleChars(segments[0])
            .filter { it.word !in seenSep }
            .map {
                Candidate(
                    it.word, segments[0].length + 1,
                    Lexicon.score(it.freq) - 4.0, it.pinyin
                )
            }
        return rankedSep + firstSingles
    }

    /**
     * 九键音节筛选列的选项：当前未锁定段开头可能的音节。
     * 如打 64（ni/mi）时给出 mi、ni、m、n——完整音节在前，
     * 能继续拼的声母其次，独立单字母音节最后；全部返回，左列滚动到达。
     * [locked] 为已锁定音节，选项针对锁定之后剩余的数字。
     */
    fun t9SyllableOptions(digits: String, locked: List<String> = emptyList()): List<String> {
        val remaining = T9Filter.remainingDigits(digits, locked)
        if (remaining.isEmpty()) return locked.takeLast(1)
        val complete = lexicon.syllables.filter { syl ->
            val code = Lexicon.t9Code(syl)
            // 排除 ng 这类无元音的怪音节（单字母声母 m/n 除外），
            // 否则它会挤掉 mi/ni/m/n 这种真正能选的音节
            val hasVowel = syl.any { it in "aeiouv" }
            (hasVowel || syl.length == 1) &&
                code.length <= remaining.length && remaining.startsWith(code)
        }
        fun freqOf(syl: String): Int = lexicon.exact(syl).firstOrNull()?.freq ?: 0
        // 全部匹配音节都返回（左列可上下滚动到达），不固定截断 4 个。
        // 排序必须与 remaining 长度、与当前过滤结果都无关（实机反馈左侧拼音
        // 乱跳）：旧逻辑「恰好用完数字的音节置顶」，每多打一位数字整列重排。
        // 现只按——音节越长越靠前（完整音节比单字母声母优先）、词频降序、
        // 同频字母序——任意两个音节的相对顺序在任何过滤子集里都恒定，
        // 变长只能过滤掉后面的、绝不改已见顺序。
        return complete.sortedWith(
            compareByDescending<String> { it.length }
                .thenByDescending { freqOf(it) }
                .thenBy { it }
        )
    }

    /**
     * 九键候选：digits 为 2-9 数字串。
     * 精确词 + 前缀补全（输入中途）+ 数字串连拼切分，三路一起给候选；
     * 只查精确词会在打字中途（如 nihao 打到 644）候选为空，只剩数字组字。
     */
    fun t9Candidates(
        digits: String,
        limit: Int = 60,
        lockedSyllables: List<String> = emptyList(),
        separators: Set<Int> = emptySet()
    ): List<Candidate> {
        if (digits.isEmpty() || digits.any { it !in '2'..'9' }) return emptyList()
        // 分词键的隔断优先：按段组合候选
        val validSeparators = separators.filter { it in 1 until digits.length }.toSet()
        if (lockedSyllables.isNotEmpty()) {
            // 锁定与分词隔断并存时锁定优先：旧路径先走分词会把锁定整段丢弃、
            // 拿剩余数字从头重解，尾巴拼音被改写。隔断位置交给锁定路径处理
            // （锁定段内的作废，其余只作用于锁定后的尾巴）。
            return t9LockedCandidates(digits, lockedSyllables, limit, validSeparators)
        }
        if (validSeparators.isNotEmpty()) {
            return t9SeparatedCandidates(digits, validSeparators, limit)
        }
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
        // 1. 精确整词。九键数字串歧义大（4249464 既是 haizini 也是 haiying），
        // 精确加分不能太高，否则词频 108 的「海鹰」会排到「孩子你」后面第二位；
        // 加分随字数走，整句/分段相关词靠词频自然排到前面。
        for (e in lexicon.byT9(digits)) {
            offer(
                e.word, digits.length,
                Lexicon.score(e.freq) + 1.0 + e.word.length * 0.5, e.pinyin
            )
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
        // 4. 分段词候选：每个数字前缀段的整词（孩子/海子/还/海），
        // 与全键 prefixCandidates 同理，保证候选数量充足、相关词在前列。
        // 分段单字只按可能的第一个音节长度出（cheng'qi'fen'd 的首音节
        // 是 cheng 不是 bi/ci）：短前缀单字（24->比/此）分数必须随剩余
        // 位数与音节长度差大幅衰减，否则长串组字时无关单字压过整句
        // 候选（Lee 实机：cheng'qi'fen'd 候选全是比/别/此/被）。
        // 无元音音节（ng/hm 等）同样计入首音节长度，否则其单字在长串里出不来。
        val firstSylLens = lexicon.syllables
            .filter { syl ->
                val code = Lexicon.t9Code(syl)
                code.length in 2 until digits.length && digits.startsWith(code)
            }
            .map { it.length }.toSet()
        val maxFirstSylLen = firstSylLens.maxOrNull() ?: 0
        for (len in 2 until digits.length) {
            if (len in firstSylLens) {
                for (e in lexicon.singleCharsByT9(digits.substring(0, len)).take(8)) {
                    offer(
                        e.word, len,
                        Lexicon.score(e.freq) * 0.70 -
                            maxOf(0, digits.length - len - 2) * 0.55 -
                            (maxFirstSylLen - len) * 0.8,
                        e.pinyin
                    )
                }
            }
            if (len < 4 && digits.length > 6) continue
            for (e in lexicon.byT9(digits.substring(0, len))
                .filter { it.word.length > 1 }.take(4)) {
                offer(
                    e.word, len,
                    Lexicon.score(e.freq) * 0.75 +
                        len.toDouble() / digits.length * 2.0 -
                        (digits.length - len) * 0.2 +
                            maxOf(0, digits.length - len - 3) * 0.5,
                    e.pinyin
                )
            }
        }
        // 5. 尾音节差一位容错：末音节少打一位（如 jin 本想打 jing，
        // 九键少按一个 4）时，补一位数字的整句候选也要召回，
        // 否则 kan huan jin 只有看还仅/看还尽，看环境永远出不来。
        if (digits.length >= 6) {
            for (d in '2'..'9') {
                t9SentenceCandidates(digits + d).take(2).forEach {
                    offer(it.word, digits.length, it.score - 2.5, it.pinyin)
                }
            }
        }
        val ranked = ensureSingles(
            demoteCompletions(pool.values, digits.length)
                .sortedByDescending { it.score }
        ).take(limit)
        // 常规路径全空（如锁定/选词后剩下的尾巴数字切不出整词）：
        // 按显示切分（允许单字母音节）逐段组词兜底，不让尾巴只剩原始数字。
        if (ranked.isEmpty()) {
            val fb = t9FallbackSegmentCandidates(digits, validSeparators)
            if (fb.isNotEmpty()) return fb.take(limit)
        }
        // 数字串对应单音节时，该码全部单字可达（生僻字在展开候选后段）
        val singles = lexicon.singleCharsByT9(digits)
        if (singles.isNotEmpty()) {
            val seen = ranked.map { it.word }.toSet()
            val rest = singles.filter { it.word !in seen }.map {
                Candidate(it.word, digits.length, Lexicon.score(it.freq) - 4.0, it.pinyin)
            }
            if (rest.isNotEmpty()) return ranked + rest
        }
        // 多音节数字串：全部前缀音节码的单字按词频补齐（与全键同一保底）。
        // 分段单字只按码长取前 8 且受 60 条上限截断，同一数字码下词频
        // 靠后的常用字（如 zheng 的「整」）进不了展开候选；九键首音节
        // 显示切分有歧义，前缀码全补齐后无论显示按哪个音节切，选中单字
        // 只消耗它对应码长，后面的数字尾巴原样保留。
        // 前缀音节码走加载时预计算表（逐键不再重算全部音节的九键码）
        val prefixCodes = lexicon.t9PrefixCodes(digits)
        if (prefixCodes.isNotEmpty()) {
            val seen = ranked.map { it.word }.toMutableSet()
            val rest = ArrayList<Candidate>()
            for (code in prefixCodes) {
                for (e in lexicon.singleCharsByT9(code)) {
                    if (seen.add(e.word)) {
                        rest += Candidate(
                            e.word, code.length,
                            Lexicon.score(e.freq) - 4.0, e.pinyin
                        )
                    }
                }
            }
            if (rest.isNotEmpty()) return ranked + rest
        }
        return ranked
    }

    /**
     * 音节筛选锁定后的候选：只保留拼音以锁定音节开头的词。
     * 如 64 锁定 ni 后，「你」类在前、「迷」类（mi）被过滤掉。
     */
    fun t9LockedCandidates(
        digits: String,
        locked: List<String>,
        limit: Int = 60,
        separators: Set<Int> = emptySet()
    ): List<Candidate> {
        val prefix = locked.joinToString("")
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
        // 拼音以锁定音节开头的词，按九键码与已输入数字的关系打分
        for (e in lexicon.pinyinPrefixEntries(prefix)) {
            val code = Lexicon.t9Code(e.pinyin)
            when {
                code == digits ->
                    offer(e.word, digits.length, Lexicon.score(e.freq) + 8.0, e.pinyin)
                code.startsWith(digits) &&
                    Lexicon.charCount(e.word) <= locked.size + 1 ->
                    // 补全不许拼凑重复：锁定 bi/ci 时「彼此彼此」(4字)
                    // 这类远超锁定段数的词不占位
                    offer(
                        e.word, digits.length,
                        Lexicon.score(e.freq) + 3.0 - (code.length - digits.length) * 0.8,
                        e.pinyin
                    )
                digits.startsWith(code) && e.pinyin.length > prefix.length ->
                    // 锁定段之后的整词已打完（如锁定 ni 后打完 hao）：整句方向
                    offer(e.word, code.length, Lexicon.score(e.freq) * 0.75, e.pinyin)
            }
        }
        // 连拼整句里拼音以锁定音节开头的也保留
        for (cand in t9SentenceCandidates(digits)) {
            if (cand.pinyin.startsWith(prefix)) {
                offer(cand.word, cand.consumed, cand.score + 2.0, cand.pinyin)
            }
        }
        // 按锁定音节逐段组合：锁定 lang/tao/jin 时词库没有整词，
        // 必须给出浪涛尽/郎陶进这类逐段对应候选。旧实现无整词时
        // 回退普通候选，锁定了等于没锁（候选纹丝不动），已根除：
        // 锁定后候选一律与锁定音节对应，绝不回退未过滤候选。
        val lockedLen = T9Filter.lockedCodeLength(locked)
        for (combo in lockedSegmentCombos(locked)) {
            offer(
                combo.word,
                if (lockedLen >= digits.length) digits.length else lockedLen,
                combo.score, prefix
            )
        }
        // 锁定段 + 尾巴组合：锁定只定第一段的读音，后面已打的数字仍要出候选。
        // 旧逻辑只有「整词拼音以锁定音节开头」的词能进来——锁定 pin 后
        // qing'xie'mo'shi 的尾巴（494366744）拼不上任何整词，候选只剩单字、
        // 尾巴看起来被吃掉（视频复现）。现锁定段组合 × 尾巴自身候选拼接，
        // 尾巴数字原样保留并继续组字。
        val lockedLenAll = T9Filter.lockedCodeLength(locked)
        val remainingDigits = digits.drop(lockedLenAll.coerceAtMost(digits.length))
        if (remainingDigits.isNotEmpty()) {
            val tailSeps = separators
                .filter { it > lockedLenAll && it < digits.length }
                .map { it - lockedLenAll }.toSet()
            var tailCands = if (tailSeps.isNotEmpty()) {
                t9SeparatedCandidates(remainingDigits, tailSeps, 30)
            } else {
                t9Candidates(remainingDigits, 30)
            }
            if (tailCands.isEmpty()) {
                tailCands = t9FallbackSegmentCandidates(remainingDigits, tailSeps)
            }
            for (combo in lockedSegmentCombos(locked).take(6)) {
                for (tail in tailCands.take(12)) {
                    offer(
                        combo.word + tail.word,
                        lockedLenAll + tail.consumed,
                        combo.score + tail.score,
                        prefix + tail.pinyin
                    )
                }
            }
        }
        // 首锁定音节单字也可选（分段选字，剩余数字继续组字）；
        // 锁定全部音节时同样要有单字（bi/ci 锁定后只有词组是旧问题）
        for (e in lexicon.singleChars(locked.first()).take(12)) {
            offer(
                e.word, locked.first().length,
                Lexicon.score(e.freq) * 0.70, e.pinyin
            )
        }
        val rankedLocked =
            ensureSingles(pool.values.sortedByDescending { it.score }).take(limit)
        // 首锁定音节全部单字可达（旧版只给前 12 + take(limit) 截断，
        // 生僻字与中频字大量打不出来，与普通路径同一保底）
        val seenLocked = rankedLocked.map { it.word }.toSet()
        val firstSyl = locked.first()
        val restLockedSingles = lexicon.singleChars(firstSyl)
            .filter { it.word !in seenLocked }
            .map {
                Candidate(
                    it.word, firstSyl.length,
                    Lexicon.score(it.freq) - 4.0, it.pinyin
                )
            }
        return rankedLocked + restLockedSingles
    }

    /**
     * 按锁定音节逐段组合候选：DP over 音节序列，段可以是跨音节整词
     * （浪涛）也可以是单字（尽），保证锁定 lang/tao/jin 必有
     * 浪涛尽这类与锁定音节逐字对应的候选，而不是空白或未过滤候选。
     */
    fun lockedSegmentCombos(locked: List<String>): List<Candidate> {
        if (locked.isEmpty()) return emptyList()
        data class Path(val score: Double, val words: List<String>)
        val n = locked.size
        val best = Array(n + 1) { mutableListOf<Path>() }
        best[0] += Path(0.0, emptyList())
        for (i in 0 until n) {
            if (best[i].isEmpty()) continue
            for (j in i + 1..n) {
                val py = locked.subList(i, j).joinToString("")
                val hits = lexicon.exact(py)
                val options = if (j == i + 1) {
                    hits.filter { it.word.length == 1 }.take(8) +
                        hits.filter { it.word.length > 1 }.take(2)
                } else {
                    hits.filter { it.word.length > 1 }.take(4)
                }
                for (top in options) {
                    val segScore = if (top.word.length == 1) {
                        Lexicon.score(top.freq) * 0.6 - WORD_PENALTY - 1.0
                    } else segmentScore(top)
                    for (path in best[i]) {
                        best[j] += Path(path.score + segScore, path.words + top.word)
                    }
                }
                best[j] = best[j].sortedByDescending { it.score }
                    .distinctBy { it.words }.take(10).toMutableList()
            }
        }
        return best[n].take(20).mapIndexed { idx, path ->
            Candidate(
                path.words.joinToString(""),
                locked.sumOf { it.length },
                sentenceScore(path.score, path.words.size) + 4.0 - idx * 1.2,
                locked.joinToString("")
            )
        }
    }

    /**
     * 尾巴数字兜底组词：按显示切分（t9FallbackParts，允许单字母音节和
     * 切不出的原始数字尾段）逐段取词组合。常规候选路径对某些剩余数字
     * 全空（如 pin 锁走 qing 前三位后剩下的 494366744，段首拼不出两字母
     * 音节），词组就断在这里；这里保证只要数字本身还在，就有能拼上
     * 的候选、尾巴不会只剩一串数字。
     */
    private fun t9FallbackSegmentCandidates(
        digits: String,
        separators: Set<Int> = emptySet()
    ): List<Candidate> {
        if (digits.isEmpty()) return emptyList()
        val validSeps = separators.filter { it in 1 until digits.length }.sorted()
        val bounds = listOf(0) + validSeps + listOf(digits.length)
        val pieces = bounds.zipWithNext().flatMap { (a, b) ->
            t9FallbackParts(digits.substring(a, b))
        }
        if (pieces.isEmpty()) return emptyList()
        var combos = listOf("" to 0.0)
        for (part in pieces) {
            val exact = lexicon.exact(part.text).take(6)
            var options = exact.map { it.word to segmentScore(it) }
            if (options.isEmpty()) {
                val singles = lexicon.singleChars(part.text).take(6)
                options = if (singles.isNotEmpty()) {
                    singles.map { it.word to Lexicon.score(it.freq) }
                } else {
                    // 切不出的原始数字段：段文本本身占位，不丢弃整串
                    listOf(part.text to -20.0)
                }
            }
            combos = combos.flatMap { (word, score) ->
                options.map { (w, s) -> (word + w) to (score + s) }
            }.sortedByDescending { it.second }.take(24)
            if (combos.isEmpty()) return emptyList()
        }
        val pinyinText = pieces
            .filter { part -> part.text.any { it in 'a'..'z' } }
            .joinToString("") { it.text }
        val mapped = combos.mapIndexed { idx, (word, score) ->
            Candidate(word, digits.length, score - 4.0 - idx * 0.5, pinyinText)
        }
        // 兜底路径同一保底：首段全部单字可达，consumed 只消耗首段码长，
        // 后面的数字尾巴不被吃掉（与主路径/隔断路径口径一致）。
        val firstPiece = pieces.firstOrNull()
        if (firstPiece != null) {
            val seen = mapped.map { it.word }.toMutableSet()
            val firstSingles = if (firstPiece.text.any { it in 'a'..'z' }) {
                lexicon.singleChars(firstPiece.text)
            } else {
                lexicon.singleCharsByT9(firstPiece.text)
            }
            val rest = firstSingles.filter { seen.add(it.word) }.map {
                Candidate(
                    it.word, firstPiece.digitLength,
                    Lexicon.score(it.freq) - 4.0, it.pinyin
                )
            }
            if (rest.isNotEmpty()) return mapped + rest
        }
        return mapped
    }

    /** 九键分词隔断后的候选：按隔断切段组合，整串精确词字数对上段数时优先。 */
    fun t9SeparatedCandidates(
        digits: String,
        separators: Set<Int>,
        limit: Int = 60
    ): List<Candidate> {
        val bounds = listOf(0) + separators.sorted() + listOf(digits.length)
        val segments = bounds.zipWithNext { a, b -> digits.substring(a, b) }
            .filter { it.isNotEmpty() }
        if (segments.size <= 1) return t9Candidates(digits, limit)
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
        for (e in lexicon.byT9(digits)) {
            val bonus = if (e.word.length == segments.size) 14.0 else 4.0
            offer(e.word, digits.length, Lexicon.score(e.freq) + bonus, e.pinyin)
        }
        var combos = listOf(Triple("", "", 0.0))
        for (seg in segments) {
            val options = lexicon.byT9(seg).take(6)
                .map { Triple(it.word, it.pinyin, segmentScore(it)) }
                .ifEmpty {
                    t9Candidates(seg, 6).map {
                        Triple(it.word, it.pinyin, it.score - SENTENCE_BASE)
                    }
                }
                .ifEmpty { listOf(Triple(seg, seg, -20.0)) }
            combos = combos.flatMap { (word, py, score) ->
                options.map { (w, p, s) -> Triple(word + w, py + p, score + s) }
            }.sortedByDescending { it.third }.take(40)
        }
        for ((word, py, score) in combos) {
            offer(word, digits.length, sentenceScore(score, segments.size) + 6.0, py)
        }
        val rankedT9Sep = pool.values.sortedByDescending { it.score }.take(limit)
        // 首段全部单字可达（与普通九键路径同一保底）
        val seenT9Sep = rankedT9Sep.map { it.word }.toSet()
        val firstT9Singles = lexicon.singleCharsByT9(segments[0])
            .filter { it.word !in seenT9Sep }
            .map {
                Candidate(
                    it.word, segments[0].length,
                    Lexicon.score(it.freq) - 4.0, it.pinyin
                )
            }
        return rankedT9Sep + firstT9Singles
    }

    /** 九键连拼：DP 把数字串切成精确词段，返回整句候选与首词候选。 */
    fun t9SentenceCandidates(digits: String): List<Candidate> {
        val n = digits.length
        if (n < 4) return emptyList()
        // 与全键同一套 K-best DP：保留多条切分路径，候选才充足。
        data class Path(val score: Double, val words: List<Pair<String, String>>)
        val best = Array(n + 1) { mutableListOf<Path>() }
        best[0] += Path(0.0, emptyList())
        for (i in 0 until n) {
            if (best[i].isEmpty()) continue
            for (len in 2..minOf(16, n - i)) {
                val hits = lexicon.byT9(digits.substring(i, i + len))
                if (hits.isEmpty()) continue
                val options = hits.filter { it.word.length > 1 }.take(3) +
                    hits.filter { it.word.length == 1 }.take(6)
                for (top in options) {
                    for (path in best[i]) {
                        best[i + len] += Path(
                            path.score + segmentScore(top),
                            path.words + (top.word to top.pinyin)
                        )
                    }
                }
                best[i + len] = best[i + len]
                    .sortedByDescending { it.score }
                    .distinctBy { it.words }
                    .take(8)
                    .toMutableList()
            }
        }
        val out = ArrayList<Candidate>()
        best[n].filter { it.words.size >= 2 }.take(8).forEachIndexed { idx, path ->
            // 虚词单字拼凑罚分与全键一致（23744 的侧是/测是不进前列）
            val functionPenalty =
                path.words.count { it.first in FUNCTION_SINGLE_CHARS } * 8.0
            out += Candidate(
                path.words.joinToString("") { it.first }, n,
                sentenceScore(path.score, path.words.size) - idx * 2.6 -
                    functionPenalty,
                path.words.joinToString("") { it.second }
            )
        }
        // 首词候选：最长前缀段（选后剩余数字继续组字）
        for (len in minOf(16, n - 1) downTo 2) {
            val hits = lexicon.byT9(digits.substring(0, len))
            if (hits.isNotEmpty()) {
                val top = hits.first()
                out += Candidate(
                    top.word, len, Lexicon.score(top.freq) * 0.75, top.pinyin
                )
                break
            }
        }
        return out
    }

    /**
     * 近似音节变体：in<->ing、en<->eng、an<->ang 单处互换。
     * 只换韵尾、不动声母，是打字最常见的差一位（jin/jing、chen/cheng）。
     */
    fun nearTailVariants(input: String): List<String> {
        val rules = listOf(
            "ing" to "in", "in" to "ing",
            "eng" to "en", "en" to "eng",
            "ang" to "an", "an" to "ang"
        )
        val out = LinkedHashSet<String>()
        for ((from, to) in rules) {
            var idx = input.indexOf(from)
            while (idx >= 0 && out.size < 12) {
                // in->ing 时避免把已有 ing 的 in 再叠成 ingg
                if (!(from == "in" && input.startsWith("ing", idx)) &&
                    !(from == "en" && input.startsWith("eng", idx)) &&
                    !(from == "an" && input.startsWith("ang", idx))
                ) {
                    out += input.substring(0, idx) + to +
                        input.substring(idx + from.length)
                }
                idx = input.indexOf(from, idx + 1)
            }
        }
        out.remove(input)
        return out.toList()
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

        // 整句切分计分参数（真实词库 20 句日常拼音模拟调参，0.1.1.2）
        private const val WORD_PENALTY = 14.0
        private const val WORD_LENGTH_BONUS = 2.0
        private const val SENTENCE_BASE = 14.0

        // 整句拼凑里最容易冒头的虚词单字（侧是/测是类），出现即罚分
        private val FUNCTION_SINGLE_CHARS =
            setOf("是", "的", "了", "在", "和", "就", "都", "而", "及", "与")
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

/**
 * 九键长按单键候选（纯逻辑，可单元测试）：长按某个数字键只弹出这一键
 * 自己的大写字母、数字、小写字母（2=ABC -> A B C 2 a b c），手指滑到
 * 哪一项松手就选哪一项。选字母进入当前正在组的那段拼音：九键组字存
 * 的是数字码，字母按它在电话键上的数字追加进该段（点段编辑状态下
 * 只改该段，前后段与隔断原样保留）；选数字则直接上屏那个数字，
 * 不进数字串重新组字。
 */
object T9LongPress {
    fun options(digit: Char, letters: String): List<String> =
        letters.map { it.uppercaseChar().toString() } + digit.toString() +
            letters.map { it.lowercaseChar().toString() }

    fun digitForLetter(letter: Char): Char? = when (letter.lowercaseChar()) {
        in 'a'..'c' -> '2'
        in 'd'..'f' -> '3'
        in 'g'..'i' -> '4'
        in 'j'..'l' -> '5'
        in 'm'..'o' -> '6'
        in 'p'..'s' -> '7'
        in 't'..'v' -> '8'
        in 'w'..'z' -> '9'
        else -> null
    }

    /** 选项是不是这一键自己的数字（选中它直接上屏数字）。 */
    fun isDigitPick(option: String, digit: Char): Boolean =
        option.length == 1 && option[0] == digit

    /** 选项是字母时它对应的电话键数字；数字/符号选项返回 null。 */
    fun letterDigit(option: String): Char? =
        if (option.length == 1) digitForLetter(option[0]) else null

    /**
     * 把字母对应的数字追加进选中的段：非首次替换时在该段现有数字后追加一字，
     * 首次替换（点选即换段）时整段换成这一字；段外数字不动。
     */
    fun applyLetterDigit(
        composing: String,
        segment: ComposingEdit.Segment,
        fresh: Boolean,
        digit: Char
    ): Pair<String, ComposingEdit.Segment> {
        val replacement = if (fresh) {
            digit.toString()
        } else {
            composing.substring(segment.start.coerceIn(0, composing.length),
                segment.end.coerceIn(segment.start, composing.length)) + digit
        }
        return ComposingEdit.replace(composing, segment, replacement)
    }
}

/**
 * 全键长按单键候选（纯逻辑，可单元测试）：大写字母、键上角标（数字/符号）、
 * 小写字母。英文键按参考视频里的角标给（顶行 1-0、主行 @#$%'*& 与左括号），
 * 中文全拼只给顶行数字（其余长按不打断拼音组字）。
 */
object FullSlideOptions {
    private val TOP_DIGITS = "1234567890"

    fun secondary(ch: Char, english: Boolean, topRow: String = "qwertyuiop"): String? {
        val c = ch.lowercaseChar()
        val top = topRow.indexOf(c)
        if (top >= 0) return TOP_DIGITS[top].toString()
        if (!english) return null
        return when (c) {
            's' -> "@"; 'd' -> "#"; 'f' -> "$"; 'g' -> "%"
            'h' -> "'"; 'j' -> "*"; 'k' -> "&"; 'l' -> "("
            else -> null
        }
    }

    fun options(
        ch: Char,
        english: Boolean,
        accents: List<String> = emptyList(),
        topRow: String = "qwertyuiop"
    ): List<String> {
        val out = ArrayList<String>()
        out += ch.uppercaseChar().toString()
        out += accents
        secondary(ch, english, topRow)?.let { out += it }
        out += ch.lowercaseChar().toString()
        return out.distinct()
    }
}

/**
 * 组合态中切换语言/键盘时，中文组字怎么上屏（纯逻辑，可单元测试）：
 * 有消耗全部输入的候选就上屏首选汉字（不丢字、不用拼音/数字凑数）；
 * 全键无候选时原样上屏拼音；九键无候选时不上屏数字串。
 * 只上屏一次，调用方上屏后必须清空组合态，避免重复。
 */
object ComposingCommit {
    fun chinese(composing: String, candidates: List<Candidate>, nineKey: Boolean): String {
        if (composing.isEmpty()) return ""
        val full = candidates.firstOrNull { it.consumed >= composing.length }
        if (full != null) return full.word
        return if (nineKey) "" else composing
    }
}

/**
 * 九键音节筛选的锁定状态规则（纯逻辑，可单元测试）：
 * 点选左列音节即锁定该段，候选只保留以它开头的词；
 * 退格删到锁定段以内时自动解除超出部分的锁定。
 */
object T9Filter {
    /** 锁定音节占多少位数字。 */
    fun lockedCodeLength(locked: List<String>): Int =
        locked.sumOf { Lexicon.t9Code(it).length }

    /** 锁定之后还剩多少数字未定音节。 */
    fun remainingDigits(digits: String, locked: List<String>): String =
        digits.drop(lockedCodeLength(locked).coerceAtMost(digits.length))

    /**
     * 词库还没加载完（识别引擎未就绪）时九键组字显示：只显示已锁定音节
     * （拼音字母），未锁定那截原始数字绝不显示。刚启动首打时数字码仍留在
     * 组字缓冲里（加载完按缓冲重算拼音与候选，尾巴不丢），但显示与上送宿主
     * 的组字一律不带数字——真机反馈「刚启动的时候打字时会显示数字」根因在
     * 此：启动窗口期引擎为 null，旧显示把剩余数字串原样拼进组字文本。
     */
    fun displayBeforeReady(locked: List<String>): String =
        locked.filter { it.isNotEmpty() }.joinToString("'")

    /** 数字变短后，解除已经超出数字长度的锁定（从最后一个开始）。 */
    fun pruneLocks(digits: String, locked: List<String>): List<String> {
        val out = locked.toMutableList()
        while (out.isNotEmpty() && lockedCodeLength(out) > digits.length) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    /**
     * 选词消耗了 [consumed] 位数字后，保留仍然完整的锁定音节：
     * 消耗恰好停在音节边界上时，边界之后的锁定继续有效；消耗切进
     * 某个锁定音节中间时，剩余锁定与新数字串对不齐，全部解除。
     */
    fun dropConsumed(locked: List<String>, consumed: Int): List<String> {
        var acc = 0
        var idx = 0
        while (idx != locked.size) {
            val len = Lexicon.t9Code(locked[idx]).length
            if (acc + len > consumed) break
            acc += len
            idx++
        }
        return if (acc == consumed) locked.drop(idx) else emptyList()
    }

    /** 点选音节：追加锁定；若点的正是已锁定的最后一个音节则解除它（再点一次取消）。 */
    fun toggleLock(locked: List<String>, syllable: String): List<String> =
        if (locked.lastOrNull() == syllable) locked.dropLast(1) else locked + syllable

    /**
     * [syllable] 能否锁定当前段：它的九键码必须正好是锁定位置后的数字前缀。
     * 左列选项本来按剩余数字过滤，但点选发生时组字可能已变（段编辑中、
     * 退格后），对不上就拒绝——不许拿别段的音节顶替当前段、把尾巴数字
     * 错位成另一段的剩余。
     */
    fun canLock(digits: String, locked: List<String>, syllable: String): Boolean {
        val at = lockedCodeLength(locked)
        val code = Lexicon.t9Code(syllable)
        return at + code.length <= digits.length && digits.startsWith(code, at)
    }

    /**
     * 点段修改开始/进行时修剪锁定：只保留完全落在编辑段 [editStart] 之前的
     * 锁定音节；编辑段内或其后的锁定随编辑作废（它们的数字位置已变）。
     * 旧逻辑在段内打第一个字时把全部锁定与隔断一并清空，前面锁好的段
     * 和尾巴的锁定段落全丢（长句尾部被破坏的来源之一）。
     */
    fun pruneForEdit(locked: List<String>, editStart: Int): List<String> {
        val out = ArrayList<String>()
        var acc = 0
        for (syl in locked) {
            val len = Lexicon.t9Code(syl).length
            if (acc + len > editStart) break
            out += syl
            acc += len
        }
        return out
    }
}

/**
 * 分词键规则（纯逻辑，可单元测试）：
 * 全键在组字中插入 ' 隔断；九键记录隔断所在的数字位置。
 * 空组字、已以隔断结尾时不重复插入。
 */
object SeparatorInput {
    fun insertFull(composing: String): String =
        if (composing.isEmpty() || composing.endsWith('\'')) composing
        else "$composing'"

    fun insertNine(separators: Set<Int>, digitsLength: Int): Set<Int> =
        if (digitsLength <= 0) separators else separators + digitsLength

    /** 数字变短后，超出范围的隔断作废。 */
    fun pruneNine(separators: Set<Int>, digitsLength: Int): Set<Int> =
        separators.filter { it in 1 until digitsLength }.toSet()

    /**
     * 区间 [start, end) 被换成长度差为 [delta] 的新串后，把隔断位置跟着挪：
     * 段首及之前的隔断不动；段尾及之后的隔断整体平移 delta；落在段内的
     * 隔断随被替换内容作废。点段修改改中间一段时，尾巴的隔断必须保留。
     */
    fun adjustForReplacement(
        separators: Set<Int>,
        start: Int,
        end: Int,
        delta: Int
    ): Set<Int> = separators.mapNotNull { pos ->
        when {
            pos <= start -> pos
            pos >= end -> pos + delta
            else -> null
        }
    }.toSet()
}

/**
 * 组字区拼音点选编辑（纯逻辑，可单元测试）：
 * 点某个音节段选中它，打字替换该段、退格删该段内字母，
 * 不必整串删掉重打。全键段是拼音字母区间，九键段是数字区间，
 * 逻辑相同（都是 composing 字符串的区间替换）。
 */
object ComposingEdit {
    data class Segment(val start: Int, val end: Int, val text: String)

    /**
     * 按音节长度把 composing 切成可点选的段。
     * composing 里若有分词键插入的字面 ' 隔断（全键 xi'an），音节按不带
     * 隔断的文本给，映射时跳过隔断字符本身——旧逻辑把 ' 算进前一段的
     * 长度，从第二段起区间整体错位，点改中间段会连隔断和尾巴一起改坏。
     */
    fun segments(composing: String, syllables: List<String>): List<Segment> {
        val out = ArrayList<Segment>()
        var pos = 0
        for (syl in syllables) {
            if (pos >= composing.length) break
            if (composing[pos] == '\'') pos++
            if (pos >= composing.length) break
            val end = minOf(composing.length, pos + syl.length)
            out += Segment(pos, end, composing.substring(pos, end))
            pos = end
        }
        if (pos < composing.length) {
            val start = if (composing[pos] == '\'') pos + 1 else pos
            if (start < composing.length) {
                out += Segment(start, composing.length, composing.substring(start))
            }
        }
        return out
    }

    /** 用新输入替换选中段，返回新 composing 与新选中区间（光标在段尾）。 */
    fun replace(
        composing: String,
        segment: Segment,
        replacement: String
    ): Pair<String, Segment> {
        val next = composing.substring(0, segment.start) + replacement +
            composing.substring(segment.end)
        return next to Segment(
            segment.start, segment.start + replacement.length, replacement
        )
    }

    /** 选中段内退格：删段内最后一个字母；段已空则返回原样。 */
    fun backspaceInSegment(
        composing: String,
        segment: Segment
    ): Pair<String, Segment> {
        if (segment.end <= segment.start) return composing to segment
        val next = composing.removeRange(segment.end - 1, segment.end)
        return next to Segment(segment.start, segment.end - 1, segment.text.dropLast(1))
    }
}
