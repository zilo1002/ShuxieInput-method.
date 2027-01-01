package com.zilo1002.shuxie.ime

import android.content.Context
import android.graphics.Typeface

/**
 * 内置无衬线字体（Noto Sans CJK SC 子集，SIL OFL 1.1，见 docs/fonts/）。
 *
 * 为什么必须内置：不少国产 ROM 的主题/手写字体会把系统 sans-serif
 * 映射成用户选的艺术字体，代码里 Typeface.create("sans-serif") 指定了
 * 也没用，实机键帽和候选仍是手写体（0.1.1.5 实机截图确认）。
 * 内置字体文件绕开系统字体映射，逻辑上必然是无衬线。
 *
 * 子集覆盖：拉丁/德文字符、假名、谚文字母、界面文字与词库常用词汉字
 * （词频 >= 10 的词所含字）；子集外的生僻字/谚文音节/emoji 由系统
 * 字体回退显示，不影响常用打字。
 * 字体源文件以 base64 文本存仓库（app/src/main/font/），构建时解码为
 * assets/shuxie-sans.otf（见 tools/build-manual.sh 与 build.gradle.kts）。
 */
object BundledFont {

    @Volatile
    private var cached: Typeface? = null
    @Volatile
    private var loadFailed = false

    @Volatile
    private var cachedBold: Typeface? = null

    /** 内置字体；加载失败时回退系统无衬线，绝不崩溃。 */
    fun get(context: Context): Typeface {
        cached?.let { return it }
        if (loadFailed) return Typeface.create(Design.FONT_FAMILY, Typeface.NORMAL)
        return try {
            val tf = Typeface.createFromAsset(context.assets, "shuxie-sans.otf")
            cached = tf
            tf
        } catch (e: Exception) {
            loadFailed = true
            Typeface.create(Design.FONT_FAMILY, Typeface.NORMAL)
        }
    }

    /** [medium] 用内置字体的合成粗体区分功能键/标题，普通文本常规字重。粗体只合成一次并缓存：打字时每次新建控件都要设字体，不缓存会在主线程反复合成。 */
    fun get(context: Context, medium: Boolean): Typeface {
        val base = get(context)
        if (!medium) return base
        cachedBold?.let { return it }
        val bold = Typeface.create(base, Typeface.BOLD)
        cachedBold = bold
        return bold
    }
}
