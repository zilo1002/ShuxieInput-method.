package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.AppLayout
import com.zilo1002.shuxie.ime.DropdownLogic
import com.zilo1002.shuxie.ime.KeyboardGeometry
import com.zilo1002.shuxie.ime.MiniKeyboardLogic
import com.zilo1002.shuxie.ime.VoiceLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.1.3.5 批次回归：语音真识别门槛、语音面板钉高、游戏模式门槛、
 * App 布局常量、新启动图标资源（真机效果待她复测）。 */
class Batch0135Test {

    @Test
    fun voiceMeterFromRealRms() {
        assertEquals(0, VoiceLogic.meterLevel(-2f))
        assertEquals(0, VoiceLogic.meterLevel(-99f))
        assertEquals(2, VoiceLogic.meterLevel(4f))
        assertEquals(5, VoiceLogic.meterLevel(10f))
        assertEquals(5, VoiceLogic.meterLevel(99f))
        assertEquals("▁▁▁▁▁", VoiceLogic.meterText(0))
        assertEquals("▇▇▇▁▁", VoiceLogic.meterText(3))
        assertEquals("▇▇▇▇▇", VoiceLogic.meterText(9))
    }

    @Test
    fun voiceOnlineRetryOnlyFromOnDevice() {
        assertTrue(VoiceLogic.isNetworkError(1))
        assertTrue(VoiceLogic.isNetworkError(2))
        assertTrue(VoiceLogic.isNetworkError(4))
        assertTrue(VoiceLogic.isNetworkError(11))
        assertFalse(VoiceLogic.isNetworkError(7))
        // 端上首试网络失败、非完成态才改在线重试一次；已重试/完成态/非端上都不重试
        assertTrue(VoiceLogic.shouldRetryOnline(2, false, false, true))
        assertFalse(VoiceLogic.shouldRetryOnline(2, true, false, true))
        assertFalse(VoiceLogic.shouldRetryOnline(2, false, true, true))
        assertFalse(VoiceLogic.shouldRetryOnline(2, false, false, false))
        // 0.1.3.7 放宽：端上首试任意错误码失败都切在线重试一次
        // （端上无语言模型时常回非网络码，旧口径直接收尾像假识别）
        assertTrue(VoiceLogic.shouldRetryOnline(7, false, false, true))
        assertTrue(VoiceLogic.shouldRetryOnline(5, false, false, true))
        assertTrue(VoiceLogic.shouldRetryOnline(12, false, false, true))
        // 优先离线只看设备真有端上识别，在线默认不硬塞
        assertTrue(VoiceLogic.preferOffline(true))
        assertFalse(VoiceLogic.preferOffline(false))
    }

    @Test
    fun voicePanelPinnedInsideKeyboard() {
        val nine = KeyboardGeometry.nineTotalDp(1.0f)
        // 竖屏：语音面板与符号/语言面板同口径，钉九键总高、不超出键盘范围
        assertEquals(
            nine,
            KeyboardGeometry.pinnedAreaHeightDp("VOICE", false, false, 1.0f)!!,
            0.001f
        )
        // 横屏：走同一高度预算钳高，不溢出
        val budget = KeyboardGeometry.landscapeAreaBudgetDp(360f)
        assertEquals(
            minOf(nine, budget),
            KeyboardGeometry.pinnedAreaHeightDp(
                "VOICE", false, false, 1.0f, landscape = true, screenHeightDp = 360f
            )!!,
            0.001f
        )
    }

