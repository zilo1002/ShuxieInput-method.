package audit

import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import java.io.File
import kotlin.system.exitProcess

/**
 * 候选系统性审计门禁（Lee 要求：不能我说一个修一个）。
 * 每版自检必须跑 tools/audit_candidates.sh，审计不过不许打包交付。
 *
 * 覆盖类别（按根因类别查，不按单个词打地鼠）：
 * 1. 全部音节单字召回（全键 + 九键双路）
 * 2. GB2312 一级常用字（3755）单打可达
 * 3. 词库词条按拼音召回抽样（全键 + 九键）
 * 4. 候选无 ○/� 占位符
 * 5. 单字覆盖数（Unihan 接入后 >= 41000）与生僻字抽样可打
 * 6. 实机原例回归（测试/你好/这是你做的/别抠嘴/别抠嘴单字）
 */
fun main(args: Array<String>) {
    val assets = File(args.getOrElse(0) { "app/src/main/assets" })
    val t0 = System.currentTimeMillis()
    val lexicon = Lexicon.load(
        File(assets, "lexicon.tsv").inputStream(),
        File(assets, "boost.tsv").inputStream(),
        File(assets, "syllables.txt").readText(),
        File(assets, "cedict.tsv").inputStream(),
        File(assets, "unihan.tsv").inputStream()
    )
    val loadMs = System.currentTimeMillis() - t0
    val engine = PinyinEngine(lexicon)
    var failures = 0
    fun check(name: String, ok: Boolean, detail: String) {
        println((if (ok) "PASS " else "FAIL ") + name + " | " + detail)
        if (!ok) failures++
    }

    val singles = lexicon.entries.filter { Lexicon.charCount(it.word) == 1 }
    val singleChars = singles.map { it.word }.toSet()
    check(
        "单字覆盖", singleChars.size >= 41000,
        "单字 ${singleChars.size}（Unihan 有读音约 4.14 万，目标 >=41000），" +
            "词条 ${lexicon.entries.size}，词库加载 ${loadMs}ms（桌面 JVM）"
    )

    // 1. 全部音节单字召回（双路）。无标准汉字的音节允许无单字。
    val noCharSyllables = setOf("biang", "bong", "cei", "din", "nia", "wong")
    val syllableFail = ArrayList<String>()
    for (syl in lexicon.syllables) {
        if (syl in noCharSyllables) continue
        val full = engine.candidates(syl)
        val nine = engine.t9Candidates(Lexicon.t9Code(syl))
        val fullOk = full.any { Lexicon.charCount(it.word) == 1 }
        val nineOk = nine.any { Lexicon.charCount(it.word) == 1 }
        if (!fullOk || !nineOk) syllableFail += "$syl(full=$fullOk,nine=$nineOk)"
    }
    check(
        "音节单字召回", syllableFail.isEmpty(),
        "音节 ${lexicon.syllables.size}，失败 ${syllableFail.size} ${syllableFail.take(10)}"
    )

    // 2. GB2312 一级常用字单打可达（单字索引 + 引擎候选抽样）
    val common = ArrayList<String>()
    for (qu in 16..55) {
        for (wei in 1..94) {
            val bytes = byteArrayOf((qu + 0xA0).toByte(), (wei + 0xA0).toByte())
            val ch = String(bytes, charset("GB2312"))
            // 无效区位解码为 ?/�，不算常用字
            if (ch.length == 1 && ch[0].code in 0x4E00..0x9FFF) common += ch
        }
    }
    val pinyinOf = singles.groupBy({ it.word }, { it.pinyin })
    val commonFail = common.filter { ch ->
        val pys = pinyinOf[ch].orEmpty()
        pys.isEmpty() || pys.none { py ->
            lexicon.singleChars(py).any { it.word == ch }
        }
    }
    check(
        "常用字单打可达", commonFail.isEmpty(),
        "GB2312一级 ${common.size} 字，失败 ${commonFail.size} ${commonFail.take(10)}"
    )

    // 3. 词条召回抽样（每 37 条取一，全键或九键前 60 含该词）
    val multi = lexicon.entries.filter { Lexicon.charCount(it.word) > 1 }
    var sampled = 0
    var recalled = 0
    val recallMiss = ArrayList<String>()
    for (i in multi.indices step 37) {
        val e = multi[i]
        sampled++
        val full = engine.candidates(e.pinyin).take(60).any { it.word == e.word }
        val nine = if (full) true else engine.t9Candidates(Lexicon.t9Code(e.pinyin))
            .take(60).any { it.word == e.word }
        if (full || nine) recalled++ else if (recallMiss.size < 10) {
            recallMiss += "${e.pinyin}/${e.word}"
        }
    }
    val recallRate = if (sampled == 0) 0.0 else recalled * 100.0 / sampled
    check(
        "词条召回抽样", recallRate >= 85.0,
        "抽样 $sampled，召回 $recalled（${"%.1f".format(recallRate)}%，门禁 >=85%）未召回例 $recallMiss"
    )

    // 4. 占位符：数据与候选都不许有 ○/�
    val placeholderData = lexicon.entries.count {
        it.word.contains('○') || it.word.contains('�')
    }
    check("候选无占位符", placeholderData == 0, "词库占位条目 $placeholderData")

    // 5. 生僻字抽样（unihan.tsv 每 997 条取一，展开候选可达）
    val unihanLines = File(assets, "unihan.tsv").readLines()
        .mapNotNull { line ->
            val p = line.split("\t")
            if (p.size >= 2) p[0] to p[1] else null
        }
    var rareSampled = 0
    var rareOk = 0
    for (i in unihanLines.indices step 997) {
        val (py, ch) = unihanLines[i]
        rareSampled++
        if (engine.candidates(py).any { it.word == ch }) rareOk++
    }
    check(
        "生僻字抽样可打", rareSampled > 0 && rareOk == rareSampled,
        "抽样 $rareSampled，可达 $rareOk"
    )

    // 6. 实机原例回归
    fun topWords(digits: String, n: Int = 10): List<String> =
        engine.t9Candidates(digits).take(n).map { it.word }
    val ceshi = topWords("23744")
    check(
        "原例23744测试", ceshi.firstOrNull() == "测试" &&
            "侧是" !in ceshi.take(3) && "测是" !in ceshi.take(3),
        "前十 $ceshi"
    )
    val sentence = topWords("9437446498633")
    check(
        "原例这是你做的", sentence.firstOrNull() == "这是你做的",
        "前十 $sentence"
    )
    val bieKouZui = topWords("243568984")
    check(
        "原例别抠嘴", "别抠嘴" in bieKouZui.take(3) &&
            bieKouZui.none { it.contains('○') },
        "前十 $bieKouZui"
    )
    val bie = engine.candidates("bie").take(10).map { it.word }
    val kou = engine.candidates("kou").take(10).map { it.word }
    val zui = engine.candidates("zui").take(10).map { it.word }
    check(
        "原例别抠嘴单字", "别" in bie && "抠" in kou && "口" in kou &&
            "嘴" in zui && "最" in zui,
        "bie前十 $bie / kou前十 $kou / zui前十 $zui"
    )
    val display = engine.t9DisplayPinyin(
        "23744", candidates = engine.t9Candidates("23744")
    )
    val display2 = engine.t9DisplayPinyin(
        "9437446498633", candidates = engine.t9Candidates("9437446498633")
    )
    check(
        "九键拼音显示", display == "ce'shi" && display2 == "zhe'shi'ni'zuo'de",
        "23744->$display，9437446498633->$display2"
    )

    // 7. 候选数量/去重/单字门禁（Lee 对比视频：bi'ci 只剩 3 个还有重复）
    val quantityCases = listOf(
        "bici" to engine.candidates("bici", limit = 80),
        "2424" to engine.t9Candidates("2424", limit = 80),
        "2424锁定bi/ci" to engine.t9Candidates(
            "2424", limit = 80, lockedSyllables = listOf("bi", "ci")
        ),
        "5264826546" to engine.t9Candidates("5264826546", limit = 80),
        "kanhuanjin" to engine.candidates("kanhuanjin", limit = 80),
        "9489436锁定zhu/zhen" to engine.t9Candidates(
            "9489436", limit = 80, lockedSyllables = listOf("zhu", "zhen")
        )
    )
    for ((name, cands) in quantityCases) {
        val words = cands.map { it.word }
        val dup = words.size - words.toSet().size
        val singlesIn12 = cands.take(12).count { Lexicon.charCount(it.word) == 1 }
        check(
            "候选数量-$name",
            cands.size >= 20 && dup == 0 && singlesIn12 >= 3,
            "候选 ${cands.size}，重复 $dup，前12单字 $singlesIn12，前十 ${words.take(10)}"
        )
    }
    val biCiTop = engine.t9Candidates("2424", limit = 80).take(10).map { it.word }
    check(
        "原例bi'ci", "彼此" in biCiTop,
        "九键2424前十 $biCiTop，展开候选 ${engine.t9Candidates("2424", limit = 80).size}"
    )

    val zhuZhen = engine.t9Candidates("9489436", limit = 80)
    check(
        "原例逐真", zhuZhen.firstOrNull()?.word == "逐真" &&
            zhuZhen.size >= 20,
        "九键9489436前十 ${zhuZhen.take(10).map { it.word }}，候选 ${zhuZhen.size}"
    )


    // 8. 候选与组字拼音对应（Lee 实机：cheng'qi'fen'd 候选全是比/别/此/被）
    val chengDigits = "24364743363"
    val chengCands = engine.t9Candidates(chengDigits, limit = 80)
    val chengTop = chengCands.take(10).map { it.word }
    val unrelated = setOf("比", "别", "此", "被", "雌", "蹩", "哎", "爱", "车", "必", "刺")
    val chengSingles = chengCands.take(20)
        .filter { Lexicon.charCount(it.word) == 1 }
    check(
        "原例cheng'qi'fen'd候选对应",
        chengTop.none { it in unrelated } &&
            chengSingles.all { it.pinyin.length >= 4 } &&
            chengCands.take(15).any { it.word == "乘" || it.word == "成" },
        "前十 $chengTop，前20单字 ${chengSingles.map { it.word + "/" + it.pinyin }}"
    )
    val chengDisplay = engine.t9DisplayPinyin(chengDigits, candidates = chengCands)
    check(
        "拼音行分隔符只有撇号",
        !chengDisplay.contains(',') && !chengDisplay.contains('，') &&
            chengDisplay.contains('\''),
        "24364743363->$chengDisplay"
    )
    // 长串组字抽样：前 12 单字读音必须是首音节量级（长度>=3），
    // 不许 2 位短前缀单字（比/此类）占位
    val longCases = listOf(
        "24364743363", "9437446498633", "5264826546", "9489436"
    )
    val relevanceFail = longCases.filter { digits ->
        engine.t9Candidates(digits, limit = 80).take(12)
            .filter { Lexicon.charCount(it.word) == 1 }
            .any { it.pinyin.length < 3 }
    }
    check(
        "长串候选单字相关性", relevanceFail.isEmpty(),
        "抽样 ${longCases.size} 串，失败 $relevanceFail"
    )

    // 9. 全量单字覆盖（Lee 实机：很多单字打不出来）：每条单字词条按其拼音
    // 在全键候选中、按九键码在九键候选中都必须可达（不只抽样、不只每音节一个）
    val singlesByPy = singles.groupBy { it.pinyin }
    var covMissFull = 0
    var covMissFullEx = ArrayList<String>()
    for ((py, es) in singlesByPy) {
        val words = engine.candidates(py).map { it.word }.toSet()
        for (e in es) {
            if (e.word !in words) {
                covMissFull++
                if (covMissFullEx.size < 10) covMissFullEx += "$py/${e.word}"
            }
        }
    }
    check(
        "全量单字覆盖-全键", covMissFull == 0,
        "单字词条 ${singles.size}，未达 $covMissFull 例 $covMissFullEx"
    )
    var covMiss9 = 0
    var covMiss9Ex = ArrayList<String>()
    val codeCache = HashMap<String, Set<String>>()
    for (e in singles) {
        val code = Lexicon.t9Code(e.pinyin)
        val words = codeCache.getOrPut(code) {
            engine.t9Candidates(code).map { it.word }.toSet()
        }
        if (e.word !in words) {
            covMiss9++
            if (covMiss9Ex.size < 10) covMiss9Ex += "${e.pinyin}/${e.word}"
        }
    }
    check(
        "全量单字覆盖-九键", covMiss9 == 0,
        "未达 $covMiss9 例 $covMiss9Ex"
    )
    // 10. 锁定音节路径单字覆盖：左侧音节列锁一音节后，该音节单字全部可达
    var covMissLock = 0
    var covMissLockEx = ArrayList<String>()
    for ((syl, es) in singlesByPy) {
        val words = engine.t9Candidates(
            Lexicon.t9Code(syl), lockedSyllables = listOf(syl)
        ).map { it.word }.toSet()
        for (e in es) {
            if (e.word !in words) {
                covMissLock++
                if (covMissLockEx.size < 10) covMissLockEx += "$syl/${e.word}"
            }
        }
    }
    check(
        "锁定路径单字覆盖", covMissLock == 0,
        "未达 $covMissLock 例 $covMissLockEx"
    )
    // 11. 分词隔断路径首段单字覆盖抽查（单字最多的 16 个音节作首段）
    val sepSyls = singlesByPy.entries.sortedByDescending { it.value.size }.take(16)
    var sepFail = ArrayList<String>()
    for ((syl, es) in sepSyls) {
        val fullWords = engine.candidates("$syl'a").map { it.word }.toSet()
        if (es.any { it.word !in fullWords }) sepFail += "full:$syl"
        val code = Lexicon.t9Code(syl)
        val t9Words = engine.t9Candidates(
            code + "2", separators = setOf(code.length)
        ).map { it.word }.toSet()
        val firstSingles = lexicon.singleCharsByT9(code).map { it.word }
        if (firstSingles.any { it !in t9Words }) sepFail += "t9:$syl"
    }
    check(
        "分词路径首段单字覆盖", sepFail.isEmpty(),
        "抽查音节 ${sepSyls.map { it.key }}，失败 $sepFail"
    )

    println(if (failures == 0) "AUDIT PASS" else "AUDIT FAIL ($failures)")
    if (failures > 0) exitProcess(1)
}
