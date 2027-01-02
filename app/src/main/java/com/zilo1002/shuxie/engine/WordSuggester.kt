package com.zilo1002.shuxie.engine

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/** 英文/德文前缀联想（词表按词频排序，来源见 docs/DATA_SOURCES.md）。 */
class WordSuggester private constructor(private val words: List<Pair<String, Long>>) {
    private val sorted: List<Pair<String, Long>> = words.sortedBy { it.first }

    fun suggest(prefix: String, limit: Int = 12): List<String> {
        val p = prefix.lowercase()
        if (p.isEmpty()) return emptyList()
        var lo = sorted.binarySearchBy(p) { it.first }
        if (lo < 0) lo = -lo - 1
        val hits = ArrayList<Pair<String, Long>>()
        var i = lo
        while (i < sorted.size && sorted[i].first.startsWith(p)) {
            hits += sorted[i]
            i++
        }
        return hits.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    companion object {
        fun load(input: InputStream): WordSuggester {
            val list = ArrayList<Pair<String, Long>>()
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).forEachLine { line ->
                val p = line.split('\t')
                if (p.size >= 2) list += p[0] to (p[1].toLongOrNull() ?: 0L)
            }
            return WordSuggester(list)
        }

        fun of(words: List<Pair<String, Long>>): WordSuggester = WordSuggester(words)
    }
}

/**
 * 外文键盘拼写模式（纯逻辑，可单元测试）：开 = 打字母先组字、出拼写
 * 候选/补全，点候选或空格上屏；关 = 字母直接上屏，不组字、不出候选。
 * 宿主声明了不建议候选（密码框等）时，无论开关都不出候选。
 */
object ForeignSpell {
    /** 关：字母直接上屏。 */
    fun directCommit(spellOn: Boolean): Boolean = !spellOn

    /** 开且宿主允许建议时才出拼写候选。 */
    fun shouldSuggest(spellOn: Boolean, noSuggestions: Boolean): Boolean =
        spellOn && !noSuggestions

    /** 拼写模式与逗号合在同一个键上：长按逗号键切换开/关（纯逻辑）。 */
    fun toggle(spellOn: Boolean): Boolean = !spellOn

    /**
     * 逗号键面小字状态：不另加键、不占第三行格子，主字仍是逗号，
     * 小字只标当前拼写状态（如「拼写开」），让用户看得出开关。
     */
    fun commaKeySub(spellOn: Boolean): String =
        if (spellOn) "拼写开" else "拼写关"
}

/**
 * 简体 -> 繁体转换（字级数据来源 OpenCC 的 STCharacters，Apache-2.0，见 s2t.txt；
 * 词级短语表为本仓库按常见词组维护的对应，见 [TraditionalPhrases]）。
 *
 * 0.1.3.4 真机反馈「繁体开关是假的」：旧实现有二问题——
 * 1) 配对按 UTF-16 码元切分，增补平面字符（一个码点占两个码元）会把后续
 *    配对整体错位，生僻字一多常见字映射就对不齐；
 * 2) 纯字级直转，多义字必然转错词（发->發 套到头发上是错字）。
 * 现改为：配对按 Unicode 码点；转换先走词级短语最长匹配，
 * 多义字（发/干/后/面/里/只/台/系/历/余/松/折/范/姜/钟/发… 见 [AMBIGUOUS]）
 * 不进字级映射、只在短语表命中的词里转，单字或未收录词组原样保留（简体），
 * 宁可不转也不造错字。转换全程保字数（短语表两边等长、字级一对一），
 * 选词消耗/锁定/长句尾巴口径与简体一致；关开关时由 [TraditionalOutput] 原样返回。
 */
class S2T private constructor(private val map: Map<Int, Int>) {
    fun convert(text: String): String {
        if (text.isEmpty()) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            var hit: String? = null
            var hitLen = 0
            val maxLen = minOf(TraditionalPhrases.MAX_LEN, text.length - i)
            var len = maxLen
            while (len >= 2) {
                val phrase = TraditionalPhrases.MAP[text.substring(i, i + len)]
                if (phrase != null) {
                    hit = phrase
                    hitLen = len
                    break
                }
                len--
            }
            if (hit != null) {
                out.append(hit)
                i += hitLen
            } else {
                val cp = text.codePointAt(i)
                out.appendCodePoint(map[cp] ?: cp)
                i += Character.charCount(cp)
            }
        }
        return out.toString()
    }

    companion object {
        /** 多义简体字：字级默认映射在不同词里指向不同繁体，只走词组级对应。 */
        val AMBIGUOUS: Set<Int> = setOf(
            '发', '干', '后', '面', '里', '只', '台', '系', '历', '余',
            '松', '折', '范', '姜', '钟', '了'
        ).map { it.code }.toSet()

        fun load(text: String): S2T {
            // 按码点两两配对（每对 = 简体码点 + 繁体码点），空白先剥掉防错位；
            // 多义字剔除出字级映射（见类注释），只由短语表在具体词里转换。
            val cps = ArrayList<Int>()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                if (!Character.isWhitespace(cp)) cps.add(cp)
                i += Character.charCount(cp)
            }
            val map = HashMap<Int, Int>()
            var j = 0
            while (cps.size - j > 1) {
                val simp = cps[j]
                if (simp !in AMBIGUOUS) map[simp] = cps[j + 1]
                j += 2
            }
            return S2T(map)
        }
    }
}

