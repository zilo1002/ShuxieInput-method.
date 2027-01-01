package com.zilo1002.shuxie.ime

import android.graphics.Color

/** 皮肤配色。 */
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
            "宣纸", Color.parseColor("#F1EBE0"), Color.parseColor("#FFFFFF"),
            Color.parseColor("#2B2620"), Color.parseColor("#E3D9C7"),
            Color.parseColor("#4A4234"), Color.parseColor("#2E5E4E"),
            Color.parseColor("#2B2620"), Color.parseColor("#6B6152")
        ),
        Skin(
            "青瓷", Color.parseColor("#DCE8E2"), Color.parseColor("#F7FBF8"),
            Color.parseColor("#22332C"), Color.parseColor("#B9CFC2"),
            Color.parseColor("#2E4A3E"), Color.parseColor("#2E5E4E"),
            Color.parseColor("#22332C"), Color.parseColor("#3E5A4E")
        ),
        Skin(
            "黛蓝", Color.parseColor("#D9DEE8"), Color.parseColor("#F5F7FB"),
            Color.parseColor("#232A38"), Color.parseColor("#B4BED2"),
            Color.parseColor("#33415C"), Color.parseColor("#3A5A8C"),
            Color.parseColor("#232A38"), Color.parseColor("#45536E")
        ),
        Skin(
            "樱粉", Color.parseColor("#F3E1E4"), Color.parseColor("#FFF8F9"),
            Color.parseColor("#3A2A2E"), Color.parseColor("#E3C3CA"),
            Color.parseColor("#6E4450"), Color.parseColor("#B05A70"),
            Color.parseColor("#3A2A2E"), Color.parseColor("#7A5560")
        ),
        Skin(
            "墨黑", Color.parseColor("#1C1C1E"), Color.parseColor("#2C2C2E"),
            Color.parseColor("#F2F2F7"), Color.parseColor("#3A3A3C"),
            Color.parseColor("#D8D8DE"), Color.parseColor("#7FB69E"),
            Color.parseColor("#F2F2F7"), Color.parseColor("#AEAEB2")
        )
    )

    val NIGHT: Skin = ALL[4]

    fun get(index: Int, nightMode: Boolean): Skin =
        if (nightMode) NIGHT else ALL[index.coerceIn(0, ALL.size - 1)]
}
