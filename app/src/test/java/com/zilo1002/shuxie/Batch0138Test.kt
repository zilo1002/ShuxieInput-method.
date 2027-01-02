package com.zilo1002.shuxie

import com.zilo1002.shuxie.engine.AssociationLogic
import com.zilo1002.shuxie.ime.FinishHideDecider
import com.zilo1002.shuxie.ime.ScreenSwitchDecider
import com.zilo1002.shuxie.ime.Symbols
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.3.8 批次回归（三条真机复测，效果待真机复测）：
 * 1) 切应用自动关键盘：输入结束的一组生命周期信号统一先排延时判定（同一
 *    凭据、重复排队不叠加），延时内无新输入框开始才收；同 App 换框不误关；
 *    旋屏只做布局适配（orientationChanged），绝不收键盘——0.1.3.7 把旋屏做
 *    成收键盘是误读，已撤销，两条路径分开。
 * 2) 联想/清空：联想只在组字为空时显示，所以「无组字、联想在屏」时点清空
 *    必须清联想并重绘候选栏；单击退格、长按清空、九键/笔画重输、手写清空
 *    每条入口都清。新会话开始候选栏重绘，不把上会话 chips 带进来。
 * 3) 符号分类点哪停哪：被点的靠后分类滚到最前面，根在两处——旧的显式
 *    「把选中签左沿滚到视口最左」post 滚动（0.1.3.7 已删该行），以及仍在的
 *    「点分类整页 rebuildKeyboard、新页签条滚动位置归零回最前」。本版点分类
 *    只就地刷新高亮与下方网格，页签条不重建；整页重建路径只恢复原横滑位。
 */
class Batch0138Test {

    private fun svc(): String = File(
        "src/main/java/com/zilo1002/shuxie/ime/ShuxieImeService.kt"
    ).readText()

    private fun region(src: String, startMark: String, endMark: String): String {
        val from = src.indexOf(startMark)
        assertTrue("start not found: $startMark", from >= 0)
        val to = src.indexOf(endMark, from + startMark.length)
        assertTrue("end not found: $endMark", to > from)
        return src.substring(from, to)
    }

    // ---------- 1. 切应用自动关 / 旋屏只适配 ----------

    @Test
    fun finishHideDeciderTokens() {
        val session = FinishHideDecider.Session()
        session.onStart()
        val token = session.onFinish()
        // 输入结束 -> 延时到时仍无新输入：收
        assertTrue(session.shouldHide(token))
        // 重复 onFinish（多个生命周期信号先后到）返回同一凭据，不叠加不失效
        assertEquals(token, session.onFinish())
        assertTrue(session.shouldHide(token))
        // 延时内新输入框开始（同 App 换框）：不收
        session.onStart()
        assertFalse(session.shouldHide(token))
        // 再次输入结束用新凭据：照常可收
        val token2 = session.onFinish()
        assertTrue(token2 != token)
        assertTrue(session.shouldHide(token2))
        // 未开始过的会话（凭据 0）永不收
        assertFalse(FinishHideDecider.Session().shouldHide(0))
        assertEquals(450L, FinishHideDecider.HIDE_DELAY_MS)
    }

    @Test
    fun finishHideQueuedFirstFromAllLifecycleSignals() {
        val src = svc()
        // 统一排队函数存在，且收键盘调用只在它里面（配合凭据判定）
        assertTrue(src.contains("private fun scheduleFinishHide()"))
        assertTrue(src.contains("finishHideSession.shouldHide(token)"))
        // onFinishInput：排队在组字提交之前（旧写法排在 commitComposingRaw 之后）
        val finishBody = region(src, "override fun onFinishInput() {", "override fun onWindowHidden()")
        val queuedAt = finishBody.indexOf("scheduleFinishHide()")
        val commitAt = finishBody.indexOf("commitComposingRaw()")
        assertTrue(queuedAt >= 0)
        assertTrue(commitAt > queuedAt)
        // onFinishInputView / onUnbindInput / onWindowHidden 都先排队
        val viewBody = region(src, "override fun onFinishInputView", "override fun onUnbindInput")
        assertTrue(viewBody.contains("scheduleFinishHide()"))
        val unbindBody = region(src, "override fun onUnbindInput", "override fun onWindowShown")
        assertTrue(unbindBody.contains("scheduleFinishHide()"))
        val hiddenBody = region(src, "override fun onWindowHidden()", "private fun commitText")
        assertTrue(hiddenBody.contains("scheduleFinishHide()"))
        // 新输入框开始仍撤旧任务并换凭据（同 App 换框不误关的既有保护保留）
        val startBody = region(src, "override fun onStartInput(", "override fun onFinishInput() {")
        assertTrue(startBody.contains("pendingHideRunnable"))
        assertTrue(startBody.contains("finishHideSession.onStart()"))
    }

