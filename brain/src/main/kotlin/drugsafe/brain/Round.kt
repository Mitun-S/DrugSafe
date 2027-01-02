package drugsafe.brain

import drugsafe.reader.Area
import drugsafe.reader.Page
import drugsafe.reader.Sight
import drugsafe.reader.clockMs

/** Pack after pack in front of the camera, without a button between them. Each pack is counted once, however often it comes back. Nothing interrupts: what the box says about the packs comes at the end.
 *  A near match whose missing fact was never shown is kept as well, and stands under "ask first". */
class Round(rows: List<Row>, middle: Area = Area.ALL, private val today: String = "", private val clock: () -> Long = ::clockMs) {
    val live = Live(rows, stay = true, middle = middle, clock = clock).also { it.left = { d -> put(d, d.pack.exp, d.pack.contents) } }
    private val all = ArrayList<Kept>()
    val packs: List<Kept> get() = all
    /** The pack in view was counted before. */
    var again = false; private set
    private var mine = -1; private var blank = -1L; private var strange = 0

    fun add(page: Page, sight: Sight, codes: List<String> = emptyList()): Now {
        val f = Pick.fields(page.lines); val d = live.done
        if (d != null) {
            if (!gone(f, d)) { val n = live.add(f, page, sight, codes); if (strange == 0 && page.lines.isNotEmpty()) { live.note(f); n.done?.let { put(it, n.exp, live.contents) } }; return n }
            live.forget(); mine = -1; again = false; blank = -1; strange = 0
        }
        return live.add(f, page, sight, codes).also { n -> n.done?.let { put(it, n.exp, live.contents) } }
    }

    /** The packs by now, with the one that still waits for a fact. */
    val soFar: List<Kept> get() = all + listOfNotNull(live.open?.let { Kept("", it.pack.batches.first(), it.pack.exp, it.pack.text, today, it.pack.contents, it.verdict.answer, it.verdict.best?.row?.id ?: "") }?.takeIf { k -> all.none { Shelf.samePack(it, k) } })
    /** The person is ready. What still waits for a fact is kept as it is. */
    fun finish(): List<Kept> { live.forget(); mine = -1; return all.toList() }

    /** Another pack is in view, or none. */
    private fun gone(f: Fields, d: Step.Done): Boolean {
        if (f.text.isBlank()) { if (blank < 0) blank = clock(); return clock() - blank >= BLANK }
        blank = -1; val old = Codes.fold(d.pack.batches.first()); val c = f.spots.firstOrNull()?.takeIf { f.labelled }
        if (c != null) { val new = Codes.fold(c.code); if (new == old || new in old || old in new) { // one batch number on two medicines: then the ingredients tell them apart
                val has = d.pack.contents.names; val now = Composition.read(f.text); val sees = now.names; if (!now.whole || has.isEmpty() || sees.isEmpty() || sees.any { it in has }) { strange = 0; return false }
                strange++; return strange >= 3 }
            strange += if (c.sure >= Frames.SURE) 2 else 1; return strange >= 3 }
        val seen = Names.telling(d.pack.text); val now = Names.telling(f.text)
        if (now.size >= 3 && now.none { w -> seen.any { Names.same(w, it) } }) strange++ else strange = 0
        return strange >= 3
    }

    private fun put(d: Step.Done, exp: String, contents: Contents) {
        val batch = d.pack.batches.first(); val best = d.verdict.best?.row?.takeIf { d.verdict.answer != Answer.NOT_LISTED }
        val here = Kept("", batch, exp, d.pack.text, today, contents); val at = all.indexOfFirst { Shelf.samePack(it, here) }
        val old = all.getOrNull(at); if (old != null && at != mine) again = true
        val said = if (old?.said != null && old.said < d.verdict.answer) old.said else d.verdict.answer // MATCH before NEAR before NOT_LISTED
        val row = if (said == old?.said && old.row.isNotEmpty()) old.row else best?.id ?: ""
        val new = Kept(old?.name ?: "", old?.batch ?: batch, exp.ifEmpty { old?.exp ?: "" }, if ((old?.text?.length ?: 0) > d.pack.text.length) old!!.text else d.pack.text, old?.added ?: today, fuller(old?.contents, contents), said, row)
        if (at >= 0) { all[at] = new; if (mine < 0) mine = at } else { all += new; mine = all.lastIndex }
    }

    companion object {
        private const val BLANK = 400L
        /** Puts the packs of a round or a bill into the box. A pack that is there already is renewed, and no warning gets lost on the way: the longer print, the fuller ingredients and the stronger word of the camera stay.
         *  What a person wrote stays as it is. Behind it the camera's own reading goes on, so a later scan still counts. */
        fun join(box: List<Kept>, round: List<Kept>): List<Kept> { val out = box.toMutableList()
            for (n in round) { val at = out.indexOfFirst { o -> o.all.any { Shelf.samePack(it, n) } }; val o = out.getOrNull(at)
                if (o == null) out += n else { val (said, row) = stronger(o, n); out[at] = if (o.seen == null) one(o, n) else Kept(o.name, o.batch, o.exp, o.text, o.added, o.contents, said, row, if (Shelf.samePack(o.seen, n)) one(o.seen, n) else Kept(n.name, n.batch, n.exp, n.text, n.added, n.contents, n.said, n.row, o.seen)) } }
            return out }
        private fun one(o: Kept, n: Kept): Kept { val (said, row) = stronger(o, n); return Kept(n.name.ifEmpty { o.name }, n.batch, n.exp.ifEmpty { o.exp }, if (n.text.length >= o.text.length) n.text else o.text, o.added, fuller(o.contents, n.contents), said, row, o.seen) }
        /** MATCH before NEAR before NOT_LISTED. */
        private fun stronger(o: Kept, n: Kept) = if (n.said == null || o.said != null && o.said <= n.said) o.said to o.row else n.said to n.row
        /** The reading that is complete. When neither is, all that either of them found. */
        private fun fuller(a: Contents?, b: Contents): Contents { if (a == null || a.whole != b.whole) return if (a?.whole == true) a else b
            fun strengths(c: Contents) = c.parts.count { it.amount.isNotEmpty() }
            val (x, y) = if (compareValuesBy(a, b, { it.parts.size }, ::strengths) > 0) a to b else b to a
            return if (x.whole) x else Contents(x.parts + y.parts.filter { p -> x.parts.none { it.name == p.name } }, false, x.form.ifEmpty { y.form }) }
    }
}
