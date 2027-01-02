package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.BgCrop
import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.SkinEffects
import com.zilo1002.shuxie.ime.SkinStorageKeys
import com.zilo1002.shuxie.ime.Skins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.3.1 皮肤批回归：透明度/毛玻璃、背景裁剪、键盘/App 皮肤分离、主键跟随皮肤色。
 * 纯逻辑部分（数值/键名/变换钳制）可单测；渲染路径（keyView 走 keyColorFor、
 * RenderEffect 模糊、TextureView 平移）真机验，不在此冒充。
 */
class SkinEffectsCropTest {

    // ---------- 透明度与毛玻璃 ----------

    @Test
    fun withAlphaScalesAlphaKeepsRgb() {
        val c = 0xFF3E5C76.toInt()
        assertEquals(c, SkinEffects.withAlpha(c, 100))
        assertEquals(0, SkinEffects.withAlpha(c, 0) ushr 24)
        assertEquals(128, SkinEffects.withAlpha(c, 50) ushr 24)
        assertEquals(c and 0x00FFFFFF, SkinEffects.withAlpha(c, 37) and 0x00FFFFFF)
        // 越界钳制
        assertEquals(255, SkinEffects.withAlpha(c, 999) ushr 24)
        assertEquals(0, SkinEffects.withAlpha(c, -5) ushr 24)
    }

    @Test
    fun keyAlphaHasReadabilityFloor() {
        assertEquals(30, SkinEffects.KEY_ALPHA_MIN)
        assertEquals(30, SkinEffects.effectiveKeyAlphaPct(0))
        assertEquals(30, SkinEffects.effectiveKeyAlphaPct(29))
        assertEquals(80, SkinEffects.effectiveKeyAlphaPct(80))
        assertEquals(100, SkinEffects.effectiveKeyAlphaPct(500))
        val key = SkinEffects.frostedKey(0xFFFFFFFF.toInt(), 0xFFEAE2D3.toInt(), 0, 0)
        assertEquals("按键透明度 0 也要守住可读下限", (30 * 255 + 50) / 100, key ushr 24)
    }

    @Test
    fun frostMilksKeyColorTowardBackground() {
        val keyBg = 0xFF2E2E33.toInt()
        val bg = 0xFF141416.toInt()
        val plain = SkinEffects.frostedKey(keyBg, bg, 100, 0)
        assertEquals(keyBg, plain)
        val frosted = SkinEffects.frostedKey(keyBg, bg, 100, 100)
        // 浓度 100 时向 bg 混 65%：RGB 应在原键色与 bg 之间、且不同于原色
        val expected = Design.blend(keyBg, bg, 0.65f)
        assertEquals(expected and 0x00FFFFFF, frosted and 0x00FFFFFF)
        assertEquals(255, frosted ushr 24)
    }

    @Test
    fun applyEffectsDefaultsAreIdentity() {
        val base = Skins.ALL[0]
        val eff = SkinEffects.apply(base, 100, 0)
        assertEquals(base.keyBg, eff.keyBg)
        assertEquals(base.funcKeyBg, eff.funcKeyBg)
    }

    @Test
    fun blurRadiusAndOverlayScaleWithFrost() {
        assertEquals(0f, SkinEffects.blurRadiusPx(0))
        assertEquals(15f, SkinEffects.blurRadiusPx(50))
        assertEquals(30f, SkinEffects.blurRadiusPx(100))
        assertEquals(30f, SkinEffects.blurRadiusPx(999))
        assertEquals(0, SkinEffects.bgFrostOverlayAlpha(0))
        assertEquals(255, SkinEffects.bgFrostOverlayAlpha(100))
    }

    // ---------- 背景裁剪（图片/视频共用口径） ----------

    @Test
    fun cropZoomAndCentersClamped() {
        // 方形媒体方框视图、zoom=2 时可见窗 = 媒体一半，中心 0 应被钳到 0.25（窗不出界）
        val n = BgCrop.normalize(
            BgCrop.Transform(zoom = 2f, centerX = 0f, centerY = 0f),
            mediaW = 1000, mediaH = 1000, viewW = 500f, viewH = 500f
        )
        assertEquals(2f, n.zoom)
        assertEquals(0.25f, n.centerX, 0.0001f)
        assertEquals(0.25f, n.centerY, 0.0001f)
        // zoom 越界钳 1..4
        assertEquals(1f, BgCrop.normalize(BgCrop.Transform(0.2f), 100, 100, 50f, 50f).zoom)
        assertEquals(4f, BgCrop.normalize(BgCrop.Transform(99f), 100, 100, 50f, 50f).zoom)
        // 中心越界钳 0..1（zoom=1 全窗时任意中心都收敛回 0.5）
        val full = BgCrop.normalize(
            BgCrop.Transform(1f, 5f, -3f), 1000, 1000, 500f, 500f
        )
        assertEquals(0.5f, full.centerX, 0.0001f)
        assertEquals(0.5f, full.centerY, 0.0001f)
    }