/** 繁体开关口径（纯逻辑）：开且中文模式才转，关态零改变（回归断言用）。 */
object TraditionalOutput {
    fun convertIf(enabled: Boolean, zhMode: Boolean, s2t: S2T?, text: String): String =
        if (enabled && zhMode) s2t?.convert(text) ?: text else text
}

/**
 * 词级简繁对应（只收标准对应、两边等长）：长词优先由转换时最长匹配保证。
 * 多义字按词义定繁体（发：头发->頭髮、开发->開發；干：饼干->餅乾、干活->幹活；
 * 后：皇后不变、后来->後來；面：见面不变、面条->麵條；台：台风->颱風、电台不变…）。
 * 未收录的多义字组合保持简体原样，不外推。
 */
object TraditionalPhrases {
    const val MAX_LEN: Int = 4
    val MAP: Map<String, String> = linkedMapOf(
        // 发：髮（头发类）vs 發（开发类）
        "头发" to "頭髮", "理发" to "理髮", "发型" to "髮型", "发烧" to "發燒",
        "开发" to "開發", "发现" to "發現", "发生" to "發生", "发展" to "發展",
        "出发" to "出發", "发表" to "發表", "发布" to "發布", "发财" to "發財",
        "发怒" to "發怒", "发自" to "發自", "激发" to "激發", "爆发" to "爆發",
        // 干：乾（饼干/干脆类）vs 幹（干活/干部类）vs 干 不变（干扰类）
        "饼干" to "餅乾", "干脆" to "乾脆", "干净" to "乾淨", "干杯" to "乾杯",
        "干活" to "幹活", "干部" to "幹部", "干事" to "幹事", "干练" to "幹練",
        "干扰" to "干擾", "干预" to "干預", "骨干" to "骨幹", "才干" to "才幹",
        // 后：後（后来类）vs 后 不变（皇后类）
        "后来" to "後來", "最后" to "最後", "然后" to "然後", "之后" to "之後",
        "后期" to "後期", "后天" to "後天", "皇后" to "皇后", "王后" to "王后",
        "太后" to "太后", "后妃" to "后妃", "后果" to "後果", "后悔" to "後悔",
        // 面：麵（食物类）vs 面 不变（见面类）
        "面条" to "麵條", "面包" to "麵包", "面粉" to "麵粉", "面馆" to "麵館",
        "见面" to "見面", "表面" to "表面", "方面" to "方面", "难免" to "難免",
        "当面" to "當面", "对面" to "對面", "上面" to "上面", "下面" to "下面",
        // 里：裡（这里类）vs 里 不变（里程/公里类）
        "这里" to "這裡", "那里" to "那裡", "家里" to "家裡", "屋里" to "屋裡",
        "里面" to "裡面", "公里" to "公里", "里程" to "里程", "里边" to "裡邊",
        // 只：隻（量词类）vs 只 不变（只有类）
        "一只" to "一隻", "两只" to "兩隻", "几只" to "幾隻", "只有" to "只有",
        "只要" to "只要", "只手" to "隻手", "只是" to "只是",
        // 台：颱（台风）/ 臺（舞台类）vs 台 不变（电台类）
        "台风" to "颱風", "台湾" to "台灣", "舞台" to "舞臺", "台阶" to "臺階",
        "台词" to "臺詞", "台上" to "臺上", "电台" to "電台", "台上台下" to "臺上臺下",
        // 系：關係 vs 系統（系 不变）
        "关系" to "關係", "联系" to "聯繫", "系列" to "系列", "系统" to "系統",
        "体系" to "體系", "系主任" to "系主任",
        // 历、余、松、折、范、姜、钟、了 的常见词组
        "历史" to "歷史", "日历" to "日曆", "经历" to "經歷", "历程" to "歷程",
        "许多" to "許多", "剩余" to "剩餘", "余下" to "餘下", "业余" to "業餘",
        "松树" to "松樹", "松软" to "鬆軟", "轻松" to "輕鬆",
        "折纸" to "摺紙", "打折" to "打折",
        "范围" to "範圍", "范文" to "範文", "模范" to "模範",
        "生姜" to "生薑", "姜丝" to "薑絲",
        "钟表" to "鐘錶", "钟楼" to "鐘樓", "时钟" to "時鐘", "钟点" to "鐘點",
        "了解" to "瞭解", "了不起" to "了不起"
    )
}