    @Test
    fun gameModeGate() {
        assertFalse(MiniKeyboardLogic.gameActive(false, false))
        assertTrue(MiniKeyboardLogic.gameActive(true, false))
        assertTrue(MiniKeyboardLogic.gameActive(false, true))
        // 小键盘开着但不在游戏模式：绝不弹出（回落普通键盘）；展开挂起时也不弹
        assertFalse(MiniKeyboardLogic.useMini(true, false, false, true, true))
        assertTrue(MiniKeyboardLogic.useMini(true, true, false, true, true))
        assertFalse(MiniKeyboardLogic.useMini(true, true, true, true, true))
        // 面板小方块版（工具箱/表情/符号/语言）：门槛同上，不要求面板为空
        assertTrue(MiniKeyboardLogic.useMiniPanel(true, true, false, true))
        assertFalse(MiniKeyboardLogic.useMiniPanel(true, false, false, true))
        assertFalse(MiniKeyboardLogic.useMiniPanel(true, true, true, true))
        // 展开后可恢复小键盘（挂起中 + 门槛成立 + 九键页）
        assertTrue(MiniKeyboardLogic.canRestoreMini(true, true, true, true, true))
        assertFalse(MiniKeyboardLogic.canRestoreMini(true, true, false, true, true))
        assertFalse(MiniKeyboardLogic.canRestoreMini(true, false, true, true, true))
        // 开/关提示文案（照参考视频口径）
        assertTrue(MiniKeyboardLogic.miniToast(true, true).contains("仅在游戏模式下生效"))
        assertTrue(MiniKeyboardLogic.miniToast(true, false).contains("游戏模式"))
        assertEquals("游戏小键盘已关闭", MiniKeyboardLogic.miniToast(false, true))
        // 开小键盘且不在游戏模式时给提示文案，其余不打扰
        assertTrue(MiniKeyboardLogic.miniToggleHint(true, false)!!.contains("游戏模式"))
        assertEquals(null, MiniKeyboardLogic.miniToggleHint(true, true))
        assertEquals(null, MiniKeyboardLogic.miniToggleHint(false, false))
        // 工具箱有「游戏模式」开关（手动门槛），共 15 项
        assertTrue("游戏模式" in DropdownLogic.TOOLBOX_LABELS)
        assertEquals(15, DropdownLogic.TOOLBOX_LABELS.size)
    }

    @Test
    fun appLayoutConstants() {
        assertEquals(360f, AppLayout.contentWidthDp(360f), 0.001f)
        assertEquals(640f, AppLayout.contentWidthDp(800f), 0.001f)
        assertTrue(AppLayout.SECTION_GAP_DP > AppLayout.ROW_GAP_DP)
        assertTrue(AppLayout.isCurrentIme(
            "com.zilo1002.shuxie/com.zilo1002.shuxie.ime.ShuxieImeService",
            "com.zilo1002.shuxie"
        ))
        assertFalse(AppLayout.isCurrentIme(
            "com.other.ime/.ImeService", "com.zilo1002.shuxie"
        ))
        assertFalse(AppLayout.isCurrentIme(null, "com.zilo1002.shuxie"))
        assertFalse(AppLayout.isCurrentIme("", "com.zilo1002.shuxie"))
        assertTrue(AppLayout.imeStatusText(true).contains("当前输入法"))
        assertTrue(AppLayout.imeStatusText(false).contains("还不是"))
    }

    @Test
    fun launcherIconResources() {
        val res = listOf(File("src/main/res"), File("app/src/main/res"))
            .first { File(it, "drawable/ic_launcher_foreground.xml").exists() }
        val adaptive = File(res, "mipmap-anydpi/ic_launcher.xml").readText()
        assertTrue(adaptive.contains("adaptive-icon"))
        assertTrue(adaptive.contains("@drawable/ic_launcher_background"))
        assertTrue(adaptive.contains("@drawable/ic_launcher_foreground"))
        assertTrue(adaptive.contains("@drawable/ic_launcher_monochrome"))
        val fg = File(res, "drawable/ic_launcher_foreground.xml").readText()
        assertTrue(fg.contains("#FAF7F2"))
        val bg = File(res, "drawable/ic_launcher_background.xml").readText()
        assertTrue(bg.contains("#2E5E4E"))
        assertTrue(File(res, "drawable/ic_launcher_monochrome.xml").exists())
        val manifest = File(res.parentFile, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:roundIcon"))
    }
}
