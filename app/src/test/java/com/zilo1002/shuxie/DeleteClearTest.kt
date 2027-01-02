package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.DeleteLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 长按删除键清空（0.1.3.2 建、0.1.3.3 扩围）：短按/连按退格原行为不变
 * （走 onDelete）；长按一次先清组字，再清输入框里选区与光标前后已上屏
 * 文字；无组字但输入框有字时仍清输入框，都为空则无操作不报错。快捷翻译
 * 细条里不碰宿主译文预览。键面小提示「长按清空」在删除图标上方（与空格
 * 键「长按语音」同位），各布局删除键都要带。服务代码在真机手势层不可
 * 单测，这里用纯逻辑计划断言 + 源码守卫：每个删除键建键点必须挂提示、
 * 长按走清空动作不走重复退格、宿主机接口空返回防御在位、手写清笔迹
 * 在清组字之前、迟到气泡/滑选回调有已分离守卫、展开图标翻转有兜底。
 */
class DeleteClearTest {

    @Test
    fun longPressHintText() {
        assertEquals("长按清空", DeleteLogic.LONG_PRESS_HINT)
    }

    @Test
    fun hasComposingTruthTable() {
        // 无组字：长按什么都不清（不假装、更不碰宿主正文）
        assertFalse(
            DeleteLogic.hasComposing(0, 0, 0, 0, hangulEmpty = true)
        )
        // 任一组成存在：长按清空（组字/双拼原码/锁定段/分隔/韩文拼字中）
        assertTrue(DeleteLogic.hasComposing(5, 0, 0, 0, hangulEmpty = true))
        assertTrue(DeleteLogic.hasComposing(0, 3, 0, 0, hangulEmpty = true))
        assertTrue(DeleteLogic.hasComposing(0, 0, 2, 0, hangulEmpty = true))
        assertTrue(DeleteLogic.hasComposing(0, 0, 0, 1, hangulEmpty = true))
        assertTrue(DeleteLogic.hasComposing(0, 0, 0, 0, hangulEmpty = false))
        assertTrue(DeleteLogic.hasComposing(9, 4, 1, 2, hangulEmpty = false))
    }

    @Test
    fun everyDeleteKeyHasLongPressHintAndClearAction() {
        val src = File(
            "src/main/java/com/zilo1002/shuxie/ime/ShuxieImeService.kt"
        ).readText()
        fun countLiteral(needle: String): Int =
            src.split(needle).size - 1
        val deleteKeys = countLiteral("Key(\"⌫\"")
        val hints = countLiteral("DeleteLogic.LONG_PRESS_HINT")
        // 九键/全键系（含双拼/五笔/外文全键同建键路径）/笔画/数字页/符号页/手写
        assertTrue("删除键建键点应至少 6 处，实测 $deleteKeys", deleteKeys >= 6)
        assertEquals(
            "每个删除键都必须带「长按清空」小提示（删建键点 $deleteKeys，提示 $hints）",
            deleteKeys, hints
        )
        // 长按走清空动作，且旧的「按住连删」已移除（长按不再逐字退格）
        assertTrue(src.contains("onDeleteLongPressClear()"))
        assertFalse("长按不再触发重复退格", src.contains("startDeleteRepeat"))
    }

    @Test
    fun longPressPlanClearsComposingThenHost() {
        // 有组字 + 输入框有选区与前后文字：组字、选区、前后字全清
        val plan = DeleteLogic.longPressPlan(
            hasComposing = true, beforeChars = 10, afterChars = 5,
            selectedChars = 3, translateMode = false, translateSourceNonEmpty = false
        )
        assertTrue(plan.clearComposing)
        assertTrue(plan.deleteSelected)
        assertEquals(10, plan.hostBefore)
        assertEquals(5, plan.hostAfter)
        assertFalse(plan.clearTranslateSource)
        // 无组字但输入框有字：仍清输入框（不因无组字假装什么都不做）
        val hostOnly = DeleteLogic.longPressPlan(
            hasComposing = false, beforeChars = 7, afterChars = 2,
            selectedChars = 0, translateMode = false, translateSourceNonEmpty = false
        )
        assertFalse(hostOnly.clearComposing)
        assertEquals(7, hostOnly.hostBefore)
        assertEquals(2, hostOnly.hostAfter)
        // 输入框为空（宿主取不到文字按 0）：计划全空、执行层不删不报错
        val empty = DeleteLogic.longPressPlan(
            hasComposing = false, beforeChars = 0, afterChars = 0,
            selectedChars = 0, translateMode = false, translateSourceNonEmpty = false
        )
        assertEquals(0, empty.hostBefore)
        assertEquals(0, empty.hostAfter)
        assertFalse(empty.deleteSelected)
        // 超出索取上限按上限截断、负数按 0（宿主返回异常长度防御）
        val clamped = DeleteLogic.longPressPlan(
            hasComposing = false, beforeChars = 5000, afterChars = -3,
            selectedChars = 0, translateMode = false, translateSourceNonEmpty = false
        )
        assertEquals(DeleteLogic.HOST_FETCH_CHARS, clamped.hostBefore)
        assertEquals(0, clamped.hostAfter)
    }

