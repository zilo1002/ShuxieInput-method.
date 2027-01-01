package com.zilo1002.shuxie.ime

/**
 * 语音输入纯逻辑（可单元测试）：语言标签与系统识别错误码文案。
 * 识别走安卓系统 SpeechRecognizer 服务，优先离线；
 * 是否真离线取决于设备上的识别服务，可能联网，README 隐私一节已说明。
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
