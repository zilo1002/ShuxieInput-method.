package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.AssociationLogic
import com.zilo1002.shuxie.engine.S2T
import com.zilo1002.shuxie.engine.TraditionalOutput
import com.zilo1002.shuxie.ime.BgCrop
import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.FinishHideDecider
import com.zilo1002.shuxie.ime.KeyboardGeometry
import com.zilo1002.shuxie.ime.MiniKeyboardLogic
import com.zilo1002.shuxie.ime.ShiftLockLogic
import com.zilo1002.shuxie.ime.SkinBgResolve
import com.zilo1002.shuxie.ime.Skins
import com.zilo1002.shuxie.ime.ToolboxLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.1.3.4 批次回归：预览/真机同源、工具箱按行对齐、切应用自动关、
 * 横屏几何、繁体真生效、中文联想、游戏小键盘、双击大小写锁定。 */
class Batch0134Test {

    private fun resolve(
        night: Boolean = false,
        image: String = "a.jpg", video: String = "",
        imageAvail: Boolean = true, videoAvail: Boolean = false,
        startSec: Int = 0, endSec: Int = 5,
        alpha: Int = 100, frost: Int = 0,
        zoom: Float = 1f, cx: Float = 0.5f, cy: Float = 0.5f
    ) = SkinBgResolve.resolve(
        night, image, video, imageAvail, videoAvail,
        startSec, endSec, alpha, frost, zoom, cx, cy
    )

    @Test
    fun bgResolveNightHidesMediaAndBarsOpaque() {
        val eff = resolve(night = true)
        assertEquals(SkinBgResolve.Kind.NONE, eff.kind)
        assertFalse(eff.barTransparent)
        assertEquals(0, eff.frostOverlayAlpha)
    }

    @Test
    fun bgResolveImageVideoFallbackAndMissing() {
        assertEquals(SkinBgResolve.Kind.IMAGE, resolve().kind)
        assertTrue(resolve().barTransparent)
        // 图片缺失落视频（统一口径，不再预览/真机各判一次）
        val video = resolve(imageAvail = false, video = "b.mp4", videoAvail = true)
        assertEquals(SkinBgResolve.Kind.VIDEO, video.kind)
        assertTrue(video.barTransparent)
        // 都缺失回纯色，栏不透明
        val none = resolve(imageAvail = false)
        assertEquals(SkinBgResolve.Kind.NONE, none.kind)
        assertFalse(none.barTransparent)
        // 未配置视频名不算可用
        assertEquals(SkinBgResolve.Kind.NONE, resolve(image = "", imageAvail = false).kind)
    }

    @Test
    fun bgResolveVideoRangeGuardAndClamps() {
        val eff = resolve(image = "", imageAvail = false, video = "b.mp4",
            videoAvail = true, startSec = 5, endSec = 5, alpha = 150, frost = -3,
            zoom = 9f, cx = 2f, cy = -1f)
        assertEquals(5000, eff.startMs)
        assertEquals(6000, eff.endMs)
        assertEquals(100, eff.bgAlphaPct)
        assertEquals(0, eff.bgFrostPct)
        assertEquals(BgCrop.fromSettings(9f, 2f, -1f), eff.crop)
        assertEquals(4f, eff.crop.zoom, 0.001f)
    }

    @Test
    fun effectiveSkinNightIgnoresCustomAndEffects() {
        val base = Skins.get(0, nightMode = true)
        val eff = Skins.effective(0, true, 0xFF112233.toInt(), 0xFF445566.toInt(),
            0xFF778899.toInt(), 0xFFAABBCC.toInt(), 0, 100)
        assertEquals(base.bg, eff.bg)
        assertEquals(base.keyBg, eff.keyBg)
        assertEquals(base.accent, eff.accent)
    }

    @Test
    fun effectiveSkinDayCustomAndAlphaFloor() {
        val eff = Skins.effective(0, false, 0xFF112233.toInt(), 0, 0, 0, 0, 0)
        assertEquals(0xFF112233.toInt(), eff.bg)
        // 按键透明度下限 30%：alpha 通道至少约 76
        val alpha = (eff.keyBg ushr 24) and 0xFF
        assertTrue("key alpha floor: $alpha", alpha >= 76)
    }

