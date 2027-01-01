package com.zilo1002.shuxie.engine

import android.content.Context
import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 手写识别模板库：assets/handwriting.tsv（字 \t 各笔画重采样8点归一化到 0..255）。
 * 识别方法：用户笔画同样归一化+每笔重采样 8 点，与模板逐笔比点距均值，
 * 笔数差按笔加罚分，取最接近的 24 个。模板由公开字形中位线数据生成，
 * 只覆盖词库最常用约 1500 个单字，生僻字不在库内会认不出（点了不假装）。
 */
object HandwritingData {
    class Template(val ch: String, val points: IntArray, val strokeCount: Int)

    @Volatile
    private var templates: List<Template> = emptyList()

    @Volatile
    var loaded: Boolean = false
        private set

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val list = ArrayList<Template>()
                context.assets.open("handwriting.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val tab = line.indexOf('\t')
                        if (tab <= 0) return@forEach
                        val ch = line.substring(0, tab)
                        val strokeStrs = line.substring(tab + 1).split(';')
                        val pts = ArrayList<Int>()
                        var ok = strokeStrs.isNotEmpty()
                        for (ss in strokeStrs) {
                            val pairs = ss.split(' ')
                            if (pairs.size != 8) { ok = false; break }
                            for (pr in pairs) {
                                val xy = pr.split(',')
                                if (xy.size != 2) { ok = false; break }
                                val x = xy[0].toIntOrNull(); val y = xy[1].toIntOrNull()
                                if (x == null || y == null) { ok = false; break }
                                pts.add(x); pts.add(y)
                            }
                            if (!ok) break
                        }
                        if (ok && pts.isNotEmpty()) {
                            list.add(Template(ch, pts.toIntArray(), strokeStrs.size))
                        }
                    }
                }
                templates = list
            } catch (_: Exception) {
                templates = emptyList()
            }
            loaded = true
        }
    }

    fun bindForTest(list: List<Template>) {
        templates = list
        loaded = true
    }

    fun recognize(userStrokesPx: List<List<PointF>>): List<String> =
        recognizePoints(userStrokesPx.map { stroke -> stroke.map { it.x to it.y } })

    /** 纯坐标版（单元测试与上层都走这里）：坐标任意像素单位，内部归一化。 */
    fun recognizePoints(userStrokes: List<List<Pair<Float, Float>>>): List<String> {
        if (userStrokes.isEmpty() || templates.isEmpty()) return emptyList()
        val user = normalize(userStrokes)
        if (user.isEmpty()) return emptyList()
        return templates.map { it.ch to score(user, it) }
            .sortedBy { it.second }
            .take(24)
            .map { it.first }
    }

    private fun score(user: List<IntArray>, t: Template): Double {
        val n = min(user.size, t.strokeCount)
        var sum = 0.0
        var cnt = 0
        for (s in 0 until n) {
            val up = user[s]
            val base = s * 16
            for (k in 0 until 8) {
                val dx = (up[k * 2] - t.points[base + k * 2]).toDouble()
                val dy = (up[k * 2 + 1] - t.points[base + k * 2 + 1]).toDouble()
                sum += sqrt(dx * dx + dy * dy)
                cnt++
            }
        }
        val mean = if (cnt > 0) sum / cnt else 999.0
        return mean + 45.0 * abs(user.size - t.strokeCount)
    }

    /** 与离线生成同一归一化：总包围盒等比缩放到 255 方框居中，每笔弧长重采样 8 点。 */
    private fun normalize(strokes: List<List<Pair<Float, Float>>>): List<IntArray> {
        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        for (s in strokes) for (p in s) {
            if (p.first < minX) minX = p.first; if (p.first > maxX) maxX = p.first
            if (p.second < minY) minY = p.second; if (p.second > maxY) maxY = p.second
        }
        val w = (maxX - minX).toDouble(); val h = (maxY - minY).toDouble()
        val scale = if (maxOf(w, h) > 0) 255.0 / maxOf(w, h) else 1.0
        val ox = (255.0 - w * scale) / 2; val oy = (255.0 - h * scale) / 2
        val out = ArrayList<IntArray>()
        for (s in strokes) {
            if (s.isEmpty()) continue
            val norm = s.map { ((it.first - minX) * scale + ox) to ((it.second - minY) * scale + oy) }
            val rs = resample(norm, 8)
            val arr = IntArray(16)
            rs.forEachIndexed { i, p -> arr[i * 2] = p.first.roundToInt(); arr[i * 2 + 1] = p.second.roundToInt() }
            out.add(arr)
        }
        return out
    }

    private fun resample(pts: List<Pair<Double, Double>>, n: Int): List<Pair<Double, Double>> {
        if (pts.size == 1) return List(n) { pts[0] }
        val dists = DoubleArray(pts.size)
        for (i in 1 until pts.size) {
            dists[i] = dists[i - 1] + hypot(pts[i].first - pts[i - 1].first, pts[i].second - pts[i - 1].second)
        }
        val total = dists[dists.size - 1]
        if (total == 0.0) return List(n) { pts[0] }
        val out = ArrayList<Pair<Double, Double>>(n)
        out.add(pts[0])
        for (k in 1 until n) {
            val d = total * k / (n - 1)
            var idx = 1
            while (idx < dists.size && dists[idx] < d) idx++
            if (idx >= pts.size) { out.add(pts[pts.size - 1]); continue }
            val seg = dists[idx] - dists[idx - 1]
            val t = if (seg > 0) (d - dists[idx - 1]) / seg else 0.0
            out.add(
                (pts[idx - 1].first + (pts[idx].first - pts[idx - 1].first) * t) to
                    (pts[idx - 1].second + (pts[idx].second - pts[idx - 1].second) * t)
            )
        }
        return out
    }
}
