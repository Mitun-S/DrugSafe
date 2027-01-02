package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Sight
import drugsafe.reader.clockMs
import kotlin.math.ln

/** What the person should do to help the camera. */
enum class Hint { LIGHT, GLARE, STILL, CLOSER, SHOW_BATCH, TURN, FLAP, AGAIN, CLASH, /** No sign of a medicine. */ MEDICINE, /** A batch was read, but not yet what it is. */ NAME }

/** The one fact that would settle a "near match". */
enum class Ask { EXPIRY, NAME, MAKER, CLOSER }

sealed class Step {
    /** Keep looking. */ object Going : Step()
    class Done(val verdict: Verdict, val pack: Pack, val ask: Ask?, val ms: Long, val frames: Int) : Step()
    /** The time is over and no batch was read: one instruction. */ class Tell(val hint: Hint, val ms: Long) : Step()
}

/** Many pictures of one pack, one answer. Pictures of the same pack repeat the same mistakes, so what they say is averaged and never added up. */
class Frames {
    private val all = ArrayList<Fields>(); private var other = ""; private val words = LinkedHashSet<String>(); private val gathered = Gathered()
    /** The ingredients by now. */
    val contents get() = gathered.now()
    fun note(text: String) = gathered.add(text)
    val size get() = all.size
    /** The last picture showed another batch, but not surely enough. */
    val doubt get() = other.isNotEmpty()

    /** False when this picture shows another pack. */
    fun add(f: Fields): Boolean {
        val now = pack().batches.firstOrNull()
        if (now != null && f.labelled && !f.byCode && all.none { it.byCode } && f.spots.all { far(it.code, now) }) {
            // A scrap of print must not wipe out a warning: another pack is believed when its batch is read surely, or twice.
            val c = f.spots.first(); val again = other.isNotEmpty() && Codes.edits(Codes.fold(c.code), Codes.fold(other)) <= maxOf(c.code.length, other.length) / 3; other = c.code
            return !(again || (c.sure >= SURE && c.code.count { it.isLetterOrDigit() } >= 4))
        }
        other = ""
        if (all.size >= 12) { // a pack held in view for long does not fill the memory, but nothing that only one picture showed is forgotten
            fun spare(i: Int) = all[i].let { x -> !x.byCode && (x.exp.isEmpty() || all.indices.any { it != i && all[it].exp == x.exp }) && (!x.labelled || all.indices.any { j -> j != i && all[j].labelled && all[j].spots.any { a -> x.spots.any { it.code == a.code } } }) }
            all.removeAt(all.indices.firstOrNull(::spare) ?: all.indexOfFirst { !it.byCode })
        }
        all += f
        for (w in f.text.split(' ')) if (words.size < 500) words += w
        if (!f.byCode) gathered.add(f.text)
        return true
    }

    private fun seen(): List<Fields> = all.filter { it.labelled }.ifEmpty { all.filter { it.spots.isNotEmpty() } }
    val hasBatch get() = seen().isNotEmpty()
    val codes get() = all.count { it.byCode }
    val labelled get() = all.any { it.labelled }

    /** How well a code fits the pictures, on average. One hopeless picture can pull it down only so far. */
    private fun fits(code: String): Double {
        val s = seen()
        return if (s.isEmpty()) 0.0 else s.sumOf { f -> maxOf(-8.0, f.spots.maxOf { if (it.code == code) 0.0 else ClosedList.fit(it, code) }) } / s.size
    }
    val eye: Eye? get() = if (hasBatch) { read, listed -> fits(listed) - fits(read) } else null

