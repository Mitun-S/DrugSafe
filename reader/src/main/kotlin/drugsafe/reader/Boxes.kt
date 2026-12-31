package drugsafe.reader

import kotlin.math.abs
import kotlin.math.hypot

/** Four corners of one line of print: left top, right top, right bottom, left bottom, as the print runs. */
class Quad(val x: FloatArray, val y: FloatArray) {
    val wide get() = hypot(x[1] - x[0], y[1] - y[0])
    val tall get() = hypot(x[3] - x[0], y[3] - y[0])
    val midX get() = (x[0] + x[2]) / 2
    val midY get() = (y[0] + y[2]) / 2
    /** The line runs up or down the picture, not across it. */
    val steep get() = abs(y[1] - y[0]) > abs(x[1] - x[0])
    fun upsideDown() = Quad(floatArrayOf(x[2], x[3], x[0], x[1]), floatArrayOf(y[2], y[3], y[0], y[1]))
    /** Which way the print runs: 0 to the right, 1 down, 2 to the left, 3 up. */
    val way get() = if (steep) (if (y[1] > y[0]) 1 else 3) else if (x[1] > x[0]) 0 else 2
    /** The same corners, turned so that the print runs to the right. */
    fun upright() = when (way) { 1 -> Quad(y, FloatArray(4) { -x[it] }); 2 -> Quad(FloatArray(4) { -x[it] }, FloatArray(4) { -y[it] }); 3 -> Quad(FloatArray(4) { -y[it] }, x); else -> this }
    /** The line made longer at its end by [n] times its height, and at its start by [m] times. */
    fun longer(n: Float, m: Float = 0f): Quad {
        val k = tall / maxOf(wide, 1f); val dx = (x[1] - x[0]) * k; val dy = (y[1] - y[0]) * k
        return Quad(floatArrayOf(x[0] - m * dx, x[1] + n * dx, x[2] + n * dx, x[3] - m * dx), floatArrayOf(y[0] - m * dy, y[1] + n * dy, y[2] + n * dy, y[3] - m * dy))
    }
    fun holds(px: Float, py: Float): Boolean {
        val ux = (x[1] - x[0]) / wide; val uy = (y[1] - y[0]) / wide; val dx = px - (x[0] + x[3]) / 2; val dy = py - (y[0] + y[3]) / 2
        return dx * ux + dy * uy in 0f..wide && abs(dy * ux - dx * uy) < tall / 2
    }
    fun scaled(kx: Float, ky: Float) = Quad(FloatArray(4) { x[it] * kx }, FloatArray(4) { y[it] * ky })
}

/** Every connected patch of the finder's "this is print" map becomes one slanted box, grown to hold the whole letters. */
internal fun boxes(map: FloatArray, w: Int, h: Int, ink: Float, sure: Float, spread: Float): List<Quad> {
    val seen = BooleanArray(w * h); val stack = IntArray(w * h); val out = ArrayList<Quad>()
    val left = IntArray(h); val right = IntArray(h)
    for (start in 0 until w * h) {
        if (seen[start] || map[start] < ink) continue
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
            if (x > 0 && !seen[p - 1] && map[p - 1] >= ink) { seen[p - 1] = true; stack[top++] = p - 1 }
            if (x < w - 1 && !seen[p + 1] && map[p + 1] >= ink) { seen[p + 1] = true; stack[top++] = p + 1 }
            if (y > 0 && !seen[p - w] && map[p - w] >= ink) { seen[p - w] = true; stack[top++] = p - w }
            if (y < h - 1 && !seen[p + w] && map[p + w] >= ink) { seen[p + w] = true; stack[top++] = p + w }
        }
        if (n < 12 || sum / n < sure) continue
        val edge = ArrayList<FloatArray>()
        for (y in y0..y1) if (right[y] >= 0) for (dy in 0..1) { edge += floatArrayOf(left[y].toFloat(), (y + dy).toFloat()); edge += floatArrayOf(right[y] + 1f, (y + dy).toFloat()) }
        smallestBox(edge, spread)?.let { out += it }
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

private fun smallestBox(points: MutableList<FloatArray>, spread: Float): Quad? {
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
    val grow = spread * (u1 - u0) * (v1 - v0) / (2 * (u1 - u0 + v1 - v0)) // the finder marks the heart of the letters only
    u0 -= grow; u1 += grow; v0 -= grow; v1 += grow
    val us = floatArrayOf(u0, u1, u1, u0); val vs = floatArrayOf(v0, v0, v1, v1)
    var x = FloatArray(4) { us[it] * c - vs[it] * s }; var y = FloatArray(4) { us[it] * s + vs[it] * c }
    fun turn(k: Int) { val ox = x; val oy = y; x = FloatArray(4) { ox[(it + k) % 4] }; y = FloatArray(4) { oy[(it + k) % 4] } }
    if (hypot(x[1] - x[0], y[1] - y[0]) < hypot(x[2] - x[1], y[2] - y[1])) turn(1) // print runs along the long side
    val dx = x[1] - x[0]; val dy = y[1] - y[0]
    if (if (abs(dx) >= abs(dy)) dx < 0 else dy < 0) turn(2)
    return Quad(x, y)
}

/** On shiny foil the finder tears one line into pieces. Pieces on one straight line, equally tall and close together, become one line again. */
internal fun joined(found: List<Quad>, gap: Float): List<Quad> {
    if (found.size > 150) return found // noise, not print
    val all = found.toMutableList()
    fun mid(q: Quad, a: Int, b: Int) = floatArrayOf((q.x[a] + q.x[b]) / 2, (q.y[a] + q.y[b]) / 2)
    fun one(a: Quad, b: Quad): Quad? { // b continues a
        if (a.steep != b.steep || a.tall > b.tall * 1.5f || b.tall > a.tall * 1.5f) return null
        val from = mid(a, 0, 3); val end = mid(a, 1, 2); val start = mid(b, 0, 3); val to = mid(b, 1, 2); val tall = maxOf(a.tall, b.tall)
        val len = hypot(to[0] - from[0], to[1] - from[1]); if (len < maxOf(a.wide, b.wide)) return null
        val c = (to[0] - from[0]) / len; val s = (to[1] - from[1]) / len
        fun off(p: FloatArray) = abs((p[1] - from[1]) * c - (p[0] - from[0]) * s)
        val between = (start[0] - end[0]) * c + (start[1] - end[1]) * s
        if (between > gap * tall || between < -tall * .8f || off(end) > tall * .3f || off(start) > tall * .3f) return null
        val h = tall / 2
        return Quad(floatArrayOf(from[0] + s * h, to[0] + s * h, to[0] - s * h, from[0] - s * h), floatArrayOf(from[1] - c * h, to[1] - c * h, to[1] + c * h, from[1] + c * h))
    }
    var again = true
    while (again) {
        again = false
        search@ for (i in all.indices) for (j in all.indices) if (i != j) {
            val q = one(all[i], all[j]) ?: continue
            if (q.wide > q.tall * 20) continue // the reader's longest line
            all[minOf(i, j)] = q; all.removeAt(maxOf(i, j)); again = true; break@search
        }
    }
    return all
}