    @Test
    fun toolboxRowsAlignedByConstruction() {
        val cell = ToolboxLayout.CELL_HEIGHT_DP
        val total = ToolboxLayout.iconRowHeightDp(cell) +
            ToolboxLayout.labelRowHeightDp(cell) +
            ToolboxLayout.CELL_PAD_TOP_DP + ToolboxLayout.CELL_PAD_BOTTOM_DP
        assertEquals(cell, total, 0.001f)
        // 3 行视口 = 3*(68+6)=222；14 格 4 行 = 296
        assertEquals(222f, ToolboxLayout.gridViewportHeightDp(3), 0.001f)
        assertEquals(296f, ToolboxLayout.gridViewportHeightDp(4), 0.001f)
    }

    @Test
    fun toolboxLabelsFitOneLineAcrossWidthsAndScales() {
        val labels = listOf(
            "皮肤 自定义", "皮肤 夜间", "抬高 42", "单手 左", "单手 右",
            "夜间 开", "繁体 关", "中文联想 开", "游戏小键盘 关",
            "自定义皮肤", "定制工具栏", "帮助与反馈", "键盘调节", "更多设置"
        )
        for (width in listOf(320f, 360f, 480f)) {
            val inner = ToolboxLayout.cellInnerWidthDp(width, 4)
            for (user in listOf(1.0f, 1.3f)) {
                for (sys in listOf(1.0f, 1.15f, 1.3f)) {
                    for (label in labels) {
                        val sp = ToolboxLayout.labelSp(
                            label, inner, Design.TEXT_PANEL_SMALL, user, sys
                        )
                        assertTrue(
                            "fit $label w=$width user=$user sys=$sys sp=$sp inner=$inner",
                            ToolboxLayout.fitsOneLine(label, inner, sp, user, sys)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun finishHideDeciderTokens() {
        val session = FinishHideDecider.Session()
        assertFalse(session.shouldHide(session.onFinish()))
        val token = session.onStart()
        assertTrue(session.shouldHide(session.onFinish()))
        // 同 App 换框：新 onStart 在延时内到达，旧凭据不再收键盘
        val token2 = session.onStart()
        assertFalse(session.shouldHide(token))
        assertTrue(session.shouldHide(session.onFinish()))
        assertTrue(token2 > token)
    }

    @Test
    fun landscapeGeometryBudgets() {
        assertEquals(242f, KeyboardGeometry.landscapeAreaBudgetDp(360f), 0.001f)
        assertEquals(202f, KeyboardGeometry.landscapeAreaBudgetDp(320f), 0.001f)
        assertEquals(150f, KeyboardGeometry.landscapeAreaBudgetDp(200f), 0.001f)
        assertTrue(KeyboardGeometry.isLandscapeDp(800f, 360f))
        assertFalse(KeyboardGeometry.isLandscapeDp(360f, 800f))
        assertFalse(KeyboardGeometry.isLandscapeDp(0f, 0f))
    }

    @Test
    fun pinnedPortraitUnchangedLandscapeCapped() {
        val nine = KeyboardGeometry.nineTotalDp(1.0f)
        // 竖屏回归：与 0.1.3.3 完全一致
        assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("NONE", false, false, 1.0f)!!, 0.001f)
        assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("SYMBOLS", false, false, 1.0f)!!, 0.001f)
        assertEquals(nine, KeyboardGeometry.pinnedAreaHeightDp("LANG", false, false, 1.0f)!!, 0.001f)
        assertEquals(null, KeyboardGeometry.pinnedAreaHeightDp("TOOLBOX", false, false, 1.0f))
        assertEquals(null, KeyboardGeometry.pinnedAreaHeightDp("TRANSLATE", false, false, 1.0f))
        assertEquals(null, KeyboardGeometry.pinnedAreaHeightDp("NONE", false, true, 1.0f))
        // 横屏：钉高钳进预算，高屏基本不压、矮屏钳到预算
        assertEquals(
            minOf(nine, 242f),
            KeyboardGeometry.pinnedAreaHeightDp("NONE", false, false, 1.0f, landscape = true, screenHeightDp = 360f)!!,
            0.001f
        )
        assertEquals(
            202f,
            KeyboardGeometry.pinnedAreaHeightDp("NONE", false, false, 1.0f, landscape = true, screenHeightDp = 320f)!!,
            0.001f
        )
        assertEquals(
            242f,
            KeyboardGeometry.pinnedAreaHeightDp("ADJUST", false, false, 1.0f, landscape = true, screenHeightDp = 360f)!!,
            0.001f
        )
        assertEquals(
            null,
            KeyboardGeometry.pinnedAreaHeightDp("TOOLBOX", false, false, 1.0f, landscape = true, screenHeightDp = 320f)
        )
    }

    @Test
    fun scrollAndHandwritingHeightsLandscape() {
        assertEquals(296f, KeyboardGeometry.scrollHeightDp(296f, false, 800f), 0.001f)
        assertEquals(202f, KeyboardGeometry.scrollHeightDp(296f, true, 360f), 0.001f)
        // 竖屏手写旧口径回归
        assertEquals(336f, KeyboardGeometry.handwritingPadHeightDp(true, 1.0f, false, 800f), 0.001f)
        assertEquals(
            KeyboardGeometry.keyHeightDp(3, 1.0f),
            KeyboardGeometry.handwritingPadHeightDp(false, 1.0f, false, 800f), 0.001f
        )
        // 横屏全屏手写钳在预算内
        val landFull = KeyboardGeometry.handwritingPadHeightDp(true, 1.0f, true, 360f)
        assertTrue(landFull in 96f..242f)
    }

    private fun s2tWithCommon(): S2T =
        S2T.load("𐀀𐀁汉漢语語习習学學长長城城国國时间時間来了來了")

    @Test
    fun traditionalCodepointPairingSurvivesAstral() {
        val s2t = s2tWithCommon()
        assertEquals("漢語", s2t.convert("汉语"))
        assertEquals("學習", s2t.convert("学习"))
        assertEquals("長城", s2t.convert("长城"))
        assertEquals("中國", s2t.convert("中国"))
    }

    @Test
    fun traditionalPhrasesBeatCharDefaults() {
        val s2t = s2tWithCommon()
        assertEquals("頭髮", s2t.convert("头发"))
        assertEquals("開發", s2t.convert("开发"))
        assertEquals("餅乾", s2t.convert("饼干"))
        assertEquals("幹活", s2t.convert("干活"))
        assertEquals("然後", s2t.convert("然后"))
        // 保持不变的词组里多义字不误转
        assertEquals("皇后", s2t.convert("皇后"))
        assertEquals("見面", s2t.convert("见面"))
        assertEquals("麵條", s2t.convert("面条"))
        assertEquals("颱風", s2t.convert("台风"))
        assertEquals("只有", s2t.convert("只有"))
        assertEquals("系統", s2t.convert("系统"))
    }

    @Test
    fun traditionalAmbiguousStandaloneStaysSimplified() {
        // 多义字被剔除出字级映射：单个 发 即使表里有配对也不单转
        val s2t = S2T.load("发發汉漢")
        assertEquals("发", s2t.convert("发"))
        assertEquals("漢", s2t.convert("汉"))
    }

    @Test
    fun traditionalOutputGatingAndLengthPreserved() {
        val s2t = s2tWithCommon()
        assertEquals("汉语", TraditionalOutput.convertIf(false, true, s2t, "汉语"))
        assertEquals("汉语", TraditionalOutput.convertIf(true, false, s2t, "汉语"))
        assertEquals("汉语", TraditionalOutput.convertIf(true, true, null, "汉语"))
        assertEquals("漢語學習", TraditionalOutput.convertIf(true, true, s2t, "汉语学习"))
        for (word in listOf("汉语", "学习", "长城", "头发", "开发", "中国", "时间")) {
            val conv = s2t.convert(word)
            assertEquals(
                word.codePointCount(0, word.length),
                conv.codePointCount(0, conv.length)
            )
        }
    }

    @Test
    fun associationGatesAndChain() {
        assertTrue(AssociationLogic.shouldShow(true, true, true, true, true))
        assertFalse(AssociationLogic.shouldShow(false, true, true, true, true))
        assertFalse(AssociationLogic.shouldShow(true, false, true, true, true))
        assertFalse(AssociationLogic.shouldShow(true, true, false, true, true))
        assertFalse(AssociationLogic.shouldShow(true, true, true, false, true))
        assertFalse(AssociationLogic.shouldShow(true, true, true, true, false))
        assertFalse(AssociationLogic.shouldShow(true, true, true, true, true, normalMode = false))
        val words = listOf("中国", "中", "中文", "中国", "中心", "中华")
        assertEquals(listOf("中国", "中文", "中心"), AssociationLogic.nextWords("中", words, 3))
        assertEquals(listOf("中国", "中文"), AssociationLogic.nextWords("中", words, 2))
        // 链式：从点中的词继续接
        assertEquals(
            listOf("中国人", "中国银行"),
            AssociationLogic.nextWords("中国", listOf("中国", "中国人", "中国银行", "外国人"))
        )
        assertEquals(emptyList<String>(), AssociationLogic.nextWords("", words))
    }

    @Test
    fun miniKeyboardGeometryAndGates() {
        // 0.1.3.5 加游戏门槛：useMini(开关, 游戏激活, 已展开挂起, 面板无, 九键/笔画)
        assertTrue(MiniKeyboardLogic.useMini(true, true, false, true, true))
        assertFalse(MiniKeyboardLogic.useMini(false, true, false, true, true))
        assertFalse(MiniKeyboardLogic.useMini(true, false, false, true, true))
        assertFalse(MiniKeyboardLogic.useMini(true, true, true, true, true))
        assertFalse(MiniKeyboardLogic.useMini(true, true, false, false, true))
        assertFalse(MiniKeyboardLogic.useMini(true, true, false, true, false))
        assertEquals(259.2f, MiniKeyboardLogic.sizeDp(360f), 0.01f)
        assertEquals(260f, MiniKeyboardLogic.sizeDp(800f), 0.001f)
        assertEquals(180f, MiniKeyboardLogic.sizeDp(240f), 0.001f)
        assertEquals(
            MiniKeyboardLogic.PILL_DP + KeyboardGeometry.nineTotalDp(1.0f) + 6f,
            MiniKeyboardLogic.heightDp(1.0f), 0.001f
        )
        assertEquals(160 to 100, MiniKeyboardLogic.clampOffsetPx(500, 500, 200, 200, 360, 300))
        assertEquals(0 to 0, MiniKeyboardLogic.clampOffsetPx(-5, -9, 200, 200, 360, 300))
    }

    @Test
    fun shiftDoubleTapLockStateMachine() {
        // 生效布局（拼音全键/英文全键）：单击一次性 -> 再单击（双击）锁定 -> 单击解锁
        var st = ShiftLockLogic.tap(false, false, ShiftLockLogic.qualifies(true, false))
        assertEquals(true to false, st)
        st = ShiftLockLogic.tap(st.first, st.second, true)
        assertEquals(false to true, st)
        // 锁定连打：afterLetter 保持锁定
        repeat(3) {
            st = ShiftLockLogic.afterLetter(st.first, st.second)
            assertEquals(false to true, st)
        }
        // 锁定中单击立即解锁
        st = ShiftLockLogic.tap(st.first, st.second, true)
        assertEquals(false to false, st)
        // 单击仍一次性：字母后回小写
        st = ShiftLockLogic.tap(false, false, true)
        assertEquals(true to false, st)
        assertEquals(false to false, ShiftLockLogic.afterLetter(st.first, st.second))
        // 英文全键同口径
        assertEquals(false to true, ShiftLockLogic.tap(true, false, ShiftLockLogic.qualifies(false, true)))
    }

    @Test
    fun shiftOtherLayoutsNeverLock() {
        // 德文/日文/九键等：单击开一次性，再单击关，不进锁定
        var st = ShiftLockLogic.tap(false, false, ShiftLockLogic.qualifies(false, false))
        assertEquals(true to false, st)
        st = ShiftLockLogic.tap(st.first, st.second, false)
        assertEquals(false to false, st)
        assertFalse(ShiftLockLogic.qualifies(false, false))
        assertTrue(ShiftLockLogic.qualifies(true, false))
        assertTrue(ShiftLockLogic.qualifies(false, true))
    }

    @Test
    fun shiftResetOnLayoutChange() {
        assertFalse(ShiftLockLogic.resetOnLayoutChange("", "ZH/FULL"))
        assertFalse(ShiftLockLogic.resetOnLayoutChange("ZH/FULL", "ZH/FULL"))
        assertTrue(ShiftLockLogic.resetOnLayoutChange("ZH/FULL", "ZH/NINE"))
        assertTrue(ShiftLockLogic.resetOnLayoutChange("ZH/FULL", "EN/FULL"))
    }
}
