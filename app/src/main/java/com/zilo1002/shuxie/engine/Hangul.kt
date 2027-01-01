package com.zilo1002.shuxie.engine

/**
 * 韩语双字母（두벌식）组合输入状态机。
 * 纯逻辑，可单元测试。调用方维护 [State]，每次按键得到新状态与要上屏的已完成音节。
 */
object Hangul {
    // QWERTY -> jamo（小写；大写为双辅音/ㅒㅖ）
    private val KEY_TO_JAMO: Map<Char, Char> = mapOf(
        'q' to 'ㅂ', 'w' to 'ㅈ', 'e' to 'ㄷ', 'r' to 'ㄱ', 't' to 'ㅅ',
        'y' to 'ㅛ', 'u' to 'ㅕ', 'i' to 'ㅑ', 'o' to 'ㅐ', 'p' to 'ㅔ',
        'a' to 'ㅁ', 's' to 'ㄴ', 'd' to 'ㅇ', 'f' to 'ㄹ', 'g' to 'ㅎ',
        'h' to 'ㅗ', 'j' to 'ㅓ', 'k' to 'ㅏ', 'l' to 'ㅣ',
        'z' to 'ㅋ', 'x' to 'ㅌ', 'c' to 'ㅊ', 'v' to 'ㅍ',
        'b' to 'ㅠ', 'n' to 'ㅜ', 'm' to 'ㅡ',
        'Q' to 'ㅃ', 'W' to 'ㅉ', 'E' to 'ㄸ', 'R' to 'ㄲ', 'T' to 'ㅆ',
        'O' to 'ㅒ', 'P' to 'ㅖ'
    )

    // 初声顺序
    private val CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
    // 中声顺序
    private val JUNG = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
    // 终声顺序（0 = 无）
    private val JONG = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"

    private val JUNG_COMBINE: Map<Pair<Char, Char>, Char> = mapOf(
        ('ㅗ' to 'ㅏ') to 'ㅘ', ('ㅗ' to 'ㅐ') to 'ㅙ', ('ㅗ' to 'ㅣ') to 'ㅚ',
        ('ㅜ' to 'ㅓ') to 'ㅝ', ('ㅜ' to 'ㅔ') to 'ㅞ', ('ㅜ' to 'ㅣ') to 'ㅟ',
        ('ㅡ' to 'ㅣ') to 'ㅢ'
    )
    private val JONG_COMBINE: Map<Pair<Char, Char>, Char> = mapOf(
        ('ㄱ' to 'ㅅ') to 'ㄳ', ('ㄴ' to 'ㅈ') to 'ㄵ', ('ㄴ' to 'ㅎ') to 'ㄶ',
        ('ㄹ' to 'ㄱ') to 'ㄺ', ('ㄹ' to 'ㅁ') to 'ㄻ', ('ㄹ' to 'ㅂ') to 'ㄼ',
        ('ㄹ' to 'ㅅ') to 'ㄽ', ('ㄹ' to 'ㅌ') to 'ㄾ', ('ㄹ' to 'ㅍ') to 'ㄿ',
        ('ㄹ' to 'ㅎ') to 'ㅀ', ('ㅂ' to 'ㅅ') to 'ㅄ'
    )
    private val JONG_SPLIT: Map<Char, Pair<Char, Char>> =
        JONG_COMBINE.entries.associate { (k, v) -> v to k }
    private val JUNG_SPLIT: Map<Char, Pair<Char, Char>> =
        JUNG_COMBINE.entries.associate { (k, v) -> v to k }

    data class State(val cho: Char? = null, val jung: Char? = null, val jong: Char? = null) {
        val isEmpty: Boolean get() = cho == null && jung == null && jong == null

        /** 当前组字显示（音节或单个 jamo）。 */
        fun display(): String {
            if (cho != null && jung != null) {
                val code = 0xAC00 + (CHO.indexOf(cho) * 21 + JUNG.indexOf(jung)) * 28 +
                    (jong?.let { JONG.indexOf(it) } ?: 0)
                return code.toChar().toString()
            }
            return listOfNotNull(cho, jung, jong).joinToString("")
        }
    }

    data class Result(val state: State, val committed: String)

    fun jamoForKey(key: Char): Char? = KEY_TO_JAMO[key]

    private fun isVowel(j: Char) = j in JUNG
    private fun isCho(j: Char) = j in CHO
    private fun isJong(j: Char) = j in JONG && j != ' '

    /** 输入一个 jamo。 */
    fun input(state: State, jamo: Char): Result {
        val s = state
        return when {
            s.isEmpty -> Result(
                if (isVowel(jamo)) State(jung = jamo) else State(cho = jamo), ""
            )
            // 只有初声
            s.cho != null && s.jung == null -> {
                if (isVowel(jamo)) Result(s.copy(jung = jamo), "")
                else Result(State(cho = jamo), s.display())
            }
            // 只有中声
            s.cho == null && s.jung != null -> {
                val combined = JUNG_COMBINE[s.jung to jamo]
                if (combined != null) Result(State(jung = combined), "")
                else Result(
                    if (isVowel(jamo)) State(jung = jamo) else State(cho = jamo),
                    s.display()
                )
            }
            // 初+中，无终声
            s.jong == null -> {
                when {
                    isVowel(jamo) -> {
                        val combined = JUNG_COMBINE[s.jung!! to jamo]
                        if (combined != null) Result(s.copy(jung = combined), "")
                        else Result(State(jung = jamo), s.display())
                    }
                    isJong(jamo) -> Result(s.copy(jong = jamo), "")
                    else -> Result(State(cho = jamo), s.display())
                }
            }
            // 初+中+终
            else -> {
                when {
                    isVowel(jamo) -> {
                        // 终声移到下一音节作初声（双终声只移后半）
                        val split = JONG_SPLIT[s.jong]
                        if (split != null) {
                            val done = s.copy(jong = split.first)
                            Result(State(cho = split.second, jung = jamo), done.display())
                        } else {
                            val done = s.copy(jong = null)
                            Result(State(cho = s.jong, jung = jamo), done.display())
                        }
                    }
                    else -> {
                        val combined = JONG_COMBINE[s.jong!! to jamo]
                        if (combined != null) Result(s.copy(jong = combined), "")
                        else Result(State(cho = jamo), s.display())
                    }
                }
            }
        }
    }

    /** 组字中退格：按终声->中声->初声逐级拆。返回 null 表示组字已空，应删上屏文本。 */
    fun backspace(state: State): State? {
        val s = state
        if (s.isEmpty) return null
        return when {
            s.jong != null -> {
                val split = JONG_SPLIT[s.jong]
                if (split != null) s.copy(jong = split.first) else s.copy(jong = null)
            }
            s.jung != null -> {
                val split = JUNG_SPLIT[s.jung]
                when {
                    split != null -> s.copy(jung = split.first)
                    s.cho != null -> s.copy(jung = null)
                    else -> State()
                }
            }
            else -> State()
        }
    }
}
