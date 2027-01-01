package com.zilo1002.shuxie.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.widget.PopupWindow
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.zilo1002.shuxie.MainActivity
import com.zilo1002.shuxie.data.EmojiData
import com.zilo1002.shuxie.data.KeyboardChoice
import com.zilo1002.shuxie.data.KeyboardMode
import com.zilo1002.shuxie.data.KeyboardSelect
import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.data.LangSwitch
import com.zilo1002.shuxie.data.Settings
import com.zilo1002.shuxie.data.Store
import com.zilo1002.shuxie.engine.Candidate
import com.zilo1002.shuxie.engine.ComposingEdit
import com.zilo1002.shuxie.engine.ComposingCommit
import com.zilo1002.shuxie.engine.Hangul
import com.zilo1002.shuxie.engine.Kana
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.S2T
import com.zilo1002.shuxie.engine.SeparatorInput
import com.zilo1002.shuxie.engine.T9Filter
import com.zilo1002.shuxie.engine.T9Input
import com.zilo1002.shuxie.engine.WordSuggester
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * 舒写输入法服务。
 * 核心输入离线、本地；敏感输入框不学习；无痕模式不学习不记剪贴板。
 */
class ShuxieImeService : InputMethodService() {

    private lateinit var store: Store
    private lateinit var settings: Settings

    @Volatile private var lexicon: Lexicon? = null
    @Volatile private var engine: PinyinEngine? = null
    @Volatile private var enWords: WordSuggester? = null
    @Volatile private var deWords: WordSuggester? = null
    @Volatile private var s2t: S2T? = null

    private var root: LinearLayout? = null
    private var contentColumn: LinearLayout? = null
    private var toolbarRow: LinearLayout? = null
    private var candidateRow: LinearLayout? = null
    private var composingLabel: TextView? = null
    private var keyboardArea: LinearLayout? = null

    // 组字状态
    private var composing = ""            // 拼音/罗马字/英文词/九键数字
    private var hangulState = Hangul.State()
    private var candidates: List<Candidate> = emptyList()
    private var shiftOn = false
    private var capsLock = false
    private var symbolsPage = false
    private var numericMode = false
    private var numericPage = false
    private var sensitiveField = false
    private var noSuggestions = false
    private var currentPackage: String? = null
    private var panel: Panel = Panel.NONE
    private var emojiCategory: String = "笑脸"
    private var clipCategory: String = "全部"
    // 组字拼音点选编辑：选中的音节段与「首字替换」标记
    private var editSegment: ComposingEdit.Segment? = null
    private var editFresh: Boolean = false
    // 语音识别状态
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceListening: Boolean = false
    private var voicePartial: String = ""
    private var voiceStatus: String = ""
    private var voiceStartedAt: Long = 0L

    // 九键音节筛选锁定与分词隔断（组字状态的一部分，清空组字时一并清）
    private var lockedSyllables: List<String> = emptyList()
    private var nineSeparators: Set<Int> = emptySet()

    // 组字时需要局部刷新的键（左列音节筛选、1/分词键、全键分词键），
    // 避免每按一键重建整个键盘（卡顿来源）
    private var nineLeftColumn: LinearLayout? = null
    private var nineOneKey: TextView? = null
    private var fullShiftKey: TextView? = null
    private var bubblePopup: PopupWindow? = null

    private enum class Panel {
        NONE, TOOLBOX, PHRASES, EMOJI, SYMBOLS, CANDIDATES, ADJUST, VOICE,
        TOOLBAR_CUSTOM, MORE, LANG, KEYBOARDS
    }

