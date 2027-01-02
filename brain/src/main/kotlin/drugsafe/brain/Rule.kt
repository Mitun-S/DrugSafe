package drugsafe.brain

import kotlinx.serialization.json.*
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max

/** There are three answers. UNREAD is no answer: the batch was not read. There is no word for "fine". */
enum class Answer { MATCH, NEAR, NOT_LISTED, UNREAD }
enum class Code { EXACT, ALIKE, ONE, TWO, NONE }
enum class Date { SAME, DIGIT, DIFFERENT, MISSING }
enum class Word { FOUND, OTHER, MISSING }

/** Points: how much each kind of agreement speaks for "same pack". Learned from the lists, not chosen by hand. */
class Points(
    val code: Map<String, Map<Code, Double>>, val exp: Map<Date, Double>, val maker: Map<Word, Double>, val name: Map<Word, Double>,
    val common: Map<String, Double>, val match: Double, val near: Double,
) {
    companion object {
        val learned: Points by lazy { read(drugsafe.reader.textOf("weights.json")) }
        fun read(text: String): Points {
            val j = Json.parseToJsonElement(text).jsonObject
            fun o(e: JsonElement?) = e!!.jsonObject
            fun d(e: JsonElement?) = e!!.jsonPrimitive.double
            val word = { k: String -> mapOf(Word.FOUND to d(o(j[k])["found"]), Word.OTHER to d(o(j[k])["not_found"]), Word.MISSING to 0.0) }
            return Points(
                o(j["batch"]).mapValues { (_, v) -> mapOf(Code.EXACT to d(o(v)["exact"]), Code.ALIKE to d(o(v)["lookalike"]), Code.ONE to d(o(v)["one"]), Code.TWO to d(o(v)["two"])) },
                mapOf(Date.SAME to d(o(j["exp"])["same"]), Date.DIGIT to d(o(j["exp"])["digit"]), Date.DIFFERENT to d(o(j["exp"])["different"]), Date.MISSING to 0.0),
                word("maker"), word("product"), o(j["common"]).mapValues { d(it.value) }, d(j["match"]), d(j["near"]),
            )
        }
    }
}

/** What is known about the pack in hand. */
class Pack(val batches: List<String>, val exp: String, val text: String, internal val read: Contents? = null) {
    /** What is in it, as far as it was read. */
    val contents: Contents by lazy { read ?: Composition.read(text) }
}

class Scored(val row: Row, val read: String, val code: Code, val exp: Date, val maker: Word, val name: Word,
             val codePoints: Double, val expPoints: Double, val makerPoints: Double, val namePoints: Double, val fit: Double? = null) {
    val total get() = codePoints + expPoints + makerPoints + namePoints
    fun with(codePoints: Double = this.codePoints, fit: Double? = this.fit, exp: Date = this.exp, expPoints: Double = this.expPoints,
             maker: Word = this.maker, makerPoints: Double = this.makerPoints, name: Word = this.name, namePoints: Double = this.namePoints) =
        Scored(row, read, code, exp, maker, name, codePoints, expPoints, makerPoints, namePoints, fit)
}

class Verdict(val answer: Answer, val best: Scored?, val others: List<Scored> = emptyList())

/** How well a listed code fits the pictures, against what was read there. Null when there is no picture. */
typealias Eye = (read: String, listed: String) -> Double

object Rule {
    /** The picture settles a doubtful letter only if the listed code is at least a fifth as likely as the reader's guess. */
    const val CLOSE = -1.6

    fun size(fold: String) = if (fold.length <= 4) "short" else if (fold.length <= 6) "mid" else "long"

    fun code(bare: String, fold: String, row: Row, picture: Boolean): Code {
        if (bare.isEmpty() || row.bare.isEmpty()) return Code.NONE
        if (bare == row.bare) return Code.EXACT
        if (fold == row.fold) return Code.ALIKE
        val size = size(row.fold); val d = Codes.edits(fold, row.fold)
        // One change in four letters says nothing by itself. Only a picture can settle it.
        if (size == "short") return if (picture && row.fold.length > 2 && d == 1) Code.ONE else Code.NONE
        return if (d == 1) Code.ONE else if (d == 2 && size == "long") Code.TWO else Code.NONE
    }

