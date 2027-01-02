package drugsafe.brain

import drugsafe.reader.Line
import drugsafe.reader.Page
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** One line of a pharmacy bill. [sure] is false when a person has to compare it with the paper. [at] is its height on the bill, 0 to 1. */
class Billed(val name: String, val batch: String, val exp: String, val sure: Boolean, internal val at: Float = 0f)

/** Reads the table on a pharmacy bill: the column heads say what stands below them. Without a batch column nothing is taken, because a guess would be worse than typing.
 *  The photo is read twice, in two sizes. Only a line that is the same both times, letter by letter, goes without a mark. */
object Bill {
    const val LIMIT = 20_000L; const val LINES = 260
    val LOOKS = listOf(1280, 1600)
    private const val SURE = .93f

    /** A word and its place along and across the bill, as if the paper lay straight. */
    private class Bit(val text: String, val from: Float, val to: Float, val y: Float, val tall: Float, val p: Float) { val mid get() = (from + to) / 2 }
    private class Cell(val what: String, var from: Float, var to: Float)

    private val heads = mapOf(
        "batch" to setOf("batch", "batchno", "batchnumber", "bno", "bn", "lot", "lotno", "batno", "btno", "bchno"), "exp" to setOf("exp", "expiry", "expirydate", "expdate", "expdt", "expd", "exdt"),
        "name" to setOf("item", "itemname", "product", "productname", "particulars", "particular", "description", "medicine", "medicinename", "name", "nameofproduct", "itemdescription", "productdescription", "drugname"))
    private val foot = setOf("total", "subtotal", "grandtotal", "gross", "amountinwords", "rupees", "netamount", "roundoff", "cgst", "sgst", "taxable")

    fun read(first: Page, second: Page?): List<Billed> { val a = lines(first); if (second == null) return a.map { Billed(it.name, it.batch, it.exp, false, it.at) }; val b = lines(second)
        fun near(x: Billed, all: List<Billed>) = all.filter { abs(it.at - x.at) < .012f }.minByOrNull { abs(it.at - x.at) }
        val out = a.map { x -> val y = near(x, b); Billed(x.name, x.batch, x.exp, x.sure && y != null && y.batch == x.batch && y.exp == x.exp && (y.name == x.name || Names.telling(x.name).let { w -> w.isNotEmpty() && w.all { o -> Names.telling(y.name).any { it == o } } }), x.at) }
        return (out + b.filter { near(it, a) == null }.map { Billed(it.name, it.batch, it.exp, false, it.at) }).sortedBy { it.at } }

    private fun bits(p: Page): List<Bit> {
        val flat = p.lines.filter { it.quad.way == 0 && it.letters.isNotEmpty() && it.steps > 0 }; if (flat.isEmpty()) return emptyList()
        // The paper never lies quite straight. The long lines tell how much it is turned.
        val turn = flat.sortedByDescending { it.quad.wide }.take(15).map { atan2(it.quad.y[1] - it.quad.y[0], it.quad.x[1] - it.quad.x[0]) }.sorted().let { it[it.size / 2] }; val c = cos(turn); val s = sin(turn)
        return flat.flatMap { l -> words(l).map { (from, to) -> val q = l.quad; fun x(step: Int) = (step + .5f) / l.steps
            val u = x(l.letters[from].from); val v = x(l.letters[to].to); val y0 = (q.y[0] + q.y[3]) / 2; val x0 = (q.x[0] + q.x[3]) / 2; val dx = (q.x[1] + q.x[2]) / 2 - x0; val dy = (q.y[1] + q.y[2]) / 2 - y0
            fun along(k: Float) = (x0 + dx * k) * c + (y0 + dy * k) * s
            val k = (u + v) / 2; Bit(l.text.substring(from, to + 1), along(u), along(v), (y0 + dy * k) * c - (x0 + dx * k) * s, q.tall, (from..to).minOf { l.letters[it].p }) } }
    }
    private fun words(l: Line): List<Pair<Int, Int>> { val out = ArrayList<Pair<Int, Int>>(); var at = -1
        for (i in 0..l.text.length) if (i == l.text.length || l.text[i].isWhitespace() || l.text[i] == '|') { if (at >= 0) out += at to i - 1; at = -1 } else if (at < 0) at = i
        return out }
    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    private fun what(s: String) = heads.entries.firstOrNull { plain(s) in it.value }?.key

