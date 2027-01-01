package com.zilo1002.shuxie.data

/** 输入语言。label 是键盘上显示的短标签。 */
enum class Lang(val code: String, val label: String) {
    ZH("zh", "中"), EN("en", "EN"), DE("de", "DE"), JA("ja", "日"), KO("ko", "한");

    companion object {
        fun fromCode(code: String?): Lang = entries.firstOrNull { it.code == code } ?: ZH
    }
}

enum class KeyboardMode { FULL, NINE, SHUANGPIN, STROKE, WUBI, HANDWRITING_HALF, HANDWRITING_FULL }

/**
 * 语言切换规则（纯逻辑，可单元测试）：
 * 点按中/英键只在中文和「上次用的外语」之间一键互切，不再五种轮换；
 * 长按面板里选了哪种外语，哪种就成为下次点按互切的对象。
 */
object LangSwitch {

    /** 上次外语必须是外语；存坏了（中文/空）时回退英文。 */
    fun sanitizeLastForeign(lastForeign: Lang?): Lang =
        if (lastForeign == null || lastForeign == Lang.ZH) Lang.EN else lastForeign

    /** 点按切换键去哪：中文 -> 上次外语；任何外语 -> 中文。 */
    fun toggleTarget(current: Lang, lastForeign: Lang?): Lang =
        if (current == Lang.ZH) sanitizeLastForeign(lastForeign) else Lang.ZH

    /** 选定一种语言后，「上次外语」记什么：选外语记它，选中文保持原外语。 */
    fun lastForeignAfterSelect(selected: Lang, previous: Lang?): Lang =
        if (selected == Lang.ZH) sanitizeLastForeign(previous) else selected

    /** 切换键标签：一眼看懂点一下去哪，如「中/EN」「DE/中」。 */
    fun toggleLabel(current: Lang, lastForeign: Lang?): String =
        if (current == Lang.ZH) "中/${sanitizeLastForeign(lastForeign).label}"
        else "${current.label}/中"

    /** 长按面板的语言选项顺序。 */
    val panelLanguages: List<Lang> = Lang.entries

    /** 长按面板的键盘类型选项顺序。 */
    val panelModes: List<KeyboardMode> = listOf(
        KeyboardMode.NINE, KeyboardMode.FULL, KeyboardMode.SHUANGPIN,
        KeyboardMode.STROKE, KeyboardMode.WUBI
    )
}

/** 键盘选择面板的一项。九种键盘均已接真实现；implemented 保留字段供以后新增键盘时"未实现先标注"的诚实占位。 */
enum class KeyboardChoice(val label: String, val implemented: Boolean) {
    PINYIN_NINE("拼音九键", true),
    PINYIN_FULL("拼音全键", true),
    ENGLISH_FULL("英文全键", true),
    MULTILINGUAL("多语言键盘", true),
    HANDWRITING_HALF("半屏手写", true),
    HANDWRITING_FULL("全屏手写", true),
    STROKE("笔画键盘", true),
    WUBI("五笔键盘", true),
    SHUANGPIN("双拼键盘", true)
}

/** 选定键盘后的状态。openLanguagePanel 表示打开多语言选择面板而非直接切换。 */
data class KeyboardSelection(
    val lang: Lang,
    val mode: KeyboardMode,
    val openLanguagePanel: Boolean = false
)

object KeyboardSelect {
    /**
     * 解析键盘选择。关键规则：切英文全键不覆盖中文键盘类型——
     * 九键中文切到英文、再切回中文，仍是九键（记住上次中文键盘类型）。
     * 未实现项返回 null，调用方提示「即将推出」（当前九种均已实现，此分支仅为防御）。
     */
    fun resolve(choice: KeyboardChoice, currentMode: KeyboardMode): KeyboardSelection? =
        when (choice) {
            KeyboardChoice.PINYIN_NINE -> KeyboardSelection(Lang.ZH, KeyboardMode.NINE)
            KeyboardChoice.PINYIN_FULL -> KeyboardSelection(Lang.ZH, KeyboardMode.FULL)
            KeyboardChoice.ENGLISH_FULL -> KeyboardSelection(Lang.EN, currentMode)
            KeyboardChoice.MULTILINGUAL ->
                KeyboardSelection(Lang.ZH, currentMode, openLanguagePanel = true)
            KeyboardChoice.SHUANGPIN -> KeyboardSelection(Lang.ZH, KeyboardMode.SHUANGPIN)
            KeyboardChoice.STROKE -> KeyboardSelection(Lang.ZH, KeyboardMode.STROKE)
            KeyboardChoice.WUBI -> KeyboardSelection(Lang.ZH, KeyboardMode.WUBI)
            KeyboardChoice.HANDWRITING_HALF ->
                KeyboardSelection(Lang.ZH, KeyboardMode.HANDWRITING_HALF)
            KeyboardChoice.HANDWRITING_FULL ->
                KeyboardSelection(Lang.ZH, KeyboardMode.HANDWRITING_FULL)
            else -> null
        }

    /** 面板中哪一项是当前键盘（高亮用）。 */
    fun currentChoice(lang: Lang, mode: KeyboardMode): KeyboardChoice = when {
        lang == Lang.ZH && mode == KeyboardMode.NINE -> KeyboardChoice.PINYIN_NINE
        lang == Lang.ZH && mode == KeyboardMode.SHUANGPIN -> KeyboardChoice.SHUANGPIN
        lang == Lang.ZH && mode == KeyboardMode.STROKE -> KeyboardChoice.STROKE
        lang == Lang.ZH && mode == KeyboardMode.WUBI -> KeyboardChoice.WUBI
        lang == Lang.ZH && mode == KeyboardMode.HANDWRITING_HALF ->
            KeyboardChoice.HANDWRITING_HALF
        lang == Lang.ZH && mode == KeyboardMode.HANDWRITING_FULL ->
            KeyboardChoice.HANDWRITING_FULL
        lang == Lang.ZH -> KeyboardChoice.PINYIN_FULL
        lang == Lang.EN -> KeyboardChoice.ENGLISH_FULL
        else -> KeyboardChoice.MULTILINGUAL
    }
}
