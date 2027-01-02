package com.zilo1002.shuxie

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.zilo1002.shuxie.data.Lang
import com.zilo1002.shuxie.data.Phrase
import com.zilo1002.shuxie.data.Store
import com.zilo1002.shuxie.engine.Lexicon
import com.zilo1002.shuxie.ime.BundledFont
import com.zilo1002.shuxie.ime.AppLayout
import com.zilo1002.shuxie.ime.AppTabs
import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.LoopSegmentView
import com.zilo1002.shuxie.ime.Skin
import com.zilo1002.shuxie.ime.SkinBgStore
import com.zilo1002.shuxie.ime.SkinBgResolve
import com.zilo1002.shuxie.ime.Skins
import com.zilo1002.shuxie.ime.SkinEffects
import com.zilo1002.shuxie.ime.SkinStorageKeys
import com.zilo1002.shuxie.ime.BgCrop
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.Shader
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.FrameLayout
import kotlin.math.roundToInt

/**
 * 舒写主界面：启用引导、试打、设置、常用语与个人词库管理、导入/导出。
 */
class MainActivity : Activity() {

    private lateinit var store: Store
    private var root: LinearLayout? = null
    private var currentTab = 0
    private var tabPages: List<LinearLayout> = emptyList()
    private var tabButtons: List<TextView> = emptyList()
    private var tabContainers: List<LinearLayout> = emptyList()
    private var tabScroll: ScrollView? = null
    private var imeStatusView: TextView? = null

    // 皮肤背景预览播放器（须随界面重建释放，避免旧预览继续播）
    private val skinBgViews = mutableListOf<LoopSegmentView>()
    // 视频截取进行中的状态：待截取文件在 skin_bg/pending_video.*，这里只记时长与起止秒
    private var pendingVideoDurationSec: Int = 0
    private var pendingStartSec: Int = 0
    private var pendingEndSec: Int = 0
    // 背景空间裁剪草稿（缩放+归一化中心）：导入新媒体时重置默认，编辑中实时反映到编辑器，
    // 点「保存」才写入键盘侧设置（skin_bg_crop_*）；预览编辑器与键盘实际显示共用 BgCrop 口径。
    private var cropZoomDraft: Float = 1f
    private var cropCenterXDraft: Float = 0.5f
    private var cropCenterYDraft: Float = 0.5f
    private var cropDraftReady: Boolean = false

    private fun resetCropDraft() {
        cropZoomDraft = 1f; cropCenterXDraft = 0.5f; cropCenterYDraft = 0.5f
        cropDraftReady = true
    }

    private fun cropDraft(): BgCrop.Transform =
        BgCrop.Transform(cropZoomDraft, cropCenterXDraft, cropCenterYDraft)

    private fun setCropDraft(t: BgCrop.Transform) {
        cropZoomDraft = t.zoom; cropCenterXDraft = t.centerX; cropCenterYDraft = t.centerY
    }

    // App 页面自身外观与键盘皮肤完全分离：只读 App 侧独立键（默认宣纸），
    // 绝不读键盘的预设/四色/背景/夜间等设置——键盘自定义皮肤再怎么改，
    // App 六页配色都不变（真机反馈「为什么 app 的皮肤也跟着变」修复，见 SkinStorageKeys）。
    // 本页「键盘与皮肤」改的是键盘那份设置，实时预览也只预览键盘效果。
    // 0.1.3.4：预览/真机同源——夜间模式背景图/视频在预览与真键盘都不显示，
    // 图片文件缺失时都落到视频，都缺失都回纯色，透明/毛玻璃/裁剪只算一份。
    private fun currentSkin(): Skin =
        SkinStorageKeys.appSkin(store.loadAppSkinPreset())

    private val ink: Int get() = currentSkin().keyText
    private val accent: Int get() = currentSkin().accent
    private val muted: Int get() = currentSkin().toolbarText
    private val paper: Int get() = currentSkin().bg
    private val card: Int get() = currentSkin().keyBg
    private val hairline: Int get() = Design.hairline(currentSkin())

    private fun TextView.applyFont(medium: Boolean = false): TextView {
        // 内置字体绕开主题/手写字体对 sans-serif 的映射（见 BundledFont）
        typeface = BundledFont.get(this@MainActivity, medium)
        return this
    }

