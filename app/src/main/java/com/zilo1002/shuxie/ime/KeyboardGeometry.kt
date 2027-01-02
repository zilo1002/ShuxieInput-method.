package com.zilo1002.shuxie.ime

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
     * - TRANSLATE（快捷翻译面板）：恒为九键总高，面板内部滚动，加载中/成功/
     *   失败/无文本/切换语言等任何状态都不撑高；
     * - SYMBOLS（符号面板）：同为九键总高（面板内网格滚动）；
     * - 其余面板（工具箱/常用语/表情/语言选择/键盘选择/语音/调节等）：null，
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
        panelName == "TRANSLATE" || panelName == "SYMBOLS" -> nineTotalDp(scale)
        panelName != "NONE" -> null
        handwriting -> null
        else -> nineTotalDp(scale)
    }

    /** 快捷翻译面板高度：恒等于九键总高。 */
    fun translatePanelHeightDp(scale: Float): Float = nineTotalDp(scale)
}
