package drugsafe.brain

import drugsafe.reader.Line
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Where a batch code stands in a line that was read. Places are letters of the line. */
class Spot(val line: Line, val from: Int, val to: Int, val code: String) {
    /** The least sure letter of the code. */
    val sure: Float get() = (from..to).minOf { line.letters[it].p }
}

/** What one picture says about the pack. An empty text means: not read. */
class Fields(val spots: List<Spot>, val labelled: Boolean, val exp: String, val mfg: String, val text: String, val byCode: Boolean = false)

/** Finds the batch and the dates among the lines of print. */
object Pick {
    private val months = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split(' ')
    private val date = Regex("((?:(?<![A-Z])|(?<=EXP|MFG|MFD|DATE))(${months.joinToString("|")})[A-Z]{0,6}[\\s.,\\-/']{0,3}(20[0-4]\\d|[0-4]\\d)|(?<!\\d)(?:[0-3]?\\d[/\\-.])?(0?[1-9]|1[0-2])\\s?[/\\-.]\\s?(20[0-4]\\d|[0-4]\\d))(?!\\d)")
    private val batch = Regex("(?:\\bB(?:ATCH)?[.,:\\s]*N[O0Q][.,:;\\s]*|\\bB(?:ATCH)?[.\\s]\\s?[NMWH]{1,2}[O0QD][.:]|\\bB\\.\\s?[NMWH][O0Q](?=[A-Z0-9])|(?<![A-Z0-9])8\\.\\s?N[O0Q][.:]|\\bBATCH(?:\\s*(?:NUMBER|CODE))?|\\bLOT(?:\\s*N[O0])?|\\bB[./]?N(?=[.:\\s]))[\\s.:;,\\-]*")
    private val expiry = Regex("E[XK]P(?:IRY)?|USE\\s*BEFORE|BEST\\s*BEFORE")
    private val made = Regex("MF[GD]|M[FA]NU?F|PKD|DOM\\b")
    private val notCode = Regex("^(?:MFG|MFD|MFR|EXP(?![A-Z]{1,2}-\\d{3})|EXPIRY|MRP|M\\.?R\\.?P|RS(?![A-Z]{0,2}\\d{4})|DATE|NO(?!\\d{3})|INCL|PRICE|LIC(?!\\d{3})|PKD)")
    private val money = Regex("MRP|M\\.R\\.P|RS\\.?\\s*\\d|LIC|₹|TAX")
    private val price = Regex("(?:M\\.?R\\.?P|RS|INR|₹)[\\s.:,]*(?:RS|INR|₹)?[\\s.:,/]*\\d[\\d,]*(?:\\.\\d{1,2})?")
    private val word = Regex("[A-Z0-9][A-Z0-9\\-/]{3,14}")
    private val ahead = Regex("^[A-Z]{1,2}[)\\]}]\\s?(?=\\d{3})") // "(N)251074": the letter in brackets belongs to the batch
    private val onlyPrice = Regex("\\d+\\.\\d{1,2}")
    private val amount = Regex("\\d*(MG|ML|MCG|GM|IU)")

    private class Day(val at: Int, val end: Int, val ym: String)

    /** Capitals, one for one, so that places stay the same. */
    private fun up(l: Line) = CharArray(l.text.length) { l.text[it].uppercaseChar() }.concatToString()

    /** The dates in a text, as 2027-04. */
    internal fun dates(text: String) = days(text.uppercase()).map { it.ym }

    // Dotted zeros are often read as eights. No month is 84 and no year 2827, so these can only be 04 and 2027. Places stay the same.
    private val month8 = Regex("(?<!\\d)(?<!\\d[./\\-])8(?=[1-9]\\s?[/\\-]\\s?(?:2[08]\\d\\d|\\d\\d)(?!\\d))|(?<=[/\\-])8(?=[1-9]\\s?[/\\-]\\s?2[08]\\d\\d(?!\\d))")
    private fun zeros(s: String) = s.replace(month8, "0").let { if (Regex("[/\\-.\\s]28\\d\\d(?!\\d)").containsMatchIn(it)) it.replace(Regex("(?<=(?:\\d|${months.joinToString("|")})\\s?[/\\-.\\s]2)8(?=\\d\\d(?!\\d))"), "0") else it }

