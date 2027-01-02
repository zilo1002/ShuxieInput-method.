package com.zilo1002.shuxie.ime

/**
 * 输入结束后的收起判定（纯逻辑，可单元测试）：0.1.3.4 真机反馈——
 * 切换应用（回桌面/进最近任务/切到别的 App）时键盘不自动关闭。
 *
 * 机制：每次 [Session.onStart]（新输入框开始）递增会话号；
 * [Session.onFinish]（输入结束：切 App、失焦、换框都会走这里）记下当前会话号，
 * 服务层延时 [HIDE_DELAY_MS] 后问 [Session.shouldHide]：会话号没变过
 * （期间没有新输入框开始）才真的收键盘。同 App 内换输入框时新框的
 * onStart 在毫秒级内就到、会话号已变，判定为不收，不误关、也不碰组字尾巴
 * （收与不收都走既有 commitComposingRaw 路径，本对象只管收不收）。
 * 回到文本框时系统照常 onStartInput 重新显示，与本判定无关。
 * 0.1.3.8：服务层从 onFinishInputView/onFinishInput/onUnbindInput/
 * onWindowHidden 四个信号统一排队（同一凭据、重复排队只换任务不叠加）；
 * 重复 onFinish 返回同一凭据，延时内没有新 onStart 才收。
 */
object FinishHideDecider {
    const val HIDE_DELAY_MS: Long = 450L

    class Session {
        private var started: Int = 0

        /** 新输入开始：递增并返回新会话号。 */
        fun onStart(): Int {
            started += 1
            return started
        }

        /** 输入结束：记下当前会话号作为延时判定凭据。 */
        fun onFinish(): Int = started

        /** 延时到时判定：期间没有新的 [onStart] 才收键盘。 */
        fun shouldHide(finishToken: Int): Boolean =
            finishToken > 0 && finishToken == started
    }
}

/**
 * 旋屏方向变化判定（纯逻辑）：屏幕方向真的变了（竖<->横）才算一次切换。
 * 0 = Configuration.ORIENTATION_UNDEFINED（方向未定），不误判。
 *
 * 注意（0.1.3.8 纠正口径）：方向变化只触发布局适配（按新方向尺寸重建），
 * 绝不收键盘。0.1.3.7 曾按「切换屏幕时自动关闭输入法键盘」的字面把这条
 * 做成收键盘，真机反馈该句指的是切应用、且真正的故障是切应用时键盘
 * 反而没自动关——已撤销。切 App 自动关走 [FinishHideDecider]
 * （输入结束延时判定），旋屏走这里，两条路径分开。
 */
object ScreenSwitchDecider {
    fun orientationChanged(oldOrientation: Int, newOrientation: Int): Boolean =
        oldOrientation != 0 && newOrientation != 0 && oldOrientation != newOrientation
}
