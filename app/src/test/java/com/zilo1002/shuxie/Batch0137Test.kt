package com.zilo1002.shuxie

import com.zilo1002.shuxie.data.Settings
import com.zilo1002.shuxie.engine.AssociationLogic
import com.zilo1002.shuxie.engine.T9Filter
import com.zilo1002.shuxie.ime.ScreenSwitchDecider
import com.zilo1002.shuxie.ime.Symbols
import com.zilo1002.shuxie.ime.VoiceLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.1.3.7 批次回归（四条真机反馈，效果待真机复测）：
 * 1) 刚启动打字显示数字：词库异步加载窗口期（engine==null）九键组字绝不
 *    显示/上送原始数字串，加载完成立刻按缓冲重算并推给宿主；
 * 2) 点清空关联想：长按清空的组字重置同时清联想残留；联想开关启动读取
 *    与持久化值一致（默认关、同步读，不用默认开渲染首帧）；
 * 3) 语音假识别：未 Ready 不假报「在听」、端上任意失败切在线重试一次、
 *    重试换新会话代数防迟到回调串扰、看门狗在听时续期不误杀；
 * 4) 切换屏幕键盘自动关闭：切 App 走 FinishHideDecider 输入结束判定；
 *    旋屏方向变化走 ScreenSwitchDecider 收键盘。服务层不可单测的部分
 *    用纯逻辑判定 + 源码守卫（仓库既有口径）。
 */
class Batch0137Test {

    private fun svc(): String = File(
        "src/main/java/com/zilo1002/shuxie/ime/ShuxieImeService.kt"
    ).readText()

    // ---------- 1. 启动首打不显示数字 ----------

    @Test
    fun nineKeyDisplayBeforeReadyNeverDigits() {
        // 启动窗口期：没锁定段时显示为空（候选栏走「词库加载中…」提示），
        // 绝不是已按键的数字串
        assertEquals("", T9Filter.displayBeforeReady(emptyList()))
        // 有锁定段时只显示拼音字母段
        assertEquals("ce", T9Filter.displayBeforeReady(listOf("ce")))
        assertEquals("ce'shi", T9Filter.displayBeforeReady(listOf("ce", "shi")))
        // 任何情况下结果不含数字字符
        assertFalse(T9Filter.displayBeforeReady(listOf("ce", "shi")).any { it.isDigit() })
    }

    @Test
    fun startupDigitLeakPathGoneAndReloadPushesPinyin() {
        val src = svc()
        // 旧泄漏分支（剩余数字原样拼进组字文本）已移除
        assertFalse(src.contains("val rest = T9Filter.remainingDigits"))
        assertTrue(src.contains("T9Filter.displayBeforeReady(lockedSyllables)"))
        // 词库加载完成回调：组字非空时立刻 updateComposing 把正确拼音
        // 推给宿主（旧写法只 refreshCandidates，宿主组字区残留数字串
        // 要等下一次按键才变）
        val loadAt = src.indexOf("lexicon = lex")
        assertTrue(loadAt >= 0)
        val afterLoad = src.substring(loadAt, loadAt + 1600)
        assertTrue(afterLoad.contains("updateComposing()"))
    }

    // ---------- 2. 清空与联想 ----------

    @Test
    fun longPressClearAlsoDropsAssociation() {
        val src = svc()
        val at = src.indexOf("fun clearComposingState()")
        assertTrue(at >= 0)
        val body = src.substring(at, at + 700)
        assertTrue(body.contains("associationWords = emptyList()"))
    }

    @Test
    fun associationSwitchStartupStateMatchesPersisted() {
        // 默认关：Settings 数据类默认 false，持久化读取缺省 false（首帧不按开渲染）
        assertFalse(Settings().chineseAssoc)
        val store = File(
            "src/main/java/com/zilo1002/shuxie/data/Store.kt"
        ).readText()
        assertTrue(store.contains("getBoolean(\"chinese_assoc\", false)"))
        // 联想可见性仍由 AssociationLogic 单一门控：开关关绝不显示
        assertFalse(AssociationLogic.shouldShow(false, true, true, true, true))
        assertTrue(AssociationLogic.shouldShow(true, true, true, true, true))
    }

    // ---------- 3. 语音状态机 ----------

    @Test
    fun voiceRetryOnlineOnAnyOnDeviceError() {
        // 端上首试、非完成态：任意错误码都切在线重试一次
        assertTrue(VoiceLogic.shouldRetryOnline(5, false, false, true))
        assertTrue(VoiceLogic.shouldRetryOnline(7, false, false, true))
        assertTrue(VoiceLogic.shouldRetryOnline(12, false, false, true))
        assertTrue(VoiceLogic.shouldRetryOnline(2, false, false, true))
        // 已重试过 / 完成态 / 本来就走在线：不重试
        assertFalse(VoiceLogic.shouldRetryOnline(5, true, false, true))
        assertFalse(VoiceLogic.shouldRetryOnline(5, false, true, true))
        assertFalse(VoiceLogic.shouldRetryOnline(5, false, false, false))
    }

