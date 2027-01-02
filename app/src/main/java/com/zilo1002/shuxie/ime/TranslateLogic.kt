package com.zilo1002.shuxie.ime

import com.zilo1002.shuxie.data.Lang

/**
 * 快捷翻译（纯逻辑，可单元测试）——形态按参考视频（她的纠正：「这才是快捷翻译」）：
 *
 * - 入口是工具箱里的「快捷翻译」；打开后不在键盘区另开大面板，而是在候选栏
 *   上方多一条细条：[语言对] [源文输入框] [关闭/确认]，主键盘照常打字；
 * - 选词/标点/数字等一切原本上屏到宿主的文字改进源文框（服务层拦截），
 *   源文一变就整句重译，译文以组字（下划线）形式实时显示在宿主输入框里；
 *   翻译中源文框右侧是转圈，宿主先停留上一版译文（与视频一致）；
 * - 语言对点按弹出「选择语言」：中英互译 / 中日互译 / 中韩互译（单选，带取消），
 *   切换语言对时源文保留、立即按新语言对重译；
 * - 语言对内双向互译：源文是中文就译到对方语言，是对方语言就译回中文，
 *   方向按源文脚本粗判（见 pairDirection），判不出按当前键盘语言定向。
 *
 * 翻译引擎仍为 ML Kit 端上翻译（见 TranslateEngine）：每个语言对首次使用需
 * 联网下载端上模型，之后离线；下载失败时明确报错，不编造译文。
 */
object TranslateLogic {

    const val MAX_SOURCE_CHARS = 2000

    /** 「选择语言」弹窗里的三个语言对：与中文互译的对方语言。 */
    val PAIR_OTHERS: List<Lang> = listOf(Lang.EN, Lang.JA, Lang.KO)

    /** 语言对代码清洗：只认 en/ja/ko，其余（含旧版残留值）回退英文对。 */
    fun sanitizePair(code: String?): String =
        if (code != null && PAIR_OTHERS.any { it.code == code }) code else Lang.EN.code

    fun pairOther(code: String?): Lang = Lang.fromCode(sanitizePair(code))

    /** 对方语言短名（语言对标签与弹窗共用）：英 / 日 / 韩。 */
    fun shortName(other: Lang): String = when (other) {
        Lang.EN -> "英"
        Lang.JA -> "日"
        Lang.KO -> "韩"
        else -> "英"
    }

    /** 源文框占位语里的对方语言全名：英文 / 日文 / 韩文。 */
    fun placeholderName(other: Lang): String = when (other) {
        Lang.EN -> "英文"
        Lang.JA -> "日文"
        Lang.KO -> "韩文"
        else -> "英文"
    }

    /** 细条左侧语言对标签，如「中⇄英」。 */
    fun pairShort(other: Lang): String = "中⇄" + shortName(other)

    /** 「选择语言」弹窗的选项文案，如「中英互译」。 */
    fun pairLabel(other: Lang): String = "中" + shortName(other) + "互译"

    /** 源文框为空时的占位语，如「输入要翻译的中文或英文」（与视频一致）。 */
    fun placeholder(other: Lang): String =
        "输入要翻译的中文或" + placeholderName(other)

    fun langLabel(code: String?): String = when (code) {
        Lang.ZH.code -> "中文"
        Lang.EN.code -> "English"
        Lang.DE.code -> "Deutsch"
        Lang.JA.code -> "日本語"
        Lang.KO.code -> "한국어"
        else -> "中文"
    }

    fun langLabel(lang: Lang): String = langLabel(lang.code)

    /**
     * 源语言脚本粗判：含假名优先判日文（日文常混汉字）、韩文字符判韩文、
     * 汉字判中文、拉丁串按变音符号与英德常见词粗判英德；判不出返回 null。
     */
    fun detectSource(text: String): Lang? {
        if (text.isBlank()) return null
        var kana = 0
        var hangul = 0
        var han = 0
        var latin = false
        for (ch in text) {
            when (ch) {
                in '぀'..'ヿ', in 'ㇰ'..'ㇿ' -> kana++
                in '가'..'힣', in 'ᄀ'..'ᇿ', in '\u3130'..'\u318F' -> hangul++
                in '一'..'鿿', in '㐀'..'䶿', in '豈'..'﫿' -> han++
                else -> if (ch in 'a'..'z' || ch in 'A'..'Z' ||
                    ch in 'À'..'ɏ'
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

    /**
     * 语言对内的翻译方向：源文判为中文 → 中译外；判为对方语言 → 外译中；
     * 判为对子之外的第三种语言或判不出时：源文含汉字按中译外、否则按外译中
     * （纯符号/数字源文则按当前键盘语言定向）。源文为空时按当前键盘语言定向，
     * 调用方对空源文不真正发起翻译。
     */
    fun pairDirection(other: Lang, text: String, keyboardLang: Lang): Pair<Lang, Lang> {
        val detected = detectSource(text)
        return when {
            detected == Lang.ZH -> Lang.ZH to other
            detected == other -> other to Lang.ZH
            detected != null -> {
                val hasHan = text.any { it in '一'..'鿿' }
                if (hasHan) Lang.ZH to other else other to Lang.ZH
            }
            keyboardLang == other -> other to Lang.ZH
            else -> Lang.ZH to other
        }
    }

    enum class Problem { EMPTY, TOO_LONG, SAME_LANG, UNSUPPORTED }

    /** 语言对是否可翻：方向两端不同即可（端上模型可用性由引擎下载时定）。 */
    fun supportedPair(source: Lang, target: Lang): Boolean = source != target

    /** 翻译前校验；null 表示可翻。 */
    fun problem(source: Lang, target: Lang, text: String): Problem? = when {
        text.isBlank() -> Problem.EMPTY
        text.length > MAX_SOURCE_CHARS -> Problem.TOO_LONG
        source == target -> Problem.SAME_LANG
        !supportedPair(source, target) -> Problem.UNSUPPORTED
        else -> null
    }

    /** ML Kit TranslateLanguage 对应的语言代码（与 TranslateEngine 的常量一致）。 */
    fun mlKitCode(lang: Lang): String = lang.code

    private val EN_COMMON = setOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "it", "was", "for",
        "on", "are", "as", "with", "his", "her", "they", "i", "at", "this",
        "have", "from", "or", "one", "had", "by", "you", "not", "but", "some",
        "what", "there", "we", "can", "out", "other", "were", "all", "your",
        "when", "up", "use", "how", "say", "hello", "thank", "thanks", "please"
    )

    private val DE_COMMON = setOf(
        "der", "die", "das", "und", "ist", "ich", "nicht", "es", "von", "zu",
        "den", "mit", "sich", "des", "auf", "für", "im", "dem", "daß",
        "ein", "eine", "als", "auch", "an", "werden", "aus", "er", "hat",
        "dass", "sie", "nach", "wird", "bei", "einer", "um", "am", "sind",
        "noch", "wie", "einem", "über", "einen", "so", "zum", "hallo", "danke", "bitte"
    )
}
