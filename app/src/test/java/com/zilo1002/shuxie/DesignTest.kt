package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.Skins
import com.zilo1002.shuxie.ime.Symbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 0.1.1.5 UI 设计系统验收：令牌一致性、候选栏可见候选数、皮肤对比度。
 */
class DesignTest {

    @Test
    fun fontIsSystemSansSerif() {
        assertEquals("sans-serif", Design.FONT_FAMILY)
        assertEquals("sans-serif-medium", Design.FONT_FAMILY_MEDIUM)
    }

    @Test
    fun candidateBarFitsAtLeastFourCandidates() {
        // 360dp 宽手机：工具箱/展开/关闭各 36dp，拼音区限宽 72dp + 分隔 7dp，
        // 顶栏左右内边距 8dp，剩余给候选横滑区。
        val screenDp = 360f
        val fixed = Design.BAR_ICON_BUTTON_DP * 3 + Design.BAR_PINYIN_MAX_DP +
            7f + Design.PAD_BAR_H * 2
        val candidateArea = screenDp - fixed
        // 单字候选宽 ≈ 字号 17sp + 左右内边距 8dp×2 + 间距 2dp ≈ 35dp
        val singleCharWidth = Design.TEXT_CANDIDATE + Design.CANDIDATE_PAD_H * 2 + 2f
        val visible = (candidateArea / singleCharWidth).toInt()
        assertTrue("候选区 ${candidateArea}dp 应至少看得到 4 个单字候选，实际 $visible", visible >= 4)
        // 双字候选 ≈ 34 + 16 + 2 = 52dp，至少看得到 2 个整词 + 首选
        val doubleCharWidth = Design.TEXT_CANDIDATE * 2 + Design.CANDIDATE_PAD_H * 2 + 2f
        assertTrue(candidateArea / doubleCharWidth >= 2.5f)
    }

    @Test
    fun syllableTextShrinksForLongSyllables() {
        // 音节列字号统一（实机反馈忽大忽小），只有 6 字母长音节降一档
        assertTrue(Design.syllableTextSize("ni") == Design.syllableTextSize("zhang"))
        assertTrue(Design.syllableTextSize("xiao") > Design.syllableTextSize("chuang"))
        assertTrue(Design.syllableTextSize("zhuang") < Design.syllableTextSize("ni"))
        assertTrue(Design.syllableTextSize("zhuang") >= 11f)
    }

    @Test
    fun accentSoftIsBetweenBgAndAccent() {
        for (skin in Skins.ALL) {
            val soft = Design.accentSoft(skin)
            val dBg = abs(Design.luminance(soft) - Design.luminance(skin.bg))
            val dAccent = abs(Design.luminance(soft) - Design.luminance(skin.accent))
            // 浅色底贴近背景、远离饱和强调色：克制不刺眼
            assertTrue("${skin.name} 浅色底应贴近背景", dBg < dAccent)
        }
    }

    @Test
    fun keyContrastAgainstBackground() {
        for (skin in Skins.ALL) {
            val keyVsBg = abs(Design.luminance(skin.keyBg) - Design.luminance(skin.bg))
            val funcVsKey = abs(Design.luminance(skin.funcKeyBg) - Design.luminance(skin.keyBg))
            assertTrue("${skin.name} 键帽与背景应有明确对比", keyVsBg > 0.04f)
            assertTrue("${skin.name} 功能键与字母键应分层", funcVsKey > 0.03f)
            // 键帽文字与键帽底对比充足
            val textVsKey = abs(Design.luminance(skin.keyText) - Design.luminance(skin.keyBg))
            assertTrue("${skin.name} 键帽文字对比应充足", textVsKey > 0.45f)
        }
    }

    @Test
    fun textHierarchyStepsDown() {
        for (skin in Skins.ALL) {
            val primary = abs(Design.luminance(skin.keyText) - Design.luminance(skin.bg))
            val secondary = abs(
                Design.luminance(Design.textSecondary(skin)) - Design.luminance(skin.bg)
            )
            val tertiary = abs(
                Design.luminance(Design.textTertiary(skin)) - Design.luminance(skin.bg)
            )
            assertTrue("${skin.name} 文字三级应逐级变淡", primary > secondary && secondary > tertiary)
        }
    }

    @Test
    fun symbolKeyboardUniformGridNoDuplicates() {
        // 四乘四：4 列 x 4 行，每页 16 个大键（Lee 实机要求）
        assertEquals(4, Symbols.COLUMNS)
        assertEquals(4, Symbols.ROWS_PER_PAGE)
        assertEquals(16, Symbols.PAGE_SIZE)
        assertEquals(4, Symbols.ROWS.size)
        for (row in Symbols.ROWS) assertEquals(Symbols.COLUMNS, row.length)
        // 去重：…、~、<>、¥ 等不得重复出现（常用类全部 40 个）
        val all = Symbols.CATEGORIES[0].symbols
        assertEquals(all.length, all.toSet().size)
        // 常用符号齐全
        for (ch in "，。？！、：；“”‘’《》（）【】@#¥%&*+-=/\\") {
            assertTrue("符号键盘缺 $ch", ch in all)
        }
        // 括号引号成对相邻
        assertTrue(all.indexOf('“') + 1 == all.indexOf('”'))
        assertTrue(all.indexOf('《') + 1 == all.indexOf('》'))
        assertTrue(all.indexOf('（') + 1 == all.indexOf('）'))
        assertTrue(all.indexOf('【') + 1 == all.indexOf('】'))
        // 底行权重合计 10，与上方网格对齐
        assertEquals(4f, Symbols.BOTTOM_WEIGHTS.sum(), 0.001f)
        // 面板符号同样无重复
        assertEquals(Symbols.PANEL_ALL.size, Symbols.PANEL_ALL.toSet().size)
        // 六分类页签，每类严格 40 个（4x4 分页 16/16/8）、类内无重复
        assertEquals(
            listOf("常用", "中文", "英文", "数学", "货币", "特殊"),
            Symbols.CATEGORIES.map { it.name }
        )
        for (cat in Symbols.CATEGORIES) {
            assertEquals("${cat.name} 应40个", 40, cat.symbols.length)
            assertEquals("${cat.name} 类内重复", 40, cat.symbols.toSet().size)
            val pages = Symbols.pages(cat)
            assertEquals(listOf(16, 16, 8), pages.map { it.length })
            for (page in pages) {
                assertTrue(page.chunked(Symbols.COLUMNS).size <= Symbols.ROWS_PER_PAGE)
            }
        }
        // 长按变体存在且非空
        assertTrue(Symbols.LONG_PRESS.isNotEmpty())
        assertTrue(Symbols.LONG_PRESS.values.all { it.isNotEmpty() })
        // 空分类兜底一页：分页代码用 lastIndex 做 coerceIn 时不能拿到 -1
        assertEquals(listOf(""), Symbols.pages(Symbols.Category("空", "")))
    }

    @Test
    fun pressedStateMovesAwayFromBase() {
        for (skin in Skins.ALL) {
            val pressed = Design.pressed(skin.keyBg)
            assertTrue(
                "${skin.name} 按下态应与普通态可区分",
                abs(Design.luminance(pressed) - Design.luminance(skin.keyBg)) > 0.02f
            )
        }
    }
}
