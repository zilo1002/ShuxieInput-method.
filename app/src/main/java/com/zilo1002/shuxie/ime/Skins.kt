package com.zilo1002.shuxie.ime

/** 皮肤配色（ARGB 数值，不依赖 Android Color，可单元测试）。 */
data class Skin(
    val name: String,
    val bg: Int,
    val keyBg: Int,
    val keyText: Int,
    val funcKeyBg: Int,
    val funcKeyText: Int,
    val accent: Int,
    val candidateText: Int,
    val toolbarText: Int
) {
    /**
     * 主键盘键底色单一口径：功能键走 [funcKeyBg]，字母/数字/空格等主键走
     * keyBg 与 funcKeyBg 的一半混合（保 alpha）。旧实现主键盘键直用 keyBg，
     * 各预设 keyBg 近乎纯白（宣纸纯白），换任何皮肤主键盘键都几乎不变色，
     * 真机反馈「这几个按钮怎么不跟着变颜色」——改后主键盘键与功能键同源：
     * 预设皮肤的色调、自定义按键底色、透明度/毛玻璃（SkinEffects 已套在两色上）
     * 都同时作用于两类键，字母键比功能键浅一档但明显带皮肤色。
     */
    fun keyColorFor(func: Boolean): Int =
        if (func) funcKeyBg else Design.blendPreserveAlpha(keyBg, funcKeyBg, 0.5f)
}

object Skins {
    val ALL: List<Skin> = listOf(
        Skin(
            // 默认皮肤「宣纸」：暖纸底 + 纯白键 + 浅驼功能键 + 深绿强调，克制耐看
            "宣纸", 0xFFEAE2D3.toInt(), 0xFFFFFFFF.toInt(),
            0xFF2B2620.toInt(), 0xFFDCD0B8.toInt(),
            0xFF4A4234.toInt(), 0xFF2E5E4E.toInt(),
            0xFF2B2620.toInt(), 0xFF6B6152.toInt()
        ),
        Skin(
            "青瓷", 0xFFDCE8E2.toInt(), 0xFFF7FBF8.toInt(),
            0xFF22332C.toInt(), 0xFFB9CFC2.toInt(),
            0xFF2E4A3E.toInt(), 0xFF2E5E4E.toInt(),
            0xFF22332C.toInt(), 0xFF3E5A4E.toInt()
        ),
        Skin(
            "黛蓝", 0xFFD9DEE8.toInt(), 0xFFF5F7FB.toInt(),
            0xFF232A38.toInt(), 0xFFB4BED2.toInt(),
            0xFF33415C.toInt(), 0xFF3A5A8C.toInt(),
            0xFF232A38.toInt(), 0xFF45536E.toInt()
        ),
        Skin(
            "樱粉", 0xFFF3E1E4.toInt(), 0xFFFFF8F9.toInt(),
            0xFF3A2A2E.toInt(), 0xFFE3C3CA.toInt(),
            0xFF6E4450.toInt(), 0xFFB05A70.toInt(),
            0xFF3A2A2E.toInt(), 0xFF7A5560.toInt()
        ),
        Skin(
            "墨黑", 0xFF141416.toInt(), 0xFF2E2E33.toInt(),
            0xFFF2F2F7.toInt(), 0xFF3D3D44.toInt(),
            0xFFD8D8DE.toInt(), 0xFF8FC7AC.toInt(),
            0xFFF2F2F7.toInt(), 0xFFAEAEB2.toInt()
        )
    )

