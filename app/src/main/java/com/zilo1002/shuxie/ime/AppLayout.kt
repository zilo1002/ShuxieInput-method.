package com.zilo1002.shuxie.ime

/**
 * App 六页布局常量与判定（纯逻辑）：页边距/卡片内边距/分组间距/内容最大宽度，
 * 以及概览页「当前输入法是不是舒写」的状态文案。渲染在 MainActivity，
 * 常量收在这里让回归测试能钉住窄屏不截字与宽屏不拉满的口径。
 * 只管 App 页自身的版式，不碰键盘皮肤（两套已拆分，见 SkinStorageKeys）。
 */
object AppLayout {
    const val PAGE_PAD_X_DP = 20f
    const val PAGE_PAD_TOP_DP = 6f
    const val PAGE_PAD_BOTTOM_DP = 32f
    const val CARD_PAD_X_DP = 16f
    const val CARD_PAD_Y_DP = 12f
    const val SECTION_GAP_DP = 24f
    const val ROW_GAP_DP = 6f
    const val MAX_CONTENT_WIDTH_DP = 640f

    /** 滚动内容列宽：小屏占满，宽屏/横屏封顶，避免一行拉满难读。 */
    fun contentWidthDp(screenWidthDp: Float): Float =
        screenWidthDp.coerceAtMost(MAX_CONTENT_WIDTH_DP)

    /** 当前默认输入法是不是本包（概览页状态行用，扁平化名形如 pkg/类名）。 */
    fun isCurrentIme(defaultInputMethod: String?, packageName: String): Boolean =
        !defaultInputMethod.isNullOrEmpty() &&
            defaultInputMethod.startsWith("$packageName/")

    fun imeStatusText(isCurrent: Boolean): String =
        if (isCurrent) "舒写是当前输入法，可以直接试打。"
        else "舒写还不是当前输入法，按下面两步启用后就能用。"
}