    private fun lines(p: Page): List<Billed> {
        val all = bits(p); if (all.isEmpty()) return emptyList(); val rows = rows(all)
        val at = rows.indexOfFirst { r -> cells(r).let { c -> c.any { it.what == "batch" } && c.any { it.what != "batch" && it.what.isNotEmpty() } } }; if (at < 0) return emptyList()
        val head = cells(rows[at]); val top = all.minOf { it.y }; val tall = (all.maxOf { it.y } - top).coerceAtLeast(1f); val out = ArrayList<Billed>(); var near = 0f; val high = all.map { it.tall }.sorted().let { it[it.size / 2] }
        for (r in rows.drop(at + 1)) {
            if (plain(r.minBy { it.from }.text) in foot || r.any { plain(it.text) in setOf("subtotal", "grandtotal", "netamount") }) break
            val of = r.groupBy { b -> head.minBy { h -> if (b.mid in h.from..h.to) 0f else minOf(abs(b.mid - h.from), abs(b.mid - h.to)) }.what }
            val name = of["name"].orEmpty().sortedBy { it.from }; val batch = of["batch"].orEmpty().sortedBy { it.from }; val exp = of["exp"].orEmpty().sortedBy { it.from }
            if (batch.isEmpty() && exp.isEmpty()) { // a long name goes on in the next line of the paper. Once, right under it, and with a mark: it can also be the end of the bill
                val last = out.lastOrNull(); if (last != null && name.isNotEmpty() && name.size == r.size && r[0].y < near) out[out.lastIndex] = Billed(last.name + " " + name.joinToString(" ") { it.text }, last.batch, last.exp, false, last.at); near = 0f; continue }
            val code = batch.joinToString("") { it.text }.trim('.', ':', ',', '-', '*'); val day = Stock.day(exp.joinToString(" ") { it.text })
            val said = name.joinToString(" ") { it.text }.trim().replace(Regex("(?<=[A-Za-z])0(?=[A-Za-z]{2})"), "O"); val sure = batch.size == 1 && code.any(Char::isDigit) && Codes.fold(code).length >= 3 && day.isNotEmpty() && Names.telling(said).isNotEmpty() && (batch + exp).all { it.p >= SURE }
            near = r[0].y + high * 2.8f; out += Billed(said.take(80), code.take(40), day, sure, (r.map { it.y }.average().toFloat() - top) / tall)
        }
        return out
    }

    /** Words at one height stand in one row. */
    private fun rows(all: List<Bit>): List<List<Bit>> { val out = ArrayList<ArrayList<Bit>>(); val tall = all.map { it.tall }.sorted().let { it[it.size / 2] }
        for (b in all.sortedBy { it.y }) { val r = out.lastOrNull(); if (r != null && b.y - r.map { it.y }.average() < tall * .6) r += b else out += arrayListOf(b) }
        return out }

    /** The heads of the columns. "Batch" and "No." are one head. Each one reaches halfway to its neighbour, at most. */
    private fun cells(row: List<Bit>): List<Cell> { val r = row.sortedBy { it.from }; val out = ArrayList<Cell>(); var i = 0
        while (i < r.size) { var n = minOf(3, r.size - i); while (n > 1 && (what(r.subList(i, i + n).joinToString("") { it.text }) == null || r[i + n - 1].from - r[i + n - 2].to > r[i].tall * 1.5f)) n--
            out += Cell(what(r.subList(i, i + n).joinToString("") { it.text }) ?: "", r[i].from, r[i + n - 1].to); i += n }
        return out }
}