    // 自定义皮肤色板（ARGB）：背景/按键底/按键文字/强调各一排，点选即存盘生效
    val CUSTOM_BG_COLORS: List<Int> = listOf(
        0xFFEAE2D3.toInt(), 0xFFFFFFFF.toInt(), 0xFFFDFAF0.toInt(), 0xFFDCE8E2.toInt(),
        0xFFDDE5C8.toInt(), 0xFFF3E1E4.toInt(), 0xFFD8EFE6.toInt(), 0xFFD9DEE8.toInt(),
        0xFF3E5C76.toInt(), 0xFF33415C.toInt(), 0xFF2E2E33.toInt(), 0xFF141416.toInt()
    )
    val CUSTOM_KEY_BG_COLORS: List<Int> = listOf(
        0xFFFFFFFF.toInt(), 0xFFFBF7EC.toInt(), 0xFFE8E6DF.toInt(), 0xFFC9DCD2.toInt(),
        0xFFF3CBD3.toInt(), 0xFFCBD9AC.toInt(), 0xFF4A6B8A.toInt(), 0xFF3C4A63.toInt(),
        0xFF33523F.toInt(), 0xFF2C2C30.toInt()
    )
    val CUSTOM_KEY_TEXT_COLORS: List<Int> = listOf(
        0xFF2B2620.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF2E3B4E.toInt(),
        0xFF1E2A4A.toInt(), 0xFF1F3D2B.toInt(), 0xFF4A3520.toInt(), 0xFF6E1F1F.toInt(),
        0xFF3A2A2E.toInt()
    )
    val CUSTOM_ACCENT_COLORS: List<Int> = listOf(
        0xFF2E5E4E.toInt(), 0xFF3A5A8C.toInt(), 0xFF3E6FA3.toInt(), 0xFFB05A70.toInt(),
        0xFFB5533C.toInt(), 0xFFC07F2A.toInt(), 0xFF2E7D5B.toInt(), 0xFF6C5B9E.toInt(),
        0xFF26221C.toInt(), 0xFF8C4A2F.toInt()
    )

    /** 把自定义四色（0 = 该项未自定义）叠到预设皮肤上。
     *  背景自定义时候选/工具栏文字按背景明暗派生（保证可读）；
     *  按键底自定义时功能键底跟着向背景混一档；文字色同时作用普通键与功能键。 */
    fun applyCustom(base: Skin, bg: Int, keyBg: Int, keyText: Int, accent: Int): Skin {
        if (bg == 0 && keyBg == 0 && keyText == 0 && accent == 0) return base
        var result = base
        if (bg != 0) {
            val onBg = if (Design.luminance(bg) > 0.5f) {
                0xFF2B2620.toInt()
            } else {
                0xFFF5F1E8.toInt()
            }
            result = result.copy(bg = bg, candidateText = onBg, toolbarText = onBg)
        }
        if (keyBg != 0) {
            result = result.copy(
                keyBg = keyBg,
                funcKeyBg = Design.blend(keyBg, result.bg, 0.28f)
            )
        }
        if (keyText != 0) {
            result = result.copy(keyText = keyText, funcKeyText = keyText)
        }
        if (accent != 0) {
            result = result.copy(accent = accent)
        }
        return result
    }

    val NIGHT: Skin = ALL[4]

    fun get(index: Int, nightMode: Boolean): Skin =
        if (nightMode) NIGHT else ALL[index.coerceIn(0, ALL.size - 1)]

    /**
     * 键盘生效皮肤单一口径：夜间优先（自定义与按键效果都不套，夜间必黑），
     * 否则预设/自定义四色之上统一套按键透明度与毛玻璃。
     * App 预览（MainActivity.keyboardSkinNow）与真键盘（ShuxieImeService.skin）
     * 共用此函数，保证预览里看到的键色/透明度与真机一致（0.1.3.4）。
     */
    fun effective(
        index: Int, nightMode: Boolean,
        customBg: Int, customKeyBg: Int, customKeyText: Int, customAccent: Int,
        keyAlphaPct: Int, keyFrostPct: Int
    ): Skin {
        val base = get(index, nightMode)
        return if (nightMode) base else SkinEffects.apply(
            applyCustom(base, customBg, customKeyBg, customKeyText, customAccent),
            keyAlphaPct, keyFrostPct
        )
    }
}

/**
 * 自定义皮肤效果（纯 ARGB 数值，可单元测试）：背景透明度/毛玻璃由媒体层叠加处理，
 * 这里只管按键底色的透明度与毛玻璃（乳白化）。所有百分比钳 0..100；
 * 按键透明度有可读下限 [KEY_ALPHA_MIN]，再怎么调键帽文字也不至于看不见。
 */
object SkinEffects {
    const val KEY_ALPHA_MIN = 30

    fun clampPct(v: Int): Int = v.coerceIn(0, 100)

    /** 按键生效透明度：用户值钳到下限以上（下限保证文字可读）。 */
    fun effectiveKeyAlphaPct(v: Int): Int = clampPct(v).coerceAtLeast(KEY_ALPHA_MIN)

