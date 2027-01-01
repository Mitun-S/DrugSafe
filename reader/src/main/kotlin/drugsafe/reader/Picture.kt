package drugsafe.reader

/** A picture in memory. Pixels are 0xAARRGGBB, row by row. It is never written anywhere. */
class Picture(val width: Int, val height: Int, val pixels: IntArray) {
    init { require(width > 0 && height > 0 && pixels.size >= width * height) }

    fun crop(x: Int, y: Int, w: Int, h: Int): Picture {
        val x0 = x.coerceIn(0, width - 1); val y0 = y.coerceIn(0, height - 1)
        val cw = w.coerceIn(1, width - x0); val ch = h.coerceIn(1, height - y0)
        val out = IntArray(cw * ch)
        for (r in 0 until ch) pixels.copyInto(out, r * cw, (y0 + r) * width + x0, (y0 + r) * width + x0 + cw)
        return Picture(cw, ch, out)
    }

    /** Smooth pixel at a place between pixels: writes blue, green, red into [out]. */
    fun sample(px: Float, py: Float, out: FloatArray) {
        val x = px.coerceIn(0f, width - 1f); val y = py.coerceIn(0f, height - 1f)
        val x0 = x.toInt(); val y0 = y.toInt(); val x1 = minOf(x0 + 1, width - 1); val y1 = minOf(y0 + 1, height - 1)
        val fx = x - x0; val fy = y - y0
        val a = pixels[y0 * width + x0]; val b = pixels[y0 * width + x1]; val c = pixels[y1 * width + x0]; val d = pixels[y1 * width + x1]
        val wa = (1 - fx) * (1 - fy); val wb = fx * (1 - fy); val wc = (1 - fx) * fy; val wd = fx * fy
        for (i in 0..2) { val s = i * 8; out[i] = (a shr s and 255) * wa + (b shr s and 255) * wb + (c shr s and 255) * wc + (d shr s and 255) * wd }
    }
}

/** A part of a picture, as shares of it. */
class Area(val left: Float, val top: Float, val wide: Float, val tall: Float) {
    /** [a] is a part of this part. Gives its place in the whole. */
    fun inside(a: Area) = Area(left + a.left * wide, top + a.top * tall, a.wide * wide, a.tall * tall)
    fun cut(p: Picture) = p.crop((left * p.width).toInt(), (top * p.height).toInt(), (wide * p.width).toInt(), (tall * p.height).toInt())
    companion object {
        val ALL = Area(0f, 0f, 1f, 1f)
        private const val ROOM = 6f // line heights on every side, because the hand moves between two pictures
        /** Where these lines stand in a picture of this size. Null when that is nearly all of it: then nothing is gained. */
        fun around(lines: List<Quad>, w: Int, h: Int): Area? {
            if (lines.isEmpty() || w <= 0 || h <= 0) return null
            val room = lines.maxOf { it.tall } * ROOM
            fun side(from: Float, to: Float, all: Int): Pair<Float, Float> { val more = maxOf(0f, all * .4f - (to - from + 2 * room)) / 2; val a = ((from - room - more) / all).coerceIn(0f, 1f); return a to ((to + room + more) / all).coerceIn(0f, 1f) - a }
            val (x, a) = side(lines.minOf { it.x.min() }, lines.maxOf { it.x.max() }, w); val (y, b) = side(lines.minOf { it.y.min() }, lines.maxOf { it.y.max() }, h)
            return if (a * b > .6f || a <= 0f || b <= 0f) null else Area(x, y, a, b)
        }
    }
}

/** What is wrong with a picture, before any reading. */
class Sight(val dark: Boolean, val glare: Boolean, val blur: Boolean) { val clear get() = !dark && !blur }

fun look(p: Picture): Sight {
    val step = maxOf(1, p.width / 360)
    fun grey(x: Int, y: Int): Int { val c = p.pixels[y * p.width + x]; return ((c shr 16 and 255) * 3 + (c shr 8 and 255) * 6 + (c and 255)) / 10 }
    var n = 0; var light = 0L; var hot = 0; var sum = 0.0; var squares = 0.0
    var y = step
    while (y < p.height - step) {
        var x = step
        while (x < p.width - step) {
            val c = grey(x, y); val edge = (4 * c - grey(x - step, y) - grey(x + step, y) - grey(x, y - step) - grey(x, y + step)).toDouble()
            n++; light += c; if (c > 250) hot++; sum += edge; squares += edge * edge
            x += step
        }
        y += step
    }
    if (n == 0) return Sight(dark = true, glare = false, blur = true)
    val sharp = squares / n - (sum / n) * (sum / n)
    return Sight(dark = light / n < 35, glare = hot > n * 0.3, blur = sharp < 25)
}
