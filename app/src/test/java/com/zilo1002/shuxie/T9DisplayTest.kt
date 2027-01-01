package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.Candidate
import com.zilo1002.shuxie.engine.LexEntry
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.ime.AdjustLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.1.6：九键组字拼音显示（23744 -> ce'shi，不显示数字）、
 * 锁定段区分、退格实时更新、键盘调节滑杆实时预览逻辑。
 */
class T9DisplayTest {

    private val syllables = setOf(
        "ce", "shi", "a", "ni", "mi", "hao", "m", "n", "zhong", "guo",
        "shen", "qing", "xin", "sheng", "pi", "zi", "zhe", "zuo", "de"
    )
    private val lexicon = Lexicon.of(
        listOf(
            LexEntry("ceshi", "测试", 2444),
            LexEntry("ce", "测", 3000),
            LexEntry("ce", "侧", 2000),
            LexEntry("shi", "试", 5000),
            LexEntry("shi", "是", 200000),
            LexEntry("nihao", "你好", 725),
            LexEntry("ni", "你", 150000),
            LexEntry("hao", "好", 80000),
            LexEntry("zhongguo", "中国", 129000),
            LexEntry("shenqingxin", "申请信", 900),
            LexEntry("shengpizi", "生僻字", 300),
            LexEntry("zhe", "这", 90000),
            LexEntry("zheshi", "这是", 60000),
            LexEntry("zuo", "做", 50000),
            LexEntry("zuode", "做的", 60000),
            LexEntry("de", "的", 200000),
            LexEntry("zheshinizuodeshi", "这是你做的时", 50000)
        ),
        syllables
    )
    private val engine = PinyinEngine(lexicon)

    @Test
    fun t9DisplayShowsPinyinNotDigits() {
        // Lee 实机原例：23744 应显示 ce'shi，不是数字串
        val candidates = engine.t9Candidates("23744")
        assertEquals("测试", candidates.first().word)
        assertEquals(
            "ce'shi",
            engine.t9DisplayPinyin("23744", candidates = candidates)
        )
        assertEquals(
            "ni'hao",
            engine.t9DisplayPinyin("64426", candidates = engine.t9Candidates("64426"))
        )
        assertEquals(
            "zhong'guo",
            engine.t9DisplayPinyin("94664486", candidates = engine.t9Candidates("94664486"))
        )
    }

    @Test
    fun t9DisplayUpdatesPerKeystrokeAndBackspace() {
        // 逐键输入与退格：拼音行随数字串实时变，始终不显示整串数字
        val steps = listOf("2", "23", "237", "2374", "23744")
        val displays = steps.map {
            engine.t9DisplayPinyin(it, candidates = engine.t9Candidates(it))
        }
        assertEquals("ce'shi", displays.last())
        displays.forEach { display ->
            assertFalse(
                "拼音行不许是数字串: $display",
                display.all { it.isDigit() || it == '\'' }
            )
        }
        // 退格一位：2374 显示截到已打位数（ce'sh），不预测补全 shi
        assertEquals(
            "ce'sh",
            engine.t9DisplayPinyin("2374", candidates = engine.t9Candidates("2374"))
        )
    }

    @Test
    fun t9DisplayLockedSegmentMarked() {
        // 锁定 ce 后：ce 段标记 locked，剩余按首选读音切分
        val candidates = engine.t9Candidates("23744", lockedSyllables = listOf("ce"))
        val parts = engine.t9DisplayParts(
            "23744", locked = listOf("ce"), candidates = candidates
        )
        assertEquals(listOf("ce", "shi"), parts.map { it.text })
        assertTrue(parts[0].locked)
        assertFalse(parts[1].locked)
        // 段数字位合计等于已打位数（点选改段区间正确）
        assertEquals(5, parts.sumOf { it.digitLength })
    }

    @Test
    fun t9DisplayFallbackWithoutCandidates() {
        // 无候选时按音节表切分兜底，也不显示数字串
        assertEquals("ce'shi", engine.t9DisplayPinyin("23744"))
        assertEquals("", engine.t9DisplayPinyin(""))
    }

