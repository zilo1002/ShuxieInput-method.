package com.zilo1002.shuxie.ime

/**
 * 删除键长按清空的纯逻辑（0.1.3.2 建、0.1.3.3 扩围）：短按/连按退格原行为不变（走 onDelete）；长按一次先清当前组字（音节/锁定段/分隔/
 * 双拼原码/韩文态一并清掉），普通模式再用正规输入法接口清输入框里
 * 光标周围已上屏的文字（顺序：选区 -> 光标前 -> 光标后）；快捷翻译
 * 细条模式例外：宿主里是译文预览，不碰宿主，只清组字与细条源文框。
 * 系统/编辑器对周围文本的返回长度有限制（见 [HOST_FETCH_CHARS]，
 * 取不到按 0），能清到多少清多少，不假装整框无条件全清，也不绕过
 * 输入法接口去动宿主数据。手写键盘长按由服务层先清笔迹、再走这里
 * 的口径清组字/输入框文字。键面小提示与各布局删除键共用这里的口径。
 */
object DeleteLogic {
    /** 删除键图标上方的小提示（与空格键「长按语音」同一小字位）。 */
    const val LONG_PRESS_HINT = "长按清空"

    /**
     * 长按清空向宿主索取光标周围文本的单侧上限（字）：编辑器可返回
     * 更少（按实测长度删），超过这个数的一次长按清不到，报告里如实写。
     */
    const val HOST_FETCH_CHARS = 1024

    /** 一次长按清空的执行计划（纯逻辑，服务层按此顺序执行）。 */
    data class LongPressPlan(
        val clearComposing: Boolean,
        val deleteSelected: Boolean,
        val hostBefore: Int,
        val hostAfter: Int,
        val clearTranslateSource: Boolean
    )

    fun longPressPlan(
        hasComposing: Boolean,
        beforeChars: Int,
        afterChars: Int,
        selectedChars: Int,
        translateMode: Boolean,
        translateSourceNonEmpty: Boolean
    ): LongPressPlan {
        if (translateMode) {
            return LongPressPlan(
                clearComposing = hasComposing,
                deleteSelected = false,
                hostBefore = 0,
                hostAfter = 0,
                clearTranslateSource = translateSourceNonEmpty
            )
        }
        return LongPressPlan(
            clearComposing = hasComposing,
            deleteSelected = selectedChars > 0,
            hostBefore = beforeChars.coerceIn(0, HOST_FETCH_CHARS),
            hostAfter = afterChars.coerceIn(0, HOST_FETCH_CHARS),
            clearTranslateSource = false
        )
    }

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
