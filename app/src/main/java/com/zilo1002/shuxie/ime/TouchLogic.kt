package com.zilo1002.shuxie.ime

/**
 * 键盘触摸响应判定（纯逻辑）：真机反馈「键盘灵敏度不够」的修复口径——
 * 没有长按动作/长按变体/长按滑选/删除连打/空格移位行为的简单键，点按
 * 在 ACTION_DOWN 立即触发（不等抬手），抬手只消费不再触发；带上述行为
 * 的键仍等抬手或长按时限判定，短按与长按滑选行为不变。按下气泡改到
 * 下一消息再弹（token 守卫防抬手后迟到弹出），振动/音效仍在键动作
 * 开头同步发出。
 */
object TouchLogic {
    fun fireOnDown(
        hasLongAction: Boolean,
        hasLongPress: Boolean,
        hasSlidePick: Boolean,
        isDeleteRepeat: Boolean,
        isSpaceMove: Boolean
    ): Boolean =
        !hasLongAction && !hasLongPress && !hasSlidePick && !isDeleteRepeat && !isSpaceMove
}
