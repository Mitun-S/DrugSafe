package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Sight
import kotlin.math.ln

/** What the person should do to help the camera. */
enum class Hint { LIGHT, GLARE, STILL, CLOSER, SHOW_BATCH }

/** The one fact that would settle a "near match". */
enum class Ask { EXPIRY, NAME, MAKER, CLOSER }

sealed class Step {
    /** Keep looking. */ object Going : Step()
    class Done(val verdict: Verdict, val pack: Pack, val ask: Ask?, val ms: Long, val frames: Int) : Step()
    /** The time is over and no batch was read: one instruction. */ class Tell(val hint: Hint, val ms: Long) : Step()
}

/** Many pictures of one pack, one answer. Pictures of the same pack repeat the same mistakes, so what they say is averaged and never added up. */
class Frames {
    private val all = ArrayList<Fields>()
    val size get() = all.size

    /** False when this picture shows another pack. */
    fun add(f: Fields): Boolean {
        val now = pack().batches.firstOrNull()
        if (now != null && f.labelled && f.spots.all { far(it.code, now) }) return false
        all += f
        return true
    }

    private fun seen(): List<Fields> = all.filter { it.labelled }.ifEmpty { all.filter { it.spots.isNotEmpty() } }
    val hasBatch get() = seen().isNotEmpty()

    /** How well a code fits the pictures, on average. One hopeless picture can pull it down only so far. */
    private fun fits(code: String): Double {
        val s = seen()
        return if (s.isEmpty()) 0.0 else s.sumOf { f -> maxOf(-8.0, f.spots.maxOf { if (it.code == code) 0.0 else ClosedList.fit(it, code) }) } / s.size
    }
    val eye: Eye? get() = if (hasBatch) { read, listed -> fits(listed) - fits(read) } else null

    fun pack(): Pack {
        val codes = seen().flatMap { f -> f.spots.map { it.code } }.distinct().map { it to fits(it) }.sortedByDescending { it.second }
        val good = codes.filter { it.second >= codes[0].second + Rule.CLOSE }.take(6).map { it.first }
        return Pack(good, agreed(all.map { it.exp }), all.flatMap { it.text.split(' ') }.distinct().joinToString(" "))
    }

    companion object {
        private fun far(a: String, b: String): Boolean { val x = Codes.fold(a); val y = Codes.fold(b); return Codes.edits(x, y) > 2 && x !in y && y !in x }

        /** What most pictures read. If the second reading has more than half as many votes, nobody knows, and it counts as not read. */
        fun agreed(read: List<String>): String {
            val v = read.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            return if (v.isEmpty() || (v.size > 1 && v[1].value * 2 > v[0].value)) "" else v[0].key
        }
    }
}

/** One scan. It always ends: with an answer, or with one instruction, never later than [limitMs]. */
class Scan(private val rows: List<Row>, private var frames: Frames = Frames(), private val limitMs: Long = LIMIT, private val points: Points = Points.learned,
           private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val began = clock(); private var last = ""; private var used = 0; private var trouble: Hint? = null
    val left get() = limitMs - (clock() - began)
    private val ms get() = clock() - began

    fun add(page: Page, sight: Sight): Step {
        used++
        val f = Pick.fields(page.lines)
        if (!frames.add(f)) { frames = Frames(); frames.add(f); last = "" }
        trouble = when { sight.dark -> Hint.LIGHT; sight.glare -> Hint.GLARE; page.boxes.size < 2 -> if (sight.blur) Hint.STILL else Hint.CLOSER; sight.blur -> Hint.STILL; else -> Hint.SHOW_BATCH }
        if (frames.hasBatch && f.spots.isNotEmpty()) {
            val pack = frames.pack(); val v = Rule.decide(pack, rows, frames.eye, points)
            val now = v.answer.name + v.best?.row?.id
            if ((now == last && v.answer != Answer.NEAR) || used >= MOST) return done(v, pack)
            last = now
        }
        return if (left <= 0) end() else Step.Going
    }

    /** The time is over, or the camera sent nothing. */
    fun end(): Step {
        if (!frames.hasBatch) return Step.Tell(trouble ?: Hint.CLOSER, ms)
        val pack = frames.pack()
        return done(Rule.decide(pack, rows, frames.eye, points), pack)
    }

    private fun done(v: Verdict, pack: Pack) = if (v.answer == Answer.UNREAD) Step.Tell(Hint.SHOW_BATCH, ms) else Step.Done(v, pack, ask(v, points), ms, used)

    companion object {
        const val LIMIT = 3000L
        const val MOST = 5

        /** The next best look: which missing fact could change this answer most? Null when none could. */
        fun ask(v: Verdict, p: Points = Points.learned): Ask? {
            val s = v.best
            if (v.answer != Answer.NEAR || s == null) return null
            if (s.exp == Date.DIFFERENT && Rule.mustAsk(s)) return Ask.EXPIRY // read it again
            val now = Rule.judge(s, p)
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