    @Test
    fun rotationOnlyAdaptsLayoutNeverHides() {
        assertTrue(ScreenSwitchDecider.orientationChanged(1, 2))
        assertTrue(ScreenSwitchDecider.orientationChanged(2, 1))
        assertFalse(ScreenSwitchDecider.orientationChanged(1, 1))
        assertFalse(ScreenSwitchDecider.orientationChanged(0, 2))
        assertFalse(ScreenSwitchDecider.orientationChanged(2, 0))
        val src = svc()
        assertFalse(src.contains("ScreenSwitchDecider.shouldHide"))
        val rotBody = region(src, "override fun onConfigurationChanged", "private fun scheduleFinishHide")
        assertTrue(rotBody.contains("orientationChanged(lastOrientation, o)"))
        assertTrue(rotBody.contains("rebuildAll()"))
        assertFalse(rotBody.contains("requestHideSelf(0)"))
        assertFalse(rotBody.contains("hideSelf(0)"))
    }

    // ---------- 2. 联想 / 清空 ----------

    @Test
    fun associationVisibilityFollowsClearedState() {
        // 清空后联想词表为空：开着关着都不显示（不复活的前提）
        assertFalse(
            AssociationLogic.shouldShow(
                enabled = true, zhMode = true, composingEmpty = true,
                panelNone = true, hasWords = false
            )
        )
        assertFalse(
            AssociationLogic.shouldShow(
                enabled = false, zhMode = true, composingEmpty = true,
                panelNone = true, hasWords = true
            )
        )
        // 新组字上屏后按新词重新生成的联想照常显示
        assertTrue(
            AssociationLogic.shouldShow(
                enabled = true, zhMode = true, composingEmpty = true,
                panelNone = true, hasWords = true
            )
        )
        // 组字非空时本就不显示联想（联想只在空组字）
        assertFalse(
            AssociationLogic.shouldShow(
                enabled = true, zhMode = true, composingEmpty = false,
                panelNone = true, hasWords = true
            )
        )
    }

    @Test
    fun associationNeverFromNumericPrefix() {
        // 启动窗口期/无组字态绝不拿数字串生成联想内容
        assertTrue(AssociationLogic.nextWords("123", listOf("1234", "12345")).isEmpty())
        assertTrue(AssociationLogic.nextWords("a1", listOf("a1b")).isEmpty())
        // 真中文前缀照常接续
        assertEquals(
            listOf("中国", "中文"),
            AssociationLogic.nextWords("中", listOf("中", "中国", "中文", "中国"))
        )
    }

    @Test
    fun everyClearEntryClearsAssociationAndRepaints() {
        val src = svc()
        // 单击退格：入口清联想，空组字分支删字后重绘候选栏
        val delBody = region(src, "private fun onDelete() {", "private fun onDeleteLongPressClear()")
        assertTrue(delBody.contains("associationWords = emptyList()"))
        assertTrue(delBody.contains("rebuildCandidates()"))
        // 长按清空：不管有没有组字都先清联想（联想正显示时组字为空，旧
        // hasComp=false 整段跳过就是真机关不掉的根因），清完重绘候选栏
        val longBody = region(src, "private fun onDeleteLongPressClear() {", "private fun onShuangpinChar")
        val clearAt = longBody.indexOf("associationWords = emptyList()")
        val hasCompAt = longBody.indexOf("if (hasComp)")
        assertTrue(clearAt >= 0)
        assertTrue(hasCompAt > clearAt)
        assertTrue(longBody.contains("rebuildCandidates()"))
        // 打新组字即清上一轮联想（防删空复活）
        val updBody = region(src, "private fun updateComposing() {", "private fun commitComposingRaw()")
        assertTrue(updBody.contains("if (composing.isNotEmpty()) associationWords = emptyList()"))
        // 原样上屏断联想依据（选词路径上屏后按新词重新生成，不受影响）
        val rawBody = region(src, "private fun commitComposingRaw() {", "private fun setAssociations")
        assertTrue(rawBody.contains("associationWords = emptyList()"))
        // 笔画/九键「重输」与手写「清空」：清联想（手写还要重绘候选栏）
        val strokeAt = src.indexOf("清空当前笔画")
        assertTrue(strokeAt >= 0)
        assertTrue(src.substring(strokeAt, strokeAt + 400).contains("associationWords = emptyList()"))
        val nineAt = src.indexOf("清空当前拼音")
        assertTrue(nineAt >= 0)
        assertTrue(src.substring(nineAt, nineAt + 500).contains("associationWords = emptyList()"))
        val handAt = src.indexOf("Key(\"清空\"")
        assertTrue(handAt >= 0)
        val handBody = src.substring(handAt, handAt + 600)
        assertTrue(handBody.contains("associationWords = emptyList()"))
        assertTrue(handBody.contains("rebuildCandidates()"))
    }

