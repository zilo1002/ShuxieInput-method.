package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.SkinBgStore
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 皮肤背景溢出回归（0.1.2.6 真机截图：背景撑满屏高、在键盘下方盖住宿主界面）。
 * 根因：普通 FrameLayout 里 MATCH_PARENT 的背景子视图按屏幕上限测量，
 * 图片固有高度把 IME 窗口撑到满屏。修复后背景尺寸只由键盘本体决定：
 * AT_MOST 时取本体尺寸（不取规格上限），这正是下面第一例断言的行为。
 */
class SkinBackgroundFrameTest {

    @Test
    fun atMostUsesContentSizeNotSpecSize() {
        // 本体高 900、上限 2400（屏幕高）：背景只能 900，不能是 2400
        assertEquals(900, SkinBgStore.bgMeasuredSize(900, 2400, exact = false, atMost = true))
    }

    @Test
    fun atMostClampsToSpecWhenContentLarger() {
        assertEquals(2400, SkinBgStore.bgMeasuredSize(3000, 2400, exact = false, atMost = true))
    }

    @Test
    fun exactlyUsesSpecSize() {
        assertEquals(2400, SkinBgStore.bgMeasuredSize(900, 2400, exact = true, atMost = false))
    }

    @Test
    fun unspecifiedUsesContentSize() {
        assertEquals(900, SkinBgStore.bgMeasuredSize(900, 0, exact = false, atMost = false))
    }
}
