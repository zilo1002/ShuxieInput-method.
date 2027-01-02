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

    fun pendingImage(context: Context): File? =
        dir(context).listFiles()?.firstOrNull { it.name.startsWith("pending_image.") && it.isFile }

    fun clearPendingImage(context: Context) = deleteByPrefix(context, "pending_image.")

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

    /**
     * 图片先拷成待裁剪文件（不替换现有背景）：用户在应用页拖动/缩放定取景、
     * 点保存后才换正式背景；验图失败直接删临时文件报错。
     */
    fun savePendingImage(context: Context, uri: Uri): File {
        val ext = extensionFor(context, uri, "jpg")
        deleteByPrefix(context, "pending_image.")
        val dest = File(dir(context), "pending_image.$ext")
        try {
            copyUri(context, uri, dest, MAX_IMAGE_BYTES)
        } catch (e: Exception) {
            dest.delete()
            throw e
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(dest.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            dest.delete()
            throw IllegalArgumentException("这不是一张可用的图片，换一张试试")
        }
        return dest
    }

    /** 确认裁剪后保存图片：待裁剪文件改名为正式图片背景，旧图片/旧视频一并清掉。 */
    fun commitPendingImage(context: Context): File {
        val pending = pendingImage(context)
            ?: throw IllegalArgumentException("待裁剪的图片不在了，重新选一次")
        val ext = pending.name.substringAfterLast('.', "jpg")
        deleteByPrefix(context, "bg_image.")
        deleteByPrefix(context, "bg_video.")
        deleteByPrefix(context, "pending_video.")
        val dest = File(dir(context), "bg_image.$ext")
        if (!pending.renameTo(dest)) {
            pending.copyTo(dest, overwrite = true)
            pending.delete()
        }
        return dest
    }

    /** 读媒体固有尺寸（图片读位图边界，视频读元数据），读不到返回 0x0。 */
    fun probeSize(file: File, isVideo: Boolean): Pair<Int, Int> {
        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            return try {
                retriever.setDataSource(file.absolutePath)
                val w = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                )?.toIntOrNull() ?: 0
                val h = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                )?.toIntOrNull() ?: 0
                w to h
            } catch (_: Exception) {
                0 to 0
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        return bounds.outWidth to bounds.outHeight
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

    // 空间裁剪（归一化中心 + 相对铺满的缩放，与截段秒数无关）；默认铺满不裁。
    private var cropZoom: Float = 1f
    private var cropCenterX: Float = 0.5f
    private var cropCenterY: Float = 0.5f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCropTransform()
    }

    /** 设定空间裁剪并立即应用（尺寸未量时 onSizeChanged 会再应用一次）。 */
    fun setCropTransform(zoom: Float, centerX: Float, centerY: Float) {
        cropZoom = if (zoom.isFinite()) zoom.coerceIn(1f, 4f) else 1f
        cropCenterX = if (centerX.isFinite()) centerX.coerceIn(0f, 1f) else 0.5f
        cropCenterY = if (centerY.isFinite()) centerY.coerceIn(0f, 1f) else 0.5f
        applyCropTransform()
    }

    /**
     * 以视图中心为支点缩放（支点默认即中心），再平移使归一化中心点回到视图中心。
     * 父容器开 clipChildren，放大溢出部分被裁掉——与图片 Matrix 裁剪同一取景。
     */
    fun applyCropTransform() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        scaleX = cropZoom
        scaleY = cropZoom
        translationX = -(cropCenterX - 0.5f) * w * cropZoom
        translationY = -(cropCenterY - 0.5f) * h * cropZoom
    }

    fun resetCropTransform() = setCropTransform(1f, 0.5f, 0.5f)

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

/**
 * 背景空间裁剪（图片与视频共用口径，纯逻辑可单元测试）：
 * [Transform.zoom] 为相对「铺满」基准的放大倍数（1 = 铺满不裁、>1 = 放大取局部），
 * [Transform.centerX]/[centerY] 为可见窗中心在媒体中的归一化位置（0..1）。
 * 与视频截段（起止秒）是两回事：秒数定时间，这里定空间。
 * 实际映射由调用方完成：图片按 [window] 的 scale/left/top 设 Matrix；
 * 视频 TextureView 按 zoom + 中心偏移设 scale/translation（中心同为归一化位置）。
 * 中心始终被钳在窗体不出媒体的范围内，默认（1, 0.5, 0.5）即旧「铺满」观感，
 * 不会把用户没选的区域裁到看不见。
 */
