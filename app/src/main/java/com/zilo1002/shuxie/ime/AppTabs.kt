package com.zilo1002.shuxie.ime

/**
 * 应用底部「抽屉书签」键位（真机需求，按参考视频形态）：六页是彩色
 * 书签并排在底部，选中页上浮。底部不设托盘前板（真机反馈白 pill
 * 盖住书签下半截「删掉」后移除），标签两种状态都完整可见。
 * 纯逻辑（几何常量与文案表）与渲染分开，回归测试钉住：六页不丢、
 * 无托盘几何、选中上浮量更大、两种状态标签都在容器内可见。
 */
object AppTabs {
    /** 页面全名（与六页入口一一对应，顺序即底部键位顺序）。 */
    val LABELS = listOf("概览", "键盘与皮肤", "输入设置", "词库", "备份恢复", "关于")

    /** 书签上显示的短标签（六签并排时全名会挤断；全名保留在无障碍描述里）。 */
    val DISPLAY_LABELS = listOf("概览", "键盘皮肤", "设置", "词库", "备份", "关于")

    /** 每张书签的图标（单个 BMP 字形，常见字体可显示）。 */
    val ICONS = listOf("⌂", "▦", "⚙", "≡", "↺", "ⓘ")

    /** 书签底色（视频里的粉彩序列：绿、黄、灰、橙、粉，补一张蓝紫）。 */
    val COLORS = listOf(
        0xFFB9CC9F.toInt(), 0xFFF2C14E.toInt(), 0xFFB8BEC2.toInt(),
        0xFFF0955A.toInt(), 0xFFD8A7BA.toInt(), 0xFFA9B8D8.toInt()
    )

    const val CONTAINER_HEIGHT_DP = 88f
    const val TAB_HEIGHT_DP = 70f
    const val RAISE_DP = 18f

    /** 书签内图标底边距书签顶的距离（上边距 5 + 小横线 2.5 + 间距 3 + 图标高约 22）。 */
    const val ICON_BOTTOM_OFFSET_DP = 32f

    /** 标签顶边距书签顶的距离；标签高约 14dp。 */
    const val LABEL_TOP_OFFSET_DP = 34f
    const val LABEL_HEIGHT_DP = 14f

    fun isSelected(index: Int, current: Int): Boolean = index == current

    fun raiseDp(selected: Boolean): Float = if (selected) RAISE_DP else 0f

    /** 某签在给定选中态下，图标底边的容器坐标（自容器顶向下）。 */
    fun iconBottomDp(selected: Boolean): Float =
        (CONTAINER_HEIGHT_DP - TAB_HEIGHT_DP - raiseDp(selected)) + ICON_BOTTOM_OFFSET_DP

    fun labelTopDp(selected: Boolean): Float =
        (CONTAINER_HEIGHT_DP - TAB_HEIGHT_DP - raiseDp(selected)) + LABEL_TOP_OFFSET_DP

    fun labelBottomDp(selected: Boolean): Float = labelTopDp(selected) + LABEL_HEIGHT_DP
}
