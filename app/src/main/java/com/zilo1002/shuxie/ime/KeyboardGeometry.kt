package com.zilo1002.shuxie.ime

import com.zilo1002.shuxie.data.Lang

/**
 * 键盘几何常量（纯数值，可单元测试逐项核对）。
 *
 * 九键 5 列严格成网格：中间三列等宽（1.0），左标点/音节列略窄（0.9），
 * 右功能列略宽（1.1，给「重输/回车」留字宽），总宽 5.0。
 * 底行与上方同列对齐：符/123/空格/中英/回车延续各占一列，
 * 不再出现空格权重把中间列撑宽、整排错位的问题。
 *
 * 行高：每行键高 [KEY_HEIGHT_DP]，键间距横竖统一 [GAP_DP]
 * （每键四边各留 GAP/2 边距），跨行键高 = 所跨行键高之和 + 行间间距，
 * 与单行键严丝合缝。
 */
object KeyboardGeometry {
    /** 九键列宽权重：左列、1/2/3 列、4/5/6 列、7/8/9 列、右功能列。 */
    val NINE_COLUMN_WEIGHTS: List<Float> = listOf(0.9f, 1.0f, 1.0f, 1.0f, 1.1f)

    /** 全键每行总权重（各行按键权重之和都等于它，左右边缘对齐）。 */
    const val FULL_ROW_TOTAL_WEIGHT: Float = 10.0f

    /** 全键底行权重：符 / 语言 / 标点 / 空格 / 标点 / 回车，合计 10。 */
    val FULL_BOTTOM_WEIGHTS: List<Float> = listOf(1.2f, 1.3f, 1.0f, 3.9f, 1.0f, 1.6f)

    /** 单行键高（dp，乘用户高度缩放前）。 */
    const val KEY_HEIGHT_DP: Float = 52f

    /** 键间距（dp，横竖统一；每键边距为其一半）。 */
    const val GAP_DP: Float = 5f

    /** 键帽圆角（dp，全键盘统一）。 */
    const val KEY_CORNER_DP: Float = 8f

    /** 跨 [rows] 行的键高：行键高之和 + 行间间距（不含外边距）。 */
    fun keyHeightDp(rows: Int, scale: Float = 1.0f): Float =
        KEY_HEIGHT_DP * scale * rows + GAP_DP * (rows - 1)

    /**
     * 九键总高（占用高度）：4 行键（3 行数字键 + 1 行底键），
     * 每行键高 KEY_HEIGHT_DP*scale + 上下边距 GAP_DP。
     * 切到符号/英文/全键时总高恒等于它，键盘不跳高（实机反馈）。
     */
    fun nineTotalDp(scale: Float = 1.0f): Float =
        (KEY_HEIGHT_DP * scale + GAP_DP) * 4

    /** 符号页分类签行占用高度：36dp 键高 + 上下各 2dp 边距。 */
    const val SYMBOL_TABS_DP: Float = 40f

    /**
     * 符号网格滚动区高度：九键总高扣掉页签行与底行（一行键）后的余量，
     * 保证符号页总高与九键一致（高度缩放对各键盘统一作用）。
     */
    fun symbolGridHeightDp(scale: Float): Float =
        (nineTotalDp(scale) - SYMBOL_TABS_DP - (KEY_HEIGHT_DP * scale + GAP_DP))
            .coerceAtLeast(KEY_HEIGHT_DP * scale)

    /**
     * 键盘区高度锁定口径（纯逻辑）：返回非 null 时服务层把键盘区钉成该高，
     * 切换布局时键盘区域不抬高、底边不动。
     *
     * - NONE（无面板）：中文九键/全键、英文、德文、日文、韩文、双拼、五笔、
     *   笔画、数字页、符号页——构造上都是四行高，统一为九键总高
     *   （符号页是否打开不改变总高）；
     * - 快捷翻译细条模式（0.1.3.0 按视频重做）：不再是面板、恒走 NONE 普通
     *   键盘，主键盘区即九键总高，细条只加在候选栏上方一行，不撑键盘区；
     * - SYMBOLS（符号面板）：同为九键总高（面板内网格滚动）；
     * - 语言选择面板与符号面板一样，固定九键总高并在内部滚动；
     * - 其余面板（工具箱/常用语/表情/键盘选择/语音/调节等）：null，
     *   保持各自既有高度（调节面板下方还要露真键盘预览）；
     * - 手写半屏/全屏：null。全屏手写按定义是输入法窗口内的大书写区，
     *   半屏为书写区+候选条+底行，均不在本次锁定清单内。
     */
    fun pinnedAreaHeightDp(
        panelName: String,
        symbolsPage: Boolean,
        handwriting: Boolean,
        scale: Float
    ): Float? = when {
        panelName == "SYMBOLS" || panelName == "LANG" -> nineTotalDp(scale)
        panelName != "NONE" -> null
        handwriting -> null
        else -> nineTotalDp(scale)
    }

}