    private val handler = Handler(Looper.getMainLooper())
    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!::settings.isInitialized || settings.incognito || sensitiveField) {
            return@OnPrimaryClipChangedListener
        }
        val text = clipboardManager?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrBlank()) store.addClipboard(text)
    }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        settings = store.loadSettings()
        clipboardManager = getSystemService(ClipboardManager::class.java)
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
        thread(name = "shuxie-load") {
            try {
                val lex = Lexicon.load(
                    assets.open("lexicon.tsv"),
                    assets.open("boost.tsv"),
                    assets.open("syllables.txt").bufferedReader().readText(),
                    assets.open("cedict.tsv")
                )
                lexicon = lex
                engine = PinyinEngine(lex, store)
                enWords = WordSuggester.load(assets.open("words-en.tsv"))
                deWords = WordSuggester.load(assets.open("words-de.tsv"))
                s2t = S2T.load(assets.open("s2t.txt").bufferedReader().readText())
                handler.post { refreshCandidates(); rebuildKeyboard() }
            } catch (e: Exception) {
                handler.post {
                    Toast.makeText(this, "舒写词库加载失败：${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        settings = store.loadSettings()
        currentPackage = info?.packageName
        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val klass = inputType and InputType.TYPE_MASK_CLASS
        sensitiveField = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        noSuggestions = (inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0 ||
            sensitiveField
        numericMode = klass == InputType.TYPE_CLASS_NUMBER ||
            klass == InputType.TYPE_CLASS_PHONE ||
            klass == InputType.TYPE_CLASS_DATETIME
        if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        ) {
            settings.lang = Lang.EN
            settings.lastForeignLang = Lang.EN
        } else if (settings.rememberLangPerApp && !numericMode) {
            store.langForApp(currentPackage)?.let {
                settings.lang = it
                settings.lastForeignLang =
                    LangSwitch.lastForeignAfterSelect(it, settings.lastForeignLang)
            }
        }
        clearComposing(commit = false)
        panel = Panel.NONE
        symbolsPage = false
        numericPage = false
    }

    override fun onFinishInput() {
        // 失焦：未上屏草稿提交，避免丢字
        commitComposingRaw()
        super.onFinishInput()
    }

    override fun onWindowHidden() {
        commitComposingRaw()
        super.onWindowHidden()
    }

    // ---------------- 视图构建 ----------------

    private fun skin(): Skin = Skins.get(settings.skin, settings.nightMode)
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreateInputView(): View {
        settings = store.loadSettings()
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(skin().bg)
            // 全面屏手势防冲突：底部留安全边距
            setPadding(0, dp(4f), 0, dp(6f) + settings.raiseDp.let { dp(it.toFloat()) })
        }
        val leftSpacer = View(this)
        val rightSpacer = View(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        outer.addView(leftSpacer, LinearLayout.LayoutParams(0, 1))
        outer.addView(
            column,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        outer.addView(rightSpacer, LinearLayout.LayoutParams(0, 1))
        applyOneHand(outer, leftSpacer, rightSpacer)

        toolbarRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        column.addView(toolbarRow, matchWrap())

        composingLabel = TextView(this).apply {
            textSize = 14f * settings.fontScale
            setTextColor(skin().accent)
            setPadding(dp(12f), dp(2f), dp(12f), 0)
            visibility = View.GONE
            contentDescription = "组字区"
        }
        column.addView(composingLabel, matchWrap())

        candidateRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        column.addView(candidateRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(44f)
        ))

        keyboardArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(keyboardArea, matchWrap())

        root = outer
        contentColumn = column
        rebuildToolbar()
        rebuildCandidates()
        rebuildKeyboard()
        return outer
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun applyOneHand(outer: LinearLayout, left: View, right: View) {
        val w = resources.displayMetrics.widthPixels
        val spacerW = (w * 0.16f).toInt()
        (left.layoutParams as LinearLayout.LayoutParams).width =
            if (settings.oneHand == 2) spacerW else 0
        (right.layoutParams as LinearLayout.LayoutParams).width =
            if (settings.oneHand == 1) spacerW else 0
        outer.requestLayout()
    }

    private fun rebuildAll() {
        val view = root ?: return
        view.setBackgroundColor(skin().bg)
        view.setPadding(0, dp(4f), 0, dp(6f) + dp(settings.raiseDp.toFloat()))
        if (view.childCount == 3) {
            applyOneHand(view, view.getChildAt(0), view.getChildAt(2))
        }
        rebuildToolbar()
        rebuildCandidates()
        rebuildKeyboard()
    }

    // ---------------- 工具栏 ----------------

    private fun toolbarLabel(id: String): String = when (id) {
        "toolbox" -> "☰"
        "phrases" -> "💬"
        "emoji" -> "😀"
        "keyboard" -> "⌨"
        "lang" -> LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang)
        "mode" -> if (settings.keyboardMode == KeyboardMode.NINE) "九键" else "全键"
        "clipboard" -> "📋"
        "symbols" -> "符"
        "settings" -> "⚙"
        else -> id
    }

    private fun toolbarDesc(id: String): String = when (id) {
        "toolbox" -> "工具箱"
        "phrases" -> "💬"
        "emoji" -> "表情"
        "keyboard" -> "键盘选择"
        "lang" -> "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘"
        "mode" -> if (settings.keyboardMode == KeyboardMode.NINE) "九键键盘，点按切全键，长按选择语言和键盘" else "全键键盘，点按切九键，长按选择语言和键盘"
        "clipboard" -> "剪贴板"
        "symbols" -> "符号"
        "settings" -> "设置"
        else -> id
    }

    /** 按下高亮背景：普通态原色，按下态同色加深/变亮，圆角统一。 */
    private fun pressedBackground(color: Int, radius: Float): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply {
            cornerRadius = radius
            setColor(c)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(shade(color)))
            addState(intArrayOf(), shape(color))
        }
    }

    private fun shade(color: Int): Int {
        val luminance = (0.299 * Color.red(color) + 0.587 * Color.green(color) +
            0.114 * Color.blue(color)) / 255.0
        val f = if (luminance > 0.5) 0.86f else 1.35f
        return Color.rgb(
            (Color.red(color) * f).toInt().coerceIn(0, 255),
            (Color.green(color) * f).toInt().coerceIn(0, 255),
            (Color.blue(color) * f).toInt().coerceIn(0, 255)
        )
    }

    private fun rebuildToolbar() {
        val row = toolbarRow ?: return
        row.removeAllViews()
        row.setBackgroundColor(skin().bg)
        // 语言切换在键盘下边中/英键，工具栏不再放语言胶囊；
        // 右上角固定关闭键盘（搜狗等正常输入法惯例）。
        val items = settings.toolbarItems.ifEmpty { Settings.DEFAULT_TOOLBAR }
            .filter { it != "lang" }
        for (id in items) {
            val prominent = id == "lang" || id == "mode" || id == "keyboard"
            val btn = TextView(this).apply {
                text = toolbarLabel(id)
                textSize = (if (prominent) 15.5f else 15f) * settings.fontScale
                if (prominent) setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (prominent) skin().funcKeyText else skin().toolbarText)
                gravity = Gravity.CENTER
                maxLines = 1
                setSingleLine(true)
                includeFontPadding = false
                setPadding(dp(2f), 0, dp(2f), 0)
                isClickable = true
                contentDescription = toolbarDesc(id)
                if (prominent) {
                    // 语言/键盘切换是高频入口：做成醒目胶囊按钮，一眼找得到、热区够大
                    background = pressedBackground(skin().funcKeyBg, dp(16f).toFloat())
                }
                setOnClickListener { onToolbar(id) }
                if (id == "lang" || id == "mode") {
                    setOnLongClickListener { panel = Panel.LANG; rebuildKeyboard(); true }
                }
            }
            val weight = when (id) {
                "phrases" -> 1.3f
                "mode" -> 1.25f
                "lang" -> 1.25f
                "keyboard" -> 1.0f
                "emoji", "toolbox" -> 0.8f
                else -> 1f
            }
            val lp = LinearLayout.LayoutParams(0, dp(42f), weight)
            if (prominent) lp.setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
            row.addView(btn, lp)
        }
        // 语音入口（第二入口；主入口是长按空格）
        row.addView(TextView(this).apply {
            text = "🎤"
            textSize = 16f
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = pressedBackground(skin().funcKeyBg, dp(12f).toFloat())
            isClickable = true
            contentDescription = "语音输入"
            setOnClickListener { feedback(); startVoice() }
        }, LinearLayout.LayoutParams(dp(48f), dp(42f)).apply {
            setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
        })
        row.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
            dp(48f), dp(42f)
        ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
    }

    private fun onToolbar(id: String) {
        feedback()
        when (id) {
            "toolbox" -> togglePanel(Panel.TOOLBOX)
            "phrases", "clipboard" -> togglePanel(Panel.PHRASES)
            "emoji" -> togglePanel(Panel.EMOJI)
            "keyboard" -> togglePanel(Panel.KEYBOARDS)
            "symbols" -> togglePanel(Panel.SYMBOLS)
            "lang" -> toggleLang()
            "mode" -> setKeyboardMode(
                if (settings.keyboardMode == KeyboardMode.NINE) KeyboardMode.FULL
                else KeyboardMode.NINE
            )
            "settings" -> openMain()
        }
    }

    private fun togglePanel(p: Panel) {
        panel = if (panel == p) Panel.NONE else p
        rebuildKeyboard()
        // 面板切换后顶部栏状态（候选栏/工具栏/展开收起）必须同步刷新，
        // 否则点 ∨ 打开展开面板后顶部还停留在旧状态，看起来像没反应。
        rebuildCandidates()
    }

    /** 右上角关闭/收起键盘（正常输入法惯例位置）。 */
    private fun closeKeyboardButton(): TextView = TextView(this).apply {
        text = "⌄"
        textSize = 20f
        setTextColor(skin().toolbarText)
        gravity = Gravity.CENTER
        includeFontPadding = false
        background = pressedBackground(skin().funcKeyBg, dp(12f).toFloat())
        isClickable = true
        contentDescription = "关闭键盘"
        setOnClickListener { feedback(); requestHideSelf(0) }
    }

    /** 工具箱下拉入口（候选栏最左，组字时也不能消失）。 */
    private fun toolboxButton(): TextView = TextView(this).apply {
        text = "☰"
        textSize = 17f
        setTextColor(skin().toolbarText)
        gravity = Gravity.CENTER
        includeFontPadding = false
        background = pressedBackground(skin().funcKeyBg, dp(12f).toFloat())
        isClickable = true
        contentDescription = "工具箱下拉"
        setOnClickListener { feedback(); togglePanel(Panel.TOOLBOX) }
    }

    /** 点按中/英键：中文与上次外语一键互切，不再五种轮换。 */
    private fun toggleLang() {
        setLang(LangSwitch.toggleTarget(settings.lang, settings.lastForeignLang))
    }

    private fun setLang(lang: Lang) {
        // 组合态中切换：先把组字上屏（中文上首选汉字），不丢字、不重复
        commitComposingRaw()
        settings.lang = lang
        settings.lastForeignLang =
            LangSwitch.lastForeignAfterSelect(lang, settings.lastForeignLang)
        store.saveSettings(settings)
        if (settings.rememberLangPerApp) store.rememberLangForApp(currentPackage, lang)
        panel = Panel.NONE
        symbolsPage = false
        rebuildAll()
    }

    private fun setKeyboardMode(mode: KeyboardMode) {
        commitComposingRaw()
        settings.keyboardMode = mode
        store.saveSettings(settings)
        panel = Panel.NONE
        symbolsPage = false
        rebuildAll()
    }

    private fun openMain() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    // ---------------- 候选栏 ----------------

    private fun rebuildCandidates() {
        val row = candidateRow ?: return
        // 候选栏与工具栏共用一行高度：有组字/候选时显示候选栏，否则显示工具栏。
        // 组字时工具箱下拉入口保留在候选栏最左，右上角关闭键盘恒在，
        // 候选展开与关闭键盘分开（展开是文字胶囊，关闭是 ⌄ 图标）。
        val bar = DropdownLogic.barState(
            panel.name, candidates.isNotEmpty(), displayComposing().isNotEmpty()
        )
        row.visibility = if (bar.showCandidateBar) View.VISIBLE else View.GONE
        toolbarRow?.visibility = if (bar.showToolbar) View.VISIBLE else View.GONE
        row.removeAllViews()
        row.setBackgroundColor(skin().bg)
        composingLabel?.visibility = View.GONE
        val composingText = displayComposing()
        if (candidates.isEmpty()) {
            val hint = TextView(this).apply {
                text = when {
                    composingText.isNotEmpty() -> composingText
                    engine == null -> "词库加载中…"
                    settings.incognito -> "无痕模式"
                    else -> "舒写 · ${settings.lang.label}"
                }
                textSize = 14f * settings.fontScale
                setTextColor(skin().toolbarText)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), 0, dp(12f), 0)
            }
            row.addView(toolboxButton(), LinearLayout.LayoutParams(
                dp(44f), ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
            row.addView(hint, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            ))
            row.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
                dp(48f), ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
            return
        }
        row.addView(toolboxButton(), LinearLayout.LayoutParams(
            dp(44f), ViewGroup.LayoutParams.MATCH_PARENT
        ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
        if (composingText.isNotEmpty()) {
            // 组字拼音按音节段显示、每段可点选编辑（说错拼音点该段改，
            // 不必整串删掉重打）；选中段高亮，打字替换该段。
            val chips = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val eng = engine
            val top = candidates.firstOrNull()
            val syllables = when {
                settings.lang != Lang.ZH || eng == null ->
                    listOf(composingText)
                settings.keyboardMode == KeyboardMode.NINE ->
                    if (top == null || top.pinyin.isEmpty()) listOf(composing)
                    else eng.displaySyllables(top.pinyin, top)
                composing.contains('\'') -> composing.split('\'')
                else -> eng.displaySyllables(composing, top)
            }
            val segments = if (settings.lang == Lang.ZH) {
                ComposingEdit.segments(composing, syllables)
            } else {
                listOf(ComposingEdit.Segment(0, composing.length, composing))
            }
            segments.forEachIndexed { index, seg ->
                val selected = editSegment?.start == seg.start &&
                    editSegment?.end == seg.end
                val chip = TextView(this).apply {
                    text = syllables.getOrNull(index) ?: seg.text
                    textSize = 14f * settings.fontScale
                    if (selected) setTypeface(typeface, Typeface.BOLD)
                    setTextColor(if (selected) Color.WHITE else skin().accent)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setSingleLine(true)
                    includeFontPadding = false
                    setPadding(dp(5f), 0, dp(5f), 0)
                    background = pressedBackground(
                        if (selected) skin().accent else skin().bg, dp(8f).toFloat()
                    )
                    isClickable = settings.lang == Lang.ZH
                    contentDescription =
                        "拼音段 ${syllables.getOrNull(index) ?: seg.text}，点选改拼音"
                    setOnClickListener {
                        feedback()
                        editSegment = seg
                        editFresh = true
                        rebuildCandidates()
                    }
                }
                chips.addView(chip, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ).apply { setMargins(dp(1f), dp(6f), dp(1f), dp(6f)) })
                if (index < segments.size - 1) {
                    chips.addView(TextView(this).apply {
                        text = "'"
                        textSize = 14f * settings.fontScale
                        setTextColor(skin().toolbarText)
                        gravity = Gravity.CENTER
                    }, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    ))
                }
            }
            row.addView(chips, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        candidates.take(60).forEachIndexed { index, cand ->
            val tv = TextView(this).apply {
                text = cand.word
                textSize = (if (index == 0) 19f else 17f) * settings.fontScale
                // 首选整词/整句高亮成胶囊，一眼能看到空格会选什么
                setTextColor(if (index == 0) Color.WHITE else skin().candidateText)
                if (index == 0) setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(14f), 0, dp(14f), 0)
                background = pressedBackground(
                    if (index == 0) skin().accent else skin().bg, dp(12f).toFloat()
                )
                isClickable = true
                contentDescription = "候选 ${cand.word}"
                setOnClickListener { pickCandidate(cand) }
                setOnLongClickListener { candidateMenu(cand); true }
            }
            inner.addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { setMargins(dp(2f), dp(5f), dp(2f), dp(5f)) })
        }
        scroll.addView(inner)
        row.addView(scroll, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ))
        // 候选展开：文字胶囊，与右上角关闭键盘 ⌄ 明确区分、互不误触
        val expand = TextView(this).apply {
            text = bar.expandLabel ?: "展开∨"
            textSize = 14f * settings.fontScale
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(skin().funcKeyText)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(10f), 0, dp(10f), 0)
            background = pressedBackground(skin().funcKeyBg, dp(12f).toFloat())
            isClickable = true
            contentDescription =
                if (panel == Panel.CANDIDATES) "收起候选" else "展开全部候选"
            setOnClickListener { feedback(); togglePanel(Panel.CANDIDATES) }
        }
        row.addView(expand, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
        row.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
            dp(48f), ViewGroup.LayoutParams.MATCH_PARENT
        ).apply { setMargins(dp(3f), dp(4f), dp(3f), dp(4f)) })
    }

    private fun candidateMenu(cand: Candidate) {
        feedback()
        val items = arrayOf("置顶", "降权", "删词")
        android.app.AlertDialog.Builder(this)
            .setTitle(cand.word)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> store.pinWord(cand.word, cand.pinyin, true)
                    1 -> store.demoteWord(cand.word, cand.pinyin)
                    2 -> store.deleteWord(cand.word, cand.pinyin)
                }
                refreshCandidates()
            }
            .show()
    }

    private fun displayComposing(): String = when (settings.lang) {
        Lang.ZH -> {
            if (settings.keyboardMode == KeyboardMode.NINE) {
                // 九键组字显示首选候选的拼音（如 ni'hao），而不是原始数字串；
                // 无候选时才显示数字串，提醒用户正在组字。
                val top = candidates.firstOrNull()
                if (top == null || top.pinyin.isEmpty()) composing
                else {
                    val py = engine?.displaySyllables(top.pinyin, top)
                        ?.joinToString("'") ?: top.pinyin
                    val rest = composing.drop(
                        top.consumed.coerceIn(0, composing.length)
                    )
                    if (rest.isEmpty()) py else "$py $rest"
                }
            } else if (composing.contains('\'')) {
                // 分词隔断原样显示：xi'an
                composing
            } else engine?.displaySyllables(
                composing, candidates.firstOrNull()
            )?.joinToString("'") ?: composing
        }
        Lang.JA -> Kana.convert(composing).let { it.kana + it.rest }
        Lang.KO -> hangulState.display()
        else -> composing
    }

    private fun refreshCandidates() {
        candidates = computeCandidates()
        rebuildCandidates()
        if (panel == Panel.CANDIDATES) rebuildKeyboard()
    }

    private fun computeCandidates(): List<Candidate> {
        if (numericMode) return emptyList()
        // NO_SUGGESTIONS/敏感框只停英文类联想与学习；中文候选是组字转换本身，
        // 不能停，否则九键/全键只剩拼音或数字组字、没有汉字可选。
        if (noSuggestions && (settings.lang == Lang.EN || settings.lang == Lang.DE)) {
            return emptyList()
        }
        return when (settings.lang) {
            Lang.ZH -> {
                val eng = engine ?: return emptyList()
                if (composing.isEmpty()) emptyList()
                else if (settings.keyboardMode == KeyboardMode.NINE) eng.t9Candidates(
                    composing, lockedSyllables = lockedSyllables,
                    separators = nineSeparators
                )
                else eng.candidates(composing, settings.fuzzy)
            }
            Lang.EN -> enWords?.suggest(composing)?.map {
                Candidate(applyShift(it), composing.length, 0.0)
            } ?: emptyList()
            Lang.DE -> deWords?.suggest(composing)?.map {
                Candidate(applyShift(it), composing.length, 0.0)
            } ?: emptyList()
            Lang.JA -> {
                val kana = Kana.finalize(composing)
                if (kana.isEmpty()) emptyList()
                else Kana.candidates(kana).map { Candidate(it, composing.length, 0.0) }
            }
            Lang.KO -> emptyList()
        }
    }

    private fun applyShift(word: String): String =
        if (shiftOn || capsLock) word.replaceFirstChar { it.uppercase() } else word

    // ---------------- 组字与上屏 ----------------

    private fun ic(): InputConnection? = currentInputConnection

    private fun updateComposing() {
        // 先算候选再定组字显示：九键组字要显示首选候选的拼音，依赖最新候选。
        candidates = computeCandidates()
        val text = displayComposing()
        if (text.isEmpty()) {
            ic()?.setComposingText("", 1)
            ic()?.finishComposingText()
        } else {
            ic()?.setComposingText(text, 1)
        }
        rebuildCandidates()
        refreshComposingKeys()
        if (panel == Panel.CANDIDATES) rebuildKeyboard()
    }

    /**
     * 组字状态变化时局部刷新随组字变的键：九键左列（标点↔音节筛选）、
     * 九键 1 键（@/.↔分词）、全键左下键（shift↔分词）。不重建整个键盘。
     */
    private fun refreshComposingKeys() {
        if (panel != Panel.NONE) return
        nineLeftColumn?.let { rebuildNineLeftColumn(it) }
        nineOneKey?.let { updateNineOneKey(it) }
        fullShiftKey?.let { updateFullShiftKey(it) }
    }

    private fun clearComposing(commit: Boolean) {
        if (commit) commitComposingRaw()
        editSegment = null
        composing = ""
        lockedSyllables = emptyList()
        nineSeparators = emptySet()
        hangulState = Hangul.State()
        candidates = emptyList()
    }

    /** 把当前组字原样上屏（切语言/失焦/按标点前）。 */
    private fun commitComposingRaw() {
        val text = when (settings.lang) {
            Lang.JA -> if (composing.isEmpty()) "" else Kana.finalize(composing)
            Lang.KO -> hangulState.display()
            Lang.ZH -> ComposingCommit.chinese(
                composing, candidates, settings.keyboardMode == KeyboardMode.NINE
            ).replace("'", "")
            else -> composing
        }
        composing = ""
        editSegment = null
        lockedSyllables = emptyList()
        nineSeparators = emptySet()
        hangulState = Hangul.State()
        candidates = emptyList()
        if (text.isNotEmpty()) {
            ic()?.commitText(maybeTraditional(text), 1)
        } else {
            ic()?.finishComposingText()
        }
        rebuildCandidates()
        refreshComposingKeys()
    }

    private fun maybeTraditional(text: String): String =
        if (settings.traditional && settings.lang == Lang.ZH) {
            s2t?.convert(text) ?: text
        } else text

    private fun commitText(text: String) {
        ic()?.commitText(maybeTraditional(text), 1)
    }

    private fun pickCandidate(cand: Candidate) {
        feedback()
        val shiftWasOn = shiftOn
        val consumed = cand.consumed.coerceIn(0, composing.length)
        val remaining = composing.substring(consumed)
        val pinyinForLearn = cand.pinyin.ifEmpty { composing.substring(0, consumed) }
        commitText(cand.word)
        if (!settings.incognito && !sensitiveField && settings.lang == Lang.ZH) {
            store.learn(cand.word, pinyinForLearn)
        }
        composing = remaining.removePrefix("'")
        // 选词后锁定/隔断随消耗部分一起清掉，剩余部分隔断位置前移
        lockedSyllables = emptyList()
        nineSeparators = nineSeparators.map { it - consumed }
            .filter { it > 0 }.toSet()
        if (settings.lang == Lang.EN || settings.lang == Lang.DE) {
            commitText(" ")
            composing = ""
            if (!capsLock) shiftOn = false
        }
        editSegment = null
        val wasCandidatesPanel = panel == Panel.CANDIDATES
        val shiftChanged = (settings.lang == Lang.EN || settings.lang == Lang.DE) &&
            shiftWasOn && !capsLock
        panel = Panel.NONE
        updateComposing()
        // 普通选词不重建整个键盘（每按一次重建是卡顿来源）；只有从全部候选
        // 面板选词、或大小写状态变了才需要重建
        if (wasCandidatesPanel || shiftChanged) rebuildKeyboard()
    }

    private fun onSpace() {
        feedback()
        when {
            candidates.isNotEmpty() && composing.isNotEmpty() -> pickCandidate(candidates[0])
            // 九键有组合无候选时空格不吞字、不把数字串上屏，等用户退格或重输
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE &&
                composing.isNotEmpty() -> Unit
            hangulState.isEmpty.not() -> commitComposingRaw().also { commitText(" ") }
            else -> {
                commitComposingRaw()
                commitText(" ")
            }
        }
    }

    private fun onEnter() {
        feedback()
        if (composing.isNotEmpty() || !hangulState.isEmpty) {
            commitComposingRaw()
            return
        }
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        val conn = ic() ?: return
        if (action != null && action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED &&
            (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
        ) {
            conn.performEditorAction(action)
        } else {
            conn.commitText("\n", 1)
        }
    }

    private fun onDelete() {
        feedback()
        when {
            settings.lang == Lang.KO && !hangulState.isEmpty -> {
                hangulState = Hangul.backspace(hangulState) ?: Hangul.State()
                updateComposing()
            }
            composing.isNotEmpty() && editSegment != null -> {
                val (next, newSeg) =
                    ComposingEdit.backspaceInSegment(composing, editSegment!!)
                composing = next
                editSegment = if (newSeg.end > newSeg.start) newSeg else null
                editFresh = false
                lockedSyllables = T9Filter.pruneLocks(composing, lockedSyllables)
                nineSeparators = SeparatorInput.pruneNine(nineSeparators, composing.length)
                updateComposing()
            }
            composing.isNotEmpty() -> {
                composing = composing.dropLast(1)
                lockedSyllables = T9Filter.pruneLocks(composing, lockedSyllables)
                nineSeparators = SeparatorInput.pruneNine(nineSeparators, composing.length)
                updateComposing()
            }
            else -> ic()?.deleteSurroundingText(1, 0)
        }
    }

    private fun onChar(ch: Char) {
        feedback()
        when {
            numericMode || symbolsPage -> commitText(ch.toString())
            settings.lang == Lang.KO -> {
                val key = if (shiftOn || capsLock) ch.uppercaseChar() else ch
                val jamo = Hangul.jamoForKey(key)
                if (jamo == null) {
                    commitComposingRaw()
                    commitText(ch.toString())
                } else {
                    val result = Hangul.input(hangulState, jamo)
                    if (result.committed.isNotEmpty()) commitText(result.committed)
                    hangulState = result.state
                    val shiftChanged = shiftOn && !capsLock
                    if (!capsLock) shiftOn = false
                    updateComposing()
                    if (shiftChanged) rebuildKeyboard()
                }
            }
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE -> {
                if (ch.isDigit()) {
                    // 点按数字键只进组合态出候选，绝不直接上屏数字；
                    // 点选了拼音段时，打字替换该段。
                    val seg = editSegment
                    if (seg != null) {
                        val replacement =
                            if (editFresh) ch.toString() else seg.text + ch
                        val (next, newSeg) =
                            ComposingEdit.replace(composing, seg, replacement)
                        composing = next
                        editSegment = newSeg
                        editFresh = false
                        lockedSyllables = emptyList()
                        nineSeparators = emptySet()
                    } else {
                        composing = T9Input.onDigit(composing, ch).composing
                    }
                    updateComposing()
                } else commitText(ch.toString())
            }
            settings.lang == Lang.ZH -> {
                if (ch in 'a'..'z') {
                    val seg = editSegment
                    if (seg != null) {
                        val replacement =
                            if (editFresh) ch.toString() else seg.text + ch
                        val (next, newSeg) =
                            ComposingEdit.replace(composing, seg, replacement)
                        composing = next
                        editSegment = newSeg
                        editFresh = false
                    } else {
                        composing += ch
                    }
                    updateComposing()
                } else {
                    commitComposingRaw()
                    commitText(ch.toString())
                }
            }
            settings.lang == Lang.JA -> {
                if (ch in 'a'..'z' || ch == '-') {
                    composing += ch
                    updateComposing()
                } else {
                    commitComposingRaw()
                    commitText(ch.toString())
                }
            }
            else -> { // EN / DE
                val c = if (shiftOn || capsLock) ch.uppercaseChar() else ch
                if (ch.isLetter() || ch in "äöüß") {
                    composing += c
                    val shiftChanged = shiftOn && !capsLock
                    if (!capsLock) shiftOn = false
                    updateComposing()
                    if (shiftChanged) rebuildKeyboard()
                } else {
                    commitComposingRaw()
                    commitText(c.toString())
                }
            }
        }
    }

    private fun onPunctuation(p: String) {
        feedback()
        if (candidates.isNotEmpty() && composing.isNotEmpty() &&
            settings.lang == Lang.ZH
        ) {
            pickCandidate(candidates[0])
        } else {
            commitComposingRaw()
        }
        commitText(p)
    }

    private fun feedback() {
        if (settings.vibrate) {
            try {
                val vibrator = getSystemService(Vibrator::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION") vibrator?.vibrate(10)
                }
            } catch (_: Exception) {
            }
        }
        if (settings.sound) {
            try {
                val am = getSystemService(AudioManager::class.java)
                am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.4f)
            } catch (_: Exception) {
            }
        }
    }

