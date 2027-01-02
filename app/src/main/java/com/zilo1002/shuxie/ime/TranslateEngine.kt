package com.zilo1002.shuxie.ime

import com.google.mlkit.common.MlKitException
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.zilo1002.shuxie.data.Lang

/**
 * 快捷翻译引擎：ML Kit 端上翻译（com.google.mlkit:translate）。
 *
 * 选型依据（0.1.2.9 实测）：本构建环境能从 Google Maven 拉到并构建该依赖。
 * 运行时行为：文字在本机翻译，不发往第三方服务器、不需要任何 API 密钥；
 * 但每个语言对的模型首次使用时需联网下载一次（downloadModelIfNeeded），
 * 下载完成之后离线可用。模型下载失败、无 Google Play 服务、该语言对没有
 * 端上模型时，回调明确报错给界面提示，绝不假装成功、不编造译文。
 * 同一时刻只保留一个 Translator，新任务/取消时先关旧的。
 */
object TranslateEngine {

    private var current: Translator? = null

    /** 取消进行中的翻译并释放 Translator（面板关闭/切出时调用）。迟到的回调由
     *  调用方用会话代数丢弃；这里关掉底层对象后旧任务的回调可能仍触发，
     *  调用方凭代数不再采信。 */
    @Synchronized
    fun cancel() {
        val t = current
        current = null
        try {
            t?.close()
        } catch (_: Exception) {
        }
    }

    fun translate(
        source: Lang,
        target: Lang,
        text: String,
        onProgress: (String) -> Unit,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val translator = try {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(code(source))
                .setTargetLanguage(code(target))
                .build()
            Translation.getClient(options)
        } catch (e: Exception) {
            onError("翻译初始化失败：${failDetail(e)}")
            return
        }
        synchronized(this) {
            val old = current
            current = translator
            try {
                old?.close()
            } catch (_: Exception) {
            }
        }
        onProgress("首次使用这个语言对时需要联网下载语言模型，下载中…")
        try {
            translator.downloadModelIfNeeded()
                .addOnSuccessListener {
                    onProgress("语言模型已就绪，翻译中…")
                    translator.translate(text)
                        .addOnSuccessListener { result ->
                            closeQuiet(translator)
                            onSuccess(result)
                        }
                        .addOnFailureListener { e ->
                            closeQuiet(translator)
                            onError("翻译失败：${failDetail(e)}")
                        }
                }
                .addOnFailureListener { e ->
                    closeQuiet(translator)
                    onError("语言模型下载失败：${failDetail(e)}")
                }
        } catch (e: Exception) {
            closeQuiet(translator)
            onError("翻译失败：${failDetail(e)}")
        }
    }

    private fun code(lang: Lang): String = when (lang) {
        Lang.ZH -> TranslateLanguage.CHINESE
        Lang.EN -> TranslateLanguage.ENGLISH
        Lang.DE -> TranslateLanguage.GERMAN
        Lang.JA -> TranslateLanguage.JAPANESE
        Lang.KO -> TranslateLanguage.KOREAN
    }

    private fun closeQuiet(translator: Translator) {
        synchronized(this) {
            if (current === translator) current = null
        }
        try {
            translator.close()
        } catch (_: Exception) {
        }
    }

    private fun failDetail(e: Exception): String {
        val code = (e as? MlKitException)?.errorCode
        val msg = e.message?.takeIf { it.isNotBlank() }
            ?: e.javaClass.simpleName
        return if (code != null) "$msg（错误码 $code）" else msg
    }
}
