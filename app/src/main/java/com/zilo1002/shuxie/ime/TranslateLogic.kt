package com.zilo1002.shuxie.ime

import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.engine.T9Filter

/**
 * 快捷翻译的语言选择、源语言检测与插入计划（纯逻辑，可单元测试）。
 *
 * 语言集与输入法自有键盘语言一致：中文、英文、德文、日文、韩文。
 * 源语言可「自动」（按脚本/常见词检测，判不出回退当前键盘语言）或手动锁定；
 * 目标语言手动选择。两者都持久化（Store 的 tr_src / tr_tgt），切换/互换不改源文本。
 * 翻译引擎为 ML Kit 端上翻译（见 TranslateEngine），语言代码映射对齐
 * ML Kit TranslateLanguage 的取值（zh/en/de/ja/ko）；同语言组合在这里明确挡下。
 */
object TranslateLogic {

    const val SOURCE_AUTO = "auto"
    const val MAX_SOURCE_CHARS = 2000

    /** 源语言可选值：自动 + 输入法五种语言。 */
    val sourceOptions: List<String> =
        listOf(SOURCE_AUTO) + Lang.entries.map { it.code }

    /** 目标语言可选值：输入法五种语言。 */
    val targetOptions: List<String> = Lang.entries.map { it.code }

    fun sourceLabel(code: String?): String = when (sanitizeSource(code)) {
        SOURCE_AUTO -> "自动"
        else -> langLabel(sanitizeSource(code))
    }

    fun targetLabel(code: String?): String = langLabel(sanitizeTarget(code, Lang.EN))

    fun langLabel(code: String?): String = when (code) {
        Lang.ZH.code -> "中文"
        Lang.EN.code -> "English"
        Lang.DE.code -> "Deutsch"
        Lang.JA.code -> "日本語"
        Lang.KO.code -> "한국어"
        else -> "中文"
    }

    fun langLabel(lang: Lang): String = langLabel(lang.code)

    fun sanitizeSource(code: String?): String =
        if (code != null && code in sourceOptions) code else SOURCE_AUTO

    fun sanitizeTarget(code: String?, fallback: Lang): String =
        if (code != null && code in targetOptions) code else fallback.code

    fun clearTargetCode(): String = ""

    /** 点按源语言选择在 自动→中→英→德→日→韩 之间循环。 */
    fun cycleSource(code: String?): String {
        val cur = sanitizeSource(code)
        val idx = sourceOptions.indexOf(cur)
        return sourceOptions[(idx + 1) % sourceOptions.size]
    }

    /** 点按目标语言选择在五种语言之间循环。 */
    fun cycleTarget(code: String?, fallback: Lang): String {
        val cur = sanitizeTarget(code, fallback)
        val idx = targetOptions.indexOf(cur)
        return targetOptions[(idx + 1) % targetOptions.size]
    }

    /**
     * 目标语言的初始建议：当前键盘是中文 → 英文；当前是外语 → 中文。
     * 只在从未选过（tr_tgt 为空）时用；选过之后以记住的为准。
     */
    fun suggestedTarget(currentKeyboardLang: Lang): Lang =
        if (currentKeyboardLang == Lang.ZH) Lang.EN else Lang.ZH

    /**
     * 源语言自动检测（粗判，允许手改）：
     * - 含假名 → 日文（日文常混汉字，假名优先级最高）
     * - 含韩文音节/字母 → 韩文
     * - 含汉字 → 中文
     * - 拉丁字母：出现 ä/ö/ü/ß 或德文常见词明显多于英文常见词 → 德文，否则英文
     * 判不出（空/纯符号/纯数字）返回 null，由调用方回退当前键盘语言。
     */
    fun detectSource(text: String): Lang? {
        if (text.isBlank()) return null
        var kana = 0
        var hangul = 0
        var han = 0
        var latin = false
        for (ch in text) {
            when (ch) {
                in '\u3040'..'\u30FF', in '\u31F0'..'\u31FF' -> kana++
                in '\uAC00'..'\uD7A3', in '\u1100'..'\u11FF', in '\u3130'..'\u318F' -> hangul++
                in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF', in '\uF900'..'\uFAFF' -> han++
                else -> if (ch in 'a'..'z' || ch in 'A'..'Z' ||
                    ch in '\u00C0'..'\u024F'
                ) latin = true
            }
        }
        if (kana > 0) return Lang.JA
        if (hangul > 0) return Lang.KO
        if (han > 0) return Lang.ZH
        if (!latin) return null
        if (text.any { it in "äöüßÄÖÜẞ" }) return Lang.DE
        val words = Regex("""[a-zäöüß]+""").findAll(text.lowercase()).map { it.value }.toList()
        val deScore = words.count { it in DE_COMMON }
        val enScore = words.count { it in EN_COMMON }
        return if (deScore > enScore) Lang.DE else Lang.EN
    }