    private fun cardBackground(fill: Int = card): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(fill)
            setStroke(dp(1f), hairline)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        if (intent?.getStringExtra("open_page") == "keyboard_skin") currentTab = 1
        buildUi()
        // 输入法里点语音但没麦克风权限时跳到这里申请（服务层不能弹权限框）
        if (intent?.getBooleanExtra("request_mic", false) == true) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 1001)
        }
        // 键盘内自定义皮肤面板跳来上传背景：直接停在皮肤页并拉起对应选择器
        when (intent?.getStringExtra("skin_bg")) {
            "image" -> { currentTab = 1; showTab(); pickSkinMedia(image = true) }
            "video" -> { currentTab = 1; showTab(); pickSkinMedia(image = false) }
        }
    }


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getStringExtra("open_page") == "keyboard_skin") {
            currentTab = 1
            buildUi()
        }
        // 输入法点语音跳来申请麦克风：主界面已在栈里时走 onNewIntent，
        // 以前这里漏接会静默丢掉申请（0.1.3.5：点了语音像假按钮）
        if (intent.getBooleanExtra("request_mic", false)) {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                Toast.makeText(
                    this, "麦克风已授权，回键盘长按空格就能语音输入", Toast.LENGTH_LONG
                ).show()
            } else {
                requestPermissions(
                    arrayOf(android.Manifest.permission.RECORD_AUDIO), 1001
                )
            }
        }
        when (intent.getStringExtra("skin_bg")) {
            "image" -> { currentTab = 1; showTab(); pickSkinMedia(image = true) }
            "video" -> { currentTab = 1; showTab(); pickSkinMedia(image = false) }
        }
    }

    override fun onDestroy() {
        skinBgViews.forEach { it.release() }
        skinBgViews.clear()
        super.onDestroy()
    }

    private fun pickSkinMedia(image: Boolean) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (image) "image/*" else "video/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, if (image) REQ_BG_IMAGE else REQ_BG_VIDEO)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val granted = grantResults.isNotEmpty() &&
                grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            Toast.makeText(
                this,
                if (granted) "麦克风已授权，回键盘长按空格就能语音输入"
                else "未授权麦克风，语音输入不可用；打字不受影响",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // 这里不要在 onResume 里 buildUi()：界面重建会清空试打框里打的字、
    // 常用语/自造词输入框里未提交的输入，文件选择返回时还会把界面建两遍。
    // 设置开关都在本页改、改时即存盘，不需要靠 onResume 刷新。

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    /** 页标题（每页第一行）：26sp，与区段标题拉开层级（0.1.3.5 六页重排）。 */
    private fun pageTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 26f
        setTextColor(ink)
        applyFont(medium = true)
        setPadding(0, dp(10f), 0, dp(4f))
        letterSpacing = 0.02f
        includeFontPadding = true
    }

    /** 区段标题：18sp，页内分组靠它分段（不再与页标题同级同字号）。 */
    private fun title(text: String, size: Float = 18f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(ink)
        applyFont(medium = true)
        setPadding(0, dp(AppLayout.SECTION_GAP_DP), 0, dp(6f))
        letterSpacing = 0.02f
        includeFontPadding = true
    }

    private fun body(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        applyFont()
        setTextColor(muted)
        setPadding(0, dp(2f), 0, dp(10f))
        setLineSpacing(0f, 1.25f)
    }

    /** 组内小字说明（贴着控件放，不再用与正文同级的 body 飘在控件外）。 */
    private fun caption(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13.5f
        applyFont()
        setTextColor(muted)
        setPadding(0, dp(2f), 0, dp(8f))
        setLineSpacing(0f, 1.25f)
    }

    /** 分组卡片容器：同类项成组、统一内边距与外间距，取代满页平铺的单条卡片。 */
    private fun groupCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = cardBackground()
        setPadding(
            dp(AppLayout.CARD_PAD_X_DP), dp(AppLayout.CARD_PAD_Y_DP),
            dp(AppLayout.CARD_PAD_X_DP), dp(AppLayout.CARD_PAD_Y_DP)
        )
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(2f), 0, dp(10f)) }
    }

    /** 卡片内分组小标签（色板四组、开关组等）。 */
    private fun groupLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        applyFont(medium = true)
        setTextColor(muted)
        letterSpacing = 0.04f
        includeFontPadding = false
        setPadding(0, dp(4f), 0, dp(8f))
    }

    /** 组内分隔线（开关行之间）。 */
    private fun divider(): View = View(this).apply {
        setBackgroundColor(hairline)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)
        ).apply { setMargins(0, dp(8f), 0, dp(8f)) }
    }

    private fun button(text: String, action: () -> Unit): Button = Button(this).apply {
        this.text = text
        textSize = 16f
        applyFont(medium = true)
        setTextColor(accent)
        background = cardBackground()
        stateListAnimator = null
        minHeight = dp(52f)
        setOnClickListener { action() }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, dp(5f), 0, dp(5f))
        layoutParams = lp
    }

    /** 主按钮（实色强调）：每页只给最重要的动作，避免满页按钮一个样无主次。 */
    private fun primaryButton(text: String, action: () -> Unit): Button = Button(this).apply {
        this.text = text
        textSize = 16f
        applyFont(medium = true)
        setTextColor(paper)
        background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor(accent)
        }
        stateListAnimator = null
        minHeight = dp(52f)
        setOnClickListener { action() }
        val lp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, dp(5f), 0, dp(5f))
        layoutParams = lp
    }

    /** 危险动作按钮（清除类）：红色示警，与普通按钮拉开区别防误点。 */
    private fun dangerButton(text: String, action: () -> Unit): Button =
        button(text, action).apply { setTextColor(0xFFB3261E.toInt()) }

    /** 单行输入框统一款：与上方控件留 8dp 间距，不再两框贴在一起没缝。 */
    private fun inputField(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        textSize = 15f
        applyFont()
        setTextColor(ink)
        background = cardBackground()
        minHeight = dp(52f)
        setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
        contentDescription = hintText
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(8f), 0, 0) }
    }

    private fun switchRow(
        label: String, checked: Boolean, onChange: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = dp(54f)
            setPadding(dp(2f), dp(11f), dp(2f), dp(11f))
        }
        row.addView(TextView(this).apply {
            text = label
            textSize = 16f
            applyFont()
            setTextColor(ink)
            gravity = android.view.Gravity.CENTER_VERTICAL
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, dp(12f), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Switch(this).apply {
            isChecked = checked
            contentDescription = label
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
        return row
    }

    override fun onResume() {
        super.onResume()
        // 概览页状态行随回前台刷新（不重建整页，试打框文字不丢）
        refreshImeStatus()
    }

    /** 概览页当前输入法状态行文本（只显示，不改任何设置）。 */
    private fun refreshImeStatus() {
        val current = AndroidSettings.Secure.getString(
            contentResolver, AndroidSettings.Secure.DEFAULT_INPUT_METHOD
        )
        imeStatusView?.text =
            AppLayout.imeStatusText(AppLayout.isCurrentIme(current, packageName))
    }

    private fun buildUi() {
        skinBgViews.forEach { it.release() }
        skinBgViews.clear()
        val settings = store.loadSettings()
        // 分页结构：6 页各一容器，只显示当前页（全部内容仍一次建好，
        // 各页入口与原单页一致；buildUi 重建后停在 currentTab，不跳回首页）
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
        }
        val scroll = ScrollView(this).apply { setBackgroundColor(paper) }
        tabScroll = scroll
        val pagesCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
        }
        fun newPage(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                dp(AppLayout.PAGE_PAD_X_DP), dp(AppLayout.PAGE_PAD_TOP_DP),
                dp(AppLayout.PAGE_PAD_X_DP), dp(AppLayout.PAGE_PAD_BOTTOM_DP)
            )
            visibility = View.GONE
        }
        val pageOverview = newPage()
        val pageSkin = newPage()
        val pageInput = newPage()
        val pageLexicon = newPage()
        val pageBackup = newPage()
        val pageAbout = newPage()
        tabPages = listOf(pageOverview, pageSkin, pageInput, pageLexicon, pageBackup, pageAbout)
        tabPages.forEach { pagesCol.addView(it) }
        root = pagesCol
        var col = pageOverview

        col.addView(title("舒写", 30f))
        col.addView(body("为自己打字更顺手而做的输入法。选词要准，切换要顺，核心输入离线、本地。"))

        // 当前输入法状态行（只读显示）：回前台时在 onResume 刷新，不重建页面、不丢试打字
        val statusCard = groupCard()
        col.addView(statusCard)
        imeStatusView = TextView(this).apply {
            textSize = 15f
            applyFont(medium = true)
            setTextColor(accent)
            includeFontPadding = false
            setPadding(0, dp(2f), 0, dp(2f))
            contentDescription = "当前输入法状态"
        }
        statusCard.addView(imeStatusView)
        refreshImeStatus()

        col.addView(title("第一步：启用舒写"))
        val enableCard = groupCard()
        col.addView(enableCard)
        enableCard.addView(body(
            "1. 点下面按钮，跳到系统输入法设置，打开「舒写」开关。\n" +
                "2. 回到这里，点「切换到舒写」，在列表里选舒写。\n" +
                "3. 在试打框里打一句，确认候选和切换都正常。"
        ))
        enableCard.addView(primaryButton("打开系统输入法设置") {
            startActivity(Intent(AndroidSettings.ACTION_INPUT_METHOD_SETTINGS))
        })
        enableCard.addView(button("切换到舒写") {
            val imm = getSystemService(InputMethodManager::class.java)
            imm?.showInputMethodPicker()
        })

        col.addView(title("试打"))
        col.addView(EditText(this).apply {
            hint = "在这里试打：拼音、九键、中英德日韩切换…"
            textSize = 17f
            applyFont()
            setTextColor(ink)
            background = cardBackground()
            minLines = 3
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            setLineSpacing(0f, 1.3f)
            gravity = android.view.Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            contentDescription = "试打输入框"
        })

        // —— 皮肤页本地控件（预设色卡 + 自定义四色色板，与键盘内自定义皮肤同一份设置）
        fun addChip(parent: LinearLayout, label: String, selected: Boolean, action: () -> Unit) {
            parent.addView(TextView(this).apply {
                text = label
                textSize = 14f
                applyFont(medium = selected)
                gravity = android.view.Gravity.CENTER
                includeFontPadding = false
                setTextColor(if (selected) paper else ink)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10f).toFloat()
                    setColor(if (selected) accent else card)
                    setStroke(dp(1f), hairline)
                }
                isClickable = true
                contentDescription = "皮肤 $label"
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(0, dp(44f), 1f).apply {
                setMargins(dp(3f), dp(4f), dp(3f), dp(4f))
            })
        }
        fun swatchRow(parent: LinearLayout, current: Int, colors: List<Int>, onPick: (Int) -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            colors.forEach { color ->
                val selected = color == current
                row.addView(TextView(this).apply {
                    text = if (selected) "✓" else ""
                    textSize = 14f
                    applyFont(medium = true)
                    gravity = android.view.Gravity.CENTER
                    includeFontPadding = false
                    setTextColor(
                        if (Design.luminance(color) > 0.5f) 0xFF2B2620.toInt()
                        else 0xFFFFFFFF.toInt()
                    )
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10f).toFloat()
                        setColor(color)
                        setStroke(dp(if (selected) 2f else 1f), if (selected) accent else hairline)
                    }
                    isClickable = true
                    contentDescription = "颜色 #%06X".format(color and 0xFFFFFF)
                    setOnClickListener { onPick(color) }
                }, LinearLayout.LayoutParams(0, dp(40f), 1f).apply {
                    setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
                })
            }
            parent.addView(row)
        }

        // —— 键盘与皮肤页（夜间开关原在常用设置里，移到这里与皮肤同页）
        col = pageSkin
        col.addView(pageTitle("键盘与皮肤"))
        col.addView(body(
            "夜间模式、预设皮肤、自定义配色都在本页，改完立即存盘生效。" +
                "开启夜间时键盘强制走墨黑皮肤；关掉后恢复预设或自定义配色。"
        ))
        val nightCard = groupCard()
        col.addView(nightCard)
        nightCard.addView(switchRow("夜间模式", settings.nightMode) {
            settings.nightMode = it; store.saveSettings(settings)
        })
        col.addView(title("预设皮肤"))
        val presetCard = groupCard()
        col.addView(presetCard)
        Skins.ALL.withIndex().chunked(3).forEach { chunk ->
            val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            presetCard.addView(presetRow)
            chunk.forEach { (i, sk) ->
                addChip(presetRow, sk.name, settings.skin == i && !settings.nightMode) {
                    settings.skin = i
                    settings.nightMode = false
                    store.saveSettings(settings)
                    buildUi()
                }
            }
        }
        presetCard.addView(caption(
            "切换预设皮肤不会清空下面的自定义配色；标题栏选自定义后，键盘工具箱的" +
                "「皮肤」项会显示「自定义」。自定义只覆盖你点的那几项，没点的走预设。"
        ))
        col.addView(title("自定义皮肤"))
        col.addView(body("点色块即存盘生效。键盘背景改了，候选与工具栏文字会按背景明暗自动派生。"))
        val customCard = groupCard()
        col.addView(customCard)
        val pickBg: (Int) -> Unit = { c ->
            settings.customBg = c; settings.nightMode = false
            store.saveSettings(settings); buildUi()
        }
        val pickKeyBg: (Int) -> Unit = { c ->
            settings.customKeyBg = c; settings.nightMode = false
            store.saveSettings(settings); buildUi()
        }
        val pickKeyText: (Int) -> Unit = { c ->
            settings.customKeyText = c; settings.nightMode = false
            store.saveSettings(settings); buildUi()
        }
        val pickAccent: (Int) -> Unit = { c ->
            settings.customAccent = c; settings.nightMode = false
            store.saveSettings(settings); buildUi()
        }
        customCard.addView(groupLabel("键盘背景"))
        swatchRow(customCard, settings.customBg, Skins.CUSTOM_BG_COLORS, pickBg)
        customCard.addView(groupLabel("按键底色"))
        swatchRow(customCard, settings.customKeyBg, Skins.CUSTOM_KEY_BG_COLORS, pickKeyBg)
        customCard.addView(groupLabel("按键文字"))
        swatchRow(customCard, settings.customKeyText, Skins.CUSTOM_KEY_TEXT_COLORS, pickKeyText)
        customCard.addView(groupLabel("强调色（首选候选/选中态）"))
        swatchRow(customCard, settings.customAccent, Skins.CUSTOM_ACCENT_COLORS, pickAccent)
        customCard.addView(button("恢复默认配色") {
            settings.customBg = 0; settings.customKeyBg = 0
            settings.customKeyText = 0; settings.customAccent = 0
            store.saveSettings(settings); buildUi()
        })


        // —— 键盘实时预览 + 透明度/毛玻璃（只预览键盘效果，不改 App 页自身配色）——
        if (!cropDraftReady) {
            cropZoomDraft = settings.skinBgCropZoom
            cropCenterXDraft = settings.skinBgCropX
            cropCenterYDraft = settings.skinBgCropY
            cropDraftReady = true
        }
        fun keyboardSkinNow(): Skin = Skins.effective(
            settings.skin, settings.nightMode,
            settings.customBg, settings.customKeyBg,
            settings.customKeyText, settings.customAccent,
            settings.skinKeyAlpha, settings.skinKeyFrost
        )
        // 预览与真机键盘共用同一套背景生效解析（0.1.3.4）：文件可读性、
        // 图片缺失落视频、夜间不显媒体、裁剪与透明/毛玻璃都只算这一份。
        fun previewBgEffective(
            imageAvailable: Boolean, videoAvailable: Boolean
        ): SkinBgResolve.Effective = SkinBgResolve.resolve(
            nightMode = settings.nightMode,
            imageName = settings.skinBgImage,
            videoName = settings.skinBgVideo,
            imageAvailable = imageAvailable,
            videoAvailable = videoAvailable,
            videoStartSec = settings.skinBgVideoStartSec,
            videoEndSec = settings.skinBgVideoEndSec,
            bgAlphaPct = settings.skinBgAlpha,
            bgFrostPct = settings.skinBgFrost,
            cropZoom = settings.skinBgCropZoom,
            cropX = settings.skinBgCropX,
            cropY = settings.skinBgCropY
        )
        fun previewFileAvailable(image: Boolean): Boolean {
            val named = if (image) settings.skinBgImage else settings.skinBgVideo
            if (named.isEmpty()) return false
            return (if (image) {
                SkinBgStore.imageFile(this@MainActivity, named)
                    ?: SkinBgStore.existingImage(this@MainActivity)
            } else {
                SkinBgStore.videoFile(this@MainActivity, named)
                    ?: SkinBgStore.existingVideo(this@MainActivity)
            }) != null
        }
        // 裁剪编辑器登记表：图片（视图+媒体尺寸）与视频视图，拖动/缩放时统一刷新
        val cropImageEditors = mutableListOf<Pair<ImageView, Pair<Int, Int>>>()
        val cropVideoEditors = mutableListOf<LoopSegmentView>()
        val cropZoomBars = mutableListOf<Pair<SeekBar, TextView>>()
        fun applyCropToImage(iv: ImageView, mediaW: Int, mediaH: Int) {
            if (iv.width <= 0 || iv.height <= 0 || mediaW <= 0 || mediaH <= 0) return
            val win = BgCrop.window(
                cropDraft(), mediaW, mediaH, iv.width.toFloat(), iv.height.toFloat()
            )
            val m = Matrix()
            m.setScale(win.scale, win.scale)
            m.postTranslate(
                iv.width / 2f - win.centerX * win.scale,
                iv.height / 2f - win.centerY * win.scale
            )
            iv.imageMatrix = m
        }
        fun refreshCropEditors() {
            cropImageEditors.forEach { (iv, size) -> applyCropToImage(iv, size.first, size.second) }
            cropVideoEditors.forEach { it.setCropTransform(cropZoomDraft, cropCenterXDraft, cropCenterYDraft) }
            val pct = (cropZoomDraft * 100).roundToInt()
            cropZoomBars.forEach { (bar, label) ->
                if (bar.progress != pct) bar.progress = pct
                label.text = "$pct%"
            }
        }
        fun attachCropGestures(view: View, mediaW: Int, mediaH: Int) {
            val detector = ScaleGestureDetector(
                view.context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(d: ScaleGestureDetector): Boolean {
                        val nz = (cropZoomDraft * d.scaleFactor).coerceIn(BgCrop.MIN_ZOOM, BgCrop.MAX_ZOOM)
                        setCropDraft(BgCrop.normalize(
                            BgCrop.Transform(nz, cropCenterXDraft, cropCenterYDraft),
                            mediaW, mediaH,
                            view.width.toFloat().coerceAtLeast(1f),
                            view.height.toFloat().coerceAtLeast(1f)
                        ))
                        refreshCropEditors()
                        return true
                    }
                }
            )
            var lastX = 0f; var lastY = 0f
            view.setOnTouchListener { v, e ->
                detector.onTouchEvent(e)
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { lastX = e.x; lastY = e.y; true }
                    MotionEvent.ACTION_MOVE -> {
                        if (!detector.isInProgress && mediaW > 0 && mediaH > 0 && v.width > 0 && v.height > 0) {
                            val dx = e.x - lastX; val dy = e.y - lastY
                            lastX = e.x; lastY = e.y
                            setCropDraft(BgCrop.panBy(
                                cropDraft(), mediaW, mediaH,
                                v.width.toFloat(), v.height.toFloat(), dx, dy
                            ))
                            refreshCropEditors()
                        }
                        true
                    }
                    else -> true
                }
            }
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> refreshCropEditors() }
        }
        fun cropZoomSliderRow(): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, dp(4f), 0, dp(4f))
            }
            val valueView = TextView(this).apply {
                text = "${(cropZoomDraft * 100).roundToInt()}%"
                textSize = 14f; applyFont(medium = true); setTextColor(accent)
                gravity = android.view.Gravity.CENTER; includeFontPadding = false
            }
            val bar = SeekBar(this).apply {
                min = 100; max = 400
                progress = (cropZoomDraft * 100).roundToInt().coerceIn(100, 400)
                contentDescription = "裁剪缩放"
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        cropZoomDraft = (progress / 100f).coerceIn(BgCrop.MIN_ZOOM, BgCrop.MAX_ZOOM)
                        valueView.text = "$progress%"
                        refreshCropEditors()
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            cropZoomBars += bar to valueView
            row.addView(TextView(this).apply {
                text = "取景缩放"; textSize = 15f; applyFont(); setTextColor(ink)
                includeFontPadding = false; setPadding(0, 0, dp(10f), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(bar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
            row.addView(valueView, LinearLayout.LayoutParams(dp(52f), ViewGroup.LayoutParams.WRAP_CONTENT))
            return row
        }
        col.addView(title("实时预览（键盘）"))
        col.addView(body(
            "下面是真键盘样式预览：背景图/视频帧、取景裁剪、透明度、毛玻璃与按键配色都按键盘实际口径实时变。" +
                "本页改的是键盘皮肤，App 页面自身配色固定不变。无背景时预览显示纯色底与按键效果。"
        ))
        val previewLetterKeys = mutableListOf<TextView>()
        val previewFuncKeys = mutableListOf<TextView>()
        var previewFirstCandidate: TextView? = null
        var previewBgImage: ImageView? = null
        var previewBgVideo: LoopSegmentView? = null
        var previewFrost: View? = null
        var previewHasMedia = false
        fun keyShape(color: Int, eff: Skin): GradientDrawable = GradientDrawable().apply {
            cornerRadius = dp(10f).toFloat()
            setColor(color)
            setStroke(dp(1f), Design.hairline(eff))
        }
        var previewRootRef: FrameLayout? = null
        fun refreshPreview() {
            val eff = keyboardSkinNow()
            previewRootRef?.setBackgroundColor(eff.bg)
            val bgEff = previewBgEffective(
                previewFileAvailable(image = true),
                previewFileAvailable(image = false)
            )
            previewHasMedia = bgEff.kind != SkinBgResolve.Kind.NONE
            val alphaPct = bgEff.bgAlphaPct
            val radius = SkinEffects.blurRadiusPx(bgEff.bgFrostPct)
            val effect = if (radius > 0f) {
                try { RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) }
                catch (_: Exception) { null }
            } else null
            previewBgImage?.apply {
                alpha = alphaPct / 100f
                try { setRenderEffect(effect) } catch (_: Exception) {}
                val dw = drawable?.intrinsicWidth ?: 0
                val dh = drawable?.intrinsicHeight ?: 0
                if (width > 0 && height > 0 && dw > 0 && dh > 0) {
                    val saved = cropDraft()
                    setCropDraft(bgEff.crop)
                    applyCropToImage(this, dw, dh)
                    setCropDraft(saved)
                }
            }
            previewBgVideo?.apply {
                alpha = alphaPct / 100f
                try { setRenderEffect(effect) } catch (_: Exception) {}
                setCropTransform(bgEff.crop.zoom, bgEff.crop.centerX, bgEff.crop.centerY)
            }
            previewFrost?.apply {
                if (bgEff.kind != SkinBgResolve.Kind.NONE && bgEff.bgFrostPct > 0) {
                    visibility = View.VISIBLE
                    val a = bgEff.frostOverlayAlpha
                    setBackgroundColor((a shl 24) or (eff.bg and 0x00FFFFFF))
                } else visibility = View.GONE
            }
            previewLetterKeys.forEach {
                it.background = keyShape(eff.keyColorFor(false), eff); it.setTextColor(eff.keyText)
            }
            previewFuncKeys.forEach {
                it.background = keyShape(eff.funcKeyBg, eff); it.setTextColor(eff.funcKeyText)
            }
            previewFirstCandidate?.apply {
                background = keyShape(Design.accentSoft(eff), eff); setTextColor(eff.accent)
            }
        }
        val previewRoot = FrameLayout(this).apply {
            clipChildren = true; clipToPadding = true
            setBackgroundColor(keyboardSkinNow().bg)
        }
        previewRootRef = previewRoot
        // 预览媒体层（只显示已保存的键盘背景；待裁剪的新媒体在下面编辑区里先定取景）
        val previewImageFile = if (settings.skinBgImage.isNotEmpty()) {
            SkinBgStore.imageFile(this, settings.skinBgImage) ?: SkinBgStore.existingImage(this)
        } else null
        val previewVideoFile = if (settings.skinBgVideo.isNotEmpty()) {
            SkinBgStore.videoFile(this, settings.skinBgVideo) ?: SkinBgStore.existingVideo(this)
        } else null
        val previewMountEff = previewBgEffective(
            previewImageFile != null, previewVideoFile != null
        )
        previewHasMedia = previewMountEff.kind != SkinBgResolve.Kind.NONE
        if (previewMountEff.kind == SkinBgResolve.Kind.IMAGE && previewImageFile != null) {
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.MATRIX
                setImageBitmap(SkinBgStore.decodeSampled(previewImageFile, 720))
            }
            previewBgImage = iv
            previewRoot.addView(iv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            iv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> refreshPreview() }
        } else if (previewMountEff.kind == SkinBgResolve.Kind.VIDEO &&
            previewVideoFile != null
        ) {
            val pv = LoopSegmentView(this)
            skinBgViews += pv
            pv.setSource(previewVideoFile, previewMountEff.startMs, previewMountEff.endMs)
            previewBgVideo = pv
            previewRoot.addView(pv, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
            if (currentTab == 1) pv.play()
        }
        previewFrost = View(this).apply { visibility = View.GONE }
        previewRoot.addView(previewFrost, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val previewContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        }
        fun previewKey(
            label: String, func: Boolean, weight: Float = 1f, fontSize: Float = 15f
        ): TextView = TextView(this).apply {
            text = label; textSize = fontSize; applyFont(medium = true)
            gravity = android.view.Gravity.CENTER; includeFontPadding = false
            if (func) previewFuncKeys += this else previewLetterKeys += this
        }
        fun previewRow(views: List<Pair<TextView, Float>>, heightDp: Float) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            views.forEach { (tv, w) ->
                row.addView(tv, LinearLayout.LayoutParams(0, dp(heightDp), w).apply {
                    setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
                })
            }
            previewContent.addView(row)
        }
        previewRow(listOf(
            previewKey("工具箱", true) to 1f,
            previewKey("九键", true) to 1f,
            previewKey("语音", true) to 1f
        ), 30f)
        val firstCand = previewKey("你好", false, fontSize = 16f)
        previewFirstCandidate = firstCand
        previewRow(listOf(
            firstCand to 2f,
            previewKey("世界", false, fontSize = 16f) to 2f,
            previewKey("输入法", false, fontSize = 16f) to 2f
        ), 34f)
        previewRow(listOf("a", "s", "d", "f", "g", "h").map { previewKey(it, false) to 1f }, 36f)
        previewRow(listOf("z", "x", "c", "v", "b", "n").map { previewKey(it, false) to 1f }, 36f)
        previewRow(listOf(
            previewKey("符", true) to 1f,
            previewKey("空格", false) to 3f,
            previewKey("回车", true) to 1f
        ), 36f)
        previewRoot.addView(previewContent, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val previewCard = groupCard()
        col.addView(previewCard)
        previewCard.addView(previewRoot, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(196f)
        ).apply { setMargins(0, dp(2f), 0, dp(2f)) })
        val effectCard = groupCard()
        fun effectSlider(label: String, initial: Int, applyValue: (Int) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, dp(3f), 0, dp(3f))
            }
            val valueView = TextView(this).apply {
                text = "${initial.coerceIn(0, 100)}%"
                textSize = 15f; applyFont(medium = true); setTextColor(accent)
                gravity = android.view.Gravity.CENTER; includeFontPadding = false
            }
            row.addView(TextView(this).apply {
                text = label; textSize = 15f; applyFont(); setTextColor(ink)
                includeFontPadding = false; setPadding(0, 0, dp(10f), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(SeekBar(this).apply {
                max = 100; progress = initial.coerceIn(0, 100)
                contentDescription = label
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        applyValue(progress)
                        valueView.text = "$progress%"
                        refreshPreview()
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        store.saveSettings(settings)
                    }
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
            row.addView(valueView, LinearLayout.LayoutParams(dp(52f), ViewGroup.LayoutParams.WRAP_CONTENT))
            effectCard.addView(row)
        }
        col.addView(title("透明度与毛玻璃（键盘）"))
        col.addView(effectCard)
        effectSlider("背景透明度", settings.skinBgAlpha) { settings.skinBgAlpha = it.coerceIn(0, 100) }
        effectSlider("背景毛玻璃浓度", settings.skinBgFrost) { settings.skinBgFrost = it.coerceIn(0, 100) }
        effectSlider("按键透明度（最低30%）", settings.skinKeyAlpha) {
            settings.skinKeyAlpha = SkinEffects.effectiveKeyAlphaPct(it)
        }
        effectSlider("按键毛玻璃浓度", settings.skinKeyFrost) { settings.skinKeyFrost = it.coerceIn(0, 100) }
        effectCard.addView(caption(
            "背景的透明度/毛玻璃在没有图片或视频背景时对纯色底无可见变化；" +
                "背景毛玻璃以系统实时模糊（RenderEffect）为主、乳白罩叠加，系统模糊不可用时只剩乳白罩（降级，不假装像素模糊）。" +
                "按键透明度最低 30%，保证键面文字可读。松手才存盘，旋转/切页回来仍是这份设置。"
        ))
        refreshPreview()

        col.addView(title("背景图片 / 视频"))
        col.addView(body(
            "上传图片或视频做键盘背景，图片和视频二选一，换新自动清掉旧的。" +
                "图片导入后先拖动/缩放裁剪取景再保存；视频既可截取一段（最长 30 秒、只存起止秒不转码）" +
                "循环播放，也可单独裁剪空间画面，两者互不替代。" +
                "键盘隐藏时视频暂停、重新显示续播。图片不超过 20MB，视频不超过 100MB。"
        ))
        val pendingImage = SkinBgStore.pendingImage(this)
        if (pendingImage != null) {
            col.addView(title("裁剪图片取景"))
            col.addView(body(
                "所选图片还没设为背景。在下面预览上拖动平移、双指捏合或拉「取景缩放」滑杆，" +
                    "决定键盘背景区显示哪一块，点保存才生效；取消则原背景不变。"
            ))
            val pSize = SkinBgStore.probeSize(pendingImage, false)
            val piv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.MATRIX
                setImageBitmap(SkinBgStore.decodeSampled(pendingImage, 720))
                contentDescription = "图片裁剪预览，可拖动和缩放"
            }
            col.addView(piv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(210f)
            ))
            cropImageEditors += piv to pSize
            attachCropGestures(piv, pSize.first, pSize.second)
            piv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                applyCropToImage(piv, pSize.first, pSize.second)
            }
            col.addView(cropZoomSliderRow())
            col.addView(button("保存这张图片背景（用当前取景）") {
                try {
                    val f = SkinBgStore.commitPendingImage(this)
                    val st = store.loadSettings()
                    st.skinBgImage = f.name
                    st.skinBgVideo = ""
                    st.skinBgVideoStartSec = 0
                    st.skinBgVideoEndSec = 0
                    st.skinBgCropZoom = cropZoomDraft
                    st.skinBgCropX = cropCenterXDraft
                    st.skinBgCropY = cropCenterYDraft
                    st.nightMode = false
                    store.saveSettings(st)
                    toast("背景图片已保存，键盘背景显示所选取景")
                    buildUi()
                } catch (e: Exception) {
                    toast(e.message ?: "保存失败")
                }
            })
            col.addView(button("取消这张图片，原背景不变") {
                SkinBgStore.clearPendingImage(this)
                toast("已取消，原背景不变")
                buildUi()
            })
        } else when {
            settings.skinBgImage.isNotEmpty() -> {
                col.addView(body("当前背景：图片（下面可调整取景：拖动 / 双指缩放 / 缩放滑杆）"))
                val f = SkinBgStore.imageFile(this, settings.skinBgImage)
                    ?: SkinBgStore.existingImage(this)
                if (f != null) {
                    val size = SkinBgStore.probeSize(f, false)
                    val iv = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.MATRIX
                        setImageBitmap(SkinBgStore.decodeSampled(f, 720))
                        contentDescription = "背景图片取景预览，可拖动和缩放"
                    }
                    col.addView(iv, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(210f)
                    ))
                    cropImageEditors += iv to size
                    attachCropGestures(iv, size.first, size.second)
                    iv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                        applyCropToImage(iv, size.first, size.second)
                    }
                    col.addView(cropZoomSliderRow())
                    col.addView(button("保存取景") {
                        val st = store.loadSettings()
                        st.skinBgCropZoom = cropZoomDraft
                        st.skinBgCropX = cropCenterXDraft
                        st.skinBgCropY = cropCenterYDraft
                        store.saveSettings(st)
                        toast("取景已保存，键盘背景按所选区域显示")
                        buildUi()
                    })
                    col.addView(button("恢复默认取景（铺满）") {
                        resetCropDraft(); refreshCropEditors()
                        toast("已恢复默认取景，点「保存取景」生效")
                    })
                } else {
                    col.addView(body("背景图片文件不在，键盘会回退纯色；重新上传即可。"))
                }
            }
            settings.skinBgVideo.isNotEmpty() -> {
                col.addView(body(
                    "当前背景：视频第 ${settings.skinBgVideoStartSec}–" +
                        "${settings.skinBgVideoEndSec} 秒循环播放（下面可裁空间画面，与截取秒数无关）"
                ))
                val f = SkinBgStore.videoFile(this, settings.skinBgVideo)
                    ?: SkinBgStore.existingVideo(this)
                if (f != null) {
                    val pv = LoopSegmentView(this)
                    skinBgViews += pv
                    pv.setSource(
                        f,
                        maxOf(settings.skinBgVideoStartSec, 0) * 1000,
                        maxOf(settings.skinBgVideoEndSec, settings.skinBgVideoStartSec + 1) * 1000
                    )
                    col.addView(pv, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(210f)
                    ))
                    val vSize = SkinBgStore.probeSize(f, true)
                    cropVideoEditors += pv
                    attachCropGestures(pv, vSize.first, vSize.second)
                    pv.setCropTransform(cropZoomDraft, cropCenterXDraft, cropCenterYDraft)
                    if (currentTab == 1) pv.play()
                    col.addView(cropZoomSliderRow())
                    col.addView(button("保存取景") {
                        val st = store.loadSettings()
                        st.skinBgCropZoom = cropZoomDraft
                        st.skinBgCropX = cropCenterXDraft
                        st.skinBgCropY = cropCenterYDraft
                        store.saveSettings(st)
                        toast("取景已保存，视频背景循环播放所选画面")
                        buildUi()
                    })
                    col.addView(button("恢复默认取景（铺满）") {
                        resetCropDraft(); refreshCropEditors()
                        toast("已恢复默认取景，点「保存取景」生效")
                    })
                } else {
                    col.addView(body("背景视频文件不在，键盘会回退纯色；重新上传即可。"))
                }
            }
            else -> col.addView(body("当前背景：纯色皮肤"))
        }
        val bgCard = groupCard()
        col.addView(bgCard)
        bgCard.addView(groupLabel("背景媒体"))
        bgCard.addView(button("上传图片背景") { pickSkinMedia(image = true) })
        bgCard.addView(button("上传视频背景") { pickSkinMedia(image = false) })
        if (settings.hasSkinBackground) {
            bgCard.addView(button("移除背景（回到纯色皮肤）") {
                SkinBgStore.clearAll(this)
                SkinBgStore.clearPending(this)
                SkinBgStore.clearPendingImage(this)
                settings.skinBgImage = ""
                settings.skinBgVideo = ""
                settings.skinBgVideoStartSec = 0
                settings.skinBgVideoEndSec = 0
                settings.skinBgCropZoom = 1f
                settings.skinBgCropX = 0.5f
                settings.skinBgCropY = 0.5f
                resetCropDraft()
                store.saveSettings(settings)
                toast("背景已移除，已回到纯色皮肤")
                buildUi()
            })
        }
        val pendingVideo = SkinBgStore.pendingVideo(this)
        if (pendingVideo != null) {
            val dur = if (pendingVideoDurationSec > 0) {
                pendingVideoDurationSec
            } else {
                SkinBgStore.probeDurationSec(pendingVideo)
            }
            if (dur > 0) {
                if (pendingEndSec <= pendingStartSec || pendingEndSec > dur ||
                    pendingStartSec >= dur
                ) {
                    pendingStartSec = 0
                    pendingEndSec = minOf(dur, 5)
                }
                col.addView(title("截取视频片段"))
                col.addView(body(
                    "视频共 ${dur} 秒。拖动滑杆选起止秒数（秒级，最长截 30 秒），" +
                        "下面预览循环播放所截片段，保存后键盘背景就播这一段。" +
                        "空间裁剪与截秒是两回事：秒数定播哪段时间；裁剪在预览上拖动/双指缩放或拉取景缩放，" +
                        "定画面显示哪一块，保存时一并存下。"
                ))
                val pv = LoopSegmentView(this)
                skinBgViews += pv
                pv.setSource(
                    pendingVideo, pendingStartSec * 1000, pendingEndSec * 1000
                )
                col.addView(pv, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(210f)
                ))
                val pendingSize = SkinBgStore.probeSize(pendingVideo, true)
                cropVideoEditors += pv
                attachCropGestures(pv, pendingSize.first, pendingSize.second)
                pv.setCropTransform(cropZoomDraft, cropCenterXDraft, cropCenterYDraft)
                if (currentTab == 1) pv.play()
                col.addView(cropZoomSliderRow())
                val startLabel = body("起始：第 ${pendingStartSec} 秒")
                col.addView(startLabel)
                val startBar = SeekBar(this).apply {
                    max = dur
                    progress = pendingStartSec
                }
                col.addView(startBar)
                val endLabel = body("结束：第 ${pendingEndSec} 秒")
                col.addView(endLabel)
                val endBar = SeekBar(this).apply {
                    max = dur
                    progress = pendingEndSec
                }
                col.addView(endBar)
                startBar.setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                            sb: SeekBar?, progress: Int, fromUser: Boolean
                        ) {
                            if (!fromUser) return
                            var v = progress
                            if (v >= pendingEndSec) v = pendingEndSec - 1
                            pendingStartSec = v.coerceIn(0, dur - 1)
                            sb?.progress = pendingStartSec
                            startLabel.text = "起始：第 ${pendingStartSec} 秒"
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {
                            pv.setSource(
                                pendingVideo,
                                pendingStartSec * 1000, pendingEndSec * 1000
                            )
                            pv.play()
                        }
                    }
                )
                endBar.setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                            sb: SeekBar?, progress: Int, fromUser: Boolean
                        ) {
                            if (!fromUser) return
                            var v = progress
                            if (v <= pendingStartSec) v = pendingStartSec + 1
                            pendingEndSec = v.coerceIn(1, dur)
                            sb?.progress = pendingEndSec
                            endLabel.text = "结束：第 ${pendingEndSec} 秒"
                        }
                        override fun onStartTrackingTouch(sb: SeekBar?) {}
                        override fun onStopTrackingTouch(sb: SeekBar?) {
                            pv.setSource(
                                pendingVideo,
                                pendingStartSec * 1000, pendingEndSec * 1000
                            )
                            pv.play()
                        }
                    }
                )
                col.addView(button("保存这段视频背景") {
                    try {
                        val (f, range) = SkinBgStore.commitPendingVideo(
                            this, pendingStartSec, pendingEndSec
                        )
                        val st = store.loadSettings()
                        st.skinBgVideo = f.name
                        st.skinBgImage = ""
                        st.skinBgVideoStartSec = range.first
                        st.skinBgVideoEndSec = range.second
                        st.skinBgCropZoom = cropZoomDraft
                        st.skinBgCropX = cropCenterXDraft
                        st.skinBgCropY = cropCenterYDraft
                        st.nightMode = false
                        store.saveSettings(st)
                        pendingVideoDurationSec = 0
                        pendingStartSec = 0
                        pendingEndSec = 0
                        toast("视频背景已保存：第 ${range.first}–${range.second} 秒循环")
                        buildUi()
                    } catch (e: Exception) {
                        toast(e.message ?: "保存失败")
                    }
                })
                col.addView(button("取消截取") {
                    SkinBgStore.clearPending(this)
                    pendingVideoDurationSec = 0
                    pendingStartSec = 0
                    pendingEndSec = 0
                    toast("已取消截取，原背景不变")
                    buildUi()
                })
            } else {
                col.addView(body("待截取的视频无法读取时长，不能做背景。"))
                col.addView(button("清除这个视频") {
                    SkinBgStore.clearPending(this)
                    buildUi()
                })
            }
        }

        // —— 输入设置页
        col = pageInput
        col.addView(pageTitle("输入设置"))
        col.addView(body("打字与候选相关开关都在本页，改完立即存盘；键盘工具箱里也有常用项的快捷开关。"))

        fun switchGroup(labelText: String, rows: List<LinearLayout>): LinearLayout {
            val card = groupCard()
            card.addView(groupLabel(labelText))
            rows.forEachIndexed { idx, row ->
                if (idx > 0) card.addView(divider())
                card.addView(row)
            }
            return card
        }

        col.addView(switchGroup("输入", listOf(
            switchRow("繁体输入", settings.traditional) {
                settings.traditional = it; store.saveSettings(settings)
            },
            switchRow("中文联想（选词后接着联想可接词）", settings.chineseAssoc) {
                settings.chineseAssoc = it; store.saveSettings(settings)
            },
            switchRow("按应用记住语言", settings.rememberLangPerApp) {
                settings.rememberLangPerApp = it; store.saveSettings(settings)
            }
        )))
        col.addView(switchGroup("反馈", listOf(
            switchRow("按键音效", settings.sound) {
                settings.sound = it; store.saveSettings(settings)
            },
            switchRow("振动反馈", settings.vibrate) {
                settings.vibrate = it; store.saveSettings(settings)
            }
        )))
        val gameCard = switchGroup("游戏", listOf(
            switchRow("游戏小键盘（仅游戏模式下生效，可拖动）", settings.miniKeyboard) {
                settings.miniKeyboard = it; store.saveSettings(settings)
            },
            switchRow("游戏模式（手动开启）", settings.gameMode) {
                settings.gameMode = it; store.saveSettings(settings)
            }
        ))
        gameCard.addView(caption(
            "小键盘只在游戏模式下弹出：打开声明为游戏类的 App 时自动生效；" +
                "认不出的游戏先开「游戏模式」，玩完关掉恢复普通键盘。"
        ))
        col.addView(gameCard)
        col.addView(switchGroup("隐私", listOf(
            switchRow("无痕模式（不学习、不记剪贴板）", settings.incognito) {
                settings.incognito = it; store.saveSettings(settings)
            }
        )))

        val langCard = groupCard()
        col.addView(langCard)
        langCard.addView(groupLabel("语言"))
        langCard.addView(body("当前语言：${settings.lang.label}（在键盘上点语言键切换，长按可选）"))
        langCard.addView(button("语言切到中文") {
            settings.lang = Lang.ZH; store.saveSettings(settings); buildUi()
        })

        val f = settings.fuzzy
        col.addView(switchGroup("模糊音", listOf(
            switchRow("zh / z 不分", f.zhZ) {
                settings.fuzzy = settings.fuzzy.copy(zhZ = it); store.saveSettings(settings)
            },
            switchRow("ch / c 不分", f.chC) {
                settings.fuzzy = settings.fuzzy.copy(chC = it); store.saveSettings(settings)
            },
            switchRow("sh / s 不分", f.shS) {
                settings.fuzzy = settings.fuzzy.copy(shS = it); store.saveSettings(settings)
            },
            switchRow("n / l 不分", f.nL) {
                settings.fuzzy = settings.fuzzy.copy(nL = it); store.saveSettings(settings)
            },
            switchRow("in / ing 不分", f.inIng) {
                settings.fuzzy = settings.fuzzy.copy(inIng = it); store.saveSettings(settings)
            },
            switchRow("en / eng 不分", f.enEng) {
                settings.fuzzy = settings.fuzzy.copy(enEng = it); store.saveSettings(settings)
            },
            switchRow("an / ang 不分", f.anAng) {
                settings.fuzzy = settings.fuzzy.copy(anAng = it); store.saveSettings(settings)
            },
            switchRow("f / h 不分", f.fH) {
                settings.fuzzy = settings.fuzzy.copy(fH = it); store.saveSettings(settings)
            }
        )))

        col = pageLexicon
        col.addView(pageTitle("常用语"))
        store.phrases().forEach { phrase ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                minimumHeight = dp(52f)
                background = cardBackground()
                setPadding(dp(14f), dp(4f), dp(8f), dp(4f))
            }
            row.addView(TextView(this).apply {
                text = if (phrase.abbr.isNotEmpty()) {
                    "${phrase.abbr} → ${phrase.text}"
                } else phrase.text
                textSize = 15f
                applyFont()
                setTextColor(ink)
                setPadding(0, dp(8f), 0, dp(8f))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "删"
                background = cardBackground()
                setTextColor(0xFFB3261E.toInt())
                contentDescription = "删除常用语 ${phrase.text}"
                setOnClickListener {
                    store.savePhrases(store.phrases().filter { it != phrase })
                    buildUi()
                }
            })
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8f)) }
            col.addView(row)
        }
        val abbrInput = inputField("缩写（可空，如 dz）")
        val phraseInput = inputField("常用语内容")
        val phraseForm = groupCard()
        col.addView(phraseForm)
        phraseForm.addView(groupLabel("添加常用语"))
        phraseForm.addView(abbrInput)
        phraseForm.addView(phraseInput)
        phraseForm.addView(button("添加常用语") {
            val text = phraseInput.text.toString().trim()
            if (text.isEmpty()) {
                toast("先填常用语内容")
            } else {
                store.savePhrases(
                    store.phrases() + Phrase(abbrInput.text.toString().trim(), text)
                )
                buildUi()
            }
        })

        col.addView(title("个人词库"))
        val words = store.personalWordList().take(50)
        if (words.isEmpty()) {
            col.addView(body("还没有学到的词。日常打字选词后，这里会出现你的常用词。"))
        } else {
            words.forEach { (word, pinyin, count) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    minimumHeight = dp(52f)
                    background = cardBackground()
                    setPadding(dp(14f), dp(4f), dp(8f), dp(4f))
                }
                row.addView(TextView(this).apply {
                    text = "$word（$pinyin · $count 次）"
                    textSize = 15f
                    applyFont()
                    setTextColor(ink)
                    setPadding(0, dp(8f), 0, dp(8f))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(Button(this).apply {
                    text = "删"
                background = cardBackground()
                setTextColor(0xFFB3261E.toInt())
                    contentDescription = "删除词 $word"
                    setOnClickListener {
                        store.deleteWord(word, pinyin)
                        buildUi()
                    }
                })
                row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8f)) }
            col.addView(row)
            }
        }
        val newWord = inputField("自造词（如人名）")
        val newPinyin = inputField("拼音（如 mujin）")
        val wordForm = groupCard()
        col.addView(wordForm)
        wordForm.addView(groupLabel("添加自造词"))
        wordForm.addView(newWord)
        wordForm.addView(newPinyin)
        wordForm.addView(button("添加自造词") {
            val w = newWord.text.toString().trim()
            // 与引擎归一口径一致：u:/ü 都写成 v，隔断符号去掉
            val py = newPinyin.text.toString().trim().lowercase()
                .replace("u:", "v").replace('ü', 'v').replace("'", "")
            if (w.isEmpty() || py.isEmpty() || !py.all { it in 'a'..'z' }) {
                toast("词和拼音都要填，拼音只用小写字母")
            } else {
                store.addUserWord(w, py)
                toast("已添加：$w")
                buildUi()
            }
        })

        col = pageBackup
        col.addView(pageTitle("导入 / 导出"))
        val ioCard = groupCard()
        col.addView(ioCard)
        ioCard.addView(body(
            "可导入搜狗导出的文本词库/短语（每行一个词，或「拼音,词」「缩写=短语」），" +
                "也可导入舒写自己的备份。导出生成 JSON 备份文件。"
        ))
        ioCard.addView(button("导入词库 / 短语 / 备份（选文件）") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT)
        })
        ioCard.addView(button("导出备份") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "shuxie-backup.json")
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_EXPORT)
        })

        col.addView(title("隐私与数据"))
        val privacyCard = groupCard()
        col.addView(privacyCard)
        privacyCard.addView(body(
            "核心输入离线完成，词库、学习记录、常用语、剪贴板只存在本机。" +
                "密码等敏感输入框不学习；无痕模式下不学习、不记剪贴板。" +
                "剪贴板历史自动过滤验证码等敏感内容，未固定的 7 天过期。"
        ))
        privacyCard.addView(button("清除学习记录") {
            store.clearLearning(); toast("学习记录已清除"); buildUi()
        })
        privacyCard.addView(button("清除剪贴板历史") {
            store.clearClipboard(); toast("剪贴板历史已清除")
        })
        privacyCard.addView(dangerButton("清除全部本地数据") {
            store.clearAll(); toast("全部本地数据已清除"); buildUi()
        })

        col = pageAbout
        col.addView(pageTitle("帮助与反馈"))
        col.addView(title("怎么用"))
        val helpCard = groupCard()
        col.addView(helpCard)
        helpCard.addView(body(
            "键盘最左边是工具箱：键盘调节、抬高、单手、夜间、繁体、皮肤、" +
                "定制工具栏都在里面，更多设置在最后。"
        ))
        helpCard.addView(body(
            "右上角 ⌄ 关闭键盘；候选栏右侧展开图标看全部候选；组字拼音可点某段改拼音。"
        ))
        helpCard.addView(body(
            "长按空格语音输入，空格左右滑动移光标；" +
                "长按候选词可置顶、降权、删词；长按中/英键可选语言。"
        ))
        helpCard.addView(caption("问题与建议：github.com/zilo1002/ShuxieInput-method. 的 Issues。"))
        col.addView(title("键盘种类"))
        val kbCard = groupCard()
        col.addView(kbCard)
        kbCard.addView(body(
            "五种键盘（双拼/笔画/五笔/半屏手写/全屏手写）在键盘选择面板里切换：" +
                "双拼为小鹤方案；笔画按笔顺查字；五笔为86码表；手写为模板识别常用字。"
        ))
        col.addView(caption("当前版本：${versionName()}"))

        // 内容列宽封顶居中：宽屏/横屏不把每一行拉满到屏幕两边（0.1.3.5 重排）
        pagesCol.layoutParams = FrameLayout.LayoutParams(
            dp(
                AppLayout.contentWidthDp(
                    resources.displayMetrics.widthPixels /
                        resources.displayMetrics.density
                )
            ),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.CENTER_HORIZONTAL
        )
        scroll.addView(pagesCol)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        outer.addView(View(this).apply { setBackgroundColor(hairline) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)))
        // 底部抽屉书签键位（按参考视频）：六张彩色书签并排，选中页上浮。
        // 无托盘前板：真机反馈底部白色 pill 盖住书签下半截，要求删掉，整条前板已移除。
        // 六页入口与跳转不变（全名在 contentDescription 里），短标签只为并排不挤断。
        val tabContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(AppTabs.CONTAINER_HEIGHT_DP)
            )
            setBackgroundColor(paper)
        }
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.BOTTOM
            setPadding(dp(10f), 0, dp(10f), 0)
        }
        tabContainer.addView(tabBar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        val tabLabelViews = mutableListOf<TextView>()
        val tabViews = mutableListOf<LinearLayout>()
        AppTabs.LABELS.forEachIndexed { idx, label ->
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(9f), 0, 0)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    val r = dp(14f).toFloat()
                    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
                    setColor(AppTabs.COLORS[idx])
                }
                isClickable = true
                contentDescription = "切换到$label"
                setOnClickListener { currentTab = idx; showTab() }
            }
            tab.addView(TextView(this).apply {
                text = AppTabs.ICONS[idx]
                textSize = 20f
                applyFont(medium = idx == currentTab)
                setTextColor(0xFF38322A.toInt())
                gravity = android.view.Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            val labelView = TextView(this).apply {
                text = AppTabs.DISPLAY_LABELS[idx]
                textSize = 11.5f
                applyFont(medium = idx == currentTab)
                setTextColor(0xFF38322A.toInt())
                gravity = android.view.Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            tab.addView(labelView, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            tabLabelViews += labelView
            tabViews += tab
            tabBar.addView(tab, LinearLayout.LayoutParams(
                0, dp(AppTabs.TAB_HEIGHT_DP), 1f
            ).apply { setMargins(dp(1.5f), 0, dp(1.5f), 0) })
        }
        tabButtons = tabLabelViews
        tabContainers = tabViews
        outer.addView(tabContainer)
        outer.addView(tabContainer)
        showTab()
        setContentView(outer)
    }

    private fun showTab() {
        tabPages.forEachIndexed { i, page ->
            page.visibility = if (i == currentTab) View.VISIBLE else View.GONE
        }
        tabButtons.forEachIndexed { i, btn ->
            val selected = i == currentTab
            // 书签标签固定深墨色（粉彩底上可读），选中靠上浮+粗体区分
            btn.setTextColor(0xFF38322A.toInt())
            btn.typeface = BundledFont.get(this, selected)
        }
        tabContainers.forEachIndexed { i, tab ->
            tab.translationY = -dp(AppTabs.raiseDp(AppTabs.isSelected(i, currentTab))).toFloat()
        }
        tabScroll?.scrollTo(0, 0)
    }

    private fun versionName(): String = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName ?: "未知"
    } catch (_: Exception) {
        "未知"
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    @Deprecated("用 request code 区分导入导出")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            when (requestCode) {
                REQ_IMPORT -> {
                    // 大词库导入（建词库索引 + 逐行解析）在主线程会卡死界面，
                    // 放到后台线程跑，完成后再回主线程提示并刷新。
                    Thread {
                        try {
                            val text = contentResolver.openInputStream(uri)?.use {
                                it.bufferedReader().readText()
                            } ?: ""
                            val count = if (text.trimStart().startsWith("{")) {
                                store.importBackup(text)
                            } else {
                                store.importSogouText(text) { word -> pinyinOfWord(word) }
                            }
                            runOnUiThread {
                                toast("导入完成：$count 条")
                                buildUi()
                            }
                        } catch (e: Exception) {
                            runOnUiThread { toast("操作失败：${e.message}") }
                        }
                    }.start()
                }
                REQ_EXPORT -> {
                    contentResolver.openOutputStream(uri)?.use {
                        it.write(store.exportBackup().toByteArray(Charsets.UTF_8))
                    }
                    toast("备份已导出")
                }
                REQ_BG_IMAGE -> {
                    // 图片先拷成待裁剪文件并验图，进皮肤页拖动/缩放定取景，点保存才替换旧背景；
                    // 裁剪默认铺满完整画面，不擅自切掉未选区域；失败明确提示不假装生效
                    Thread {
                        try {
                            SkinBgStore.savePendingImage(this, uri)
                            runOnUiThread {
                                resetCropDraft()
                                currentTab = 1
                                toast("图片已选好，在下面拖动裁剪取景后保存")
                                buildUi()
                            }
                        } catch (e: Exception) {
                            runOnUiThread { toast(e.message ?: "背景图片设置失败") }
                        }
                    }.start()
                }
                REQ_BG_VIDEO -> {
                    // 视频先拷成待截取文件并读时长，之后在皮肤页拖滑杆截几秒再保存
                    Thread {
                        try {
                            val (file, duration) = SkinBgStore.savePendingVideo(this, uri)
                            pendingVideoDurationSec = duration
                            pendingStartSec = 0
                            pendingEndSec = minOf(duration, 5)
                            runOnUiThread {
                                resetCropDraft()
                                currentTab = 1
                                toast("视频已选好，拖动滑杆截取几秒并在预览上裁剪取景")
                                buildUi()
                            }
                        } catch (e: Exception) {
                            runOnUiThread { toast(e.message ?: "视频读取失败") }
                        }
                    }.start()
                }
            }
        } catch (e: Exception) {
            toast("操作失败：${e.message}")
        }
    }

    /** 给导入的纯词行补拼音：查内置词库（反向索引按需构建）。 */
    private var reverseIndex: Map<String, String>? = null
    private fun pinyinOfWord(word: String): String? {
        val index = reverseIndex ?: run {
            val lex = Lexicon.load(
                assets.open("lexicon.tsv"),
                assets.open("boost.tsv"),
                assets.open("syllables.txt").bufferedReader().readText(),
                assets.open("cedict.tsv")
            )
            val map = HashMap<String, String>()
            for (e in lex.entries.sortedByDescending { it.freq }) {
                map.putIfAbsent(e.word, e.pinyin)
            }
            reverseIndex = map
            map
        }
        return index[word]
    }

    companion object {
        // 与麦克风权限请求码 1001 分开，免得两处 1001 混淆
        private const val REQ_IMPORT = 2001
        private const val REQ_EXPORT = 2002
        private const val REQ_BG_IMAGE = 2003
        private const val REQ_BG_VIDEO = 2004
    }
}
