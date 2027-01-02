package com.zilo1002.shuxie.engine

/**
 * 中文联想（0.1.3.4）：选完中文词/字上屏、且没有在组字时，候选区显示
 * 以刚上屏词为前缀的可接词条（词频高到低）。纯逻辑供回归断言：
 * 触发/让位/关闭/链式口径都由这里一个入口决定，键盘侧只执行。
 */
object AssociationLogic {

    /** 联想显示门：总开关开、中文模式、组字已空、非面板/翻译态、有词可接。 */
    fun shouldShow(
        enabled: Boolean,
        zhMode: Boolean,
        composingEmpty: Boolean,
        panelNone: Boolean,
        hasWords: Boolean,
        normalMode: Boolean = true
    ): Boolean = enabled && zhMode && composingEmpty && panelNone && hasWords && normalMode

    /**
     * 以 [prefix] 为前缀的下一个词：[wordsInFreqOrder] 须按词频降序，
     * 结果保持该顺序、去重、排除前缀自身（链式联想从点中词重新算）。
     */
    fun nextWords(prefix: String, wordsInFreqOrder: List<String>, limit: Int = 12): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        // 数字串前缀（如九键未就绪窗口期误传的码）绝不生成联想内容：
        // 联想只能从真上屏的中文词接续，启动窗口期与无组字态都不冒数字。
        if (prefix.any { it.isDigit() }) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (word in wordsInFreqOrder) {
            if (out.size >= limit) break
            if (word.length > prefix.length && word.startsWith(prefix) && seen.add(word)) {
                out.add(word)
            }
        }
        return out
    }
}