// ---------------- 键盘构建 ----------------

private data class Key(
val label: String,
val weight: Float = 1f,
val func: Boolean = false,
val longPress: List<String> = emptyList(),
val sub: String = "",
val desc: String = "",
val longAction: (() -> Unit)? = null,
// 按下气泡放大显示的文字（全键字母大写、九键字母串）；空表示不弹气泡
val bubble: String = "",
val action: () -> Unit
)

private fun keyHeight(rows: Int = 1): Int =
dp(KeyboardGeometry.keyHeightDp(rows, settings.keyHeightScale))

private fun keyView(key: Key, rows: Int = 1): TextView {
val s = skin()
val bg = pressedBackground(
if (key.func) s.funcKeyBg else s.keyBg, dp(KeyboardGeometry.KEY_CORNER_DP).toFloat()
)
return TextView(this).apply {
if (key.sub.isNotEmpty()) {
val full = key.sub + "\n" + key.label
text = SpannableString(full).apply {
setSpan(RelativeSizeSpan(0.55f), 0, key.sub.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}
setLineSpacing(0f, 0.95f)
} else {
text = key.label
}
textSize = (when {
key.sub.isNotEmpty() -> 17f
key.label.length == 1 -> 20f
key.label.length == 2 -> 16f
else -> 15f
}) * settings.fontScale
setTextColor(if (key.func) s.funcKeyText else s.keyText)
gravity = Gravity.CENTER
maxLines = if (key.sub.isNotEmpty()) 2 else 1
includeFontPadding = false
background = bg
isClickable = true
contentDescription = key.desc.ifEmpty { key.label }
val lp = LinearLayout.LayoutParams(0, keyHeight(rows), key.weight)
lp.setMargins(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f))
layoutParams = lp
setOnClickListener { key.action() }
when {
key.longAction != null -> setOnLongClickListener { key.longAction.invoke(); true }
key.longPress.isNotEmpty() -> setOnLongClickListener {
showLongPressOptions(key.longPress)
true
}
}
if (key.label == "⌫") {
setOnLongClickListener {
startDeleteRepeat()
true
}
}
val isSpace = key.desc.startsWith("空格") || key.label.startsWith("空格") || key.label.startsWith("␣")
var startX = 0f
var moved = 0
setOnTouchListener { view, event ->
when (event.action) {
MotionEvent.ACTION_DOWN -> {
startX = event.x; moved = 0
if (key.bubble.isNotEmpty()) showKeyBubble(view, key.bubble)
false
}
MotionEvent.ACTION_MOVE -> {
if (isSpace) {
val dx = event.x - startX
val steps = (dx / dp(18f)).toInt()
if (steps != moved) {
val dir = if (steps > moved) 1 else -1
repeat(abs(steps - moved)) { moveCursor(dir) }
moved = steps
}
abs(dx) > dp(24f)
} else false
}
MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
dismissKeyBubble()
stopDeleteRepeat()
isSpace && moved != 0 && event.action == MotionEvent.ACTION_UP
}
else -> false
}
}
}
}

