package com.zilo1002.shuxie.ime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import java.io.File
import java.io.FileOutputStream

/**
 * 键盘皮肤背景媒体的本地存储（纯本地、应用私有目录 skin_bg/）：
 * 图片/视频二选一，换新删旧不留孤儿；视频只保存「播放区间（秒）」，
 * 播放时在区间内循环，不转码生成新文件。
 */
object SkinBgStore {
    const val DIR_NAME = "skin_bg"
    const val MAX_IMAGE_BYTES: Long = 20L * 1024 * 1024
    const val MAX_VIDEO_BYTES: Long = 100L * 1024 * 1024
    const val MAX_SEGMENT_SEC = 30

    fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun safeFile(context: Context, name: String): File? =
        if (name.isBlank()) null else File(dir(context), File(name).name)

    fun imageFile(context: Context, name: String): File? =
        safeFile(context, name)?.takeIf { it.isFile }

    fun videoFile(context: Context, name: String): File? =
        safeFile(context, name)?.takeIf { it.isFile }

    fun existingImage(context: Context): File? =
        dir(context).listFiles()?.firstOrNull { it.name.startsWith("bg_image.") && it.isFile }

    fun existingVideo(context: Context): File? =
        dir(context).listFiles()?.firstOrNull { it.name.startsWith("bg_video.") && it.isFile }

    fun pendingVideo(context: Context): File? =
        dir(context).listFiles()?.firstOrNull { it.name.startsWith("pending_video.") && it.isFile }

    private fun deleteByPrefix(context: Context, prefix: String) {
        dir(context).listFiles()?.forEach { if (it.name.startsWith(prefix)) it.delete() }
    }

    fun clearAll(context: Context) {
        dir(context).listFiles()?.forEach { if (it.isFile) it.delete() }
    }

    fun clearPending(context: Context) = deleteByPrefix(context, "pending_video.")

    private fun extensionFor(context: Context, uri: Uri, fallback: String): String {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val byMime = when (mime) {
            "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/webp" -> "webp"
            "image/gif" -> "gif"; "image/bmp" -> "bmp"
            "video/mp4" -> "mp4"; "video/3gpp" -> "3gp"; "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"; "video/quicktime" -> "mov"
            else -> ""
        }
        if (byMime.isNotEmpty()) return byMime
        val seg = uri.lastPathSegment.orEmpty()
        val ext = seg.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        return if (ext.isNotEmpty() && ext.length in 2..5) ext else fallback
    }

