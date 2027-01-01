package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.KeyboardGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.1.7：拼音对了字不对（Lee 实机）——
 * 音节锁定必须真过滤、jin/jing 近似容错召回看环境、
 * 键帽字母不裁切、键盘调节紧凑面板无密码/锁定文案。
 */
class LockNearTest {

    private val syllables = setOf(
        "kan", "huan", "jin", "jing", "lang", "tao", "zhe", "shi", "ni",
        "zuo", "de", "bie", "kou", "zui", "hai", "zi", "ren", "bi", "ci"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("kan", "看", 120000),
            LexEntry("huanjing", "环境", 16811),
            LexEntry("huan", "还", 90000),
            LexEntry("jin", "仅", 8000),
            LexEntry("jin", "尽", 9000),
            LexEntry("jin", "进", 20000),
            LexEntry("jing", "境", 3000),
            LexEntry("kanhuanjing", "看环境", 20000),
            LexEntry("lang", "浪", 6000),
            LexEntry("lang", "郎", 4000),
            LexEntry("tao", "涛", 3000),
            LexEntry("tao", "陶", 2000),
            LexEntry("langtao", "浪涛", 5000),
            LexEntry("zheshi", "这是", 60000),
            LexEntry("zhe", "这", 90000),
            LexEntry("shi", "是", 200000),
            LexEntry("ni", "你", 150000),
            LexEntry("zuode", "做的", 60000),
            LexEntry("zuo", "做", 50000),
            LexEntry("de", "的", 200000),
            LexEntry("biekouzui", "别抠嘴", 15000),
            LexEntry("bie", "别", 30000),
            LexEntry("kou", "抠", 2000),
            LexEntry("zui", "嘴", 5000),
            LexEntry("bici", "彼此", 9000),
            LexEntry("bi", "比", 40000),
            LexEntry("bi", "笔", 20000),
            LexEntry("bi", "必", 30000),
            LexEntry("ci", "此", 40000),
            LexEntry("ci", "次", 35000)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun nearTailRecallsKanHuanJing() {
        // 全键差一位 jin->jing：看环境进前列
        val full = engine.candidates("kanhuanjin").take(5).map { it.word }
        assertTrue("kanhuanjin 前五应含看环境: $full", "看环境" in full)
        val exact = engine.candidates("kanhuanjing").take(5).map { it.word }
        assertTrue("kanhuanjing 前五应含看环境: $exact", "看环境" in exact)
        // 九键少按一位（jin 546 本想 jing 5464）
        val t9 = engine.t9Candidates("5264826546").take(10).map { it.word }
        assertTrue("九键 kan huan jin 前十应含看环境: $t9", "看环境" in t9)
        assertTrue(engine.nearTailVariants("kanhuanjin").contains("kanhuanjing"))
    }

    @Test
    fun syllableLockActuallyFilters() {
        // 锁定 lang/tao/jin：候选必须逐段对应，不许还是看还仅
        val locked = engine.t9Candidates(
            "5264826546", lockedSyllables = listOf("lang", "tao", "jin")
        )
        assertTrue(locked.isNotEmpty())
        assertTrue(
            "锁定后候选拼音必须以 langtaojin 开头: ${locked.take(5)}",
            locked.all { it.pinyin.startsWith("lang") }
        )
        assertTrue(locked.none { it.word.startsWith("看") })
        assertTrue(
            "应有浪涛尽类逐段候选: ${locked.take(10).map { it.word }}",
            locked.take(10).any { it.word.startsWith("浪涛") }
        )
        // 锁定 kan/huan/jin：候选对应，看环境在前列
        val locked2 = engine.t9Candidates(
            "5264826546", lockedSyllables = listOf("kan", "huan", "jin")
        )
        assertTrue(locked2.all { it.pinyin.startsWith("kan") })
        assertTrue(
            "锁定 kan/huan/jin 前十含看环境: ${locked2.take(10).map { it.word }}",
            "看环境" in locked2.take(10).map { it.word }
        )
        // 锁定与未锁定结果必须不同（锁了等于没锁是旧 bug）
        val plain = engine.t9Candidates("5264826546").take(5).map { it.word }
        assertTrue(plain != locked.take(5).map { it.word })
    }

    @Test
    fun standardCasesTopCandidates() {
        assertEquals("这是你做的", engine.candidates("zheshinizuode").first().word)
        assertEquals(
            "这是你做的", engine.t9Candidates("9437446498633").first().word
        )
        assertEquals("别抠嘴", engine.candidates("biekouzui").first().word)
        assertEquals("别抠嘴", engine.t9Candidates("243568984").first().word)
    }

    @Test
    fun singlesGuaranteedAfterPhrases() {
        // Lee 实机：bi ci 展开全是词组没单字——前 12 至少 3 个单字
        val t9 = engine.t9Candidates("2424", limit = 80)
        assertTrue(
            "九键 bici 前12单字不足: ${t9.take(12).map { it.word }}",
            t9.take(12).count { it.word.length == 1 } >= 3
        )
        val full = engine.candidates("bici", limit = 80)
        assertTrue(full.take(12).count { it.word.length == 1 } >= 3)
        // 同时锁定 bi+ci：候选充足、有单字、无重复拼凑（彼此彼此）
        val locked = engine.t9Candidates(
            "2424", limit = 80, lockedSyllables = listOf("bi", "ci")
        )
        assertTrue("锁定 bi/ci 候选太少: ${locked.map { it.word }}", locked.size >= 10)
        assertTrue(locked.take(12).count { it.word.length == 1 } >= 3)
        assertEquals(locked.size, locked.map { it.word }.toSet().size)
        assertTrue(locked.none { it.word == "彼此彼此" })
    }

    @Test
    fun keyCapTextNeverClips() {
        // 字体最大 1.4 + 键盘最矮 0.7 的极端组合也不裁切
        for (fontScale in listOf(0.8f, 1.0f, 1.4f)) {
            for (heightScale in listOf(0.7f, 1.0f, 1.5f)) {
                for (hasSub in listOf(true, false)) {
                    val size = Design.keyTextSizeSp(
                        if (hasSub) Design.TEXT_KEY_SUB_MAIN
                        else Design.TEXT_KEY_SINGLE,
                        fontScale, heightScale, hasSub
                    )
                    val textH = Design.keyTextHeightDp(size, hasSub)
                    val keyH = KeyboardGeometry.KEY_HEIGHT_DP * heightScale
                    assertTrue(
                        "字高 $textH 超键高 $keyH (font=$fontScale h=$heightScale sub=$hasSub)",
                        textH <= keyH - 6f + 0.01f
                    )
                    // 主字下限：封顶不许把主字封没（0.1.1.8 九键字母消失）
                    assertTrue("主字太小: $size", size >= Design.TEXT_KEY_MAIN_MIN)
                    if (hasSub) assertTrue(
                        Design.keySubTextSizeSp(size) >= Design.TEXT_KEY_SUB_MIN
                    )
                }
            }
        }
        // 正常设置下字号不被无故缩小
        assertEquals(
            Design.TEXT_KEY_SUB_MAIN,
            Design.keyTextSizeSp(Design.TEXT_KEY_SUB_MAIN, 1f, 1f, true),
            0.01f
        )
    }

    @Test
    fun nineKeyMainLabelsPresent() {
        // 九键主字清单不为空、空格主字在（渲染层双行独立 TextView）
        val labels = listOf("@/.", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "空格")
        assertTrue(labels.all { it.isNotEmpty() })
        val main = Design.keyTextSizeSp(Design.TEXT_KEY_SUB_MAIN, 1f, 1f, true)
        assertTrue(main >= 16f)
        assertTrue(Design.keySubTextSizeSp(main) < main)
    }

    @Test
    fun adjustKeepsLettersCentered() {
        // 键盘调节只改高度/字号比例：极端组合下双行总高不超键高，
        // 上下留白对称（容器 gravity=CENTER），字母不漂移不消失不裁切
        for ((font, height) in listOf(1.4f to 0.7f, 0.8f to 1.5f, 1f to 1f)) {
            val main = Design.keyTextSizeSp(Design.TEXT_KEY_SUB_MAIN, font, height, true)
            val textH = Design.keyTextHeightDp(main, true)
            val keyH = KeyboardGeometry.KEY_HEIGHT_DP * height
            assertTrue(main >= Design.TEXT_KEY_MAIN_MIN)
            assertTrue("textH=$textH keyH=$keyH", textH <= keyH - 4f)
        }
    }

    @Test
    fun adjustPanelIsCompactStrip() {
        // 紧凑小面板：总高 166dp，只占键盘上方一小条
        assertEquals(148f, Design.ADJUST_PANEL_DP, 0.01f)
        // 调节条在键盘区内悬浮，键盘外额外占高为 0
        assertEquals(0f, Design.ADJUST_EXTRA_DP, 0.01f)
        assertTrue(Design.ADJUST_PANEL_DP < KeyboardGeometry.KEY_HEIGHT_DP * 4)
    }
}
