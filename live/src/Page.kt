@file:OptIn(kotlin.js.ExperimentalJsExport::class, kotlinx.coroutines.DelicateCoroutinesApi::class)
package drugsafe.page

import drugsafe.brain.*
import drugsafe.reader.*
import kotlin.js.Promise
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.await
import kotlinx.coroutines.promise

private fun of(vararg all: Pair<String, Any?>): dynamic { val o = js("({})"); for ((k, v) in all) o[k] = v; return o }
private fun row(r: Row) = of("id" to r.id, "batch" to r.batch, "product" to r.product, "brand" to r.brand, "maker" to r.maker, "mfg" to r.mfg, "exp" to r.exp, "reason" to r.reason, "group" to r.group, "kind" to r.kind, "month" to r.months.last(), "lab" to r.lab)
private fun fact(f: Fact) = of("en" to f.en, "ta" to f.draft("ta"), "hi" to f.draft("hi"), "source" to Care.sources[f.source], "link" to Care.page(f.source))
private fun frame(q: Quad, x: Float = 0f, y: Float = 0f): Any = arrayOf(Array(4) { q.x[it] + x }, Array(4) { q.y[it] + y })
private fun danger(w: Warning): Any = of("danger" to w.danger.name, "what" to w.what, "age" to w.age, "strict" to w.strict, "source" to w.source.name, "link" to w.source.url, "row" to w.row?.let(::row), "other" to w.other?.let { Note.name(it, w.otherRow) },
    "word" to of("en" to sub(w, "en"), "ta" to sub(w, "ta"), "hi" to sub(w, "hi")))
/** The name in this language, with the English one beside it, because that is what the pack says. */
private fun named(name: String, lang: String): String { val en = name.replaceFirstChar(Char::uppercase); val own = Substance.word(name, lang); return if (own == null) en else "$own ($en)" }
private fun sub(w: Warning, lang: String) = if (w.danger == Danger.TWICE) named(w.what, lang) else w.what
private fun pairs(all: List<Pair<String, List<String>>>) = all.map { arrayOf(it.first, it.second.toTypedArray()) }.toTypedArray()
private fun said(v: Verdict, batch: String, exp: String, ask: Ask?) = of("answer" to v.answer.name, "batch" to batch, "exp" to exp, "ask" to ask?.name, "row" to v.best?.row?.let(::row))

/** The app's own code behind the live page: the same lists, the same reading, the same rule. Only the camera and the screen are the page's own.
 *  [run] asks a model: "find" or "spell", the numbers, and their width and height. */
@JsExport
class Engine(manifest: ByteArray, file: (String) -> ByteArray, private val run: (String, FloatArray, Int, Int) -> Promise<FloatArray>) {
    private val official = Lists.open(manifest, file = file)
    private val search = Search(official.rows)
    private var live = Live(official.rows, stay = true)
    /** The last answer about one pack, in case the person keeps it. */
    private var last: Step.Done? = null; private var until = ""; private var called = ""
    private var stock = emptyList<Found>()
    /** The medicine box of this page. It lives here and nowhere else, and is gone when the page is closed. */
    private var kept = emptyList<Kept>()
    /** Every pack on the page has its own number, also when two look the same. */
    private val numbers = HashMap<Kept, Int>(); private fun number(k: Kept) = numbers.getOrPut(k) { numbers.size }.toString()
    private var round: Round? = null
    private var lines = emptyList<Billed>()
    /** The lists as they were one month ago. */
    private val before by lazy { official.rows.filter { r -> r.months.any { it < official.month } } }
    val monthBefore get() = before.maxOf { r -> r.months.filter { it < official.month }.max() }
    val month get() = official.month
    val size get() = official.rows.size

    /** Dots as a browser gives them: red, green, blue, see-through. */
    private fun picture(dots: ByteArray, w: Int, h: Int) = Picture(w, h, IntArray(w * h) { val i = it * 4; (255 shl 24) or ((dots[i].toInt() and 255) shl 16) or ((dots[i + 1].toInt() and 255) shl 8) or (dots[i + 2].toInt() and 255) })

    private suspend fun read(p: Picture, limitMs: Long, most: Int, side: Int): Page {
        val t0 = clockMs(); val none = Page(emptyList(), emptyList(), false, Times(0, 0, 0)); val s = Reading.sheet(p, side) ?: return none
        val boxes = Reading.found(run("find", s.x, s.wide, s.tall).await(), s, p, Reading.INK, Reading.SURE, Reading.SPREAD, Reading.GAP); val t1 = clockMs()
        var whole = true
        val lines = Reading.lines(Reading.order(boxes, most), Pick::cut) { quads -> quads.map { q ->
            if (clockMs() - t0 > limitMs) { whole = false; null } else { val x = Reading.strip(p, q); Reading.decode(run("spell", x.x, x.wide, x.tall).await(), q) } } }
        return Reading.page(lines, boxes, whole, Times(t1 - t0, clockMs() - t1, clockMs() - t0), p)
    }