    // "Rs.309.18" is not September 2018: prices are blanked first, places stay the same.
    private fun days(s: String) = date.findAll(zeros(price.replace(s) { " ".repeat(it.value.length) })).mapNotNull { m ->
        val g = m.groups; val y = (g[3] ?: g[5])!!.value.toInt(); val mo = g[2]?.let { months.indexOf(it.value) + 1 } ?: g[4]!!.value.toInt()
        val ym = "${if (y < 100) 2000 + y else y}-${mo.toString().padStart(2, '0')}"
        if (ym >= "2015" && ym < "2036") Day(m.range.first, m.range.last, ym) else null
    }.toList()

    private fun plainChar(c: Char) = c in 'A'..'Z' || c in '0'..'9'
    private fun codeChar(c: Char) = plainChar(c) || c == '-' || c == '/' || c == '.'

    /** The first thing after [at] that can be a batch code. */
    private fun code(l: Line, at: Int): Spot? {
        val s = up(l); var i = at
        while (i < s.length && !plainChar(s[i])) i++
        var j = i
        ahead.find(s.substring(i))?.let { j = i + it.value.length; if (i > at && s[i - 1] in "([{") i-- }
        while (j < s.length && codeChar(s[j])) j++
        // "ABT 24001": letters, one space, digits
        if (j - i in 1..(if (at > 0) 6 else 4) && s.substring(i, j).all { it in 'A'..'Z' } && Regex(if (at > 0) "^\\s\\d{2,}" else "^\\s\\d{3,}").containsMatchIn(s.substring(j)) && !notCode.containsMatchIn(s.substring(i))) {
            j++; while (j < s.length && codeChar(s[j])) j++
        }
        // "PAK -515" and "PAK- 515"
        val rest = s.substring(j)
        val more = Regex("^(\\s*[-/]\\s*)([A-Z0-9][A-Z0-9\\-/]*)").find(rest) ?: if (j > i && s[j - 1] in "-/") Regex("^(\\s+)([A-Z0-9][A-Z0-9\\-/]*)").find(rest) else null
        if (more != null && more.groupValues[2].any { it.isDigit() } && !notCode.containsMatchIn(more.groupValues[2])) j += more.value.length
        while (j > i && !plainChar(s[j - 1])) j--
        Regex("(?<=\\d)(?:MFG|MFD|EXP|MRP)").find(s.substring(i, j))?.let { j = i + it.range.first } // "AB123EXP"
        val c = s.substring(i, j).replace(Regex("\\s*([-/])\\s*"), "$1")
        return if (c.count(::plainChar) < 2 || notCode.containsMatchIn(c) || c.none { it.isDigit() }) null else Spot(l, i, j - 1, c)
    }

    /** A code standing alone, away from its label: it must look like one. */
    private fun value(l: Line) = code(l, 0)?.takeIf { !onlyPrice.matches(it.code) && it.code.count(::plainChar) > 2 && it.code.count { c -> c.isDigit() } > 1 }

    /** Lines right of a label at the same height, then the ones just below it. */
    private fun beside(a: Line, all: List<Line>): List<Line> {
        val q = a.quad.upright(); val h = q.tall
        return all.filter { l -> val dx = l.quad.upright().midX - q.midX; val dy = l.quad.upright().midY - q.midY
            l !== a && l.quad.tall > h * .55f && ((abs(dy) < h * .7f && dx > 0) || (dy > 0 && dy < h * 2.2f && abs(dx) < h * 5)) }
            .sortedBy { hypot((it.quad.upright().midX - q.midX) / 3, (it.quad.upright().midY - q.midY) * 1.5f) }
    }