/** 按键按下气泡：在键上方放大显示字母，跟随皮肤配色；松手即消失。 */
private fun showKeyBubble(anchor: View, text: String) {
dismissKeyBubble()
val s = skin()
val bubbleHeight = dp(56f)
val content = TextView(this).apply {
this.text = text
textSize = if (text.length <= 1) 28f else 22f
setTypeface(typeface, Typeface.BOLD)
setTextColor(s.keyText)
gravity = Gravity.CENTER
includeFontPadding = false
background = GradientDrawable().apply {
cornerRadius = dp(12f).toFloat()
setColor(s.keyBg)
setStroke(dp(1f), s.accent)
}
}
val width = if (anchor.width > 0) anchor.width else dp(56f)
bubblePopup = PopupWindow(content, width, bubbleHeight, false).apply {
isTouchable = false
elevation = dp(6f).toFloat()
try {
showAsDropDown(anchor, 0, -(anchor.height + bubbleHeight + dp(6f)))
} catch (_: Exception) {
}
}
handler.postDelayed({ dismissKeyBubble() }, 1200)
}

private fun dismissKeyBubble() {
try {
bubblePopup?.dismiss()
} catch (_: Exception) {
}
bubblePopup = null
}

private var deleteRepeat: Runnable? = null
private fun startDeleteRepeat() {
stopDeleteRepeat()
val r = object: Runnable {
override fun run() {
onDelete()
handler.postDelayed(this, 60)
}
}
deleteRepeat = r
handler.postDelayed(r, 350)
}

private fun stopDeleteRepeat() {
deleteRepeat?.let { handler.removeCallbacks(it)}
deleteRepeat = null
}

private fun moveCursor(dir: Int) {
val code = if (dir > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
ic()?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
ic()?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

private fun showLongPressOptions(options: List<String>) {
feedback()
android.app.AlertDialog.Builder(this)
.setItems(options.toTypedArray()) { _, which ->
val opt = options[which]
if (opt.length == 1 && opt[0].isLetter() &&
(settings.lang == Lang.EN || settings.lang == Lang.DE)
) {
composing += opt
updateComposing()
} else if (opt.length == 1 && opt[0].isDigit() &&
settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.FULL
) {
commitComposingRaw()
commitText(opt)
} else {
commitComposingRaw()
commitText(opt)
}
}
.show()
}

private fun addRow(parent: LinearLayout, keys: List<Key>) {
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}
keys.forEach { key ->
val view = keyView(key)
if (key.desc == "上档/分词") fullShiftKey = view
row.addView(view)
}
parent.addView(row, matchWrap())
}

private fun shiftKeyLabel(): String =
if (settings.lang == Lang.ZH && composing.isNotEmpty()) "分词"
else if (capsLock) "⇪" else "⇧"

private fun updateFullShiftKey(view: TextView) {
view.text = shiftKeyLabel()
view.contentDescription =
if (shiftKeyLabel() == "分词") "分词，插入拼音隔断" else "上档"
}

private fun rebuildKeyboard() {
val area = keyboardArea?: return
dismissKeyBubble()
nineLeftColumn = null
nineOneKey = null
fullShiftKey = null
area.removeAllViews()
area.setBackgroundColor(skin().bg)
when (panel) {
Panel.TOOLBOX -> buildToolbox(area)
Panel.PHRASES -> buildPhrasesPanel(area)
Panel.EMOJI -> buildEmojiPanel(area)
Panel.SYMBOLS -> buildSymbolsPanel(area)
Panel.CANDIDATES -> buildCandidatesPanel(area)
Panel.ADJUST -> buildAdjustPanel(area)
Panel.TOOLBAR_CUSTOM -> buildToolbarCustomPanel(area)
Panel.MORE -> buildMorePanel(area)
Panel.LANG -> buildLangPanel(area)
Panel.KEYBOARDS -> buildKeyboardsPanel(area)
Panel.VOICE -> buildVoicePanel(area)
Panel.NONE -> buildKeys(area)
}
}

private fun buildKeys(area: LinearLayout) {
when {
numericMode || numericPage -> buildNumericKeys(area)
symbolsPage -> buildSymbolKeys(area)
settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE ->
buildNineKeys(area)
else -> buildFullKeys(area)
}
}

private fun letterRows(): List<String> = when (settings.lang) {
Lang.DE -> listOf("qwertzuiop", "asdfghjkl", "yxcvbnm")
else -> listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
}

private fun keyLabel(ch: Char): String = when {
settings.lang == Lang.KO -> {
val key = if (shiftOn || capsLock) ch.uppercaseChar() else ch
Hangul.jamoForKey(key)?.toString()?: ch.toString()
}
shiftOn || capsLock -> ch.uppercase()
else -> ch.toString()
}

private fun longPressFor(ch: Char): List<String> = when {
settings.lang == Lang.DE && ch == 'a' -> listOf("ä", "à", "á", "â")
settings.lang == Lang.DE && ch == 'o' -> listOf("ö", "ò", "ó", "ô")
settings.lang == Lang.DE && ch == 'u' -> listOf("ü", "ù", "ú", "û")
settings.lang == Lang.DE && ch == 's' -> listOf("ß")
settings.lang == Lang.DE && ch == 'e' -> listOf("é", "è", "ê")
ch in "qwertyuiop" -> listOf("1234567890"["qwertyuiop".indexOf(ch)].toString())
else -> emptyList()
}

private fun buildFullKeys(area: LinearLayout) {
// 数字行（中文/英文/德文/日文/韩文全键都给）
addRow(area, "1234567890".map { d ->
Key(d.toString(), func = true, bubble = d.toString()) {
feedback()
commitComposingRaw()
commitText(d.toString())
}
})
val rows = letterRows()
rows.forEachIndexed { rowIndex, rowStr ->
val keys = ArrayList<Key>()
if (rowIndex == 1) keys += Key("", weight = 0.5f, func = true) {}
if (rowIndex == 2) {
keys += Key(
shiftKeyLabel(), weight = 1.5f, func = true, desc = "上档/分词"
) {
feedback()
if (settings.lang == Lang.ZH && composing.isNotEmpty()) {
// 中文组字时左下键变分词：插入隔断影响切分（xi'an -> 西安）
composing = SeparatorInput.insertFull(composing)
updateComposing()
} else {
if (shiftOn &&!capsLock) {
capsLock = true; shiftOn = false
} else if (capsLock) {
capsLock = false
} else shiftOn = true
rebuildKeyboard()
}
}
}
for (ch in rowStr) {
keys += Key(
keyLabel(ch), longPress = longPressFor(ch),
bubble = ch.uppercase()
) { onChar(ch)}
}
if (rowIndex == 2) {
keys += Key("⌫", weight = 1.5f, func = true) { onDelete()}
}
if (rowIndex == 1) keys += Key("", weight = 0.5f, func = true) {}
addRow(area, keys)
}
addBottomRow(area)
}

private fun addBottomRow(area: LinearLayout) {
val punct = when (settings.lang) {
Lang.ZH -> listOf("，" to "，", "。" to "。")
Lang.JA -> listOf("、" to "、", "。" to "。")
else -> listOf("," to ",", "." to ".")
}
val keys = ArrayList<Key>()
keys += Key("符", weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[0], func = true) {
feedback(); symbolsPage = true; rebuildKeyboard()
}
keys += Key(
LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang),
weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[1], func = true,
desc = "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘",
longAction = { panel = Panel.LANG; rebuildKeyboard() }
) { toggleLang() }
keys += Key(punct[0].first, weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[2], func = true) { onPunctuation(punct[0].second)}
keys += Key(
if (settings.lang == Lang.ZH) "空格 🎤" else "␣ 🎤",
weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[3],
desc = "空格，点按选词，长按语音输入，滑动移光标",
longAction = { startVoice() }
) { onSpace()}
keys += Key(punct[1].first, weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[4], func = true) { onPunctuation(punct[1].second)}
keys += Key("↵", weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[5], func = true) { onEnter()}
addRow(area, keys)
}

