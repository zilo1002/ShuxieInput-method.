package com.zilo1002.shuxie.ime

/**
 * 符号键盘（0.1.1.8 整版重做）。
 *
 * 分类页签：常用/中文/英文/数学/货币/特殊六类每类 40 个，另有括号/箭头/装饰/星座/棋牌/天气/单位小众类
 * （新增七类不含表情类字符与默认 emoji 彩色画法字符，见 0.1.3.3 回归），
 * 四乘四网格（4 列 x 4 行，每页 16 个大键，类内分页），类内无重复。
 * 常用标点在「常用」页一键可达；底行返回/空格/删除/回车完整。
 * 长按变体见 [LONG_PRESS]。
 */
object Symbols {

    const val COLUMNS = 4
    const val ROWS_PER_PAGE = 4
    const val PAGE_SIZE = COLUMNS * ROWS_PER_PAGE

    data class Category(val name: String, val symbols: String)

    val CATEGORIES: List<Category> = listOf(
        Category("常用", "，。？！、：；…—·“”‘’《》（）【】@#¥%&*+-=/\\_<>[]{}|~"),
        Category("中文", "，。？！、：；…—·“”‘’《》（）【】「」『』〈〉〖〗〔〕﹏﹋﹌﹍﹎﹐﹑﹒﹔﹕"),
        Category("英文", ",.?!:;'\"()[]{}<>@#%&*+-=/\\_|~`^$£¥€¢§©®°"),
        Category("数学", "+-×÷=≠<>≤≥±√∞π°∠⊥∥∮∑∏∫∂∇∈∉⊂⊃∪∩∅αβγθλμσφω"),
        Category("货币", "¥€£$¢₽₹₩₺₴₸₼₾₿¤＄￥￠￡￦₤₧₨₪₫₭₮₯₰₱₲₳元角分厘毫丝忽微"),
        Category("特殊", "©®™°℃℉§¶†‡•·…‰‱※☆★○●□■△▲◇◆♠♥♦♣☀☁☂☃♪♫✓✗→←"),
        Category("括号", "（）【】〔〕「」『』〈〉《》［］｛｝〖〗〘〙〚〛‹›«»“”‘’‚„′″〈〉⌈⌉⌊⌋"),
        Category("箭头", "←↑→↓↔↕↖↗↘↙↩↪↫↬↭↮↯↰↱↲↳↴↵↶↷↺↻⇐⇑⇒⇓⇔⇕⇖⇗⇘⇙⇚⇛⇜"),
        Category("装饰", "★☆✩✪✫✬✭✮✯✰✱✲✳✴✵✶✷✸✹✺✻✼✽✾✿❀❁❂❃❄❅❆❇❈❉❊❋♥♡"),
        Category("星座", "♈♉♊♋♌♍♎♏♐♑♒♓鼠牛虎兔龙蛇马羊猴鸡狗猪☉☽☿♀♁♂♃♄♅♆♇"),
        Category("棋牌", "♠♥♦♣⚀⚁⚂⚃⚄⚅♔♕♖♗♘♙♚♛♜♝♞♟中發白東南西北"),
        Category("天气", "☀☁☂☃☄❄⛈⛆⛇☈☉☊☌☍♨☘☢☣☤☥☦☧☨☩☪☫☬☭☮☯☰☱☲☳☴☵☶☷"),
        Category("单位", "℃℉°′″ΩΩÅ㎞㎝㎜㎢㎣㎥ℓ㎖㏑㏒㏔㏕㏖㏗㏘㏙㏚㏛㏜㏝㏞㏟㏠㏡㏢㏣㏤㏥㏦㏧㏨㏩㏪㏫㏬㏭"),
    )

    /** 兼容旧引用：常用类第一页四行（4x4）。 */
    val ROWS: List<String> = CATEGORIES[0].symbols.take(PAGE_SIZE).chunked(COLUMNS)

    /** 某分类的分页：每页 16 个（4 列 x 4 行），40 个分 3 页（16/16/8）。 */
    fun pages(category: Category): List<String> =
        // 空分类也兜底一页：调用方拿 lastIndex 做 coerceIn 时不能是 -1
        if (category.symbols.isEmpty()) listOf("") else category.symbols.chunked(PAGE_SIZE)

    fun pageCount(category: Category): Int = pages(category).size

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

    // 分类页签条口径（0.1.3.7 真机反馈「符号选择分类时不要往前排」「就是在哪里点的就在哪不用动光标」）：
    // 页签条不滚动、不把选中项移到最前，点中哪个分类就停在哪个位置，
    // 只切换下方分类内容；分类先后顺序以 CATEGORIES 定义为准不随点选变化。

    /** 底行权重：返回 / 空格 / 删除 / 回车，四等分与上方 4 列对齐。 */
    val BOTTOM_WEIGHTS: List<Float> = listOf(1f, 1f, 1f, 1f)
}
