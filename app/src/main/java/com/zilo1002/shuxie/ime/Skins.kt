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

    val NIGHT: Skin = ALL[4]

    fun get(index: Int, nightMode: Boolean): Skin =
        if (nightMode) NIGHT else ALL[index.coerceIn(0, ALL.size - 1)]
}
