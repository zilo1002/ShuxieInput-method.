package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.AdjustLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 键盘调节预览重建策略（0.1.2.1 实机反馈：调节掉帧、灵敏度不够）：
 * 拖动滑杆时只改抬高不重建键盘，改高度/字体才重建，
 * 避免每个进度事件整块重建预览键盘。
 */
class AdjustLogicTest {

    private fun snap(h: Float = 1.0f, f: Float = 1.0f, r: Int = 0) =
        AdjustLogic.Snapshot(h, f, r)

    @Test
    fun firstPreviewAlwaysRebuilds() {
        assertTrue(AdjustLogic.needsPreviewRebuild(null, snap()))
    }

    @Test
    fun raiseOnlyDoesNotRebuild() {
        assertFalse(AdjustLogic.needsPreviewRebuild(snap(r = 4), snap(r = 40)))
    }

    @Test
    fun heightChangeRebuilds() {
        assertTrue(AdjustLogic.needsPreviewRebuild(snap(h = 1.0f), snap(h = 1.01f)))
    }

    @Test
    fun fontChangeRebuilds() {
        assertTrue(AdjustLogic.needsPreviewRebuild(snap(f = 1.0f), snap(f = 0.99f)))
    }

    @Test
    fun unchangedDoesNotRebuild() {
        assertFalse(AdjustLogic.needsPreviewRebuild(snap(h = 1.2f, f = 1.1f, r = 8), snap(h = 1.2f, f = 1.1f, r = 8)))
    }

    @Test
    fun progressRoundTrips() {
        for (p in listOf(0, 1, 40, AdjustLogic.HEIGHT_STEPS)) {
            assertTrue(AdjustLogic.heightProgress(AdjustLogic.heightFromProgress(p)) == p)
        }
        for (p in listOf(0, 1, 30, AdjustLogic.FONT_STEPS)) {
            assertTrue(AdjustLogic.fontProgress(AdjustLogic.fontFromProgress(p)) == p)
        }
    }
}