    @Test
    fun newInputSessionRedrawsCandidateBar() {
        // 签名没变时旧写法整段不动：上会话联想/候选 chips 会带进新输入框。
        // 现在签名没变也重绘候选栏（字段已由 clearComposing 清空，刷完即净）。
        val src = svc()
        val startBody = region(src, "override fun onStartInput(", "override fun onFinishInput() {")
        assertTrue(startBody.contains("rebuildCandidates()"))
    }

    // ---------- 3. 符号分类点哪停哪 ----------

    @Test
    fun symbolTabTapRefreshesInPlaceOnly() {
        val src = svc()
        // 点击处理只进 selectSymbolCategory，不再整页 rebuildKeyboard
        assertTrue(src.contains("setOnClickListener { feedback(); selectSymbolCategory(index) }"))
        val selBody = region(
            src, "private fun selectSymbolCategory(index: Int) {",
            "// ---------------- 面板 ----------------"
        )
        // 只就地刷下方网格：清网格旧行、按新分类重填、内容区纵滚归零
        assertTrue(selBody.contains("grid.removeAllViews()"))
        assertTrue(selBody.contains("fillSymbolGrid(grid)"))
        assertTrue(selBody.contains("symbolGridScrollView?.scrollTo(0, 0)"))
        // 页签条本体不碰：不重建、不对 tabsScroll 做任何滚动调用；
        // 唯一回落整页重建是活引用失效时的兜底分支
        assertFalse(selBody.contains("tabsScroll"))
        assertFalse(selBody.contains("smoothScroll"))
        assertEquals(1, selBody.split("grid.removeAllViews()").size - 1)
        assertFalse(selBody.contains("symbolTabViews = emptyList()"))
    }

    @Test
    fun symbolTabsScrollOnlyEverRestoredToPreservedX() {
        val src = svc()
        // 全文件对 tabsScroll 的滚动写入只有一处：恢复保留的原横滑位
        val calls = src.split("tabsScroll.scrollTo(").size - 1
        assertEquals(1, calls)
        val at = src.indexOf("tabsScroll.scrollTo(")
        assertTrue(src.substring(at, at + 80).contains("symbolTabsScrollX"))
        // 没有任何 smoothScroll / 滚向选中项的算法残留
        assertFalse(src.contains("tabsScroll.smoothScroll"))
        assertFalse(src.contains("smoothScrollBy"))
        assertFalse(src.contains("tabScrollTargetPx"))
        // 旧显式置顶写法（选中项左沿滚到视口最左）不复活
        assertFalse(src.contains("(tabWidthPx + dp(4f)) * idx"))
        // 页签条滚动位置被持续记录，供整页重建路径恢复
        assertTrue(src.contains("setOnScrollChangeListener"))
        assertTrue(src.split("symbolTabsScrollX").size - 1 >= 4)
        // 表情页签条同口径：同类重建回最前一并堵（记录+恢复原位）
        assertTrue(src.split("emojiTabsScrollX").size - 1 >= 4)
    }

    @Test
    fun symbolCategoryOrderAndContentStable() {
        val expected = listOf(
            "常用", "中文", "英文", "数学", "货币", "特殊",
            "括号", "箭头", "装饰", "星座", "棋牌", "天气", "单位"
        )
        assertEquals(13, Symbols.CATEGORIES.size)
        assertEquals(expected, Symbols.CATEGORIES.map { it.name })
        // 点靠后分类只改当前索引：顺序不变、每个分类都有内容、前面分类不消失
        for (idx in listOf(12, 11, 10, 9, 12, 0, 7)) {
            assertEquals(expected, Symbols.CATEGORIES.map { it.name })
            assertEquals(expected[idx], Symbols.CATEGORIES[idx].name)
            assertTrue(Symbols.CATEGORIES[idx].symbols.isNotEmpty())
            assertEquals("常用", Symbols.CATEGORIES.first().name)
        }
    }
}