/**
 * 字母页 / 数字页 / 符号页三页切换（纯逻辑）。
 *
 * 历史 bug（0.1.2.9 真机反馈）：页面判断里数字页排在符号页前面，而数字页
 * 「符」键只置 symbolsPage、不清 numericPage，于是点「符」后仍停在数字页，
 * 符号栏永远切不过来。本版改为：符号页优先；进符号页时保留 numericPage
 * 作为返回去向（从数字页进 → 返回回数字页，从字母页进 → 返回回字母页，
 * 宿主数字框 numericMode 同理）；进数字页一律清掉 symbolsPage，避免残留
 * 标志把人困在符号页。页面切换只翻标志、不碰组字，长句尾巴与锁定不受影响。
 */
object KbPages {
    enum class Page { LETTERS, NUMERIC, SYMBOLS }

    data class State(val numericPage: Boolean = false, val symbolsPage: Boolean = false)

    /**
     * 当前实际显示页：符号页优先于数字页（数字页「符」键能切过去的关键），
     * 宿主强制数字框 numericMode 与手动数字页等效。
     */
    fun resolve(numericMode: Boolean, state: State): Page = when {
        state.symbolsPage -> Page.SYMBOLS
        numericMode || state.numericPage -> Page.NUMERIC
        else -> Page.LETTERS
    }

    /** 进符号页：保留 numericPage 作为返回去向。 */
    fun showSymbols(state: State): State = state.copy(symbolsPage = true)

    /** 进数字页：清掉符号页标志（防残留困在符号页）。 */
    fun showNumeric(state: State): State = State(numericPage = true)

    /** 符号页返回：回数字页（来路为数字页/宿主数字框时由 resolve 定）或字母页。 */
    fun backFromSymbols(state: State): State = state.copy(symbolsPage = false)

    /** 数字页返回字母页：两标志全清。 */
    fun backFromNumeric(state: State): State = State()

    fun reset(): State = State()
}

/**
 * 全键字母行定义（纯逻辑，可单元测试）——0.1.3.0 真机反馈「德文/日文全键不对」后
 * 从服务层抽出并定死口径：
 *
 * - 德文：QWERTZ（z 与 y 互换位）。第一行 q w e r t z u i o p（10 键），
 *   第二行 a s d f g h j k l（9 键，两侧各半键空白垫齐到十键宽），
 *   第三行 y x c v b n m（7 键，两侧上档/删除各 1.5 权重垫齐）；
 *   ä/ö/ü/ß 与 é 等变音字母走字母长按滑选（见服务层 deAccentsFor），
 *   数字角标按第一行键位从左到右 1-0（z=6、u=7、i=8、o=9、p=0），
 *   第三行的 y 不带数字角标（0.1.3.0 前角标把 y 误配成 6、z 反而没有 6）。
 * - 日文：罗马字全键（与英文同行序 qwertyuiop / asdfghjkl / zxcvbnm），
 *   罗马字进组字后转假名显示与上屏（Kana）；shift 键与英文同一套大小写
 *   切换（罗马字大小写不影响假名结果，但档位必须能按回小写、不许卡住不动）。
 *   第一行字母带 1-0 数字长按滑选，与英文全键骨架一致；主行/第三行不再加
 *   英文符号角标（日文不套用）。
 * - 英文与中文全键沿用 QWERTY 行序（本对象 else 分支与日文相同行序）。
 *
 * 每行键数固定 10/9/7 不变：与英文骨架、九键总高口径共用同一套行高与
 * 权重垫齐规则（第二行半键空白、第三行 1.5 权重功能键）。
 */
object FullKeyboardLayout {

    /** 服务层 buildFullKeys 直接使用此列表逐键创建键帽。 */
    fun renderedLetterRows(lang: Lang): List<String> = letterRows(lang)

    fun letterRows(lang: Lang): List<String> = when (lang) {
        Lang.DE -> listOf("qwertzuiop", "asdfghjkl", "yxcvbnm")
        else -> listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    }

    /** 德语变音仅在 a/o/u/s 单键长按滑选，服务和回归测试共用同一来源。 */
    fun longPressAccents(lang: Lang, ch: Char): List<String> {
        if (lang != Lang.DE) return emptyList()
        return when (ch.lowercaseChar()) {
            'a' -> listOf("ä", "à", "á", "â")
            'o' -> listOf("ö", "ò", "ó", "ô")
            'u' -> listOf("ü", "ù", "ú", "û")
            's' -> listOf("ß")
            'e' -> listOf("é", "è", "ê")
            else -> emptyList()
        }
    }

    fun isGermanAccent(lang: Lang, base: Char, selected: String): Boolean =
        longPressAccents(lang, base).any { it.equals(selected, ignoreCase = true) }

    /** 第一行键串：数字角标按它从左到右对应 1..0（仅第一行字母带数字角标）。 */
    fun topRow(lang: Lang): String = renderedLetterRows(lang)[0]
}