    /** One camera picture into the scan that never ends. As in the app, the answer stays, and for two more seconds it can only become stronger. Nothing comes back for a blurred picture. */
    fun look(dots: ByteArray, w: Int, h: Int, codes: Array<String>): Promise<dynamic> = GlobalScope.promise {
        val r = round; val l = r?.live ?: live; val p = picture(dots, w, h); val sight = look(p)
        if (r == null && l.rests) return@promise of("rests" to true); if (l.skips(sight)) return@promise null
        val part = l.area; val c = part.cut(p); val x = (part.left * p.width).toInt().toFloat(); val y = (part.top * p.height).toInt().toFloat()
        val page = read(c, 9_000, l.lines, l.side(c))
        if (r !== round || r == null && l !== live) return@promise null // the person went on while this picture was being read
        val n = r?.add(page, sight, codes.toList()) ?: l.add(page, sight, codes.toList()); val d = n.done; if (r == null && d != null) { last = d; until = n.exp; called = "" }
        of("batch" to n.batch, "exp" to n.exp, "hint" to n.hint?.name, "ask" to n.ask?.name, "choose" to n.choose, "marks" to Array(n.marks.size) { frame(n.marks[it], x, y) }, "ms" to page.times.all.toInt(), "calm" to l.calm, "packs" to (r?.soFar?.size ?: 0), "again" to (r?.again == true),
            "done" to d?.let { said(it.verdict, it.pack.batches.firstOrNull() ?: "", n.exp, it.ask) })
    }
    fun next() { round = null; live = Live(official.rows, stay = true); last = null }
    /** The person wants to show the missing fact of a near match. */
    fun more() { live.more() }
    /** The pack of the last answer goes into the box, with what the camera said about it. */
    fun hold(today: String) { last?.let { d -> kept = Round.join(kept, listOf(Kept(called, d.pack.batches.first(), until, d.pack.text, today, d.pack.contents, d.verdict.answer, d.verdict.best?.row?.takeIf { d.verdict.answer != Answer.NOT_LISTED }?.id ?: ""))) } }

    /** Pack after pack, without a button between them. */
    fun start(today: String, old: Boolean) { round = Round(if (old) before else official.rows, today = today) }
    /** The person is ready: what was shown goes into the box. */
    fun ready(): Int { val n = round?.finish().orEmpty(); round = null; kept = Round.join(kept, n); return n.size }
    fun drop(id: String) { kept = kept.filter { number(it) != id } }
    /** A person corrects a pack. What the camera said stays. Gives the word for what cannot be right, or nothing. */
    fun edit(id: String, name: String, batch: String, exp: String, parts: String): String? { val k = kept.first { number(it) == id }; val day = Stock.day(exp.trim())
        if (Codes.fold(batch).isEmpty() || exp.isNotBlank() && day.isEmpty()) return "type_like"
        val inside = if (parts.trim() == written(k)) k.contents else Composition.read("contains $parts", typed = true); kept = kept.map { if (it === k) k.edit(name.trim(), batch.trim(), day, inside) else it }; return null }
    private fun written(k: Kept) = k.contents.parts.joinToString(", ") { "${it.name.replaceFirstChar(Char::uppercase)} ${it.amount}".trim() }
    /** The whole box against every rule. [old]: with the lists of one month ago. [child]: a child under 16 lives here, "" is not answered yet. */
    fun box(today: String, old: Boolean, child: String): Array<dynamic> = Box(if (old) before else official.rows).check(kept, today, child.ifEmpty { null }?.toBooleanStrict()).map { c -> val k = c.kept
        of("id" to number(k), "todo" to c.todo.name, "name" to Note.name(k, c.warnings.firstOrNull { it.danger == Danger.FAILED }?.row), "batch" to k.batch, "exp" to k.exp, "own" to k.name, "written" to written(k), "whole" to k.contents.whole, "warnings" to c.warnings.map(::danger).toTypedArray(),
            "parts" to of(*listOf("en", "ta", "hi").map { l -> l to k.contents.parts.joinToString(", ") { "${named(it.name, l)} ${it.amount}".trim() } }.toTypedArray())) }.toTypedArray()
    fun card(today: String): dynamic { val all = Box(official.rows).check(kept, today); return of("lines" to pairs(Note.box(all)), "from" to Note.sources(all).toTypedArray(), "text" to Note.text(all, official.month)) }
    fun forShop(id: String): dynamic { val k = kept.first { number(it) == id }; val r = Box(official.rows).check(listOf(k), "").first().warnings.firstOrNull { it.danger == Danger.FAILED }?.row ?: return null; val l = Note.shop(k, r); return of("lines" to pairs(l.map { it.first to listOf(it.second) }), "text" to Note.text(l)) }