    @Test
    fun cropWindowCoverScaleAndSizing() {
        // 宽媒体 2000x1000 放进 500x500：cover 取大倍率 0.5，窗 1000x1000 居中
        val w = BgCrop.window(
            BgCrop.Transform(1f, 0.5f, 0.5f), 2000, 1000, 500f, 500f
        )
        assertEquals(0.5f, w.scale, 0.0001f)
        assertEquals(500f, w.left, 0.001f)
        assertEquals(0f, w.top, 0.001f)
        assertEquals(1000f, w.width, 0.001f)
        // zoom=2 窗减半、中心不变
        val w2 = BgCrop.window(
            BgCrop.Transform(2f, 0.5f, 0.5f), 2000, 1000, 500f, 500f
        )
        assertEquals(1f, w2.scale, 0.0001f)
        assertEquals(500f, w2.width, 0.001f)
        assertEquals(1000f, w2.centerX, 0.001f)
    }

    @Test
    fun cropPanMovesCenterOppositeDragAndClamps() {
        val base = BgCrop.Transform(2f, 0.5f, 0.5f)
        // 手指右移 100 视图像素：画面跟手右移，中心左移 100/scale/mediaW
        val moved = BgCrop.panBy(base, 1000, 1000, 500f, 500f, dxViewPx = 100f, dyViewPx = 0f)
        assertTrue(moved.centerX < 0.5f)
        assertEquals(0.5f, moved.centerY, 0.0001f)
        // 狂拖不穿界：中心仍钳在窗不出媒体的范围内（zoom=2 方形窗下限 0.25）
        val far = BgCrop.panBy(moved, 1000, 1000, 500f, 500f, dxViewPx = 99999f, dyViewPx = -99999f)
        assertEquals(0.25f, far.centerX, 0.0001f)
        assertEquals(0.75f, far.centerY, 0.0001f)
    }

    @Test
    fun cropHandlesInvalidSizes() {
        val t = BgCrop.normalize(
            BgCrop.Transform(1.5f, Float.NaN, Float.POSITIVE_INFINITY), 0, 0, 0f, 0f
        )
        assertTrue(t.zoom.isFinite() && t.centerX.isFinite() && t.centerY.isFinite())
        assertEquals(1.5f, t.zoom)
        assertEquals(0.5f, t.centerX)
        assertEquals(0.5f, t.centerY)
        val w = BgCrop.window(BgCrop.Transform(), 0, 0, 0f, 0f)
        assertEquals(1f, w.scale)
    }

    @Test
    fun cropFromSettingsCoerces() {
        val t = BgCrop.fromSettings(9f, -1f, 2f)
        assertEquals(4f, t.zoom)
        assertEquals(0f, t.centerX)
        assertEquals(1f, t.centerY)
        val d = BgCrop.fromSettings(Float.NaN, Float.NaN, Float.NaN)
        assertEquals(BgCrop.Transform(), d)
    }

    // ---------- 键盘皮肤与 App 皮肤分离 ----------

    @Test
    fun keyboardAndAppSkinKeysAreDisjoint() {
        assertTrue(SkinStorageKeys.keysAreDisjoint())
        // 键盘效果键都归键盘侧
        assertTrue("skin_bg_alpha" in SkinStorageKeys.KEYBOARD_KEYS)
        assertTrue("skin_bg_frost" in SkinStorageKeys.KEYBOARD_KEYS)
        assertTrue("skin_key_alpha" in SkinStorageKeys.KEYBOARD_KEYS)
        assertTrue("skin_key_frost" in SkinStorageKeys.KEYBOARD_KEYS)
        assertTrue("skin_bg_crop_zoom" in SkinStorageKeys.KEYBOARD_KEYS)
        assertTrue("custom_key_bg" in SkinStorageKeys.KEYBOARD_KEYS)
        // App 侧只有自己的键，不含任何键盘键
        assertFalse("custom_bg" in SkinStorageKeys.APP_KEYS)
        assertFalse("skin" in SkinStorageKeys.APP_KEYS)
        assertFalse("skin_bg_image" in SkinStorageKeys.APP_KEYS)
    }

