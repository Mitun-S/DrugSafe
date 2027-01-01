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
    val soFar: List<Kept> get() = all + listOfNotNull(live.open?.takeIf { o -> all.none { Codes.fold(it.batch) == Codes.fold(o.pack.batches.first()) } }?.let { Kept("", it.pack.batches.first(), it.pack.exp, it.pack.text, today, it.pack.contents, it.verdict.answer, it.verdict.best?.row?.id ?: "") })
    /** The person is ready. What still waits for a fact is kept as it is. */
    fun finish(): List<Kept> { live.forget(); mine = -1; return all.toList() }

    /** Another pack is in view, or none. */
    private fun gone(f: Fields, d: Step.Done): Boolean {
        if (f.text.isBlank()) { if (blank < 0) blank = clock(); return clock() - blank >= BLANK }
        blank = -1; val old = Codes.fold(d.pack.batches.first()); val c = f.spots.firstOrNull()?.takeIf { f.labelled }
        if (c != null) { val new = Codes.fold(c.code); if (new == old || new in old || old in new) { strange = 0; return false }
            strange += if (c.sure >= Frames.SURE) 2 else 1; return strange >= 3 }
        val seen = Names.telling(d.pack.text); val now = Names.telling(f.text)
        if (now.size >= 3 && now.none { w -> seen.any { Names.same(w, it) } }) strange++ else strange = 0
        return strange >= 3
    }

    private fun put(d: Step.Done, exp: String, contents: Contents) {
        val batch = d.pack.batches.first(); val fold = Codes.fold(batch); val best = d.verdict.best?.row?.takeIf { d.verdict.answer != Answer.NOT_LISTED }
        val at = all.indexOfFirst { Codes.fold(it.batch) == fold && (it.exp == exp || it.exp.isEmpty() || exp.isEmpty()) }
        val old = all.getOrNull(at); if (old != null && at != mine) again = true
        val said = if (old?.said != null && old.said < d.verdict.answer) old.said else d.verdict.answer // MATCH before NEAR before NOT_LISTED
        val row = if (said == old?.said && old.row.isNotEmpty()) old.row else best?.id ?: ""
        val new = Kept(old?.name ?: "", old?.batch ?: batch, exp.ifEmpty { old?.exp ?: "" }, if ((old?.text?.length ?: 0) > d.pack.text.length) old!!.text else d.pack.text, old?.added ?: today, fuller(old?.contents, contents), said, row)
        if (at >= 0) { all[at] = new; if (mine < 0) mine = at } else { all += new; mine = all.lastIndex }
    }

    private fun fuller(a: Contents?, b: Contents) = when { a == null -> b; a.whole != b.whole -> if (a.whole) a else b; a.parts.size != b.parts.size -> if (a.parts.size > b.parts.size) a else b; else -> if (a.parts.count { it.amount.isNotEmpty() } > b.parts.count { it.amount.isNotEmpty() }) a else b }

    companion object {
        private const val BLANK = 400L
        /** Puts the packs of a round into the box. A pack that is there already is renewed and keeps its name. One that a person has edited stays as it is. */
        fun join(box: List<Kept>, round: List<Kept>): List<Kept> { val out = box.toMutableList()
            for (n in round) { val at = out.indexOfFirst { o -> listOfNotNull(o, o.seen).any { Codes.fold(it.batch) == Codes.fold(n.batch) && (it.exp == n.exp || it.exp.isEmpty() || n.exp.isEmpty()) } }; val o = out.getOrNull(at)
                if (o == null) out += n else if (o.seen == null) out[at] = Kept(o.name.ifEmpty { n.name }, n.batch, n.exp.ifEmpty { o.exp }, n.text, o.added, if (n.contents.parts.size >= o.contents.parts.size) n.contents else o.contents, listOfNotNull(o.said, n.said).minOrNull(), if (o.said != null && (n.said == null || o.said < n.said)) o.row else n.row) }
            return out }
    }
}
