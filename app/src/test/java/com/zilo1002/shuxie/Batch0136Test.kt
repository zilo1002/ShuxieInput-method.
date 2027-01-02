package com.zilo1002.shuxie

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.1.3.6 批次回归：真机「刚打开就闪退了」。
 * 确定根因：MainActivity.buildUi() 末尾把底部书签容器重复 addView 两次，
 * 同一子 View 已有父容器时第二次挂载抛 IllegalStateException，
 * onCreate 首次建界面必崩。本类钉住：单次挂载、无连续重复 addView、
 * IME 打开路径不预创建语音识别器、图标路径无退化零长段。 */
class Batch0136Test {

    private fun mainSrc(rel: String): File =
        listOf(File("src/main/java/com/zilo1002/shuxie/$rel"),
            File("app/src/main/java/com/zilo1002/shuxie/$rel"),
            File("src/main/java/com/zilo1002/shuxie/ime/$rel"),
            File("app/src/main/java/com/zilo1002/shuxie/ime/$rel"))
            .first { it.exists() }

    private fun resFile(rel: String): File =
        listOf(File("src/main/res/$rel"), File("app/src/main/res/$rel"))
            .first { it.exists() }

    private fun occurrences(text: String, token: String): Int =
        text.split(token).size - 1

    @Test
    fun tabContainerAddedOnce() {
        val src = mainSrc("MainActivity.kt").readText()
        // 根因本体：0.1.3.5 里这行连写两次，第二次 addView 抛 IllegalStateException
        assertEquals(1, occurrences(src, "outer.addView(tabContainer)"))
        // onCreate 仍走 buildUi 首次建窗（入口不绕路）
        assertTrue(src.contains("buildUi()"))
    }

    @Test
    fun noConsecutiveDuplicateAddView() {
        // 同一父容器连续两次挂同一子 View 是必崩模式，两个大文件一起扫
        for (f in listOf(mainSrc("MainActivity.kt"), mainSrc("ShuxieImeService.kt"))) {
            val lines = f.readLines().map { it.trim() }
            for (i in 0 until lines.size - 1) {
                if (lines[i].isNotEmpty() && lines[i] == lines[i + 1] &&
                    lines[i].contains(".addView(")
                ) {
                    throw AssertionError("consecutive duplicate addView in ${f.name}:${i + 1}: ${lines[i]}")
                }
            }
        }
    }

    @Test
    fun imeStartupDoesNotPrecreateRecognizer() {
        val src = mainSrc("ShuxieImeService.kt").readText()
        // 语音识别器只在 createVoiceRecognizer 里创建（点语音时），
        // 不在 onCreate/onCreateInputView 打开必走路径上预创建
        assertEquals(1, occurrences(src, "private fun createVoiceRecognizer"))
        assertEquals(2, occurrences(src, "SpeechRecognizer.create"))
        val onCreateInputView = src.substringAfter("override fun onCreateInputView")
            .substringBefore("\n    override fun ", "")
        assertFalse(onCreateInputView.contains("createVoiceRecognizer"))
        assertFalse(onCreateInputView.contains("SpeechRecognizer.create"))
        // 游戏宿主判定失败回落非游戏，不抛错冒泡到打开路径
        val detect = src.substringAfter("private fun detectHostIsGame")
            .substringBefore("\n    override fun ", "")
        assertTrue(detect.contains("catch (e: Exception)"))
    }

    @Test
    fun launcherIconPathsHaveNoDegenerateSegments() {
        for (rel in listOf(
            "drawable/ic_launcher_foreground.xml",
            "drawable/ic_launcher_monochrome.xml"
        )) {
            val xml = resFile(rel).readText()
            // 0.1.3.5 空格 pill 带 v0/v-0 零长竖线段，改半圆弧写法后不得再出现
            assertFalse(rel, xml.contains("v0"))
            assertFalse(rel, xml.contains("v-0"))
            assertTrue(rel, xml.contains("a3.5,3.5 0,0 1,0,7"))
        }
    }
}
