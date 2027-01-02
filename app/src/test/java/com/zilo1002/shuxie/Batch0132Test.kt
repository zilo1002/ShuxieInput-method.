package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.AppTabs
import com.zilo1002.shuxie.ime.Symbols
import com.zilo1002.shuxie.ime.TouchLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.1.3.2 批次回归：应用底部抽屉书签、触摸响应判定、扩充符号分类。 */
class Batch0132Test {

    @Test
    fun appTabsSixPagesPreserved() {
        assertEquals(
            listOf("概览", "键盘与皮肤", "输入设置", "词库", "备份恢复", "关于"),
            AppTabs.LABELS
        )
        assertEquals(6, AppTabs.DISPLAY_LABELS.size)
        assertEquals(6, AppTabs.ICONS.size)
        assertTrue(AppTabs.ICONS.all { it.length == 1 })
        assertEquals(6, AppTabs.COLORS.size)
        assertEquals(6, AppTabs.COLORS.toSet().size)
        for (i in AppTabs.LABELS.indices) {
            assertTrue(AppTabs.isSelected(i, i))
            assertFalse(AppTabs.isSelected(i, (i + 1) % AppTabs.LABELS.size))
        }
    }

    @Test
    fun appTabsDrawerGeometry() {
        val trayTop = AppTabs.trayTopDp()
        // 未选中：图标底边在前板顶之上可见，标签顶边已在前板之后（被盖住）
        assertTrue(AppTabs.iconBottomDp(false) <= trayTop)
        assertTrue(AppTabs.labelTopDp(false) >= trayTop)
        // 选中：整张标签上浮到前板顶之上完整可见
        assertTrue(AppTabs.labelBottomDp(true) <= trayTop)
        assertTrue(AppTabs.iconBottomDp(true) <= trayTop)
        assertTrue(AppTabs.raiseDp(true) > AppTabs.raiseDp(false))
        assertTrue(AppTabs.labelTopDp(true) < AppTabs.labelTopDp(false))
    }

    @Test
    fun touchLogicFireOnDown() {
        // 简单键：按下即触发
        assertTrue(
            TouchLogic.fireOnDown(
                hasLongAction = false, hasLongPress = false, hasSlidePick = false,
                isDeleteRepeat = false, isSpaceMove = false
            )
        )
        // 任一长按/滑选/连打/空格移位行为在场：仍等抬手或长按判定
        assertFalse(TouchLogic.fireOnDown(true, false, false, false, false))
        assertFalse(TouchLogic.fireOnDown(false, true, false, false, false))
        assertFalse(TouchLogic.fireOnDown(false, false, true, false, false))
        assertFalse(TouchLogic.fireOnDown(false, false, false, true, false))
        assertFalse(TouchLogic.fireOnDown(false, false, false, false, true))
    }

    @Test
    fun touchSequenceNoDrop() {
        // 快速连打一串简单键：逐键判定都应在按下触发，不丢键
        val keys = listOf('a', 'b', 'c', '中', '，')
        var fired = 0
        keys.forEach {
            if (TouchLogic.fireOnDown(false, false, false, false, false)) fired++
        }
        assertEquals(keys.size, fired)
    }

    @Test
    fun symbolsNicheCategories() {
        val byName = Symbols.CATEGORIES.associateBy { it.name }
        for (name in listOf("括号", "箭头", "装饰", "星座", "棋牌", "天气", "单位")) {
            assertTrue("缺新分类 $name", byName.containsKey(name))
            val syms = byName.getValue(name).symbols
            assertTrue("$name 不应为空", syms.isNotEmpty())
            assertEquals("$name 类内重复", syms.length, syms.toSet().size)
            assertTrue("$name 不应含代理项字符", syms.none { c -> c.isSurrogate() })
        }
        val panel = Symbols.PANEL_ALL.toSet()
        for (ch in listOf('「', '」', '←', '→', '↑', '↓', '★', '♥', '♈', '鼠', '♠', '⚀', '♔', '☀', '☁', '⚡', '℃')) {
            assertTrue("面板缺符号 $ch", ch in panel)
        }
        // 原有符号不丢
        for (ch in listOf('，', '。', '¥', '€', '（', '）', '《', '》')) {
            assertTrue("面板丢失原有符号 $ch", ch in panel)
        }
    }
}