private fun buildNineKeys(area: LinearLayout) {
// 九键 5 列严格网格（列宽见 KeyboardGeometry：0.9/1/1/1/1.1，中间三列等宽）：
// 左列标点/音节筛选（跨3行）+符 | 1/4/7/123 | 2/5/8/空格 | 3/6/9/中英 | 删除/重输/回车（跨2行）
// 底行与上方同列对齐，每行行高一致、间距横竖统一，键帽整齐划一。
val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

fun column(weight: Float): LinearLayout {
val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
columns.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight))
return col
}
fun columnKey(col: LinearLayout, key: Key, rows: Int = 1): TextView {
val view = keyView(key, rows)
view.layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(rows)
).apply { setMargins(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f)) }
col.addView(view)
return view
}
fun nineKey(digit: Char, letters: String) =
Key(letters, sub = digit.toString(), desc = "$digit $letters", bubble = letters,
longAction = {
feedback()
val r = T9Input.onLongPressDigit(digit)
composing = r.composing
lockedSyllables = emptyList()
nineSeparators = emptySet()
candidates = emptyList()
ic()?.finishComposingText()
if (r.commit.isNotEmpty()) commitText(r.commit)
rebuildCandidates()
refreshComposingKeys()
}) { onChar(digit) }

// 左列：标点竖排 / 音节筛选列（跨 3 行）+ 符
val leftCol = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[0])
val leftInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
// 高度 = 3 行键高 + 2 个行间距 + 上下边距，与相邻三行严丝合缝
leftInner.layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(3) + dp(KeyboardGeometry.GAP_DP)
).apply { setMargins(dp(2.5f), 0, dp(2.5f), 0) }
leftCol.addView(leftInner)
nineLeftColumn = leftInner
rebuildNineLeftColumn(leftInner)
columnKey(leftCol, Key("符", func = true, desc = "符号") {
feedback(); symbolsPage = true; rebuildKeyboard()
})

// 1/4/7/123 列：1 键组字时变分词
val col1 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[1])
nineOneKey = columnKey(col1, Key(
"@/.", sub = "1", desc = "1 @/.", bubble = "@/.",
longAction = {
if (composing.isEmpty()) {
showLongPressOptions(listOf("1", "@", "/", ".", "，", "。", "？", "！"))
}
}
) {
if (composing.isEmpty()) {
onPunctuation("@")
} else {
feedback()
nineSeparators = SeparatorInput.insertNine(nineSeparators, composing.length)
updateComposing()
}
})
nineOneKey?.let { updateNineOneKey(it) }
columnKey(col1, nineKey('4', "GHI"))
columnKey(col1, nineKey('7', "PQRS"))
columnKey(col1, Key("123", func = true, desc = "数字键盘") {
feedback(); numericPage = true; rebuildKeyboard()
})

// 2/5/8/空格 列
val col2 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[2])
columnKey(col2, nineKey('2', "ABC"))
columnKey(col2, nineKey('5', "JKL"))
columnKey(col2, nineKey('8', "TUV"))
columnKey(col2, Key(
"␣🎤", sub = "0", desc = "空格，点按选词，长按语音输入，滑动移光标",
longAction = { startVoice() }
) { onSpace() })

// 3/6/9/中英 列
val col3 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[3])
columnKey(col3, nineKey('3', "DEF"))
columnKey(col3, nineKey('6', "MNO"))
columnKey(col3, nineKey('9', "WXYZ"))
columnKey(col3, Key(
LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang),
func = true, desc = "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘",
longAction = { panel = Panel.LANG; rebuildKeyboard() }
) { toggleLang() })

// 右功能列：删除 / 重输 / 回车（跨 2 行，高度=2行键高+间距）
val col4 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[4])
columnKey(col4, Key("⌫", func = true, desc = "删除") { onDelete() })
columnKey(col4, Key("重输", func = true, desc = "重输，清空当前拼音") {
feedback()
composing = ""
lockedSyllables = emptyList()
nineSeparators = emptySet()
candidates = emptyList()
updateComposing()
})
columnKey(col4, Key("↵", func = true, desc = "回车") { onEnter() }, rows = 2)

area.addView(columns, matchWrap())
}

/** 九键 1 键：无组字是 @/.，组字时变分词键。 */
private fun updateNineOneKey(view: TextView) {
if (composing.isEmpty()) {
val full = "1\n@/."

view.text = SpannableString(full).apply {
setSpan(RelativeSizeSpan(0.55f), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}
view.contentDescription = "1 @/."
} else {
view.text = "分词"
view.contentDescription = "分词，插入拼音隔断"
}
}

/**
 * 九键左列：无组字时是标点竖排（， 。 ？ ！）；
 * 组字时变成音节筛选列——点选音节锁定该段，候选只保留以它开头的词，
 * 当前音节高亮（强调色底 + 白字）；已锁定时首项是「全部」可解除锁定。
 */
private fun rebuildNineLeftColumn(container: LinearLayout) {
container.removeAllViews()
fun item(label: String, highlighted: Boolean, desc: String, action: () -> Unit) {
val tv = TextView(this).apply {
text = label
textSize = 16f * settings.fontScale
if (highlighted) setTypeface(typeface, Typeface.BOLD)
setTextColor(if (highlighted) Color.WHITE else skin().funcKeyText)
gravity = Gravity.CENTER
includeFontPadding = false
background = pressedBackground(
if (highlighted) skin().accent else skin().funcKeyBg,
dp(KeyboardGeometry.KEY_CORNER_DP).toFloat()
)
isClickable = true
contentDescription = desc
setOnClickListener { action() }
}
container.addView(tv, LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) })
}
val eng = engine
if (composing.isEmpty() || eng == null) {
listOf("，", "。", "？", "！").forEach { punct ->
item(punct, false, "标点 $punct") { onPunctuation(punct) }
}
return
}
val options = eng.t9SyllableOptions(composing, lockedSyllables)
// 当前音节：首选候选拼音切分后、锁定段之后的那个音节
val topSyllables = candidates.firstOrNull()?.pinyin
?.let { eng.segment(it).syllables } ?: emptyList()
val current = topSyllables.getOrNull(lockedSyllables.size)
?: lockedSyllables.lastOrNull()
if (lockedSyllables.isNotEmpty()) {
item("全部", false, "全部音节，解除锁定") {
feedback()
lockedSyllables = emptyList()
updateComposing()
}
}
options.take(if (lockedSyllables.isNotEmpty()) 3 else 4).forEach { syl ->
val selected = syl == current || syl == lockedSyllables.lastOrNull()
item(syl, selected, "音节 $syl，点选锁定") {
feedback()
lockedSyllables = T9Filter.toggleLock(lockedSyllables, syl)
updateComposing()
}
}
}

