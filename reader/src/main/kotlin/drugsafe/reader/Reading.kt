package drugsafe.reader

import kotlin.math.abs
import kotlin.math.roundToInt

/** One letter that was read, and the steps of the table it came from. */
class Letter(val c: Char, val from: Int, var to: Int, var p: Float)

/** One line of print. [table] holds the chance of every letter at every step, so a listed code can be tried against it. */
class Line(val text: String, val letters: List<Letter>, val quad: Quad, val table: FloatArray, val steps: Int, val sure: Float)

class Times(val find: Long, val read: Long, val all: Long)

/** What one picture says. [whole] is false when the time was used up before every line was read. [wide] and [tall] are the size of the picture. */
class Page(val lines: List<Line>, val boxes: List<Quad>, val whole: Boolean, val times: Times, val wide: Int = 0, val tall: Int = 0)

/** Numbers for a model, and the shape they have: 3 colours, [tall] rows, [wide] columns. */
class Sheet(val x: FloatArray, val wide: Int, val tall: Int)

/** From a picture to lines of print: everything except running the two models. The phone and the live page share this file. */
object Reading {
    /** The model's own letters, in its order. 0 is "nothing here". Every entry is one character, so places in the text and letters agree. */
    val LETTERS: CharArray = textOf("letters.txt").split("\n").mapIndexed { i, s -> if (i == 0) '\u0000' else if (s.length == 1) s[0] else '?' }.toCharArray()
    const val INK = .2f; const val SURE = .4f; const val SPREAD = 1.4f; const val GAP = .8f // how print is found; chosen on the tuning packs
    private const val REACH = 9f // a batch or a date is at most about this many line heights long
    private const val TALL = 48 // line height the model was trained on

    /** The whole picture, as the finding model wants it. Null when [go] says that the time is over. */
    fun sheet(p: Picture, side: Int, go: () -> Boolean = { true }): Sheet? {
        val k = minOf(1.5f, side.toFloat() / maxOf(p.width, p.height))
        val w = maxOf(32, (p.width * k / 32).roundToInt() * 32); val h = maxOf(32, (p.height * k / 32).roundToInt() * 32)
        val kx = p.width.toFloat() / w; val ky = p.height.toFloat() / h
        val n = w * h; val x = FloatArray(3 * n); val c = FloatArray(3)
        for (j in 0 until h) { if (!go()) return null; for (i in 0 until w) {
            p.sample((i + .5f) * kx - .5f, (j + .5f) * ky - .5f, c)
            val at = j * w + i
            x[at] = (c[0] / 255 - .485f) / .229f; x[n + at] = (c[1] / 255 - .456f) / .224f; x[2 * n + at] = (c[2] / 255 - .406f) / .225f
        } }
        return Sheet(x, w, h)
    }

    /** Where print is, in the picture's own dots. [map] is the answer of the finding model. */
    fun found(map: FloatArray, s: Sheet, p: Picture, ink: Float, sure: Float, spread: Float, gap: Float): List<Quad> =
        boxes(map, s.wide, s.tall, ink, sure, spread).map { it.scaled(p.width.toFloat() / s.wide, p.height.toFloat() / s.tall) }.let { joined(it, gap) }

    /** One line of print, cut out and laid flat. */
    fun strip(p: Picture, q: Quad): Sheet {
        val w = (TALL * q.wide / maxOf(q.tall, 1f)).roundToInt().coerceIn(48, 960)
        val n = TALL * w; val x = FloatArray(3 * n); val c = FloatArray(3)
        for (j in 0 until TALL) for (i in 0 until w) {
            val u = (i + .5f) / w; val v = (j + .5f) / TALL
            fun at(z: FloatArray) = (1 - v) * ((1 - u) * z[0] + u * z[1]) + v * ((1 - u) * z[3] + u * z[2])
            p.sample(at(q.x) - .5f, at(q.y) - .5f, c)
            for (b in 0..2) x[b * n + j * w + i] = c[b] / 127.5f - 1
        }
        return Sheet(x, w, TALL)
    }