    private fun copyUri(context: Context, uri: Uri, dest: File, maxBytes: Long): Long {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("读不到这个文件，可能已被移动或删除")
        var total = 0L
        input.use { ins ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IllegalArgumentException(
                            "文件太大（超过 ${maxBytes / 1024 / 1024}MB），换个小一点的试试"
                        )
                    }
                    out.write(buf, 0, n)
                }
            }
        }
        return total
    }

    /** 拷入图片并设为背景（与视频互斥）：先验图再换名，旧的媒体一并清掉。 */
    fun saveImage(context: Context, uri: Uri): File {
        val ext = extensionFor(context, uri, "jpg")
        val tmp = File(dir(context), "bg_image_tmp.$ext")
        tmp.delete()
        try {
            copyUri(context, uri, tmp, MAX_IMAGE_BYTES)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            tmp.delete()
            throw IllegalArgumentException("这不是一张可用的图片，换一张试试")
        }
        deleteByPrefix(context, "bg_image.")
        deleteByPrefix(context, "bg_video.")
        deleteByPrefix(context, "pending_video.")
        val dest = File(dir(context), "bg_image.$ext")
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        return dest
    }

    fun probeDurationSec(file: File): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            ((ms + 999) / 1000).toInt()
        } catch (_: Exception) {
            0
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    /**
     * 截取区间的纯逻辑（可单元测试）：起止钳进视频时长内，至少 1 秒，
     * 最长 MAX_SEGMENT_SEC 秒；越界/过长直接拒绝，不静默改。
     */
    fun normalizeRange(durationSec: Int, startSec: Int, endSec: Int): Pair<Int, Int> {
        require(durationSec > 0) { "读不到视频时长，这个视频不能做背景" }
        val start = startSec.coerceIn(0, durationSec - 1)
        val end = endSec.coerceIn(start + 1, durationSec)
        require(end - start <= MAX_SEGMENT_SEC) {
            "截取片段最长 ${MAX_SEGMENT_SEC} 秒，请缩短起止范围"
        }
        return start to end
    }

    /** 把选中的视频先拷成待截取文件，返回文件与时长（秒，向上取整）。 */
    fun savePendingVideo(context: Context, uri: Uri): Pair<File, Int> {
        val ext = extensionFor(context, uri, "mp4")
        clearPending(context)
        val dest = File(dir(context), "pending_video.$ext")
        try {
            copyUri(context, uri, dest, MAX_VIDEO_BYTES)
        } catch (e: Exception) {
            dest.delete()
            throw e
        }
        val duration = probeDurationSec(dest)
        if (duration <= 0) {
            dest.delete()
            throw IllegalArgumentException("无法读取这个视频的时长，可能已损坏或格式不支持")
        }
        return dest to duration
    }

    /** 确认截取：待截取文件改名为正式视频背景，旧图片/旧视频一并清掉。 */
    fun commitPendingVideo(context: Context, startSec: Int, endSec: Int): Pair<File, Pair<Int, Int>> {
        val pending = pendingVideo(context)
            ?: throw IllegalArgumentException("待截取的视频不在了，重新选一次")
        val duration = probeDurationSec(pending)
        val range = normalizeRange(duration, startSec, endSec)
        val ext = pending.name.substringAfterLast('.', "mp4")
        deleteByPrefix(context, "bg_image.")
        deleteByPrefix(context, "bg_video.")
        val dest = File(dir(context), "bg_video.$ext")
        if (!pending.renameTo(dest)) {
            pending.copyTo(dest, overwrite = true)
            pending.delete()
        }
        return dest to range
    }


    /**
     * 背景媒体层的目标尺寸（纯逻辑，可单元测试）：背景只能取「键盘内容测到的尺寸」，
     * 规格为 EXACTLY 时取规格尺寸（窗口被系统定死时跟系统走），AT_MOST 时取
     * 内容尺寸与规格上限的较小者，UNSPECIFIED 时取内容尺寸。
     * 这是背景溢出的根因修复点：旧实现背景视图用 MATCH_PARENT 挂在 FrameLayout 里，
     * 父容器按 wrap-content 测量时，MATCH_PARENT 子视图会按屏幕上限来测，
     * 图片位图固有高度（采样后最长边 1440）把 IME 窗口撑到满屏高，
     * 键盘内容顶在窗口顶部，背景在键盘下方露满宿主界面。现背景尺寸只由内容决定。
     */
    fun bgMeasuredSize(contentSize: Int, specSize: Int, exact: Boolean, atMost: Boolean): Int =
        when {
            exact -> specSize
            atMost -> minOf(contentSize, specSize)
            else -> contentSize
        }

    /** 按屏幕上限采样解码，避免大图把键盘界面撑爆内存。 */
    fun decodeSampled(file: File, maxDim: Int = 1440): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (w / 2 >= 1 && h / 2 >= 1 && maxOf(w, h) / 2 > maxDim) {
            w /= 2; h /= 2; sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try {
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }
}


/**
 * 皮肤背景根布局：先量键盘本体（contentView，按内容包高），
 * 背景子视图（图片 ImageView / 视频 LoopSegmentView）一律按本体测到的尺寸
 * EXACTLY 量、贴左上角布局，并开 clipChildren 裁到本根布局bounds 内。
 * 根布局自身按内容包高返回给 IME 窗口，窗口高度不随背景媒体尺寸膨胀，
 * 背景不超出键盘底边、不盖键盘外的宿主界面；键盘调高（本体 padding 变化）
 * 触发重新测量后背景同步到新高度。背景子视图的 LayoutParams 写 MATCH_PARENT
 * 只是占位（旧实现的写法），实际尺寸由 [onMeasure] 强制为本体尺寸，不再按它量。
 */
class SkinBackgroundFrame(context: Context) : FrameLayout(context) {

    /** 键盘本体（决定根布局尺寸的那个子视图）。 */
    var contentView: View? = null

    init {
        clipChildren = true
        clipToPadding = false
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val content = contentView
        if (content == null) {
            super.onMeasure(widthSpec, heightSpec)
            return
        }
        // 先量本体：本体的 LayoutParams 是 MATCH_PARENT，measureChild 在
        // AT_MOST 规格下按其内容期望尺寸测量（LinearLayout 包住列高），正常包高。
        measureChild(content, widthSpec, heightSpec)
        val padW = paddingLeft + paddingRight
        val padH = paddingTop + paddingBottom
        fun resolve(contentSize: Int, spec: Int): Int {
            val mode = MeasureSpec.getMode(spec)
            return SkinBgStore.bgMeasuredSize(
                contentSize, MeasureSpec.getSize(spec),
                mode == MeasureSpec.EXACTLY, mode == MeasureSpec.AT_MOST
            )
        }
        val w = resolve(content.measuredWidth + padW, widthSpec)
        val h = resolve(content.measuredHeight + padH, heightSpec)
        setMeasuredDimension(w, h)
        // 背景子视图：无条件量成本体尺寸（与可见性无关，GONE 的量了也不画）
        val bw = maxOf(0, w - padW)
        val bh = maxOf(0, h - padH)
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !== content) {
                child.measure(
                    MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(bh, MeasureSpec.EXACTLY)
                )
            }
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val left0 = paddingLeft
        val top0 = paddingTop
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.layout(left0, top0, left0 + child.measuredWidth, top0 + child.measuredHeight)
        }
    }
}

