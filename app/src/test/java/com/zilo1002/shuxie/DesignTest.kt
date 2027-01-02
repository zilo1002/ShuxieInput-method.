package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.KeyboardGeometry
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
    fun keyTextSizeCapsWithSystemFontScale() {
        // 系统字体放大（sp 实际占高同比例变大）时键帽字封顶须同步收紧，极端组合也不裁切
        for (sys in listOf(1f, 1.3f, 1.5f)) {
            for (fontScale in listOf(0.8f, 1.4f)) {
                for (heightScale in listOf(0.7f, 1.0f, 1.5f)) {
                    for (hasSub in listOf(true, false)) {
                        val size = Design.keyTextSizeSp(
                            if (hasSub) Design.TEXT_KEY_SUB_MAIN
                            else Design.TEXT_KEY_SINGLE,
                            fontScale, heightScale, hasSub, sys
                        )
                        val sub = if (hasSub) {
                            Design.keySubTextSizeSp(size, sys)
                        } else {
                            0f
                        }
                        val textH = (size * 1.18f + sub * 1.18f) * sys
                        val keyH = KeyboardGeometry.KEY_HEIGHT_DP * heightScale
                        assertTrue(
                            "系统缩放$sys 字高 $textH 超键高 $keyH " +
                                "(font=$fontScale h=$heightScale sub=$hasSub size=$size sub=$sub)",
                            textH <= keyH - 6f + 0.01f
                        )
                        assertTrue("主字字号异常: $size", size > 0f)
                    }
                }
            }
        }
        // 系统缩放为 1 时与旧四参行为一致
        assertEquals(
            Design.TEXT_KEY_SUB_MAIN,
            Design.keyTextSizeSp(Design.TEXT_KEY_SUB_MAIN, 1f, 1f, true),
            0.01f
        )
    }

    @Test
    fun allKeyboardHeightsMatchNine() {
        // 切符号/英文/九键/全键总高恒等于九键（实机反馈切换跳高）
        for (scale in listOf(0.7f, 1.0f, 1.24f, 1.5f)) {
            val nine = KeyboardGeometry.nineTotalDp(scale)
            // 全键 = 3 行字母 + 1 行底行
            val full = (KeyboardGeometry.KEY_HEIGHT_DP * scale + KeyboardGeometry.GAP_DP) * 4
            assertEquals("scale=$scale 全键高应等于九键", nine, full, 0.001f)
            // 符号页 = 页签行 + 网格滚动区 + 底行
            val symbolTotal = KeyboardGeometry.SYMBOL_TABS_DP +
                KeyboardGeometry.symbolGridHeightDp(scale) +
                (KeyboardGeometry.KEY_HEIGHT_DP * scale + KeyboardGeometry.GAP_DP)
            assertEquals("scale=$scale 符号页高应等于九键", nine, symbolTotal, 0.001f)
            assertTrue("scale=$scale 符号网格区应至少一键高", KeyboardGeometry.symbolGridHeightDp(scale) >= KeyboardGeometry.KEY_HEIGHT_DP * scale)
        }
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
        // 原六类原样保留：每类严格 40 个（4x4 分页 16/16/8）、类内无重复；
        // 0.1.3.2 新增小众分类只要求非空、类内无重复、单字形（无代理项字符）
        assertEquals(
            listOf("常用", "中文", "英文", "数学", "货币", "特殊"),
            Symbols.CATEGORIES.take(6).map { it.name }
        )
        for (cat in Symbols.CATEGORIES.take(6)) {
            assertEquals("${cat.name} 应40个", 40, cat.symbols.length)
            assertEquals("${cat.name} 类内重复", 40, cat.symbols.toSet().size)
            val pages = Symbols.pages(cat)
            assertEquals(listOf(16, 16, 8), pages.map { it.length })
            for (page in pages) {
                assertTrue(page.chunked(Symbols.COLUMNS).size <= Symbols.ROWS_PER_PAGE)
            }
        }
        for (cat in Symbols.CATEGORIES.drop(6)) {
            assertTrue("${cat.name} 新分类不应为空", cat.symbols.isNotEmpty())
            assertEquals("${cat.name} 类内重复", cat.symbols.length, cat.symbols.toSet().size)
            assertTrue("${cat.name} 不应含代理项字符", cat.symbols.none { it.isSurrogate() })
        }
        // 长按变体存在且非空
        assertTrue(Symbols.LONG_PRESS.isNotEmpty())
        assertTrue(Symbols.LONG_PRESS.values.all { it.isNotEmpty() })
        // 空分类兜底一页：分页代码用 lastIndex 做 coerceIn 时不能拿到 -1
        assertEquals(listOf(""), Symbols.pages(Symbols.Category("空", "")))
    }

    @Test
    fun customSkinOverridesApplyAndDerive() {
        val base = Skins.ALL[0]
        // 未自定义：原样返回
        assertEquals(base, Skins.applyCustom(base, 0, 0, 0, 0))
        val darkBg = 0xFF141416.toInt()
        val customKeyBg = 0xFF3C4A63.toInt()
        val custom = Skins.applyCustom(
            base, darkBg, customKeyBg, 0xFFFFFFFF.toInt(), 0xFFB5533C.toInt()
        )
        assertEquals(darkBg, custom.bg)
        assertEquals(customKeyBg, custom.keyBg)
        assertEquals(0xFFB5533C.toInt(), custom.accent)
        // 深底时候选/工具栏文字派生为浅色，在深底上可见
        assertTrue(Design.luminance(custom.candidateText) > 0.5f)
        assertTrue(Design.luminance(custom.toolbarText) > 0.5f)
        // 功能键底随按键底色派生（向背景混），不留旧色
        assertEquals(Design.blend(customKeyBg, darkBg, 0.28f), custom.funcKeyBg)
        // 浅底派生深色文字
        val light = Skins.applyCustom(base, 0xFFFFFFFF.toInt(), 0, 0, 0)
        assertTrue(Design.luminance(light.candidateText) < 0.5f)
        // 文字色同时作用普通键与功能键，其余字段不动
        val textCustom = Skins.applyCustom(base, 0, 0, 0xFF6E1F1F.toInt(), 0)
        assertEquals(0xFF6E1F1F.toInt(), textCustom.keyText)
        assertEquals(0xFF6E1F1F.toInt(), textCustom.funcKeyText)
        assertEquals(base.keyBg, textCustom.keyBg)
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
