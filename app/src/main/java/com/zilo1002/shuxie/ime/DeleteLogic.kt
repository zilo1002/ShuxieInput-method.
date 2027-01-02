package com.zilo1002.shuxie.ime

/**
 * 删除键长按清空的纯逻辑（0.1.3.2）：短按/连按退格原行为不变；
 * 长按一次清空当前正在组字的全部内容（音节/锁定段/分隔一并清掉），
 * 只清组字不清已上屏的宿主正文；无组字时长按不假装清除，只做无操作。
 * 键面小提示与各键盘布局删除键的长按动作共用这里的口径。
 */
object DeleteLogic {
    /** 删除键图标上方的小提示（与空格键「长按语音」同一小字位）。 */
    const val LONG_PRESS_HINT = "长按清空"

    fun hasComposing(
        composingLength: Int,
        shuangpinRawLength: Int,
        lockedCount: Int,
        separatorCount: Int,
        hangulEmpty: Boolean
    ): Boolean =
        composingLength > 0 || shuangpinRawLength > 0 ||
            lockedCount > 0 || separatorCount > 0 || !hangulEmpty
}