object BgCrop {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    data class Transform(
        val zoom: Float = 1f,
        val centerX: Float = 0.5f,
        val centerY: Float = 0.5f
    )

    /** 可见窗（媒体像素坐标）：scale 为媒体像素到视图像素的倍率。 */
    data class Window(
        val left: Float, val top: Float,
        val width: Float, val height: Float,
        val scale: Float
    ) {
        val centerX: Float get() = if (width > 0f) (left + width / 2f) else 0f
        val centerY: Float get() = if (height > 0f) (top + height / 2f) else 0f
    }

    private fun finiteOr(v: Float, fallback: Float): Float =
        if (v.isFinite()) v else fallback

    /** 统一钳制：倍数 1..4、中心 0..1，并钳进「窗不出媒体」的范围。 */
    fun normalize(
        t: Transform, mediaW: Int, mediaH: Int, viewW: Float, viewH: Float
    ): Transform {
        val zoom = finiteOr(t.zoom, 1f).coerceIn(MIN_ZOOM, MAX_ZOOM)
        var cx = finiteOr(t.centerX, 0.5f).coerceIn(0f, 1f)
        var cy = finiteOr(t.centerY, 0.5f).coerceIn(0f, 1f)
        if (mediaW <= 0 || mediaH <= 0 || viewW <= 0f || viewH <= 0f ||
            !viewW.isFinite() || !viewH.isFinite()
        ) {
            return Transform(zoom, cx, cy)
        }
        val w = window(Transform(zoom, cx, cy), mediaW, mediaH, viewW, viewH)
        val loX = w.width / 2f; val hiX = mediaW - w.width / 2f
        val loY = w.height / 2f; val hiY = mediaH - w.height / 2f
        val px = if (hiX >= loX) (cx * mediaW).coerceIn(loX, hiX) else mediaW / 2f
        val py = if (hiY >= loY) (cy * mediaH).coerceIn(loY, hiY) else mediaH / 2f
        return Transform(zoom, px / mediaW, py / mediaH)
    }

    /** 铺满（cover）基准下可见窗：scale 取能盖住视图的较大倍率再乘 zoom。 */
    fun window(
        t: Transform, mediaW: Int, mediaH: Int, viewW: Float, viewH: Float
    ): Window {
        val zoom = finiteOr(t.zoom, 1f).coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (mediaW <= 0 || mediaH <= 0 || viewW <= 0f || viewH <= 0f ||
            !viewW.isFinite() || !viewH.isFinite()
        ) {
            return Window(0f, 0f, mediaW.toFloat(), mediaH.toFloat(), 1f)
        }
        val cover = maxOf(viewW / mediaW, viewH / mediaH)
        val scale = cover * zoom
        val winW = viewW / scale
        val winH = viewH / scale
        val cx = (finiteOr(t.centerX, 0.5f).coerceIn(0f, 1f) * mediaW)
            .coerceIn(winW / 2f, maxOf(winW / 2f, mediaW - winW / 2f))
        val cy = (finiteOr(t.centerY, 0.5f).coerceIn(0f, 1f) * mediaH)
            .coerceIn(winH / 2f, maxOf(winH / 2f, mediaH - winH / 2f))
        return Window(cx - winW / 2f, cy - winH / 2f, winW, winH, scale)
    }

    /**
     * 拖动平移（视图像素）：抓着画面拖——手指右移画面右移，中心随之左移。
     * thumb 尺寸/媒体尺寸未知时只按归一化钳制返回，调用方传真实尺寸保窗不出界。
     */
    fun panBy(
        t: Transform, mediaW: Int, mediaH: Int, viewW: Float, viewH: Float,
        dxViewPx: Float, dyViewPx: Float
    ): Transform {
        if (mediaW <= 0 || mediaH <= 0 || viewW <= 0f || viewH <= 0f) return normalize(t, mediaW, mediaH, viewW, viewH)
        val w = window(t, mediaW, mediaH, viewW, viewH)
        val scale = if (w.scale > 0f) w.scale else 1f
        val nx = t.centerX - dxViewPx / scale / mediaW
        val ny = t.centerY - dyViewPx / scale / mediaH
        val safeDx = if (nx.isFinite()) nx else t.centerX
        val safeDy = if (ny.isFinite()) ny else t.centerY
        return normalize(Transform(t.zoom, safeDx, safeDy), mediaW, mediaH, viewW, viewH)
    }