    @Test
    fun migrationPreservesKeyboardSettingsAndDefaultsAppOnly() {
        val legacy = mapOf<String, Any>(
            "skin" to 3, "custom_bg" to 0xFF112233.toInt(),
            "custom_key_bg" to 0xFF445566.toInt(), "night" to true,
            "skin_bg_image" to "bg_image.jpg", "skin_bg_alpha" to 70,
            "skin_bg_crop_zoom" to 2f
        )
        val out = SkinStorageKeys.migrateLegacy(legacy, 0)
        // 键盘设置逐字保留（不丢失、不改值）
        legacy.forEach { (k, v) -> assertEquals("迁移丢键 $k", v, out[k]) }
        // App 键补默认，且不从键盘键抄任何值
        assertEquals(0, out[SkinStorageKeys.APP_PRESET_KEY])
        // 已有 App 键不覆盖（迁移幂等）
        val withApp = out + (SkinStorageKeys.APP_PRESET_KEY to 2)
        assertEquals(2, SkinStorageKeys.migrateLegacy(withApp, 0)[SkinStorageKeys.APP_PRESET_KEY])
        // 迁移结果键集合仍分离
        assertTrue(
            out.keys.intersect(SkinStorageKeys.APP_KEYS.toSet())
                .all { it == SkinStorageKeys.APP_PRESET_KEY }
        )
    }

    @Test
    fun appSkinDefaultIndependentOfKeyboardPreset() {
        // App 外观只由 App 侧序号决定：默认恒宣纸；键盘换预设/深色不影响该函数结果
        assertEquals(Skins.ALL[0], SkinStorageKeys.appSkin(SkinStorageKeys.APP_SKIN_DEFAULT_PRESET))
        assertEquals(Skins.ALL[0].bg, SkinStorageKeys.appSkin(0).bg)
        assertEquals(Skins.ALL[4], SkinStorageKeys.appSkin(99)) // 越界钳到最后一个，仅 App 键自身
    }

    // ---------- 主键盘键跟随皮肤色（keyColorFor 单一口径） ----------

    @Test
    fun mainKeyColorBlendsKeyAndFuncPreservingAlpha() {
        val base = Skins.ALL[0] // 宣纸：keyBg 纯白、funcKeyBg 浅驼
        val main = base.keyColorFor(func = false)
        val expected = Design.blendPreserveAlpha(base.keyBg, base.funcKeyBg, 0.5f)
        assertEquals(expected, main)
        assertEquals(255, main ushr 24)
        // 不再是纯白：与 keyBg 不同、介于 keyBg 与 funcKeyBg 之间（R 通道单调）
        assertFalse(main == base.keyBg)
        val rMain = (main shr 16) and 0xFF
        val rKey = (base.keyBg shr 16) and 0xFF
        val rFunc = (base.funcKeyBg shr 16) and 0xFF
        assertTrue(rMain in minOf(rKey, rFunc)..maxOf(rKey, rFunc))
        // 功能键口径不变
        assertEquals(base.funcKeyBg, base.keyColorFor(func = true))
    }

    @Test
    fun everyPresetMainKeyDiffersFromRawWhiteKeyBgOnlyBySkinTint() {
        // 每套预设：主键色 = keyBg/funcKeyBg 混合；至少不是与功能键完全无关的硬编码色
        Skins.ALL.forEach { sk ->
            assertEquals(
                Design.blendPreserveAlpha(sk.keyBg, sk.funcKeyBg, 0.5f),
                sk.keyColorFor(false)
            )
        }
    }

    @Test
    fun customKeyColorAndEffectsFlowIntoMainKeys() {
        val base = Skins.ALL[0]
        val custom = Skins.applyCustom(
            base, bg = 0, keyBg = 0xFF3C4A63.toInt(), keyText = 0, accent = 0
        )
        val main = custom.keyColorFor(false)
        assertEquals(
            Design.blendPreserveAlpha(custom.keyBg, custom.funcKeyBg, 0.5f), main
        )
        assertFalse(main == base.keyColorFor(false))
        // 透明度/毛玻璃套上后主键同步带 alpha 且仍是同源混合
        val eff = SkinEffects.apply(custom, keyAlphaPct = 50, keyFrostPct = 0)
        val effMain = eff.keyColorFor(false)
        assertEquals(128, effMain ushr 24)
        assertEquals(
            Design.blendPreserveAlpha(eff.keyBg, eff.funcKeyBg, 0.5f), effMain
        )
        assertEquals(eff.funcKeyBg, eff.keyColorFor(true))
    }
}