    /** 把不透明色按百分比改 alpha（RGB 不动）。 */
    fun withAlpha(color: Int, pct: Int): Int {
        val a = (clampPct(pct) * 255 + 50) / 100
        return (a shl 24) or (color and 0x00FFFFFF)
    }

    /**
     * 按键底色毛玻璃化：浓度越高越向背景色乳白混合（最多混 65%），
     * 再套按键透明度。浓度 0 + 透明度 100 时原样返回。
     */
    fun frostedKey(color: Int, bg: Int, alphaPct: Int, frostPct: Int): Int {
        val frost = clampPct(frostPct) / 100f
        val blended = if (frost <= 0f) color else Design.blend(color, bg, frost * 0.65f)
        return withAlpha(blended, effectiveKeyAlphaPct(alphaPct))
    }

    /** 把按键透明度/毛玻璃套到皮肤上（普通键与功能键同口径）。 */
    fun apply(base: Skin, keyAlphaPct: Int, keyFrostPct: Int): Skin = base.copy(
        keyBg = frostedKey(base.keyBg, base.bg, keyAlphaPct, keyFrostPct),
        funcKeyBg = frostedKey(base.funcKeyBg, base.bg, keyAlphaPct, keyFrostPct)
    )

    /** 背景毛玻璃叠加层 alpha（0..255）：浓度直接换算，另有系统实时模糊时叠加层只做乳白罩。 */
    fun bgFrostOverlayAlpha(frostPct: Int): Int = (clampPct(frostPct) * 255) / 100

    /** 系统实时模糊半径（像素）：浓度 100 -> 30px，0 -> 不模糊（调用方传 null）。 */
    fun blurRadiusPx(frostPct: Int): Float = clampPct(frostPct) / 100f * 30f
}

/**
 * 皮肤存储分离（纯逻辑，可单元测试）：键盘皮肤与 App 外观是两套互不读取的设置。
 * - 键盘侧键：预设/四色/背景媒体/截段/裁剪/透明度/毛玻璃/夜间全部只作用于键盘。
 * - App 侧键：仅 [APP_PRESET_KEY] 决定 App 页面自身外观，默认 0（宣纸），
 *   不读任何键盘键；键盘侧改色/换背景/长按进应用页调键盘皮肤都不会改变 App 页。
 * 迁移：旧版 App 误跟键盘配色只是读取路径问题、无独立 App 键存量；
 * [migrateLegacy] 把 App 键初始化为默认、键盘键逐字保留，不把键盘值抄进 App 键。
 */
object SkinStorageKeys {
    const val APP_PRESET_KEY = "app_skin_preset"
    const val SEPARATED_MARKER_KEY = "app_skin_separated_v1"
    const val APP_SKIN_DEFAULT_PRESET = 0

    val KEYBOARD_KEYS: List<String> = listOf(
        "skin", "custom_bg", "custom_key_bg", "custom_key_text", "custom_accent",
        "night",
        "skin_bg_image", "skin_bg_video", "skin_bg_vstart", "skin_bg_vend",
        "skin_bg_alpha", "skin_bg_frost", "skin_key_alpha", "skin_key_frost",
        "skin_bg_crop_zoom", "skin_bg_crop_x", "skin_bg_crop_y"
    )

    val APP_KEYS: List<String> = listOf(APP_PRESET_KEY, SEPARATED_MARKER_KEY)

    fun keysAreDisjoint(): Boolean = KEYBOARD_KEYS.toSet().intersect(APP_KEYS.toSet()).isEmpty()

    /** App 页面固定外观：只取决于 App 侧预设序号（默认宣纸），不读键盘设置。 */
    fun appSkin(appPreset: Int): Skin =
        Skins.ALL[appPreset.coerceIn(0, Skins.ALL.size - 1)]

    /**
     * 一次性分离迁移（纯 Map 版）：输出 = 输入原样（键盘键不丢）+ App 键缺失时补默认；
     * 已有 App 键不覆盖、无任何键盘键被抄到 App 侧。
     */
    fun <T> migrateLegacy(prefs: Map<String, T>, defaultPreset: T): Map<String, T> {
        if (prefs.containsKey(APP_PRESET_KEY)) return prefs
        return prefs + (APP_PRESET_KEY to defaultPreset)
    }
}
