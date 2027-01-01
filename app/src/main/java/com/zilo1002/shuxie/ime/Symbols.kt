package com.zilo1002.shuxie.ime

/**
 * 符号键盘（0.1.1.8 整版重做）。
 *
 * 分类页签：常用/中文/英文/数学/货币/特殊，每类严格 40 个
 * （10 列 x 4 行均匀网格，键帽内容整组居中不裁切），类内无重复。
 * 常用标点在「常用」页一键可达；底行返回/空格/删除/回车完整。
 * 长按变体见 [LONG_PRESS]。
 */
object Symbols {

    const val COLUMNS = 10
    const val ROWS_PER_CATEGORY = 4

    data class Category(val name: String, val symbols: String)

    val CATEGORIES: List<Category> = listOf(
        Category("常用", "，。？！、：；…—·“”‘’《》（）【】@#¥%&*+-=/\\_<>[]{}|~"),
        Category("中文", "，。？！、：；…—·“”‘’《》（）【】「」『』〈〉〖〗〔〕﹏﹋﹌﹍﹎﹐﹑﹒﹔﹕"),
        Category("英文", ",.?!:;'\"()[]{}<>@#%&*+-=/\\_|~`^$£¥€¢§©®°"),
        Category("数学", "+-×÷=≠<>≤≥±√∞π°∠⊥∥∮∑∏∫∂∇∈∉⊂⊃∪∩∅αβγθλμσφω"),
        Category("货币", "¥€£$¢₽₹₩₺₴₸₼₾₿¤＄￥￠￡￦₤₧₨₪₫₭₮₯₰₱₲₳元角分厘毫丝忽微"),
        Category("特殊", "©®™°℃℉§¶†‡•·…‰‱※☆★○●□■△▲◇◆♠♥♦♣☀☁☂☃♪♫✓✗→←")
    )

    /** 兼容旧引用：常用页四行。 */
    val ROWS: List<String> = CATEGORIES[0].symbols.chunked(COLUMNS)

    /** 符号面板全部符号：六类合并去重保序。 */
    val PANEL_ALL: List<Char> =
        CATEGORIES.joinToString("") { it.symbols }.toList().distinct()

    /** 长按变体：常用符号长按出同类变体。 */
    val LONG_PRESS: Map<Char, List<String>> = mapOf(
        '-' to listOf("—", "–", "_", "－"),
        '.' to listOf("…", "·", "。", "．"),
        ',' to listOf("，", "、", "﹐"),
        '?' to listOf("？", "‽"),
        '!' to listOf("！", "‼"),
        '¥' to listOf("￥", "€", "£", "$"),
        '(' to listOf("（", "[", "{", "【"),
        ')' to listOf("）", "]", "}", "】"),
        '<' to listOf("《", "〈", "≤"),
        '>' to listOf("》", "〉", "≥"),
        '/' to listOf("\\", "÷", "／"),
        '~' to listOf("～", "≈"),
        '@' to listOf("＠"),
        '#' to listOf("＃", "№"),
        '%' to listOf("％", "‰"),
        '*' to listOf("×", "＊", "★"),
        '+' to listOf("＋", "±"),
        '=' to listOf("＝", "≈", "≠"),
        ':' to listOf("：", "∶"),
        ';' to listOf("；", "﹔")
    )

    /** 底行权重：返回 / 空格 / 删除 / 回车，合计与上方 10 列对齐。 */
    val BOTTOM_WEIGHTS: List<Float> = listOf(2f, 4f, 2f, 2f)
}