    /** A label and all print right of it, joined: print often breaks into pieces. */
    private fun row(a: Line, all: List<Line>) = all.map { it to it.quad.upright() }.filter { (l, q) -> l === a || (abs(q.midY - a.quad.upright().midY) < q.tall * .6f && q.midX > a.quad.upright().midX) }
        .sortedBy { it.second.midX }.map { it.first }.joinToString(" ") { up(it) }

    // Foil has dimples, and the finder loses print between them. What is left of "B.No." and "EXPIRY DATE" shows where the stamp is.
    private val scrap = Regex("^\\W{0,2}(?:B\\W?)?[NH]?\\W?[O0Q]\\W{0,2}$|^\\W{0,2}(?:B\\W?)?N[O0Q]\\W.{0,2}$|XPIR|PIRY")
    private const val BACK = 2.5f

    /** Lines with a label for the batch or the expiry, but no value after it, beside it or under it. Then the pieces of a broken label. */
    fun cut(all: List<Line>): List<Pair<Line, Float>> = whole(all).map { it to 0f } + all.groupBy { it.quad.way }.values.filter { g -> g.none { batch.containsMatchIn(up(it)) } }
        .flatMap { g -> g.filter { l -> l.text.length <= 8 && !expiry.containsMatchIn(up(l)) && scrap.containsMatchIn(up(l).trim()) } }.map { it to BACK }

    private fun whole(all: List<Line>): List<Line> = all.groupBy { it.quad.way }.values.filter { stamp(it) == null }.flatMap { lines -> lines.filter { l ->
        val s = up(l); val b = batch.find(s); val e = expiry.find(s)
        (b != null && code(l, b.range.last + 1) == null && beside(l, lines).none { n -> days(up(n)).isEmpty() && value(n) != null }) ||
            (e != null && days(s).none { it.at > e.range.first } && afterLabel(s, e) == null && beside(l, lines).take(2).none { days(up(it)).isNotEmpty() } && days(row(l, lines)).isEmpty())
    } }

    /** "EXPIRY DATE 0522027": the stroke between month and year was read as a digit, or not at all. Only believed right after the label. */
    private fun afterLabel(s: String, e: MatchResult) = Regex("^[^0-9]{0,8}(0[1-9]|1[0-2])[127IL|]?(20[1-4]\\d)(?!\\d)").find(s.substring(e.range.last + 1))?.let { "${it.groupValues[2]}-${it.groupValues[1]}" }

    /** Print can run across, up or down on the same pack. Each way is read by itself; the way with the batch counts first. */
    fun fields(lines: List<Line>): Fields {
        val parts = lines.groupBy { it.quad.way }.values.map(::oneWay).sortedByDescending { (if (it.labelled) 1000 else 0) + it.text.length }
        val labelled = parts.any { it.labelled }
        val first = parts.firstOrNull() ?: return Fields(emptyList(), false, "", "", "")
        return Fields(if (labelled) parts.filter { it.labelled }.flatMap { it.spots } else parts.flatMap { it.spots }.take(6), labelled,
            first.exp.ifEmpty { if (labelled) "" else parts.firstNotNullOfOrNull { it.exp.ifEmpty { null } } ?: "" }, first.mfg, parts.joinToString(" ") { it.text })
    }

    /** Batch, making date and expiry stamped under each other, as the law orders them, with the labels printed elsewhere. */
    private fun stamp(lines: List<Line>): Triple<Spot, String, String>? {
        fun under(a: Line) = lines.filter { b -> val p = a.quad.upright(); val q = b.quad.upright(); val h = maxOf(p.tall, q.tall)
            b !== a && q.midY - p.midY in h * .5f..h * 2.4f && abs(minOf(q.x[0], q.x[3]) - minOf(p.x[0], p.x[3])) < h * 1.6f }.minByOrNull { it.quad.upright().midY }
        fun day(l: Line?) = l?.let { days(up(it)) }?.singleOrNull()?.ym
        for (l in lines) {
            val m = under(l); val made = day(m) ?: continue; val exp = day(under(m!!)) ?: continue
            if (days(up(l)).isNotEmpty() || made >= exp) continue
            if (batch.containsMatchIn(up(l))) continue // it has its label, that is read below
            val c = code(l, 0) ?: continue
            if (c.code.count(::plainChar) >= 3 && c.from == 0 && c.to >= l.text.trimEnd().length - 2) return Triple(c, made, exp)
        }
        return null
    }