    fun pack(): Pack {
        val read = seen().flatMap { f -> f.spots.map { it.code } }; val codes = (read + listOfNotNull(woven())).distinct().map { it to fits(it) }.sortedByDescending { it.second }
        val good = codes.filter { it.second >= codes[0].second + Rule.CLOSE }.take(6).map { it.first }
        return Pack(good, agreed(all.map { it.exp }), text, contents)
    }
    /** Every picture can misread another letter. Here each place of the code takes the letter that the pictures together are surest of, so the code may be one that no single picture read.
     *  It is only a proposal: [fits] tries it against the pictures like every other code. */
    private fun woven(): String? {
        val s = all.filter { it.labelled && !it.byCode }.flatMap { it.spots }.filter { it.to - it.from + 1 == it.code.length }; val n = s.groupingBy { it.code.length }.eachCount().maxByOrNull { it.value }?.key ?: return null
        val same = s.filter { it.code.length == n }; if (same.size < 3) return null
        return CharArray(n) { i -> same.groupBy { it.code[i] }.maxByOrNull { (_, v) -> v.sumOf { it.line.letters[it.from + i].p.toDouble() } }!!.key }.concatToString()
    }
    /** In how many pictures this code fits the print beside the label, letter by letter, about as well as what was read there. */
    fun votes(code: String) = all.count { f -> f.labelled && !f.byCode && f.spots.any { it.code == code || ClosedList.fit(it, code) >= Rule.CLOSE } }
    /** Every letter of the code was read without doubt in at least one picture, not all of them in the same one. */
    fun everyLetter(code: String): Boolean { val s = all.filter { it.labelled }.flatMap { it.spots }.filter { it.code.length == code.length && it.to - it.from + 1 == code.length }
        return code.indices.all { i -> s.any { it.code[i] == code[i] && it.line.letters[it.from + i].p >= SURE } } }

    /** This code can be the same one, misread: where it differs from the pictures before, one of the two pictures gives the other letter a real chance. */
    fun mayBe(c: Spot): Boolean { val s = all.filter { it.labelled }.flatMap { it.spots }.filter { it.code.length == c.code.length && it.to - it.from + 1 == c.code.length }
        return c.to - c.from + 1 == c.code.length && s.isNotEmpty() && s.all { o -> c.code.indices.all { i -> c.code[i] == o.code[i] || ClosedList.instead(c, i, o.code[i]) >= CHANCE || ClosedList.instead(o, i, c.code[i]) >= CHANCE } } }

    /** All print that was read by now. */
    val text get() = words.joinToString(" ")
    /** What was read of the expiry by now. */
    val exp get() = agreed(all.map { it.exp })
    /** The expiry was read beside the batch, or twice after it. Before that it could still come from the pack that was in view earlier. */
    val expSure: Boolean get() { val e = exp; val from = all.indexOfFirst { it.labelled }
        return e.isNotEmpty() && (all.any { it.labelled && it.exp == e } || (from >= 0 && all.drop(from).count { it.exp == e } >= 2)) }
    /** Words that tell one medicine from another. */
    val telling get() = Names.telling(text)

    /** How many pictures showed this very code beside its label. */
    fun sameCode(code: String) = all.sumOf { f -> (if (f.labelled && f.spots.any { Codes.fold(it.code) == Codes.fold(code) }) (if (f.byCode) 2 else 1) else 0).toInt() }
    private fun printed(code: String) = all.count { f -> !f.byCode && f.labelled && f.spots.any { Codes.fold(it.code) == Codes.fold(code) } }
    /** The batch comes only from the square code, and no print was read that names it. */
    fun codeOnly(code: String) = codes > 0 && all.none { f -> !f.byCode && f.spots.any { Codes.fold(it.code) == Codes.fold(code) } }
    /** Two pictures show one batch in print, and the square code names another. */
    val clash: Boolean get() {
        val inside = all.firstOrNull { it.byCode }?.spots?.first()?.code ?: return false
        return printed(inside) == 0 && all.filter { !it.byCode && it.labelled }.flatMap { it.spots }.any { it.sure >= SURE && printed(it.code) >= 2 }
    }
    /** In no picture beside the label were all letters of this code more than a guess. */
    fun guessed(code: String) = all.none { f -> f.labelled && f.spots.any { Codes.fold(it.code) == Codes.fold(code) && it.sure >= WEAK } }
    /** Every letter of the code was read without doubt in one of the pictures. */
    fun sure(code: String) = all.any { f -> f.spots.any { it.code == code && it.sure >= SURE } }

    companion object {
        /** Below this a letter is a guess. */ const val WEAK = 0.6f
        const val SURE = 0.9f; private const val CHANCE = 0.1f
        internal fun far(a: String, b: String): Boolean { val x = Codes.fold(a); val y = Codes.fold(b); return x !in y && y !in x && Compare.lines(x, y).count { it.first != it.second } > maxOf(2, maxOf(x.length, y.length) / 2) }

        /** What most pictures read. If the second reading has more than half as many votes, nobody knows, and it counts as not read. */
        fun agreed(read: List<String>): String {
            val v = read.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            return if (v.isEmpty() || (v.size > 1 && v[1].value * 2 > v[0].value)) "" else v[0].key
        }
    }
}

