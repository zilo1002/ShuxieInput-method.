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
        "键盘调节", "快捷翻译", "抬高", "按键反馈", "单手", "夜间", "繁体", "中文联想",
        "皮肤", "游戏小键盘", "游戏模式", "自定义皮肤", "定制工具栏", "帮助与反馈", "更多设置"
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

/**
 * 工具箱格子几何（纯逻辑，可单元测试）：0.1.3.4 真机反馈两条——
 * 标签被格子切字、同一行四格高低不齐。根因是旧实现每格用一个 TextView
 * 装「图标\n标签」，5 字标签在格宽内折成第二行变三行挤爆固定格高，
 * 图标行高还随字形浮动。现格子结构定死为图标行 + 标签行两段固定高：
 * 同一行四格顶部/底部/高度只由 [CELL_HEIGHT_DP] 与统一边距决定，
 * 与标签内容无关；标签字号按格内可用宽算（[labelSp]），中文标签单行不折行、
 * 不缺尾字。窄屏（320dp）与大字体缩放下仍单行（字号自动收小而不是切字）。
 */
object ToolboxLayout {
    /** 格子高（dp，四列十二格全行统一）。 */
    const val CELL_HEIGHT_DP: Float = 68f
    /** 格子四边边距（dp，每格相同，保证行距一致）。 */
    const val CELL_MARGIN_DP: Float = 3f
    /** 格内横向内边距（dp，左右各一份）。 */
    const val CELL_PAD_X_DP: Float = 4f
    const val CELL_PAD_TOP_DP: Float = 5f
    const val CELL_PAD_BOTTOM_DP: Float = 5f

    /** 图标行高 = 格高 40%，与标签内容无关。 */
    fun iconRowHeightDp(cellHeightDp: Float = CELL_HEIGHT_DP): Float = cellHeightDp * 0.40f

    /** 标签行高 = 格高扣图标行与上下内边距，剩余全归标签行。 */
    fun labelRowHeightDp(cellHeightDp: Float = CELL_HEIGHT_DP): Float =
        (cellHeightDp - CELL_PAD_TOP_DP - CELL_PAD_BOTTOM_DP - iconRowHeightDp(cellHeightDp))
            .coerceAtLeast(18f)

    /** 一行总高（含上下边距），三行同此值。 */
    fun rowHeightDp(cellHeightDp: Float = CELL_HEIGHT_DP): Float =
        cellHeightDp + 2 * CELL_MARGIN_DP

    /** 滚动视口高 = 行数 × 行高，不再按旧「四行」固定高留死空白。 */
    fun gridViewportHeightDp(rows: Int, cellHeightDp: Float = CELL_HEIGHT_DP): Float =
        rows.coerceAtLeast(1) * rowHeightDp(cellHeightDp)

    /** 格内可用宽（dp）：屏宽均分列宽扣边距与内边距，下限保住最小可读。 */
    fun cellInnerWidthDp(screenWidthDp: Float, columns: Int): Float =
        (screenWidthDp / columns.coerceAtLeast(1) - 2 * CELL_MARGIN_DP - 2 * CELL_PAD_X_DP)
            .coerceAtLeast(40f)

    /** 估算字宽单位：全角字 1、ASCII 字母/数字 0.55、空格 0.3、其他符号 0.7。 */
    fun glyphUnits(label: String): Float = label.sumOf { ch ->
        when {
            ch == ' ' -> 0.3
            ch.code >= 0x2E80 -> 1.0
            ch.isLetterOrDigit() -> 0.55
            else -> 0.7
        }
    }.toFloat()

    /**
     * 标签字号（sp，未乘缩放前的标称值）：标称 [baseSp] 与「格内宽可容下」
     * 的上限取小，再乘用户字体缩放与系统字体缩放后仍单行。下限 8sp：
     * 极端缩放下宁可字小一号也不切尾字。
     */
    fun labelSp(
        label: String, innerWidthDp: Float, baseSp: Float,
        userFontScale: Float, systemFontScale: Float
    ): Float {
        val scale = (userFontScale * systemFontScale)
            .takeIf { it.isFinite() && it > 0f } ?: 1f
        val units = glyphUnits(label).coerceAtLeast(1f)
        val fit = innerWidthDp / (units * scale)
        return minOf(baseSp, fit).coerceIn(5f, baseSp.coerceAtLeast(5f))
    }

    /** 给定字号口径下标签是否单行放得下（回归断言用，与 [labelSp] 同一估算）。 */
    fun fitsOneLine(
        label: String, innerWidthDp: Float, sp: Float,
        userFontScale: Float, systemFontScale: Float
    ): Boolean {
        val scale = (userFontScale * systemFontScale)
            .takeIf { it.isFinite() && it > 0f } ?: 1f
        return glyphUnits(label) * sp * scale <= innerWidthDp + 0.01f
    }
}

/**
 * 大小写 Shift 状态机（0.1.3.4 用户定口径，双击锁定）。纯逻辑，返回新状态
 * （shiftOn 一次性大写，capsLock 双击锁定大写）：
 * - 生效布局（拼音全键、英文全键）：
 *   小写时单击 -> 一次性大写（下个字母后回小写）；shiftOn 时再单击（双击）
 *   -> capsLock 锁定连打大写；capsLock 时单击 -> 立即解锁回小写。
 * - 其余布局：单击开/关一次性大写，不进锁定态（不外扩）。
 * 字母入字走 [afterLetter]：锁定保持、一次性消费掉。布局/语言一切换由
 * 键盘侧复位（[resetOnLayoutChange]），锁定状态不跟过去。
 */
object ShiftLockLogic {

    fun qualifies(zhFull: Boolean, english: Boolean): Boolean = zhFull || english

    fun tap(shiftOn: Boolean, capsLock: Boolean, qualifies: Boolean): Pair<Boolean, Boolean> =
        when {
            capsLock -> false to false
            qualifies && shiftOn -> false to true
            shiftOn -> false to false
            else -> true to false
        }

    /** 字母已入组/上屏后：锁定保持不变，一次性 shift 消费。 */
    fun afterLetter(shiftOn: Boolean, capsLock: Boolean): Pair<Boolean, Boolean> =
        if (capsLock) shiftOn to true else false to false

    fun resetOnLayoutChange(previousKey: String, newKey: String): Boolean =
        previousKey.isNotEmpty() && previousKey != newKey
}