    fun fromSettings(zoom: Float, x: Float, y: Float): Transform = Transform(
        zoom = if (zoom.isFinite()) zoom.coerceIn(MIN_ZOOM, MAX_ZOOM) else 1f,
        centerX = if (x.isFinite()) x.coerceIn(0f, 1f) else 0.5f,
        centerY = if (y.isFinite()) y.coerceIn(0f, 1f) else 0.5f
    )
}

/**
 * 背景生效解析单一口径（纯逻辑，可单元测试）：App 预览与真键盘共用。
 *
 * 旧问题（0.1.3.4 真机）：预览只看设置名就把背景画上、真键盘却按
 * 「夜间不显示 + 文件存在 + 解码完成」二次判断，两边口径不一致；
 * 图片还是异步解码，先建好的栏底色按纯色建成不透明、解码回来没人改透明，
 * 表现为「预览里有背景、真键盘没有，要开工具箱绕一圈重建才出来」。
 * 现统一为：本对象只吃纯数值（夜间、设置名、文件可用性、透明度、毛玻璃、
 * 裁剪、起止秒），产出 [Effective]；调用方按 Effective 挂媒体层，
 * 栏底色透明与否只看 [Effective.barTransparent]（配置即透明，不等解码完成）。
 *
 * 取舍顺序：夜间开 -> 无背景；图片配置且文件可用 -> 图片；
 * 图片不可用但视频可用 -> 视频（旧预览会这样回退、旧真键盘不会，现统一回退）；
 * 都不可用 -> 无背景（回退纯色底，调用方按需提示一次）。
 * 视频起止秒统一修正：end<=start 时取 start+1 秒，保证预览/真键盘同一段。
 * 视频与图片的差异只在媒体层（硬件表面循环播放 vs 位图矩阵），
 * 透明度/毛玻璃/裁剪/栏透明口径三者共用同一份 Effective。
 */
object SkinBgResolve {

    enum class Kind { NONE, IMAGE, VIDEO }

    data class Effective(
        val kind: Kind,
        val startMs: Int = 0,
        val endMs: Int = 0,
        val bgAlphaPct: Int = 100,
        val bgFrostPct: Int = 0,
        /** 毛玻璃乳白罩 alpha（0..255，与旧两处公式一致：浓度换算后取 60%）。 */
        val frostOverlayAlpha: Int = 0,
        val crop: BgCrop.Transform = BgCrop.Transform(),
        /** 配置了可用背景时栏底色放透明透出背景层（不等图片解码完成）。 */
        val barTransparent: Boolean = false
    )

    fun resolve(
        nightMode: Boolean,
        imageName: String,
        videoName: String,
        imageAvailable: Boolean,
        videoAvailable: Boolean,
        videoStartSec: Int,
        videoEndSec: Int,
        bgAlphaPct: Int,
        bgFrostPct: Int,
        cropZoom: Float,
        cropX: Float,
        cropY: Float
    ): Effective {
        val alpha = bgAlphaPct.coerceIn(0, 100)
        val frost = bgFrostPct.coerceIn(0, 100)
        val crop = BgCrop.fromSettings(cropZoom, cropX, cropY)
        val overlay = (SkinEffects.bgFrostOverlayAlpha(frost) * 60 / 100).coerceIn(0, 255)
        if (nightMode) return Effective(Kind.NONE, bgAlphaPct = alpha, bgFrostPct = frost, crop = crop)
        val startMs = videoStartSec.coerceAtLeast(0) * 1000
        var endMs = videoEndSec.coerceAtLeast(0) * 1000
        if (endMs <= startMs) endMs = startMs + 1000
        val kind = when {
            imageName.isNotEmpty() && imageAvailable -> Kind.IMAGE
            videoName.isNotEmpty() && videoAvailable -> Kind.VIDEO
            else -> Kind.NONE
        }
        return Effective(
            kind = kind,
            startMs = if (kind == Kind.VIDEO) startMs else 0,
            endMs = if (kind == Kind.VIDEO) endMs else 0,
            bgAlphaPct = alpha,
            bgFrostPct = frost,
            frostOverlayAlpha = if (kind == Kind.NONE) 0 else overlay,
            crop = crop,
            barTransparent = kind != Kind.NONE
        )
    }
}