private fun buildNumericKeys(area: LinearLayout) {
// 搜狗式数字键盘 5 列网格（与九键同几何 0.9/1/1/1/1.1，平均整齐）：
// 左符号列（， 。 ？ ！跨行均分）| 1/4/7/符 | 2/5/8/返回 | 3/6/9/0空格 | 删除/./回车（跨2行）
val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
fun column(weight: Float): LinearLayout {
val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
columns.addView(col, LinearLayout.LayoutParams(
0, ViewGroup.LayoutParams.WRAP_CONTENT, weight
))
return col
}
fun columnKey(col: LinearLayout, key: Key, rows: Int = 1): TextView {
val view = keyView(key, rows)
view.layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(rows)
).apply { setMargins(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f)) }
col.addView(view)
return view
}
fun digitKey(d: Char) = Key(d.toString(), bubble = d.toString()) {
feedback(); commitText(d.toString())
}
// 左符号列
val leftCol = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[0])
val leftInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
leftInner.layoutParams = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(3) + dp(KeyboardGeometry.GAP_DP)
).apply { setMargins(dp(2.5f), 0, dp(2.5f), 0) }
leftCol.addView(leftInner)
listOf("，", "。", "？", "！").forEach { punct ->
leftInner.addView(TextView(this).apply {
text = punct
textSize = 16f * settings.fontScale
setTextColor(skin().funcKeyText)
gravity = Gravity.CENTER
includeFontPadding = false
background = pressedBackground(
skin().funcKeyBg, dp(KeyboardGeometry.KEY_CORNER_DP).toFloat()
)
isClickable = true
contentDescription = "标点 $punct"
setOnClickListener { onPunctuation(punct) }
}, LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) })
}
columnKey(leftCol, Key("符", func = true, desc = "符号") {
feedback(); symbolsPage = true; rebuildKeyboard()
})
// 1/4/7/返回列（系统数字框无返回时底键为空格左段的标点）
val col1 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[1])
columnKey(col1, digitKey('1'))
columnKey(col1, digitKey('4'))
columnKey(col1, digitKey('7'))
if (numericPage && !numericMode) {
columnKey(col1, Key("返回", func = true, desc = "返回拼音键盘") {
feedback(); numericPage = false; rebuildKeyboard()
})
} else {
columnKey(col1, Key("-", func = true, desc = "减号") {
feedback(); commitText("-")
})
}
// 2/5/8/0 列
val col2 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[2])
columnKey(col2, digitKey('2'))
columnKey(col2, digitKey('5'))
columnKey(col2, digitKey('8'))
columnKey(col2, digitKey('0'))
// 3/6/9/空格列
val col3 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[3])
columnKey(col3, digitKey('3'))
columnKey(col3, digitKey('6'))
columnKey(col3, digitKey('9'))
columnKey(col3, Key(
"空格 🎤", func = true,
desc = "空格，长按语音输入",
longAction = { startVoice() }
) { onSpace() })
// 右功能列：删除 / . / 回车（跨 2 行，只一个回车）
val col4 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[4])
columnKey(col4, Key("⌫", func = true, desc = "删除") { onDelete() })
columnKey(col4, Key(".", func = true, desc = "小数点") {
feedback(); commitText(".")
})
columnKey(col4, Key("↵", func = true, desc = "回车") { onEnter() }, rows = 2)
area.addView(columns, matchWrap())
}

private fun buildSymbolKeys(area: LinearLayout) {
val symbols = listOf(
"，。？！、；：·…—～",
"「」『』（）《》〈〉",
"“”‘’@#￥%……&*+-=",
"/\\|<>_~`^$€£¥"
)
for (rowStr in symbols) {
addRow(area, rowStr.map { ch ->
Key(ch.toString(), func = true) { onPunctuation(ch.toString())}
})
}
addRow(area, listOf(
Key("返回", weight = 1.5f, func = true) {
feedback(); symbolsPage = false; rebuildKeyboard()
},
Key("空格", weight = 4f) { onSpace()},
Key("⌫", weight = 1.5f, func = true) { onDelete()},
Key("↵", weight = 1.5f, func = true) { onEnter()}
))
}

// ---------------- 面板 ----------------

private fun panelTitle(area: LinearLayout, title: String) {
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}
val tv = TextView(this).apply {
text = title
textSize = 15f * settings.fontScale
setTypeface(typeface, Typeface.BOLD)
setTextColor(skin().candidateText)
setPadding(dp(14f), dp(10f), dp(14f), dp(6f))
}
row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
val back = TextView(this).apply {
text = if (panel == Panel.CANDIDATES) "∧ 收起" else "返回键盘"
textSize = 14f * settings.fontScale
setTextColor(skin().accent)
gravity = Gravity.CENTER
setPadding(dp(14f), dp(10f), dp(14f), dp(6f))
isClickable = true
setOnClickListener { panel = Panel.NONE; rebuildKeyboard(); rebuildCandidates()}
}
row.addView(back)
area.addView(row, matchWrap())
}

private fun gridButtons(
area: LinearLayout,
items: List<Pair<String, () -> Unit>>,
columns: Int = 4,
heightDp: Float = 52f
) {
val scroll = ScrollView(this)
val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL}
items.chunked(columns).forEach { chunk ->
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}
chunk.forEach { (label, action) ->
val btn = TextView(this).apply {
text = label
// 图标+文字两行（工具箱）或单行短标签；绝不竖排断行挤成一团
textSize = (when {
label.contains("\n") -> 13f
label.length > 6 -> 13f
label.length > 4 -> 14f
else -> 15f
}) * settings.fontScale
setTextColor(skin().keyText)
gravity = Gravity.CENTER
maxLines = 2
setSingleLine(false)
ellipsize = android.text.TextUtils.TruncateAt.END
includeFontPadding = false
setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
background = pressedBackground(skin().keyBg, dp(10f).toFloat())
isClickable = true
contentDescription = label
setOnClickListener { feedback(); action()}
val lp = LinearLayout.LayoutParams(0, dp(heightDp), 1f)
lp.setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
layoutParams = lp
}
row.addView(btn)
}
repeat(columns - chunk.size) {
row.addView(View(this), LinearLayout.LayoutParams(0, dp(heightDp), 1f))
}
container.addView(row, matchWrap())
}
scroll.addView(container)
area.addView(scroll, LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp * 4 + 24)
))
}

private fun buildToolbox(area: LinearLayout) {
panelTitle(area, "工具箱")
// 项目顺序由 DropdownLogic.TOOLBOX_LABELS 定（更多设置在最后），
// 动态状态（抬高数值/单手/夜间/繁体/皮肤名）拼在标签后面显示。
val actions = mapOf<String, Pair<String, () -> Unit>>(
"键盘调节" to ("键盘调节" to { panel = Panel.ADJUST; rebuildKeyboard()}),
"抬高" to ("抬高 ${settings.raiseDp}" to {
settings.raiseDp = when (settings.raiseDp) {
0 -> 14; 14 -> 28; 28 -> 42; else -> 0
}
store.saveSettings(settings); rebuildAll()
}),
"按键反馈" to ("按键反馈" to { panel = Panel.MORE; rebuildKeyboard()}),
"单手" to ("单手 ${when (settings.oneHand) { 1 -> "左"; 2 -> "右"; else -> "关"}}" to {
settings.oneHand = (settings.oneHand + 1) % 3
store.saveSettings(settings); rebuildAll()
}),
"夜间" to ("夜间 ${if (settings.nightMode) "开" else "关"}" to {
settings.nightMode = !settings.nightMode
store.saveSettings(settings); rebuildAll()
}),
"繁体" to ("繁体 ${if (settings.traditional) "开" else "关"}" to {
settings.traditional = !settings.traditional
store.saveSettings(settings); rebuildKeyboard()
}),
"皮肤" to ("皮肤 ${Skins.ALL[settings.skin.coerceIn(0, Skins.ALL.size - 1)].name}" to {
settings.skin = (settings.skin + 1) % Skins.ALL.size
settings.nightMode = false
store.saveSettings(settings); rebuildAll()
}),
"定制工具栏" to ("定制工具栏" to { panel = Panel.TOOLBAR_CUSTOM; rebuildKeyboard()}),
"帮助与反馈" to ("帮助与反馈" to { openMain()}),
"更多设置" to ("更多设置" to { panel = Panel.MORE; rebuildKeyboard()})
)
val icons = mapOf(
"键盘调节" to "⌨️", "抬高" to "⬆️", "按键反馈" to "🔔", "单手" to "🤚",
"夜间" to "🌙", "繁体" to "繁", "皮肤" to "🎨", "定制工具栏" to "🧰",
"帮助与反馈" to "💡", "更多设置" to "⚙️"
)
val items = DropdownLogic.TOOLBOX_LABELS.mapNotNull { label ->
actions[label]?.let { (text, action) ->
"${icons[label] ?: "•"}\n$text" to action
}
}
gridButtons(area, items, columns = 4, heightDp = 64f)
}

private fun buildAdjustPanel(area: LinearLayout) {
panelTitle(area, "键盘调节")
val items = listOf<Pair<String, () -> Unit>>(
"高度 −" to {
settings.keyHeightScale =
(settings.keyHeightScale - 0.1f).coerceAtLeast(0.7f)
store.saveSettings(settings); rebuildAll()
},
"高度 +" to {
settings.keyHeightScale =
(settings.keyHeightScale + 0.1f).coerceAtMost(1.5f)
store.saveSettings(settings); rebuildAll()
},
"字体 −" to {
settings.fontScale = (settings.fontScale - 0.1f).coerceAtLeast(0.8f)
store.saveSettings(settings); rebuildAll()
},
"字体 +" to {
settings.fontScale = (settings.fontScale + 0.1f).coerceAtMost(1.4f)
store.saveSettings(settings); rebuildAll()
},
"抬高 −" to {
settings.raiseDp = (settings.raiseDp - 7).coerceAtLeast(0)
store.saveSettings(settings); rebuildAll()
},
"抬高 +" to {
settings.raiseDp = (settings.raiseDp + 7).coerceAtMost(56)
store.saveSettings(settings); rebuildAll()
},
"恢复默认" to {
settings.keyHeightScale = 1f; settings.fontScale = 1f; settings.raiseDp = 0
store.saveSettings(settings); rebuildAll()
}
)
gridButtons(area, items, columns = 4)
}