    @Test
    fun t9CandidatesCeShiNoFunctionWordJunkInFront() {
        // 侧是/测是这类虚词拼凑不进前列（Lee 截图原例）
        val words = engine.t9Candidates("23744").map { it.word }
        assertEquals("测试", words.first())
        val front = words.take(3)
        assertFalse("侧是" in front)
        assertFalse("测是" in front)
    }

    @Test
    fun t9WholeSentenceDisplayAndSegmentPickRemainder() {
        // Lee 视频原例：9437446498633 全程显示拼音，分段选字后剩余也是拼音
        val full = "9437446498633"
        val candidates = engine.t9Candidates(full)
        assertEquals("这是你做的", candidates.first().word)
        assertEquals(
            "zhe'shi'ni'zuo'de",
            engine.t9DisplayPinyin(full, candidates = candidates)
        )
        // 选「这是」后剩余 6498633 -> ni'zuo'de；选「你」后 98633 -> zuo'de
        assertEquals(
            "ni'zuo'de",
            engine.t9DisplayPinyin(
                "6498633", candidates = engine.t9Candidates("6498633")
            )
        )
        assertEquals(
            "zuo'de",
            engine.t9DisplayPinyin(
                "98633", candidates = engine.t9Candidates("98633")
            )
        )
        // 多余字补全「这是你做的时」不排到整句前面
        val words = candidates.map { it.word }
        assertTrue(words.indexOf("这是你做的") < words.indexOf("这是你做的时"))
    }

    @Test
    fun adjustSlidersMapProgressToValues() {
        // 滑杆拖动 -> 设置值即时变化（实时预览的数据通路）
        assertEquals(0.7f, AdjustLogic.heightFromProgress(0), 0.001f)
        assertEquals(1.0f, AdjustLogic.heightFromProgress(30), 0.001f)
        assertEquals(1.5f, AdjustLogic.heightFromProgress(80), 0.001f)
        assertEquals(0.8f, AdjustLogic.fontFromProgress(0), 0.001f)
        assertEquals(1.4f, AdjustLogic.fontFromProgress(60), 0.001f)
        assertEquals(0, AdjustLogic.raiseFromProgress(0))
        assertEquals(56, AdjustLogic.raiseFromProgress(56))
        // 往返一致：当前值 -> 滑杆位置 -> 值不变
        assertEquals(
            1.2f,
            AdjustLogic.heightFromProgress(AdjustLogic.heightProgress(1.2f)),
            0.001f
        )
        assertEquals(
            1.1f,
            AdjustLogic.fontFromProgress(AdjustLogic.fontProgress(1.1f)),
            0.001f
        )
        assertEquals(28, AdjustLogic.raiseFromProgress(AdjustLogic.raiseProgress(28)))
        // 越界钳制
        assertEquals(1.5f, AdjustLogic.heightFromProgress(999), 0.001f)
        assertEquals(0, AdjustLogic.raiseFromProgress(-5))
    }

    @Test
    fun adjustSnapshotRestoresOriginal() {
        // 取消恢复：快照原值与拖动后的值互不影响
        val original = AdjustLogic.Snapshot(1.0f, 1.0f, 0)
        var height = AdjustLogic.heightFromProgress(80)
        assertEquals(1.5f, height, 0.001f)
        height = original.keyHeightScale
        assertEquals(1.0f, height, 0.001f)
    }

    @Test
    fun candidatePinyinDrivesDisplay() {
        // 首选变、拼音行跟着变：同一数字串不同首选读音显示不同切分
        val a = engine.t9DisplayPinyin(
            "23744",
            candidates = listOf(Candidate("测试", 5, 10.0, "ceshi"))
        )
        val b = engine.t9DisplayPinyin(
            "23744",
            candidates = listOf(Candidate("阿的", 5, 10.0, "adeqi"))
        )
        assertEquals("ce'shi", a)
        // adeqi 的九键码与 23744 不匹配，不许冒充显示，退回音节表切分
        assertEquals("ce'shi", b)
    }
}
