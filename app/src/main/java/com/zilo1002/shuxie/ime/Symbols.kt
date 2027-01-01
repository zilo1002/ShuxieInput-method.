package com.zilo1002.shuxie.ime

/**
* 符号键盘布局（0.1.1.5 重做）。
*
* 旧版每行数量不一（11/10/15/14）、键帽窄高像药丸、符号重复
* （…、~、<>、¥ 各出现两次）、排列无逻辑。
* 新版统一 10 列网格（与全键键盘几何一致），去重、按类排列：
* 中文标点 / 括号引号（成对相邻）/ 常用符号 / 英文与数学符号。
*/
object Symbols {

const val COLUMNS = 10

/** 符号键盘四行，每行严格 [COLUMNS] 个，无重复。 */
val ROWS: List<String> = listOf(
"，。？！、：；…—·", // 中文标点
"“”‘’《》（）【】", // 引号括号，成对相邻
"@#¥%&*+-=/", // 常用符号
"\\_<>[]{}|~" // 英文/数学符号
)

/** 符号面板（工具栏入口）补充符号，与键盘符号合并不重复。 */
val PANEL_EXTRA: String = "「」『』〈〉～§©®™°℃℉×÷±≤≥€£$¢^`"

/** 面板全部符号：键盘四行 + 补充，去重保序。 */
val PANEL_ALL: List<Char> =
(ROWS.joinToString("") + PANEL_EXTRA).toList().distinct()

/** 底行权重：返回 / 空格 / 删除 / 回车，合计与上方 10 列对齐。 */
val BOTTOM_WEIGHTS: List<Float> = listOf(2f, 4f, 2f, 2f)
}