    private fun oneWay(lines: List<Line>): Fields {
        val spots = ArrayList<Spot>(); var exp = ""; var mfg = ""; val seen = ArrayList<String>()
        stamp(lines)?.let { (c, m, e) -> spots += c; mfg = m; exp = e }
        for (l in lines) {
            val s = up(l); val ds = days(s); seen += ds.map { it.ym }
            batch.find(s)?.let { b ->
                // The label's own line can reach into the stamp and show only scraps of it ("B.NO:KNSM1"). A sure code beside the label counts more than a scrap.
                val own = code(l, b.range.last + 1)
                val c = own?.takeIf { it.sure >= Frames.WEAK } ?: beside(l, lines).filter { days(up(it)).isEmpty() }.firstNotNullOfOrNull(::value)?.takeIf { own == null || it.sure >= Frames.WEAK } ?: own
                if (c != null && spots.none { it.code == c.code }) spots += c
            }
            val e = expiry.find(s); val m = made.find(s)
            if (e != null && exp.isEmpty()) exp = ds.firstOrNull { it.at > e.range.first }?.ym ?: afterLabel(s, e)
                ?: beside(l, lines).take(2).firstNotNullOfOrNull { days(up(it)).lastOrNull()?.ym } ?: days(row(l, lines)).lastOrNull()?.ym ?: ""
            if (m != null && mfg.isEmpty()) mfg = ds.firstOrNull { it.at > m.range.first }?.ym ?: ""
        }
        val labelled = spots.isNotEmpty()
        if (!labelled) for (l in lines) { // no label was read: every word that looks like a code, but no date and no price
            val s = up(l); if (money.containsMatchIn(s)) continue
            val ds = days(s)
            for (w in word.findAll(s)) {
                val v = w.value
                if (v.count { it.isDigit() } < 2 || notCode.containsMatchIn(v) || Regex("(19|20)\\d\\d").matches(v) || amount.matches(v) || ds.any { it.at <= w.range.last && it.end >= w.range.first }) continue
                if (spots.size < 6) spots += Spot(l, w.range.first, w.range.last, v)
            }
        }
        val late = seen.distinct().sorted()
        if (exp.isEmpty() && late.size > 1) exp = late.last()
        if (exp.isNotEmpty() && exp == mfg && late.last() > exp) exp = late.last()
        if (exp.isNotEmpty() && mfg.isNotEmpty() && exp < mfg) exp = "" // nothing expires before it is made: misread
        return Fields(spots, labelled, exp, mfg, rows(lines).joinToString(" ") { it.text })
    }

    /** The lines as a person reads them: row after row, from left to right. A pack in a hand is never quite straight, and then the strength at the right end of a row stands beside the wrong name. */
    private fun rows(lines: List<Line>): List<Line> { if (lines.size < 2) return lines; val all = lines.map { it to it.quad.upright() }
        val turn = all.map { it.second }.sortedByDescending { it.wide }.take(15).map { atan2(it.y[1] - it.y[0], it.x[1] - it.x[0]) }.sorted().let { it[it.size / 2] }; val c = cos(turn); val s = sin(turn)
        class At(val l: Line, val x: Float, val y: Float, val tall: Float); val out = ArrayList<ArrayList<At>>()
        for (a in all.map { (l, q) -> At(l, q.midX * c + q.midY * s, q.midY * c - q.midX * s, q.tall) }.sortedBy { it.y }) {
            val r = out.lastOrNull(); if (r != null && a.y - r.sumOf { it.y.toDouble() } / r.size < minOf(a.tall, r.last().tall) * .5) r += a else out += arrayListOf(a) }
        return out.flatMap { r -> r.sortedBy { it.x }.map { it.l } } }
}