/** One scan. It always ends: with an answer, or with one instruction, never later than [limitMs]. */
class Scan(private val rows: List<Row>, frames: Frames = Frames(), private val limitMs: Long = LIMIT, private val points: Points = Points.learned,
           private val clock: () -> Long = ::clockMs) {
    /** What was seen so far. The next scan of the same pack may go on from here. */
    var frames = frames; private set
    private val signs = Medicine.of(rows); private val began = clock(); private var last = ""; private var used = 0; private var trouble: Hint? = null
    val left get() = limitMs - (clock() - began)
    private val ms get() = clock() - began
    /** A blurred picture may be left out, but only in the first moments. */
    fun waits() = used == 0 && ms < 500

    /** [codes] are the texts of QR, DataMatrix and bar codes in the same picture. */
    fun add(page: Page, sight: Sight, codes: List<String> = emptyList()): Step {
        val f = Pick.fields(page.lines); take(f, page, sight, codes)
        if (frames.hasBatch && (f.spots.isNotEmpty() || frames.codes > 0)) {
            if (frames.clash) return Step.Tell(Hint.CLASH, ms)
            val pack = frames.pack(); val v = decide(pack)
            val now = v.answer.name + v.best?.row?.id
            if (v.answer != Answer.NEAR && believed(v) && (clear(v) || (now == last && known(v, pack)))) return done(v, pack)
            last = now
        }
        return if (left <= 0 || used >= MOST) end() else Step.Going
    }

    /** Puts one picture into the memory. True when it shows another pack than before: then the memory starts again with this picture. */
    internal fun take(f: Fields, page: Page, sight: Sight, codes: List<String>): Boolean {
        used++
        val other = !frames.add(f)
        if (other) { frames = Frames(); frames.add(f); last = "" }
        codes.firstNotNullOfOrNull(PackCode::read)?.let { c -> if (frames.codes == 0) frames.add(c) }
        trouble = when { sight.dark -> Hint.LIGHT; sight.glare -> Hint.GLARE; page.boxes.size < 2 -> if (sight.blur) Hint.STILL else Hint.CLOSER; sight.blur -> Hint.STILL; else -> where(f.text) }
        return other
    }
    /** Without a sign of a medicine the only help is: show a medicine. */
    internal val problem get() = trouble?.takeIf { it == Hint.LIGHT || it == Hint.GLARE || it == Hint.STILL || it == Hint.FLAP || frames.labelled || sign } ?: if (sign) null else Hint.MEDICINE
    /** The print shows a sign of a medicine. Once seen it stays true for this pack. */
    internal val sign: Boolean get() = signs.sign(frames.text)

    /** Something may be said only about a medicine, and only when its batch stands beside its label. Two things can stand in for that, because no other thing has them by chance:
     *  the same code and expiry as in the list, or the same code and name. Without a label the code, the expiry and the name or maker must all agree. */
    internal fun believed(v: Verdict): Boolean { val s = v.best
        if (v.answer != Answer.NOT_LISTED && s != null) {
            if (frames.labelled && s.name == Word.FOUND) return true // the name of a listed medicine is a sign of a medicine, also when one letter of the batch is in doubt
            val same = s.code == Code.EXACT || s.code == Code.ALIKE; if (frames.labelled && same && s.exp == Date.SAME) return true
            if (same && s.exp == Date.SAME && (s.name == Word.FOUND || s.maker == Word.FOUND && Rule.size(s.row.fold) != "short")) return true }
        return frames.labelled && sign }

    /** The time is over, or the camera sent nothing. */
    fun end(): Step {
        if (!frames.hasBatch) return Step.Tell(problem ?: Hint.CLOSER, ms)
        val pack = frames.pack()
        return done(decide(pack), pack)
    }

    /** A square code can be copied onto any pack. For a match, the print must agree: its batch, the medicine or the maker. */
    internal fun decide(pack: Pack): Verdict {
        var v = Rule.decide(pack, rows, frames.eye, points)
        // Only the expiry speaks against a listed batch, and it may belong to the pack before this one: then it is not used.
        if (v.answer == Answer.NOT_LISTED && pack.exp.isNotEmpty() && !frames.expSure) Rule.decide(Pack(pack.batches, "", pack.text, pack.read), rows, frames.eye, points).let { if (it.answer != Answer.NOT_LISTED) v = if (it.answer == Answer.MATCH) Verdict(Answer.NEAR, it.best, it.others) else it }
        val s = v.best
        return if (v.answer == Answer.MATCH && s!!.name != Word.FOUND && s.maker != Word.FOUND && frames.codeOnly(s.read)) Verdict(Answer.NEAR, s, v.others) else v
    }

    /** One picture is enough for a match when every letter is sure and the date and the medicine or maker agree as well. */
    internal fun clear(v: Verdict) = v.answer == Answer.MATCH && v.best!!.let { it.code == Code.EXACT && it.exp == Date.SAME && (it.name == Word.FOUND || it.maker == Word.FOUND) && frames.sure(it.read) }

    /** "Not listed" from one unsure picture could hide a failed medicine: two pictures must show the same batch beside its label.
     *  Or three pictures agree letter by letter, each letter was sure at least once, and no other code comes near. */
    internal fun known(v: Verdict, pack: Pack) = v.answer != Answer.NOT_LISTED || pack.batches.firstOrNull()?.let { (frames.sameCode(it) >= 2 && (frames.sure(it) || it.count(Char::isLetterOrDigit) >= 3) && !frames.guessed(it)) || (pack.batches.size == 1 && it.count(Char::isLetterOrDigit) >= 4 && frames.votes(it) >= 3 && frames.everyLetter(it)) } == true

    private fun where(text: String) = when {
        Regex("REFER\\s*ON|(?:SEE|ON)\\s*(?:THE\\s*)?(?:FLAP|CRIMP|BOTTOM|TOP)").containsMatchIn(text.uppercase()) -> Hint.FLAP
        text.length > 60 -> Hint.TURN // plenty was read, but no batch: it is on another side
        else -> Hint.SHOW_BATCH
    }

    private fun done(v: Verdict, pack: Pack) = if (v.answer == Answer.UNREAD) Step.Tell(Hint.SHOW_BATCH, ms) else if (!known(v, pack)) Step.Tell(if (frames.labelled) Hint.AGAIN else problem ?: Hint.SHOW_BATCH, ms) else if (!believed(v)) Step.Tell(if (frames.labelled) Hint.NAME else problem ?: Hint.SHOW_BATCH, ms) else Step.Done(v, pack, ask(v, points), ms, used)

    companion object {
        const val LIMIT = 3000L
        const val MOST = 5

        /** The next best look: which missing fact could change this answer most? Null when none could. */
        fun ask(v: Verdict, p: Points = Points.learned): Ask? {
            val s = v.best
            if (v.answer != Answer.NEAR || s == null) return null
            if (s.exp == Date.DIFFERENT && Rule.mustAsk(s)) return Ask.EXPIRY // read it again
            val now = Rule.judge(s, p)
            if (now == Answer.MATCH) return Ask.NAME // only the square code was read so far
            class Try(val ask: Ask, yes: Scored, no: Scored, val swing: Double) { val changes = listOf(yes, no).count { Rule.judge(it, p) != now } }
            val tries = ArrayList<Try>()
            fun e(d: Date) = s.with(exp = d, expPoints = p.exp.getValue(d))
            fun n(w: Word) = s.with(name = w, namePoints = p.name.getValue(w))
            fun m(w: Word) = s.with(maker = w, makerPoints = p.maker.getValue(w))
            if (s.exp == Date.MISSING && s.row.exp.isNotEmpty()) tries += Try(Ask.EXPIRY, e(Date.SAME), e(Date.DIFFERENT), p.exp.getValue(Date.SAME) - p.exp.getValue(Date.DIFFERENT))
            if (s.name != Word.FOUND) tries += Try(Ask.NAME, n(Word.FOUND), n(Word.OTHER), p.name.getValue(Word.FOUND) - p.name.getValue(Word.OTHER))
            if (s.maker != Word.FOUND) tries += Try(Ask.MAKER, m(Word.FOUND), m(Word.OTHER), p.maker.getValue(Word.FOUND) - p.maker.getValue(Word.OTHER))
            return tries.filter { it.changes > 0 }.maxWithOrNull(compareBy({ it.changes }, { it.swing }))?.ask ?: if (s.code != Code.EXACT) Ask.CLOSER else null
        }
    }
}
