package com.zilo1002.shuxie.engine

/**
 * 日语罗马字 -> 假名转换 + 基础汉字转换候选。
 * 纯逻辑，可单元测试。
 */
object Kana {
    private val TABLE: Map<String, String> = buildMap {
        val rows = listOf(
            "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
            "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
            "sa" to "さ", "shi" to "し", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
            "ta" to "た", "chi" to "ち", "ti" to "ち", "tsu" to "つ", "tu" to "つ",
            "te" to "て", "to" to "と",
            "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
            "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
            "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
            "ya" to "や", "yu" to "ゆ", "yo" to "よ",
            "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
            "wa" to "わ", "wo" to "を",
            "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
            "za" to "ざ", "ji" to "じ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
            "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
            "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
            "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
            "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
            "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ",
            "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ",
            "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
            "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
            "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
            "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
            "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
            "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ",
            "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
            "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
            "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
            "wi" to "うぃ", "we" to "うぇ",
            "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
            "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ", "xtu" to "っ", "xtsu" to "っ",
            "-" to "ー"
        )
        putAll(rows)
    }

    data class Result(val kana: String, val rest: String)

    /**
     * 把罗马字转成假名。[Result.rest] 是尚未凑成音节的尾巴（组字中显示）。
     * 处理促音（双写辅音）、ん（nn / 辅音前的 n）。
     */
    fun convert(romaji: String): Result {
        val s = romaji.lowercase()
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            // 促音：双写辅音（nn 除外）
            if (i + 1 < s.length && s[i] == s[i + 1] && s[i] in "bcdfghjklmpqrstvwxz") {
                out.append('っ')
                i++
                continue
            }
            // ん
            if (s[i] == 'n') {
                val next = s.getOrNull(i + 1)
                if (next == 'n') {
                    // 两个 n 连写有歧义：
                    // - 第二个 n 能起 na/ni/nu/ne/no/nya… 音节时，它是下一音节的
                    //   声母，第一个 n 单独成 ん、只前进一位
                    //   （konnichiha -> こんにちは、henna -> へんな；
                    //    旧规则无条件吃掉 nn 会把 ni 的声母吞掉，出来「こんいちは」）；
                    // - 不能起音节时（词尾 kann、仅剩的 nn 等），nn 整体读作 ん。
                    val fromSecond = s.substring(i + 1)
                    val secondOnset = listOf(
                        "nya", "nyu", "nyo", "na", "ni", "nu", "ne", "no"
                    ).any { fromSecond.startsWith(it) }
                    out.append('ん')
                    i += if (secondOnset) 1 else 2
                    continue
                }
                if (next != null && next !in "aiueoy") {
                    out.append('ん')
                    i++
                    continue
                }
                if (next == null) {
                    // 末尾单个 n 先留作 rest，等用户继续输入；上屏时由调用方处理
                    return Result(out.toString(), s.substring(i))
                }
            }
            var matched: String? = null
            var matchedLen = 0
            for (len in minOf(4, s.length - i) downTo 1) {
                val sub = s.substring(i, i + len)
                val kana = TABLE[sub]
                if (kana != null) {
                    matched = kana
                    matchedLen = len
                    break
                }
            }
            if (matched == null) {
                // 剩余部分可能是未完成音节
                return Result(out.toString(), s.substring(i))
            }
            out.append(matched)
            i += matchedLen
        }
        return Result(out.toString(), "")
    }

    /** 上屏时把尾巴也定下来（末尾 n -> ん，其余原样保留罗马字）。 */
    fun finalize(romaji: String): String {
        val r = convert(romaji)
        val tail = if (r.rest == "n") "ん" else r.rest
        return r.kana + tail
    }

    /** 基础汉字转换词典：假名读音 -> 候选（常用词）。 */
    val CONVERSIONS: Map<String, List<String>> = mapOf(
        "ありがとう" to listOf("ありがとう", "有難う"),
        "こんにちは" to listOf("こんにちは", "今日は"),
        "こんばんは" to listOf("こんばんは", "今晩は"),
        "おはよう" to listOf("おはよう", "お早う"),
        "すみません" to listOf("すみません", "済みません"),
        "お願い" to listOf("お願い"),
        "おねがい" to listOf("お願い"),
        "わたし" to listOf("私", "わたし"),
        "あなた" to listOf("あなた", "貴方"),
        "かれ" to listOf("彼"),
        "かのじょ" to listOf("彼女"),
        "ともだち" to listOf("友達", "友だち"),
        "せんせい" to listOf("先生"),
        "がくせい" to listOf("学生"),
        "にほん" to listOf("日本"),
        "にほんご" to listOf("日本語"),
        "ちゅうごく" to listOf("中国"),
        "ちゅうごくご" to listOf("中国語"),
        "かんこく" to listOf("韓国"),
        "えいご" to listOf("英語"),
        "でんしゃ" to listOf("電車"),
        "くるま" to listOf("車"),
        "でんわ" to listOf("電話"),
        "けいたい" to listOf("携帯"),
        "パソコン" to listOf("パソコン"),
        "ぱそこん" to listOf("パソコン"),
        "しごと" to listOf("仕事"),
        "かいしゃ" to listOf("会社"),
        "がっこう" to listOf("学校"),
        "びょういん" to listOf("病院"),
        "ぎんこう" to listOf("銀行"),
        "えき" to listOf("駅"),
        "みせ" to listOf("店"),
        "いえ" to listOf("家"),
        "へや" to listOf("部屋"),
        "まち" to listOf("町", "街"),
        "くに" to listOf("国"),
        "ひと" to listOf("人"),
        "こども" to listOf("子供", "子ども"),
        "おとこ" to listOf("男"),
        "おんな" to listOf("女"),
        "ちち" to listOf("父"),
        "はは" to listOf("母"),
        "あに" to listOf("兄"),
        "あね" to listOf("姉"),
        "おとうと" to listOf("弟"),
        "いもうと" to listOf("妹"),
        "きょう" to listOf("今日"),
        "あした" to listOf("明日"),
        "きのう" to listOf("昨日"),
        "いま" to listOf("今"),
        "あさ" to listOf("朝"),
        "よる" to listOf("夜"),
        "ひる" to listOf("昼"),
        "じかん" to listOf("時間"),
        "でんき" to listOf("電気"),
        "てんき" to listOf("天気"),
        "あめ" to listOf("雨", "飴"),
        "ゆき" to listOf("雪"),
        "うみ" to listOf("海"),
        "やま" to listOf("山"),
        "かわ" to listOf("川", "河"),
        "はな" to listOf("花", "鼻"),
        "いぬ" to listOf("犬"),
        "ねこ" to listOf("猫"),
        "さかな" to listOf("魚"),
        "とり" to listOf("鳥"),
        "たべもの" to listOf("食べ物"),
        "のみもの" to listOf("飲み物"),
        "みず" to listOf("水"),
        "おちゃ" to listOf("お茶"),
        "ごはん" to listOf("ご飯", "御飯"),
        "すし" to listOf("寿司", "すし"),
        "らーめん" to listOf("ラーメン"),
        "おいしい" to listOf("美味しい", "おいしい"),
        "たのしい" to listOf("楽しい"),
        "うれしい" to listOf("嬉しい"),
        "かなしい" to listOf("悲しい"),
        "おおきい" to listOf("大きい"),
        "ちいさい" to listOf("小さい"),
        "あたらしい" to listOf("新しい"),
        "ふるい" to listOf("古い"),
        "たかい" to listOf("高い"),
        "やすい" to listOf("安い"),
        "はやい" to listOf("早い", "速い"),
        "おそい" to listOf("遅い"),
        "いそがしい" to listOf("忙しい"),
        "ひま" to listOf("暇"),
        "げんき" to listOf("元気"),
        "だいじょうぶ" to listOf("大丈夫"),
        "ほんとう" to listOf("本当"),
        "たぶん" to listOf("多分"),
        "いつも" to listOf("いつも", "何時も"),
        "ときどき" to listOf("時々"),
        "とても" to listOf("とても", "迚も"),
        "すこし" to listOf("少し"),
        "たくさん" to listOf("沢山", "たくさん"),
        "いく" to listOf("行く"),
        "くる" to listOf("来る"),
        "かえる" to listOf("帰る", "変える", "買える"),
        "たべる" to listOf("食べる"),
        "のむ" to listOf("飲む"),
        "みる" to listOf("見る"),
        "きく" to listOf("聞く", "聴く"),
        "はなす" to listOf("話す"),
        "よむ" to listOf("読む"),
        "かく" to listOf("書く"),
        "かう" to listOf("買う"),
        "あう" to listOf("会う", "合う"),
        "しる" to listOf("知る"),
        "わかる" to listOf("分かる", "判る"),
        "おもう" to listOf("思う"),
        "する" to listOf("する", "為る"),
        "ある" to listOf("ある", "有る", "在る"),
        "いる" to listOf("いる", "居る", "要る"),
        "なる" to listOf("なる", "成る"),
        "できる" to listOf("できる", "出来る"),
        "あい" to listOf("愛", "相"),
        "こころ" to listOf("心"),
        "ことば" to listOf("言葉"),
        "もじ" to listOf("文字"),
        "かんじ" to listOf("漢字", "感じ"),
        "ひらがな" to listOf("平仮名", "ひらがな"),
        "かたかな" to listOf("片仮名", "カタカナ"),
        "しゅくだい" to listOf("宿題"),
        "しけん" to listOf("試験"),
        "べんきょう" to listOf("勉強"),
        "れんしゅう" to listOf("練習"),
        "しつもん" to listOf("質問"),
        "こたえ" to listOf("答え"),
        "もんだい" to listOf("問題"),
        "いみ" to listOf("意味"),
        "りゆう" to listOf("理由"),
        "ばしょ" to listOf("場所"),
        "ちず" to listOf("地図"),
        "りょこう" to listOf("旅行"),
        "しゃしん" to listOf("写真"),
        "えいが" to listOf("映画"),
        "おんがく" to listOf("音楽"),
        "うた" to listOf("歌"),
        "ほん" to listOf("本"),
        "しんぶん" to listOf("新聞"),
        "てがみ" to listOf("手紙"),
        "めーる" to listOf("メール"),
        "あいさつ" to listOf("挨拶"),
        "やくそく" to listOf("約束"),
        "じゅんび" to listOf("準備"),
        "かんたん" to listOf("簡単"),
        "たいへん" to listOf("大変"),
        "べんり" to listOf("便利"),
        "ふべん" to listOf("不便"),
        "あんぜん" to listOf("安全"),
        "きけん" to listOf("危険"),
        "ゆうめい" to listOf("有名"),
        "しんせつ" to listOf("親切"),
        "ていねい" to listOf("丁寧"),
        "まじめ" to listOf("真面目")
    )

    /** 给定组字中的假名，返回转换候选（假名本身在前或按词典顺序）。 */
    fun candidates(kana: String): List<String> {
        if (kana.isEmpty()) return emptyList()
        val hits = CONVERSIONS[kana].orEmpty()
        val out = LinkedHashSet<String>()
        out += hits
        out += kana
        // 前缀匹配的更长词
        for ((reading, words) in CONVERSIONS) {
            if (reading.length > kana.length && reading.startsWith(kana)) {
                out += words.first()
            }
            if (out.size >= 20) break
        }
        return out.toList()
    }
}
