package com.zilo1002.shuxie.ime

/**
 * 舒写设计系统（0.1.1.5）。
 *
 * 一套令牌管全部界面：键盘、候选栏、工具栏、各面板、设置页都从这里取
 * 颜色派生、圆角、间距与字号层级，不再各写各的。
 *
 * 原则：
 * - 字体用内置 Noto Sans CJK SC 子集（BundledFont），不跟随设备
 *   手写/艺术字体——系统 sans-serif 会被主题字体映射，指定了也没用。
 * - 强调克制：首选/选中态用「强调色文字 + 浅色底」，不用整块饱和色底白字。
 * - 键帽与背景有明确但柔和的对比：键帽带 1dp 发丝描边，
 *   功能键比字母键深一档，层级一眼分清。
 * - 图标统一线条风格（res/drawable/ic_*.xml 矢量），不用 emoji 当图标。
 *
 * 颜色派生是纯数值运算（ARGB Int），可单元测试，不依赖 Android Color。
 */
object Design {

    // ---- 字体（内置子集见 BundledFont；以下仅作加载失败回退） ----
    const val FONT_FAMILY = "sans-serif"
    const val FONT_FAMILY_MEDIUM = "sans-serif-medium"
    const val FONT_ASSET = "shuxie-sans.otf"

    // ---- 圆角（dp） ----
    const val RADIUS_KEY = 10f        // 键帽
    const val RADIUS_CARD = 14f      // 面板卡片/按钮
    const val RADIUS_PILL = 999f     // 胶囊（标签/选中底）
    const val RADIUS_BUBBLE = 14f    // 按键气泡

    // ---- 间距（dp） ----
    const val GAP_KEY = 5f           // 键间距（横竖统一，每键边距一半）
    const val GAP_PANEL = 6f         // 面板网格间距
    const val PAD_BAR_H = 4f         // 顶栏左右内边距

    // ---- 顶栏（工具栏/候选栏共用一行） ----
    const val BAR_HEIGHT_DP = 46f
    const val BAR_PINYIN_ROW_DP = 22f    // 两行式候选栏上行（拼音）
    const val BAR_CANDIDATE_ROW_DP = 40f // 两行式候选栏下行（候选）
    const val BAR_ICON_BUTTON_DP = 36f   // 工具箱/展开/关闭等图标按钮宽（统一尺寸）
    const val BAR_PINYIN_MAX_DP = 72f    // 组字拼音区最大宽，不许挤候选

    // ---- 字号层级（sp，乘用户 fontScale 前） ----
    const val TEXT_KEY_SINGLE = 20f      // 单字/单字母键
    const val TEXT_KEY_DOUBLE = 15.5f    // 双字功能键（重输/分词/中EN）
    const val TEXT_KEY_MULTI = 14.5f     // 三字以上功能键（空格/返回/123）
    const val TEXT_KEY_SUB_MAIN = 16.5f  // 带小字键的主字（九键 ABC）
    const val TEXT_CANDIDATE = 17f       // 候选
    const val TEXT_CANDIDATE_FIRST = 17.5f
    const val TEXT_PINYIN = 13f          // 组字拼音段
    const val TEXT_TOOLBAR = 14.5f
    const val TEXT_PANEL_TITLE = 16f
    const val TEXT_PANEL_ITEM = 15f
    const val TEXT_PANEL_SMALL = 13f
    const val TEXT_TAB = 14f

    /** 候选左右内边距（dp）：紧凑，保证一行看得到 4–6 个候选。 */
    const val CANDIDATE_PAD_H = 8f

    /**
     * 九键左列音节字号：统一 14sp，不许忽大忽小（实机反馈）；
     * 只有 6 字母长音节（zhuang/chuang）才降一档防截断。
     */
    fun syllableTextSize(syllable: String): Float =
        if (syllable.length >= 6) 12.5f else 14f

    // ---- 键盘调节紧凑面板（dp）：只占键盘上方一小条，不遮挡预览 ----
    const val ADJUST_TITLE_DP = 32f     // 标题行：取消/键盘调节/完成
    const val ADJUST_ROW_DP = 32f       // 每行滑杆：标签+滑杆+数值
    const val ADJUST_HINT_DP = 20f      // 底部提示+恢复默认一行
    /** 调节条悬浮在键盘区内（FrameLayout 覆盖键盘上部），名义总高 32+3*32+20=148dp（各行是最小高，系统字体放大时按文字实际高生长），键盘外额外占高为 0，不把键盘顶下去。 */
    const val ADJUST_PANEL_DP = ADJUST_TITLE_DP + ADJUST_ROW_DP * 3 + ADJUST_HINT_DP
    /** 调节条在键盘区之外额外占的高度：0（悬浮在键盘区内）。 */
    const val ADJUST_EXTRA_DP = 0f

