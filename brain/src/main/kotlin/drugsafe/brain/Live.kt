package drugsafe.brain

import drugsafe.reader.Area
import drugsafe.reader.Page
import drugsafe.reader.Picture
import drugsafe.reader.Quad
import drugsafe.reader.Reading
import drugsafe.reader.Sight
import drugsafe.reader.clockMs

/** What the scanner knows about the pack in view at this moment. [marks] are the lines that hold the batch and the dates. */
class Now(val batch: String = "", val exp: String = "", val done: Step.Done? = null, val hint: Hint? = null, val marks: List<Quad> = emptyList(),
          /** The one fact that is missing. It is asked for before "near match" is said. */ val ask: Ask? = null,
          /** Nothing came of it for a while: offer a photo or typing. */ val choose: Boolean = false)

/** Which part of the view the next picture shows, and how finely it is read: the middle, only the place of the batch, the middle very finely, or all of it. */
enum class Look { MIDDLE, NEAR, CLOSER, WHOLE }

/** Why a scan took as long as it did. Only counts and times: no batch, no name, so it can be sent to us. */
class Diary(private val start: Long) {
    var pictures = 0; var blurred = 0; var empty = 0; var unlabelled = 0; var undecided = 0; var held = 0; var turned = 0; var swapped = 0; var left = 0
    private var print = -1L; private var batch = -1L; private var answer = -1L
    internal fun saw(lines: Boolean, label: Boolean, t: Long) {
        pictures++
        if (!lines) empty++ else { if (print < 0) print = t - start; if (!label) unlabelled++ else if (batch < 0) batch = t - start }
    }
    internal fun answered(t: Long) { if (answer < 0) answer = t - start }
    /** From the first picture that shows the batch to the answer. Aiming is not in it. */
    val wait get() = if (answer < 0 || batch < 0) -1 else answer - batch
    override fun toString(): String {
        fun at(x: Long) = if (x < 0) "never" else "$x ms"
        return "print ${at(print)}, batch ${at(batch)}, answer ${at(answer)}; $pictures pictures: $empty empty, $unlabelled without a batch, $undecided undecided, $held held back; $blurred blurred left out; " +
            "memory cleared: $turned other words, $swapped other batch, $left nothing in view"
    }
}

/** One scan without an end. It keeps what it has read while the pack moves, turns or leaves the view, and gives the answer as soon as it is known.
 *  It never asks for something it has already read. The memory starts again only when another pack is in view.
 *  After [limitMs] without an answer there is one instruction, so nobody waits for nothing.
 *
 *  With [stay] the answer belongs to the person: only [forget] or [more] takes it away. For [QUIET] ms more pictures of the same pack are still weighed,
 *  and they can only make a warning stronger. Then the scan rests. A near match is not said before its missing fact was asked for. Without [stay] the next pack is noticed by itself: for shops, pack after pack. */
class Live(private val rows: List<Row>, private val limitMs: Long = Scan.LIMIT, private val stay: Boolean = false, private val middle: Area = Area.ALL, private val clock: () -> Long = ::clockMs) {
    private var scan = Scan(rows, clock = clock); private var now = Now()
    private var began = clock(); private var moved = began; private var printed = began; private var last = ""; private var held = 0; private var since = 0L; private var strange = 0; private var away = false; private var turn = ""; private var plain = false; private var rival = ""; private var named = false; private var pictures = 0
    private var answered = 0L; private var silent = began; private var asked: Ask? = null; private var nearAt = 0L
    var diary = Diary(began); private set
    /** A near match that still waits for its missing fact. When the pack goes away before that, [left] hears of it, so that no warning is lost on the way. */
    var open: Step.Done? = null; private set
    var left: (Step.Done) -> Unit = {}
    /** The ingredients of the pack in view, as far as they were read. */
    val contents get() = scan.frames.contents
    internal fun note(f: Fields) = scan.frames.note(f.text)

