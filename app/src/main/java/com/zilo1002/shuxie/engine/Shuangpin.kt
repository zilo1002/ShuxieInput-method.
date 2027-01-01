package com.zilo1002.shuxie.engine

/**
 * 小鹤双拼编解码：每音节两键，第一键声母、第二键韵母，打通现有拼音词库
 * （内部先解码成全拼再走拼音引擎）。多音韵母键（o/l/k/s/x/v/r/t）按
 * 「合法音节表」选能成音节的那一种，表由 IME 启动时注入；无表时走通行规则。
 * 零声母按小鹤规则补齐两键（aa/ee/oo/ai/ei/an/en/er/ou/ao/ah/eg）。
 */
object Shuangpin {
    @Volatile
    var syllables: Set<String> = emptySet()

    private val ZERO_PAIRS = mapOf(
        "aa" to "a", "ee" to "e", "oo" to "o",
        "ai" to "ai", "ei" to "ei", "an" to "an", "en" to "en",
        "er" to "er", "ou" to "ou", "ao" to "ao",
        "ah" to "ang", "eg" to "eng",
        // 无声母单字/特殊音节补两键：这两个码在小鹤里不表 mian/niao
        // （对应音节不存在），hm/hn 也空着，正好补 m/n/hm/hng。
        // ng 与 neng 同码冲突，保留给常用字 neng（真机需知悉的固有限制）。
        "mm" to "m", "nn" to "n", "hm" to "hm", "hn" to "hng"
    )

    private val ZERO_ENCODE = ZERO_PAIRS.entries.associate { it.value to it.key }

    private fun initialOf(key: Char): String = when (key) {
        'v' -> "zh"
        'i' -> "ch"
        'u' -> "sh"
        else -> key.toString()
    }

    private fun finalCandidates(key: Char): List<String> = when (key) {
        'a' -> listOf("a")
        'o' -> listOf("o", "uo")
        'e' -> listOf("e")
        'i' -> listOf("i")
        'u' -> listOf("u")
        'v' -> listOf("ui", "v", "u")
        'd' -> listOf("ai")
        'w' -> listOf("ei")
        'c' -> listOf("ao")
        'z' -> listOf("ou")
        'j' -> listOf("an")
        'f' -> listOf("en")
        'h' -> listOf("ang")
        'g' -> listOf("eng")
        'x' -> listOf("ia", "ua")
        'p' -> listOf("ie")
        'n' -> listOf("iao")
        'q' -> listOf("iu")
        'm' -> listOf("ian")
        'b' -> listOf("in")
        'k' -> listOf("ing", "uai")
        'l' -> listOf("iang", "uang")
        's' -> listOf("ong", "iong")
        'r' -> listOf("uan", "er")
        't' -> listOf("ue", "ve")
        'y' -> listOf("un")
        else -> listOf(key.toString())
    }

    private fun contextFinal(initial: String, key: Char): String {
        val cands = finalCandidates(key)
        if (cands.size == 1) return cands[0]
        return when (key) {
            'o' -> if (initial in setOf("b", "p", "m", "f")) "o" else "uo"
            'x' -> if (initial in setOf("g", "k", "h", "zh", "ch", "sh")) "ua" else "ia"
            'k' -> if (initial in setOf("g", "k", "h", "zh", "ch", "sh")) "uai" else "ing"
            'l' -> if (initial in setOf("g", "k", "h", "zh", "ch", "sh")) "uang" else "iang"
            's' -> if (initial in setOf("j", "q", "x")) "iong" else "ong"
            'v' -> when (initial) {
                "j", "q", "x", "y" -> "u"
                else -> "ui"
            }
            'r' -> "uan"
            't' -> if (initial in setOf("l", "n")) "ve" else "ue"
            else -> cands[0]
        }
    }

