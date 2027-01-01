package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Quad
import drugsafe.reader.Sight
import drugsafe.reader.clockMs

/** What the scanner knows about the pack in view at this moment. [marks] are the lines that hold the batch and the dates. */
class Now(val batch: String = "", val exp: String = "", val done: Step.Done? = null, val hint: Hint? = null, val marks: List<Quad> = emptyList())

/** One scan without an end. It keeps what it has read while the pack moves, turns or leaves the view, and gives the answer as soon as it is known.
 *  It never asks for something it has already read. The memory starts again only when another pack is in view.
 *  After [limitMs] without an answer there is one instruction, so nobody waits for nothing. */
class Live(private val rows: List<Row>, private val limitMs: Long = Scan.LIMIT, private val clock: () -> Long = ::clockMs) {
    private var scan = Scan(rows, clock = clock); private var now = Now()
    private var began = clock(); private var moved = began; private var printed = began; private var last = ""; private var held = 0; private var since = 0L; private var strange = 0; private var away = false; private var turn = ""; private var plain = false; private var rival = ""; private var named = false; private var pictures = 0

    /** Everything needed is known: the next pictures only have to notice another pack. */
    val calm get() = now.done != null && now.exp.isNotEmpty() && now.done?.ask == null
    /** The last picture was full of print and showed no batch: the next one is read finer and with more lines ([CLOSER]). Every second picture stays a fast one. */
    var closer = false; private set
    /** A listed pack is on the screen. */
    val warned get() = now.done?.verdict?.answer == Answer.MATCH
    /** Blurred pictures are left out, but never for longer than a moment. */
    fun skips(sight: Sight) = sight.blur && clock() - printed < 600

    fun forget() { scan = Scan(rows, clock = clock); now = Now(); last = ""; held = 0; strange = 0; away = false; turn = ""; rival = ""; named = false; pictures = 0; began = clock(); moved = began; printed = began }

    fun add(page: Page, sight: Sight, codes: List<String> = emptyList()): Now {
        closer = !closer && page.boxes.size > CROWD && !scan.frames.labelled && Pick.fields(page.lines).spots.isEmpty()
        val t = clock(); val f = Pick.fields(page.lines); val match = now.done?.takeIf { it.verdict.answer == Answer.MATCH }
        if (match != null) return now // a warning stays until the person goes on
        val gap = t - printed
        if (page.lines.isEmpty()) { // nothing to read. Without a batch the memory is kept for some seconds, an answer stays.
            if (gap > KEEP && now.done == null) { val b = began; forget(); began = b }
            scan.take(f, page, sight, codes); return show(emptyList(), t)
        }
        val before = strange; if (changed(f) || other(f, gap)) forget()
        printed = t; pictures++
        if (strange > before) return hold() // perhaps another pack: what it says is not mixed in
        if (next(f)) forget() else if (turn.isNotEmpty() && plain) return hold()
        if (scan.take(f, page, sight, codes)) { val keep = scan.frames; forget(); scan = Scan(rows, keep, clock = clock); pictures = 1 }
        if (scan.frames.doubt) return hold()
        return show(f.spots.filter { f.labelled }.map { it.line.quad } + page.lines.filter { Pick.dates(it.text).isNotEmpty() }.map { it.quad }, t)
    }

    /** Something in view does not fit the pack in memory. "Not listed" must not stand beside another pack, so it goes at once and comes back
     *  when the pack does. A near match is a warning: it stays until the other pack is certain. */
    private fun hold(): Now = Now(now.batch, now.exp, now.done?.takeIf { it.verdict.answer == Answer.NEAR }, now.hint).also { if (it.done == null) last = ""; now = it }

    /** Quite another batch was read twice, and at least once beside its label. The label is often lost in one picture and there in the next. */
    private fun changed(f: Fields): Boolean {
        if (now.batch.isEmpty() || f.spots.isEmpty()) return false
        if (f.spots.any { !Frames.far(it.code, now.batch) }) { rival = ""; named = false; return false }
        val label = named || f.labelled
        if (rival.isNotEmpty() && label && f.spots.any { s -> s.code.length >= 4 && Codes.edits(Codes.fold(s.code), Codes.fold(rival)) <= maxOf(s.code.length, rival.length) / 3 }) return true
        if (f.labelled || !named) { rival = f.spots.first().code; named = f.labelled }
        return false
    }