    internal val done get() = now.done
    /** Everything needed is known: the next pictures only have to notice another pack. */
    val calm get() = now.done != null && now.exp.isNotEmpty() && now.done?.ask == null
    /** How to take the next picture. Every second one without a batch is read finer or wider, so that nobody has to aim. */
    var look = Look.MIDDLE; private set
    /** The part of the view that the next picture shows. */
    var area = middle; private set
    private var nears = 0; private var turns = 0
    /** The last picture was full of print and showed no batch: the next one is read with more lines. */
    val closer get() = look == Look.CLOSER
    /** How many lines of the next picture are read at most. */
    val lines get() = when (look) { Look.NEAR -> 10; Look.CLOSER -> LINES; Look.WHOLE -> 40; Look.MIDDLE -> if (calm) 10 else 24 }
    /** The longest side on which print is looked for in [p], the picture of [area]. */
    fun side(p: Picture) = when (look) { Look.MIDDLE -> 640; Look.CLOSER -> SIDE; Look.WHOLE -> 800
        Look.NEAR -> Reading.nearSide(p, maxOf(p.width / area.wide * middle.wide, p.height / area.tall * middle.tall).toInt()) }
    /** A listed pack is on the screen. */
    val warned get() = now.done?.verdict?.answer == Answer.MATCH
    /** Nothing more to read until the person goes on. */
    val rests get() = warned || stay && now.done != null && clock() - answered > QUIET
    /** Blurred pictures are left out, but never for longer than a moment. */
    fun skips(sight: Sight) = (sight.blur && clock() - printed < 600).also { if (it) diary.blurred++ }

    /** The person goes on: another pack, or the same one from the start. */
    fun forget() { clear(); silent = began; diary = Diary(began) }

    /** The person wants to show the missing fact of a near match. What was read stays; without the fact the same answer comes back. */
    fun more(): Now { val d = now.done; if (d == null || warned) return now
        asked = d.ask; nearAt = clock(); last = ""; held = 0; moved = nearAt; silent = nearAt; return Now(now.batch, now.exp, ask = d.ask).also { now = it } }

    private fun clear() { open?.let { open = null; left(it) }; scan = Scan(rows, clock = clock); now = Now(); last = ""; held = 0; strange = 0; away = false; turn = ""; rival = ""; named = false; pictures = 0; asked = null; nearAt = 0; look = Look.MIDDLE; area = middle; nears = 0; began = clock(); moved = began; printed = began }

    fun add(page: Page, sight: Sight, codes: List<String> = emptyList()): Now = add(Pick.fields(page.lines), page, sight, codes)
    internal fun add(f: Fields, page: Page, sight: Sight, codes: List<String>): Now { return late(see(f, page, sight, codes)).also { plan(f, page) } }

    /** Print that never agrees with itself, or one thing after another, starts the memory again and again. The person's own clock goes on: after [GIVE_UP] there is always a way on. */
    private fun late(n: Now): Now { val t = clock(); if (n.done != null) silent = t
        if (n.done != null || n.ask == null && n.choose && n.hint != null || t - silent < if (n.ask != null) GIVE_UP * 2 else GIVE_UP) return n // a question has its own eight seconds
        return Now(n.batch, n.exp, null, if (n.ask != null) null else n.hint ?: scan.problem ?: Hint.SHOW_BATCH, n.marks, n.ask, true).also { now = it } }

    /** Once the batch is found, only its place is read again: that is faster and finer. After two such looks the whole pack is looked at once more, and also whenever something else is missing. */
    private fun plan(f: Fields, page: Page) {
        val was = look; val spot = if (f.labelled && now.done == null && scan.sign && nears < 2 && (now.ask == null || now.ask == Ask.EXPIRY || now.ask == Ask.CLOSER)) Area.around(places(f, page), page.wide, page.tall) else null
        nears = if (spot != null) nears + 1 else 0
        look = when {
            spot != null -> Look.NEAR
            f.labelled -> if (was == Look.WHOLE) was else Look.MIDDLE
            was != Look.MIDDLE || now.done != null -> Look.MIDDLE
            else -> { turns++; if (page.boxes.size > CROWD && !scan.frames.labelled && f.spots.isEmpty() && turns % 3 != 0) Look.CLOSER else Look.WHOLE }
        }
        area = when (look) { Look.NEAR -> area.inside(spot!!); Look.WHOLE -> Area.ALL; else -> middle }
    }
    private fun places(f: Fields, page: Page) = f.spots.filter { f.labelled }.map { it.line.quad } + page.lines.filter { Pick.dates(it.text).isNotEmpty() }.map { it.quad }

