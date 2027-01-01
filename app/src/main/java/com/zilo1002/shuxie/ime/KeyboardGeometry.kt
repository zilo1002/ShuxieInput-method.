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
}
