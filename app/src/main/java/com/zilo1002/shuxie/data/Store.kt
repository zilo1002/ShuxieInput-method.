package com.zilo1002.shuxie.data

import android.content.Context
import android.content.SharedPreferences
import com.zilo1002.shuxie.engine.FuzzySettings
import com.zilo1002.shuxie.engine.PersonalAdjuster
import com.zilo1002.shuxie.ime.SkinStorageKeys
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ln
import kotlin.math.max

data class Settings(
    var lang: Lang = Lang.ZH,
    var lastForeignLang: Lang = Lang.EN, // 点按中/英键互切的对象
    var keyboardMode: KeyboardMode = KeyboardMode.FULL,
    var skin: Int = 0,
    var nightMode: Boolean = false,
    var traditional: Boolean = false,
    var chineseAssoc: Boolean = false, // 中文联想：选完词/字上屏后显示以其为前缀的词
    var miniKeyboard: Boolean = false, // 游戏小悬浮键盘（九键/笔画方框缩小版）
    var gameMode: Boolean = false, // 手动游戏模式：游戏小键盘生效门槛之一（见 MiniKeyboardLogic）
    var oneHand: Int = 0, // 0 关，1 左，2 右
    var raiseDp: Int = 0,
    var keyHeightScale: Float = 1.0f,
    var fontScale: Float = 1.0f,
    var sound: Boolean = false,
    var vibrate: Boolean = true,
    var incognito: Boolean = false,
    var rememberLangPerApp: Boolean = true,
    var enSpellMode: Boolean = true, // 外文键盘拼写模式：开出候选，关直接上屏
    var translateSourceLang: String = "auto", // 快捷翻译源语言：auto 或 zh/en/de/ja/ko
    var translateTargetLang: String = "", // 快捷翻译目标语言代码；空=未选过，首开按当前键盘语言给建议
    var translatePair: String = "en", // 旧版中文互译对设置；新版由源/目标语言独立选择
    var fuzzy: FuzzySettings = FuzzySettings(),
    var toolbarItems: List<String> = DEFAULT_TOOLBAR,
    var customBg: Int = 0, // 自定义皮肤四色（ARGB），0 = 未自定义走预设皮肤
    var customKeyBg: Int = 0,
    var customKeyText: Int = 0,
    var customAccent: Int = 0,
    // 皮肤背景媒体：应用私有目录里的文件名（skin_bg/ 下），图片与视频二选一；
    // 视频背景只保存播放区间（秒），播放时循环这一段，不转码另存文件
    var skinBgImage: String = "",
    var skinBgVideo: String = "",
    var skinBgVideoStartSec: Int = 0,
    var skinBgVideoEndSec: Int = 0,
    // 自定义皮肤效果（百分比 0..100）：背景透明度/毛玻璃、按键透明度/毛玻璃。
    // 默认背景不透明、无毛玻璃、按键不透明，保持旧观感；按键透明度生效下限 30（见 SkinEffects）。
    var skinBgAlpha: Int = 100,
    var skinBgFrost: Int = 0,
    var skinKeyAlpha: Int = 100,
    var skinKeyFrost: Int = 0,
    // 背景空间裁剪（图片与视频共用）：缩放倍数与可见窗中心（归一化 0..1）。
    // 与视频起止秒截段无关：秒数定播哪段时间，这里定画面哪一块。
    var skinBgCropZoom: Float = 1f,
    var skinBgCropX: Float = 0.5f,
    var skinBgCropY: Float = 0.5f
) {
    val hasCustomSkin: Boolean
        get() = customBg != 0 || customKeyBg != 0 || customKeyText != 0 || customAccent != 0

    val hasSkinBackground: Boolean
        get() = skinBgImage.isNotEmpty() || skinBgVideo.isNotEmpty()

    companion object {
        // 工具栏：工具箱 / 常用语 / 表情 / 键盘选择（图标化，见 IME 服务）。
        // 语言切换留在键盘底行中/英键，工具栏曾放过 lang 却被过滤掉，开关是假的，已摘除。
        val DEFAULT_TOOLBAR = listOf("toolbox", "phrases", "emoji", "keyboard")
        val ALL_TOOLBAR = listOf(
            "toolbox", "phrases", "emoji", "keyboard", "mode",
            "clipboard", "symbols", "settings"
        )
    }
}

data class Phrase(val abbr: String, val text: String)
data class ClipItem(val text: String, val time: Long, val pinned: Boolean = false)

