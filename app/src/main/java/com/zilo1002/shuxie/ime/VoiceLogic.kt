package com.zilo1002.shuxie.ime

/**
 * 语音输入纯逻辑（可单元测试）：语言标签、错误码文案与电平/重试判定。
 * 识别走安卓系统 SpeechRecognizer 服务：设备有端上识别才用端上（真离线），没有走系统在线，不硬塞离线优先；
 * 无服务/无权限/失败都如实提示；在线识别可能联网，README 隐私一节已说明。
 */
object VoiceLogic {

    fun languageTag(langName: String): String = when (langName) {
        "ZH" -> "zh-CN"
        "EN" -> "en-US"
        "DE" -> "de-DE"
        "JA" -> "ja-JP"
        "KO" -> "ko-KR"
        else -> "zh-CN"
    }

    /** 音量电平 0..5：系统 RMS 约 -2..10dB，线性映射，越界钳死。 */
    fun meterLevel(rmsDb: Float): Int =
        ((rmsDb + 2f) / 2.4f).toInt().coerceIn(0, 5)

    /** 电平条文字（真实音量驱动，不再按时长假动画）。 */
    fun meterText(level: Int): String {
        val filled = level.coerceIn(0, 5)
        return (0 until 5).joinToString("") { if (it < filled) "▇" else "▁" }
    }

    /** 网络类错误码（1 网络超时 / 2 网络 / 4 服务错误 / 11 服务器断开）。 */
    fun isNetworkError(code: Int): Boolean = code == 1 || code == 2 || code == 4 || code == 11

    /**
     * 端上识别失败后是否改用在线识别器再试一次：端上首试、非完成态即重试
     * （不限错误码）。旧口径只对网络类码重试，但端上识别没装该语言模型或
     * 不支持该语言时系统常回非网络类错误码（如 ERROR_CLIENT=5），旧写法
     * 直接收尾、面板一闪就关——真机反馈「语音依旧是假识别」的断点之一。
     * 在线再试的结果或失败都如实提示，不假装在听。
     */
    fun shouldRetryOnline(
        code: Int, alreadyRetried: Boolean, finishing: Boolean, usedOnDevice: Boolean
    ): Boolean = usedOnDevice && !alreadyRetried && !finishing

    /** 是否优先离线：只有设备真有端上识别时才优先离线，在线默认不硬塞离线优先。 */
    fun preferOffline(usedOnDevice: Boolean): Boolean = usedOnDevice

    /** SpeechRecognizer.ERROR_* 错误码 -> 用户能看懂的提示。 */
    fun errorMessage(code: Int): String = when (code) {
        1 -> "语音识别网络超时，请检查网络或稍后再试"
        2 -> "语音识别网络错误，请检查网络"
        3 -> "录音失败，请检查麦克风权限"
        4 -> "语音识别服务返回错误"
        5 -> "语音识别启动失败，请重试"
        6 -> "没听到声音，请靠近麦克风再试"
        7 -> "没识别出文字，请再说一遍"
        8 -> "语音识别忙，请稍后再试"
        9 -> "没有麦克风权限，点语音时请允许录音"
        10 -> "语音识别请求太频繁，请稍后再试"
        // 11=服务器断开连接 12=不支持该语言 13=语言检测失败（与系统常量一致）
        11 -> "语音识别服务连接断开，请检查网络或稍后再试"
        12 -> "设备不支持该语言的语音识别"
        13 -> "设备语音语言检测失败，请检查输入语言设置"
        else -> "语音识别失败（错误码 $code）"
    }
}