    fun date(read: String, listed: String): Date {
        if (read.length != 7 || listed.length != 7) return Date.MISSING
        val off = read.indices.count { read[it] != listed[it] }
        return if (off == 0) Date.SAME else if (off == 1) Date.DIGIT else Date.DIFFERENT
    }

    /** Half of the listed words are enough, or the whole [short] name: "Coldrif" names the syrup without its three ingredients. */
    private fun words(listed: List<String>, seen: List<String>, short: List<String> = emptyList()): Pair<Word, List<String>> {
        if (listed.isEmpty() || seen.isEmpty()) return Word.MISSING to emptyList()
        val hits = listed.filter { w -> seen.any { Names.same(it, w) } }
        return (if (hits.size >= max(1, ceil(listed.size / 2.0).toInt()) || (short.isNotEmpty() && hits.containsAll(short))) Word.FOUND else Word.OTHER) to hits
    }

    /** A batch code alone is never enough. Something else must agree, and two things when the code is short. */
    fun mayMatch(s: Scored): Boolean {
        if (s.code != Code.EXACT && s.code != Code.ALIKE && (s.fit ?: -99.0) < CLOSE) return false
        if (s.exp == Date.DIFFERENT) return false
        val agree = (if (s.exp == Date.SAME) 1 else 0) + (if (s.maker == Word.FOUND) 1 else 0) + (if (s.name == Word.FOUND) 1 else 0)
        return agree >= if (size(s.row.fold) == "short") 2 else 1
    }

    /** The same code is listed and nothing speaks against it, or the medicine or maker agrees too. Then one date that differs may be
     *  a misread one, and "not listed" could hide a failed medicine. So we ask. It can never become MATCH this way. */
    fun mustAsk(s: Scored) = (s.code == Code.EXACT && s.exp != Date.DIFFERENT) ||
        ((s.code == Code.EXACT || s.code == Code.ALIKE) && (s.name == Word.FOUND || s.maker == Word.FOUND))

    /** One letter away from a listed batch: SR-73 was read, SR-13 is on the list. "Not listed" is said only when the picture speaks
     *  clearly against the listed letter, or the expiry is another one. Until then we ask. */
    const val CLEAR = -4.6
    private const val NO_PICTURE = -99.0
    fun neighbour(s: Scored) = s.code == Code.ONE && s.exp != Date.DIFFERENT && (s.fit ?: NO_PICTURE) > CLEAR

    /** A listed batch stands inside what was read ("B.MO.25WPT34"): a piece of a label may stick to it. If the expiry, or the medicine or maker, agrees too, we ask. */
    private fun inside(pack: Pack, rows: List<Row>, p: Points): Scored? {
        val codes = pack.batches.map { it to Codes.fold(it) }; val seen by lazy { Names.telling(pack.text) }
        for (r in rows) if (r.fold.length >= 5) { val c = codes.firstOrNull { (_, f) -> f != r.fold && r.fold in f } ?: continue
            val e = date(pack.exp, r.exp); val m = words(r.makerWords, seen).first; val n = words(r.nameWords, seen, r.brandWords).first
            if (e == Date.SAME || (e != Date.DIFFERENT && (m == Word.FOUND || n == Word.FOUND))) return Scored(r, c.first, Code.ONE, e, m, n, 0.0, p.exp.getValue(e), p.maker.getValue(m), p.name.getValue(n)) }
        return null
    }