/**
 * 全部本地数据：设置、个人词库、常用语、剪贴板、表情最近使用、按应用语言。
 * 只存 SharedPreferences，不联网。
 */
class Store(context: Context) : PersonalAdjuster {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("shuxie", Context.MODE_PRIVATE)

    // ---------- 设置 ----------
    /**
     * 皮肤分离一次性迁移：App 键缺失时补默认值并打标记，键盘侧键逐字保留不迁移不删除。
     * 之后 App 外观只读 [SkinStorageKeys.APP_PRESET_KEY]，键盘只读键盘侧键，互不干扰。
     */
    fun ensureSkinSeparationMigrated() {
        if (prefs.contains(SkinStorageKeys.SEPARATED_MARKER_KEY)) return
        val e = prefs.edit()
        if (!prefs.contains(SkinStorageKeys.APP_PRESET_KEY)) {
            e.putInt(SkinStorageKeys.APP_PRESET_KEY, SkinStorageKeys.APP_SKIN_DEFAULT_PRESET)
        }
        e.putBoolean(SkinStorageKeys.SEPARATED_MARKER_KEY, true)
        e.apply()
    }

    /** App 页面自身外观预设（独立键，默认宣纸）；键盘皮肤增删改不写此键。 */
    fun loadAppSkinPreset(): Int =
        prefs.getInt(SkinStorageKeys.APP_PRESET_KEY, SkinStorageKeys.APP_SKIN_DEFAULT_PRESET)
            .coerceAtLeast(0)

    fun saveAppSkinPreset(preset: Int) {
        prefs.edit().putInt(
            SkinStorageKeys.APP_PRESET_KEY, preset.coerceAtLeast(0)
        ).apply()
    }

