package com.zilo1002.shuxie.ime

/**
 * 成对符号自动补全的纯决策逻辑（可单元测试）：
 * 打左半边（括号/引号/书名号等）时连右半边一起上屏、光标居中；
 * 光标后紧跟同形右半边时再打右半边只跳过光标、不重复上屏；
 * 空对子中间退格一次删掉两个。
 *
 * 覆盖符号面板（[Symbols]）现有的全部成对符号。
 * ASCII 直引号 ' " ` 按英文键盘惯例：相邻是字母数字时当普通字符
 * （don't 这类缩写不补对），否则成对。
 */
object PairSymbols {

    /** 左半边 -> 右半边（方向性符号）。 */
    val PAIRS: Map<Char, Char> = mapOf(
        '（' to '）', '［' to '］', '｛' to '｝',
        '(' to ')', '[' to ']', '{' to '}',
        '「' to '」', '『' to '』', '〈' to '〉', '《' to '》',
        '〖' to '〗', '〔' to '〕', '【' to '】',
        '“' to '”', '‘' to '’',
        '«' to '»', '‹' to '›', '<' to '>'
    )

    private val CLOSER_TO_OPENER: Map<Char, Char> =
        PAIRS.entries.associate { it.value to it.key }

    /** ASCII 直引号：同形配对，两边都算半边。 */
    private val ASCII_QUOTES = setOf('"', '\'', '`')

    enum class Decision { INSERT_PAIR, SKIP_OVER, INSERT_RAW }

    /** 某字符的配对右半边（ascii 引用是自身），不参与成对则 null。 */
    fun pairFor(typed: Char): Char? =
        PAIRS[typed] ?: if (typed in ASCII_QUOTES) typed else null

    fun decide(
        typed: Char,
        beforeCursor: Char?,
        afterCursor: Char?
    ): Decision {
        PAIRS[typed]?.let { return Decision.INSERT_PAIR }
        if (typed in ASCII_QUOTES) {
            val neighborAlnum = beforeCursor?.isLetterOrDigit() == true ||
                afterCursor?.isLetterOrDigit() == true
            // 有邻居字母数字（缩写/前后是已打的字）时普通单上；光标后同形时跳过
            if (!neighborAlnum && afterCursor == typed) return Decision.SKIP_OVER
            return if (neighborAlnum) Decision.INSERT_RAW else Decision.INSERT_PAIR
        }
        // 方向性右半边：后面紧跟同形字符才跳过，不重复
        if (typed in CLOSER_TO_OPENER && afterCursor == typed) {
            return Decision.SKIP_OVER
        }
        return Decision.INSERT_RAW
    }

    /** 光标两侧是否正是一对空对子（退格时整对删掉）。 */
    fun isEmptyPair(beforeCursor: Char?, afterCursor: Char?): Boolean {
        if (beforeCursor == null || afterCursor == null) return false
        return PAIRS[beforeCursor] == afterCursor || beforeCursor == afterCursor
    }
}
