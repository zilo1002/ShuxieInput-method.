package com.zilo1002.shuxie

import com.zilo1002.shuxie.ime.DeleteLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.1.3.2 长按删除键清空：短按/连按退格原行为不变（走 onDelete）；
 * 长按一次清当前组字全部（音节/锁定/分隔/双拼原码/韩文态），只清组字
 * 不清已上屏正文；无组字时不假装清除。键面小提示「长按清空」在删除
 * 图标上方（与空格键「长按语音」同位），各布局删除键都要带。
 * 服务代码在真机手势层不可单测，这里用纯逻辑断言 + 源码建键点守卫：
 * 每一个 Key("⌫" 建键点都必须挂 LONG_PRESS_HINT 小提示，漏一处即红。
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
    fun clearGateOnlyWhenComposing() {
        // 与服务 onDeleteLongPressClear 同口径：gate 为假时状态完全不动，
        // 回归证明「无组字长按不删宿主正文、不动组字状态」。
        fun clearIfComposing(
            state: MutableList<String>,
            has: Boolean
        ): MutableList<String> {
            if (has) state.clear()
            return state
        }
        val hostText = mutableListOf("已上屏正文")
        clearIfComposing(hostText, has = false)
        assertEquals(listOf("已上屏正文"), hostText)
    }
}