    fun loadSettings(): Settings {
        ensureSkinSeparationMigrated()
        val s = Settings()
        s.lang = Lang.fromCode(prefs.getString("lang", "zh"))
        s.lastForeignLang = LangSwitch.sanitizeLastForeign(
            Lang.fromCode(prefs.getString("lastforeign", "en"))
        )
        s.keyboardMode = when (prefs.getString("kbmode", "full")) {
            "nine" -> KeyboardMode.NINE
            "shuangpin" -> KeyboardMode.SHUANGPIN
            "stroke" -> KeyboardMode.STROKE
            "wubi" -> KeyboardMode.WUBI
            "hw_half" -> KeyboardMode.HANDWRITING_HALF
            "hw_full" -> KeyboardMode.HANDWRITING_FULL
            else -> KeyboardMode.FULL
        }
        s.skin = prefs.getInt("skin", 0).coerceAtLeast(0)
        s.customBg = prefs.getInt("custom_bg", 0)
        s.customKeyBg = prefs.getInt("custom_key_bg", 0)
        s.customKeyText = prefs.getInt("custom_key_text", 0)
        s.customAccent = prefs.getInt("custom_accent", 0)
        s.skinBgImage = prefs.getString("skin_bg_image", "") ?: ""
        s.skinBgVideo = prefs.getString("skin_bg_video", "") ?: ""
        s.skinBgVideoStartSec = prefs.getInt("skin_bg_vstart", 0).coerceAtLeast(0)
        s.skinBgVideoEndSec = prefs.getInt("skin_bg_vend", 0).coerceAtLeast(0)
        s.skinBgAlpha = prefs.getInt("skin_bg_alpha", 100).coerceIn(0, 100)
        s.skinBgFrost = prefs.getInt("skin_bg_frost", 0).coerceIn(0, 100)
        s.skinKeyAlpha = prefs.getInt("skin_key_alpha", 100).coerceIn(0, 100)
        s.skinKeyFrost = prefs.getInt("skin_key_frost", 0).coerceIn(0, 100)
        val cZoom = prefs.getFloat("skin_bg_crop_zoom", 1f)
        s.skinBgCropZoom = if (cZoom.isFinite()) cZoom.coerceIn(1f, 4f) else 1f
        val cX = prefs.getFloat("skin_bg_crop_x", 0.5f)
        s.skinBgCropX = if (cX.isFinite()) cX.coerceIn(0f, 1f) else 0.5f
        val cY = prefs.getFloat("skin_bg_crop_y", 0.5f)
        s.skinBgCropY = if (cY.isFinite()) cY.coerceIn(0f, 1f) else 0.5f
        s.nightMode = prefs.getBoolean("night", false)
        s.traditional = prefs.getBoolean("traditional", false)
        s.chineseAssoc = prefs.getBoolean("chinese_assoc", false)
        s.miniKeyboard = prefs.getBoolean("mini_keyboard", false)
        s.gameMode = prefs.getBoolean("game_mode", false)
        s.oneHand = prefs.getInt("onehand", 0).coerceIn(0, 2)
        s.raiseDp = prefs.getInt("raise", 0).coerceIn(0, 56)
        // 缩放存坏（如 0/NaN）会让键帽与文字消失到不可见，读入时钳到可用范围
        val storedKeyH = prefs.getFloat("keyh", 1.0f)
        s.keyHeightScale =
            if (storedKeyH.isFinite()) storedKeyH.coerceIn(0.5f, 2f) else 1.0f
        val storedFont = prefs.getFloat("font", 1.0f)
        s.fontScale =
            if (storedFont.isFinite()) storedFont.coerceIn(0.5f, 2f) else 1.0f
        s.sound = prefs.getBoolean("sound", false)
        s.vibrate = prefs.getBoolean("vibrate", true)
        s.incognito = prefs.getBoolean("incognito", false)
        s.rememberLangPerApp = prefs.getBoolean("rememberlang", true)
        s.enSpellMode = prefs.getBoolean("enspell", true)
        s.translateSourceLang = prefs.getString("tr_src", "auto")
            ?.takeIf { it == "auto" || Lang.entries.any { l -> l.code == it } } ?: "auto"
        s.translateTargetLang = prefs.getString("tr_tgt", "")
            ?.takeIf { code -> Lang.entries.any { l -> l.code == code } } ?: ""
        s.translatePair = prefs.getString("tr_pair", "en")
            ?.takeIf { code -> Lang.entries.any { it.code == code && it != Lang.ZH } } ?: "en"
        s.fuzzy = FuzzySettings(
            zhZ = prefs.getBoolean("fz_zhz", false),
            chC = prefs.getBoolean("fz_chc", false),
            shS = prefs.getBoolean("fz_shs", false),
            nL = prefs.getBoolean("fz_nl", false),
            inIng = prefs.getBoolean("fz_ining", false),
            enEng = prefs.getBoolean("fz_eneng", false),
            anAng = prefs.getBoolean("fz_anang", false),
            fH = prefs.getBoolean("fz_fh", false)
        )
        val tb = prefs.getString("toolbar", null)
        if (!tb.isNullOrEmpty()) {
            // 旧版默认工具栏（无键盘选择入口）自动升级到新默认；用户自定义过的不动
            s.toolbarItems = if (tb == "toolbox,phrases,emoji,lang,mode") {
                Settings.DEFAULT_TOOLBAR
            } else {
                // 只留现行工具栏项并去重：存入未知 id 或重复 id 会画出空按钮/重复按钮
                tb.split(",").filter { it in Settings.ALL_TOOLBAR }.distinct()
                    .ifEmpty { Settings.DEFAULT_TOOLBAR }
            }
        }
        return s
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putString("lang", s.lang.code)
            .putString("lastforeign", LangSwitch.sanitizeLastForeign(s.lastForeignLang).code)
            .putString("kbmode", when (s.keyboardMode) {
                KeyboardMode.NINE -> "nine"
                KeyboardMode.SHUANGPIN -> "shuangpin"
                KeyboardMode.STROKE -> "stroke"
                KeyboardMode.WUBI -> "wubi"
                KeyboardMode.HANDWRITING_HALF -> "hw_half"
                KeyboardMode.HANDWRITING_FULL -> "hw_full"
                KeyboardMode.FULL -> "full"
            })
            .putInt("skin", s.skin)
            .putInt("custom_bg", s.customBg)
            .putInt("custom_key_bg", s.customKeyBg)
            .putInt("custom_key_text", s.customKeyText)
            .putInt("custom_accent", s.customAccent)
            .putString("skin_bg_image", s.skinBgImage)
            .putString("skin_bg_video", s.skinBgVideo)
            .putInt("skin_bg_vstart", s.skinBgVideoStartSec)
            .putInt("skin_bg_vend", s.skinBgVideoEndSec)
            .putInt("skin_bg_alpha", s.skinBgAlpha.coerceIn(0, 100))
            .putInt("skin_bg_frost", s.skinBgFrost.coerceIn(0, 100))
            .putInt("skin_key_alpha", s.skinKeyAlpha.coerceIn(0, 100))
            .putInt("skin_key_frost", s.skinKeyFrost.coerceIn(0, 100))
            .putFloat("skin_bg_crop_zoom", s.skinBgCropZoom)
            .putFloat("skin_bg_crop_x", s.skinBgCropX)
            .putFloat("skin_bg_crop_y", s.skinBgCropY)
            .putBoolean("night", s.nightMode)
            .putBoolean("traditional", s.traditional)
            .putBoolean("chinese_assoc", s.chineseAssoc)
            .putBoolean("mini_keyboard", s.miniKeyboard)
            .putBoolean("game_mode", s.gameMode)
            .putInt("onehand", s.oneHand)
            .putInt("raise", s.raiseDp)
            .putFloat("keyh", s.keyHeightScale)
            .putFloat("font", s.fontScale)
            .putBoolean("sound", s.sound)
            .putBoolean("vibrate", s.vibrate)
            .putBoolean("incognito", s.incognito)
            .putBoolean("rememberlang", s.rememberLangPerApp)
            .putBoolean("enspell", s.enSpellMode)
            .putString("tr_src", s.translateSourceLang)
            .putString("tr_tgt", s.translateTargetLang)
            .putString("tr_pair", s.translatePair)
            .putBoolean("fz_zhz", s.fuzzy.zhZ)
            .putBoolean("fz_chc", s.fuzzy.chC)
            .putBoolean("fz_shs", s.fuzzy.shS)
            .putBoolean("fz_nl", s.fuzzy.nL)
            .putBoolean("fz_ining", s.fuzzy.inIng)
            .putBoolean("fz_eneng", s.fuzzy.enEng)
            .putBoolean("fz_anang", s.fuzzy.anAng)
            .putBoolean("fz_fh", s.fuzzy.fH)
            .putString("toolbar", s.toolbarItems.joinToString(","))
            .apply()
    }

