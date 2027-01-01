package com.zilo1002.shuxie.ime

import kotlin.math.roundToInt

/**
 * 键盘调节滑杆的纯逻辑（可单元测试）：
 * 高度/字体/抬高三项的滑杆进度与设置值互转，拖动即实时预览，
 * 松手保存、取消恢复打开面板时的原值。
 */
object AdjustLogic {

    // 高度缩放 0.70..1.50，滑杆 0..80（每格 0.01）
    const val HEIGHT_MIN = 0.7f
    const val HEIGHT_MAX = 1.5f
    const val HEIGHT_STEPS = 80

    // 字体缩放 0.80..1.40，滑杆 0..60
    const val FONT_MIN = 0.8f
    const val FONT_MAX = 1.4f
    const val FONT_STEPS = 60

    // 抬高 0..56dp，滑杆 0..56（每格 1dp）
    const val RAISE_MAX = 56

    fun heightFromProgress(progress: Int): Float =
        (HEIGHT_MIN + progress.coerceIn(0, HEIGHT_STEPS) * 0.01f)
            .coerceIn(HEIGHT_MIN, HEIGHT_MAX)

    fun heightProgress(value: Float): Int =
        ((value.coerceIn(HEIGHT_MIN, HEIGHT_MAX) - HEIGHT_MIN) * 100)
            .roundToInt().coerceIn(0, HEIGHT_STEPS)

    fun fontFromProgress(progress: Int): Float =
        (FONT_MIN + progress.coerceIn(0, FONT_STEPS) * 0.01f)
            .coerceIn(FONT_MIN, FONT_MAX)

    fun fontProgress(value: Float): Int =
        ((value.coerceIn(FONT_MIN, FONT_MAX) - FONT_MIN) * 100)
            .roundToInt().coerceIn(0, FONT_STEPS)

    fun raiseFromProgress(progress: Int): Int = progress.coerceIn(0, RAISE_MAX)

    fun raiseProgress(value: Int): Int = value.coerceIn(0, RAISE_MAX)

    /**
     * 调节预览是否需要重建键盘：高度或字体变了才重建；
     * 只改抬高时不重建（抬高只改根布局底部边距，立刻跟手；
     * 高度/字体每次拖动整块重建预览是掉帧来源）。
     */
    fun needsPreviewRebuild(last: Snapshot?, current: Snapshot): Boolean =
        last == null ||
            last.keyHeightScale != current.keyHeightScale ||
            last.fontScale != current.fontScale

    /** 打开调节面板时记下的原值，取消时原样恢复。 */
    data class Snapshot(val keyHeightScale: Float, val fontScale: Float, val raiseDp: Int)
}