private fun buildMorePanel(area: LinearLayout) {
panelTitle(area, "更多设置")
fun toggle(label: String, value: Boolean, flip: () -> Unit) =
"$label ${if (value) "开" else "关"}" to {
flip(); store.saveSettings(settings); rebuildAll()
}
val f = settings.fuzzy
val items = listOf(
toggle("按键音效", settings.sound) { settings.sound =!settings.sound},
toggle("振动反馈", settings.vibrate) { settings.vibrate =!settings.vibrate},
toggle("无痕模式", settings.incognito) {
settings.incognito =!settings.incognito
},
toggle("按应用记语言", settings.rememberLangPerApp) {
settings.rememberLangPerApp =!settings.rememberLangPerApp
},
toggle("模糊 zh/z", f.zhZ) { settings.fuzzy = f.copy(zhZ =!f.zhZ)},
toggle("模糊 ch/c", f.chC) { settings.fuzzy = f.copy(chC =!f.chC)},
toggle("模糊 sh/s", f.shS) { settings.fuzzy = f.copy(shS =!f.shS)},
toggle("模糊 n/l", f.nL) { settings.fuzzy = f.copy(nL =!f.nL)},
toggle("模糊 in/ing", f.inIng) { settings.fuzzy = f.copy(inIng =!f.inIng)},
toggle("模糊 en/eng", f.enEng) { settings.fuzzy = f.copy(enEng =!f.enEng)},
toggle("模糊 an/ang", f.anAng) { settings.fuzzy = f.copy(anAng =!f.anAng)},
toggle("模糊 f/h", f.fH) { settings.fuzzy = f.copy(fH =!f.fH)},
"打开舒写设置" to { openMain()}
)
gridButtons(area, items, columns = 2, heightDp = 52f)
}

private fun buildToolbarCustomPanel(area: LinearLayout) {
panelTitle(area, "定制工具栏（点选开关）")
val names = mapOf(
"toolbox" to "工具箱", "phrases" to "常用语", "emoji" to "表情",
"keyboard" to "键盘选择",
"lang" to "语言", "mode" to "九键/全键", "clipboard" to "剪贴板",
"symbols" to "符号", "settings" to "设置"
)
val items = Settings.ALL_TOOLBAR.map { id ->
val on = id in settings.toolbarItems
"${if (on) "✓" else "○"} ${names[id]}" to {
settings.toolbarItems = if (on) {
settings.toolbarItems.filter { it!= id}
} else {
// 保持 ALL_TOOLBAR 顺序，表情始终在常用语旁
Settings.ALL_TOOLBAR.filter { it in settings.toolbarItems || it == id}
}
if (settings.toolbarItems.isEmpty()) {
settings.toolbarItems = listOf("toolbox")
}
store.saveSettings(settings)
rebuildAll()
}
}
gridButtons(area, items, columns = 4)
}

/**
 * 键盘选择面板（工具栏 ⌨ 入口）：网格图标+文字，当前项高亮。
 * 未实现的键盘（手写/笔画/五笔/双拼）如实标「即将推出」，
 * 点按只提示、不假装可用——不把没做好的东西摆成能用的样子。
 */
private fun buildKeyboardsPanel(area: LinearLayout) {
panelTitle(area, "键盘选择")
val icons = mapOf(
KeyboardChoice.PINYIN_NINE to "▦",
KeyboardChoice.PINYIN_FULL to "⌨",
KeyboardChoice.ENGLISH_FULL to "EN",
KeyboardChoice.MULTILINGUAL to "🌐",
KeyboardChoice.HANDWRITING_HALF to "✍",
KeyboardChoice.HANDWRITING_FULL to "✎",
KeyboardChoice.STROKE to "丶",
KeyboardChoice.WUBI to "五",
KeyboardChoice.SHUANGPIN to "双"
)
val current = KeyboardSelect.currentChoice(settings.lang, settings.keyboardMode)
KeyboardChoice.entries.chunked(3).forEach { chunk ->
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
chunk.forEach { choice ->
val selected = choice == current && choice.implemented
val label = if (choice.implemented) {
"${icons[choice]}\n${choice.label}"
} else {
"${icons[choice]}\n${choice.label}\n即将推出"
}
val btn = TextView(this).apply {
text = label
textSize = 15f * settings.fontScale
setLineSpacing(0f, 1.15f)
if (selected) setTypeface(typeface, Typeface.BOLD)
setTextColor(
when {
selected -> Color.WHITE
choice.implemented -> skin().keyText
else -> skin().toolbarText
}
)
gravity = Gravity.CENTER
includeFontPadding = false
background = pressedBackground(
if (selected) skin().accent else skin().keyBg, dp(12f).toFloat()
)
isClickable = true
contentDescription = choice.label +
if (selected) "，当前键盘" else if (!choice.implemented) "，即将推出" else ""
setOnClickListener {
feedback()
val selection = KeyboardSelect.resolve(choice, settings.keyboardMode)
if (selection == null) {
Toast.makeText(
this@ShuxieImeService,
"「${choice.label}」即将推出，敬请期待",
Toast.LENGTH_SHORT
).show()
} else if (selection.openLanguagePanel) {
panel = Panel.LANG
rebuildKeyboard()
} else {
commitComposingRaw()
settings.lang = selection.lang
settings.keyboardMode = selection.mode
settings.lastForeignLang = LangSwitch.lastForeignAfterSelect(
selection.lang, settings.lastForeignLang
)
store.saveSettings(settings)
if (settings.rememberLangPerApp) {
store.rememberLangForApp(currentPackage, selection.lang)
}
panel = Panel.NONE
symbolsPage = false
rebuildAll()
}
}
val lp = LinearLayout.LayoutParams(0, dp(84f), 1f)
lp.setMargins(dp(4f), dp(4f), dp(4f), dp(4f))
layoutParams = lp
}
row.addView(btn)
}
repeat(3 - chunk.size) {
row.addView(View(this), LinearLayout.LayoutParams(0, dp(84f), 1f))
}
area.addView(row, matchWrap())
}
}

private fun buildLangPanel(area: LinearLayout) {
panelTitle(area, "语言与键盘")
fun sectionLabel(text: String) {
area.addView(TextView(this).apply {
this.text = text
textSize = 14f * settings.fontScale
setTextColor(skin().toolbarText)
setPadding(dp(14f), dp(6f), dp(14f), dp(1f))
}, matchWrap())
}
fun bigButton(label: String, selected: Boolean, action: () -> Unit): TextView =
TextView(this).apply {
text = if (selected) "✓ $label" else label
textSize = 18f * settings.fontScale
if (selected) setTypeface(typeface, Typeface.BOLD)
setTextColor(if (selected) Color.WHITE else skin().keyText)
gravity = Gravity.CENTER
includeFontPadding = false
background = pressedBackground(
if (selected) skin().accent else skin().keyBg, dp(12f).toFloat()
)
isClickable = true
contentDescription = label + if (selected) "，当前" else ""
setOnClickListener { feedback(); action() }
val lp = LinearLayout.LayoutParams(0, dp(54f), 1f)
lp.setMargins(dp(4f), dp(3f), dp(4f), dp(3f))
layoutParams = lp
}
fun buttonRow(buttons: List<TextView>) {
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
buttons.forEach { row.addView(it) }
area.addView(row, matchWrap())
}
sectionLabel("语言（点选即切换；选的外语会成为中/英键互切对象）")
val langNames = mapOf(
Lang.ZH to "中文拼音", Lang.EN to "English", Lang.DE to "Deutsch",
Lang.JA to "日本語", Lang.KO to "한국어"
)
val langButtons = LangSwitch.panelLanguages.map { lang ->
bigButton(langNames[lang] ?: lang.label, settings.lang == lang) { setLang(lang) }
}
buttonRow(langButtons.take(3))
buttonRow(langButtons.drop(3) + listOf(bigButton("中/英互切", false) { toggleLang() }))
sectionLabel("中文键盘类型")
buttonRow(LangSwitch.panelModes.map { mode ->
bigButton(
if (mode == KeyboardMode.NINE) "九键" else "全键",
settings.keyboardMode == mode
) { setKeyboardMode(mode) }
})
area.addView(TextView(this).apply {
text = "小提示：点按键盘上的中/英键，一下在中文和上次外语间切换；长按打开本面板。"
textSize = 14f * settings.fontScale
setTextColor(skin().toolbarText)
setPadding(dp(14f), dp(8f), dp(14f), dp(10f))
}, matchWrap())
}

private fun buildPhrasesPanel(area: LinearLayout) {
panelTitle(area, "常用语 · 剪贴板")
// 剪贴板分类标签（搜狗式）：全部/网址/电话/邮箱/地址 + 编辑入口
val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
for (cat in listOf("全部", "网址", "电话", "邮箱", "地址")) {
val selected = cat == clipCategory
tabRow.addView(TextView(this).apply {
text = cat
textSize = 14f * settings.fontScale
if (selected) setTypeface(typeface, Typeface.BOLD)
setTextColor(if (selected) Color.WHITE else skin().toolbarText)
gravity = Gravity.CENTER
includeFontPadding = false
background = pressedBackground(
if (selected) skin().accent else skin().funcKeyBg, dp(14f).toFloat()
)
isClickable = true
contentDescription = "剪贴板分类 $cat"
setOnClickListener { feedback(); clipCategory = cat; rebuildKeyboard() }
}, LinearLayout.LayoutParams(0, dp(36f), 1f).apply {
setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
})
}
tabRow.addView(TextView(this).apply {
text = "✏️ 编辑"
textSize = 14f * settings.fontScale
setTextColor(skin().accent)
gravity = Gravity.CENTER
includeFontPadding = false
isClickable = true
contentDescription = "编辑常用语与剪贴板"
setOnClickListener { feedback(); openMain() }
}, LinearLayout.LayoutParams(0, dp(36f), 1.2f).apply {
setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
})
area.addView(tabRow, matchWrap())
val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}

fun column(title: String, rows: List<Pair<String, () -> Unit>>,
longPress: ((String) -> Unit)? = null): LinearLayout {
val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL}
col.addView(TextView(this).apply {
text = title
textSize = 14f * settings.fontScale
setTextColor(skin().toolbarText)
setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
})
val scroll = ScrollView(this)
val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL}
if (rows.isEmpty()) {
inner.addView(TextView(this).apply {
text = "暂无"
textSize = 14f
setTextColor(skin().toolbarText)
setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
})
}
rows.forEach { (label, action) ->
inner.addView(TextView(this).apply {
text = label
textSize = 15f * settings.fontScale
setTextColor(skin().keyText)
maxLines = 2
ellipsize = android.text.TextUtils.TruncateAt.END
setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
background = GradientDrawable().apply {
cornerRadius = dp(8f).toFloat()
setColor(skin().keyBg)
}
isClickable = true
contentDescription = label
setOnClickListener { feedback(); action()}
if (longPress!= null) {
setOnLongClickListener { longPress(label); true}
}
val lp = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT,
ViewGroup.LayoutParams.WRAP_CONTENT
)
lp.setMargins(dp(4f), dp(3f), dp(4f), dp(3f))
layoutParams = lp
})
}
scroll.addView(inner)
col.addView(scroll, LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, dp(220f)
))
return col
}