    @Test
    fun longPressPlanTranslateModeSkipsHost() {
        // 快捷翻译细条：宿主里是译文预览绝不碰，只清组字与源文框
        val plan = DeleteLogic.longPressPlan(
            hasComposing = true, beforeChars = 99, afterChars = 99,
            selectedChars = 5, translateMode = true, translateSourceNonEmpty = true
        )
        assertTrue(plan.clearComposing)
        assertTrue(plan.clearTranslateSource)
        assertEquals(0, plan.hostBefore)
        assertEquals(0, plan.hostAfter)
        assertFalse(plan.deleteSelected)
        // 源文框为空：不假装清源文
        val noSource = DeleteLogic.longPressPlan(
            hasComposing = false, beforeChars = 0, afterChars = 0,
            selectedChars = 0, translateMode = true, translateSourceNonEmpty = false
        )
        assertFalse(noSource.clearComposing)
        assertFalse(noSource.clearTranslateSource)
    }

    @Test
    fun hostClearAndCrashGuardsWired() {
        val src = File(
            "src/main/java/com/zilo1002/shuxie/ime/ShuxieImeService.kt"
        ).readText()
        // 长按清空扩围走正规接口：取选区/光标前后 -> 删选区 -> deleteSurroundingText
        assertTrue(src.contains("getSelectedText(0)"))
        assertTrue(src.contains("getTextBeforeCursor(DeleteLogic.HOST_FETCH_CHARS, 0)"))
        assertTrue(src.contains("getTextAfterCursor(DeleteLogic.HOST_FETCH_CHARS, 0)"))
        assertTrue(src.contains("deleteSurroundingText(plan.hostBefore, plan.hostAfter)"))
        // 空返回/宿主拒绝防御：每次索取都有 try 且 null 按 0
        assertTrue(src.contains("conn.getTextBeforeCursor(DeleteLogic.HOST_FETCH_CHARS, 0)?.length ?: 0"))
        // 短按退格路径不变：onDelete 仍在且长按清空不调用它逐字退格
        assertTrue(src.contains("private fun onDelete()"))
        // 手写顺序：先清笔迹再清组字/输入框（注释锚点之后先出现清笔迹、再出现长按清空调用）
        val anchor = src.indexOf("先清笔迹，再清组字与输入框文字")
        assertTrue("手写长按顺序注释应在位", anchor > 0)
        val clearPad = src.indexOf("clearHandwritingPad()", anchor)
        val clearAll = src.indexOf("onDeleteLongPressClear()", anchor)
        assertTrue("手写长按应先清笔迹", clearPad in 1 until clearAll)
        // 迟到气泡/滑选回调守卫：已分离的键视图不再触发气泡与滑选条
        assertTrue(src.contains("bubbleToken == tok && view.isAttachedToWindow"))
        assertTrue(src.contains("if (!anchor.isAttachedToWindow) return"))
        assertTrue(src.contains("if (!view.isAttachedToWindow) return@Runnable"))
        // 键盘隐藏/失焦时撤气泡（子串检查：onWindowHidden 段内含 dismissKeyBubble）
        val hiddenStart = src.indexOf("override fun onWindowHidden()")
        val hiddenEnd = src.indexOf("super.onWindowHidden()", hiddenStart)
        assertTrue(src.substring(hiddenStart, hiddenEnd).contains("dismissKeyBubble()"))
        // 展开图标就地翻转失败回落全量重建（refreshExpandIconOnly 的 try 兜底）
        val expandStart = src.indexOf("private fun refreshExpandIconOnly()")
        val expandEnd = src.indexOf("private fun closeKeyboardButton()", expandStart)
        assertTrue(src.substring(expandStart, expandEnd).contains("catch (_: Exception)"))
    }
}
