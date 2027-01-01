package drugsafe.brain

import drugsafe.reader.Reading
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.ln1p

/** The check that FH-2 asks about. A reader gives one best guess. Here we go back to its table of chances
 *  and ask how well the picture itself fits one particular code from the official list. */
object ClosedList {
    private val n = Reading.LETTERS.size
    private val place = HashMap<Char, Int>().apply { Reading.LETTERS.forEachIndexed { i, c -> if (i > 0) getOrPut(c) { i } } }
    private const val NO = Double.NEGATIVE_INFINITY

    private fun plus(a: Double, b: Double) = if (a == NO) b else if (b == NO) a else maxOf(a, b) + ln1p(exp(-abs(a - b)))

    /** Log chance that the steps [from]..[to] spell [code], over every way of spacing it out. */
    fun chance(table: FloatArray, from: Int, to: Int, code: String): Double {
        val seq = IntArray(code.length * 2 + 1)
        for ((i, c) in code.withIndex()) seq[i * 2 + 1] = place[c] ?: return NO
        var before = DoubleArray(seq.size) { NO }; var now = DoubleArray(seq.size)
        for (t in from..to) {
            for (s in seq.indices) {
                var v = if (t == from) (if (s < 2) 0.0 else NO) else before[s]
                if (t > from && s > 0) v = plus(v, before[s - 1])
                if (t > from && s > 1 && seq[s] != 0 && seq[s] != seq[s - 2]) v = plus(v, before[s - 2])
                now[s] = v + ln(table[t * n + seq[s]] + 1e-7)
            }
            val x = before; before = now; now = x
        }
        return plus(before[seq.size - 1], before[seq.size - 2])
    }

    /** The chance that this letter of the line is a [c] instead. */
    fun instead(s: Spot, i: Int, c: Char): Float { val l = s.line.letters[s.from + i]; val p = listOfNotNull(place[c], place[c.lowercaseChar()])
        return (l.from..l.to).maxOf { t -> p.maxOfOrNull { s.line.table[t * n + it] } ?: 0f } }

    /** 0: the listed code fits as well as the reader's own guess. -2.3: ten times worse. */
    fun fit(s: Spot, listed: String): Double {
        val l = s.line.letters
        val from = if (s.from > 0) minOf(l[s.from].from, l[s.from - 1].to + 1) else 0
        val to = if (s.to < l.size - 1) maxOf(l[s.to].to, l[s.to + 1].from - 1) else s.line.steps - 1
        val read = CharArray(s.to - s.from + 1) { l[s.from + it].c }.concatToString()
        val whole = listed.uppercase().trim(); val bare = whole.filter { it in 'A'..'Z' || it in '0'..'9' }
        val best = setOf(whole, bare, whole.replace(" ", ""), dressed(bare, read)).maxOf { chance(s.line.table, from, to, it) }
        return best - chance(s.line.table, from, to, read)
    }

    /** The listed letters with the dashes that the pack shows, if the lengths agree. */
    private fun dressed(bare: String, read: String): String {
        var i = 0
        val out = read.map { c -> if (c.isLetterOrDigit()) bare.getOrNull(i++)?.toString() ?: "" else c.toString() }.joinToString("")
        return if (i == bare.length) out else bare
    }
}