    /** 键帽主字字号下限（sp）：封顶再狠也不许把主字封没（0.1.1.8 实机教训）。 */
    const val TEXT_KEY_MAIN_MIN = 13f
    /** 键帽小字字号下限（sp）。 */
    const val TEXT_KEY_SUB_MIN = 8.5f

    /**
     * 键帽主字字号：双行键（小字行+主字行两个独立 TextView，见 keyView）
     * 总高约 主字*1.18 + 小字*1.18，单行键 主字*1.18，
     * 不得超过键高减 6dp；同时有下限，字母/空格主字永远是主角、完整可见。
     */
    fun keyTextSizeSp(
        baseSp: Float,
        fontScale: Float,
        keyHeightScale: Float,
        hasSub: Boolean,
        systemFontScale: Float = 1f
    ): Float {
        // 系统字体缩放会同比例放大 sp 的实际占高，封顶须除以它（0.1.2.2 真机截字修复）
        val sys = if (systemFontScale.isFinite() && systemFontScale > 0f) {
            systemFontScale
        } else {
            1f
        }
        val keyDp = KeyboardGeometry.KEY_HEIGHT_DP * keyHeightScale
        val avail = (keyDp - 6f).coerceAtLeast(24f)
        val lineFactor = if (hasSub) 1.18f + 0.55f * 1.18f else 1.18f
        val cap = avail / lineFactor / sys
        // 下限不得超过封顶：系统缩放极大时下限优先于封顶会把字顶出键高被裁
        val floor = minOf(TEXT_KEY_MAIN_MIN, cap)
        return minOf(baseSp * fontScale, cap).coerceAtLeast(floor)
    }

    /** 键帽小字字号：主字的 0.55 倍，有下限。 */
    fun keySubTextSizeSp(mainSp: Float, systemFontScale: Float = 1f): Float {
        val raw = mainSp * 0.55f
        // 系统缩放 >1 时不用下限顶高小字（会把双行总高顶出键高）；主字已按封顶选定，
        // 小字按主字 0.55 倍即可，极端情况下略小但完整可见
        val floor = if (systemFontScale > 1f) minOf(TEXT_KEY_SUB_MIN, raw) else TEXT_KEY_SUB_MIN
        return raw.coerceAtLeast(floor)
    }

    /** 双行键帽文字估算高度（dp），单元测试断言不超键高、主字不为空。 */
    fun keyTextHeightDp(textSizeSp: Float, hasSub: Boolean): Float =
        textSizeSp * 1.18f + if (hasSub) keySubTextSizeSp(textSizeSp) * 1.18f else 0f

    // ---- 颜色派生（纯 ARGB 运算） ----

    /** 两色混合：[ratio] 为 [b] 的占比（0..1）。 */
    fun blend(a: Int, b: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val ca = (a shr shift) and 0xFF
            val cb = (b shr shift) and 0xFF
            return (ca + (cb - ca) * r).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** 两色混合但保留 [a] 的 alpha（blend 强制不透明）：按键透明度套过之后再派生字母键底色时用。 */
    fun blendPreserveAlpha(a: Int, b: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val ca = (a shr shift) and 0xFF
            val cb = (b shr shift) and 0xFF
            return (ca + (cb - ca) * r).toInt().coerceIn(0, 255)
        }
        return ((a shr 24) and 0xFF) shl 24 or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** 浅色强调底：强调色掺进背景，首选/选中态用它衬强调色文字，克制不刺眼。 */
    fun accentSoft(skin: Skin): Int = blend(skin.bg, skin.accent, 0.16f)

    /** 发丝描边：键帽边缘与背景分开，柔和不抢眼。 */
    fun hairline(skin: Skin): Int = blend(skin.bg, skin.keyText, 0.14f)

    /** 按下态：浅色底加深、深色底变亮，幅度克制。 */
    fun pressed(color: Int): Int {
        val lum = luminance(color)
        return if (lum > 0.5f) blend(color, 0xFF000000.toInt(), 0.10f)
        else blend(color, 0xFFFFFFFF.toInt(), 0.14f)
    }

    /** 相对亮度（0..1，近似）。 */
    fun luminance(color: Int): Float {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    /** 三级文字：次要文字由主文字向背景退一档。 */
    fun textSecondary(skin: Skin): Int = blend(skin.keyText, skin.bg, 0.38f)

    /** 三级文字：提示/小字再退一档。 */
    fun textTertiary(skin: Skin): Int = blend(skin.keyText, skin.bg, 0.55f)
}