    // ---------- 按应用记住语言 ----------
    fun langForApp(pkg: String?): Lang? {
        if (pkg.isNullOrEmpty()) return null
        val code = prefs.getString("applang_$pkg", null) ?: return null
        return Lang.fromCode(code)
    }

    fun rememberLangForApp(pkg: String?, lang: Lang) {
        if (pkg.isNullOrEmpty()) return
        prefs.edit().putString("applang_$pkg", lang.code).apply()
    }

    // ---------- 个人词库 ----------
    // 结构：word -> {pinyin, count, last, pinned, demoted, deleted}
    private data class PersonalWord(
        var pinyin: String, var count: Int, var last: Long,
        var pinned: Boolean = false, var demoted: Boolean = false,
        var deleted: Boolean = false, var userCreated: Boolean = false
    )

    private var personalCache: MutableMap<String, PersonalWord>? = null

    private fun personal(): MutableMap<String, PersonalWord> {
        personalCache?.let { return it }
        val map = HashMap<String, PersonalWord>()
        val raw = prefs.getString("personal", null)
        if (!raw.isNullOrEmpty()) {
            try {
                val obj = JSONObject(raw)
                for (word in obj.keys()) {
                    val o = obj.getJSONObject(word)
                    map[word] = PersonalWord(
                        pinyin = o.optString("py"),
                        count = o.optInt("c"),
                        last = o.optLong("t"),
                        pinned = o.optBoolean("pin"),
                        demoted = o.optBoolean("dem"),
                        deleted = o.optBoolean("del"),
                        userCreated = o.optBoolean("uc")
                    )
                }
            } catch (_: Exception) {
            }
        }
        personalCache = map
        return map
    }

    private fun savePersonal() {
        val obj = JSONObject()
        for ((word, pw) in personal()) {
            obj.put(word, JSONObject().apply {
                put("py", pw.pinyin); put("c", pw.count); put("t", pw.last)
                put("pin", pw.pinned); put("dem", pw.demoted)
                put("del", pw.deleted); put("uc", pw.userCreated)
            })
        }
        prefs.edit().putString("personal", obj.toString()).apply()
    }