/**
 * 循环片段播放视图：MediaPlayer 直出 TextureView 硬件表面（不逐帧软件绘制），
 * 静音、只循环 [startMs, endMs) 这一段；键盘隐藏时 pause、重新显示时 play 续播。
 * 解码失败走 [onError] 回调，由上层回退纯色并提示，不静默假装生效。
 */
class LoopSegmentView(context: Context) : TextureView(context) {

    var onError: (() -> Unit)? = null

    private var player: MediaPlayer? = null
    private var mpSurface: Surface? = null
    private var sourceFile: File? = null
    private var startMs: Int = 0
    private var endMs: Int = 0
    private var prepared: Boolean = false
    private var playWanted: Boolean = false
    private var surfaceReady: Boolean = false

    private val handler = Handler(Looper.getMainLooper())
    private val loopCheck = object : Runnable {
        override fun run() {
            val p = player
            if (p != null && playWanted) {
                try {
                    if (p.isPlaying && endMs > startMs && p.currentPosition >= endMs) {
                        p.seekTo(startMs)
                    }
                } catch (_: Exception) {
                }
            }
            if (playWanted) handler.postDelayed(this, 200)
        }
    }

    init {
        surfaceTextureListener = object : SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
                texture: SurfaceTexture, width: Int, height: Int
            ) {
                surfaceReady = true
                bindSurface(texture)
                maybePrepare()
            }

            override fun onSurfaceTextureSizeChanged(
                texture: SurfaceTexture, width: Int, height: Int
            ) {
            }

            override fun onSurfaceTextureDestroyed(
                texture: SurfaceTexture
            ): Boolean {
                surfaceReady = false
                prepared = false
                try { player?.setSurface(null) } catch (_: Exception) {}
                return true
            }

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            }
        }
    }

    fun setSource(file: File?, startMs: Int, endMs: Int) {
        if (sourceFile == file && this.startMs == startMs && this.endMs == endMs) return
        sourceFile = file
        this.startMs = startMs.coerceAtLeast(0)
        this.endMs = endMs.coerceAtLeast(this.startMs)
        releasePlayer()
        maybePrepare()
    }

    fun play() {
        playWanted = true
        val p = player
        if (p != null && prepared) {
            try {
                if (endMs > startMs && p.currentPosition >= endMs) p.seekTo(startMs)
                p.start()
                scheduleLoop()
            } catch (_: Exception) {
                onError?.invoke()
            }
        } else {
            maybePrepare()
        }
    }

    fun pause() {
        playWanted = false
        handler.removeCallbacks(loopCheck)
        try { player?.pause() } catch (_: Exception) {}
    }

    fun release() {
        pause()
        releasePlayer()
        sourceFile = null
    }

    private fun scheduleLoop() {
        handler.removeCallbacks(loopCheck)
        handler.postDelayed(loopCheck, 200)
    }

    private fun bindSurface(texture: SurfaceTexture) {
        try {
            mpSurface?.release()
            mpSurface = Surface(texture)
            player?.setSurface(mpSurface)
        } catch (_: Exception) {
        }
    }

    private fun maybePrepare() {
        val file = sourceFile ?: return
        if (!surfaceReady || player != null) return
        val p = MediaPlayer()
        player = p
        try {
            p.setDataSource(file.absolutePath)
            mpSurface?.let { p.setSurface(it) }
            p.setVolume(0f, 0f)
            p.setOnPreparedListener { mp ->
                prepared = true
                try {
                    mp.seekTo(startMs)
                    if (playWanted) {
                        mp.start()
                        scheduleLoop()
                    }
                } catch (_: Exception) {
                    onError?.invoke()
                }
            }
            p.setOnCompletionListener { mp ->
                try {
                    mp.seekTo(startMs)
                    if (playWanted) mp.start()
                } catch (_: Exception) {
                }
            }
            p.setOnErrorListener { _, _, _ ->
                prepared = false
                onError?.invoke()
                true
            }
            p.prepareAsync()
        } catch (_: Exception) {
            prepared = false
            releasePlayer()
            onError?.invoke()
        }
    }

    private fun releasePlayer() {
        handler.removeCallbacks(loopCheck)
        prepared = false
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
    }
}
