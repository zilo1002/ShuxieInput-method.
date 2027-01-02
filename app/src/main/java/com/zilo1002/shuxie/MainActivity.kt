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
import com.zilo1002.shuxie.ime.Design
import com.zilo1002.shuxie.ime.LoopSegmentView
import com.zilo1002.shuxie.ime.Skin
import com.zilo1002.shuxie.ime.SkinBgStore
import com.zilo1002.shuxie.ime.Skins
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
    private var tabScroll: ScrollView? = null

    // 皮肤背景预览播放器（须随界面重建释放，避免旧预览继续播）
    private val skinBgViews = mutableListOf<LoopSegmentView>()
    // 视频截取进行中的状态：待截取文件在 skin_bg/pending_video.*，这里只记时长与起止秒
    private var pendingVideoDurationSec: Int = 0
    private var pendingStartSec: Int = 0
    private var pendingEndSec: Int = 0

    // 与键盘同一套配色：跟随当前皮肤/夜间/自定义皮肤（存盘值），不再写死宣纸色；
    // 界面在打开时取色，页内改夜间后重开本页生效
    private fun currentSkin(): Skin {
        val s = store.loadSettings()
        return Skins.applyCustom(
            Skins.get(s.skin, s.nightMode),
            s.customBg, s.customKeyBg, s.customKeyText, s.customAccent
        )
    }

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
            cornerRadius = dp(12f).toFloat()
            setColor(fill)
            setStroke(dp(1f), hairline)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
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

    private fun title(text: String, size: Float = 22f): TextView = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(ink)
        applyFont(medium = true)
        setPadding(0, dp(26f), 0, dp(8f))
        includeFontPadding = true
    }

    private fun body(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        applyFont()
        setTextColor(muted)
        setPadding(0, dp(2f), 0, dp(8f))
        setLineSpacing(0f, 1.25f)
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

    private fun switchRow(
        label: String, checked: Boolean, onChange: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = dp(56f)
            setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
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
            setPadding(dp(20f), dp(10f), dp(20f), dp(28f))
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

        col.addView(title("第一步：启用舒写"))
        col.addView(body(
            "1. 点下面按钮，跳到系统输入法设置，打开「舒写」开关。\n" +
                "2. 回到这里，点「切换到舒写」，在列表里选舒写。\n" +
                "3. 在试打框里打一句，确认候选和切换都正常。"
        ))
        col.addView(button("打开系统输入法设置") {
            startActivity(Intent(AndroidSettings.ACTION_INPUT_METHOD_SETTINGS))
        })
        col.addView(button("切换到舒写") {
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
        fun swatchRow(current: Int, colors: List<Int>, onPick: (Int) -> Unit) {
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
            col.addView(row)
        }

        // —— 键盘与皮肤页（夜间开关原在常用设置里，移到这里与皮肤同页）
        col = pageSkin
        col.addView(title("键盘与皮肤"))
        col.addView(body(
            "夜间模式、预设皮肤、自定义配色都在本页，改完立即存盘生效。" +
                "开启夜间时键盘强制走墨黑皮肤；关掉后恢复预设或自定义配色。"
        ))
        col.addView(switchRow("夜间模式", settings.nightMode) {
            settings.nightMode = it; store.saveSettings(settings)
        })
        col.addView(title("预设皮肤"))
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        col.addView(presetRow)
        Skins.ALL.forEachIndexed { i, sk ->
            addChip(presetRow, sk.name, settings.skin == i && !settings.nightMode) {
                settings.skin = i
                settings.nightMode = false
                store.saveSettings(settings)
                buildUi()
            }
        }
        col.addView(body(
            "切换预设皮肤不会清空下面的自定义配色；标题栏选自定义后，键盘工具箱的" +
                "「皮肤」项会显示「自定义」。自定义只覆盖你点的那几项，没点的走预设。"
        ))
        col.addView(title("自定义皮肤"))
        col.addView(body("点色块即存盘生效。键盘背景改了，候选与工具栏文字会按背景明暗自动派生。"))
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
        col.addView(body("键盘背景"))
        swatchRow(settings.customBg, Skins.CUSTOM_BG_COLORS, pickBg)
        col.addView(body("按键底色"))
        swatchRow(settings.customKeyBg, Skins.CUSTOM_KEY_BG_COLORS, pickKeyBg)
        col.addView(body("按键文字"))
        swatchRow(settings.customKeyText, Skins.CUSTOM_KEY_TEXT_COLORS, pickKeyText)
        col.addView(body("强调色（首选候选/选中态）"))
        swatchRow(settings.customAccent, Skins.CUSTOM_ACCENT_COLORS, pickAccent)
        col.addView(button("恢复默认配色") {
            settings.customBg = 0; settings.customKeyBg = 0
            settings.customKeyText = 0; settings.customAccent = 0
            store.saveSettings(settings); buildUi()
        })


        col.addView(title("背景图片 / 视频"))
        col.addView(body(
            "上传图片或视频做键盘背景，图片和视频二选一，换新自动清掉旧的。" +
                "视频可截取一段（最长 30 秒）循环播放：只保存起止秒数、不转码，" +
                "键盘隐藏时暂停、重新显示续播。图片不超过 20MB，视频不超过 100MB。"
        ))
        when {
            settings.skinBgImage.isNotEmpty() -> {
                col.addView(body("当前背景：图片"))
                val f = SkinBgStore.imageFile(this, settings.skinBgImage)
                    ?: SkinBgStore.existingImage(this)
                if (f != null) {
                    val iv = ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(SkinBgStore.decodeSampled(f, 720))
                    }
                    col.addView(iv, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(150f)
                    ))
                } else {
                    col.addView(body("背景图片文件不在，键盘会回退纯色；重新上传即可。"))
                }
            }
            settings.skinBgVideo.isNotEmpty() -> {
                col.addView(body(
                    "当前背景：视频第 ${settings.skinBgVideoStartSec}–" +
                        "${settings.skinBgVideoEndSec} 秒循环播放"
                ))
                val f = SkinBgStore.videoFile(this, settings.skinBgVideo)
                    ?: SkinBgStore.existingVideo(this)
                if (f != null) {
                    val pv = LoopSegmentView(this)
                    skinBgViews += pv
                    pv.setSource(
                        f,
                        settings.skinBgVideoStartSec * 1000,
                        settings.skinBgVideoEndSec * 1000
                    )
                    col.addView(pv, LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(160f)
                    ))
                    if (currentTab == 1) pv.play()
                } else {
                    col.addView(body("背景视频文件不在，键盘会回退纯色；重新上传即可。"))
                }
            }
            else -> col.addView(body("当前背景：纯色皮肤"))
        }
        col.addView(button("上传图片背景") { pickSkinMedia(image = true) })
        col.addView(button("上传视频背景") { pickSkinMedia(image = false) })
        if (settings.hasSkinBackground) {
            col.addView(button("移除背景（回到纯色皮肤）") {
                SkinBgStore.clearAll(this)
                SkinBgStore.clearPending(this)
                settings.skinBgImage = ""
                settings.skinBgVideo = ""
                settings.skinBgVideoStartSec = 0
                settings.skinBgVideoEndSec = 0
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
                        "下面预览循环播放所截片段，保存后键盘背景就播这一段。"
                ))
                val pv = LoopSegmentView(this)
                skinBgViews += pv
                pv.setSource(
                    pendingVideo, pendingStartSec * 1000, pendingEndSec * 1000
                )
                col.addView(pv, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(170f)
                ))
                if (currentTab == 1) pv.play()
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
        col.addView(title("输入设置"))
        col.addView(switchRow("繁体输入", settings.traditional) {
            settings.traditional = it; store.saveSettings(settings)
        })
        col.addView(switchRow("按键音效", settings.sound) {
            settings.sound = it; store.saveSettings(settings)
        })
        col.addView(switchRow("振动反馈", settings.vibrate) {
            settings.vibrate = it; store.saveSettings(settings)
        })
        col.addView(switchRow("无痕模式（不学习、不记剪贴板）", settings.incognito) {
            settings.incognito = it; store.saveSettings(settings)
        })
        col.addView(switchRow("按应用记住语言", settings.rememberLangPerApp) {
            settings.rememberLangPerApp = it; store.saveSettings(settings)
        })
        col.addView(body("当前语言：${settings.lang.label}（在键盘上点语言键切换，长按可选）"))
        col.addView(button("语言切到中文") {
            settings.lang = Lang.ZH; store.saveSettings(settings); buildUi()
        })

        col.addView(title("模糊音"))
        val f = settings.fuzzy
        col.addView(switchRow("zh / z 不分", f.zhZ) {
            settings.fuzzy = settings.fuzzy.copy(zhZ = it); store.saveSettings(settings)
        })
        col.addView(switchRow("ch / c 不分", f.chC) {
            settings.fuzzy = settings.fuzzy.copy(chC = it); store.saveSettings(settings)
        })
        col.addView(switchRow("sh / s 不分", f.shS) {
            settings.fuzzy = settings.fuzzy.copy(shS = it); store.saveSettings(settings)
        })
        col.addView(switchRow("n / l 不分", f.nL) {
            settings.fuzzy = settings.fuzzy.copy(nL = it); store.saveSettings(settings)
        })
        col.addView(switchRow("in / ing 不分", f.inIng) {
            settings.fuzzy = settings.fuzzy.copy(inIng = it); store.saveSettings(settings)
        })
        col.addView(switchRow("en / eng 不分", f.enEng) {
            settings.fuzzy = settings.fuzzy.copy(enEng = it); store.saveSettings(settings)
        })
        col.addView(switchRow("an / ang 不分", f.anAng) {
            settings.fuzzy = settings.fuzzy.copy(anAng = it); store.saveSettings(settings)
        })
        col.addView(switchRow("f / h 不分", f.fH) {
            settings.fuzzy = settings.fuzzy.copy(fH = it); store.saveSettings(settings)
        })

        col = pageLexicon
        col.addView(title("常用语"))
        store.phrases().forEach { phrase ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                minimumHeight = dp(52f)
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
                contentDescription = "删除常用语 ${phrase.text}"
                setOnClickListener {
                    store.savePhrases(store.phrases().filter { it != phrase })
                    buildUi()
                }
            })
            col.addView(row)
        }
        val abbrInput = EditText(this).apply { hint = "缩写（可空，如 dz）"; textSize = 15f; applyFont(); setTextColor(ink); background = cardBackground(); minHeight = dp(52f); setPadding(dp(14f), dp(10f), dp(14f), dp(10f)) }
        val phraseInput = EditText(this).apply { hint = "常用语内容"; textSize = 15f; applyFont(); setTextColor(ink); background = cardBackground(); minHeight = dp(52f); setPadding(dp(14f), dp(10f), dp(14f), dp(10f)) }
        col.addView(abbrInput)
        col.addView(phraseInput)
        col.addView(button("添加常用语") {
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
                    contentDescription = "删除词 $word"
                    setOnClickListener {
                        store.deleteWord(word, pinyin)
                        buildUi()
                    }
                })
                col.addView(row)
            }
        }
        val newWord = EditText(this).apply { hint = "自造词（如人名）"; textSize = 15f; applyFont(); setTextColor(ink); background = cardBackground(); minHeight = dp(52f); setPadding(dp(14f), dp(10f), dp(14f), dp(10f)) }
        val newPinyin = EditText(this).apply { hint = "拼音（如 mujin）"; textSize = 15f; applyFont(); setTextColor(ink); background = cardBackground(); minHeight = dp(52f); setPadding(dp(14f), dp(10f), dp(14f), dp(10f)) }
        col.addView(newWord)
        col.addView(newPinyin)
        col.addView(button("添加自造词") {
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
        col.addView(title("导入 / 导出"))
        col.addView(body(
            "可导入搜狗导出的文本词库/短语（每行一个词，或「拼音,词」「缩写=短语」），" +
                "也可导入舒写自己的备份。导出生成 JSON 备份文件。"
        ))
        col.addView(button("导入词库 / 短语 / 备份（选文件）") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT)
        })
        col.addView(button("导出备份") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "shuxie-backup.json")
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_EXPORT)
        })

        col.addView(title("隐私与数据"))
        col.addView(body(
            "核心输入离线完成，词库、学习记录、常用语、剪贴板只存在本机。" +
                "密码等敏感输入框不学习；无痕模式下不学习、不记剪贴板。" +
                "剪贴板历史自动过滤验证码等敏感内容，未固定的 7 天过期。"
        ))
        col.addView(button("清除学习记录") {
            store.clearLearning(); toast("学习记录已清除"); buildUi()
        })
        col.addView(button("清除剪贴板历史") {
            store.clearClipboard(); toast("剪贴板历史已清除")
        })
        col.addView(button("清除全部本地数据") {
            store.clearAll(); toast("全部本地数据已清除"); buildUi()
        })

        col = pageAbout
        col.addView(title("帮助与反馈"))
        col.addView(body(
            "键盘最左边是工具箱：键盘调节、抬高、单手、夜间、繁体、皮肤、" +
                "定制工具栏都在里面，更多设置在最后。右上角 ⌄ 关闭键盘；" +
                "候选栏右侧展开图标看全部候选；组字拼音可点某段改拼音；" +
                "长按空格语音输入，空格左右滑动移光标；" +
                "长按候选词可置顶、降权、删词；长按中/英键可选语言。\n" +
                "问题与建议：github.com/zilo1002/ShuxieInput-method. 的 Issues。"
        ))
        col.addView(body("当前版本：${versionName()}"))
        col.addView(body(
            "五种键盘（双拼/笔画/五笔/半屏手写/全屏手写）在键盘选择面板里切换：" +
                "双拼为小鹤方案；笔画按笔顺查字；五笔为86码表；手写为模板识别常用字。"
        ))

        scroll.addView(pagesCol)
        outer.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        outer.addView(View(this).apply { setBackgroundColor(hairline) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)))
        val tabs = listOf("概览", "键盘与皮肤", "输入设置", "词库", "备份恢复", "关于")
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(card)
            setPadding(dp(2f), dp(4f), dp(2f), dp(8f))
        }
        tabButtons = tabs.mapIndexed { idx, label ->
            TextView(this).apply {
                text = label
                textSize = 13f
                applyFont(medium = idx == currentTab)
                gravity = android.view.Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                isClickable = true
                contentDescription = "切换到$label"
                setOnClickListener { currentTab = idx; showTab() }
                layoutParams = LinearLayout.LayoutParams(0, dp(48f), 1f)
            }.also { tabBar.addView(it) }
        }
        outer.addView(tabBar)
        showTab()
        setContentView(outer)
    }

    private fun showTab() {
        tabPages.forEachIndexed { i, page ->
            page.visibility = if (i == currentTab) View.VISIBLE else View.GONE
        }
        tabButtons.forEachIndexed { i, btn ->
            val selected = i == currentTab
            btn.setTextColor(if (selected) accent else muted)
            btn.typeface = BundledFont.get(this, selected)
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
                    // 图片拷进应用私有存储并验图，成功后才替换旧背景；失败明确提示不假装生效
                    Thread {
                        try {
                            val f = SkinBgStore.saveImage(this, uri)
                            runOnUiThread {
                                val st = store.loadSettings()
                                st.skinBgImage = f.name
                                st.skinBgVideo = ""
                                st.skinBgVideoStartSec = 0
                                st.skinBgVideoEndSec = 0
                                st.nightMode = false
                                store.saveSettings(st)
                                toast("背景图片已设置")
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
                                currentTab = 1
                                toast("视频已选好，拖动滑杆截取要循环的几秒")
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