    /** 学习：用户选了某个词。无痕/敏感场景由调用方拦截，不要调用。 */
    fun learn(word: String, pinyin: String) {
        if (word.isEmpty()) return
        val map = personal()
        val pw = map.getOrPut(word) { PersonalWord(pinyin, 0, 0) }
        if (pw.pinyin.isEmpty()) pw.pinyin = pinyin
        pw.count += 1
        pw.last = System.currentTimeMillis()
        pw.deleted = false
        // 词频衰减：条目过多时清掉长期不用且次数低的
        if (map.size > 8000) {
            val cutoff = System.currentTimeMillis() - 180L * 24 * 3600 * 1000
            val it = map.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (!e.value.pinned && !e.value.userCreated &&
                    e.value.count <= 1 && e.value.last < cutoff
                ) it.remove()
            }
        }
        savePersonal()
    }

    fun pinWord(word: String, pinyin: String, pin: Boolean) {
        val pw = personal().getOrPut(word) { PersonalWord(pinyin, 0, System.currentTimeMillis()) }
        pw.pinned = pin
        if (pin) pw.demoted = false
        savePersonal()
    }

    fun demoteWord(word: String, pinyin: String) {
        val pw = personal().getOrPut(word) { PersonalWord(pinyin, 0, System.currentTimeMillis()) }
        pw.demoted = true
        pw.pinned = false
        savePersonal()
    }

    fun deleteWord(word: String, pinyin: String) {
        val pw = personal().getOrPut(word) { PersonalWord(pinyin, 0, System.currentTimeMillis()) }
        pw.deleted = true
        pw.pinned = false
        savePersonal()
    }

    fun addUserWord(word: String, pinyin: String) {
        putUserWord(word, pinyin)
        savePersonal()
    }

    /** 不落盘版：批量导入时逐行 put、最后统一写盘，避免每行都全量序列化（O(n²)）。 */
    private fun putUserWord(word: String, pinyin: String) {
        val pw = personal().getOrPut(word) { PersonalWord(pinyin, 0, System.currentTimeMillis()) }
        pw.pinyin = pinyin
        pw.userCreated = true
        pw.deleted = false
        pw.count = max(pw.count, 5)
    }

    fun personalWordList(): List<Triple<String, String, Int>> =
        personal().entries.filter { !it.value.deleted }
            .map { Triple(it.key, it.value.pinyin, it.value.count) }
            .sortedByDescending { it.third }

    override fun adjust(word: String, pinyin: String): Double? {
        val pw = personal()[word] ?: return 0.0
        if (pw.deleted) return null
        var score = 0.0
        if (pw.pinned) score += 30.0
        if (pw.demoted) score -= 12.0
        if (pw.count > 0) {
            // 学习加成带时间衰减：半衰期约 60 天
            val ageDays = (System.currentTimeMillis() - pw.last) / 86400000.0
            val decay = Math.pow(0.5, ageDays / 60.0)
            score += ln(pw.count.toDouble() + 1.0) * 2.2 * decay
        }
        return score
    }

    override fun userWords(pinyin: String): List<Pair<String, Int>> =
        personal().entries
            .filter { it.value.userCreated && !it.value.deleted && it.value.pinyin == pinyin }
            .map { it.key to (it.value.count * 100 + 500) }

    override fun userWordsByInitials(initials: String): List<Pair<String, Int>> =
        personal().entries
            .filter { it.value.userCreated && !it.value.deleted }
            .filter { initialsOfPinyin(it.value.pinyin) == initials }
            .map { it.key to (it.value.count * 100 + 500) }

    private fun initialsOfPinyin(pinyin: String): String {
        // 粗略首字母：取每个音节首字母需要音节表，这里用声母规则近似
        val initials = StringBuilder()
        var i = 0
        while (i < pinyin.length) {
            initials.append(pinyin[i])
            // 跳过韵母
            i++
            if (i < pinyin.length && pinyin[i] == 'h' &&
                (pinyin[i - 1] == 'z' || pinyin[i - 1] == 'c' || pinyin[i - 1] == 's')
            ) i++
            while (i < pinyin.length && pinyin[i] in "aeiouv") i++
            if (i < pinyin.length && pinyin[i] == 'n') {
                i++
                if (i < pinyin.length && pinyin[i] == 'g') i++
            } else if (i < pinyin.length && pinyin[i] == 'r') {
                i++
            }
        }
        return initials.toString()
    }

    // ---------- 常用语 ----------
    fun phrases(): List<Phrase> {
        val raw = prefs.getString("phrases", null) ?: return defaultPhrases()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Phrase(o.optString("a"), o.optString("t"))
            }
        } catch (_: Exception) {
            defaultPhrases()
        }
    }

    fun savePhrases(list: List<Phrase>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("a", it.abbr).put("t", it.text)) }
        prefs.edit().putString("phrases", arr.toString()).apply()
    }

    private fun defaultPhrases(): List<Phrase> = listOf(
        Phrase("dz", "地址："),
        Phrase("dh", "电话："),
        Phrase("yx", "邮箱："),
        Phrase("xiexie", "谢谢！"),
        Phrase("shao deng", "稍等一下，我马上回复。"),
        Phrase("haode", "好的，没问题。")
    )

    // ---------- 剪贴板 ----------
    fun clipboard(): List<ClipItem> {
        val raw = prefs.getString("clipboard", null) ?: return emptyList()
        val now = System.currentTimeMillis()
        val list = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                ClipItem(o.optString("t"), o.optLong("time"), o.optBoolean("pin"))
            }
        } catch (_: Exception) {
            emptyList()
        }
        // 未固定的 7 天过期
        return list.filter { it.pinned || now - it.time < 7L * 24 * 3600 * 1000 }
    }

    fun addClipboard(text: String) {
        val t = text.trim()
        if (t.isEmpty() || t.length > 2000) return
        if (looksSensitive(t)) return
        val list = clipboard().toMutableList()
        list.removeAll { it.text == t && !it.pinned }
        list.add(0, ClipItem(t, System.currentTimeMillis()))
        saveClipboard(list.take(50))
    }

    fun togglePinClip(text: String) {
        val list = clipboard().map {
            if (it.text == text) it.copy(pinned = !it.pinned) else it
        }
        saveClipboard(list)
    }

    fun removeClip(text: String) {
        saveClipboard(clipboard().filter { it.text != text })
    }

    private fun saveClipboard(list: List<ClipItem>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("t", it.text).put("time", it.time).put("pin", it.pinned)
            )
        }
        prefs.edit().putString("clipboard", arr.toString()).apply()
    }

    /** 验证码/纯数字长串等敏感内容不进剪贴板历史。 */
    fun looksSensitive(text: String): Boolean {
        val t = text.trim()
        if (t.matches(Regex("\\d{4,8}"))) return true
        if (t.contains("验证码") && t.any { it.isDigit() }) return true
        if (t.matches(Regex("[0-9 ]{13,25}"))) return true // 疑似卡号
        return false
    }

    // ---------- 表情最近使用 ----------
    fun recentEmoji(): List<String> {
        val raw = prefs.getString("emoji_recent", "") ?: return emptyList()
        if (raw.isEmpty()) return emptyList()
        return try {
            if (raw.startsWith("[")) {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.optString(it) }
                    .filter { it.isNotEmpty() }
            } else {
                // 旧格式（逗号拼接）继续能读，写入端已改 JSON
                raw.split(",").filter { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentEmoji(emoji: String) {
        val list = (listOf(emoji) + recentEmoji().filter { it != emoji }).take(24)
        // 存 JSON 数组：逗号拼接会让含逗号的表情（颜文字）被拆成几截上屏
        prefs.edit().putString("emoji_recent", JSONArray(list).toString()).apply()
    }

    // ---------- 清除 ----------
    fun clearLearning() {
        personalCache = HashMap()
        prefs.edit().remove("personal").apply()
    }

    fun clearClipboard() {
        prefs.edit().remove("clipboard").apply()
    }

    fun clearAll() {
        personalCache = null
        prefs.edit().clear().apply()
    }

    // ---------- 备份导出/导入 ----------
    fun exportBackup(): String {
        val root = JSONObject()
        root.put("app", "shuxie")
        root.put("version", 1)
        root.put("phrases", JSONArray().apply {
            phrases().forEach { put(JSONObject().put("a", it.abbr).put("t", it.text)) }
        })
        root.put("personal", JSONArray().apply {
            personal().forEach { (word, pw) ->
                if (!pw.deleted) put(
                    JSONObject().put("w", word).put("py", pw.pinyin)
                        .put("c", pw.count).put("pin", pw.pinned).put("uc", pw.userCreated)
                )
            }
        })
        root.put("clipboardPinned", JSONArray().apply {
            clipboard().filter { it.pinned }.forEach { put(it.text) }
        })
        val s = loadSettings()
        if (s.hasCustomSkin) {
            root.put("customSkin", JSONObject().apply {
                put("bg", s.customBg); put("keyBg", s.customKeyBg)
                put("keyText", s.customKeyText); put("accent", s.customAccent)
            })
        }
        if (s.hasSkinBackground) {
            // 只备份「用图片/视频做背景 + 视频区间」这一设置；媒体文件本体不进备份，
            // 恢复后文件不在时会回退纯色并给提示（见键盘皮肤背景应用逻辑）
            root.put("skinBackground", JSONObject().apply {
                put("image", s.skinBgImage); put("video", s.skinBgVideo)
                put("vstart", s.skinBgVideoStartSec); put("vend", s.skinBgVideoEndSec)
            })
        }
        return root.toString(2)
    }

    /** 返回导入条目数；格式不对抛异常。 */
    fun importBackup(json: String): Int {
        val root = JSONObject(json)
        var count = 0
        root.optJSONArray("phrases")?.let { arr ->
            val list = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Phrase(o.optString("a"), o.optString("t"))
            }.filter { it.text.isNotEmpty() }
            if (list.isNotEmpty()) {
                savePhrases(list)
                count += list.size
            }
        }
        root.optJSONArray("personal")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val word = o.optString("w")
                if (word.isEmpty()) continue
                val pw = personal().getOrPut(word) {
                    PersonalWord(o.optString("py"), 0, System.currentTimeMillis())
                }
                pw.pinyin = o.optString("py", pw.pinyin)
                pw.count = max(pw.count, o.optInt("c"))
                pw.pinned = pw.pinned || o.optBoolean("pin")
                pw.userCreated = pw.userCreated || o.optBoolean("uc")
                pw.deleted = false
                count++
            }
            savePersonal()
        }
        // 固定剪贴板：导出已写出的 clipboardPinned，导入时真正恢复为固定项
        root.optJSONArray("clipboardPinned")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.optString(i).trim()
                if (t.isEmpty()) continue
                addClipboard(t)
                if (clipboard().any { it.text == t && !it.pinned }) togglePinClip(t)
                count++
            }
        }
        root.optJSONObject("customSkin")?.let { o ->
            val s = loadSettings()
            s.customBg = o.optInt("bg", 0)
            s.customKeyBg = o.optInt("keyBg", 0)
            s.customKeyText = o.optInt("keyText", 0)
            s.customAccent = o.optInt("accent", 0)
            saveSettings(s)
            count++
        }
        root.optJSONObject("skinBackground")?.let { o ->
            val s = loadSettings()
            s.skinBgImage = o.optString("image", "")
            s.skinBgVideo = o.optString("video", "")
            s.skinBgVideoStartSec = o.optInt("vstart", 0).coerceAtLeast(0)
            s.skinBgVideoEndSec = o.optInt("vend", 0).coerceAtLeast(0)
            saveSettings(s)
        }
        return count
    }

    /**
     * 导入搜狗导出的文本词库/短语。支持常见格式：
     * - 每行一个词
     * - 拼音,词 / 拼音 词 / 缩写=短语 / 缩写 短语
     * 返回导入条目数。
     */
    fun importSogouText(text: String, pinyinOf: (String) -> String?): Int {
        var count = 0
        val newPhrases = phrases().toMutableList()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            when {
                line.contains('=') -> {
                    val abbr = line.substringBefore('=').trim()
                    val phrase = line.substringAfter('=').trim()
                    if (abbr.isNotEmpty() && phrase.isNotEmpty()) {
                        newPhrases.removeAll { it.abbr == abbr }
                        newPhrases += Phrase(abbr, phrase)
                        count++
                    }
                }
                line.contains(',') || line.contains('\t') -> {
                    val parts = line.split(',', '\t').map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (parts.size >= 2) {
                        val (a, b) = parts[0] to parts[1]
                        if (a.all { it in 'a'..'z' || it == '\'' }) {
                            putUserWord(b, a.replace("'", ""))
                        } else {
                            val py = pinyinOf(a)
                            if (py != null) putUserWord(a, py)
                        }
                        count++
                    }
                }
                else -> {
                    val parts = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    if (parts.size >= 2 && parts[0].all { it in 'a'..'z' }) {
                        putUserWord(parts[1], parts[0])
                        count++
                    } else if (parts.size == 1) {
                        val py = pinyinOf(parts[0])
                        if (py != null) {
                            putUserWord(parts[0], py)
                            count++
                        }
                    }
                }
            }
            if (count > 20000) break
        }
        savePersonal()
        savePhrases(newPhrases)
        return count
    }
}
