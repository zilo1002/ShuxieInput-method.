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
     * - 语音面板（0.1.3.5 真机反馈「超出了键盘范围」）：同样固定九键总高，临时文字在面板内滚动区里滚，不把键盘窗口撑高；
     * - 其余面板（工具箱/常用语/表情/键盘选择/调节等）：null，
     *   保持各自既有高度（调节面板下方还要露真键盘预览）；
     * - 手写半屏/全屏：null。全屏手写按定义是输入法窗口内的大书写区，
     *   半屏为书写区+候选条+底行，均不在本次锁定清单内。
     */
    fun pinnedAreaHeightDp(
        panelName: String,
        symbolsPage: Boolean,
        handwriting: Boolean,
        scale: Float,
        landscape: Boolean = false,
        screenHeightDp: Float = 0f
    ): Float? {
        // 横屏：钉高清单不变（NONE/SYMBOLS/LANG/VOICE），只是把九键总高钳进横屏
        // 可用预算（见 landscapePinnedHeightDp）；调节面板横屏同样钳预算，
        // 避免预览键盘把底行推出屏幕。竖屏（默认参）逐字保持原口径。
        val pinned: Float? = when {
            panelName == "SYMBOLS" || panelName == "LANG" || panelName == "VOICE" -> nineTotalDp(scale)
            panelName != "NONE" -> null
            handwriting -> null
            else -> nineTotalDp(scale)
        }
        if (!landscape || screenHeightDp <= 0f) return pinned
        return when {
            pinned != null -> minOf(pinned, landscapeAreaBudgetDp(screenHeightDp))
            panelName == "ADJUST" -> landscapeAreaBudgetDp(screenHeightDp)
            else -> null
        }
    }

    // ---------- 横屏与多机型几何（0.1.3.4 纯逻辑） ----------

    /** 工具栏/候选栏/快捷翻译细条/外边距在横屏上预留的总高度（dp）。 */
    const val LANDSCAPE_BAR_RESERVE_DP: Float = 118f

    /** 横屏键盘区最小可用高度，矮于此宁可让宿主少露一点也不把键压扁到不能点。 */
    const val LANDSCAPE_MIN_AREA_DP: Float = 150f

    /** 面板标题行在滚动区之外占的高度预留（gridButtons 等滚动视口钳高用）。 */
    const val PANEL_TITLE_RESERVE_DP: Float = 40f

    /** 横竖判定（dp 口径，宽大于高即横屏；零/负尺寸不判横屏）。 */
    fun isLandscapeDp(widthDp: Float, heightDp: Float): Boolean =
        widthDp > 0f && heightDp > 0f && widthDp > heightDp

    /**
     * 横屏键盘区预算：屏幕高扣掉栏与边距预留，下限 [LANDSCAPE_MIN_AREA_DP]。
     * 例：高 360dp 的横屏预算 242dp，九键总高 228dp 不受影响；
     * 高 320dp 时预算 202dp，键盘区钳到 202dp，底边不推出屏幕。
     */
    fun landscapeAreaBudgetDp(screenHeightDp: Float): Float =
        (screenHeightDp - LANDSCAPE_BAR_RESERVE_DP).coerceAtLeast(LANDSCAPE_MIN_AREA_DP)

    /** 横屏下钉高：九键总高与横屏预算取小。 */
    fun landscapePinnedHeightDp(screenHeightDp: Float, scale: Float): Float =
        minOf(nineTotalDp(scale), landscapeAreaBudgetDp(screenHeightDp))

    /**
     * 面板滚动视口高度：竖屏原样用想要的高度；横屏钳进「横屏预算 − 标题预留」，
     * 保证滚动区本身（不只是内容）不出屏幕、滚到底也够得着最后一行。
     */
    fun scrollHeightDp(
        wantedDp: Float,
        landscape: Boolean,
        screenHeightDp: Float,
        reserveDp: Float = PANEL_TITLE_RESERVE_DP
    ): Float {
        if (!landscape || screenHeightDp <= 0f) return wantedDp
        val cap = (landscapeAreaBudgetDp(screenHeightDp) - reserveDp).coerceAtLeast(80f)
        return minOf(wantedDp, cap)
    }

    /**
     * 手写板高（dp）：竖屏保持旧口径（全屏 42% 屏高钳 240..360、半屏三行键高）；
     * 横屏按预算扣掉标题条+识别条+底行（约 150dp）后取剩余，下限保住可写。
     */
    fun handwritingPadHeightDp(
        full: Boolean,
        scale: Float,
        landscape: Boolean,
        screenHeightDp: Float
    ): Float {
        val fixedRowsDp = 150f
        return if (landscape && screenHeightDp > 0f) {
            val room = landscapeAreaBudgetDp(screenHeightDp) - fixedRowsDp
            if (full) room.coerceIn(96f, 240f)
            else minOf(keyHeightDp(3, scale), room.coerceAtLeast(88f))
        } else if (full) {
            (screenHeightDp * 0.42f).coerceIn(240f, 360f)
        } else {
            keyHeightDp(3, scale)
        }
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

/**
 * 游戏小悬浮键盘（0.1.3.4）几何（纯逻辑）：只决定方框尺寸/是否启用/拖拽钳位，
 * 0.1.3.5 加游戏门槛：小键盘只在游戏模式（手动开或宿主声明游戏类别）时生效，非游戏场景回落普通键盘。
 * 键位本身复用九键/笔画原 builder（没有第二套布局）。
 * 系统页面的限制：输入法视图不能离开系统 IME 窗口，本方框是窗口内
 * 可拖动缩小版，拖拽范围限键盘区内部；报告按此口径如实写，不冒充全屏悬浮。
 */
object MiniKeyboardLogic {
    /** 方框上方 pill 条高（dp）：组字区 + 「展开」+ 拖动把手，照参考视频形态。 */
    const val PILL_DP: Float = 34f

    /** 游戏是否激活：手动「游戏模式」开，或宿主 App 声明了 GAME 类别。 */
    fun gameActive(manualGameMode: Boolean, hostIsGame: Boolean): Boolean =
        manualGameMode || hostIsGame

    fun useMini(
        miniOn: Boolean, gameActive: Boolean, suspended: Boolean,
        panelNone: Boolean, nineOrStroke: Boolean
    ): Boolean = miniOn && gameActive && !suspended && panelNone && nineOrStroke

    /** 面板小方块版（工具箱/表情/符号/语言）：游戏门槛同上，只是不要求面板为空。 */
    fun useMiniPanel(
        miniOn: Boolean, gameActive: Boolean, suspended: Boolean, nineOrStrokeMode: Boolean
    ): Boolean = miniOn && gameActive && !suspended && nineOrStrokeMode

    /** 展开后恢复小键盘的入口可见条件（挂起中且门槛仍成立、当前是九键/笔画页）。 */
    fun canRestoreMini(
        miniOn: Boolean, gameActive: Boolean, suspended: Boolean,
        panelNone: Boolean, nineOrStroke: Boolean
    ): Boolean = miniOn && gameActive && suspended && panelNone && nineOrStroke

    /** 工具箱开/关小键盘后的提示文案（照视频口径：开启明说仅游戏模式生效）。 */
    fun miniToast(enabledNow: Boolean, gameActive: Boolean): String = when {
        !enabledNow -> "游戏小键盘已关闭"
        gameActive -> "游戏小键盘已开启，仅在游戏模式下生效"
        else -> "游戏小键盘只在游戏模式下生效：先打开「游戏模式」，或打开声明为游戏的 App 后再用"
    }

    /** 开启小键盘时不在游戏模式的提示文案；其余情况 null（不打扰）。 */
    fun miniToggleHint(miniOn: Boolean, gameActive: Boolean): String? =
        if (miniOn && !gameActive) {
            "游戏小键盘只在游戏模式下生效：先在工具箱打开「游戏模式」，或打开声明为游戏的 App 后再用"
        } else {
            null
        }

    /** 方框宽：小屏按屏宽 72%、封顶 260dp、保底 180dp（窄大屏都适配）。 */
    fun sizeDp(screenWidthDp: Float): Float {
        val byScreen = (screenWidthDp * 0.72f).coerceAtLeast(180f)
        return minOf(byScreen, 260f)
    }

    /** 方框总高 = pill 条 + 九键四行总高（与正常九键同高口径）+ 上下边距。 */
    fun heightDp(keyHeightScale: Float): Float =
        PILL_DP + KeyboardGeometry.nineTotalDp(keyHeightScale) + 6f

    /** 拖拽偏移钳位（像素）：方框始终整块留在键盘区内，负值钳 0。 */
    fun clampOffsetPx(
        desiredX: Int, desiredY: Int,
        boxW: Int, boxH: Int, areaW: Int, areaH: Int
    ): Pair<Int, Int> {
        val maxX = maxOf(0, areaW - boxW)
        val maxY = maxOf(0, areaH - boxH)
        return desiredX.coerceIn(0, maxX) to desiredY.coerceIn(0, maxY)
    }
}