    private fun decodePair(k1: Char, k2: Char): String {
        ZERO_PAIRS["$k1$k2"]?.let { return it }
        val init = initialOf(k1)
        val ctx = contextFinal(init, k2)
        val set = syllables
        // 先按声母定多音韵母（小鹤通行规则），定不下来再用合法音节表兜底：
        // 旧逻辑「表里第一个能成音节的」会让 luo（l+o 码）被 lo 截胡打不出，
        // 罗/洛/落都受影响。ctx 先查合法性，ctx 不成音节才用备选韵母兜底
        // （如 lv：l+v 的 ctx 是 ui，但 lui 不成音节、lv 成）。
        val fin = if (set.isEmpty() || (init + ctx) in set) ctx
        else finalCandidates(k2).firstOrNull { (init + it) in set } ?: ctx
        return init + fin
    }

    private fun decodeSingle(key: Char): String = when (key) {
        'v' -> "zh"
        'i' -> "ch"
        'u' -> "sh"
        else -> key.toString()
    }

    /** 双拼码 -> 全拼（每音节两键；尾巴单键按声母显示，' 为音节隔断原样保留）。 */
    fun convert(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw.split('\'').joinToString("'") { seg ->
            val sb = StringBuilder()
            var i = 0
            while (i < seg.length) {
                if (i + 1 < seg.length) {
                    sb.append(decodePair(seg[i], seg[i + 1]))
                    i += 2
                } else {
                    sb.append(decodeSingle(seg[i]))
                    i++
                }
            }
            sb.toString()
        }
    }

    private val INITIALS = listOf(
        "zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h",
        "j", "q", "x", "r", "z", "c", "s", "y", "w"
    )

    private fun initialKey(init: String): Char = when (init) {
        "zh" -> 'v'
        "ch" -> 'i'
        "sh" -> 'u'
        else -> init.firstOrNull() ?: 'a'
    }

    private fun finalKey(fin: String, init: String): Char = when (fin) {
        "a" -> 'a'
        "o" -> 'o'
        "e" -> 'e'
        "i" -> 'i'
        "u" -> if (init in setOf("j", "q", "x", "y")) 'v' else 'u'
        "v" -> 'v'
        "ai" -> 'd'
        "ei" -> 'w'
        "ao" -> 'c'
        "ou" -> 'z'
        "an" -> 'j'
        "en" -> 'f'
        "ang" -> 'h'
        "eng" -> 'g'
        "ia", "ua" -> 'x'
        "ie" -> 'p'
        "iao" -> 'n'
        "ian" -> 'm'
        "in" -> 'b'
        "iang", "uang" -> 'l'
        "ing", "uai" -> 'k'
        "ong", "iong" -> 's'
        "iu" -> 'q'
        "uan" -> 'r'
        "un" -> 'y'
        "ue", "ve" -> 't'
        "ui" -> 'v'
        "uo" -> 'o'
        else -> fin.firstOrNull() ?: 'a'
    }

    fun encodeSyllable(s: String): String {
        if (s.isEmpty()) return ""
        ZERO_ENCODE[s]?.let { return it }
        val init = INITIALS.firstOrNull { s.startsWith(it) } ?: ""
        val fin = s.removePrefix(init)
        if (fin.isEmpty()) return initialKey(init).toString() + initialKey(init)
        return "${initialKey(init)}${finalKey(fin, init)}"
    }

    /** 全拼 -> 双拼码（选词后剩余拼音还原成码继续组字用）。 */
    fun encode(fullPinyin: String): String {
        if (fullPinyin.isEmpty()) return ""
        return fullPinyin.split('\'').joinToString("") { seg ->
            val sb = StringBuilder()
            var rest = seg
            val set = syllables
            while (rest.isNotEmpty()) {
                var take = rest.length
                if (set.isNotEmpty()) {
                    take = (minOf(6, rest.length) downTo 1)
                        .firstOrNull { rest.substring(0, it) in set } ?: rest.length
                }
                sb.append(encodeSyllable(rest.substring(0, take)))
                rest = rest.substring(take)
            }
            sb.toString()
        }
    }
}