    /** 解析实际源语言：手动锁定优先；自动则检测，判不出回退当前键盘语言。 */
    fun resolveSource(sourceCode: String?, text: String, keyboardLang: Lang): Lang {
        val code = sanitizeSource(sourceCode)
        if (code != SOURCE_AUTO) return Lang.fromCode(code)
        return detectSource(text) ?: keyboardLang
    }

    /**
     * 一键互换源↔目标：源为「自动」时先按当前源文解析出实际语言再互换，
     * 保证互换后源语言是一个确定的语言（不再是自动）。
     * 本函数不接触源文本本身——调用方保留已输入/已取到的源文不变。
     */
    fun swap(
        sourceCode: String?,
        targetCode: String?,
        text: String,
        keyboardLang: Lang
    ): Pair<String, String> {
        val src = resolveSource(sourceCode, text, keyboardLang)
        val tgt = Lang.fromCode(sanitizeTarget(targetCode, suggestedTarget(keyboardLang)))
        return tgt.code to src.code
    }

    enum class Problem { EMPTY, TOO_LONG, SAME_LANG, UNSUPPORTED }

    /**
     * 语言对是否可翻：两种语言不同即可（五种语言都在 ML Kit 端上翻译的
     * 支持语言表里，既作源也作目标）；某个语言对的端上模型若实际不可用，
     * 由引擎在下载时明确报错，不在这里假装。不支持的对主要指同语言自译。
     */
    fun supportedPair(source: Lang, target: Lang): Boolean = source != target

    /** 翻译前校验；null 表示可翻。 */
    fun problem(source: Lang, target: Lang, text: String): Problem? = when {
        text.isBlank() -> Problem.EMPTY
        text.length > MAX_SOURCE_CHARS -> Problem.TOO_LONG
        source == target -> Problem.SAME_LANG
        !supportedPair(source, target) -> Problem.UNSUPPORTED
        else -> null
    }

    /**
     * 取源文本顺序：当前组字（可读文本）优先，组字为空才取宿主选区文字。
     * 两者都空返回空串，面板如实显示「没有可翻译的文字」。
     */
    fun takeSource(composingText: String?, selectedText: String?): String =
        composingText?.takeIf { it.isNotBlank() }
            ?: selectedText?.takeIf { it.isNotBlank() }
            ?: ""

    /** ML Kit TranslateLanguage 对应的语言代码（与 TranslateEngine 的常量一致）。 */
    fun mlKitCode(lang: Lang): String = lang.code

    data class InsertPlan(
        /** 替换源组字后剩余的组字（消耗落在边界外时保留尾巴，与选词消耗同一规则）。 */
        val remaining: String,
        val locked: List<String>,
        val separators: Set<Int>
    )

    /**
     * 译文插入时的组字处理计划：按选词同一套消耗规则——整段消耗则剩余清空；
     * 消耗停在边界上时边界后的锁定/隔断/尾巴保留；切进锁定音节中间时
     * 锁定由 T9Filter.dropConsumed 统一解除，不留对不齐的锁。
     */
    fun planInsert(
        composing: String,
        consumed: Int,
        locked: List<String>,
        separators: Set<Int>
    ): InsertPlan {
        val used = consumed.coerceIn(0, composing.length)
        return InsertPlan(
            remaining = composing.substring(used),
            locked = T9Filter.dropConsumed(locked, used),
            separators = separators.map { it - used }.filter { it > 0 }.toSet()
        )
    }

    private val EN_COMMON = setOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "it", "was", "for",
        "on", "are", "as", "with", "his", "her", "they", "i", "at", "this",
        "have", "from", "or", "one", "had", "by", "you", "not", "but", "some",
        "what", "there", "we", "can", "out", "other", "were", "all", "your",
        "when", "up", "use", "how", "say", "hello", "thank", "thanks", "please"
    )

    private val DE_COMMON = setOf(
        "der", "die", "das", "und", "ist", "ich", "nicht", "es", "von", "zu",
        "den", "mit", "sich", "des", "auf", "für", "ist", "im", "dem", "daß",
        "ein", "eine", "als", "auch", "es", "an", "werden", "aus", "er", "hat",
        "dass", "sie", "nach", "wird", "bei", "einer", "um", "am", "sind",
        "noch", "wie", "einem", "über", "einen", "so", "zum", "hallo", "danke", "bitte"
    )
}