    /** Batch and dates are short lines of small print: they are read first, very large letters last. */
    fun order(boxes: List<Quad>, most: Int): List<Quad> {
        val good = boxes.filter { it.tall >= 7 && it.wide >= it.tall * 1.1f }
        val middle = good.map { it.tall }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
        return good.sortedBy { (it.wide / it.tall) + if (it.tall > middle * 2.2f) 100 else 0 }.take(most)
    }

    /** Reads every box. [spell] reads many strips at once and gives null for one that was stopped.
     *  [cut] picks the lines whose rest is missing: "B.No." with nothing after it. Then the print is followed further along the same line. */
    internal inline fun lines(order: List<Quad>, cut: (List<Line>) -> List<Pair<Line, Float>>, spell: (List<Quad>) -> List<Line?>): List<Line> {
        // Print on one pack runs one way. A few lines are read both ways round, and the clearer way counts for all lines beside them.
        val groups = order.groupBy { it.steep }.values.map { g -> g to g.filter { it.wide > it.tall * 2.5f }.sortedBy { abs(it.wide / it.tall - 7) }.take(3) }
        val tried = spell(groups.flatMap { (_, t) -> t.flatMap { listOf(it, it.upsideDown()) } }); var from = 0
        val rest = ArrayList<Quad>(); val done = ArrayList<Line>()
        for ((g, t) in groups) { val v = tried.subList(from, from + t.size * 2); from += t.size * 2; val (r, d) = way(g, t, v); rest += r; done += d }
        var lines = spell(rest).filterNotNull() + done
        val short = cut(lines.filter { it.sure > 0.35f }).take(4)
        if (short.isNotEmpty()) lines = longer(lines, short.map { it.first }, spell(short.map { (l, back) -> l.quad.longer(REACH, back) }))
        return lines
    }

    /** Which way round this group of lines runs: the boxes still to read, and the lines already read that way. */
    internal fun way(g: List<Quad>, tries: List<Quad>, v: List<Line?>): Pair<List<Quad>, List<Line>> {
        fun side(over: Boolean) = v.filterIndexed { i, _ -> i % 2 == if (over) 1 else 0 }.filterNotNull()
        fun clear(over: Boolean) = side(over).sumOf { it.sure.toDouble() * minOf(it.text.length, 12) }
        val over = clear(true) > clear(false); val had = side(over); val done = if (had.size == tries.size) had else emptyList()
        return g.map { if (over) it.upsideDown() else it }.filter { q -> done.none { it.quad.midX == q.midX && it.quad.midY == q.midY } } to done
    }

    internal fun longer(lines: List<Line>, short: List<Line>, read: List<Line?>): List<Line> {
        val more = short.zip(read).mapNotNull { (l, m) -> if (m != null && m.sure > 0.5f && m.text.length > l.text.length + 1) l to m else null }
        return if (more.isEmpty()) lines else lines.filter { l -> more.none { (old, m) -> l === old || m.quad.holds(l.quad.midX, l.quad.midY) } } + more.map { it.second }
    }

    fun page(lines: List<Line>, boxes: List<Quad>, whole: Boolean, times: Times, p: Picture) = Page(lines.filter { it.sure > 0.35f && it.text.isNotBlank() }.sortedBy { it.quad.midY }, boxes, whole, times, p.width, p.height)

    /** How large the finding model sees a near look: a little finer than the first look, and much less of it. */
    fun nearSide(p: Picture, whole: Int) = (maxOf(p.width, p.height) * 800f / maxOf(whole, 1)).roundToInt().coerceIn(256, 640)

    /** The likeliest letter at each step. Repeats and "nothing" fall away. */
    fun decode(table: FloatArray, q: Quad): Line {
        val n = LETTERS.size; val steps = table.size / n; val out = ArrayList<Letter>(); var last = 0
        for (t in 0 until steps) {
            var k = 0; val row = t * n
            for (c in 1 until n) if (table[row + c] > table[row + k]) k = c
            val p = table[row + k]
            if (k != 0 && k == last) out.last().let { it.to = t; if (p > it.p) it.p = p } else if (k != 0) out += Letter(LETTERS[k], t, t, p)
            last = k
        }
        val sure = if (out.isEmpty()) 0f else (out.sumOf { it.p.toDouble() } / out.size).toFloat()
        return Line(CharArray(out.size) { out[it].c }.concatToString(), out, q, table, steps, sure)
    }
}