    private fun see(f: Fields, page: Page, sight: Sight, codes: List<String>): Now {
        val t = clock(); val match = now.done?.takeIf { it.verdict.answer == Answer.MATCH }
        if (match != null) return now // a warning stays until the person goes on
        diary.saw(page.lines.isNotEmpty(), f.labelled, t)
        if (stay && now.done != null) return quiet(f, page, sight, codes, t)
        val gap = if (asked != null) 0 else t - printed // a warning waits for its missing fact: an empty view does not wipe it out
        if (page.lines.isEmpty()) { // nothing to read. Without a batch the memory is kept for some seconds, an answer stays.
            if (gap > KEEP && now.done == null) { val b = began; clear(); began = b; diary.left++ }
            scan.take(f, page, sight, codes); return show(emptyList(), t)
        }
        val before = strange; if (changed(f)) { clear(); diary.swapped++ } else if (asked == null && other(f, gap)) { clear(); diary.turned++ }
        printed = t; pictures++
        if (strange > before) return hold() // perhaps another pack: what it says is not mixed in
        if (next(f)) { clear(); diary.swapped++ } else if (turn.isNotEmpty() && plain) return hold()
        if (scan.take(f, page, sight, codes)) { val keep = scan.frames; clear(); diary.swapped++; scan = Scan(rows, keep, clock = clock); pictures = 1 }
        if (scan.frames.doubt) return hold()
        return show(places(f, page), t)
    }

    /** After the answer: only a picture that shows this very batch counts. Another pack, or an empty view, changes nothing. */
    private fun quiet(f: Fields, page: Page, sight: Sight, codes: List<String>, t: Long): Now {
        val d = now.done!!; val c = f.spots.firstOrNull()?.takeIf { f.labelled } ?: return now
        if (t - answered > QUIET) return now
        val new = Codes.fold(c.code); val old = Codes.fold(d.pack.batches.first())
        if (new != old && (c.sure >= Frames.SURE || Codes.edits(new, old) > 1)) return now // surely read and different: that is another pack
        scan.take(f, page, sight, codes); val fr = scan.frames; val pack = fr.pack(); val v = scan.decide(pack)
        val key = v.answer.name + v.best?.row?.id; if (key == last) held++ else { last = key; held = 1 }
        val stronger = when (v.answer) { Answer.MATCH -> scan.clear(v) || held > 1; Answer.NEAR -> d.verdict.answer == Answer.NOT_LISTED && held > 1; else -> false }
        val fuller = v.answer == d.verdict.answer && v.best?.row?.id == d.verdict.best?.row?.id && d.pack.exp.isEmpty() && fr.exp.isNotEmpty()
        if (!stronger && !fuller) return now
        val batch = v.best?.read?.takeIf { v.answer != Answer.NOT_LISTED } ?: d.pack.batches.first()
        return Now(batch, fr.exp, Step.Done(v, Pack(listOf(batch) + (pack.batches - batch), pack.exp, pack.text, pack.read), Scan.ask(v), d.ms, pictures), null, now.marks).also { now = it }
    }