    /** What was read is only a piece of a listed batch: "CMT242" of "CMT242 202B". The print can have a gap there, or the picture ends. If the expiry, or the medicine or maker, agrees too, we ask. */
    private fun piece(pack: Pack, rows: List<Row>, p: Points): Scored? {
        val codes = pack.batches.map { it to Codes.fold(it) }.filter { it.second.length >= 3 }; val seen by lazy { Names.telling(pack.text) }
        for (r in rows) { val c = codes.firstOrNull { (_, f) -> f.length < r.fold.length && f in r.fold } ?: continue
            val e = date(pack.exp, r.exp); if (e == Date.DIFFERENT) continue
            val m = words(r.makerWords, seen).first; val n = words(r.nameWords, seen, r.brandWords).first
            val named = m == Word.FOUND || n == Word.FOUND
            if (when (c.second.length) { 3 -> e == Date.SAME && named; 4 -> e != Date.DIGIT && named; else -> e == Date.SAME || named }) return Scored(r, c.first, Code.ONE, e, m, n, 0.0, p.exp.getValue(e), p.maker.getValue(m), p.name.getValue(n)) }
        return null
    }

    /** The answer for one listed row by itself. */
    fun judge(s: Scored, p: Points) = when {
        s.total >= p.match && mayMatch(s) -> Answer.MATCH
        s.total >= p.near || mustAsk(s) || neighbour(s) -> Answer.NEAR
        else -> Answer.NOT_LISTED
    }

    fun rank(pack: Pack, rows: List<Row>, p: Points = Points.learned, picture: Boolean = false): List<Scored> {
        val codes = pack.batches.map { Triple(it, Codes.bare(it), Codes.fold(it)) }; val seen = Names.telling(pack.text)
        return rows.mapNotNull { r ->
            var level = Code.NONE; var read = ""; var points = Double.NEGATIVE_INFINITY; val table = p.code.getValue(size(r.fold))
            for ((c, bare, fold) in codes) { val l = code(bare, fold, r, picture); if (l != Code.NONE && table.getValue(l) > points) { points = table.getValue(l); level = l; read = c } }
            if (level == Code.NONE) return@mapNotNull null
            val e = date(pack.exp, r.exp); val (m, _) = words(r.makerWords, seen); val (n, hits) = words(r.nameWords, seen, r.brandWords)
            Scored(r, read, level, e, m, n, points, p.exp.getValue(e), p.maker.getValue(m),
                if (n == Word.FOUND) hits.maxOf { p.common[it] ?: p.name.getValue(Word.FOUND) } else p.name.getValue(n))
        }.sortedByDescending { it.total }
    }

    fun decide(pack: Pack, rows: List<Row>, eye: Eye? = null, p: Points = Points.learned): Verdict {
        if (pack.batches.none { Codes.fold(it).isNotEmpty() }) return Verdict(Answer.UNREAD, null)
        var ranked = rank(pack, rows, p, eye != null)
        if (eye != null) ranked = ranked.mapIndexed { i, s -> // the picture looks at the 50 closest rows
            if (i >= 50) s else if (s.code == Code.EXACT) {
                val less = if (s.read == pack.batches[0]) 0.0 else eye(pack.batches[0], s.row.batch) // not what most pictures say
                if (less < 0) s.with(s.codePoints + less / ln(2.0), less) else s
            } else {
                val t = p.code.getValue(size(s.row.fold)); val fit = eye(s.read, s.row.batch)
                s.with(s.codePoints + max(0.0, t.getValue(Code.EXACT) + fit / ln(2.0) - t.getValue(s.code)), fit)
            }
        }.filter { it.code != Code.ONE || size(it.row.fold) != "short" || (it.fit ?: -99.0) >= CLOSE || neighbour(it) }.sortedByDescending { it.total }
        val match = ranked.firstOrNull { it.total >= p.match && mayMatch(it) }
        val best = match ?: ranked.firstOrNull()?.takeIf { it.total >= p.near } ?: ranked.firstOrNull(::mustAsk) ?: ranked.firstOrNull(::neighbour) ?: inside(pack, rows, p) ?: piece(pack, rows, p)
        return Verdict(if (match != null) Answer.MATCH else if (best != null) Answer.NEAR else Answer.NOT_LISTED, best, ranked.filter { it !== best }.take(4))
    }
}