    /** Packs of one maker often have batches that are almost alike. When the same other batch is read twice in a row it is the next pack, not a misread letter.
     *  A batch that is quite another one is noticed by the memory itself, at once. */
    private fun next(f: Fields): Boolean {
        plain = false // only a picture that shows the other batch itself is held back
        val c = f.spots.firstOrNull()?.takeIf { f.labelled } ?: return false
        val new = Codes.fold(c.code); val old = Codes.fold(now.batch)
        if (old.isEmpty() || new == old || new in old || old in new || Frames.far(new, old)) { turn = ""; return false }
        if (new == turn) return true
        turn = new; plain = c.sure >= Frames.SURE || Codes.edits(new, old) > 1
        return false
    }

    /** Another pack whose batch is not read yet: many words, and none of them was seen before, or quite another expiry. The other side of the same pack can look like that too,
     *  so it takes three pictures in a row, or two when the view was empty in between. */
    private fun other(f: Fields, gap: Long): Boolean {
        val old = scan.frames.telling.filter { it !in EVERY }; val new = Names.telling(f.text).filter { it !in EVERY }
        val far = !f.labelled && (Rule.date(f.exp, now.exp) == Date.DIFFERENT || old.size >= (if (away || gap > 1500) 1 else 2) && new.size >= 3 && new.none { w -> old.any { Names.same(w, it) } })
        if (far) { strange++; away = away || gap > 1500 } else { strange = 0; away = false }
        return strange >= if (away) 2 else 3
    }

    private fun show(marks: List<Quad>, t: Long): Now {
        val fr = scan.frames; var done = now.done; var batch = ""
        if (fr.clash) return Now(now.batch, fr.exp, null, Hint.CLASH, marks).also { now = it }
        if (fr.hasBatch) {
            val pack = fr.pack(); val v = scan.decide(pack); if (fr.labelled) batch = pack.batches.firstOrNull() ?: ""
            val key = v.answer.name + v.best?.row?.id; if (key == last) held++ else { last = key; held = 1; since = t }
            val say = when (v.answer) {
                Answer.MATCH -> scan.clear(v) || held > 1
                Answer.NEAR -> held > 1 && t - since >= 700 || t - began >= limitMs // the next picture often settles it
                Answer.NOT_LISTED -> scan.known(v, pack)
                Answer.UNREAD -> false
            }
            if (say) { batch = v.best?.read?.takeIf { v.answer != Answer.NOT_LISTED } ?: batch; done = Step.Done(v, Pack(listOf(batch) + (pack.batches - batch), pack.exp, pack.text), Scan.ask(v), t - began, pictures) }
        }
        if (batch != now.batch || fr.exp != now.exp) moved = t // something new was read: that is progress, no instruction needed
        val hint = if (done != null) null else if (t - (if (batch.isEmpty()) began else maxOf(began, moved)) < limitMs) now.hint else if (batch.isNotEmpty()) (scan.problem?.takeIf { it in HELP } ?: Hint.STILL) else scan.problem ?: Hint.SHOW_BATCH
        return Now(batch, fr.exp, done, hint, marks).also { now = it }
    }

    companion object {
        /** Longest side of the picture, and most lines, for the closer look. */
        const val SIDE = 960; const val LINES = 60; private const val CROWD = 12
        /** Words that stand on every pack say nothing about which pack it is. */
        private val EVERY = ("marketed store stored below temperature exceeding protect protected light moisture from dosage directed physician keep reach children batch expiry date price retail inclusive taxes " +
            "each contains composition uncoated excipients medical practitioner registered prescription caution warning schedule sold without read label before leaflet place cool dark licence trade mark print test medicine bythe").split(' ').toSet()
        private const val KEEP = 8_000L // long enough to turn a pack over
        private val HELP = setOf(Hint.LIGHT, Hint.GLARE, Hint.STILL, Hint.CLOSER)
    }
}
