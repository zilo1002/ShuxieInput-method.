package com.zilo1002.shuxie.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs
import android.view.Choreographer
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.widget.ImageView
import android.widget.PopupWindow
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.widget.SeekBar
import android.widget.TextView
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Toast
import com.zilo1002.shuxie.MainActivity
import com.zilo1002.shuxie.R
import com.zilo1002.shuxie.data.EmojiData
import com.zilo1002.shuxie.data.KeyboardChoice
import com.zilo1002.shuxie.data.KeyboardMode
import com.zilo1002.shuxie.data.KeyboardSelect
import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.data.LangSwitch
import com.zilo1002.shuxie.data.Settings
import com.zilo1002.shuxie.data.Store
import com.zilo1002.shuxie.engine.Candidate
import com.zilo1002.shuxie.engine.CandidatePaging
import com.zilo1002.shuxie.engine.ComposingEdit
import com.zilo1002.shuxie.engine.ForeignSpell
import com.zilo1002.shuxie.engine.FullSlideOptions
import com.zilo1002.shuxie.engine.ComposingCommit
import com.zilo1002.shuxie.engine.Hangul
import com.zilo1002.shuxie.engine.Kana
import com.zilo1002.shuxie.engine.HandwritingData
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.engine.Shuangpin
import com.zilo1002.shuxie.engine.StrokeDict
import com.zilo1002.shuxie.engine.WubiDict
import com.zilo1002.shuxie.engine.PinyinEngine
import com.zilo1002.shuxie.engine.S2T
import com.zilo1002.shuxie.engine.TraditionalOutput
import com.zilo1002.shuxie.engine.AssociationLogic
import com.zilo1002.shuxie.engine.SeparatorInput
import com.zilo1002.shuxie.engine.T9Filter
import com.zilo1002.shuxie.engine.T9Input
import com.zilo1002.shuxie.engine.T9LongPress
import com.zilo1002.shuxie.engine.WordSuggester
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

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

    // 皮肤背景媒体层（图片/视频），挂在根布局最下层；mediaBgActive 时键盘区底色放透明透出背景
    private var bgFrame: FrameLayout? = null
    private var bgImageView: ImageView? = null
    private var bgVideoView: LoopSegmentView? = null
    // 背景毛玻璃乳白罩：盖在媒体上、键盘本体下；系统实时模糊另由 RenderEffect 做（见 applyBgEffects）
    private var bgFrostView: View? = null
    private var appliedBgKey: String = ""
    private var bgFallbackNotified: Boolean = false
    private var mediaBgActive: Boolean = false
    // 背景生效解析（SkinBgResolve 单一口径，与 App 预览同源）：栏底色透明只看这里
    // 配置的 kind、不等图片异步解码完成——0.1.3.4 真机「首次打开没背景、
    // 开工具箱绕一圈才显示」就是旧口径先按纯色建栏、解码回来没人改透明
    private var bgEffective: SkinBgResolve.Effective =
        SkinBgResolve.Effective(SkinBgResolve.Kind.NONE)
    // 上次整盘重建时的皮肤/布局签名：App 里改完设置下次打开键盘签名变了就整盘重建，
    // 按键色/透明度/毛玻璃/裁剪/字体/键盘类型立刻与预览一致；没变不重建保速度
    private var lastSkinSignature: String = ""
    // 切 App 自动收键盘：输入结束记会话、延时后判定（FinishHideDecider）
    private val finishHideSession = FinishHideDecider.Session()
    private var pendingHideRunnable: Runnable? = null
    // 上次已知屏幕方向（0=未定）：旋屏时与新方向比对，变了只重建布局适配，
    // 键盘保持打开（0.1.3.7 按错误口径加的旋屏收键盘已撤销）
    private var lastOrientation: Int = 0
    // 三键导航安全区：系统导航 inset 大于手势细条时补到根底部，手势导航不加高
    private var navBottomInsetPx: Int = 0

    // 长按滑动选单键候选条的状态（显示在候选栏位置，手指滑到哪项松手选哪项）
    private var slideOptions: List<String> = emptyList()
    private var slideHighlight: Int = -1
    private var slidePick: ((String) -> Unit)? = null
    private val slideOptionViews = mutableListOf<TextView>()

    // 组字状态
    private var composing = ""            // 拼音/罗马字/英文词/九键数字（双拼存解码后全拼，五笔/笔画存码）
    private var shuangpinRaw = ""        // 双拼原始两键码，与 composing 同步维护
    private var hangulState = Hangul.State()
    private var candidates: List<Candidate> = emptyList()
    private var shiftOn = false
    private var capsLock = false
    // 中文联想（0.1.3.4）：最近一次上屏的中文词接续词（简体原文存，显示时跟随繁体开关）
    private var associationWords: List<String> = emptyList()
    // 游戏小键盘拖拽把手状态（偏移只记内存，切应用整窗收起时随窗口销毁）
    private var miniOffsetXPx = 0
    private var miniOffsetYPx = 0
    private var miniDragStartX = 0f
    private var miniDragStartY = 0f
    private var miniDragBaseX = 0
    private var miniDragBaseY = 0
    private var miniDragging = false
    // 当前宿主是否声明游戏类别（每个输入会话在 onStartInput 重算，见 detectHostIsGame）
    private var hostIsGame: Boolean = false
    // 小键盘 pill「展开」临时挂起（本会话内回普通全宽键盘；新输入会话自动复位）
    private var miniSuspended: Boolean = false
    private var shiftLayoutKey = ""
    private var symbolsPage = false
    private var symbolCategory = 0
    private var symbolPageIndex = 0
    // 符号页签条/网格的活视图引用：点分类只就地刷新高亮与网格内容，
    // 页签条本体（HorizontalScrollView）不重建、滚动位置一点不动
    private var symbolTabViews: List<TextView> = emptyList()
    private var symbolGridView: LinearLayout? = null
    private var symbolGridScrollView: ScrollView? = null
    // 页签条横滑位置（px）：整页重建路径（进符号页/旋屏）按此恢复，
    // 不回最前闪一下；点分类的就地刷新路径本来就不碰滚动位置
    private var symbolTabsScrollX: Int = 0
    private var numericMode = false
    private var numericPage = false
    private var sensitiveField = false
    private var noSuggestions = false
    private var currentPackage: String? = null
    private var panel: Panel = Panel.NONE
    private var emojiCategory: String = "笑脸"
    // 表情页签条横滑位置（px）：点分类整页重建后按此恢复到原位，不跳回最前
    private var emojiTabsScrollX: Int = 0
    private var clipCategory: String = "全部"
    // 快捷翻译细条模式状态（0.1.3.0 按视频重做）：源文只进细条输入框，
    // 译文以组字形式实时显示在宿主输入框；切换语言对/键盘/语言不丢源文
    private var translateMode = false
    private var translateSourceText = ""
    private var translatePreviewText = ""
    private var translatePreviewFor = ""
    private var translateBusy = false
    private var translateSyncing = false
    private var translateSession = 0
    private var translateStripRow: LinearLayout? = null
    private var translatePairView: TextView? = null
    private var translateField: EditText? = null
    private var translateClearView: TextView? = null
    private var translateSpinner: ProgressBar? = null
    private var translateActionView: TextView? = null
    private var translatePairPopup: PopupWindow? = null
    // 组字拼音点选编辑：选中的音节段与「首字替换」标记
    private var editSegment: ComposingEdit.Segment? = null
    private var editFresh: Boolean = false
    // 语音识别状态
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceListening: Boolean = false
    private var voicePartial: String = ""
    private var voiceStatus: String = ""
    private var voiceStartedAt: Long = 0L
    // 语音会话代数：每次开始/结束/取消/出错自增，迟到回调凭代数判定丢弃，
    // 防止「完成」后临时文字与最终结果重复上屏、取消后结果窜进新输入框
    private var voiceSession: Int = 0
    private var voiceFinishing: Boolean = false
    private var voiceRetriedOnline: Boolean = false
    private var voiceUsedOnDevice: Boolean = false
    private var voiceLevel: Int = 0
    private var voiceStatusView: TextView? = null
    private var voicePartialView: TextView? = null
    private var voiceMeterView: TextView? = null
    private val voiceHandler = Handler(Looper.getMainLooper())

    // 九键音节筛选锁定与分词隔断（组字状态的一部分，清空组字时一并清）
    private var lockedSyllables: List<String> = emptyList()
    private var nineSeparators: Set<Int> = emptySet()

    // 键盘调节实时预览：打开面板时记原值，取消恢复、松手保存
    private var adjustOriginal: AdjustLogic.Snapshot? = null
    private var adjustPreviewArea: LinearLayout? = null
    private var adjustPreviewSnapshot: AdjustLogic.Snapshot? = null
    private var adjustPreviewScheduled = false
    // 打字热路径缓存：系统服务/振动效果/候选词条控件/气泡窗口都复用，
    // 不在每次按键时重新创建（反复建控件与窗口是掉帧来源）
    private var vibratorCached: Vibrator? = null
    private var audioManagerCached: AudioManager? = null
    private var vibrateEffectCached: VibrationEffect? = null
    private val candidatePool = ArrayList<TextView>()
    /** 候选栏展开图标视图：展开/收起就地翻转它，不再全量重建候选栏 */
    private var expandIconView: ImageView? = null
    private var bubbleContent: TextView? = null

    // 组字时需要局部刷新的键（左列音节筛选、1/分词键、全键分词键），
    // 避免每按一键重建整个键盘（卡顿来源）
    private var nineLeftColumn: LinearLayout? = null
    // 左列滚动记忆：同一锁定状态内打字重建不跳滚动位置（实机反馈乱跳）；
    // 按锁定内容（不只数量）判定——数量相同但内容变的瞬间是用户操作过
    private var nineLeftLockKey: String = ""
    // 当前手写板的引用：选字/切走/切回/空格回车后统一清笔迹
    private var handwritingPad: HandwritingPad? = null
    private var handwritingStripRow: LinearLayout? = null
    private var nineOneKey: View? = null
    private var fullShiftKey: View? = null
    private var bubblePopup: PopupWindow? = null
    private var bubbleDismiss: Runnable? = null

    private enum class Panel {
        NONE, TOOLBOX, PHRASES, EMOJI, SYMBOLS, CANDIDATES, ADJUST, VOICE,
        TOOLBAR_CUSTOM, MORE, LANG, KEYBOARDS, CUSTOM_SKIN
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
                    assets.open("cedict.tsv"),
                    assets.open("unihan.tsv")
                )
                lexicon = lex
                engine = PinyinEngine(lex, store)
                Shuangpin.syllables = lex.syllables
                StrokeDict.load(this@ShuxieImeService)
                WubiDict.load(this@ShuxieImeService)
                HandwritingData.load(this@ShuxieImeService)
                enWords = WordSuggester.load(assets.open("words-en.tsv"))
                deWords = WordSuggester.load(assets.open("words-de.tsv"))
                s2t = S2T.load(assets.open("s2t.txt").bufferedReader().readText())
                handler.post {
                    // 词库刚就绪：若启动窗口期已有人首打（组字缓冲里已有数字码），
                    // 立刻按真引擎重算并把正确拼音推给宿主组字区，不留旧数字串
                    if (composing.isNotEmpty()) {
                        associationWords = emptyList()
                        updateComposing()
                    } else {
                        refreshCandidates()
                    }
                    rebuildKeyboard()
                }
            } catch (e: Exception) {
                handler.post {
                    Toast.makeText(this, "舒写词库加载失败：${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        voiceSession++
        voiceFinishing = false
        speechRecognizer?.destroy()
        speechRecognizer = null
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        bgVideoView?.release()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val o = newConfig.orientation
        // 旋屏/切屏：键盘保持打开，不 hideSelf、不关窗。清单 configChanges
        // 声明接管后输入视图不销毁，组字草稿/锁定段/光标/当前页（面板）都在
        // 字段里原样保留；方向真变了只按新方向真实尺寸整盘重建适配
        // （横屏钳高、键位按新宽高重算）。切到别的 App 自动收键盘走输入结束
        // 路径（scheduleFinishHide），与旋屏这条分开、互不冲。
        if (ScreenSwitchDecider.orientationChanged(lastOrientation, o) && root != null) {
            handler.post { if (root != null) rebuildAll() }
        }
        if (o != 0) lastOrientation = o
    }

    /**
     * 切 App 自动收键盘的统一排队（0.1.3.8 真机：「切换应用并没有自动关闭」）。
     * 旧写法只挂在 onFinishInput、且排在组字提交之后，任一环节没走就排不上。
     * 现在输入结束的一组生命周期信号都先调这里排同一凭据：
     * onFinishInputView（最先到）/ onFinishInput / onUnbindInput / onWindowHidden
     * 先到者排上，后到者只是重排同一凭据（removeCallbacks 旧任务），不重复收。
     * 延时到时凭据仍有效（没有新输入框开始）才 requestHideSelf；同 App 内换框时
     * 新框 onStartInput 已递增会话号并撤任务，不误关；切回文本框系统照常打开，
     * onStartInput 再把候选栏刷干净。
     */
    private fun scheduleFinishHide() {
        val token = finishHideSession.onFinish()
        pendingHideRunnable?.let { handler.removeCallbacks(it) }
        val hideTask = Runnable {
            if (finishHideSession.shouldHide(token)) {
                try { requestHideSelf(0) } catch (_: Exception) {}
            }
        }
        pendingHideRunnable = hideTask
        handler.postDelayed(hideTask, FinishHideDecider.HIDE_DELAY_MS)
    }

    override fun onFinishInputView(finishingInputView: Boolean) {
        scheduleFinishHide()
        super.onFinishInputView(finishingInputView)
    }

    override fun onUnbindInput() {
        scheduleFinishHide()
        super.onUnbindInput()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        // 视频背景：键盘重新显示时从暂停处续播（静音循环区间）
        if (mediaBgActive) bgVideoView?.play()
    }

    /** 宿主是否游戏：只认应用清单声明的 GAME 类别（ApplicationInfo.category）。
     * 没有声明的游戏/小游戏/模拟器认不出来，不假装自动识别——那种情况靠用户
     * 手动打开「游戏模式」开关（工具箱/App 输入设置，持久保存）。 */
    private fun detectHostIsGame(pkg: String?): Boolean {
        if (pkg.isNullOrEmpty() || pkg == packageName) return false
        return try {
            packageManager.getApplicationInfo(pkg, 0).category ==
                android.content.pm.ApplicationInfo.CATEGORY_GAME
        } catch (e: Exception) {
            false
        }
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        // 新输入开始：作废上一次输入结束排队的收起（同 App 内换框不被误关）
        finishHideSession.onStart()
        pendingHideRunnable?.let { handler.removeCallbacks(it) }
        pendingHideRunnable = null
        // 上一输入框的语音若还没结束，在新输入框开始前作废，避免迟到结果上屏错位
        if (voiceListening || panel == Panel.VOICE) invalidateVoice()
        settings = store.loadSettings()
        currentPackage = info?.packageName
        hostIsGame = detectHostIsGame(info?.packageName)
        miniSuspended = false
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
        cancelSlideOptions()
        applySkinBackground()
        // 手写板视图在会话间复用：上次没写完/没选的笔迹回来先清掉
        clearHandwritingPad()
        teardownTranslateSession(finishPreview = false)
        panel = Panel.NONE
        resetKbPages()
        // 在 App 里改的皮肤（配色/背景/透明度/毛玻璃/裁剪）、字体缩放、键盘类型：
        // 下次打开键盘签名变了就整盘重建，立刻与预览一致、不用开工具箱绕行；
        // 签名没变不动已建视图，保住打开速度
        val sig = skinSignature()
        if (sig != lastSkinSignature) {
            lastSkinSignature = sig
            if (root != null) rebuildAll()
        } else if (root != null) {
            // 签名没变不动整盘，但候选栏必须重绘：clearComposing 只清字段，
            // 上一输入会话留在栏上的联想/候选 chips 不刷会带进新输入框
            // （联想已随 clearComposing 清空，这里不重绘就还挂在栏上）。
            rebuildCandidates()
        }
    }

    override fun onFinishInput() {
        // 先排收键盘再做组字提交等收尾（旧写法排在提交之后，提交路径异常/
        // 宿主不回调时收键盘永远排不上——真机切 App 没自动关的嫌疑路径）。
        scheduleFinishHide()
        dismissKeyBubble()
        if (voiceListening || panel == Panel.VOICE) invalidateVoice()
        teardownTranslateSession(finishPreview = true)
        cancelSlideOptions()
        bgVideoView?.pause()
        // 失焦：未上屏草稿提交，避免丢字
        commitComposingRaw()
        super.onFinishInput()
    }

    override fun onWindowHidden() {
        // 窗口被隐本身就是「输入结束/切走」信号：兜底排收键盘；延时内有新
        // onStartInput 会撤任务+换凭据，不会误关刚重新打开的键盘。
        scheduleFinishHide()
        dismissKeyBubble()
        teardownTranslateSession(finishPreview = true)
        cancelSlideOptions()
        bgVideoView?.pause()
        commitComposingRaw()
        super.onWindowHidden()
    }

    // ---------------- 视图构建 ----------------

    private fun skin(): Skin =
        // 与 App 预览共用 Skins.effective 单一口径（夜间优先，自定义与按键
        // 透明度/毛玻璃同源套用），预览看到什么样真键盘就是什么样
        Skins.effective(
            settings.skin, settings.nightMode,
            settings.customBg, settings.customKeyBg,
            settings.customKeyText, settings.customAccent,
            settings.skinKeyAlpha, settings.skinKeyFrost
        )
    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    /** 候选栏/工具栏/键盘区底色：有效解析说有背景（图片/视频、非夜间）就放透明
     * 透出背景层，不等图片异步解码完成；无背景纯色底。 */
    private fun barBgColor(): Int =
        if (bgEffective.barTransparent) Color.TRANSPARENT else skin().bg

    private fun isLandscapeNow(): Boolean {
        val c = resources.configuration
        return KeyboardGeometry.isLandscapeDp(
            c.screenWidthDp.toFloat(), c.screenHeightDp.toFloat()
        )
    }

    private fun screenHeightDpNow(): Float =
        resources.configuration.screenHeightDp.toFloat().coerceAtLeast(1f)

    private fun screenWidthDpNow(): Float =
        resources.configuration.screenWidthDp.toFloat().coerceAtLeast(1f)

    /** 根底部 padding：防手势冲突 6dp + 用户抬高 + 三键导航安全区补足。 */
    private fun rootBottomPaddingPx(): Int =
        dp(6f) + dp(settings.raiseDp.toFloat()) + navBottomInsetPx

    /** 解码完成/回退/效果刷新后按当前生效解析补刷三栏底色（首次打开即透出背景的关键）。 */
    private fun refreshBarBackgrounds() {
        val c = barBgColor()
        toolbarRow?.setBackgroundColor(c)
        candidateRow?.setBackgroundColor(c)
        keyboardArea?.setBackgroundColor(c)
    }

    /** 按当前设置 + 文件可用性算背景生效解析（真键盘与 App 预览同一纯逻辑口径）。 */
    private fun computeBgEffective(): SkinBgResolve.Effective {
        val imageFile = if (settings.skinBgImage.isNotEmpty()) {
            SkinBgStore.imageFile(this, settings.skinBgImage) ?: SkinBgStore.existingImage(this)
        } else null
        val videoFile = if (settings.skinBgVideo.isNotEmpty()) {
            SkinBgStore.videoFile(this, settings.skinBgVideo) ?: SkinBgStore.existingVideo(this)
        } else null
        return SkinBgResolve.resolve(
            nightMode = settings.nightMode,
            imageName = settings.skinBgImage,
            videoName = settings.skinBgVideo,
            imageAvailable = imageFile != null,
            videoAvailable = videoFile != null,
            videoStartSec = settings.skinBgVideoStartSec,
            videoEndSec = settings.skinBgVideoEndSec,
            bgAlphaPct = settings.skinBgAlpha,
            bgFrostPct = settings.skinBgFrost,
            cropZoom = settings.skinBgCropZoom,
            cropX = settings.skinBgCropX,
            cropY = settings.skinBgCropY
        )
    }

    /** 皮肤/布局签名：变了才在下次 onStartInput 整盘重建（防打开滞留旧皮肤）。 */
    private fun skinSignature(): String = listOf(
        settings.skin, settings.nightMode,
        settings.customBg, settings.customKeyBg, settings.customKeyText, settings.customAccent,
        settings.skinKeyAlpha, settings.skinKeyFrost,
        settings.skinBgAlpha, settings.skinBgFrost,
        settings.skinBgCropZoom, settings.skinBgCropX, settings.skinBgCropY,
        settings.skinBgImage, settings.skinBgVideo,
        settings.skinBgVideoStartSec, settings.skinBgVideoEndSec,
        settings.lang, settings.keyboardMode,
        settings.fontScale, settings.keyHeightScale, settings.raiseDp, settings.oneHand
    ).joinToString("|")

    /** 横屏钳高：想要高按横屏预算扣预留（px→dp→px），竖屏原样。 */
    private fun cappedPxHeight(wantedPx: Int, reserveDp: Float = 40f): Int = dp(
        KeyboardGeometry.scrollHeightDp(
            wantedPx / resources.displayMetrics.density,
            isLandscapeNow(), screenHeightDpNow(), reserveDp
        )
    )

    private fun applySkinBackground() {
        val frame = bgFrame ?: return
        val imgView = bgImageView ?: return
        val vidView = bgVideoView ?: return
        val eff = computeBgEffective()
        bgEffective = eff
        val key = listOf(
            eff.kind.name,
            if (eff.kind == SkinBgResolve.Kind.IMAGE) settings.skinBgImage else "",
            if (eff.kind == SkinBgResolve.Kind.VIDEO) settings.skinBgVideo else "",
            eff.startMs, eff.endMs, settings.nightMode
        ).joinToString("|")
        if (key == appliedBgKey) {
            // 来源没变：只刷新透明度/毛玻璃/裁剪效果与栏底色，不重复解码或重启播放器
            applyBgEffects()
            refreshBarBackgrounds()
            return
        }
        appliedBgKey = key
        bgFallbackNotified = false
        mediaBgActive = false
        imgView.visibility = View.GONE
        vidView.visibility = View.GONE
        vidView.pause()
        frame.setBackgroundColor(skin().bg)
        // 栏底色按配置即时生效：图片还在异步解码时三栏先透明，解码回来只补刷
        refreshBarBackgrounds()
        when (eff.kind) {
            SkinBgResolve.Kind.NONE -> {
                if (!settings.nightMode && settings.hasSkinBackground) {
                    notifyBgFallback(
                        if (settings.skinBgImage.isNotEmpty()) "背景图片文件不在，已回退纯色皮肤"
                        else "背景视频文件不在，已回退纯色皮肤"
                    )
                }
            }
            SkinBgResolve.Kind.IMAGE -> {
                val file = SkinBgStore.imageFile(this, settings.skinBgImage)
                    ?: SkinBgStore.existingImage(this)
                if (file == null) {
                    notifyBgFallback("背景图片文件不在，已回退纯色皮肤")
                    return
                }
                val capturedKey = key
                thread(name = "shuxie-bg") {
                    val bmp = SkinBgStore.decodeSampled(file)
                    handler.post {
                        if (appliedBgKey != capturedKey) return@post
                        if (bmp != null) {
                            imgView.setImageBitmap(bmp)
                            imgView.scaleType = ImageView.ScaleType.MATRIX
                            imgView.visibility = View.VISIBLE
                            mediaBgActive = true
                            frame.setBackgroundColor(skin().bg)
                            applyImageCropMatrix()
                            applyBgEffects()
                            // 解码完成补刷三栏底色：先建的栏已按配置透明，这里再对齐一次防时序差
                            refreshBarBackgrounds()
                        } else {
                            notifyBgFallback("背景图片无法读取，已回退纯色皮肤")
                        }
                    }
                }
            }
            SkinBgResolve.Kind.VIDEO -> {
                val file = SkinBgStore.videoFile(this, settings.skinBgVideo)
                    ?: SkinBgStore.existingVideo(this)
                if (file == null) {
                    notifyBgFallback("背景视频文件不在，已回退纯色皮肤")
                    return
                }
                vidView.setSource(file, eff.startMs, eff.endMs)
                vidView.visibility = View.VISIBLE
                mediaBgActive = true
                frame.setBackgroundColor(skin().bg)
                applyBgEffects()
                refreshBarBackgrounds()
                vidView.play()
            }
        }
    }

    /**
     * 背景效果刷新（不解码、不重启播放器）：媒体透明度、系统实时模糊（API 31+，
     * 本应用 minSdk 35 恒可用）、毛玻璃乳白罩、视频空间裁剪、图片裁剪矩阵。
     * 实时模糊失败时只留乳白罩——界面文案已如实说明降级口径，不假装像素模糊。
     */
    private fun applyBgEffects() {
        val imgView = bgImageView ?: return
        val vidView = bgVideoView ?: return
        // 效果数值统一读生效解析（滑杆只存设置、这里现算，与预览同一口径）
        bgEffective = computeBgEffective()
        bgFrame?.setBackgroundColor(skin().bg)
        val frost = bgEffective.bgFrostPct
        val alpha = bgEffective.bgAlphaPct / 100f
        imgView.alpha = alpha
        vidView.alpha = alpha
        val radius = SkinEffects.blurRadiusPx(frost)
        val effect = if (radius > 0f) {
            try {
                RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
            } catch (_: Exception) {
                null
            }
        } else null
        try { imgView.setRenderEffect(effect) } catch (_: Exception) {}
        try { vidView.setRenderEffect(effect) } catch (_: Exception) {}
        bgFrostView?.apply {
            if (mediaBgActive && frost > 0) {
                visibility = View.VISIBLE
                val overlayA = bgEffective.frostOverlayAlpha
                setBackgroundColor((overlayA shl 24) or (skin().bg and 0x00FFFFFF))
            } else {
                visibility = View.GONE
            }
        }
        val crop = bgEffective.crop
        vidView.setCropTransform(crop.zoom, crop.centerX, crop.centerY)
        if (imgView.visibility == View.VISIBLE) applyImageCropMatrix()
    }

    /** 图片空间裁剪矩阵：与预览编辑器同一 [BgCrop] 口径（中心钳制、铺满基准）。 */
    private fun applyImageCropMatrix() {
        val imgView = bgImageView ?: return
        val bmp = imgView.drawable?.intrinsicWidth?.takeIf { it > 0 }?.let { w ->
            val h = imgView.drawable.intrinsicHeight
            if (h > 0) w to h else null
        } ?: return
        if (imgView.width <= 0 || imgView.height <= 0) return
        val crop = BgCrop.fromSettings(
            settings.skinBgCropZoom, settings.skinBgCropX, settings.skinBgCropY
        )
        val win = BgCrop.window(
            crop, bmp.first, bmp.second,
            imgView.width.toFloat(), imgView.height.toFloat()
        )
        val m = Matrix()
        m.setScale(win.scale, win.scale)
        m.postTranslate(
            imgView.width / 2f - win.centerX * win.scale,
            imgView.height / 2f - win.centerY * win.scale
        )
        imgView.imageMatrix = m
    }

    private fun notifyBgFallback(msg: String) {
        mediaBgActive = false
        bgImageView?.visibility = View.GONE
        bgVideoView?.visibility = View.GONE
        bgVideoView?.pause()
        bgFrostView?.visibility = View.GONE
        bgFrame?.setBackgroundColor(skin().bg)
        refreshBarBackgrounds()
        if (!bgFallbackNotified) {
            bgFallbackNotified = true
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun systemFontScale(): Float =
        resources.configuration.fontScale.takeIf { it.isFinite() && it > 0f } ?: 1f

    /** 固定高容器里的文字防裁：实际行高 ≈ 字号 × 系统字体缩放 × 1.18，
     *  字号不许让行高超过容器高（多行时按行数分摊），再放大也不被裁。 */
    private fun fitTextSp(desiredSp: Float, containerDp: Float, lines: Int = 1): Float {
        val cap = containerDp / (1.18f * systemFontScale() * lines.coerceAtLeast(1))
        return minOf(desiredSp, cap)
    }

    /**
     * 设计系统字体：内置 Noto Sans CJK SC 子集（BundledFont）。
     * 不能只指定系统 sans-serif——主题/手写字体会把 sans-serif 映射成
     * 艺术字体，实机仍是手写体；内置字体绕开系统映射，必然无衬线。
     * [medium] 用合成粗体区分功能键/标题/首选。
     */
    private fun TextView.applyFont(medium: Boolean = false): TextView {
        typeface = BundledFont.get(this@ShuxieImeService, medium)
        return this
    }

    /** 统一线条图标按钮（工具箱/展开/关闭/语音等），不用 emoji 当图标。 */
    private fun iconButton(
        resId: Int, desc: String, tint: Int, bgColor: Int? = null,
        action: () -> Unit
    ): ImageView = ImageView(this).apply {
        setImageResource(resId)
        setColorFilter(tint)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
        if (bgColor != null) {
            background = pressedBackground(bgColor, dp(Design.RADIUS_CARD).toFloat())
        }
        isClickable = true
        contentDescription = desc
        setOnClickListener { action() }
    }

    override fun onCreateInputView(): View {
        settings = store.loadSettings()
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            // 本体透明：纯色底/图片/视频背景都由最下层 bgFrame 画，本体不盖住背景
            setBackgroundColor(Color.TRANSPARENT)
            // 全面屏手势防冲突：底部留安全边距
            setPadding(dp(Design.PAD_BAR_H), dp(2f), dp(Design.PAD_BAR_H), rootBottomPaddingPx())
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

        toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // 快捷翻译细条（视频形态）：候选栏上方独立一行，常驻创建、按模式显隐，
        // 不随候选栏/键盘重建反复销毁（输入框光标与焦点要保住）。
        // 从左到右：语言对（点按弹「选择语言」）| 源文框（× 清空/转圈翻译中）| 关闭/确认。
        val tStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8f), dp(3f), dp(4f), dp(3f))
            visibility = View.GONE
        }
        translateStripRow = tStrip
        val tPair = TextView(this).apply {
            textSize = Design.TEXT_TOOLBAR * settings.fontScale
            applyFont(medium = true)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setSingleLine(true)
            maxLines = 1
            setPadding(dp(4f), 0, dp(2f), 0)
            isClickable = true
            contentDescription = "翻译语言对，点按选择语言"
            setOnClickListener { feedback(); showTranslatePairPopup() }
        }
        translatePairView = tPair
        tStrip.addView(tPair, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val tFieldBox = FrameLayout(this)
        val tField = EditText(this).apply {
            isSingleLine = true
            textSize = 15f * settings.fontScale
            includeFontPadding = false
            setPadding(dp(10f), 0, dp(36f), 0)
            background = pressedBackground(
                skin().keyBg, dp(Design.RADIUS_PILL).toFloat(), stroke = true
            )
            contentDescription = "要翻译的文字"
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(sq: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(sq: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(sq: android.text.Editable?) {
                    if (translateSyncing) return
                    translateSourceText = sq?.toString().orEmpty()
                    scheduleTranslate()
                    updateTranslateStrip()
                }
            })
        }
        translateField = tField
        tFieldBox.addView(tField, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val tClear = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = true
            contentDescription = "清空源文"
            setOnClickListener { feedback(); clearTranslateSource() }
        }
        translateClearView = tClear
        tFieldBox.addView(tClear, FrameLayout.LayoutParams(
            dp(32f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END
        ))
        val tSpinner = ProgressBar(this).apply { visibility = View.GONE }
        translateSpinner = tSpinner
        tFieldBox.addView(tSpinner, FrameLayout.LayoutParams(
            dp(22f), dp(22f), Gravity.END or Gravity.CENTER_VERTICAL
        ).apply { setMargins(0, 0, dp(6f), 0) })
        tStrip.addView(tFieldBox, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ).apply { setMargins(dp(6f), 0, dp(6f), 0) })
        val tAction = TextView(this).apply {
            text = "关闭"
            textSize = Design.TEXT_TOOLBAR * settings.fontScale
            applyFont(medium = true)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setSingleLine(true)
            maxLines = 1
            isClickable = true
            contentDescription = "关闭快捷翻译"
            setPadding(dp(6f), 0, dp(8f), 0)
            setOnClickListener {
                feedback()
                if (translateSourceText.isBlank()) closeTranslate() else confirmTranslate()
            }
        }
        translateActionView = tAction
        tStrip.addView(tAction, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        column.addView(tStrip, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(Design.BAR_HEIGHT_DP)
        ))

        column.addView(toolbarRow, matchWrap())

        composingLabel = TextView(this).apply {
            textSize = Design.TEXT_PINYIN * settings.fontScale
            applyFont()
            setTextColor(skin().accent)
            setPadding(dp(12f), dp(2f), dp(12f), 0)
            visibility = View.GONE
            contentDescription = "组字区"
        }
        column.addView(composingLabel, matchWrap())

        candidateRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        column.addView(candidateRow, matchWrap())

        keyboardArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(keyboardArea, matchWrap())

        root = outer
        contentColumn = column
        // 背景层：纯色底（默认）/ 图片 / 视频循环片段，叠在键盘本体之下全幅显示
        bgImageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        bgVideoView = LoopSegmentView(this).apply {
            visibility = View.GONE
            onError = {
                if (mediaBgActive) {
                    notifyBgFallback("背景视频播放失败，已回退纯色皮肤")
                }
            }
        }
        bgFrostView = View(this).apply { visibility = View.GONE }
        // 图片尺寸定下来后按裁剪矩阵摆放（位图回来时视图可能还没量好）
        bgImageView?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (bgImageView?.visibility == View.VISIBLE) applyImageCropMatrix()
        }
        // 根布局必须用 SkinBackgroundFrame：背景子视图旧写法是 MATCH_PARENT 挂普通
        // FrameLayout，IME 按 wrap-content 量窗口时父容器会按屏幕上限量背景，
        // 图片固有高度把窗口撑满屏、键盘内容顶在顶部，背景在键盘下方溢出到宿主界面
        // （0.1.2.6 真机截图）。SkinBackgroundFrame 先量本体、背景只取本体尺寸并裁剪。
        val frame = SkinBackgroundFrame(this).apply {
            contentView = outer
            setBackgroundColor(skin().bg)
            addView(bgImageView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            addView(bgVideoView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            addView(bgFrostView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            addView(outer, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        bgFrame = frame
        // 导航安全区：三键导航 inset 大时补根底部 padding（手势细条不加高），
        // 之后所有重建都走 rootBottomPaddingPx 同一口径，不会被 padding 重置覆盖
        frame.setOnApplyWindowInsetsListener { _, insets ->
            val navBottom = insets.getInsets(
                android.view.WindowInsets.Type.navigationBars()
            ).bottom
            navBottomInsetPx = if (navBottom > dp(24f)) navBottom - dp(6f) else 0
            outer.setPadding(
                dp(Design.PAD_BAR_H), dp(2f), dp(Design.PAD_BAR_H), rootBottomPaddingPx()
            )
            insets
        }
        frame.requestApplyInsets()
        applySkinBackground()
        rebuildToolbar()
        rebuildCandidates()
        rebuildKeyboard()
        return frame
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
        applySkinBackground()
        if (!mediaBgActive) bgFrame?.setBackgroundColor(skin().bg)
        view.setBackgroundColor(Color.TRANSPARENT)
        view.setPadding(dp(Design.PAD_BAR_H), dp(2f), dp(Design.PAD_BAR_H), rootBottomPaddingPx())
        if (view.childCount == 3) {
            applyOneHand(view, view.getChildAt(0), view.getChildAt(2))
        }
        rebuildToolbar()
        rebuildCandidates()
        rebuildKeyboard()
        lastSkinSignature = skinSignature()
    }
    private fun toolbarIcon(id: String): Int? = when (id) {
        "toolbox" -> R.drawable.ic_toolbox
        "phrases" -> R.drawable.ic_phrases
        "emoji" -> R.drawable.ic_emoji
        "keyboard" -> R.drawable.ic_keyboard
        "clipboard" -> R.drawable.ic_clipboard
        "settings" -> R.drawable.ic_settings
        else -> null
    }

    private fun toolbarLabel(id: String): String = when (id) {
        "lang" -> LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang)
        "mode" -> if (settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE) "九键" else "全键"
        "symbols" -> "符"
        else -> id
    }

    private fun toolbarDesc(id: String): String = when (id) {
        "toolbox" -> "工具箱"
        "phrases" -> "常用语"
        "emoji" -> "表情"
        "keyboard" -> "键盘选择"
        "lang" -> "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘"
        "mode" -> if (settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE) "九键键盘，点按切全键，长按选择语言和键盘" else if (settings.lang == Lang.ZH) "全键键盘，点按切九键，长按选择语言和键盘" else "${TranslateLogic.langLabel(settings.lang)}全键盘，点按选择语言与键盘"
        "clipboard" -> "剪贴板"
        "symbols" -> "符号"
        "settings" -> "设置"
        else -> id
    }

    /** 按下高亮背景：普通态原色带发丝描边，按下态克制加深/变亮，圆角走设计令牌。 */
    private fun pressedBackground(
        color: Int, radius: Float, stroke: Boolean = false
    ): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply {
            cornerRadius = radius
            setColor(c)
            if (stroke) setStroke(dp(1f), Design.hairline(skin()))
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(Design.pressed(color)))
            addState(intArrayOf(), shape(color))
        }
    }

    private fun rebuildToolbar() {
        val row = toolbarRow ?: return
        row.removeAllViews()
        row.setBackgroundColor(barBgColor())
        // 语言切换在键盘下边中/英键，工具栏不再放语言胶囊；
        // 右上角固定关闭键盘（搜狗等正常输入法惯例）。
        // 图标统一线条风格；只有九键/全键、符号用文字（信息本身是文字）。
        val items = settings.toolbarItems.ifEmpty { Settings.DEFAULT_TOOLBAR }
            .filter { it != "lang" }
        for (id in items) {
            val icon = toolbarIcon(id)
            val view: View = if (icon != null) {
                iconButton(icon, toolbarDesc(id), Design.textSecondary(skin())) {
                    onToolbar(id)
                }
            } else {
                // 九键/全键是高频入口：浅色胶囊 + 中等字重，一眼找得到
                TextView(this).apply {
                    text = toolbarLabel(id)
                    textSize = fitTextSp(Design.TEXT_TOOLBAR * settings.fontScale, 34f)
                    applyFont(medium = true)
                    setTextColor(skin().funcKeyText)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setSingleLine(true)
                    includeFontPadding = false
                    setPadding(dp(10f), 0, dp(10f), 0)
                    background = pressedBackground(
                        skin().funcKeyBg, dp(Design.RADIUS_PILL).toFloat()
                    )
                    isClickable = true
                    contentDescription = toolbarDesc(id)
                    setOnClickListener { onToolbar(id) }
                    if (id == "mode") {
                        setOnLongClickListener { panel = Panel.LANG; rebuildKeyboard(); true }
                    }
                }
            }
            val lp = if (icon != null) {
                LinearLayout.LayoutParams(
                    dp(Design.BAR_ICON_BUTTON_DP), dp(Design.BAR_HEIGHT_DP)
                )
            } else {
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(34f)
                ).apply { setMargins(dp(4f), 0, dp(4f), 0) }
            }
            row.addView(view, lp)
        }
        // 剩余空间推开右侧语音与关闭，图标组左对齐、间距均匀
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        // 语音入口（第二入口；主入口是长按空格）
        row.addView(
            iconButton(R.drawable.ic_mic, "语音输入", Design.textSecondary(skin())) {
                feedback(); startVoice()
            },
            LinearLayout.LayoutParams(
                dp(Design.BAR_ICON_BUTTON_DP), dp(Design.BAR_HEIGHT_DP)
            )
        )
        row.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
            dp(Design.BAR_ICON_BUTTON_DP), dp(Design.BAR_HEIGHT_DP)
        ))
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
            "mode" -> if (settings.lang == Lang.ZH) {
                setKeyboardMode(
                    if (settings.keyboardMode == KeyboardMode.NINE) KeyboardMode.FULL
                    else KeyboardMode.NINE
                )
            } else {
                panel = Panel.LANG
                rebuildKeyboard()
            }
            "settings" -> openMain()
        }
    }

    private fun togglePanel(p: Panel) {
        // 快捷翻译是细条模式不是面板：开关其它面板不退出该模式，源文/译文不丢
        panel = if (panel == p) Panel.NONE else p
        rebuildKeyboard()
        // 候选展开面板：组字时 NONE 与 CANDIDATES 顶部栏显隐口径相同，
        // 同一帧再全量重建候选栏是展开卡顿主因——只就地翻转已存的展开图标，
        // 图标已随栏销毁的边角情况才走全量重建兜底（状态必须同步，否则像没反应）。
        if (p == Panel.CANDIDATES && refreshExpandIconOnly()) return
        rebuildCandidates()
    }

    /** 只翻转候选栏展开图标（图标视图还在栏上时）；返回是否成功就地更新。 */
    private fun refreshExpandIconOnly(): Boolean {
        val iv = expandIconView ?: return false
        if (iv.parent == null) return false
        return try {
            val expandedNow = panel == Panel.CANDIDATES
            iv.setImageResource(if (expandedNow) R.drawable.ic_collapse else R.drawable.ic_expand)
            iv.contentDescription = if (expandedNow) "收起候选" else "展开全部候选"
            true
        } catch (_: Exception) {
            false // 图标已失效：调用方回落全量重建候选栏，不崩
        }
    }

    /** 右上角关闭/收起键盘（正常输入法惯例位置），小图标不占候选空间。 */
    private fun closeKeyboardButton(): ImageView =
        iconButton(
            R.drawable.ic_chevron_down, "关闭键盘", Design.textSecondary(skin())
        ) { feedback(); requestHideSelf(0) }

    /** 工具箱下拉入口（候选栏最左，组字时也不能消失），小图标不占候选空间。 */
    private fun toolboxButton(): ImageView =
        iconButton(
            R.drawable.ic_toolbox, "工具箱下拉", Design.textSecondary(skin())
        ) { feedback(); togglePanel(Panel.TOOLBOX) }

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
        resetKbPages()
        rebuildAll()
    }

    private fun setKeyboardMode(mode: KeyboardMode) {
        commitComposingRaw()
        settings.keyboardMode = mode
        store.saveSettings(settings)
        panel = Panel.NONE
        resetKbPages()
        rebuildAll()
    }

    private fun openMain() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    /** 长按工具箱的「皮肤」直达应用「键盘与皮肤」页；短按仍只切换预设皮肤。 */
    private fun openCustomSkinInApp() {
        commitComposingRaw()
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("open_page", "keyboard_skin")
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "无法打开自定义皮肤页，请手动打开舒写应用", Toast.LENGTH_LONG).show()
        }
    }

    // ---------------- 候选栏 ----------------

    /**
     * 候选词条控件池：打字时每按一键候选栏都要刷新，逐个新建 TextView +
     * StateListDrawable 是主要掉帧来源。按位置复用旧控件只换文字/点击目标；
     * 位置决定样式（首选强调、其余常规），皮肤变了才重设底色（tag 记皮肤）。
     */
    private fun pooledCandidateView(index: Int, cand: Candidate): TextView {
        val sk = skin()
        val existing = candidatePool.getOrNull(index)
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.text = displayWord(cand.word)
            existing.textSize = fitTextSp((if (index == 0) {
                Design.TEXT_CANDIDATE_FIRST
            } else {
                Design.TEXT_CANDIDATE
            }) * settings.fontScale, 34f)
            existing.setTextColor(if (index == 0) sk.accent else sk.candidateText)
            if (existing.tag != sk) {
                existing.tag = sk
                existing.background = pressedBackground(
                    if (index == 0) Design.accentSoft(sk) else sk.bg,
                    dp(Design.RADIUS_PILL).toFloat()
                )
            }
            existing.contentDescription = "候选 ${displayWord(cand.word)}"
            existing.setOnClickListener { pickCandidate(cand) }
            existing.setOnLongClickListener { candidateMenu(cand); true }
            return existing
        }
        val tv = TextView(this).apply {
            tag = sk
            text = displayWord(cand.word)
            textSize = fitTextSp((if (index == 0) {
                Design.TEXT_CANDIDATE_FIRST
            } else {
                Design.TEXT_CANDIDATE
            }) * settings.fontScale, 34f)
            // 首选克制强调：强调色文字 + 浅色底 + 中等字重
            applyFont(medium = index == 0)
            setTextColor(if (index == 0) sk.accent else sk.candidateText)
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            includeFontPadding = false
            setPadding(dp(Design.CANDIDATE_PAD_H), 0, dp(Design.CANDIDATE_PAD_H), 0)
            background = pressedBackground(
                if (index == 0) Design.accentSoft(sk) else sk.bg,
                dp(Design.RADIUS_PILL).toFloat()
            )
            isClickable = true
            contentDescription = "候选 ${displayWord(cand.word)}"
            setOnClickListener { pickCandidate(cand) }
            setOnLongClickListener { candidateMenu(cand); true }
        }
        candidatePool.add(tv)
        return tv
    }

    // ---------------- 长按滑动选单键候选 ----------------

    private fun showSlideOptions(options: List<String>, pick: (String) -> Unit) {
        slideOptions = options
        slidePick = pick
        slideHighlight = -1
        rebuildCandidates()
    }

    private fun cancelSlideOptions() {
        if (slideOptions.isEmpty()) return
        slideOptions = emptyList()
        slidePick = null
        slideHighlight = -1
        slideOptionViews.clear()
        rebuildCandidates()
    }

    private fun slideIndexAt(rawX: Float): Int {
        val container = candidateRow ?: return -1
        val w = container.width
        if (w <= 0 || slideOptions.isEmpty()) return -1
        val loc = IntArray(2)
        container.getLocationOnScreen(loc)
        val xIn = rawX - loc[0]
        val idx = (xIn / (w.toFloat() / slideOptions.size)).toInt()
        return idx.coerceIn(0, slideOptions.size - 1)
    }

    private fun slideOptionAt(rawX: Float): String? =
        slideOptions.getOrNull(slideIndexAt(rawX))

    private fun updateSlideHighlight(rawX: Float) {
        val idx = slideIndexAt(rawX)
        if (idx >= 0 && idx != slideHighlight) {
            slideHighlight = idx
            styleSlideViews()
        }
    }

    private fun styleSlideViews() {
        val sk = skin()
        slideOptionViews.forEachIndexed { i, v ->
            val hl = i == slideHighlight
            v.background = GradientDrawable().apply {
                cornerRadius = dp(Design.RADIUS_PILL).toFloat()
                setColor(if (hl) Design.accentSoft(sk) else sk.keyBg)
                setStroke(dp(1f), Design.hairline(sk))
            }
            v.setTextColor(if (hl) sk.accent else sk.candidateText)
            v.applyFont(medium = hl)
        }
    }

    /** 滑动选单条：占满候选栏一行，手指滑到哪一项哪项高亮，松手选它。 */
    private fun renderSlideStrip(container: LinearLayout) {
        slideOptionViews.clear()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        container.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(Design.BAR_CANDIDATE_ROW_DP)
        ))
        slideOptions.forEach { opt ->
            val tv = TextView(this).apply {
                text = opt
                textSize = fitTextSp(
                    18f * settings.fontScale, Design.BAR_CANDIDATE_ROW_DP
                )
                applyFont()
                setTextColor(skin().candidateText)
                gravity = Gravity.CENTER
                maxLines = 1
                setSingleLine(true)
                includeFontPadding = false
                contentDescription = "长按候选 $opt，手指滑到它松手选取"
            }
            slideOptionViews += tv
            row.addView(tv, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            ).apply { setMargins(dp(2f), dp(3f), dp(2f), dp(3f)) })
        }
        styleSlideViews()
    }

    private fun rebuildCandidates(composingTextOverride: String? = null) {
        val container = candidateRow ?: return
        updateTranslateStrip()
        // 两行式候选栏（搜狗惯例，Lee 要求）：
        // 上行（22dp）：工具箱图标 + 组字拼音（可点选音节段）+ 关闭键盘图标；
        // 下行（40dp）：候选词横滑 + 展开图标。
        // 九键拼音行显示与已打数字串匹配的最佳切分（ce'shi），跟随首选
        // 候选实时更新、只截到已打位数；已锁定段与未锁定段视觉区分。
        // 无组字时收起候选栏、只显示工具栏一行。
        // 组字显示只算一次：热路径由 updateComposing 把已算好的文本传进来，
        // 不再在状态判定与正文里各算一遍（九键要跑切分、跟首选候选读音）
        val composingText = composingTextOverride ?: displayComposing()
        val bar = DropdownLogic.barState(
            panel.name, candidates.isNotEmpty(), composingText.isNotEmpty()
        )
        container.visibility = if (bar.showCandidateBar) View.VISIBLE else View.GONE
        toolbarRow?.visibility = if (bar.showToolbar) View.VISIBLE else View.GONE
        val showAssoc = AssociationLogic.shouldShow(
            settings.chineseAssoc, settings.lang == Lang.ZH,
            composing.isEmpty() && composingText.isEmpty(), panel == Panel.NONE,
            associationWords.isNotEmpty(), !translateMode
        )
        if (showAssoc) {
            container.visibility = View.VISIBLE
            toolbarRow?.visibility = View.GONE
        }
        container.removeAllViews()
        expandIconView = null
        container.setBackgroundColor(barBgColor())
        composingLabel?.visibility = View.GONE

        // 长按滑动选单键中：候选栏整行换成单键候选条，松手选完恢复原候选栏
        if (slideOptions.isNotEmpty()) {
            container.visibility = View.VISIBLE
            renderSlideStrip(container)
            return
        }

        fun barRow(heightDp: Float): LinearLayout {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            container.addView(r, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)
            ))
            return r
        }

        if (candidates.isEmpty()) {
            if (showAssoc) {
                val assocRow = barRow(Design.BAR_HEIGHT_DP)
                assocRow.addView(toolboxButton(), LinearLayout.LayoutParams(
                    dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
                ))
                val scroll = HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                }
                val chips = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                associationWords.forEachIndexed { index, word ->
                    chips.addView(TextView(this).apply {
                        text = displayWord(word)
                        textSize = fitTextSp(
                            Design.TEXT_CANDIDATE * settings.fontScale, 34f
                        )
                        applyFont(medium = index == 0)
                        setTextColor(if (index == 0) skin().accent else skin().candidateText)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        setSingleLine(true)
                        includeFontPadding = false
                        setPadding(dp(Design.CANDIDATE_PAD_H), 0, dp(Design.CANDIDATE_PAD_H), 0)
                        background = pressedBackground(
                            if (index == 0) Design.accentSoft(skin()) else skin().bg,
                            dp(Design.RADIUS_PILL).toFloat()
                        )
                        isClickable = true
                        contentDescription = "联想 ${displayWord(word)}"
                        setOnClickListener { commitAssociation(word) }
                    }, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    ).apply { setMargins(dp(3f), 0, dp(3f), 0) })
                }
                scroll.addView(chips)
                assocRow.addView(scroll, LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
                ))
                assocRow.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
                    dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
                ))
                return
            }
            val row = barRow(Design.BAR_HEIGHT_DP)
            val hint = TextView(this).apply {
                text = when {
                    composingText.isNotEmpty() -> composingText
                    engine == null -> "词库加载中…"
                    settings.incognito -> "无痕模式"
                    else -> "舒写 · ${settings.lang.label}"
                }
                textSize = fitTextSp(Design.TEXT_PINYIN * settings.fontScale, Design.BAR_HEIGHT_DP)
                applyFont()
                setTextColor(Design.textTertiary(skin()))
                gravity = Gravity.CENTER_VERTICAL
                includeFontPadding = false
                setPadding(dp(8f), 0, dp(8f), 0)
            }
            row.addView(toolboxButton(), LinearLayout.LayoutParams(
                dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
            ))
            row.addView(hint, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            ))
            row.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
                dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
            ))
            return
        }

        // ---- 上行：工具箱 + 拼音段 + 关闭键盘 ----
        val pinyinRow = barRow(Design.BAR_PINYIN_ROW_DP)
        pinyinRow.addView(toolboxButton(), LinearLayout.LayoutParams(
            dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
        ))
        if (composingText.isNotEmpty()) {
            val chips = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val eng = engine
            // 九键拼音段：与已打数字串匹配的最佳切分（ce'shi），跟随首选
            // 候选实时更新；已锁定段标记 locked，与未锁定段视觉区分。
            val nineParts = if (settings.lang == Lang.ZH &&
                settings.keyboardMode == KeyboardMode.NINE && eng != null
            ) {
                eng.t9DisplayParts(
                    composing, lockedSyllables, candidates, nineSeparators,
                    editSegment?.start ?: -1, editSegment?.end ?: -1
                )
            } else {
                emptyList()
            }
            val syllables = when {
                nineParts.isNotEmpty() -> nineParts.map { it.text }
                settings.lang != Lang.ZH || eng == null -> listOf(composingText)
                settings.keyboardMode == KeyboardMode.FULL && editSegment != null -> {
                    // 点段修改中钉住边界：前段/后段各自独立切分，被编辑段独占一段，
                    // 不随整串重切移位；字面隔断先剔掉再切，区间映射时跳过隔断字符。
                    val seg = editSegment!!
                    val es = seg.start.coerceIn(0, composing.length)
                    val ee = seg.end.coerceIn(es, composing.length)
                    fun pieces(s: String): List<String> {
                        val clean = s.replace("'", "")
                        if (clean.isEmpty()) return emptyList()
                        val part = eng?.segment(clean)
                        return if (part == null) listOf(clean)
                        else part.syllables + listOf(part.partial).filter { it.isNotEmpty() }
                    }
                    pieces(composing.substring(0, es)) +
                        (if (ee > es) listOf(composing.substring(es, ee).replace("'", "")) else emptyList()) +
                        pieces(composing.substring(ee))
                }
                composing.contains('\'') -> composing.split('\'')
                else -> composingText.split('\'')
            }
            val segments = when {
                nineParts.isNotEmpty() -> {
                    // 段区间对应数字位，点选后打字替换该段数字
                    var pos = 0
                    nineParts.map { part ->
                        val seg = ComposingEdit.Segment(
                            pos, pos + part.digitLength, part.text
                        )
                        pos += part.digitLength
                        seg
                    }
                }
                settings.lang == Lang.ZH &&
                    settings.keyboardMode == KeyboardMode.FULL ->
                    ComposingEdit.segments(composing, syllables)
                else ->
                    listOf(ComposingEdit.Segment(0, composing.length, composing))
            }
            syllables.forEachIndexed { index, syl ->
                val seg = segments.getOrNull(index)
                val lockedPart = nineParts.getOrNull(index)?.locked == true
                val selected = seg != null && editSegment?.start == seg.start &&
                    editSegment?.end == seg.end
                val chip = TextView(this).apply {
                    text = syl
                    textSize = fitTextSp(Design.TEXT_PINYIN * settings.fontScale, Design.BAR_PINYIN_ROW_DP)
                    applyFont(medium = selected || lockedPart)
                    setTextColor(
                        if (selected || lockedPart) {
                            skin().accent
                        } else {
                            Design.textSecondary(skin())
                        }
                    )
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setSingleLine(true)
                    includeFontPadding = false
                    setPadding(dp(3f), 0, dp(3f), 0)
                    background = pressedBackground(
                        if (selected || lockedPart) {
                            Design.accentSoft(skin())
                        } else {
                            skin().bg
                        },
                        dp(Design.RADIUS_PILL).toFloat()
                    )
                    isClickable = seg != null && settings.lang == Lang.ZH &&
                        (settings.keyboardMode == KeyboardMode.FULL ||
                            settings.keyboardMode == KeyboardMode.NINE)
                    contentDescription = "拼音段 $syl，点选改拼音"
                    val segLocked = seg
                    if (isClickable && segLocked != null) {
                        setOnClickListener {
                            feedback()
                            // 九键点中锁定段：先解除与该段重叠的锁定（该段之前的保留），
                            // 否则锁定音节与正在改的数字对不上、尾巴错位。
                            if (settings.keyboardMode == KeyboardMode.NINE) {
                                lockedSyllables = T9Filter.pruneForEdit(
                                    lockedSyllables, segLocked.start
                                )
                            }
                            editSegment = segLocked
                            // 只有一段时首字不替换（同正常续打）；多段时点选即替换该段
                            editFresh = segments.size > 1
                            rebuildCandidates()
                            refreshComposingKeys()
                        }
                    }
                }
                chips.addView(chip, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                ))
                if (index < syllables.size - 1) {
                    chips.addView(TextView(this).apply {
                        text = "'"
                        textSize = fitTextSp(Design.TEXT_PINYIN * settings.fontScale, Design.BAR_PINYIN_ROW_DP)
                        applyFont()
                        setTextColor(Design.textTertiary(skin()))
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                    }, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    ))
                }
            }
            val chipScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(chips)
            }
            pinyinRow.addView(chipScroll, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            ))
        } else {
            pinyinRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        pinyinRow.addView(closeKeyboardButton(), LinearLayout.LayoutParams(
            dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // ---- 下行：候选横滑 + 展开图标 ----
        val candidateRowInner = barRow(Design.BAR_CANDIDATE_ROW_DP)
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        candidates.take(80).forEachIndexed { index, cand ->
            val tv = pooledCandidateView(index, cand)
            inner.addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34f)
            ).apply { setMargins(dp(1f), 0, dp(1f), 0) })
        }
        scroll.addView(inner)
        candidateRowInner.addView(scroll, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ))
        val expanded = panel == Panel.CANDIDATES
        val expandBtn = iconButton(
            if (expanded) R.drawable.ic_collapse else R.drawable.ic_expand,
            if (expanded) "收起候选" else "展开全部候选",
            Design.textSecondary(skin())
        ) { feedback(); togglePanel(Panel.CANDIDATES) }
        expandIconView = expandBtn
        candidateRowInner.addView(
            expandBtn,
            LinearLayout.LayoutParams(
                dp(Design.BAR_ICON_BUTTON_DP), ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun candidateMenu(cand: Candidate) {
        feedback()
        val items = arrayOf("置顶", "降权", "删词")
        android.app.AlertDialog.Builder(this)
            .setTitle(displayWord(cand.word))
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
            if (settings.keyboardMode == KeyboardMode.WUBI ||
                settings.keyboardMode == KeyboardMode.STROKE
            ) {
                // 五笔显示编码、笔画显示笔画数字串（composing 本身即码）
                composing
            } else if (settings.keyboardMode == KeyboardMode.NINE) {
                // 九键显示拼音切分（23744 -> ce'shi），跟随首选候选读音
                // 实时更新，只截到已打位数，不显示原始数字串；
                // 已锁定音节与未锁定段在拼音行视觉区分（见 rebuildCandidates）。
                val eng = engine
                if (eng == null) {
                    // 词库未加载完：未锁定数字绝不显示/上送（启动首打显示数字根因）
                    T9Filter.displayBeforeReady(lockedSyllables)
                } else {
                    eng.t9DisplayPinyin(
                        composing, lockedSyllables, candidates, nineSeparators,
                        editSegment?.start ?: -1, editSegment?.end ?: -1
                    )
                }
            } else if (composing.contains('\'')) {
                composing
            } else {
                // 只按输入本身切分加分隔符，不改字母、不补全
                val seg = engine?.segment(composing)
                if (seg == null) composing
                else (seg.syllables + listOf(seg.partial).filter { it.isNotEmpty() })
                    .joinToString("'")
            }
        }
        Lang.JA -> Kana.convert(composing).let { it.kana + it.rest }
        Lang.KO -> hangulState.display()
        else -> composing
    }

    private fun refreshCandidates() {
        candidates = computeCandidates()
        // 一开始打拼音联想立即让位（组字非空不显示、且把旧联想清掉不复活）
        if (composing.isNotEmpty()) associationWords = emptyList()
        rebuildCandidates()
        if (panel == Panel.CANDIDATES) rebuildKeyboard()
    }

    private fun computeCandidates(): List<Candidate> {
        if (numericMode) return emptyList()
        // NO_SUGGESTIONS/敏感框只停英文类联想与学习；中文候选是组字转换本身，
        // 不能停，否则九键/全键只剩拼音或数字组字、没有汉字可选。
        if ((noSuggestions || ForeignSpell.directCommit(settings.enSpellMode)) &&
            (settings.lang == Lang.EN || settings.lang == Lang.DE)
        ) {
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
                else if (settings.keyboardMode == KeyboardMode.WUBI) {
                    WubiDict.query(composing).map {
                        Candidate(it, composing.length, 0.0)
                    }
                } else if (settings.keyboardMode == KeyboardMode.STROKE) {
                    StrokeDict.query(composing).map {
                        Candidate(it, composing.length, 0.0)
                    }
                } else if (settings.keyboardMode == KeyboardMode.HANDWRITING_HALF ||
                    settings.keyboardMode == KeyboardMode.HANDWRITING_FULL
                ) {
                    emptyList()
                } else eng.candidates(composing, settings.fuzzy)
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
        // 一开始打新组字立刻清掉上一轮联想：旧写法只有 refreshCandidates
        // 清、多数按键路径走这里不清，联想残留躲在非空组字后面，组字被删空
        // 时又复活顶出来（真机「点清空关不掉联想」的根之一）。
        if (composing.isNotEmpty()) associationWords = emptyList()
        val text = displayComposing()
        // 快捷翻译细条模式：宿主组字区留给译文预览，拼音只在候选栏内部显示，
        // 不再把组字送进宿主（视频：主键盘照常组字选词，宿主里只有译文在变）
        if (!translateMode) {
            if (text.isEmpty()) {
                ic()?.setComposingText("", 1)
                ic()?.finishComposingText()
            } else {
                ic()?.setComposingText(text, 1)
            }
        }
        rebuildCandidates(text)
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
        cancelSlideOptions()
        if (commit) commitComposingRaw()
        editSegment = null
        composing = ""
        shuangpinRaw = ""
        lockedSyllables = emptyList()
        nineSeparators = emptySet()
        hangulState = Hangul.State()
        candidates = emptyList()
        associationWords = emptyList()
    }

    /** 把当前组字原样上屏（切语言/失焦/按标点前）。 */
    /** 当前组字原样可读文本（不触碰宿主）：普通上屏与翻译细条共用同一口径。 */
    private fun composingRawText(): String = when (settings.lang) {
            Lang.JA -> if (composing.isEmpty()) "" else Kana.finalize(composing)
            Lang.KO -> hangulState.display()
            Lang.ZH -> when (settings.keyboardMode) {
                // 五笔/笔画的 composing 是编码：有候选上首选词，没候选不把编码打出去
                KeyboardMode.WUBI, KeyboardMode.STROKE ->
                    candidates.firstOrNull()?.word ?: ""
                else -> ComposingCommit.chinese(
                    composing, candidates, settings.keyboardMode == KeyboardMode.NINE
                ).replace("'", "")
            }
            else -> composing
        }
    private fun commitComposingRaw() {
        val text = composingRawText()
        composing = ""
        shuangpinRaw = ""
        editSegment = null
        lockedSyllables = emptyList()
        nineSeparators = emptySet()
        hangulState = Hangul.State()
        candidates = emptyList()
        // 原样上屏后联想依据已变：先清残留（选词路径上屏后按新词重新
        // 生成，见 pickCandidate/setAssociations），不带旧联想进下一次空组字
        associationWords = emptyList()
        if (translateMode) {
            // 细条模式：组字原样进源文框并触发重译，宿主里的译文预览不动
            if (text.isNotEmpty()) appendToTranslateSource(maybeTraditional(text))
        } else if (text.isNotEmpty()) {
            ic()?.commitText(maybeTraditional(text), 1)
        } else {
            ic()?.finishComposingText()
        }
        rebuildCandidates()
        refreshComposingKeys()
    }

    private fun maybeTraditional(text: String): String =
        TraditionalOutput.convertIf(settings.traditional, settings.lang == Lang.ZH, s2t, text)

    /** 候选/识别条显示口径：开繁体时显示繁体字形（内部选词学习仍用简体原词、消耗不变）。 */
    private fun displayWord(word: String): String = maybeTraditional(word)

    private fun commitText(text: String) {
        // 快捷翻译细条模式：一切原本要上屏宿主的文字都改进源文框（含选词、
        // 标点、数字、符号、空格），再整句重译；成对符号补全在细条里不套用。
        if (translateMode) {
            appendToTranslateSource(maybeTraditional(text))
            return
        }
        // 成对符号自动补全（单字路径，覆盖符号键/长按变体/九键标点列）：
        // 左半边连右半边上屏、光标居中；右半边且光标后正是它时只跳过不重复。
        if (text.length == 1) {
            val ch = text[0]
            val conn = ic()
            if (conn != null) {
                val before = conn.getTextBeforeCursor(1, 0)?.toString()?.lastOrNull()
                val after = conn.getTextAfterCursor(1, 0)?.toString()?.firstOrNull()
                when (PairSymbols.decide(ch, before, after)) {
                    PairSymbols.Decision.INSERT_PAIR -> {
                        val right = PairSymbols.pairFor(ch)!!
                        conn.commitText(maybeTraditional(ch.toString() + right), 0)
                        return
                    }
                    PairSymbols.Decision.SKIP_OVER -> {
                        val ext = conn.getExtractedText(
                            android.view.inputmethod.ExtractedTextRequest(), 0
                        )
                        if (ext != null) {
                            conn.setSelection(ext.selectionStart + 1, ext.selectionEnd + 1)
                            return
                        }
                        // 取不到选区信息时退回原样上屏（极少数编辑器）
                    }
                    PairSymbols.Decision.INSERT_RAW -> Unit
                }
            }
        }
        ic()?.commitText(maybeTraditional(text), 1)
    }

    /** 清空当前手写板笔迹与识别候选（选字上屏、切走切回、空格/回车后都走这里）。 */
    private fun clearHandwritingPad() {
        handwritingPad?.clearStrokes()
        handwritingStripRow?.removeAllViews()
    }

    private fun handwritingHasStrokes(): Boolean =
        handwritingPad?.getStrokes()?.isNotEmpty() == true

    private fun setAssociations(committedWord: String) {
        associationWords = if (settings.chineseAssoc && settings.lang == Lang.ZH) {
            engine?.wordsWithPrefix(committedWord) ?: emptyList()
        } else {
            emptyList()
        }
        if (associationWords.isNotEmpty()) rebuildCandidates()
    }

    private fun commitAssociation(word: String) {
        feedback()
        commitText(word)
        // 链式联想：从点中的这个词继续接（查词用简体原文，上屏时繁体开关在漏斗里转）
        associationWords = engine?.wordsWithPrefix(word) ?: emptyList()
        rebuildCandidates()
    }

    private fun pickCandidate(cand: Candidate) {
        feedback()
        if (settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.SHUANGPIN) {
            // 双拼选词：消耗按解码后全拼算，剩余全拼反编码回双拼码继续组字
            val consumedSp = cand.consumed.coerceIn(0, composing.length)
            val remainingSp = composing.substring(consumedSp).removePrefix("'")
            commitText(cand.word)
            if (!settings.incognito && !sensitiveField) {
                store.learn(
                    cand.word,
                    cand.pinyin.ifEmpty { composing.substring(0, consumedSp) }
                )
            }
            composing = remainingSp
            shuangpinRaw = if (remainingSp.isEmpty()) "" else Shuangpin.encode(remainingSp)
            lockedSyllables = emptyList()
            editSegment = null
            val wasSpPanel = panel == Panel.CANDIDATES
            panel = Panel.NONE
            updateComposing()
            if (wasSpPanel) rebuildKeyboard()
            if (remainingSp.isEmpty()) setAssociations(cand.word)
            return
        }
        val shiftWasOn = shiftOn
        val consumed = cand.consumed.coerceIn(0, composing.length)
        val remaining = composing.substring(consumed)
        val pinyinForLearn = cand.pinyin.ifEmpty { composing.substring(0, consumed) }
        commitText(cand.word)
        // 五笔/笔画候选 consumed 按编码长度算、pinyin 位是编码本身，不能当拼音学
        if (!settings.incognito && !sensitiveField && settings.lang == Lang.ZH &&
            settings.keyboardMode != KeyboardMode.WUBI &&
            settings.keyboardMode != KeyboardMode.STROKE
        ) {
            store.learn(cand.word, pinyinForLearn)
        }
        composing = remaining.removePrefix("'")
        // 选词后按消耗清锁定：整段消耗才保留边界之后的锁定，
        // 切进锁定音节中间则全部解除；剩余部分隔断位置前移
        lockedSyllables = T9Filter.dropConsumed(lockedSyllables, consumed)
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
        if (settings.lang == Lang.ZH && composing.isEmpty()) setAssociations(cand.word)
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
        if (translateMode) {
            // 细条模式回车：组字中先把组字原样收进源文框；无组字时=确认：
            // 定稿宿主里的译文、清空源文框（下一句继续翻），与视频大键「确认」一致
            if (composing.isNotEmpty() || !hangulState.isEmpty || shuangpinRaw.isNotEmpty()) {
                commitComposingRaw()
            } else {
                confirmTranslate()
            }
            return
        }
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
        // 单击退格改的是组字/已上屏文字，联想依据随之失效：入口先清掉，
        // 各分支删空组字时旧联想不会复活（非空分支 updateComposing 里再清）。
        associationWords = emptyList()
        when {
            // 双拼退格退原始码再重解码，不直接截全拼（会与码错位）
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.SHUANGPIN &&
                shuangpinRaw.isNotEmpty() -> {
                shuangpinRaw = shuangpinRaw.dropLast(1)
                composing = Shuangpin.convert(shuangpinRaw)
                updateComposing()
            }
            settings.lang == Lang.KO && !hangulState.isEmpty -> {
                hangulState = Hangul.backspace(hangulState) ?: Hangul.State()
                updateComposing()
            }
            composing.isNotEmpty() && editSegment != null -> {
                val segBefore = editSegment!!
                val (next, newSeg) =
                    ComposingEdit.backspaceInSegment(composing, segBefore)
                composing = next
                editSegment = if (newSeg.end > newSeg.start) newSeg else null
                editFresh = false
                // 段内退格只动该段：之前锁定的保留，段内及其后作废，
                // 隔断按删一位平移；不许留与新数字对不上的锁定让尾巴错位。
                lockedSyllables = T9Filter.pruneForEdit(lockedSyllables, segBefore.start)
                nineSeparators = SeparatorInput.adjustForReplacement(
                    nineSeparators, segBefore.start, segBefore.end, -1
                )
                nineSeparators = SeparatorInput.pruneNine(nineSeparators, composing.length)
                updateComposing()
            }
            composing.isNotEmpty() -> {
                composing = composing.dropLast(1)
                lockedSyllables = T9Filter.pruneLocks(composing, lockedSyllables)
                nineSeparators = SeparatorInput.pruneNine(nineSeparators, composing.length)
                updateComposing()
            }
            translateMode -> {
                // 细条模式且无组字：退格删源文框里光标前一字（有选区删选区），
                // 删后立即重译；绝不删宿主文字（宿主里是译文预览，不是用户的源文）
                val et = translateField
                if (et != null) {
                    val selStart = et.selectionStart.coerceIn(0, et.text.length)
                    val selEnd = et.selectionEnd.coerceIn(selStart, et.text.length)
                    if (selEnd > selStart) et.text.delete(selStart, selEnd)
                    else if (selStart > 0) et.text.delete(selStart - 1, selStart)
                }
                updateTranslateStrip()
            }
            else -> {
                // 退格改已上屏文字：联想依据已变，直接清除不跟随猜测
                associationWords = emptyList()
                // 空对子中间退格：一次删掉左右两个符号
                val conn = ic()
                val before = conn?.getTextBeforeCursor(1, 0)?.toString()?.lastOrNull()
                val after = conn?.getTextAfterCursor(1, 0)?.toString()?.firstOrNull()
                if (PairSymbols.isEmptyPair(before, after)) {
                    conn?.deleteSurroundingText(1, 1)
                } else {
                    conn?.deleteSurroundingText(1, 0)
                }
                // 状态清了也必须立刻重绘候选栏：旧写法只清字段不重绘，
                // 屏上旧联想 chips 还挂着，看着像「点了清空没关掉联想」。
                rebuildCandidates()
            }
        }
    }

    /**
     * 长按删除键（0.1.3.3 扩围）：一次清空当前组字，并用正规输入法接口
     * 清掉输入框里光标周围已上屏的文字。顺序：组字 -> 选区 -> 光标前/后
     * 宿主文字；系统/编辑器对周围文本的返回长度有限制（[DeleteLogic.HOST_FETCH_CHARS]，
     * 取不到按 0），能清到多少清多少，不假装整框无条件全清，也绝不绕过
     * 接口动宿主数据。快捷翻译细条例外：宿主里是译文预览不碰，只清组字
     * 与细条源文框。宿主空返回/拒绝（返回 null 或抛异常）只放弃这次宿主
     * 清理，组字已清完，键盘不崩。短按/连按退格仍走 onDelete 原行为；
     * 手写键盘长按在本函数之前先清笔迹（见手写底行删除键）。
     */
    private fun onDeleteLongPressClear() {
        feedback()
        val hasComp = DeleteLogic.hasComposing(
            composing.length, shuangpinRaw.length,
            lockedSyllables.size, nineSeparators.size, hangulState.isEmpty
        )
        fun clearComposingState() {
            composing = ""
            shuangpinRaw = ""
            lockedSyllables = emptyList()
            nineSeparators = emptySet()
            editSegment = null
            editFresh = false
            hangulState = Hangul.State()
            candidates = emptyList()
            // 清空就把联想也关掉：旧写法漏了这一项，清完组字后残留联想会
            // 在空组字时重新顶出来（与 clearComposing 同口径）
            associationWords = emptyList()
        }
        if (translateMode) {
            val plan = DeleteLogic.longPressPlan(
                hasComp, 0, 0, 0,
                translateMode = true,
                translateSourceNonEmpty = translateSourceText.isNotEmpty()
            )
            if (plan.clearComposing) {
                clearComposingState()
                updateComposing()
            }
            if (plan.clearTranslateSource) clearTranslateSource()
            return
        }
        // 联想只在组字为空时显示：点长按清空时往往正处在「无组字、联想在屏」
        // 状态，旧写法 hasComp=false 就整段跳过，联想一点没清、栏也不刷
        // （0.1.3.7 真机仍关不掉的根因）。现在不管有没有组字先断联想依据，
        // 宿主文字清理照旧走正规接口、口径不变。
        associationWords = emptyList()
        if (hasComp) {
            clearComposingState()
            updateComposing()
        }
        val conn = ic() ?: run {
            rebuildCandidates()
            return
        }
        try {
            val selectedLen = try {
                conn.getSelectedText(0)?.length ?: 0
            } catch (_: Exception) {
                0
            }
            if (selectedLen > 0) conn.commitText("", 1)
            val beforeLen = try {
                conn.getTextBeforeCursor(DeleteLogic.HOST_FETCH_CHARS, 0)?.length ?: 0
            } catch (_: Exception) {
                0
            }
            val afterLen = try {
                conn.getTextAfterCursor(DeleteLogic.HOST_FETCH_CHARS, 0)?.length ?: 0
            } catch (_: Exception) {
                0
            }
            val plan = DeleteLogic.longPressPlan(
                hasComposing = false,
                beforeChars = beforeLen,
                afterChars = afterLen,
                selectedChars = selectedLen,
                translateMode = false,
                translateSourceNonEmpty = false
            )
            if (plan.hostBefore > 0 || plan.hostAfter > 0) {
                conn.deleteSurroundingText(plan.hostBefore, plan.hostAfter)
            }
        } catch (_: Exception) {
            // 宿主拒绝/无响应：只放弃这次输入框清理（组字已清完），不崩键盘
        }
        // 清理后重绘候选栏：已清的联想状态立刻落到屏上，不让旧 chips 挂着
        rebuildCandidates()
    }

    private fun onShuangpinChar(ch: Char) {
        val c = ch.lowercaseChar()
        if (c in 'a'..'z') {
            shuangpinRaw += c
            composing = Shuangpin.convert(shuangpinRaw)
            updateComposing()
        } else {
            commitComposingRaw()
            commitText(ch.toString())
        }
    }

    /**
     * 九键数字追加进当前组字：点段编辑时只改选中段（按 composing 里该段当前
     * 数字拼，不用段的显示拼音，拼字母会把数字串冲毁、候选全灭）；锁定只解除
     * 与该段重叠的、之前的保留；隔断按长度差平移，段后内容原样不动。
     * 长按滑选字母走的是同一条路（字母先换成它电话键上的数字）。
     */
    private fun appendNineDigit(digit: Char) {
        val seg = editSegment
        if (seg != null) {
            val start = seg.start.coerceIn(0, composing.length)
            val end = seg.end.coerceIn(start, composing.length)
            val curSeg = ComposingEdit.Segment(start, end, seg.text)
            val replacement = if (editFresh) {
                digit.toString()
            } else {
                composing.substring(start, end) + digit
            }
            val (next, newSeg) = ComposingEdit.replace(composing, curSeg, replacement)
            composing = next
            editSegment = newSeg
            editFresh = false
            lockedSyllables = T9Filter.pruneForEdit(lockedSyllables, seg.start)
            nineSeparators = SeparatorInput.adjustForReplacement(
                nineSeparators, seg.start, seg.end,
                replacement.length - (end - start)
            )
        } else {
            composing = T9Input.onDigit(composing, digit).composing
        }
        updateComposing()
    }

    /** 九键长按滑选落点：字母进当前段（点段编辑时只改该段）、数字直接上屏。 */
    private fun nineSlidePick(digit: Char): (String) -> Unit = { opt ->
        feedback()
        if (T9LongPress.isDigitPick(opt, digit)) {
            // 选数字：先把当前组字按原规则上屏（有首选候选用首选），再上这个数字，
            // 不进数字串重新组字
            commitComposingRaw()
            commitText(opt)
        } else {
            val d = opt.firstOrNull()?.let { T9LongPress.digitForLetter(it) }
            if (d != null) appendNineDigit(d)
        }
    }

    private fun deAccentsFor(ch: Char): List<String> =
        FullKeyboardLayout.longPressAccents(settings.lang, ch)

    /** 全键字母键的长按滑选：中文全拼、英文、德文、日文罗马字才有（角标按本布局
     *  第一行从左到右配 1-0，德文 z=6 不再缺位、y 不再误带 6）；双拼/五笔/韩文不给。 */
    private fun fullSlideOptionsFor(ch: Char): Pair<List<String>, ((String) -> Unit)?> {
        if (settings.lang == Lang.KO) {
            return emptyList<String>() to null
        }
        if (settings.lang == Lang.ZH &&
            (settings.keyboardMode == KeyboardMode.WUBI ||
                settings.keyboardMode == KeyboardMode.SHUANGPIN)
        ) {
            return emptyList<String>() to null
        }
        val foreign = settings.lang == Lang.EN || settings.lang == Lang.DE
        val accents = if (settings.lang == Lang.DE) deAccentsFor(ch) else emptyList()
        val opts = FullSlideOptions.options(
            ch, english = foreign, accents = accents,
            topRow = FullKeyboardLayout.topRow(settings.lang)
        )
        if (opts.size < 2) return emptyList<String>() to null
        return opts to { opt -> onFullSlidePick(ch, opt) }
    }

    /** 全键滑选落点：本键大小写字母/变音按原字母路径进组字；键上角标数字/符号先上屏组字再上标。 */
    private fun onFullSlidePick(ch: Char, opt: String) {
        feedback()
        val lower = ch.lowercaseChar()
        val upper = ch.uppercaseChar()
        val accent = FullKeyboardLayout.isGermanAccent(settings.lang, ch, opt)
        val letterLike = accent ||
            (opt.length == 1 && (opt[0] == lower || opt[0] == upper))
        when {
            letterLike && settings.lang == Lang.ZH -> {
                if (opt[0] == upper && opt[0] != lower) {
                    // 大写字母不是拼音字母：先上屏组字，再上这个字母本身
                    commitComposingRaw()
                    commitText(opt)
                } else {
                    // 小写：走段编辑/续打原路径，前后段不破坏
                    onChar(lower)
                }
            }
            letterLike -> { // EN / DE（含变音字母）
                if (ForeignSpell.directCommit(settings.enSpellMode) &&
                    settings.lang != Lang.JA
                ) {
                    commitComposingRaw()
                    commitText(opt)
                } else {
                    composing += opt
                    updateComposing()
                }
                val shiftChanged = shiftOn && !capsLock
                if (!capsLock) shiftOn = false
                if (shiftChanged) rebuildKeyboard()
            }
            else -> { // 键上角标数字/符号
                commitComposingRaw()
                commitText(opt)
            }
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
                    // 点选了拼音段时，打字只替换该段
                    appendNineDigit(ch)
                } else commitText(ch.toString())
            }
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.WUBI -> {
                if (ch in 'a'..'z') {
                    composing = (composing + ch).take(12)
                    updateComposing()
                } else {
                    commitComposingRaw()
                    commitText(ch.toString())
                }
            }
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.SHUANGPIN -> {
                onShuangpinChar(ch)
            }
            settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.STROKE -> {
                commitComposingRaw()
                commitText(ch.toString())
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
                    val shiftChanged = shiftOn && !capsLock
                    if (!capsLock) shiftOn = false
                    updateComposing()
                    if (shiftChanged) rebuildKeyboard()
                } else {
                    commitComposingRaw()
                    commitText(ch.toString())
                }
            }
            settings.lang == Lang.JA -> {
                // 日文罗马字全键：与英文同骨架走档位——键面大小写跟 shift/caps，
                // 按键时把大小写真正进组字并吃掉单次 shift（罗马字转假名不分
                // 大小写，Kana.convert 内部小写化）；0.1.3.0 前这里无视 shift、
                // 标签卡成大写再也按不回来，是「日文全键不对」的实机毛病之一。
                val c = if (shiftOn || capsLock) ch.uppercaseChar() else ch
                if (ch in 'a'..'z' || ch == '-') {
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
            else -> { // EN / DE
                val c = if (shiftOn || capsLock) ch.uppercaseChar() else ch
                if (ForeignSpell.directCommit(settings.enSpellMode) &&
                    (ch.isLetter() || ch in "äöüß")
                ) {
                    // 拼写模式关：字母直接上屏，不组字、不出拼写候选
                    commitText(c.toString())
                    val shiftChanged = shiftOn && !capsLock
                    if (!capsLock) shiftOn = false
                    if (shiftChanged) rebuildKeyboard()
                } else if (ch.isLetter() || ch in "äöüß") {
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
                val vibrator = vibratorCached
                    ?: getSystemService(Vibrator::class.java).also { vibratorCached = it }
                // minSdk 35 远高于 O，旧 vibrate(long) 分支是死代码，直接用 VibrationEffect
                val effect = vibrateEffectCached
                    ?: VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE)
                        .also { vibrateEffectCached = it }
                vibrator?.vibrate(effect)
            } catch (_: Exception) {
            }
        }
        if (settings.sound) {
            try {
                val am = audioManagerCached
                    ?: getSystemService(AudioManager::class.java).also { audioManagerCached = it }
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
        // 长按单键滑选：长按后候选栏出现这一键的候选条，手指滑到哪项松手选哪项；
        // 短按行为不变。空表示这个键没有长按滑选
        val slideOptions: List<String> = emptyList(),
        val onSlidePick: ((String) -> Unit)? = null,
        val action: () -> Unit
    )

    private fun keyHeight(rows: Int = 1): Int =
    dp(KeyboardGeometry.keyHeightDp(rows, settings.keyHeightScale))

    private fun keyView(key: Key, rows: Int = 1): View {
        val s = skin()
        val bg = pressedBackground(
            s.keyColorFor(key.func),
            dp(Design.RADIUS_KEY).toFloat(), stroke = true
        )
        // 键帽结构（0.1.1.8）：上下两个独立文字行（小字行 + 主字行），
        // 不再用单个 TextView 的两行文字——恢复 includeFontPadding 后
        // 第二行会被字体内边距顶出键帽，主字整行消失（实机：九键只剩数字）。
        val mainSize = Design.keyTextSizeSp(
            when {
                key.sub.isNotEmpty() -> Design.TEXT_KEY_SUB_MAIN
                key.label.length == 1 -> Design.TEXT_KEY_SINGLE
                key.label.length == 2 -> Design.TEXT_KEY_DOUBLE
                else -> Design.TEXT_KEY_MULTI
            },
            settings.fontScale, settings.keyHeightScale * rows,
            key.sub.isNotEmpty(), systemFontScale()
        )
        fun line(text: String, sizeSp: Float, color: Int, medium: Boolean, tag: String) =
        TextView(this).apply {
            this.text = text
            this.tag = tag
            textSize = sizeSp
            applyFont(medium = medium)
            setTextColor(color)
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            setLineSpacing(0f, 1.0f)
            setPadding(dp(1f), 0, dp(1f), 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val main = line(
            key.label, mainSize,
            if (key.func) s.funcKeyText else s.keyText, key.func, "key_main"
        )
        if (key.label.length in 3..4 && key.label.all { it in 'A'..'Z' }) {
            main.letterSpacing = 0.06f
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = bg
            isClickable = true
            contentDescription = key.desc.ifEmpty { key.label }
            if (key.sub.isNotEmpty()) {
                addView(line(
                    key.sub, Design.keySubTextSizeSp(mainSize, systemFontScale()),
                    Design.textTertiary(s), false, "key_sub"
                ))
            }
            addView(main)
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
                // 长按删除键一次清空组字与输入框文字（各布局删除键的 longAction
                // 口径一致；手写键盘长按先清笔迹、再清组字/输入框），不再逐字退格。
                setOnLongClickListener {
                    (key.longAction ?: { onDeleteLongPressClear() })()
                    true
                }
            }
            val isSpace = key.desc.startsWith("空格")
            var startX = 0f
            var moved = 0
            // 长按滑选的本地状态：按下先记时，长按时限到才出条；时限内移动超距离取消，
            // 松手若已出条按当前手指位置选条目并拦下点击，时限内松手则走正常短按
            var slideDownX = 0f
            var slideDownY = 0f
            var slideActive = false
            var slideTimeout: Runnable? = null
            val slideSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
            // 简单键（无长按/滑选/连打/空格移位）在按下即触发，见 TouchLogic
            val fireDownNow = TouchLogic.fireOnDown(
                hasLongAction = key.longAction != null,
                hasLongPress = key.longPress.isNotEmpty(),
                hasSlidePick = key.slideOptions.isNotEmpty() && key.onSlidePick != null,
                isDeleteRepeat = key.label == "⌫",
                isSpaceMove = isSpace
            )
            var firedDown = false
            var bubbleToken = 0
            setOnTouchListener { view, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.x; moved = 0
                        // 气泡下一消息再弹（token 守卫防抬手后迟到），不等在按下当帧
                        val tok = ++bubbleToken
                        if (key.bubble.isNotEmpty()) {
                            handler.post { if (bubbleToken == tok && view.isAttachedToWindow) showKeyBubble(view, key.bubble) }
                        }
                        if (fireDownNow) {
                            firedDown = true
                            view.isPressed = true
                            key.action()
                            true
                        } else {
                            val pick = key.onSlidePick
                            if (key.slideOptions.isNotEmpty() && pick != null) {
                                slideDownX = event.x; slideDownY = event.y; slideActive = false
                                val r = Runnable {
                                    // 迟到回调防崩：键盘已隐藏/重建（键已分离）就不再弹滑选条
                                    if (!view.isAttachedToWindow) return@Runnable
                                    slideActive = true
                                    dismissKeyBubble()
                                    showSlideOptions(key.slideOptions, pick)
                                }
                                slideTimeout = r
                                handler.postDelayed(
                                    r, ViewConfiguration.getLongPressTimeout().toLong()
                                )
                            }
                            false
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        when {
                            slideActive -> {
                                updateSlideHighlight(event.rawX)
                                true
                            }
                            slideTimeout != null -> {
                                val dx = event.x - slideDownX
                                val dy = event.y - slideDownY
                                if (dx * dx + dy * dy > slideSlop * slideSlop) {
                                    slideTimeout?.let { handler.removeCallbacks(it) }
                                    slideTimeout = null
                                }
                                if (isSpace) {
                                    val sdx = event.x - startX
                                    val steps = (sdx / dp(18f)).toInt()
                                    if (steps != moved) {
                                        val dir = if (steps > moved) 1 else -1
                                        repeat(abs(steps - moved)) { moveCursor(dir) }
                                        moved = steps
                                    }
                                    abs(sdx) > dp(24f)
                                } else false
                            }
                            isSpace -> {
                                val dx = event.x - startX
                                val steps = (dx / dp(18f)).toInt()
                                if (steps != moved) {
                                    val dir = if (steps > moved) 1 else -1
                                    repeat(abs(steps - moved)) { moveCursor(dir) }
                                    moved = steps
                                }
                                abs(dx) > dp(24f)
                            }
                            else -> false
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        bubbleToken++
                        dismissKeyBubble()
                        when {
                            firedDown -> {
                                firedDown = false
                                view.isPressed = false
                                true
                            }
                            slideActive -> {
                                slideActive = false
                                slideTimeout = null
                                val chosen = slideOptionAt(event.rawX)
                                val pick = slidePick
                                cancelSlideOptions()
                                if (event.action == MotionEvent.ACTION_UP && chosen != null) {
                                    pick?.invoke(chosen)
                                }
                                true
                            }
                            slideTimeout != null -> {
                                slideTimeout?.let { handler.removeCallbacks(it) }
                                slideTimeout = null
                                false
                            }
                            else -> isSpace && moved != 0 && event.action == MotionEvent.ACTION_UP
                        }
                    }
                    else -> false
                }
            }
        }
    }

    /**
     * 按键气泡：复用同一内容控件与窗口对象，只更新文字和锚点位置。
     * 旧实现每次按压都新建 TextView/GradientDrawable/PopupWindow 并挂窗
     * ——打字时每键一次窗口操作，是按下反馈卡顿的来源。
     */
    private fun showKeyBubble(anchor: View, text: String) {
        // 锚点已分离（键盘隐藏/整盘重建后）直接放弃本次气泡，不碰 PopupWindow
        if (!anchor.isAttachedToWindow) return
        val s = skin()
        val content = bubbleContent
            ?: TextView(this).apply { bubbleContent = this }
        content.text = text
        content.textSize = if (text.length <= 1) 28f else 21f
        content.applyFont(medium = true)
        content.letterSpacing = if (text.length > 1) 0.06f else 0f
        content.setTextColor(s.keyText)
        content.gravity = Gravity.CENTER
        content.includeFontPadding = false
        content.maxLines = 1
        content.setSingleLine(true)
        content.ellipsize = android.text.TextUtils.TruncateAt.END
        content.setPadding(dp(12f), 0, dp(12f), 0)
        if (content.tag != s) {
            content.tag = s
            content.background = GradientDrawable().apply {
                cornerRadius = dp(Design.RADIUS_BUBBLE).toFloat()
                setColor(s.keyColorFor(false))
                setStroke(dp(1f), Design.hairline(s))
            }
        }
        // 气泡按文字实测宽高定尺寸：系统字体放大时不再被固定 56dp 高切掉
        val bubbleHeight = maxOf(
            dp(56f), (content.textSize * 1.35f).toInt() + dp(12f)
        )
        val textWidthPx = content.paint.measureText(text) +
            text.length * content.letterSpacing * content.textSize
        val width = maxOf(
            if (anchor.width > 0) anchor.width else dp(56f),
            (textWidthPx + dp(24f)).toInt()
        )
        val popup = bubblePopup ?: PopupWindow(content, width, bubbleHeight, false).apply {
            isTouchable = false
            elevation = dp(6f).toFloat()
        }.also { bubblePopup = it }
        try {
            val yOff = -(anchor.height + bubbleHeight + dp(6f))
            if (popup.isShowing) {
                popup.update(anchor, 0, yOff, width, bubbleHeight)
            } else {
                popup.showAsDropDown(anchor, 0, yOff)
            }
        } catch (_: Exception) {
        }
        // 先撤掉上一个键的延迟关闭：连按两键时旧回调会把新键的气泡提前关掉
        bubbleDismiss?.let { handler.removeCallbacks(it) }
        val dismiss = Runnable { dismissKeyBubble() }
        bubbleDismiss = dismiss
        handler.postDelayed(dismiss, 1200)
    }

    private fun dismissKeyBubble() {
        bubbleDismiss?.let { handler.removeCallbacks(it) }
        bubbleDismiss = null
        try {
            bubblePopup?.dismiss()
        } catch (_: Exception) {
        }
        // bubblePopup 保留对象下次复用（只更新文字与位置），不置空重建窗口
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

    private fun addRow(parent: LinearLayout, keys: List<Key>, rows: Int = 1) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL}
        keys.forEach { key ->
            val view = keyView(key, rows)
            if (key.desc == "上档/分词") fullShiftKey = view
            row.addView(view)
        }
        parent.addView(row, matchWrap())
    }

    private fun shiftQualifies(): Boolean = ShiftLockLogic.qualifies(
        settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.FULL,
        settings.lang == Lang.EN
    )

    private fun shiftKeyLabel(): String =
    if (settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.FULL &&
        composing.isNotEmpty()
    ) "分词"
    else if (capsLock) "⇪" else "⇧"

    private fun updateFullShiftKey(view: View) {
        (view.findViewWithTag<TextView>("key_main"))?.let { label ->
            label.text = shiftKeyLabel()
            if (shiftOn || capsLock) label.setTextColor(skin().accent)
        }
        view.contentDescription =
        if (shiftKeyLabel() == "分词") "分词，插入拼音隔断" else "上档"
    }

    private fun rebuildKeyboard() {
        val area = keyboardArea?: return
        // 大小写状态不随布局/语言切换跟过去：切到别的键盘类型或语言回落小写
        val shiftLayoutNow = "${'$'}{settings.lang}/${'$'}{settings.keyboardMode}"
        if (ShiftLockLogic.resetOnLayoutChange(shiftLayoutKey, shiftLayoutNow)) {
            shiftOn = false
            capsLock = false
        }
        shiftLayoutKey = shiftLayoutNow
        updateTranslateStrip()
        cancelSlideOptions()
        dismissKeyBubble()
        // 键盘整块重建：旧手写板随视图一起丢弃，引用一并清掉防残留
        clearHandwritingPad()
        handwritingPad = null
        handwritingStripRow = null
        nineLeftColumn = null
        nineOneKey = null
        fullShiftKey = null
        symbolTabViews = emptyList()
        symbolGridView = null
        symbolGridScrollView = null
        area.removeAllViews()
        voiceStatusView = null
        voicePartialView = null
        voiceMeterView = null
        area.setBackgroundColor(barBgColor())
        // 键盘区高度锁定：九键/全键（中/英/德/日/韩）/笔画/五笔/双拼/数字页/
        // 符号页与快捷翻译面板、符号面板统一钉在九键总高，切换不抬高键盘区、
        // 底边不动；手写与其它面板保持各自高度（口径见 KeyboardGeometry）。
        val handwritingLayout = settings.lang == Lang.ZH &&
            (settings.keyboardMode == KeyboardMode.HANDWRITING_HALF ||
                settings.keyboardMode == KeyboardMode.HANDWRITING_FULL)
        val miniGameNow = MiniKeyboardLogic.gameActive(settings.gameMode, hostIsGame)
        val miniModeNow = settings.lang == Lang.ZH &&
            (settings.keyboardMode == KeyboardMode.NINE ||
                settings.keyboardMode == KeyboardMode.STROKE)
        // 小方块面板（照参考视频）：工具箱/表情/符号/语言在小键盘模式下也是小方块
        val miniPanelHere = MiniKeyboardLogic.useMiniPanel(
                settings.miniKeyboard, miniGameNow, miniSuspended, miniModeNow
            ) && !numericMode && !symbolsPage &&
            (panel == Panel.TOOLBOX || panel == Panel.EMOJI ||
                panel == Panel.SYMBOLS || panel == Panel.LANG)
        val pinnedDp = if (
            (MiniKeyboardLogic.useMini(
                settings.miniKeyboard, miniGameNow, miniSuspended,
                panel == Panel.NONE, miniModeNow
            ) && !numericMode && !symbolsPage) || miniPanelHere
        ) {
            val miniH = MiniKeyboardLogic.heightDp(settings.keyHeightScale)
            if (isLandscapeNow()) {
                minOf(miniH, KeyboardGeometry.landscapeAreaBudgetDp(screenHeightDpNow()))
            } else {
                miniH
            }
        } else if (miniRestoreVisible()) {
            // 展开挂起态多一条恢复小条，高度放开装（回小键盘即恢复钉高）
            null
        } else {
            KeyboardGeometry.pinnedAreaHeightDp(
                panel.name, symbolsPage, handwritingLayout, settings.keyHeightScale,
                landscape = isLandscapeNow(), screenHeightDp = screenHeightDpNow()
            )
        }
        area.layoutParams = if (pinnedDp != null) {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(pinnedDp)
            )
        } else {
            matchWrap()
        }
        when (panel) {
            Panel.TOOLBOX -> if (miniPanelHere) buildMiniPanel(area) else buildToolbox(area)
            Panel.PHRASES -> buildPhrasesPanel(area)
            Panel.EMOJI -> if (miniPanelHere) buildMiniPanel(area) else buildEmojiPanel(area)
            Panel.SYMBOLS -> if (miniPanelHere) buildMiniPanel(area) else buildSymbolsPanel(area)
            Panel.CANDIDATES -> buildCandidatesPanel(area)
            Panel.ADJUST -> buildAdjustPanel(area)
            Panel.TOOLBAR_CUSTOM -> buildToolbarCustomPanel(area)
            Panel.MORE -> buildMorePanel(area)
            Panel.LANG -> if (miniPanelHere) buildMiniPanel(area) else buildLangPanel(area)
            Panel.KEYBOARDS -> buildKeyboardsPanel(area)
            Panel.CUSTOM_SKIN -> buildCustomSkinPanel(area)
            Panel.VOICE -> buildVoicePanel(area)
            Panel.NONE -> buildKeys(area)
        }
    }

    // 字母页/数字页/符号页切换统一走 KbPages 纯逻辑（符号页优先、保留来路，
    // 治数字页点「符」切不过符号栏）；只翻页标志、不碰组字与长句尾巴。
    private fun kbState() = KbPages.State(numericPage, symbolsPage)
    private fun applyKbPages(state: KbPages.State) {
        numericPage = state.numericPage; symbolsPage = state.symbolsPage
    }
    private fun showSymbolsPage() = applyKbPages(KbPages.showSymbols(kbState()))
    private fun showNumericPage() = applyKbPages(KbPages.showNumeric(kbState()))
    private fun backFromSymbolsPage() = applyKbPages(KbPages.backFromSymbols(kbState()))
    private fun backFromNumericPage() = applyKbPages(KbPages.backFromNumeric(kbState()))
    private fun resetKbPages() = applyKbPages(KbPages.reset())

    private fun buildKeys(area: LinearLayout) {
        when (KbPages.resolve(numericMode, kbState())) {
            KbPages.Page.SYMBOLS -> buildSymbolKeys(area)
            KbPages.Page.NUMERIC -> buildNumericKeys(area)
            KbPages.Page.LETTERS -> when {
                settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.NINE ->
                if (MiniKeyboardLogic.useMini(
                        settings.miniKeyboard, miniGameActiveNow(), miniSuspended,
                        panel == Panel.NONE, true
                    )
                ) {
                    buildMiniKeys(area, stroke = false)
                } else {
                    if (miniRestoreVisible()) addMiniRestoreChip(area)
                    buildNineKeys(area)
                }
                settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.STROKE ->
                if (MiniKeyboardLogic.useMini(
                        settings.miniKeyboard, miniGameActiveNow(), miniSuspended,
                        panel == Panel.NONE, true
                    )
                ) {
                    buildMiniKeys(area, stroke = true)
                } else {
                    if (miniRestoreVisible()) addMiniRestoreChip(area)
                    buildStrokeKeys(area)
                }
                settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.HANDWRITING_HALF ->
                buildHandwritingKeys(area, full = false)
                settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.HANDWRITING_FULL ->
                buildHandwritingKeys(area, full = true)
                else -> buildFullKeys(area)
            }
        }
    }

    // 全键行序单一口径在 FullKeyboardLayout（纯逻辑）：德文 QWERTZ、
    // 其余（含日文罗马字）QWERTY；键位序列回归在 FullKeyboardTest。
    private fun letterRows(): List<String> =
        FullKeyboardLayout.renderedLetterRows(settings.lang)

    private fun keyLabel(ch: Char): String = when {
        settings.lang == Lang.KO -> {
            val key = if (shiftOn || capsLock) ch.uppercaseChar() else ch
            Hangul.jamoForKey(key)?.toString()?: ch.toString()
        }
        shiftOn || capsLock -> ch.uppercase()
        else -> ch.toString()
    }

    private fun buildFullKeys(area: LinearLayout) {
        // 不再单独占一行数字行：全键总高与九键一致（实机反馈切换跳高）。
        // 数字改在字母键长按 q-p 出（英文/中文全拼）；双拼/五笔长按不给数字，
        // 用底行「符」长按打开数字键盘页（同为九键高）。
        val rows = letterRows()
        rows.forEachIndexed { rowIndex, rowStr ->
            val keys = ArrayList<Key>()
            if (rowIndex == 1) keys += Key("", weight = 0.5f, func = true) {}
            if (rowIndex == 2) {
                keys += Key(
                    shiftKeyLabel(), weight = 1.5f, func = true, desc = "上档/分词"
                ) {
                    feedback()
                    if (settings.lang == Lang.ZH && settings.keyboardMode == KeyboardMode.FULL &&
                        composing.isNotEmpty()
                    ) {
                        // 中文全拼组字时左下键变分词：插入隔断影响切分（xi'an -> 西安）
                        composing = SeparatorInput.insertFull(composing)
                        updateComposing()
                    } else {
                        val (newShift, newCaps) = ShiftLockLogic.tap(
                            shiftOn, capsLock, shiftQualifies()
                        )
                        shiftOn = newShift; capsLock = newCaps
                        rebuildKeyboard()
                    }
                }
            }
            rowStr.forEachIndexed { _, ch ->
                val slide = fullSlideOptionsFor(ch)
                keys += Key(
                    keyLabel(ch),
                    slideOptions = slide.first,
                    onSlidePick = slide.second,
                    bubble = ch.uppercase()
                ) { onChar(ch)}
                // 拼写模式不在第三行另加键（用户明确纠正）：与底行逗号键合并，
                // 长按逗号切换（见 addBottomRow），第三行字母恢复整宽正常布局。
            }
            if (rowIndex == 2) {
                keys += Key("⌫", weight = 1.5f, func = true,
                    sub = DeleteLogic.LONG_PRESS_HINT,
                    desc = "删除，长按清空组字和输入框文字",
                    longAction = { onDeleteLongPressClear() }) { onDelete()}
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
        keys += Key("符", weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[0], func = true,
            desc = "符号，点按打开符号键盘，长按打开数字键盘",
            longAction = { showNumericPage(); rebuildKeyboard() }) {
            feedback(); showSymbolsPage(); rebuildKeyboard()
        }
        keys += Key(
            LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang),
            weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[1], func = true,
            desc = "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘",
            longAction = { panel = Panel.LANG; rebuildKeyboard() }
        ) { toggleLang() }
        // 外文（英文/德文）逗号键兼拼写模式开关：短按照常打逗号，长按切换拼写模式，
        // 小字标当前「拼写开/关」、Toast 复核状态；中文/日文/韩文逗号键维持原样不硬加。
        // 切换前先把正在组的外文 composing 原样上屏（不丢字、不断长串），状态随后持久保存。
        val foreignSpell = settings.lang == Lang.EN || settings.lang == Lang.DE
        keys += Key(
            punct[0].first,
            sub = if (foreignSpell) ForeignSpell.commaKeySub(settings.enSpellMode) else "",
            weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[2], func = true,
            desc = if (foreignSpell) "逗号，长按切换拼写模式" else "逗号",
            longAction = if (foreignSpell) {
                {
                    feedback()
                    if (composing.isNotEmpty()) commitComposingRaw()
                    settings.enSpellMode = ForeignSpell.toggle(settings.enSpellMode)
                    store.saveSettings(settings)
                    Toast.makeText(
                        this@ShuxieImeService,
                        if (settings.enSpellMode) "拼写模式已开" else "拼写模式已关",
                        Toast.LENGTH_SHORT
                    ).show()
                    rebuildKeyboard()
                }
            } else null
        ) { onPunctuation(punct[0].second)}
        keys += Key(
            "空格", sub = "长按语音",
            weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[3],
            desc = "空格，点按选词，长按语音输入，滑动移光标",
            longAction = { startVoice() }
        ) { onSpace()}
        keys += Key(punct[1].first, weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[4], func = true) { onPunctuation(punct[1].second)}
        keys += Key("↵", weight = KeyboardGeometry.FULL_BOTTOM_WEIGHTS[5], func = true) { onEnter()}
        addRow(area, keys)
    }

    private fun onStrokeDigit(d: Char) {
        feedback()
        composing = (composing + d).take(12)
        updateComposing()
    }

    /**
     * 笔画键盘（按深色参考图重做，与九键同骨架同高度）：
     * 左列高键 ，。？！ | 1一 4丶 7分词 123 | 2丨 5折 8: 空格 | 3丿 6通配 9; 中/英 | 删除/重输/回车(占两行)。
     * 键角小数字 + 主字居中大字；通配是真通配（任意一笔），分词是真隔断
     * （插入 '，两段笔画分别查字再拼成组合词）；5 键用折笔形的字形不用注音符号字形。
     * 颜色走皮肤 token，不写死深色。
     */
    private fun buildStrokeKeys(area: LinearLayout) {
        val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun column(weight: Float): LinearLayout {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            columns.addView(col, LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, weight
            ))
            return col
        }
        fun columnKey(col: LinearLayout, key: Key, rows: Int = 1): View {
            val view = keyView(key, rows)
            view.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(rows)
            ).apply { setMargins(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f)) }
            col.addView(view)
            return view
        }
        fun strokeKey(label: String, sub: String, desc: String, action: () -> Unit) =
            Key(label, sub = sub, desc = desc, bubble = label) { action() }

        // 左列：标点高键（跨 3 行）+ 符
        val leftCol = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[0])
        val leftInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        leftInner.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(3) + dp(KeyboardGeometry.GAP_DP)
        ).apply { setMargins(dp(2.5f), 0, dp(2.5f), 0) }
        leftCol.addView(leftInner)
        listOf("，", "。", "？", "！").forEach { punct ->
            leftInner.addView(
                keyView(Key(punct, func = true, desc = "标点 $punct") {
                    onPunctuation(punct)
                }),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) }
            )
        }
        columnKey(leftCol, Key("符", func = true, desc = "符号，点按打开符号键盘，长按打开数字键盘",
            longAction = { showNumericPage(); rebuildKeyboard() }) {
            feedback(); showSymbolsPage(); rebuildKeyboard()
        })

        // 1/4/7/123 列
        val col1 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[1])
        columnKey(col1, strokeKey("一", "1", "1 横") { onStrokeDigit('1') })
        columnKey(col1, strokeKey("丶", "4", "4 捺") { onStrokeDigit('4') })
        columnKey(col1, Key("分词", sub = "7", func = true, desc = "7 分词，插入隔断") {
            feedback()
            if (composing.isNotEmpty() && !composing.endsWith('\'')) {
                composing += '\''
                updateComposing()
            }
        })
        columnKey(col1, Key("123", func = true, desc = "数字键盘") {
            feedback(); showNumericPage(); rebuildKeyboard()
        })

        // 2/5/8/空格 列（5 键用折笔形字形「乙」，不用注音符号字形）
        val col2 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[2])
        columnKey(col2, strokeKey("丨", "2", "2 竖") { onStrokeDigit('2') })
        columnKey(col2, strokeKey("乙", "5", "5 折") { onStrokeDigit('5') })
        columnKey(col2, strokeKey(":", "8", "8 冒号") { onPunctuation(":") })
        columnKey(col2, Key(
            "空格", sub = "0·语音", desc = "空格，点按选词，长按语音输入，滑动移光标",
            longAction = { startVoice() }
        ) { onSpace() })

        // 3/6/9/中英 列（6 位是通配，输 0）
        val col3 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[3])
        columnKey(col3, strokeKey("丿", "3", "3 撇") { onStrokeDigit('3') })
        columnKey(col3, strokeKey("通配", "6", "6 通配，任意一笔") { onStrokeDigit('0') })
        columnKey(col3, strokeKey(";", "9", "9 分号") { onPunctuation(";") })
        columnKey(col3, Key(
            LangSwitch.toggleLabel(settings.lang, settings.lastForeignLang),
            func = true, desc = "语言切换：点按在中文与上次外语间互切，长按选择语言和键盘",
            longAction = { panel = Panel.LANG; rebuildKeyboard() }
        ) { toggleLang() })

        // 右功能列：删除 / 重输 / 回车（占 2 行）
        val col4 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[4])
        columnKey(col4, Key("⌫", func = true,
                sub = DeleteLogic.LONG_PRESS_HINT,
                desc = "删除，长按清空组字和输入框文字",
                longAction = { onDeleteLongPressClear() }) { onDelete() })
        columnKey(col4, Key("重输", func = true, desc = "重输，清空当前笔画") {
            feedback()
            composing = ""
            candidates = emptyList()
            // 重输即清空键：联想一并清掉，删空后不许旧联想复活
            associationWords = emptyList()
            updateComposing()
        })
        columnKey(col4, Key("↵", func = true, desc = "回车") { onEnter() }, rows = 2)

        area.addView(columns, matchWrap())
    }

    /**
     * 手写键盘：书写板 + 识别候选条，点候选字上屏并清空重写。
     * 半屏 = 3 行键高书写区；全屏 = 输入法窗口内最大书写区（约四成屏高，
     * 输入法本身不能盖住宿主 App 全屏）。识别走内置模板库，覆盖常用字。
     */
    private fun buildHandwritingKeys(area: LinearLayout, full: Boolean) {
        val sk = skin()
        area.addView(TextView(this).apply {
                text = if (full) "全屏手写 · 在下面大区域里写，点识别的字上屏"
                else "半屏手写 · 在下面写，点识别的字上屏"
                textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 30f)
                applyFont()
                setTextColor(Design.textSecondary(sk))
                includeFontPadding = false
                setPadding(dp(14f), dp(6f), dp(14f), dp(2f))
            }, matchWrap())
        val pad = HandwritingPad(this).apply {
            strokeColor = sk.accent
            hintColor = Design.textTertiary(sk)
            background = pressedBackground(
                sk.keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
            )
        }
        val stripRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stripScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(stripRow)
        }
        fun showRecognized(chars: List<String>) {
            stripRow.removeAllViews()
            if (chars.isEmpty()) {
                stripRow.addView(TextView(this).apply {
                        text = if (HandwritingData.loaded) "没认出，换个写法再写" else "字库加载中…"
                        textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 52f)
                        applyFont()
                        setTextColor(Design.textTertiary(skin()))
                        gravity = Gravity.CENTER_VERTICAL
                        includeFontPadding = false
                        setPadding(dp(14f), 0, dp(14f), 0)
                    })
                return
            }
            chars.forEach { ch ->
                stripRow.addView(TextView(this).apply {
                        text = displayWord(ch)
                        textSize = fitTextSp(20f * settings.fontScale, 52f)
                        applyFont(medium = true)
                        setTextColor(skin().candidateText)
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        background = pressedBackground(
                            skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                        )
                        isClickable = true
                        contentDescription = "上屏 ${displayWord(ch)}"
                        setOnClickListener {
                            feedback()
                            commitText(ch)
                            pad.clearStrokes()
                            stripRow.removeAllViews()
                        }
                    }, LinearLayout.LayoutParams(dp(56f), dp(52f)).apply {
                        setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
                    })
            }
        }
        handwritingPad = pad
        handwritingStripRow = stripRow
        pad.onStrokeEnd = { showRecognized(HandwritingData.recognize(pad.getStrokes())) }
        val padHeight = dp(
            KeyboardGeometry.handwritingPadHeightDp(
                full, settings.keyHeightScale, isLandscapeNow(), screenHeightDpNow()
            )
        )
        area.addView(pad, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, padHeight
        ).apply { setMargins(dp(6f), dp(2f), dp(6f), dp(2f)) })
        area.addView(stripScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58f)
        ))
        addRow(area, listOf(
            Key("清空", weight = 2f, func = true) {
                feedback()
                pad.clearStrokes()
                stripRow.removeAllViews()
                // 清空键同口径：联想清掉并立刻重绘候选栏（旧写法只清笔迹，
                // 屏上联想词不动——真机点清空关不掉联想的另一路）
                associationWords = emptyList()
                rebuildCandidates()
            },
            // 有没选的笔迹时 ⌫ 先清笔迹（不误删宿主文字）；清完再退格走宿主删除
            Key("⌫", weight = 2f, func = true,
                sub = DeleteLogic.LONG_PRESS_HINT,
                desc = "删除，长按清空组字和输入框文字",
                longAction = {
                    // 顺序：先清笔迹，再清组字与输入框文字（见 onDeleteLongPressClear）
                    if (handwritingHasStrokes()) clearHandwritingPad()
                    onDeleteLongPressClear()
                }) {
                if (handwritingHasStrokes()) {
                    feedback()
                    clearHandwritingPad()
                } else onDelete()
            },
            Key("空格", weight = 4f) { onSpace(); clearHandwritingPad() },
            Key("↵", weight = 2f, func = true) { onEnter(); clearHandwritingPad() }
        ))
    }

    private fun miniGameActiveNow(): Boolean =
        MiniKeyboardLogic.gameActive(settings.gameMode, hostIsGame)

    private fun miniNineStrokeNow(): Boolean =
        settings.lang == Lang.ZH &&
            (settings.keyboardMode == KeyboardMode.NINE ||
                settings.keyboardMode == KeyboardMode.STROKE)

    private fun miniRestoreVisible(): Boolean =
        MiniKeyboardLogic.canRestoreMini(
            settings.miniKeyboard, miniGameActiveNow(), miniSuspended,
            panel == Panel.NONE && !numericMode && !symbolsPage, miniNineStrokeNow()
        )

    /** 展开挂起时的恢复入口小条（回小方块形态）；只在门槛成立时出现。 */
    private fun addMiniRestoreChip(area: LinearLayout) {
        area.addView(TextView(this).apply {
            text = "恢复小键盘"
            textSize = fitTextSp(14f * settings.fontScale, 36f)
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = pressedBackground(
                skin().funcKeyBg, dp(Design.RADIUS_PILL).toFloat()
            )
            isClickable = true
            contentDescription = "恢复游戏小键盘"
            setOnClickListener { feedback(); miniSuspended = false; rebuildAll() }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(36f)
        ).apply {
            gravity = Gravity.START
            setMargins(dp(8f), dp(4f), 0, dp(4f))
        })
    }

    /**
     * 游戏小键盘外壳（照 2027-01-02 参考视频形态，0.1.3.5）：方框上方一条 pill——
     * 左组字区、「展开」钮（临时回全宽普通键盘）、拖动把手（⠿，拖整块方框）；
     * 下方是可滚内容区，九键/笔画与各面板都往里加。方框仍在系统 IME 窗口内，
     * 拖不动到别的 App 上面（系统限制），不假装真悬浮；打字/候选/上屏走原路径。
     */
    private fun buildMiniShell(area: LinearLayout, pillText: String): LinearLayout {
        val sizeDp = MiniKeyboardLogic.sizeDp(screenWidthDpNow())
        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(Design.RADIUS_CARD).toFloat()
                setColor(skin().bg)
                setStroke(dp(1f), Design.hairline(skin()))
            }
            elevation = dp(6f).toFloat()
            clipChildren = true
        }
        val stack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(stack, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(skin().funcKeyBg)
            setPadding(dp(10f), 0, dp(4f), 0)
        }
        pill.addView(TextView(this).apply {
            text = pillText
            textSize = fitTextSp(14f * settings.fontScale, MiniKeyboardLogic.PILL_DP)
            applyFont()
            setTextColor(skin().keyText)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            contentDescription = "当前组字"
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pill.addView(TextView(this).apply {
            text = "展开"
            textSize = fitTextSp(14f * settings.fontScale, MiniKeyboardLogic.PILL_DP)
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isClickable = true
            contentDescription = "展开为普通键盘"
            setOnClickListener { feedback(); miniSuspended = true; rebuildAll() }
        }, LinearLayout.LayoutParams(dp(48f), dp(MiniKeyboardLogic.PILL_DP)))
        val dragBtn = TextView(this).apply {
            text = "⠿"
            textSize = fitTextSp(16f * settings.fontScale, MiniKeyboardLogic.PILL_DP)
            applyFont(medium = true)
            setTextColor(skin().funcKeyText)
            gravity = Gravity.CENTER
            includeFontPadding = false
            contentDescription = "拖动小键盘"
        }
        pill.addView(dragBtn, LinearLayout.LayoutParams(
            dp(36f), dp(MiniKeyboardLogic.PILL_DP)
        ))
        stack.addView(pill, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(MiniKeyboardLogic.PILL_DP)
        ))
        dragBtn.setOnTouchListener { _, event ->
            val lp = container.layoutParams as? LinearLayout.LayoutParams
                ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    miniDragStartX = event.rawX
                    miniDragStartY = event.rawY
                    miniDragBaseX = miniOffsetXPx
                    miniDragBaseY = miniOffsetYPx
                    miniDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - miniDragStartX
                    val dy = event.rawY - miniDragStartY
                    if (!miniDragging &&
                        (abs(dx) > dp(4f) || abs(dy) > dp(4f))
                    ) {
                        miniDragging = true
                    }
                    if (miniDragging) {
                        val (x, y) = MiniKeyboardLogic.clampOffsetPx(
                            miniDragBaseX + dx.toInt(), miniDragBaseY + dy.toInt(),
                            container.width, container.height, area.width, area.height
                        )
                        miniOffsetXPx = x
                        miniOffsetYPx = y
                        lp.leftMargin = x
                        lp.topMargin = y
                        container.layoutParams = lp
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    miniDragging = false
                    true
                }
                else -> false
            }
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        stack.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val lp = LinearLayout.LayoutParams(
            dp(sizeDp), dp(MiniKeyboardLogic.heightDp(settings.keyHeightScale))
        )
        lp.gravity = Gravity.START or Gravity.TOP
        lp.leftMargin = miniOffsetXPx
        lp.topMargin = miniOffsetYPx
        area.addView(container, lp)
        return content
    }

    private fun buildMiniKeys(area: LinearLayout, stroke: Boolean) {
        val inner = buildMiniShell(area, composing)
        if (stroke) buildStrokeKeys(inner) else buildNineKeys(inner)
    }

    /** 小键盘模式下工具箱/表情/符号/语言的小方块版：同一外壳，内容照原 builder。 */
    private fun buildMiniPanel(area: LinearLayout) {
        val inner = buildMiniShell(area, "")
        when (panel) {
            Panel.TOOLBOX -> buildToolbox(inner)
            Panel.EMOJI -> buildEmojiPanel(inner)
            Panel.SYMBOLS -> buildSymbolsPanel(inner)
            Panel.LANG -> buildLangPanel(inner)
            else -> buildToolbox(inner)
        }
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
        fun columnKey(col: LinearLayout, key: Key, rows: Int = 1): View {
            val view = keyView(key, rows)
            view.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, keyHeight(rows)
            ).apply { setMargins(dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f)) }
            col.addView(view)
            return view
        }
        fun nineKey(digit: Char, letters: String) =
        Key(letters, sub = digit.toString(), desc = "$digit $letters，长按滑动选择单键候选", bubble = letters,
            slideOptions = T9LongPress.options(digit, letters),
            onSlidePick = nineSlidePick(digit)) { onChar(digit) }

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
        columnKey(leftCol, Key("符", func = true, desc = "符号，点按打开符号键盘") {
                feedback(); showSymbolsPage(); rebuildKeyboard()
            })

        // 1/4/7/123 列：1 键组字时变分词
        val col1 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[1])
        nineOneKey = columnKey(col1, Key(
            "@/.", sub = "1", desc = "1 @/.，长按滑动选择", bubble = "@/.",
            slideOptions = listOf("1", "@", "/", "."),
            onSlidePick = { opt ->
                feedback()
                if (opt == "1") {
                    commitComposingRaw()
                    commitText("1")
                } else {
                    onPunctuation(opt)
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
                feedback(); showNumericPage(); rebuildKeyboard()
            })

        // 2/5/8/空格 列
        val col2 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[2])
        columnKey(col2, nineKey('2', "ABC"))
        columnKey(col2, nineKey('5', "JKL"))
        columnKey(col2, nineKey('8', "TUV"))
        columnKey(col2, Key(
            "空格", sub = "0·语音", desc = "空格，点按选词，长按语音输入，滑动移光标",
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
        columnKey(col4, Key("⌫", func = true,
                sub = DeleteLogic.LONG_PRESS_HINT,
                desc = "删除，长按清空组字和输入框文字",
                longAction = { onDeleteLongPressClear() }) { onDelete() })
        columnKey(col4, Key("重输", func = true, desc = "重输，清空当前拼音") {
                feedback()
                composing = ""
                shuangpinRaw = ""
                editSegment = null
                editFresh = false
                lockedSyllables = emptyList()
                nineSeparators = emptySet()
                candidates = emptyList()
                // 重输（清空键）同口径清联想：删空后不许旧联想复活
                associationWords = emptyList()
                updateComposing()
            })
        columnKey(col4, Key("↵", func = true, desc = "回车") { onEnter() }, rows = 2)

        area.addView(columns, matchWrap())
    }

    /** 九键 1 键：无组字是 @/.，组字时变分词键。 */
    private fun updateNineOneKey(view: View) {
        val main = view.findViewWithTag<TextView>("key_main")
        val sub = view.findViewWithTag<TextView>("key_sub")
        if (composing.isEmpty()) {
            sub?.visibility = View.VISIBLE
            sub?.text = "1"
            main?.text="@/."
            view.contentDescription = "1 @/."
        } else {
            sub?.visibility = View.GONE
            main?.text = "分词"
            view.contentDescription = "分词，插入拼音隔断"
        }
    }

    /**
    * 九键左列：无组字时是标点竖排（， 。 ？ ！）；
    * 组字时变成音节筛选列——点选音节锁定该段，候选只保留以它开头的词，
    * 当前音节高亮（强调色底 + 白字）；列里没有「全部」项，解除锁定点已锁的最后一个音节再点一次。
    */
    private fun rebuildNineLeftColumn(container: LinearLayout) {
        // 打字途中每键都重建左列：先记住滚动位置，同锁定状态不跳回去
        // （旧逻辑每次重建新 ScrollView + 按选中项滚，是「左侧乱跳」的来源之一）
        val prevScrollY = (container.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        container.removeAllViews()
        fun item(label: String, highlighted: Boolean, desc: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            // 音节按长度给字号：zhang/chuang 不截断、不挤满列宽；标点保持 16
            val desiredSp = (if (label.all { it in 'a'..'z' }) {
                    Design.syllableTextSize(label)
                } else {
                    16f
                }) * settings.fontScale
            // 防裁：竖高按项高封顶，横宽按列宽封顶（长音节最易溢出列宽）
            val itemHeightDp = (KeyboardGeometry.keyHeightDp(
                3, settings.keyHeightScale
            ) + KeyboardGeometry.GAP_DP - 20f) / 4f
            var fittedSp = fitTextSp(desiredSp, itemHeightDp.coerceAtLeast(18f))
            if (label.all { it in 'a'..'z' }) {
                val columnWidthDp = resources.displayMetrics.widthPixels /
                    resources.displayMetrics.density * 0.9f / 5.0f - 6f
                val horizontalCapSp = columnWidthDp /
                    (0.62f * systemFontScale() * label.length.coerceAtLeast(1))
                fittedSp = minOf(fittedSp, horizontalCapSp)
            }
            textSize = fittedSp.coerceAtLeast(7f)
            applyFont(medium = highlighted)
            // 选中态克制：强调色字 + 浅色底，不整块饱和绿
            setTextColor(if (highlighted) skin().accent else skin().funcKeyText)
            gravity = Gravity.CENTER
            maxLines = 1
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            setPadding(dp(1f), 0, dp(1f), 0)
            background = pressedBackground(
                if (highlighted) Design.accentSoft(skin()) else skin().funcKeyBg,
                dp(Design.RADIUS_KEY).toFloat(), stroke = true
            )
            isClickable = true
            contentDescription = desc
            setOnClickListener { action() }
        }
        val eng = engine
        if (composing.isEmpty() || eng == null) {
            nineLeftLockKey = ""
            // 无组字：标点竖排四等分，行为不变
            listOf("，", "。", "？", "！").forEach { punct ->
                container.addView(
                    item(punct, false, "标点 $punct") { onPunctuation(punct) },
                    LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
                ).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) }
                )
            }
            return
        }
        // 组字：全部匹配音节可上下滚动到达（不固定 4 个、不图省事截断），
        // 每项高度为列高的四分之一，滚动与点选不冲突，选中态保持并滚到可见。
        // 音节少于 4 个时（如 23744 只有 ce/a）各项均分填满列高，
        // 不许下方大片空白像坏了一样。
        val options = eng.t9SyllableOptions(composing, lockedSyllables)
        val topSyllables = candidates.firstOrNull()?.pinyin
        ?.let { eng.segment(it).syllables } ?: emptyList()
        val current = topSyllables.getOrNull(lockedSyllables.size)
        ?: lockedSyllables.lastOrNull()
        val totalItems = options.size
        val fillColumn = totalItems in 1..4
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // 等高：列高扣掉每项上下边距后四等分，滚动时不压扁、不挤叠
        val itemHeight = (keyHeight(3) + dp(KeyboardGeometry.GAP_DP) - dp(20f)) / 4
        fun itemParams(): LinearLayout.LayoutParams =
        if (fillColumn) {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) }
        } else {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, itemHeight
            ).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) }
        }
        var selectedIndex = -1
        var index = 0
        // 拼音列没有「全部」项（已删）：开头显示的本来就是全部匹配，
        // 不留假切换；解除锁定点已锁的最后一个音节再点一次（toggleLock
        // 删最后一个），逐个点掉，或退格进锁定段由 pruneForEdit 解除。
        for (syl in options) {
            val selected = syl == current || syl == lockedSyllables.lastOrNull()
            if (selected && selectedIndex < 0) selectedIndex = index
            inner.addView(
                item(syl, selected, "音节 $syl，点选锁定") {
                    feedback()
                    // 点左列选音节是改当前段的另一条路径：先退出点段修改；
                    // 只接受与当前数字对得上的音节（刚解锁的最后一个除外，
                    // 那是点它取消锁定）——对不上是旧左列残留，不许错位锁定。
                    editSegment = null
                    editFresh = false
                    if (lockedSyllables.lastOrNull() != syl &&
                        !T9Filter.canLock(composing, lockedSyllables, syl)
                    ) {
                        return@item
                    }
                    lockedSyllables = T9Filter.toggleLock(lockedSyllables, syl)
                    updateComposing()
                },
                itemParams()
            )
            index++
        }
        if (fillColumn) {
            // 填满列高：不用滚动容器，权重均分（与无组字标点列同一几何）
            container.addView(inner, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            nineLeftLockKey = lockedSyllables.joinToString("'")
        } else {
            scroll.addView(inner)
            container.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            // 同一锁定内容内续打（停在顶部 prevScrollY=0 也算）：原样恢复滚动，
            // 绝不按变化中的当前音节自动滚——旧逻辑位置为 0 时会跳去滚到选中项，
            // 打字中途左列看起来乱跳；只有锁定内容变化（点选/解除/首次出现）
            // 才把当前音节滚到可见处。
            val lockKey = lockedSyllables.joinToString("'")
            if (nineLeftLockKey == lockKey) {
                scroll.post { scroll.scrollTo(0, prevScrollY) }
            } else if (selectedIndex > 3) {
                scroll.post { scroll.scrollTo(0, (selectedIndex - 3) * itemHeight) }
            }
            nineLeftLockKey = lockKey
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
        fun columnKey(col: LinearLayout, key: Key, rows: Int = 1): View {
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
                    textSize = fitTextSp(
                        16f * settings.fontScale,
                        (KeyboardGeometry.keyHeightDp(
                            3, settings.keyHeightScale
                        ) + KeyboardGeometry.GAP_DP) / 4f
                    )
                    applyFont(medium = true)
                    setTextColor(skin().funcKeyText)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = pressedBackground(
                    skin().funcKeyBg, dp(Design.RADIUS_KEY).toFloat(), stroke = true
                )
                    isClickable = true
                    contentDescription = "标点 $punct"
                    setOnClickListener { onPunctuation(punct) }
                }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            ).apply { setMargins(0, dp(2.5f), 0, dp(2.5f)) })
        }
        columnKey(leftCol, Key("符", func = true, desc = "符号，点按打开符号键盘") {
                feedback(); showSymbolsPage(); rebuildKeyboard()
            })
        // 1/4/7/返回列（系统数字框无返回时底键为空格左段的标点）
        val col1 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[1])
        columnKey(col1, digitKey('1'))
        columnKey(col1, digitKey('4'))
        columnKey(col1, digitKey('7'))
        if (numericPage && !numericMode) {
            columnKey(col1, Key("返回", func = true, desc = "返回拼音键盘") {
                    feedback(); backFromNumericPage(); rebuildKeyboard()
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
            "空格", sub = "长按语音", func = true,
            desc = "空格，长按语音输入",
            longAction = { startVoice() }
        ) { onSpace() })
        // 右功能列：删除 / . / 回车（跨 2 行，只一个回车）
        val col4 = column(KeyboardGeometry.NINE_COLUMN_WEIGHTS[4])
        columnKey(col4, Key("⌫", func = true,
                sub = DeleteLogic.LONG_PRESS_HINT,
                desc = "删除，长按清空组字和输入框文字",
                longAction = { onDeleteLongPressClear() }) { onDelete() })
        columnKey(col4, Key(".", func = true, desc = "小数点") {
                feedback(); commitText(".")
            })
        columnKey(col4, Key("↵", func = true, desc = "回车") { onEnter() }, rows = 2)
        area.addView(columns, matchWrap())
    }

    private fun buildSymbolKeys(area: LinearLayout) {
        // 符号键盘：分类页签（常用/中文/英文/数学/货币/特殊/括号/箭头/装饰/星座/棋牌/天气/单位，横滑）+
        // 四乘四网格（每页 16 个大键，类内分页）；底行返回/空格/删除/回车。
        val s = skin()
        // 分类多于六类后页签横滑：每签至少 52dp 不缩水，页签行仍是一行高，
        // 符号页总高不变（高度锁定口径不变）。
        val tabsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            // 滚动位置随时记下：整页重建（进符号页/旋屏）后按此恢复，
            // 页签条不跳回最前；程序恢复滚动时也会走这里写回同一值，无害。
            setOnScrollChangeListener { _, scrollX, _, _, _ -> symbolTabsScrollX = scrollX }
        }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tabViews = mutableListOf<TextView>()
        val tabWidthPx = maxOf(
            dp(52f),
            resources.displayMetrics.widthPixels / Symbols.CATEGORIES.size
        )
        Symbols.CATEGORIES.forEachIndexed { index, cat ->
            val selected = index == symbolCategory
            val tabView = TextView(this).apply {
                text = cat.name
                textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 36f)
                applyFont(medium = selected)
                setTextColor(if (selected) s.accent else Design.textSecondary(s))
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = GradientDrawable().apply {
                    cornerRadius = dp(Design.RADIUS_PILL).toFloat()
                    setColor(if (selected) Design.accentSoft(s) else s.bg)
                }
                isClickable = true
                contentDescription = "符号分类 ${cat.name}"
                // 点分类只就地刷新（高亮+下方网格），页签条不重建不滚动：
                // 旧写法整页 rebuildKeyboard 把新页签条滚动位置归零，靠后的
                // 分类点完被顶回最前、前面的分类闪一下（0.1.3.7 真机仍复现）
                setOnClickListener { feedback(); selectSymbolCategory(index) }
            }
            tabViews += tabView
            tabs.addView(tabView, LinearLayout.LayoutParams(tabWidthPx, dp(36f)).apply {
                setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
            })
        }
        symbolTabViews = tabViews
        tabsScroll.addView(tabs)
        area.addView(tabsScroll, matchWrap())
        // 整页重建路径把新页签条恢复到离开前的横滑位置（不是滚向选中项）：
        // 立刻 set 在布局前定住 + post 在布局钳制后复核同值，都只恢复原位。
        if (symbolTabsScrollX > 0) {
            tabsScroll.scrollX = symbolTabsScrollX
            tabsScroll.post { tabsScroll.scrollTo(symbolTabsScrollX, 0) }
        }
        // 页签条不滚动（0.1.3.7 真机反馈「就是在哪里点的就在哪不用动光标」）：
        // 点中哪个分类就停在哪个位置，不把选中项移到最前、页签条与选中指示
        // 不跳位，只切换下方分类内容；点分类不碰宿主组字/文字光标。
        // 整类 40 个符号一次铺进可滚动网格（不再分页条）：滚动区高度按
        // 「九键总高 - 页签 - 底行」算，符号页总高与九键相同、切换不跳高
        //（实机反馈）。符号多于一屏时上下滑看全。
        val gridScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gridScroll.addView(grid)
        symbolGridView = grid
        symbolGridScrollView = gridScroll
        area.addView(gridScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(KeyboardGeometry.symbolGridHeightDp(settings.keyHeightScale))
        ))
        fillSymbolGrid(grid)
        addRow(area, listOf(
        Key("返回", weight = Symbols.BOTTOM_WEIGHTS[0], func = true,
            desc = if (numericMode || numericPage) "返回数字键盘" else "返回字母键盘") {
            feedback(); backFromSymbolsPage(); rebuildKeyboard()
        },
        Key("空格", sub = "长按语音", weight = Symbols.BOTTOM_WEIGHTS[1],
        desc = "空格，长按语音输入",
        longAction = { startVoice() }) { onSpace() },
        Key("⌫", weight = Symbols.BOTTOM_WEIGHTS[2], func = true,
            sub = DeleteLogic.LONG_PRESS_HINT,
            desc = "删除，长按清空组字和输入框文字",
            longAction = { onDeleteLongPressClear() }) { onDelete() },
        Key("↵", weight = Symbols.BOTTOM_WEIGHTS[3], func = true, desc = "回车") { onEnter() }
        ))
    }

    /** 按当前分类把符号网格填满（进符号页整建、点分类就地刷新共用同一填充）。 */
    private fun fillSymbolGrid(grid: LinearLayout) {
        val cat = Symbols.CATEGORIES[symbolCategory.coerceIn(0, Symbols.CATEGORIES.lastIndex)]
        cat.symbols.chunked(Symbols.COLUMNS).forEach { rowStr ->
            val keys = rowStr.map { ch ->
                Key(
                    ch.toString(),
                    longPress = Symbols.LONG_PRESS[ch] ?: emptyList(),
                    desc = "符号 $ch"
                ) { onPunctuation(ch.toString()) }
            }.toMutableList()
            while (keys.size < Symbols.COLUMNS) keys += Key("", func = true) {}
            addRow(grid, keys)
        }
    }

    /**
     * 点符号分类：只就地刷新页签高亮 + 下方网格内容，页签条本体与它的
     * 滚动位置一点不动（靠后的分类点完还停在原处，前面的分类不被顶开、
     * 不闪），也不碰宿主组字/文字光标。只有活引用失效（网格还没登记）
     * 才回落整页重建兜底。
     */
    private fun selectSymbolCategory(index: Int) {
        symbolCategory = index
        symbolPageIndex = 0
        val grid = symbolGridView
        if (grid == null) {
            rebuildKeyboard()
            return
        }
        val s = skin()
        symbolTabViews.forEachIndexed { i, tv ->
            val selected = i == index
            tv.setTextColor(if (selected) s.accent else Design.textSecondary(s))
            tv.background = GradientDrawable().apply {
                cornerRadius = dp(Design.RADIUS_PILL).toFloat()
                setColor(if (selected) Design.accentSoft(s) else s.bg)
            }
            tv.applyFont(medium = selected)
        }
        grid.removeAllViews()
        fillSymbolGrid(grid)
        // 新分类内容从顶部看起；这只是下方内容区的纵滚归零，与页签条横滚无关
        symbolGridScrollView?.scrollTo(0, 0)
    }

    // ---------------- 面板 ----------------

    private fun panelTitle(area: LinearLayout, title: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val tv = TextView(this).apply {
            text = title
            textSize = (if (title.length > 11) Design.TEXT_TAB
            else Design.TEXT_PANEL_TITLE) * settings.fontScale
            applyFont(medium = true)
            setTextColor(skin().candidateText)
            maxLines = 1
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setPadding(dp(14f), dp(6f), dp(6f), dp(4f))
        }
        row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val back = TextView(this).apply {
            text = if (panel == Panel.CANDIDATES) "收起" else "返回键盘"
            textSize = Design.TEXT_TAB * settings.fontScale
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(14f), dp(6f), dp(14f), dp(4f))
            isClickable = true
            setOnClickListener {
                if (panel == Panel.VOICE) {
                    // 语音面板点「返回键盘」=取消识别并关麦，不能只换界面留着麦克风在录
                    cancelVoice()
                } else {
                    val wasCandidates = panel == Panel.CANDIDATES
                    panel = Panel.NONE
                    rebuildKeyboard()
                    if (!(wasCandidates && refreshExpandIconOnly())) rebuildCandidates()
                }
            }
        }
        row.addView(back)
        area.addView(row, matchWrap())
    }

    private fun gridButtons(
        area: LinearLayout,
        items: List<Pair<String, () -> Unit>>,
        columns: Int = 4,
        heightDp: Float = 52f,
        longAction: ((String) -> Unit)? = null,
        viewportHeightDp: Float? = null
    ) {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val screenWidthDp = screenWidthDpNow()
        items.chunked(columns).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEach { (label, action) ->
                val cell: View = if (label.contains("\n")) {
                    // 两行格（工具箱/键盘选择）：图标行+标签行固定高，同一行四格
                    // 顶部/底部/高度只由 heightDp 与统一边距决定，与标签内容无关；
                    // 图标与标签各自居中、基线同行对齐；标签按格宽算字号单行显示，
                    // 中文标签不折行、不切尾字（0.1.3.4 真机：旧单 TextView 三行挤爆格高）。
                    val iconText = label.substringBefore("\n")
                    val text = label.substringAfter("\n").replace("\n", " ")
                    val innerW = ToolboxLayout.cellInnerWidthDp(screenWidthDp, columns)
                    val labelView = TextView(this).apply {
                        this.text = text
                        val fitted = ToolboxLayout.labelSp(
                            text, innerW, Design.TEXT_PANEL_SMALL,
                            settings.fontScale, systemFontScale()
                        )
                        textSize = fitTextSp(
                            fitted * settings.fontScale,
                            ToolboxLayout.labelRowHeightDp(heightDp), 1
                        )
                        applyFont()
                        setTextColor(skin().keyText)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        includeFontPadding = false
                        isClickable = false
                        contentDescription = text
                    }
                    val iconView = TextView(this).apply {
                        this.text = iconText
                        textSize = fitTextSp(
                            17f * settings.fontScale,
                            ToolboxLayout.iconRowHeightDp(heightDp), 1
                        )
                        applyFont()
                        setTextColor(skin().keyText)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        includeFontPadding = false
                        isClickable = false
                    }
                    LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(
                            dp(ToolboxLayout.CELL_PAD_X_DP),
                            dp(ToolboxLayout.CELL_PAD_TOP_DP),
                            dp(ToolboxLayout.CELL_PAD_X_DP),
                            dp(ToolboxLayout.CELL_PAD_BOTTOM_DP)
                        )
                        background = pressedBackground(
                            skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                        )
                        isClickable = true
                        contentDescription = label
                        setOnClickListener { feedback(); action() }
                        if (longAction != null) {
                            setOnLongClickListener {
                                if (label.substringAfter('\n').startsWith("皮肤 ")) {
                                    feedback(); longAction.invoke(label); true
                                } else false
                            }
                        }
                        addView(iconView, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(ToolboxLayout.iconRowHeightDp(heightDp))
                        ))
                        addView(labelView, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(ToolboxLayout.labelRowHeightDp(heightDp))
                        ))
                    }
                } else {
                    TextView(this).apply {
                        this.text = label
                        val desiredSp = (when {
                            label.length > 6 -> Design.TEXT_PANEL_SMALL
                            label.length > 4 -> Design.TEXT_TAB
                            else -> Design.TEXT_PANEL_ITEM
                        }) * settings.fontScale
                        val lineCount = if (label.length > 6) 2 else 1
                        textSize = fitTextSp(desiredSp, heightDp, lineCount)
                        applyFont()
                        setTextColor(skin().keyText)
                        gravity = Gravity.CENTER
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        includeFontPadding = false
                        setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
                        background = pressedBackground(
                            skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                        )
                        isClickable = true
                        contentDescription = label
                        setOnClickListener { feedback(); action() }
                        if (longAction != null) {
                            setOnLongClickListener {
                                if (label.substringAfter('\n').startsWith("皮肤 ")) {
                                    feedback(); longAction.invoke(label); true
                                } else false
                            }
                        }
                    }
                }
                val lp = LinearLayout.LayoutParams(0, dp(heightDp), 1f)
                lp.setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
                cell.layoutParams = lp
                row.addView(cell)
            }
            repeat(columns - chunk.size) {
                row.addView(View(this), LinearLayout.LayoutParams(
                    0, dp(heightDp), 1f
                ).apply { setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) })
            }
            container.addView(row, matchWrap())
        }
        scroll.addView(container)
        // 视口高：调用方给了按行数算的准高就用准高（工具箱多行无死空白）；
        // 没给保持旧口径（四行+边距）；横屏统一钳进横屏预算，滚到底够得着最后一行。
        val wanted = viewportHeightDp ?: (heightDp * 4 + 24)
        val viewport = KeyboardGeometry.scrollHeightDp(
            wanted, isLandscapeNow(), screenHeightDpNow()
        )
        area.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(viewport)
        ))
    }

    private fun buildToolbox(area: LinearLayout) {
        panelTitle(area, "工具箱")
        // 项目顺序由 DropdownLogic.TOOLBOX_LABELS 定（更多设置在最后），
        // 动态状态（抬高数值/单手/夜间/繁体/皮肤名）拼在标签后面显示。
        val skinLabel = when {
            settings.nightMode -> "皮肤 夜间"
            settings.hasCustomSkin -> "皮肤 自定义"
            else -> "皮肤 ${Skins.ALL[settings.skin.coerceIn(0, Skins.ALL.size - 1)].name}"
        }
        val actions = mapOf<String, Pair<String, () -> Unit>>(
            "键盘调节" to ("键盘调节" to {
                adjustOriginal = AdjustLogic.Snapshot(
                settings.keyHeightScale, settings.fontScale, settings.raiseDp
            )
                panel = Panel.ADJUST; rebuildKeyboard()
            }),
            "抬高" to ("抬高 ${settings.raiseDp}" to {
                settings.raiseDp = when (settings.raiseDp) {
                    0 -> 14; 14 -> 28; 28 -> 42; else -> 0
                }
                store.saveSettings(settings); rebuildAll()
            }),
            "快捷翻译" to ("快捷翻译" to { openTranslateMode() }),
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
            "中文联想" to ("中文联想 ${if (settings.chineseAssoc) "开" else "关"}" to {
                settings.chineseAssoc = !settings.chineseAssoc
                if (!settings.chineseAssoc) associationWords = emptyList()
                store.saveSettings(settings); rebuildAll()
            }),
            "皮肤" to (skinLabel to {
                if (SkinButtonRoute.destination(longPress = false) ==
                    SkinButtonRoute.Destination.CYCLE_PRESET_IN_IME
                ) {
                    settings.skin = (settings.skin + 1) % Skins.ALL.size
                    settings.nightMode = false
                    store.saveSettings(settings); rebuildAll()
                }
            }),
            "游戏小键盘" to ("游戏小键盘 ${if (settings.miniKeyboard) "开" else "关"}" to {
                settings.miniKeyboard = !settings.miniKeyboard
                miniSuspended = false
                miniOffsetXPx = 0; miniOffsetYPx = 0
                store.saveSettings(settings)
                // 照参考视频口径：开/关都弹提示；非游戏模式开启只待命不弹出
                Toast.makeText(
                    this,
                    MiniKeyboardLogic.miniToast(
                        settings.miniKeyboard, miniGameActiveNow()
                    ),
                    Toast.LENGTH_LONG
                ).show()
                rebuildAll()
            }),
            "游戏模式" to ("游戏模式 ${if (settings.gameMode) "开" else "关"}" to {
                settings.gameMode = !settings.gameMode
                miniOffsetXPx = 0; miniOffsetYPx = 0
                store.saveSettings(settings); rebuildAll()
            }),
            "自定义皮肤" to ("自定义皮肤" to {
                panel = Panel.CUSTOM_SKIN; rebuildKeyboard()
            }),
            "定制工具栏" to ("定制工具栏" to { panel = Panel.TOOLBAR_CUSTOM; rebuildKeyboard()}),
            "帮助与反馈" to ("帮助与反馈" to { openMain()}),
            "更多设置" to ("更多设置" to { panel = Panel.MORE; rebuildKeyboard()})
        )
        // 图标统一线条/几何字形，不用彩色 emoji
        val icons = mapOf(
            "键盘调节" to "⌨", "快捷翻译" to "译", "抬高" to "↑", "按键反馈" to "♪", "单手" to "◐",
            "夜间" to "☾", "繁体" to "繁", "中文联想" to "联", "皮肤" to "◑",
            "游戏小键盘" to "▣", "游戏模式" to "游", "自定义皮肤" to "✦", "定制工具栏" to "☰",
            "帮助与反馈" to "?", "更多设置" to "⚙"
        )
        val items = DropdownLogic.TOOLBOX_LABELS.mapNotNull { label ->
            actions[label]?.let { (text, action) ->
                "${icons[label] ?: "•"}\n$text" to action
            }
        }
        gridButtons(
            area, items, columns = 4, heightDp = ToolboxLayout.CELL_HEIGHT_DP,
            viewportHeightDp = ToolboxLayout.gridViewportHeightDp(
                (items.size + 3) / 4, ToolboxLayout.CELL_HEIGHT_DP
            ),
            longAction = { label ->
                if (label.substringAfter('\n').startsWith("皮肤 ") &&
                    SkinButtonRoute.destination(longPress = true) ==
                    SkinButtonRoute.Destination.OPEN_APP_CUSTOM_SKIN
                ) {
                    openCustomSkinInApp()
                }
            }
        )
    }

    /**
    * 键盘调节（紧凑小面板 + 实时预览）：面板只占键盘上方一小条
    * （标题 36dp + 三行滑杆各 36dp + 提示行 22dp = 166dp，
    * 见 Design.ADJUST_PANEL_DP），下方真键盘完整可见可试打。
    * 拖动滑杆高度/字号/抬高立即变化，松手保存，取消恢复原值。
    * 文案只有高度/字体/抬高与取消/完成/恢复默认，无密码/锁定/付费字样。
    */
    private fun buildAdjustPanel(area: LinearLayout) {
        if (adjustOriginal == null) {
            adjustOriginal = AdjustLogic.Snapshot(
                settings.keyHeightScale, settings.fontScale, settings.raiseDp
            )
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(Design.RADIUS_CARD).toFloat()
                setColor(Design.accentSoft(skin()))
                setStroke(dp(1f), Design.hairline(skin()))
            }
            setPadding(dp(6f), dp(2f), dp(6f), dp(4f))
        }
        // 标题行：取消 / 键盘调节 / 完成（36dp，按钮克制）
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun titleButton(label: String, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = Design.TEXT_TAB
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
            isClickable = true
            contentDescription = label
            setOnClickListener { feedback(); action() }
        }
        titleRow.addView(titleButton("取消") {
                adjustOriginal?.let {
                    settings.keyHeightScale = it.keyHeightScale
                    settings.fontScale = it.fontScale
                    settings.raiseDp = it.raiseDp
                }
                adjustOriginal = null
                store.saveSettings(settings)
                panel = Panel.NONE
                rebuildAll()
            })
        titleRow.addView(TextView(this).apply {
                text = "键盘调节"
                textSize = Design.TEXT_PANEL_TITLE
                applyFont(medium = true)
                setTextColor(skin().candidateText)
                gravity = Gravity.CENTER
                includeFontPadding = false
                minimumHeight = dp(Design.ADJUST_TITLE_DP)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(titleButton("完成") {
                adjustOriginal = null
                store.saveSettings(settings)
                panel = Panel.NONE
                rebuildAll()
            })
        card.addView(titleRow, matchWrap())

        fun sliderRow(
            label: String,
            max: Int,
            progress: Int,
            valueText: () -> String,
            onChange: (Int) -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8f), 0, dp(8f), 0)
            }
            row.addView(TextView(this).apply {
                    text = label
                    textSize = Design.TEXT_PANEL_ITEM
                    applyFont(medium = true)
                    setTextColor(skin().candidateText)
                    gravity = Gravity.CENTER_VERTICAL
                    includeFontPadding = false
                    minimumHeight = dp(Design.ADJUST_ROW_DP)
                }, LinearLayout.LayoutParams(dp(40f), ViewGroup.LayoutParams.WRAP_CONTENT))
            val valueLabel = TextView(this).apply {
                text = valueText()
                textSize = Design.TEXT_PANEL_SMALL
                applyFont()
                setTextColor(Design.textSecondary(skin()))
                gravity = Gravity.CENTER
                includeFontPadding = false
                minimumHeight = dp(Design.ADJUST_ROW_DP)
            }
            val seek = SeekBar(this).apply {
                this.max = max
                this.progress = progress
                contentDescription = "${label}调节滑杆"
                progressTintList = ColorStateList.valueOf(skin().accent)
                thumbTintList = ColorStateList.valueOf(skin().accent)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                        seekBar: SeekBar?, value: Int, fromUser: Boolean
                    ) {
                            if (!fromUser) return
                            onChange(value)
                            valueLabel.text = valueText()
                            refreshAdjustPreview()
                        }
                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                        override fun onStopTrackingTouch(seekBar: SeekBar?) {
                            // 松手保存：拖动中只预览不落盘
                            store.saveSettings(settings)
                        }
                    })
            }
            row.addView(seek, LinearLayout.LayoutParams(
                0, dp(Design.ADJUST_ROW_DP), 1f
            ))
            row.addView(valueLabel, LinearLayout.LayoutParams(
                dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            card.addView(row, matchWrap())
        }

        sliderRow(
            "高度", AdjustLogic.HEIGHT_STEPS,
            AdjustLogic.heightProgress(settings.keyHeightScale),
            { "%.0f%%".format(settings.keyHeightScale * 100) }
        ) { settings.keyHeightScale = AdjustLogic.heightFromProgress(it) }
        sliderRow(
            "字体", AdjustLogic.FONT_STEPS,
            AdjustLogic.fontProgress(settings.fontScale),
            { "%.0f%%".format(settings.fontScale * 100) }
        ) { settings.fontScale = AdjustLogic.fontFromProgress(it) }
        sliderRow(
            "抬高", AdjustLogic.RAISE_MAX,
            AdjustLogic.raiseProgress(settings.raiseDp),
            { "${settings.raiseDp}dp" }
        ) { settings.raiseDp = AdjustLogic.raiseFromProgress(it) }

        // 提示行：说明 + 恢复默认；行高为最小高度，系统字体放大时按文字实际高生长，不被卡片下缘切掉
        val hintRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8f), 0, dp(2f), 0)
        }
        hintRow.addView(TextView(this).apply {
                text = "拖动滑杆，键盘实时预览"
                textSize = Design.TEXT_PANEL_SMALL
                applyFont()
                setTextColor(Design.textSecondary(skin()))
                gravity = Gravity.CENTER_VERTICAL
                includeFontPadding = false
                minimumHeight = dp(Design.ADJUST_HINT_DP)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hintRow.addView(titleButton("恢复默认") {
                settings.keyHeightScale = 1f
                settings.fontScale = 1f
                settings.raiseDp = 0
                store.saveSettings(settings)
                rebuildKeyboard()
                rebuildCandidates()
            })
        card.addView(hintRow, matchWrap())

        // 调节条在键盘区内：FrameLayout 里真键盘贴底、滑杆卡悬浮覆盖键盘上部，
        // 总占高就是键盘本身，键盘上方不额外占空间、不把键盘顶下去。
        // 拖动滑杆键盘本体实时变化（高度/字号/抬高），下部键位可直接试打。
        val frame = FrameLayout(this)
        val preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        adjustPreviewArea = preview
        adjustPreviewSnapshot = AdjustLogic.Snapshot(
            settings.keyHeightScale, settings.fontScale, settings.raiseDp
        )
        frame.addView(preview, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))
        frame.addView(card, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply { setMargins(dp(6f), dp(4f), dp(6f), 0) })
        area.addView(frame, matchWrap())
        buildKeys(preview)
    }

    /**
     * 调节滑杆拖动：抬高边距立刻生效（跟手）；高度/字体预览不再在每个
     * 进度事件里整块重建键盘（旧实现拖动掉帧、滑杆像不灵敏），
     * 合并到下一帧只重建一次，且只改抬高时不重建、只改高度时不重建候选栏。
     */
    private fun refreshAdjustPreview() {
        root?.setPadding(
            dp(Design.PAD_BAR_H), dp(2f), dp(Design.PAD_BAR_H), rootBottomPaddingPx()
        )
        if (adjustPreviewScheduled) return
        adjustPreviewScheduled = true
        Choreographer.getInstance().postFrameCallback {
            adjustPreviewScheduled = false
            applyAdjustPreview()
        }
    }

    private fun applyAdjustPreview() {
        if (panel != Panel.ADJUST) return
        val preview = adjustPreviewArea ?: return
        val current = AdjustLogic.Snapshot(
            settings.keyHeightScale, settings.fontScale, settings.raiseDp
        )
        if (!AdjustLogic.needsPreviewRebuild(adjustPreviewSnapshot, current)) {
            adjustPreviewSnapshot = current
            return
        }
        val fontChanged = adjustPreviewSnapshot?.fontScale != current.fontScale
        adjustPreviewSnapshot = current
        nineLeftColumn = null
        nineOneKey = null
        fullShiftKey = null
        preview.removeAllViews()
        buildKeys(preview)
        if (fontChanged) rebuildCandidates()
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
    * 九种键盘全部接真实现：手写为模板匹配识别（覆盖常用字）、笔画为笔顺
    * 模糊查表、五笔为 86 码表、双拼走小鹤方案解码进全拼词库。
    */
    private fun buildKeyboardsPanel(area: LinearLayout) {
        panelTitle(area, "键盘选择")
        val icons = mapOf(
            KeyboardChoice.PINYIN_NINE to "▦",
            KeyboardChoice.PINYIN_FULL to "⌨",
            KeyboardChoice.ENGLISH_FULL to "EN",
            KeyboardChoice.MULTILINGUAL to "◎",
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
                    textSize = fitTextSp(
                        Design.TEXT_PANEL_ITEM * settings.fontScale, 84f,
                        if (choice.implemented) 2 else 3
                    )
                    setLineSpacing(dp(2f).toFloat(), 1.1f)
                    applyFont(medium = selected)
                    setTextColor(
                        when {
                            selected -> skin().accent
                            choice.implemented -> skin().keyText
                            else -> Design.textTertiary(skin())
                        }
                    )
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = pressedBackground(
                        if (selected) Design.accentSoft(skin()) else skin().keyBg,
                        dp(Design.RADIUS_CARD).toFloat(), stroke = true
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
                            resetKbPages()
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
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        area.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        panelTitle(content, "语言与键盘")
        fun sectionLabel(text: String) {
            content.addView(TextView(this).apply {
                    this.text = text
                    textSize = Design.TEXT_TAB * settings.fontScale
                    applyFont()
                    setTextColor(Design.textSecondary(skin()))
                    includeFontPadding = false
                    setPadding(dp(14f), dp(4f), dp(14f), dp(2f))
                }, matchWrap())
        }
        fun bigButton(label: String, selected: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = if (selected) "✓ $label" else label
            textSize = fitTextSp(17f * settings.fontScale, 54f)
            applyFont(medium = selected)
            setTextColor(if (selected) skin().accent else skin().keyText)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = pressedBackground(
                if (selected) Design.accentSoft(skin()) else skin().keyBg,
                dp(Design.RADIUS_CARD).toFloat(), stroke = true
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
            content.addView(row, matchWrap())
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
                when (mode) {
                    KeyboardMode.NINE -> "九键"
                    KeyboardMode.SHUANGPIN -> "双拼"
                    KeyboardMode.STROKE -> "笔画"
                    KeyboardMode.WUBI -> "五笔"
                    else -> "全键"
                },
                settings.keyboardMode == mode
            ) { setKeyboardMode(mode) }
            })
        content.addView(TextView(this).apply {
                text = "小提示：点按键盘上的中/英键，一下在中文和上次外语间切换；长按打开本面板。"
                textSize = Design.TEXT_TAB * settings.fontScale
                applyFont()
                setTextColor(Design.textSecondary(skin()))
                setPadding(dp(14f), dp(8f), dp(14f), dp(10f))
                setLineSpacing(0f, 1.25f)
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
                    textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 36f)
                    applyFont(medium = selected)
                    setTextColor(if (selected) skin().accent else Design.textSecondary(skin()))
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = pressedBackground(
                    if (selected) Design.accentSoft(skin()) else skin().funcKeyBg,
                    dp(Design.RADIUS_PILL).toFloat()
                )
                    isClickable = true
                    contentDescription = "剪贴板分类 $cat"
                    setOnClickListener { feedback(); clipCategory = cat; rebuildKeyboard() }
                }, LinearLayout.LayoutParams(0, dp(36f), 1f).apply {
                    setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
                })
        }
        tabRow.addView(TextView(this).apply {
                text = "编辑"
                textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 36f)
                applyFont(medium = true)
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
                    textSize = Design.TEXT_TAB * settings.fontScale
                    applyFont(medium = true)
                    setTextColor(Design.textSecondary(skin()))
                    setPadding(dp(12f), dp(6f), dp(12f), dp(4f))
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
                        textSize = Design.TEXT_PANEL_ITEM * settings.fontScale
                        applyFont()
                        setTextColor(skin().keyText)
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
                        background = GradientDrawable().apply {
                            cornerRadius = dp(Design.RADIUS_CARD).toFloat()
                            setColor(skin().keyBg)
                            setStroke(dp(1f), Design.hairline(skin()))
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
                ViewGroup.LayoutParams.MATCH_PARENT, cappedPxHeight(dp(220f))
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
            (if (clip.pinned) "固定 · " else "") + clip.text to {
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
                val text = label.removePrefix("固定 · ")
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
            setOnScrollChangeListener { _, scrollX, _, _, _ -> emojiTabsScrollX = scrollX }
        }
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (cat in categories) {
            val selected = cat.label == emojiCategory
            tabRow.addView(TextView(this).apply {
                    text = cat.label
                    textSize = fitTextSp(Design.TEXT_TAB * settings.fontScale, 36f)
                    applyFont(medium = selected)
                    setTextColor(if (selected) skin().accent else Design.textSecondary(skin()))
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(dp(14f), 0, dp(14f), 0)
                    background = pressedBackground(
                    if (selected) Design.accentSoft(skin()) else skin().funcKeyBg,
                    dp(Design.RADIUS_PILL).toFloat()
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
        // 重建后的新页签条恢复到点选前的横滑位置（只恢复原位、不滚向选中项）
        if (emojiTabsScrollX > 0) {
            tabScroll.scrollX = emojiTabsScrollX
            tabScroll.post { tabScroll.scrollTo(emojiTabsScrollX, 0) }
        }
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
        val items = Symbols.PANEL_ALL.map { ch ->
            ch.toString() to { onPunctuation(ch.toString())}
        }
        // 符号面板与键盘区同高（九键总高）：网格行高收紧到 42dp，整页在锁定高内滚动
        gridButtons(area, items, columns = 8, heightDp = 42f, viewportHeightDp = 192f)
    }



    // ---------------- 快捷翻译（细条模式，按参考视频形态） ----------------

    private fun translateSourceLang(text: String = translateSourceText): Lang =
        if (settings.translateSourceLang == "auto") {
            TranslateLogic.detectSource(text) ?: settings.lang
        } else Lang.fromCode(settings.translateSourceLang)

    private fun translateTargetLang(source: Lang = translateSourceLang()): Lang =
        if (settings.translateTargetLang.isNotBlank()) {
            Lang.fromCode(settings.translateTargetLang)
        } else if (source == Lang.ZH) {
            Lang.fromCode(TranslateLogic.sanitizePair(settings.translatePair))
        } else Lang.ZH

    private fun persistTranslateLanguages(sourceCode: String, target: Lang) {
        settings.translateSourceLang = sourceCode
        settings.translateTargetLang = target.code
        // 保留旧版中外互译记忆，供旧设置升级时继续使用。
        val source = if (sourceCode == "auto") translateSourceLang() else Lang.fromCode(sourceCode)
        if (source == Lang.ZH && target != Lang.ZH) settings.translatePair = target.code
        else if (target == Lang.ZH && source != Lang.ZH) settings.translatePair = source.code
        store.saveSettings(settings)
    }

    private fun cancelTranslateWork() {
        translateSession++
        translateBusy = false
        TranslateEngine.cancel()
    }

    /** 程序化改源文框文本：同步标记防 TextWatcher 重复触发重译。 */
    private fun setTranslateFieldText(text: String, cursor: Int? = null) {
        val et = translateField ?: run {
            translateSourceText = text
            return
        }
        translateSyncing = true
        try {
            et.setText(text)
        } finally {
            translateSyncing = false
        }
        translateSourceText = text
        val pos = (cursor ?: text.length).coerceIn(0, text.length)
        try {
            et.setSelection(pos)
        } catch (_: Exception) {
        }
    }

    /** 把一段文字插进源文框光标处（选区替换选区），随后整句重译。超长只收能装下的部分。 */
    private fun appendToTranslateSource(text: String) {
        if (!translateMode || text.isEmpty()) return
        val et = translateField ?: return
        val cur = et.text.toString()
        val start = et.selectionStart.coerceIn(0, cur.length)
        val end = et.selectionEnd.coerceIn(start, cur.length)
        val room = TranslateLogic.MAX_SOURCE_CHARS - (cur.length - (end - start))
        if (room <= 0) {
            Toast.makeText(
                this,
                "源文太长（超过 ${TranslateLogic.MAX_SOURCE_CHARS} 字），请删短后继续",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val ins = text.take(room)
        translateSyncing = true
        try {
            et.text.replace(start, end, ins)
        } finally {
            translateSyncing = false
        }
        translateSourceText = et.text.toString()
        try {
            et.setSelection(start + ins.length)
        } catch (_: Exception) {
        }
        scheduleTranslate()
        updateTranslateStrip()
    }

    private fun clearTranslateSource() {
        setTranslateFieldText("")
        scheduleTranslate()
        updateTranslateStrip()
    }

    private fun selectedTranslateDirection(text: String): Pair<Lang, Lang> =
        TranslateLogic.selectedDirection(
            settings.translateSourceLang,
            translateTargetLang(translateSourceLang(text)),
            text,
            settings.lang
        )

    /**
     * 源文变化后整句重译：译文以 setComposingText 写进宿主组字区（下划线预览，
     * 与普通组字同一通道，确认时 finishComposingText 即定稿上屏）。
     * 翻译期间宿主停留上一版译文（视频一致）；源文清空则清预览；
     * 翻译失败只 Toast 明说原因、保留上一版预览，绝不编造译文。
     * 迟到回调用会话代数丢弃，快速连打时以最后一次源文为准。
     */
    private fun scheduleTranslate() {
        if (!translateMode) return
        val source = translateSourceText
        val token = ++translateSession
        if (source.isBlank()) {
            translateBusy = false
            if (translatePreviewText.isNotEmpty()) {
                translatePreviewText = ""
                translatePreviewFor = ""
                ic()?.setComposingText("", 1)
                ic()?.finishComposingText()
            }
            updateTranslateStrip()
            return
        }
        val (sourceLang, targetLang) = selectedTranslateDirection(source)
        val problem = TranslateLogic.problem(sourceLang, targetLang, source)
        if (problem != null) {
            translateBusy = false
            if (problem == TranslateLogic.Problem.SAME_LANG) {
                Toast.makeText(this, "源语言与目标语言相同，请切换翻译方向", Toast.LENGTH_SHORT).show()
            }
            if (problem == TranslateLogic.Problem.TOO_LONG) {
                Toast.makeText(
                    this,
                    "源文太长（超过 ${TranslateLogic.MAX_SOURCE_CHARS} 字），请删短后继续",
                    Toast.LENGTH_SHORT
                ).show()
            }
            updateTranslateStrip()
            return
        }
        translateBusy = true
        updateTranslateStrip()
        TranslateEngine.translate(
            sourceLang, targetLang, source,
            onProgress = { _ -> },
            onSuccess = { result ->
                handler.post {
                    if (token != translateSession || !translateMode) return@post
                    translateBusy = false
                    translatePreviewText = result
                    translatePreviewFor = source
                    ic()?.setComposingText(result, 1)
                    updateTranslateStrip()
                }
            },
            onError = { error ->
                handler.post {
                    if (token != translateSession || !translateMode) return@post
                    translateBusy = false
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                    updateTranslateStrip()
                }
            }
        )
    }

    /** 同步细条外观：语言对标签、源文框占位语/文字色、清空×或转圈、关闭/确认。 */
    private fun updateTranslateStrip() {
        val row = translateStripRow ?: return
        row.visibility = if (translateMode) View.VISIBLE else View.GONE
        if (!translateMode) return
        val sk = skin()
        row.background = null
        val (sourceLang, targetLang) = selectedTranslateDirection(translateSourceText)
        translatePairView?.apply {
            text = TranslateLogic.directionLabel(sourceLang, targetLang) + " ⌄"
            setTextColor(sk.accent)
        }
        translateField?.apply {
            hint = TranslateLogic.sourcePlaceholder(sourceLang)
            if (text.toString() != translateSourceText) {
                translateSyncing = true
                try {
                    setText(translateSourceText)
                    setSelection(text.length)
                } catch (_: Exception) {
                } finally {
                    translateSyncing = false
                }
            }
            setTextColor(sk.keyText)
            setHintTextColor(Design.textTertiary(sk))
            background = pressedBackground(
                sk.keyBg, dp(Design.RADIUS_PILL).toFloat(), stroke = true
            )
        }
        translateClearView?.apply {
            visibility = if (!translateBusy && translateSourceText.isNotEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
            setTextColor(Design.textTertiary(sk))
        }
        translateSpinner?.visibility = if (translateBusy) View.VISIBLE else View.GONE
        translateActionView?.apply {
            val hasText = translateSourceText.isNotBlank()
            text = if (hasText) "确认" else "关闭"
            contentDescription = if (hasText) "确认翻译结果" else "关闭快捷翻译"
            setTextColor(sk.accent)
        }
    }

    /** 语言选择器：源/目标都可在五种输入语言中选，可互换；改方向不清源文。 */
    private fun showTranslatePairPopup() {
        translatePairPopup?.dismiss()
        val sk = skin()
        val sourceSetting = settings.translateSourceLang
        val source = translateSourceLang()
        val target = translateTargetLang(source)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pressedBackground(
                sk.bg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
            )
            setPadding(dp(12f), dp(10f), dp(12f), dp(8f))
        }
        card.addView(TextView(this).apply {
            text = "源语言          ⇄          目标语言"
            textSize = 15f * settings.fontScale
            applyFont(medium = true)
            setTextColor(sk.keyText)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, 0, 0, dp(6f))
        })
        fun addLanguageRow(label: String, codes: List<String>, selectedCode: String,
                           targetSide: Boolean) {
            card.addView(TextView(this).apply {
                text = label
                textSize = 12f * settings.fontScale
                applyFont()
                setTextColor(Design.textSecondary(sk))
                includeFontPadding = false
                setPadding(dp(2f), dp(4f), 0, dp(2f))
            })
            val scroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val choices = if (targetSide) codes.map { it to Lang.fromCode(it) }
                else codes.map { it to (if (it == "auto") null else Lang.fromCode(it)) }
            for ((code, lang) in choices) {
                val display = if (code == "auto") "自动" else when (lang) {
                    Lang.ZH -> "中"
                    Lang.EN -> "英"
                    Lang.DE -> "德"
                    Lang.JA -> "日"
                    Lang.KO -> "韩"
                    null -> code
                }
                val selected = code == selectedCode
                val conflicts = targetSide && lang == source ||
                    (!targetSide && lang != null && lang == target)
                row.addView(TextView(this).apply {
                    text = display
                    textSize = 14f * settings.fontScale
                    applyFont(medium = selected)
                    setTextColor(if (selected) sk.accent else if (conflicts) Design.textTertiary(sk) else sk.keyText)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    isClickable = !conflicts
                    contentDescription = "${if (targetSide) "目标" else "源"}语言${TranslateLogic.langLabel(lang ?: settings.lang)}"
                    background = pressedBackground(
                        if (selected) Design.accentSoft(sk) else sk.keyBg,
                        dp(Design.RADIUS_PILL).toFloat(), stroke = true
                    )
                    setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
                    setOnClickListener {
                        feedback()
                        val oldSource = source
                        val oldTarget = target
                        if (targetSide && lang != null && lang != oldSource) {
                            val newSourceCode = if (sourceSetting == "auto") oldSource.code else sourceSetting
                            persistTranslateLanguages(newSourceCode, lang)
                        } else if (!targetSide && code == "auto") {
                            val replacementTarget = if (oldTarget == settings.lang) {
                                if (settings.lang == Lang.ZH) Lang.EN else Lang.ZH
                            } else oldTarget
                            persistTranslateLanguages("auto", replacementTarget)
                        } else if (!targetSide && lang != null && lang != oldTarget) {
                            persistTranslateLanguages(lang.code, oldTarget)
                        }
                        translatePairPopup?.dismiss()
                        updateTranslateStrip()
                        scheduleTranslate()
                    }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36f)).apply {
                    setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
                })
            }
            scroll.addView(row)
            card.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40f)
            ))
        }
        addLanguageRow("源语言", listOf("auto") + Lang.entries.map { it.code },
            if (sourceSetting == "auto") "auto" else source.code, false)
        addLanguageRow("目标语言", Lang.entries.map { it.code }, target.code, true)
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun action(text: String, description: String, onClick: () -> Unit) {
            actions.addView(TextView(this).apply {
                this.text = text
                textSize = 14f * settings.fontScale
                applyFont(medium = true)
                setTextColor(sk.accent)
                gravity = Gravity.CENTER
                includeFontPadding = false
                isClickable = true
                contentDescription = description
                setPadding(dp(20f), dp(9f), dp(20f), dp(7f))
                setOnClickListener { feedback(); onClick() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        action("⇄ 互换", "交换源语言和目标语言") {
            if (source != target) {
                persistTranslateLanguages(target.code, source)
                translatePairPopup?.dismiss()
                updateTranslateStrip()
                scheduleTranslate()
            }
        }
        action("取消", "取消选择语言") { translatePairPopup?.dismiss() }
        card.addView(actions, matchWrap())
        val popup = PopupWindow(card, dp(300f), ViewGroup.LayoutParams.WRAP_CONTENT, true)
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.isOutsideTouchable = true
        translatePairPopup = popup
        val anchor = translateStripRow
        if (anchor != null && anchor.isAttachedToWindow) {
            val xoff = (anchor.width - dp(300f) - dp(8f)).coerceAtLeast(0)
            popup.showAsDropDown(anchor, xoff, dp(2f))
        }
    }

    /**
     * 开启快捷翻译细条（工具箱入口）。已开着时再点工具箱里的快捷翻译＝关闭
     * （与细条「关闭」同一条路径）。开启时清掉宿主侧正在显示的拼音组字
     * （置空组字再结束组字，不把拼音误上屏），主键盘保持原样照常打字。
     */
    private fun openTranslateMode() {
        if (translateMode) {
            closeTranslate()
            return
        }
        translatePairPopup?.dismiss()
        panel = Panel.NONE
        translateSession++
        translateBusy = false
        translatePreviewText = ""
        translatePreviewFor = ""
        translateMode = true
        setTranslateFieldText("")
        ic()?.setComposingText("", 1)
        ic()?.finishComposingText()
        rebuildKeyboard()
        rebuildCandidates()
        updateTranslateStrip()
    }

    /**
     * 「确认」：把宿主里的译文组字定稿上屏，清空源文框回到「关闭」，留在模式内
     * 可接着翻下一句（视频：确认后细条回占位语、按钮回「关闭」）。
     * 若还有组字没选，先把组字原样收进源文框并等重译，本次不确认。
     */
    private fun confirmTranslate() {
        if (!translateMode) return
        if (composing.isNotEmpty() || !hangulState.isEmpty || shuangpinRaw.isNotEmpty()) {
            commitComposingRaw()
            return
        }
        cancelTranslateWork()
        ic()?.finishComposingText()
        translatePreviewText = ""
        translatePreviewFor = ""
        setTranslateFieldText("")
        updateTranslateStrip()
    }

    /**
     * 「关闭」：退出细条模式。已有译文预览先定稿上屏不丢字；若还有未选组字，
     * 按普通路径原样上屏（模式已关，commitComposingRaw 走宿主）。源文框清空。
     */
    private fun closeTranslate() {
        if (!translateMode) return
        translatePairPopup?.dismiss()
        cancelTranslateWork()
        val hadPreview = translatePreviewText.isNotEmpty()
        translateMode = false
        if (hadPreview) ic()?.finishComposingText()
        translatePreviewText = ""
        translatePreviewFor = ""
        if (composing.isNotEmpty() || !hangulState.isEmpty ||
            shuangpinRaw.isNotEmpty()
        ) {
            commitComposingRaw()
        }
        setTranslateFieldText("")
        updateTranslateStrip()
        rebuildCandidates()
        rebuildKeyboard()
    }

    /**
     * 会话收尾（失焦/切输入框/隐藏键盘）：停任务、关弹窗、清源文与预览。
     * finishPreview=true 时先把译文预览定稿（不丢已翻好的句子）；
     * 切到新输入框时旧预览随旧编辑器一并失效，不定稿。
     */
    private fun teardownTranslateSession(finishPreview: Boolean) {
        if (!translateMode) return
        translatePairPopup?.dismiss()
        cancelTranslateWork()
        translateMode = false
        if (finishPreview && translatePreviewText.isNotEmpty()) {
            ic()?.finishComposingText()
        }
        translatePreviewText = ""
        translatePreviewFor = ""
        setTranslateFieldText("")
        updateTranslateStrip()
    }

    // ---------------- 语音输入 ----------------

    /**
    * 语音输入：系统 SpeechRecognizer，设备有端上识别用端上、没有走系统在线，
    * 中文优先、跟随当前语言。入口：长按空格（主）、工具栏语音图标（第二）。
    * 权限只在触发语音时检查；没权限跳主界面申请，不崩溃。
    */
    private fun startVoice() {
        feedback()
        if (voiceListening || panel == Panel.VOICE) {
            finishVoice()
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
        voiceRetriedOnline = false
        voiceFinishing = false
        voiceLevel = 0
        val session = ++voiceSession
        // 还没真连上识别服务前只说「准备中」，等 onReadyForSpeech 才说在听——
        // 不拿假状态冒充已经在录（真机反馈「语音依旧是假识别」的断点之一）
        voiceStatus = "准备中…等识别服务连上"
        voiceStartedAt = System.currentTimeMillis()
        panel = Panel.VOICE
        rebuildKeyboard()
        rebuildCandidates()
        // 每次从零创建识别器，不再复用上次会话的旧实例（出错/停录后复用会
        // 静默不起作用，看着像假按钮）；设备有端上识别用端上、没有就走系统
        // 在线默认，都不先硬塞离线优先（无离线包时旧写法首试立刻网络类报错）。
        destroyVoiceRecognizer()
        voiceUsedOnDevice = try {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        } catch (e: Exception) {
            false
        }
        val recognizer = try {
            createVoiceRecognizer(voiceUsedOnDevice)
        } catch (e: Exception) {
            voiceSession++
            Toast.makeText(this, "语音识别启动失败：${e.message}", Toast.LENGTH_LONG).show()
            panel = Panel.NONE
            rebuildKeyboard()
            rebuildCandidates()
            return
        }
        speechRecognizer = recognizer
        attachVoiceListener(session, recognizer)
        // 下一消息再拉起：给刚绑定的识别服务留一拍连接时间；期间被取消时
        // 会话代数已变，迟到的拉起会被拦下，不会隔着新界面偷偷开麦。
        voiceHandler.post {
            if (session == voiceSession) {
                startListeningInternal(
                    session, recognizer,
                    preferOffline = VoiceLogic.preferOffline(voiceUsedOnDevice)
                )
            }
        }
        scheduleVoiceWatchdog(session, 30_000L)
    }

    /** 按设备能力新建识别器：有端上识别用端上 SpeechRecognizer，否则系统默认。 */
    private fun createVoiceRecognizer(onDevice: Boolean): SpeechRecognizer =
        if (onDevice) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(applicationContext)
        } else {
            SpeechRecognizer.createSpeechRecognizer(applicationContext)
        }

    /** 销毁并清空当前识别器引用（下次从零创建）。 */
    private fun destroyVoiceRecognizer() {
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            // 已销毁，忽略
        }
        speechRecognizer = null
    }

    /** 只刷新语音面板内现成控件（状态/电平/临时文字），不整盘重建。 */
    private fun updateVoiceViews() {
        voiceStatusView?.let {
            if (it.isAttachedToWindow) it.text = voiceStatus
        }
        voiceMeterView?.let {
            if (it.isAttachedToWindow) it.text = VoiceLogic.meterText(voiceLevel)
        }
        voicePartialView?.let {
            if (it.isAttachedToWindow) {
                it.text = voicePartial.ifBlank { "（识别文字会出现在这里）" }
                it.setTextColor(
                    if (voicePartial.isBlank()) Design.textTertiary(skin())
                    else skin().candidateText
                )
            }
        }
    }

    private fun attachVoiceListener(session: Int, recognizer: SpeechRecognizer) {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (session != voiceSession) return
                voiceListening = true
                voiceStatus = "正在听…说完点「完成」"
                updateVoiceViews()
            }
            override fun onBeginningOfSpeech() {
                if (session != voiceSession) return
                voiceStatus = "正在听…"
                updateVoiceViews()
            }
            override fun onRmsChanged(rmsdB: Float) {
                if (session != voiceSession) return
                // 只刷新电平条：不再每帧整盘重建（旧写法把 rmsdB 直接无视、
                // 状态点按秒数假跳，是真机反馈「语音是假的」的断点之一）
                voiceLevel = VoiceLogic.meterLevel(rmsdB)
                voiceMeterView?.let {
                    if (it.isAttachedToWindow) it.text = VoiceLogic.meterText(voiceLevel)
                }
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (session != voiceSession) return
                voiceStatus = "识别中…"
                updateVoiceViews()
                scheduleVoiceWatchdog(session, 10_000L)
            }
            override fun onError(error: Int) {
                handleVoiceError(session, recognizer, error)
            }
            override fun onResults(results: Bundle?) {
                if (session != voiceSession) return
                voiceListening = false
                voiceFinishing = false
                voiceLevel = 0
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    commitText(text)
                } else {
                    Toast.makeText(
                        this@ShuxieImeService,
                        VoiceLogic.errorMessage(SpeechRecognizer.ERROR_NO_MATCH),
                        Toast.LENGTH_LONG
                    ).show()
                }
                voicePartial = ""
                destroyVoiceRecognizer()
                voiceSession++
                panel = Panel.NONE
                rebuildKeyboard()
                rebuildCandidates()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (session != voiceSession) return
                voicePartial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                updateVoiceViews()
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    /** 用给定偏好（离线优先/在线）真正拉起识别；启动抛异常时走失败收尾。 */
    private fun startListeningInternal(
        session: Int,
        recognizer: SpeechRecognizer,
        preferOffline: Boolean
    ) {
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
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer.startListening(intent)
            // 不在这里假置在听：等识别服务真回 onReadyForSpeech 才算开始听
        } catch (e: Exception) {
            if (session != voiceSession) return
            voiceListening = false
            voiceSession++
            if (speechRecognizer === recognizer) destroyVoiceRecognizer()
            Toast.makeText(this, "语音识别启动失败：${e.message}", Toast.LENGTH_LONG).show()
            panel = Panel.NONE
            rebuildKeyboard()
            rebuildCandidates()
        }
    }

    /** 识别错误收尾：端上识别网络类失败且未重试过时，销毁它改用在线识别器从零再试一次；其余销毁下次重建。 */
    private fun handleVoiceError(
        session: Int,
        recognizer: SpeechRecognizer,
        error: Int
    ) {
        if (session != voiceSession) return
        if (VoiceLogic.shouldRetryOnline(
                error, voiceRetriedOnline, voiceFinishing, voiceUsedOnDevice
            )
        ) {
            // 端上识别失败：旧实例状态不可靠，销毁后从零建在线识别器再试
            // （旧写法在原实例上再拉一次，经常不起作用——真机「假的」断点之一）
            voiceRetriedOnline = true
            voiceUsedOnDevice = false
            destroyVoiceRecognizer()
            val fresh = try {
                createVoiceRecognizer(onDevice = false)
            } catch (e: Exception) {
                null
            }
            if (fresh != null) {
                // 重试换新会话代数：旧识别器销毁后若有迟到回调，凭旧代数丢弃，
                // 不许串进这次在线会话（同代数复用是旧写法的竞态口子）
                val retrySession = ++voiceSession
                speechRecognizer = fresh
                attachVoiceListener(retrySession, fresh)
                voiceStatus = "准备中…等识别服务连上"
                updateVoiceViews()
                voiceHandler.post {
                    if (retrySession == voiceSession) {
                        startListeningInternal(retrySession, fresh, preferOffline = false)
                    }
                }
                scheduleVoiceWatchdog(retrySession, 30_000L)
                return
            }
        }
        voiceListening = false
        val finishing = voiceFinishing
        voiceFinishing = false
        voiceLevel = 0
        if (voicePartial.isNotBlank() &&
            (finishing || error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        ) {
            commitText(voicePartial)
        }
        voicePartial = ""
        // 出错后的识别器状态不可靠，一律销毁清空引用，下次点语音从零创建
        if (speechRecognizer === recognizer) {
            destroyVoiceRecognizer()
        } else {
            try {
                recognizer.destroy()
            } catch (e: Exception) {
                // 已销毁，忽略
            }
        }
        voiceSession++
        Toast.makeText(this, VoiceLogic.errorMessage(error), Toast.LENGTH_LONG).show()
        panel = Panel.NONE
        rebuildKeyboard()
        rebuildCandidates()
    }

    /**
     * 看门狗：识别服务挂死、既不回结果也不回错误时到点收尾。
     * 会话代数已变（已正常结束）则直接返回，保证只收尾一次。
     */
    private fun scheduleVoiceWatchdog(session: Int, delayMs: Long) {
        voiceHandler.postDelayed({
            if (session != voiceSession) return@postDelayed
            if (panel != Panel.VOICE && !voiceListening && !voiceFinishing) {
                return@postDelayed
            }
            // 还在听（用户说得久、超过首个 30 秒）：续期再等，不半路掐掉
            if (voiceListening && !voiceFinishing) {
                scheduleVoiceWatchdog(session, 30_000L)
                return@postDelayed
            }
            voiceListening = false
            voiceFinishing = false
            voiceLevel = 0
            if (voicePartial.isNotBlank()) {
                commitText(voicePartial)
            } else {
                Toast.makeText(
                    this,
                    VoiceLogic.errorMessage(SpeechRecognizer.ERROR_SPEECH_TIMEOUT),
                    Toast.LENGTH_LONG
                ).show()
            }
            voicePartial = ""
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                // 识别器已停，忽略
            }
            voiceSession++
            destroyVoiceRecognizer()
            panel = Panel.NONE
            rebuildKeyboard()
            rebuildCandidates()
        }, delayMs)
    }

    /**
     * 「完成」/再长按空格：停录后等最终结果（2 秒），等不到才用临时文字上屏。
     * 代数不变以便 onResults 正常落地，落地或看门狗收尾时自增作废迟到回调，
     * 临时文字与最终结果不会重复上屏。
     */
    private fun finishVoice() {
        if (voiceFinishing) return
        if (!voiceListening && panel != Panel.VOICE) return
        voiceFinishing = true
        voiceStatus = "识别中…"
        updateVoiceViews()
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            // 识别器已停，忽略
        }
        val session = voiceSession
        voiceHandler.postDelayed({
            if (session != voiceSession || !voiceFinishing) return@postDelayed
            voiceListening = false
            voiceFinishing = false
            if (voicePartial.isNotBlank()) commitText(voicePartial)
            voicePartial = ""
            voiceSession++
            destroyVoiceRecognizer()
            panel = Panel.NONE
            rebuildKeyboard()
            rebuildCandidates()
        }, 2_000L)
    }

    private fun stopVoice(commitPartial: Boolean) {
        if (commitPartial) finishVoice() else cancelVoice()
    }

    /** 只作废语音会话（不碰界面），供失焦/切输入框时调用。 */
    /** 只作废语音会话（不碰界面），供失焦/切输入框时调用。 */
    private fun invalidateVoice() {
        voiceSession++
        voiceFinishing = false
        voiceListening = false
        voicePartial = ""
        voiceLevel = 0
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            // 识别器已停，忽略
        }
        destroyVoiceRecognizer()
    }

    private fun cancelVoice() {
        invalidateVoice()
        panel = Panel.NONE
        rebuildKeyboard()
        rebuildCandidates()
    }

    /** 自定义皮肤：背景/按键底/按键文字/强调四排色板，点选即存盘生效，可恢复默认。
     *  内容套滚动区与键盘区等高，不把面板撑出屏幕；夜间优先于自定义（色板点选会关夜间）。 */
    /** 跳到 App 设置页上传皮肤背景图片/视频（系统选择器须在 Activity 里拉起）。 */
    private fun openSkinBgPicker(image: Boolean) {
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                setClass(this@ShuxieImeService, MainActivity::class.java)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra("skin_bg", if (image) "image" else "video")
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                this@ShuxieImeService,
                "打不开上传页面：${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun buildCustomSkinPanel(area: LinearLayout) {
        panelTitle(area, "自定义皮肤")
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun sectionLabel(text: String) {
            container.addView(TextView(this).apply {
                    this.text = text
                    textSize = Design.TEXT_TAB * settings.fontScale
                    applyFont()
                    setTextColor(Design.textSecondary(skin()))
                    includeFontPadding = false
                    setPadding(dp(14f), dp(6f), dp(14f), dp(2f))
                }, matchWrap())
        }
        fun swatchRow(current: Int, colors: List<Int>, onPick: (Int) -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            colors.forEach { color ->
                val selected = color == current
                row.addView(TextView(this).apply {
                        text = if (selected) "✓" else ""
                        textSize = fitTextSp(Design.TEXT_PANEL_ITEM * settings.fontScale, 40f)
                        applyFont(medium = true)
                        setTextColor(
                            if (Design.luminance(color) > 0.5f) 0xFF2B2620.toInt()
                            else 0xFFFFFFFF.toInt()
                        )
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        background = GradientDrawable().apply {
                            cornerRadius = dp(Design.RADIUS_CARD).toFloat()
                            setColor(color)
                            setStroke(
                                dp(if (selected) 2f else 1f),
                                if (selected) skin().accent else Design.hairline(skin())
                            )
                        }
                        isClickable = true
                        contentDescription = "颜色 #%06X".format(color and 0xFFFFFF)
                        setOnClickListener {
                            feedback()
                            onPick(color)
                            rebuildAll()
                        }
                    }, LinearLayout.LayoutParams(0, dp(40f), 1f).apply {
                        setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
                    })
            }
            container.addView(row, matchWrap())
        }
        fun applyCustom(
            bg: Int = settings.customBg, keyBg: Int = settings.customKeyBg,
            keyText: Int = settings.customKeyText, accent: Int = settings.customAccent
        ) {
            settings.customBg = bg; settings.customKeyBg = keyBg
            settings.customKeyText = keyText; settings.customAccent = accent
            settings.nightMode = false
            store.saveSettings(settings)
        }
        fun actionRow(text: String, desc: String, action: () -> Unit) {
            container.addView(TextView(this@ShuxieImeService).apply {
                    this.text = text
                    textSize = fitTextSp(Design.TEXT_PANEL_ITEM * settings.fontScale, 48f)
                    applyFont(medium = true)
                    setTextColor(skin().accent)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    background = pressedBackground(
                        skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                    )
                    isClickable = true
                    contentDescription = desc
                    setOnClickListener {
                        feedback()
                        action()
                    }
                }, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)
                ).apply { setMargins(dp(14f), dp(6f), dp(14f), dp(6f)) })
        }
        sectionLabel("键盘背景")
        swatchRow(settings.customBg, Skins.CUSTOM_BG_COLORS) { applyCustom(bg = it) }
        sectionLabel("按键底色")
        swatchRow(settings.customKeyBg, Skins.CUSTOM_KEY_BG_COLORS) { applyCustom(keyBg = it) }
        sectionLabel("按键文字")
        swatchRow(settings.customKeyText, Skins.CUSTOM_KEY_TEXT_COLORS) { applyCustom(keyText = it) }
        sectionLabel("强调色（首选候选/选中态）")
        swatchRow(settings.customAccent, Skins.CUSTOM_ACCENT_COLORS) { applyCustom(accent = it) }
        container.addView(TextView(this).apply {
                text = "恢复默认配色"
                textSize = fitTextSp(Design.TEXT_PANEL_ITEM * settings.fontScale, 48f)
                applyFont(medium = true)
                setTextColor(skin().accent)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = pressedBackground(
                    skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                )
                isClickable = true
                contentDescription = "恢复默认配色"
                setOnClickListener {
                    feedback()
                    applyCustom(bg = 0, keyBg = 0, keyText = 0, accent = 0)
                    rebuildAll()
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)
            ).apply { setMargins(dp(14f), dp(10f), dp(14f), dp(10f)) })
        // 透明度与毛玻璃：背景与按键各一份，应用页与本面板改同一份设置（Store）。
        // 背景：无媒体时对纯色底无变化；毛玻璃 = 系统实时模糊 + 乳白罩，模糊不可用时只剩乳白罩（降级）。
        // 按键：透明度下限 30% 保文字可读；改完即时生效（背景类不重解码，按键类重建键盘）。
        fun effectSlider(
            label: String, initial: Int, onDone: (Int) -> Unit
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14f), dp(2f), dp(14f), dp(2f))
            }
            val valueView = TextView(this).apply {
                text = "${initial.coerceIn(0, 100)}%"
                textSize = Design.TEXT_TAB * settings.fontScale
                applyFont(medium = true)
                setTextColor(skin().accent)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            row.addView(TextView(this).apply {
                text = label
                textSize = Design.TEXT_TAB * settings.fontScale
                applyFont()
                setTextColor(Design.textSecondary(skin()))
                includeFontPadding = false
                setPadding(0, 0, dp(8f), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(SeekBar(this).apply {
                max = 100
                progress = initial.coerceIn(0, 100)
                contentDescription = label
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        sb: SeekBar?, progress: Int, fromUser: Boolean
                    ) {
                        if (fromUser) valueView.text = "$progress%"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        onDone(sb?.progress ?: initial.coerceIn(0, 100))
                    }
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
            row.addView(valueView, LinearLayout.LayoutParams(dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT))
            container.addView(row, matchWrap())
        }
        sectionLabel("效果（松手后存盘生效）")
        effectSlider("背景透明度", settings.skinBgAlpha) { v ->
            settings.skinBgAlpha = v.coerceIn(0, 100)
            store.saveSettings(settings)
            applyBgEffects()
        }
        effectSlider("背景毛玻璃浓度", settings.skinBgFrost) { v ->
            settings.skinBgFrost = v.coerceIn(0, 100)
            store.saveSettings(settings)
            applyBgEffects()
        }
        effectSlider("按键透明度（最低30%）", settings.skinKeyAlpha) { v ->
            settings.skinKeyAlpha = SkinEffects.effectiveKeyAlphaPct(v)
            store.saveSettings(settings)
            rebuildAll()
        }
        effectSlider("按键毛玻璃浓度", settings.skinKeyFrost) { v ->
            settings.skinKeyFrost = v.coerceIn(0, 100)
            store.saveSettings(settings)
            rebuildAll()
        }
        container.addView(TextView(this).apply {
                text = "毛玻璃：背景以系统实时模糊为主、乳白罩叠加，模糊不可用时只剩乳白罩；" +
                    "无图片/视频背景时背景透明度与毛玻璃对纯色底无可见变化。完整取景裁剪与实时预览在应用里调。"
                textSize = Design.TEXT_TAB * settings.fontScale
                applyFont()
                setTextColor(Design.textSecondary(skin()))
                includeFontPadding = false
                setPadding(dp(14f), dp(4f), dp(14f), dp(6f))
                setLineSpacing(0f, 1.25f)
            }, matchWrap())
        sectionLabel("背景图片 / 视频（上传）")
        actionRow(
            if (settings.skinBgImage.isNotEmpty()) "更换背景图片" else "上传图片背景",
            "上传图片做键盘背景"
        ) { openSkinBgPicker(image = true) }
        actionRow(
            if (settings.skinBgVideo.isNotEmpty()) "更换背景视频" else "上传视频背景",
            "上传视频，截取几秒循环做键盘背景"
        ) { openSkinBgPicker(image = false) }
        if (settings.hasSkinBackground) {
            actionRow("调整背景裁剪取景（打开应用）", "在应用键盘与皮肤页拖动缩放定取景，图片视频通用") {
                openCustomSkinInApp()
            }
            actionRow("移除背景（回到纯色皮肤）", "移除图片或视频背景，回到纯色皮肤") {
                SkinBgStore.clearAll(this@ShuxieImeService)
                SkinBgStore.clearPendingImage(this@ShuxieImeService)
                SkinBgStore.clearPending(this@ShuxieImeService)
                settings.skinBgImage = ""
                settings.skinBgVideo = ""
                settings.skinBgVideoStartSec = 0
                settings.skinBgVideoEndSec = 0
                settings.skinBgCropZoom = 1f
                settings.skinBgCropX = 0.5f
                settings.skinBgCropY = 0.5f
                store.saveSettings(settings)
                appliedBgKey = "__removed__"
                rebuildAll()
            }
        }
        scroll.addView(container)
        area.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, cappedPxHeight(keyHeight(4) + dp(10f))
        ))
    }

    private fun buildVoicePanel(area: LinearLayout) {
        // 语音面板钉在键盘区内（VOICE 已进 pinnedAreaHeightDp 九键总高清单）：
        // 标题 + 状态与真实音量一行 + 临时文字滚动区（长句在区内滚，不把窗口
        // 撑高）+ 完成/取消一行，任何内容都不超出键盘范围（0.1.3.5 真机反馈）。
        // 旧写法：默认四行滚动视口（248dp）+ 不限高临时文字 + 面板不钉高，
        // 窗口被撑出键盘区、盖到宿主界面上。
        panelTitle(area, "语音输入")
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(6f), dp(16f), dp(2f))
        }
        val status = TextView(this).apply {
            text = voiceStatus
            textSize = fitTextSp(16f * settings.fontScale, 30f)
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
        }
        voiceStatusView = status
        statusRow.addView(
            status,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val meter = TextView(this).apply {
            text = VoiceLogic.meterText(voiceLevel)
            textSize = 15f * settings.fontScale
            applyFont(medium = true)
            setTextColor(skin().accent)
            gravity = Gravity.CENTER
            includeFontPadding = false
            contentDescription = "麦克风音量"
        }
        voiceMeterView = meter
        statusRow.addView(
            meter,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(8f), 0, 0, 0) }
        )
        area.addView(statusRow, matchWrap())
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val partial = TextView(this).apply {
            text = voicePartial.ifBlank { "（识别文字会出现在这里）" }
            textSize = fitTextSp(18f * settings.fontScale, 44f)
            applyFont()
            setTextColor(
                if (voicePartial.isBlank()) Design.textTertiary(skin())
                else skin().candidateText
            )
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            setPadding(dp(16f), dp(6f), dp(16f), dp(10f))
            includeFontPadding = false
        }
        voicePartialView = partial
        scroll.addView(
            partial,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        // 临时文字区吃掉钉高后的剩余高度、区内滚动——长句不撑出键盘范围
        area.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12f), dp(4f), dp(12f), dp(8f))
        }
        fun voiceButton(label: String, desc: String, action: () -> Unit): View =
            TextView(this).apply {
                text = label
                textSize = fitTextSp(Design.TEXT_PANEL_ITEM * settings.fontScale, 52f)
                applyFont(medium = true)
                setTextColor(skin().keyText)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = pressedBackground(
                    skin().keyBg, dp(Design.RADIUS_CARD).toFloat(), stroke = true
                )
                isClickable = true
                contentDescription = desc
                setOnClickListener { feedback(); action() }
            }
        buttons.addView(
            voiceButton("完成", "完成语音输入") { stopVoice(commitPartial = true) },
            LinearLayout.LayoutParams(0, dp(52f), 1f).apply {
                setMargins(dp(4f), 0, dp(4f), 0)
            }
        )
        buttons.addView(
            voiceButton("取消", "取消语音输入") { cancelVoice() },
            LinearLayout.LayoutParams(0, dp(52f), 1f).apply {
                setMargins(dp(4f), 0, dp(4f), 0)
            }
        )
        area.addView(buttons, matchWrap())
    }

    /**
    * 候选展开面板：整齐替换键盘区（不与键盘/候选栏重叠），
    * 候选按词长打包成行（长词占宽格、短词占窄格），单行不叠字，
    * 高度与键盘区对齐，收起入口在标题行与候选栏展开图标两处。
    */
    private fun buildCandidatesPanel(area: LinearLayout) {
        panelTitle(area, "全部候选（长按菜单）")
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // 分区：词组在前、单字成段在后（Lee 实机：展开全是词组没单字）
        val ordered = candidates.withIndex().sortedBy {
            if (Lexicon.charCount(it.value.word) == 1) 1 else 0
        }.map { it.index to it.value }
        fun sectionHeader(text: String) {
            container.addView(TextView(this).apply {
                    this.text = text
                    textSize = Design.TEXT_PANEL_SMALL * settings.fontScale
                    applyFont(medium = true)
                    setTextColor(Design.textSecondary(skin()))
                    includeFontPadding = false
                    setPadding(dp(14f), dp(3f), dp(14f), dp(2f))
                }, matchWrap())
        }
        // 按显示宽度打包：每行容量 10 单位，候选占 max(2, 字数+1) 单位
        val rows = ArrayList<Pair<Boolean, List<Pair<Int, Candidate>>>>()
        var currentRow = ArrayList<Pair<Int, Candidate>>()
        var currentSingle = false
        var used = 0
        ordered.forEach { (index, cand) ->
            val isSingle = Lexicon.charCount(cand.word) == 1
            if (isSingle != currentSingle && currentRow.isNotEmpty()) {
                rows += currentSingle to currentRow
                currentRow = ArrayList()
                used = 0
            }
            currentSingle = isSingle
            val units = maxOf(2, cand.word.length + 1).coerceAtMost(10)
            if (used + units > 10 && currentRow.isNotEmpty()) {
                rows += currentSingle to currentRow
                currentRow = ArrayList()
                used = 0
            }
            currentRow += index to cand
            used += units
        }
        if (currentRow.isNotEmpty()) rows += currentSingle to currentRow
        var headerShown = -1
        var renderedRows = 0
        var moreView: View? = null
        // 分段渲染（0.1.3.3 防冻）：单字保底后候选可达两千多条，展开时
        // 一次性逐个建 View 会冻住键盘；首段只渲 CandidatePaging 一段行，
        // 点「加载更多候选」当场往下追加，全部候选仍可达、单字不截断。
        fun renderRowsChunk() {
            moreView?.let { container.removeView(it) }
            moreView = null
            val target = CandidatePaging.nextRenderedRows(renderedRows, rows.size)
            while (renderedRows < target) {
                val (rowSingle, rowItems) = rows[renderedRows]
                renderedRows++
                val section = if (rowSingle) 1 else 0
                if (section != headerShown) {
                    sectionHeader(if (rowSingle) "单字" else "词组")
                    headerShown = section
                }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for ((index, cand) in rowItems) {
                    val isFirst = index == 0
                    val units = maxOf(2, cand.word.length + 1).coerceAtMost(10)
                    row.addView(TextView(this).apply {
                            text = displayWord(cand.word)
                            textSize = fitTextSp(Design.TEXT_CANDIDATE * settings.fontScale, 52f)
                            applyFont(medium = isFirst)
                            setTextColor(if (isFirst) skin().accent else skin().candidateText)
                            gravity = Gravity.CENTER
                            maxLines = 1
                            setSingleLine(true)
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            includeFontPadding = false
                            setPadding(dp(4f), 0, dp(4f), 0)
                            background = GradientDrawable().apply {
                                cornerRadius = dp(Design.RADIUS_CARD).toFloat()
                                setColor(if (isFirst) Design.accentSoft(skin()) else skin().keyBg)
                                setStroke(dp(1f), Design.hairline(skin()))
                            }
                            isClickable = true
                            contentDescription = "候选 ${displayWord(cand.word)}"
                            setOnClickListener { pickCandidate(cand) }
                            setOnLongClickListener { candidateMenu(cand); true }
                        }, LinearLayout.LayoutParams(0, dp(52f), units.toFloat()).apply {
                            setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
                        })
                }
                val rowUsed = rowItems.sumOf {
                    maxOf(2, it.second.word.length + 1).coerceAtMost(10)
                }
                if (rowUsed < 10) {
                    row.addView(View(this), LinearLayout.LayoutParams(
                        0, dp(52f), (10 - rowUsed).toFloat()
                    ))
                }
                container.addView(row, matchWrap())
            }
            if (renderedRows < rows.size) {
                val more = TextView(this).apply {
                    text = "加载更多候选（还有 ${rows.size - renderedRows} 行）"
                    textSize = Design.TEXT_PANEL_ITEM * settings.fontScale
                    applyFont(medium = true)
                    setTextColor(skin().accent)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
                    isClickable = true
                    contentDescription = "加载更多候选"
                    setOnClickListener { feedback(); renderRowsChunk() }
                }
                moreView = more
                container.addView(more, matchWrap())
            }
        }
        renderRowsChunk()
        scroll.addView(container, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        // 面板高度与键盘区对齐（4 行键高），替换键盘不重叠、不跳动
        area.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, cappedPxHeight(keyHeight(4) + dp(10f))
        ))
    }

}
