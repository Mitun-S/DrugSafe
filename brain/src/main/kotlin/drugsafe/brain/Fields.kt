package drugsafe.brain

import drugsafe.reader.Line
import kotlin.math.abs
import kotlin.math.hypot

/** Where a batch code stands in a line that was read. Places are letters of the line. */
class Spot(val line: Line, val from: Int, val to: Int, val code: String)

/** What one picture says about the pack. An empty text means: not read. */
class Fields(val spots: List<Spot>, val labelled: Boolean, val exp: String, val mfg: String, val text: String)

/** Finds the batch and the dates among the lines of print. */
object Pick {
    private val months = "JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split(' ')
    private val date = Regex("(?:^|[^A-Z])((${months.joinToString("|")})[A-Z]{0,6}[\\s.,\\-/']{0,3}(20[0-4]\\d|[0-4]\\d)|(?<!\\d)(?:[0-3]?\\d[/\\-.])?(0?[1-9]|1[0-2])\\s?[/\\-.]\\s?(20[0-4]\\d|[0-4]\\d))(?!\\d)")
    private val batch = Regex("(?:\\bB(?:ATCH)?[.,:\\s]*N[O0Q][.,:;\\s]*|\\bBATCH(?:\\s*(?:NUMBER|CODE))?|\\bLOT(?:\\s*N[O0])?|\\bB[./]?N(?=[.:\\s]))[\\s.:;,\\-]*")
    private val expiry = Regex("E[XK]P(?:IRY)?|USE\\s*BEFORE|BEST\\s*BEFORE")
    private val made = Regex("MF[GD]|M[FA]NU?F|PKD|DOM\\b")
    private val notCode = Regex("^(?:MFG|MFD|MFR|EXP|EXPIRY|MRP|M\\.?R\\.?P|RS|DATE|NO|INCL|PRICE|LIC|PKD)")
    private val money = Regex("MRP|M\\.R\\.P|RS\\.?\\s*\\d|LIC|₹|TAX")
    private val price = Regex("(?:M\\.?R\\.?P|RS|INR|₹)[\\s.:,]*(?:RS|INR|₹)?[\\s.:,/]*\\d[\\d,]*(?:\\.\\d{1,2})?")
    private val word = Regex("[A-Z0-9][A-Z0-9\\-/]{3,14}")
    private val amount = Regex("\\d*(MG|ML|MCG|GM|IU)")

    private class Day(val at: Int, val end: Int, val ym: String)

    /** Capitals, one for one, so that places stay the same. */
    private fun up(l: Line) = String(CharArray(l.text.length) { l.text[it].uppercaseChar() })

    /** The dates in a text, as 2027-04. */
    internal fun dates(text: String) = days(text.uppercase()).map { it.ym }

    // "Rs.309.18" is not September 2018: prices are blanked first, places stay the same.
    private fun days(s: String) = date.findAll(price.replace(s) { " ".repeat(it.value.length) }).mapNotNull { m ->
        val g = m.groups; val y = (g[3] ?: g[5])!!.value.toInt(); val mo = g[2]?.let { months.indexOf(it.value) + 1 } ?: g[4]!!.value.toInt()
        val ym = "%d-%02d".format(java.util.Locale.ROOT, if (y < 100) 2000 + y else y, mo)
        if (ym >= "2015" && ym < "2036") Day(g[1]!!.range.first, g[1]!!.range.last, ym) else null
    }.toList()

    private fun plainChar(c: Char) = c in 'A'..'Z' || c in '0'..'9'
    private fun codeChar(c: Char) = plainChar(c) || c == '-' || c == '/' || c == '.'

    /** The first thing after [at] that can be a batch code. */
    private fun code(l: Line, at: Int): Spot? {
        val s = up(l); var i = at
        while (i < s.length && !plainChar(s[i])) i++
        var j = i
        while (j < s.length && codeChar(s[j])) j++
        // "ABT 24001": letters, one space, digits
        if (j - i in 1..4 && s.substring(i, j).all { it in 'A'..'Z' } && Regex("^\\s\\d{3,}").containsMatchIn(s.substring(j)) && !notCode.containsMatchIn(s.substring(i))) {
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

    /** Lines right of a label at the same height, then the ones just below it. */
    private fun beside(a: Line, all: List<Line>): List<Line> {
        val q = a.quad; val h = q.tall
        return all.filter { l -> val dx = l.quad.midX - q.midX; val dy = l.quad.midY - q.midY
            l !== a && ((abs(dy) < h * .7f && dx > 0) || (dy > 0 && dy < h * 2.2f && abs(dx) < h * 5)) }
            .sortedBy { hypot((it.quad.midX - q.midX) / 3, (it.quad.midY - q.midY) * 1.5f) }
    }

    /** A label and all print right of it, joined: print often breaks into pieces. */
    private fun row(a: Line, all: List<Line>) = all.filter { it === a || (abs(it.quad.midY - a.quad.midY) < a.quad.tall * .6f && it.quad.midX > a.quad.midX) }
        .sortedBy { it.quad.midX }.joinToString(" ") { up(it) }

    fun fields(lines: List<Line>): Fields {
        val spots = ArrayList<Spot>(); var exp = ""; var mfg = ""; val seen = ArrayList<String>()
        for (l in lines) {
            val s = up(l); val ds = days(s); seen += ds.map { it.ym }
            batch.find(s)?.let { b ->
                val c = code(l, b.range.last + 1) ?: beside(l, lines).filter { days(up(it)).isEmpty() }.firstNotNullOfOrNull { code(it, 0) }
                if (c != null && spots.none { it.code == c.code }) spots += c
            }
            val e = expiry.find(s); val m = made.find(s)
            if (e != null && exp.isEmpty()) exp = ds.firstOrNull { it.at > e.range.first }?.ym
                ?: beside(l, lines).take(2).firstNotNullOfOrNull { days(up(it)).lastOrNull()?.ym } ?: days(row(l, lines)).lastOrNull()?.ym ?: ""
            if (m != null && mfg.isEmpty()) mfg = ds.firstOrNull { it.at > m.range.first }?.ym ?: ""
        }
        val labelled = spots.isNotEmpty()
        if (!labelled) for (l in lines) { // no label was read: every word that looks like a code, but no date and no price
            val s = up(l); if (money.containsMatchIn(s)) continue
            val ds = days(s)
            for (w in word.findAll(s)) {
                val v = w.value
                if (v.count { it.isDigit() } < 2 || Regex("(19|20)\\d\\d").matches(v) || amount.matches(v) || ds.any { it.at <= w.range.last && it.end >= w.range.first }) continue
                if (spots.size < 6) spots += Spot(l, w.range.first, w.range.last, v)
            }
        }
        val late = seen.distinct().sorted()
        if (exp.isEmpty() && late.size > 1) exp = late.last()
        if (exp.isNotEmpty() && exp == mfg && late.last() > exp) exp = late.last()
        if (exp.isNotEmpty() && mfg.isNotEmpty() && exp < mfg) exp = "" // nothing expires before it is made: misread
        return Fields(spots, labelled, exp, mfg, lines.joinToString(" ") { it.text })
    }
}