    @Test
    fun voiceStatusOnlyListeningAfterReadyAndRetryNewSession() {
        val src = svc()
        // 面板首帧不再假报在听
        assertTrue(src.contains("voiceStatus = \"准备中…等识别服务连上\""))
        // 真 Ready 才切换到在听文案并刷新面板控件
        val readyAt = src.indexOf("override fun onReadyForSpeech")
        assertTrue(readyAt >= 0)
        val readyBody = src.substring(readyAt, readyAt + 500)
        assertTrue(readyBody.contains("正在听…说完点「完成」"))
        assertTrue(readyBody.contains("updateVoiceViews()"))
        // startListening 不再立刻假置 voiceListening
        assertFalse(src.contains("recognizer.startListening(intent)\n            if (session == voiceSession) voiceListening = true"))
        // 端上失败重试换新会话代数，迟到回调凭旧代数丢弃
        val retryAt = src.indexOf("val retrySession = ++voiceSession")
        assertTrue(retryAt >= 0)
        val retryBody = src.substring(retryAt, retryAt + 600)
        assertTrue(retryBody.contains("attachVoiceListener(retrySession, fresh)"))
        // 看门狗：还在听时续期不等死掐
        val dogAt = src.indexOf("fun scheduleVoiceWatchdog")
        assertTrue(dogAt >= 0)
        val dogBody = src.substring(dogAt, dogAt + 900)
        assertTrue(dogBody.contains("if (voiceListening && !voiceFinishing)"))
    }

    // ---------- 4. 切换屏幕键盘自动关闭 ----------

    @Test
    fun screenSwitchDeciderOrientationChangeOnly() {
        // 方向常量：竖=1 横=2（Configuration.ORIENTATION_*）
        // 0.1.3.8 纠正口径：方向变只触发布局适配，绝不再叫 shouldHide 收键盘
        assertTrue(ScreenSwitchDecider.orientationChanged(1, 2))
        assertTrue(ScreenSwitchDecider.orientationChanged(2, 1))
        assertFalse(ScreenSwitchDecider.orientationChanged(1, 1))
        assertFalse(ScreenSwitchDecider.orientationChanged(2, 2))
        // 未定（0）不误判：首次记录方向、未知方向都当作没变
        assertFalse(ScreenSwitchDecider.orientationChanged(0, 1))
        assertFalse(ScreenSwitchDecider.orientationChanged(1, 0))
        assertFalse(ScreenSwitchDecider.orientationChanged(0, 0))
    }

    @Test
    fun screenSwitchWiredInServiceAndManifest() {
        val src = svc()
        assertTrue(src.contains("override fun onConfigurationChanged"))
        // 0.1.3.8：旋屏只做布局适配（orientationChanged -> rebuildAll），
        // 不走收键盘；收键盘只在 scheduleFinishHide 的输入结束路径里
        assertTrue(src.contains("ScreenSwitchDecider.orientationChanged(lastOrientation, o)"))
        assertFalse(src.contains("ScreenSwitchDecider.shouldHide"))
        // 切 App 路径仍在：输入结束延时判定收键盘（FinishHideDecider）
        assertTrue(src.contains("finishHideSession.shouldHide(token)"))
        // 清单声明接管配置变化，onConfigurationChanged 才能可靠到达
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:configChanges="))
        assertTrue(manifest.contains("orientation"))
    }

    // ---------- 5. 符号分类不往前排 ----------

    @Test
    fun symbolCategoryOrderFixedUnderSelections() {
        val expected = listOf(
            "常用", "中文", "英文", "数学", "货币", "特殊",
            "括号", "箭头", "装饰", "星座", "棋牌", "天气", "单位"
        )
        assertEquals(expected, Symbols.CATEGORIES.map { it.name })
        // 连续点选各分类（含 0.1.3.2 新增类）：顺序定义不随选择变化，
        // 当前分类内容按索引正确切换
        var current = 0
        for (idx in listOf(12, 3, 7, 0, 11, 5, 12, 1)) {
            current = idx
            assertEquals(expected, Symbols.CATEGORIES.map { it.name })
            assertEquals(expected[idx], Symbols.CATEGORIES[current].name)
            assertTrue(Symbols.CATEGORIES[current].symbols.isNotEmpty())
        }
        assertEquals("中文", Symbols.CATEGORIES[current].name)
    }

    @Test
    fun symbolTabTapDoesNotScrollOrMoveCursors() {
        // 页签条：建页签区没有任何 scrollTo（点分类不滚条、不顶位），
        // 旧的「滚到选中项左沿」写法（含最小滚动口径）都不在
        val src = svc()
        val tabsAt = src.indexOf("Symbols.CATEGORIES.forEachIndexed")
        assertTrue(tabsAt >= 0)
        val tabsRegion = src.substring(tabsAt, src.indexOf("area.addView(tabsScroll", tabsAt))
        assertFalse(tabsRegion.contains("scrollTo"))
        assertFalse(src.contains("tabScrollTargetPx"))
        // 点分类走就地刷新（0.1.3.8）：只切分类索引（+类内页归零），
        // 高亮与下方网格就地刷新，页签条本体不重建、不滚位
        assertTrue(src.contains(
            "setOnClickListener { feedback(); selectSymbolCategory(index) }"
        ))
        // 页签区不碰宿主：无上屏/组字更新调用（组字与文字光标不因点分类移动；
        // 真正点符号在下方网格走 onPunctuation 既有上屏规则，不在此区）
        assertFalse(tabsRegion.contains("commitText"))
        assertFalse(tabsRegion.contains("updateComposing"))
        assertFalse(tabsRegion.contains("setComposingText"))
    }

}