    /** Something in view does not fit the pack in memory. "Not listed" must not stand beside another pack, so it goes at once and comes back
     *  when the pack does. A near match is a warning: it stays until the other pack is certain. */
    private fun hold(): Now = Now(now.batch, now.exp, now.done?.takeIf { it.verdict.answer == Answer.NEAR }, now.hint, ask = now.ask).also { if (it.done == null) last = ""; now = it; diary.held++ }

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
        turn = new; plain = c.sure >= Frames.SURE || Codes.edits(new, old) > 1 && !scan.frames.mayBe(c)
        return false
    }

    /** Another pack whose batch is not read yet: many words, and none of them was seen before, or quite another expiry. The other side of the same pack can look like that too,
     *  so it takes three pictures in a row, or two when the view was empty in between. */
    private fun other(f: Fields, gap: Long): Boolean {
        val old = scan.frames.telling.filter { it !in EVERY }; val new = Names.telling(f.text).filter { it !in EVERY }
        val far = !f.labelled && (Rule.date(f.exp, now.exp) == Date.DIFFERENT || old.size >= (if (away || gap > 1500) 1 else 2) && new.size >= 3 && new.none { w -> old.any { Names.same(w, it) } })
        if (far) { strange++; away = away || gap > 1500 } else { strange = 0; away = false }
        // The other side of a pack has other words as well. Once its batch is read, turning it over must not wipe that out.
        return strange >= if (stay && now.batch.isNotEmpty()) 5 else if (away) 2 else 3
    }

    private fun show(marks: List<Quad>, t: Long): Now {
        val fr = scan.frames; var done = now.done; var batch = ""; var ask: Ask? = null; var nameless = false
        if (fr.clash) return Now(now.batch, fr.exp, null, Hint.CLASH, marks).also { now = it }
        if (fr.hasBatch) {
            val pack = fr.pack(); val v = scan.decide(pack); if (fr.labelled) batch = pack.batches.firstOrNull() ?: ""
            val key = v.answer.name + v.best?.row?.id; if (key == last) held++ else { last = key; held = 1; since = t }
            if (v.answer == Answer.NEAR && stay && done == null && scan.believed(v)) { ask = Scan.ask(v); if (nearAt == 0L) nearAt = t; if (ask != null) asked = ask }
            val say = scan.believed(v).also { nameless = !it && fr.labelled } && when (v.answer) {
                Answer.MATCH -> scan.clear(v) || held > 1
                Answer.NEAR -> if (ask != null) t - nearAt >= GIVE_UP else held > 1 && t - since >= 700 || t - began >= limitMs // the next picture often settles it
                Answer.NOT_LISTED -> scan.known(v, pack)
                Answer.UNREAD -> false
            }
            val doubt = v.answer == Answer.NEAR && !say && done == null && scan.believed(v)
            open = if (doubt) Step.Done(v, Pack(listOf(v.best!!.read) + (pack.batches - v.best.read), pack.exp, pack.text, pack.read), ask, t - began, pictures) else null
            if (say) { batch = v.best?.read?.takeIf { v.answer != Answer.NOT_LISTED } ?: batch; done = Step.Done(v, Pack(listOf(batch) + (pack.batches - batch), pack.exp, pack.text, pack.read), Scan.ask(v), t - began, pictures); if (now.done == null) { answered = t; asked = null; diary.answered(t) } } else if (fr.labelled) diary.undecided++
        }
        if (batch != now.batch || fr.exp != now.exp) moved = t // something new was read: that is progress, no instruction needed
        val wait = t - if (batch.isEmpty()) began else maxOf(began, moved)
        val hint = if (done != null || ask != null) null else if (nameless && pictures > 1) Hint.NAME else if (wait < limitMs) now.hint.takeIf { it != Hint.NAME } else if (batch.isNotEmpty()) (scan.problem?.takeIf { it in HELP } ?: Hint.STILL) else scan.problem ?: Hint.SHOW_BATCH
        return Now(batch, fr.exp, done, hint, marks, if (done == null) ask else null, done == null && ask == null && wait >= GIVE_UP).also { now = it }
    }

    companion object {
        /** Longest side of the picture, and most lines, for the closer look. */
        const val SIDE = 960; const val LINES = 60; private const val CROWD = 12
        /** Words that stand on every pack say nothing about which pack it is. */
        private val EVERY = ("marketed store stored below temperature exceeding protect protected light moisture from dosage directed physician keep reach children batch expiry date price retail inclusive taxes " +
            "each contains composition uncoated excipients medical practitioner registered prescription caution warning schedule sold without read label before leaflet place cool dark licence trade mark print test medicine bythe").split(' ').toSet()
        /** So long the scan goes on looking after the answer. */
        const val QUIET = 2_000L
        /** So long it waits for a missing fact, or for a batch, before the person is asked what to do. */
        const val GIVE_UP = 8_000L
        private const val KEEP = 8_000L // long enough to turn a pack over
        private val HELP = setOf(Hint.LIGHT, Hint.GLARE, Hint.STILL, Hint.CLOSER)
    }
}