    /** One photo of a pharmacy bill, read twice. */
    fun bill(dots: ByteArray, w: Int, h: Int): Promise<dynamic> = GlobalScope.promise { val p = picture(dots, w, h); val (a, b) = Bill.LOOKS.map { read(p, Bill.LIMIT, Bill.LINES, it) }; lines = Bill.read(a, b)
        lines.map { of("name" to it.name, "batch" to it.batch, "exp" to it.exp, "sure" to it.sure) }.toTypedArray() }
    /** Only the lines that a person has ticked. */
    fun keep(chosen: Array<Int>, today: String): Int { kept = Round.join(kept, chosen.map { lines[it] }.map { Kept(it.name, it.batch, it.exp, "", today) }); return chosen.size }

    private val paper by lazy { Paper(official.rows) }
    private fun words(name: String) = of("en" to name, "ta" to Substance.word(name, "ta")?.let { "$it ($name)" }, "hi" to Substance.word(name, "hi")?.let { "$it ($name)" })
    /** One photo of a prescription: where its lines are. The person reads them. */
    fun sheet(dots: ByteArray, w: Int, h: Int): Promise<dynamic> = GlobalScope.promise { Paper.spots(read(picture(dots, w, h), Paper.LIMIT * 3, Paper.LINES, Paper.SIDE)).map { of("left" to it.left, "top" to it.top, "right" to it.right, "bottom" to it.bottom, "maybe" to it.maybe.map(::words).toTypedArray()) }.toTypedArray() }
    fun names(typed: String): Array<dynamic> = paper.names(typed).map(::words).toTypedArray()
    /** The lines as the person wrote them, compared with the box of this page. */
    fun asks(lines: Array<dynamic>, today: String): dynamic { val all = paper.check(lines.map { Written("${it.name}", "${it.dose}", it.unread == true) }, kept, today)
        return of("lines" to all.map { t -> of("name" to t.line.name, "dose" to t.line.dose, "unread" to t.line.unread, "known" to t.known, "doses" to t.doses.map(::word).toTypedArray(), "official" to t.doses.all { it.official }, "alike" to t.alike.toTypedArray(), "have" to t.have.name, "pack" to (t.pack?.let { Note.name(it) } ?: ""), "warnings" to t.warnings.map(::danger).toTypedArray()) }.toTypedArray(),
            "card" to pairs(Paper.card(all)), "from" to "${Paper.source.name}, read on ${Paper.source.read}: ${Paper.source.url}") }
    private fun word(d: Dose) = when (d) { Dose.NEEDED, Dose.SOS -> "d_needed"; else -> "d_" + d.name.lowercase() }

    /** One photo, looked at up to three times. */
    fun photo(dots: ByteArray, w: Int, h: Int, codes: Array<String>, limitMs: Int): Promise<dynamic> = GlobalScope.promise {
        val p = picture(dots, w, h); val t = clockMs()
        val step = Still.check(official.rows, look(p), codes.toList(), limitMs.toLong()) { left, lines, side -> read(p, left, lines, side) }
        val say = when (step) { is Step.Done -> { last = step; until = step.pack.exp; called = ""; said(step.verdict, step.pack.batches.firstOrNull() ?: "", step.pack.exp, step.ask) }; is Step.Tell -> of("answer" to "UNREAD", "hint" to step.hint.name); else -> of("answer" to "UNREAD") }
        say.ms = (clockMs() - t).toInt(); say
    }

    fun typed(batch: String, name: String, exp: String): dynamic { val p = Pack(listOf(batch.trim()), Stock.day(exp), name); val v = Rule.decide(p, official.rows); last = Step.Done(v, p, null, 0, 0); until = p.exp; called = name.trim(); return said(v, batch.trim(), p.exp, null) }
    fun find(text: String): Array<dynamic> = search.find(text).map(::row).toTypedArray()
    fun newest(): Array<dynamic> = search.month(official.month).map(::row).toTypedArray()

    /** A shop's file. Gives the listed lines and those to look at again, or why the file cannot be read. */
    fun stock(file: ByteArray, today: String): dynamic = try {
        val items = Stock.read(file); stock = Stock.check(items, official.rows, today); val telling = stock.filter { it.answer == Answer.MATCH || it.answer == Answer.NEAR }.sortedBy { it.answer }
        of("lines" to items.size, "unread" to stock.count { it.unread }, "found" to telling.map { of("answer" to it.answer.name, "name" to it.item.name, "batch" to it.item.batch, "exp" to it.item.exp, "from" to it.item.from, "quantity" to it.item.quantity, "row" to it.row?.let(::row)) }.toTypedArray(), "note" to Stock.note(stock))
    } catch (e: BadStock) { of("why" to e.why.name) }

    /** What to do after it was taken, and the card for the doctor. Every sentence has its official page. */
    fun care(id: String, taken: String): dynamic { val r = official.rows.first { it.id == id }; val c = Care.of(r.group)
        return of("now" to c.now, "say" to fact(c.say), "signs" to (c.signs + Care.always).map(::fact).toTypedArray(), "card" to Care.card(r, taken).map { arrayOf(it.first, it.second) }.toTypedArray(),
            "emergency" to Care.call("emergency").number, "ambulance" to Care.call("ambulance").number, "poison" to Care.call("poison").number, "report" to Care.call("report").number) }
}
