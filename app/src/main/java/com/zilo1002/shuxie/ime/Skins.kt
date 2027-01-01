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
)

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
}
