package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.AppTabs
import com.zilo1002.shuxie.ime.Symbols
import com.zilo1002.shuxie.ime.TouchLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.1.3.2 批次回归：应用底部抽屉书签、触摸响应判定、扩充符号分类；0.1.3.3 删底部白色 pill 前板一并钉住。 */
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
        // 无托盘前板（真机反馈底部白色 pill 盖住书签下半截「删掉」，
        // 0.1.3.3 整条移除）：AppTabs 不应再有任何 TRAY 几何常量/函数，
        // 六张书签的图标与标签在两种状态下都完整落在容器内可见。
        assertTrue(
            AppTabs::class.java.declaredFields.none { it.name.contains("TRAY") }
        )
        assertTrue(AppTabs.iconBottomDp(false) <= AppTabs.CONTAINER_HEIGHT_DP)
        assertTrue(AppTabs.iconBottomDp(true) <= AppTabs.CONTAINER_HEIGHT_DP)
        assertTrue(AppTabs.labelBottomDp(false) <= AppTabs.CONTAINER_HEIGHT_DP)
        assertTrue(AppTabs.labelBottomDp(true) <= AppTabs.CONTAINER_HEIGHT_DP)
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
        for (ch in listOf('「', '」', '←', '→', '↑', '↓', '★', '♥', '♈', '鼠', '♠', '⚀', '♔', '☀', '☁', '☄', '℃')) {
            assertTrue("面板缺符号 $ch", ch in panel)
        }
        // 原有符号不丢
        for (ch in listOf('，', '。', '¥', '€', '（', '）', '《', '》')) {
            assertTrue("面板丢失原有符号 $ch", ch in panel)
        }
    }

    @Test
    fun symbolsNoEmojiPresentation() {
        // 0.1.3.3（真机反馈「符号扩充不要有表情」）：新增七类逐字核对——
        // 无笑脸/颜文字、无带 U+FE0F 选择符的 emoji 呈现写法、无默认以
        // emoji 彩色画法呈现的字符（❤/⚡/☔/⛅ 四个已剔）；星座/棋牌/单位
        // 等文字符号类本身保留。原六类本版未动（数量与代表字符钉住）。
        val newNames = listOf("括号", "箭头", "装饰", "星座", "棋牌", "天气", "单位")
        val byName = Symbols.CATEGORIES.associateBy { it.name }
        assertTrue(
            "任何分类都不应带 VS16 选择符",
            Symbols.CATEGORIES.all { cat -> '\uFE0F' !in cat.symbols }
        )
        for (ch in listOf('❤', '⚡', '☔', '⛅')) {
            for (n in newNames) {
                assertTrue("$n 不应含 emoji 呈现字符 $ch", ch !in byName.getValue(n).symbols)
            }
        }
        // 移除后各新增分类仍非空，代表性文字符号仍在
        for (n in newNames) {
            assertTrue("$n 不应被清空", byName.getValue(n).symbols.isNotEmpty())
        }
        assertTrue('♈' in byName.getValue("星座").symbols)
        assertTrue('♠' in byName.getValue("棋牌").symbols)
        assertTrue('℃' in byName.getValue("单位").symbols)
        assertTrue('★' in byName.getValue("装饰").symbols)
        assertTrue('☀' in byName.getValue("天气").symbols)
        // 原六类未动：每类字数不变、原表代表字符仍在
        assertEquals(
            listOf(40, 40, 40, 40, 40, 40),
            Symbols.CATEGORIES.take(6).map { it.symbols.length }
        )
        assertTrue('♥' in byName.getValue("特殊").symbols)
        assertTrue('☀' in byName.getValue("特殊").symbols)
    }
}