val phraseRows = store.phrases().map { phrase ->
phrase.text to {
commitComposingRaw()
commitText(phrase.text)
panel = Panel.NONE
rebuildKeyboard()
}
}
val clipRows = store.clipboard().filter { clip ->
when (clipCategory) {
"网址" -> clip.text.contains("http") || clip.text.contains("www.")
"电话" -> clip.text.count { it.isDigit() } >= 7 &&
clip.text.all { it.isDigit() || it in "+-() " }
"邮箱" -> clip.text.contains("@") && clip.text.contains(".")
"地址" -> listOf("省", "市", "区", "路", "街", "号", "栋", "室")
.count { clip.text.contains(it) } >= 2
else -> true
}
}.map { clip ->
(if (clip.pinned) "📌 " else "") + clip.text to {
commitComposingRaw()
commitText(clip.text)
panel = Panel.NONE
rebuildKeyboard()
}
}
columns.addView(
column("常用语", phraseRows),
LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
)
columns.addView(
column("剪贴板（长按固定/删除）", clipRows) { label ->
val text = label.removePrefix("📌 ")
android.app.AlertDialog.Builder(this)
.setTitle(text.take(30))
.setItems(arrayOf("固定/取消固定", "删除")) { _, which ->
if (which == 0) store.togglePinClip(text) else store.removeClip(text)
rebuildKeyboard()
}
.show()
},
LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
)
area.addView(columns, matchWrap())
}

private fun buildEmojiPanel(area: LinearLayout) {
panelTitle(area, "表情")
val recent = store.recentEmoji()
val categories = buildList {
if (recent.isNotEmpty()) add(EmojiData.Category("最近", recent))
addAll(EmojiData.categories)
}
if (categories.none { it.label == emojiCategory }) {
emojiCategory = categories.first().label
}
// 分类标签行：横滑切换，当前分类强调色高亮
val tabScroll = HorizontalScrollView(this).apply {
isHorizontalScrollBarEnabled = false
}
val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
for (cat in categories) {
val selected = cat.label == emojiCategory
tabRow.addView(TextView(this).apply {
text = cat.label
textSize = 14f * settings.fontScale
if (selected) setTypeface(typeface, Typeface.BOLD)
setTextColor(if (selected) Color.WHITE else skin().toolbarText)
gravity = Gravity.CENTER
includeFontPadding = false
setPadding(dp(14f), 0, dp(14f), 0)
background = pressedBackground(
if (selected) skin().accent else skin().funcKeyBg, dp(14f).toFloat()
)
isClickable = true
contentDescription = "表情分类 ${cat.label}"
setOnClickListener {
feedback(); emojiCategory = cat.label; rebuildKeyboard()
}
val lp = LinearLayout.LayoutParams(
ViewGroup.LayoutParams.WRAP_CONTENT, dp(36f)
)
lp.setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
layoutParams = lp
})
}
tabScroll.addView(tabRow)
area.addView(tabScroll, matchWrap())
val current = categories.first { it.label == emojiCategory }
val items = current.items.map { emoji ->
emoji to {
commitComposingRaw()
commitText(emoji)
if (!settings.incognito) store.addRecentEmoji(emoji)
}
}
// 颜文字较宽，用 4 列；普通表情 8 列网格滚动
gridButtons(
area, items,
columns = if (current.label == "颜文字") 4 else 8,
heightDp = 48f
)
}

private fun buildSymbolsPanel(area: LinearLayout) {
panelTitle(area, "符号")
val symbols = "，。？！、；：「」『』（）《》“”‘’@#￥%…—～·+-=*/\\|<>_^$€£¥§©®™°℃℉㎡㎏"
val items = symbols.map { ch ->
ch.toString() to { onPunctuation(ch.toString())}
}
gridButtons(area, items, columns = 8, heightDp = 48f)
}


// ---------------- 语音输入 ----------------

/**
 * 语音输入：系统 SpeechRecognizer，优先离线（EXTRA_PREFER_OFFLINE），
 * 中文优先、跟随当前语言。入口：长按空格（主）、工具栏 🎤（第二）。
 * 权限只在触发语音时检查；没权限跳主界面申请，不崩溃。
 */
private fun startVoice() {
feedback()
if (voiceListening) {
stopVoice(commitPartial = true)
return
}
if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
PackageManager.PERMISSION_GRANTED
) {
Toast.makeText(this, "语音输入需要麦克风权限，请在舒写里允许", Toast.LENGTH_LONG).show()
startActivity(
Intent(this, MainActivity::class.java)
.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
.putExtra("request_mic", true)
)
return
}
if (!SpeechRecognizer.isRecognitionAvailable(this)) {
Toast.makeText(
this, "这台设备没有可用的语音识别服务", Toast.LENGTH_LONG
).show()
return
}
commitComposingRaw()
voicePartial = ""
voiceStatus = "正在听…说完点「完成」，或再长按空格结束"
voiceStartedAt = System.currentTimeMillis()
panel = Panel.VOICE
rebuildKeyboard()
rebuildCandidates()
val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(this)
.also { speechRecognizer = it }
recognizer.setRecognitionListener(object : RecognitionListener {
override fun onReadyForSpeech(params: Bundle?) {
voiceListening = true
}
override fun onBeginningOfSpeech() {
voiceStatus = "正在听…"
if (panel == Panel.VOICE) rebuildKeyboard()
}
override fun onRmsChanged(rmsdB: Float) {
if (panel == Panel.VOICE) rebuildKeyboard()
}
override fun onBufferReceived(buffer: ByteArray?) {}
override fun onEndOfSpeech() {
voiceStatus = "识别中…"
if (panel == Panel.VOICE) rebuildKeyboard()
}
override fun onError(error: Int) {
voiceListening = false
val msg = VoiceLogic.errorMessage(error)
if (voicePartial.isNotBlank() &&
(error == SpeechRecognizer.ERROR_NO_MATCH ||
error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
) {
commitText(voicePartial)
voicePartial = ""
}
Toast.makeText(this@ShuxieImeService, msg, Toast.LENGTH_LONG).show()
panel = Panel.NONE
rebuildKeyboard()
rebuildCandidates()
}
override fun onResults(results: Bundle?) {
voiceListening = false
val text = results
?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
?.firstOrNull().orEmpty()
if (text.isNotBlank()) commitText(text)
voicePartial = ""
panel = Panel.NONE
rebuildKeyboard()
rebuildCandidates()
}
override fun onPartialResults(partialResults: Bundle?) {
voicePartial = partialResults
?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
?.firstOrNull().orEmpty()
if (panel == Panel.VOICE) rebuildKeyboard()
}
override fun onEvent(eventType: Int, params: Bundle?) {}
})
val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
putExtra(
RecognizerIntent.EXTRA_LANGUAGE_MODEL,
RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
)
putExtra(
RecognizerIntent.EXTRA_LANGUAGE,
VoiceLogic.languageTag(settings.lang.name)
)
putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
}
try {
recognizer.startListening(intent)
voiceListening = true
} catch (e: Exception) {
voiceListening = false
Toast.makeText(this, "语音识别启动失败：${e.message}", Toast.LENGTH_LONG).show()
panel = Panel.NONE
rebuildKeyboard()
rebuildCandidates()
}
}

private fun stopVoice(commitPartial: Boolean) {
try {
speechRecognizer?.stopListening()
} catch (e: Exception) {
// 识别器已停，忽略
}
voiceListening = false
if (commitPartial && voicePartial.isNotBlank()) {
commitText(voicePartial)
}
voicePartial = ""
panel = Panel.NONE
rebuildKeyboard()
rebuildCandidates()
}

private fun cancelVoice() {
try {
speechRecognizer?.cancel()
} catch (e: Exception) {
// 识别器已停，忽略
}
voiceListening = false
voicePartial = ""
panel = Panel.NONE
rebuildKeyboard()
rebuildCandidates()
}

private fun buildVoicePanel(area: LinearLayout) {
panelTitle(area, "语音输入")
val elapsed = ((System.currentTimeMillis() - voiceStartedAt) / 1000)
.coerceAtLeast(0)
val dots = "●".repeat(((elapsed % 3) + 1).toInt())
val status = TextView(this).apply {
text = "🎤 $voiceStatus $dots"
textSize = 16f * settings.fontScale
setTextColor(skin().candidateText)
gravity = Gravity.CENTER
setPadding(dp(16f), dp(18f), dp(16f), dp(6f))
}
area.addView(status, matchWrap())
val partial = TextView(this).apply {
text = voicePartial.ifBlank { "（识别文字会出现在这里）" }
textSize = 18f * settings.fontScale
setTextColor(
if (voicePartial.isBlank()) skin().toolbarText else skin().accent
)
gravity = Gravity.CENTER
setPadding(dp(16f), dp(6f), dp(16f), dp(18f))
}
area.addView(partial, matchWrap())
val items = listOf<Pair<String, () -> Unit>>(
"完成" to { stopVoice(commitPartial = true) },
"取消" to { cancelVoice() }
)
gridButtons(area, items, columns = 2, heightDp = 56f)
}

private fun buildCandidatesPanel(area: LinearLayout) {
panelTitle(area, "全部候选（长按置顶/降权/删词）")
val scroll = ScrollView(this)
val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL}
candidates.chunked(5).forEach { chunk ->
val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}
chunk.forEach { cand ->
row.addView(TextView(this).apply {
text = cand.word
textSize = 17f * settings.fontScale
setTextColor(skin().candidateText)
gravity = Gravity.CENTER
background = GradientDrawable().apply {
cornerRadius = dp(8f).toFloat()
setColor(skin().keyBg)
}
isClickable = true
contentDescription = "候选 ${cand.word}"
setOnClickListener { pickCandidate(cand)}
setOnLongClickListener { candidateMenu(cand); true}
val lp = LinearLayout.LayoutParams(0, dp(52f), 1f)
lp.setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
layoutParams = lp
})
}
repeat(5 - chunk.size) {
row.addView(View(this), LinearLayout.LayoutParams(0, dp(52f), 1f))
}
container.addView(row, matchWrap())
}
scroll.addView(container)
area.addView(scroll, LinearLayout.LayoutParams(
ViewGroup.LayoutParams.MATCH_PARENT, dp(232f)
))
}

}
