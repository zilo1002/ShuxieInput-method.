package com.zilo1002.shuxie.ime

/**
 * 下拉栏/工具箱/关闭键盘的入口状态规则（纯逻辑，可单元测试）。
 *
 * 正常输入法惯例（搜狗等）：
 * - 工具栏/候选栏右上角固定「关闭/收起键盘」⌄，语言切换在键盘下边中/英键，
 *   右上角不放语言胶囊；
 * - 组字时顶部是候选栏：最左保留工具箱下拉入口，右侧候选展开与关闭键盘
 *   两个按钮分开、互不误触；
 * - 点候选展开打开多行候选面板，展开图标变「收起」图标；工具箱下拉与候选
 *   展开互不冲突，任一时刻只开一个面板。
 */
object DropdownLogic {

    /** 工具箱下拉的项目顺序，「更多设置」必须在最后。 */
    val TOOLBOX_LABELS = listOf(
        "键盘调节", "快捷翻译", "抬高", "按键反馈", "单手", "夜间", "繁体",
        "皮肤", "自定义皮肤", "定制工具栏", "帮助与反馈", "更多设置"
    )

    data class BarState(
        /** 显示候选栏（组字中或候选展开面板打开时）。 */
        val showCandidateBar: Boolean,
        /** 显示工具栏（无组字且不在候选展开面板时）。 */
        val showToolbar: Boolean,
        /** 工具箱下拉入口是否可见（工具栏最左或候选栏最左，恒可见）。 */
        val toolboxVisible: Boolean,
        /** 候选展开按钮文案；null 表示当前不显示展开按钮。 */
        val expandLabel: String?,
        /** 右上角关闭键盘按钮恒可见。 */
        val closeKeyboardVisible: Boolean
    )

    /**
     * @param panel 当前面板名（NONE/CANDIDATES/TOOLBOX/…）
     * @param hasCandidates 是否有候选
     * @param hasComposing 是否在组字
     */
    fun barState(panel: String, hasCandidates: Boolean, hasComposing: Boolean): BarState {
        val composing = hasCandidates || hasComposing
        val candidatesPanel = panel == "CANDIDATES"
        // 快捷翻译细条模式不占用本栏状态：细条是候选栏上方独立一行，
        // 候选栏/工具栏照常按组字切换，开/关细条不改变它们的显隐口径。
        val showCandidateBar = composing &&
            (panel == "NONE" || candidatesPanel)
        return BarState(
            showCandidateBar = showCandidateBar,
            showToolbar = !showCandidateBar,
            toolboxVisible = true,
            expandLabel = when {
                candidatesPanel -> "收起"
                showCandidateBar && hasCandidates -> "展开"
                else -> null
            },
            closeKeyboardVisible = true
        )
    }
}


/** 皮肤工具箱按钮短/长按路由：短按留在输入法换预设，长按进 App 自定义皮肤页。 */
object SkinButtonRoute {
    enum class Destination { CYCLE_PRESET_IN_IME, OPEN_APP_CUSTOM_SKIN }

    fun destination(longPress: Boolean): Destination = if (longPress) {
        Destination.OPEN_APP_CUSTOM_SKIN
    } else {
        Destination.CYCLE_PRESET_IN_IME
    }
}
