package drugsafe.reader

import kotlin.math.abs
import kotlin.math.hypot

/** Four corners of one line of print: left top, right top, right bottom, left bottom, as the print runs. */
class Quad(val x: FloatArray, val y: FloatArray) {
    val wide get() = hypot(x[1] - x[0], y[1] - y[0])
    val tall get() = hypot(x[3] - x[0], y[3] - y[0])
    val midX get() = (x[0] + x[2]) / 2
    val midY get() = (y[0] + y[2]) / 2
    fun upsideDown() = Quad(floatArrayOf(x[2], x[3], x[0], x[1]), floatArrayOf(y[2], y[3], y[0], y[1]))
    fun scaled(kx: Float, ky: Float) = Quad(FloatArray(4) { x[it] * kx }, FloatArray(4) { y[it] * ky })
}

/** Every connected patch of the finder's "this is print" map becomes one slanted box, grown to hold the whole letters. */
internal fun boxes(map: FloatArray, w: Int, h: Int): List<Quad> {
    val seen = BooleanArray(w * h); val stack = IntArray(w * h); val out = ArrayList<Quad>()
    val left = IntArray(h); val right = IntArray(h)
    for (start in 0 until w * h) {
        if (seen[start] || map[start] < 0.3f) continue
        var top = 0; var n = 0; var sum = 0f; var y0 = h; var y1 = -1
        stack[top++] = start; seen[start] = true
        while (top > 0) {
            val p = stack[--top]; val x = p % w; val y = p / w
            n++; sum += map[p]
            if (y1 < 0) { y0 = y; y1 = y; left[y] = w; right[y] = -1 }
            while (y0 > y) { y0--; left[y0] = w; right[y0] = -1 }
            while (y1 < y) { y1++; left[y1] = w; right[y1] = -1 }
            if (x < left[y]) left[y] = x
            if (x > right[y]) right[y] = x
            if (x > 0 && !seen[p - 1] && map[p - 1] >= 0.3f) { seen[p - 1] = true; stack[top++] = p - 1 }
            if (x < w - 1 && !seen[p + 1] && map[p + 1] >= 0.3f) { seen[p + 1] = true; stack[top++] = p + 1 }
            if (y > 0 && !seen[p - w] && map[p - w] >= 0.3f) { seen[p - w] = true; stack[top++] = p - w }
            if (y < h - 1 && !seen[p + w] && map[p + w] >= 0.3f) { seen[p + w] = true; stack[top++] = p + w }
        }
        if (n < 12 || sum / n < 0.5f) continue
        val edge = ArrayList<FloatArray>()
        for (y in y0..y1) if (right[y] >= 0) for (dy in 0..1) { edge += floatArrayOf(left[y].toFloat(), (y + dy).toFloat()); edge += floatArrayOf(right[y] + 1f, (y + dy).toFloat()) }
        smallestBox(edge)?.let { out += it }
    }
    return out
}

private fun hull(points: MutableList<FloatArray>): List<FloatArray> {
    points.sortWith(compareBy({ it[0] }, { it[1] }))
    fun half(p: List<FloatArray>): List<FloatArray> {
        val o = ArrayList<FloatArray>()
        for (c in p) {
            while (o.size > 1) {
                val a = o[o.size - 2]; val b = o[o.size - 1]
                if ((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]) > 0) break
                o.removeAt(o.size - 1)
            }
            o += c
        }
        o.removeAt(o.size - 1)
        return o
    }
    return half(points) + half(points.reversed())
}

private fun smallestBox(points: MutableList<FloatArray>): Quad? {
    val ring = hull(points)
    var least = Float.MAX_VALUE; var best: FloatArray? = null
    for (i in ring.indices) {
        val a = ring[i]; val b = ring[(i + 1) % ring.size]; val len = hypot(b[0] - a[0], b[1] - a[1])
        if (len == 0f) continue
        val c = (b[0] - a[0]) / len; val s = (b[1] - a[1]) / len
        var u0 = Float.MAX_VALUE; var u1 = -Float.MAX_VALUE; var v0 = Float.MAX_VALUE; var v1 = -Float.MAX_VALUE
        for (p in ring) { val u = p[0] * c + p[1] * s; val v = p[1] * c - p[0] * s; u0 = minOf(u0, u); u1 = maxOf(u1, u); v0 = minOf(v0, v); v1 = maxOf(v1, v) }
        val area = (u1 - u0) * (v1 - v0)
        if (area < least) { least = area; best = floatArrayOf(c, s, u0, u1, v0, v1) }
    }
    val b = best ?: return null
    val (c, s) = b; var u0 = b[2]; var u1 = b[3]; var v0 = b[4]; var v1 = b[5]
    if (minOf(u1 - u0, v1 - v0) < 3f) return null
    val grow = 1.5f * (u1 - u0) * (v1 - v0) / (2 * (u1 - u0 + v1 - v0)) // the finder marks the heart of the letters only
    u0 -= grow; u1 += grow; v0 -= grow; v1 += grow
    val us = floatArrayOf(u0, u1, u1, u0); val vs = floatArrayOf(v0, v0, v1, v1)
    var x = FloatArray(4) { us[it] * c - vs[it] * s }; var y = FloatArray(4) { us[it] * s + vs[it] * c }
    fun turn(k: Int) { val ox = x; val oy = y; x = FloatArray(4) { ox[(it + k) % 4] }; y = FloatArray(4) { oy[(it + k) % 4] } }
    if (hypot(x[1] - x[0], y[1] - y[0]) < hypot(x[2] - x[1], y[2] - y[1])) turn(1) // print runs along the long side
    val dx = x[1] - x[0]; val dy = y[1] - y[0]
    if (if (abs(dx) >= abs(dy)) dx < 0 else dy < 0) turn(2)
    return Quad(x, y)
}
