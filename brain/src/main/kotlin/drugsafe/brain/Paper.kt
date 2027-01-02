package drugsafe.brain

import drugsafe.reader.Page

/** What the short words beside a medicine mean. [official] is false for words that no official page explains here: then the screen says "usual meaning". */
enum class Dose(val official: Boolean = true) { ONCE, TWICE, THREE, FOUR, NIGHTLY, NEEDED, NOW, AFTER, BEFORE, MORNING(false), NOON(false), NIGHT(false), SOS(false), BED(false) }

/** One line of the paper as the person read it. [name] is typed or tapped, never filled in by the app. [unread]: the person cannot read it. */
class Written(val name: String, val dose: String = "", val unread: Boolean = false) {
    /** The line as a medicine without a batch. It is compared and never saved. */
    internal val kept by lazy { Kept(name.trim(), "", "", "", "", if (name.isBlank()) Contents.NONE else Composition.read("contains $name", typed = true)) }
    val parts get() = kept.contents.parts
}

/** One line of writing on the photo, its place from 0 to 1, and the names it may be. Empty nearly always with handwriting. */
class Writing(val left: Float, val top: Float, val right: Float, val bottom: Float, val maybe: List<String>)

/** Is this medicine in the box? */
enum class Have { NONE, SAME, STRENGTH, COMPARE }

/** What can be said about one line. [alike] are other medicines with almost the same name. */
class Told(val line: Written, val doses: List<Dose>, val alike: List<String>, val have: Have, val pack: Kept?, val warnings: List<Warning>) {
    /** The name is an ingredient that the app knows, or a pack of the box. */
    val known get() = line.parts.isNotEmpty() || pack != null
}

/** A prescription, checked by the person who holds it. The reader of this app learned print and not handwriting, so the person reads and the app helps: it cuts out the lines, finds a name from its first letters, explains the short words and compares with the box.
 *  It never chooses a name, never says a dose, and never says more than "ask". */
class Paper(private val rows: List<Row>) {
    /** How often a word stands on the official lists: names that are used in India come first. */
    private val often: Map<String, Int> by lazy { val m = HashMap<String, Int>(); for (r in rows) for (w in Names.plain(r.product)) m[w] = (m[w] ?: 0) + 1; m }
    private fun often(name: String) = name.split(' ').filter { it.length >= 4 }.minOfOrNull { often[it] ?: 0 } ?: 0

    /** Names that begin with these letters, for the person to tap. At least three letters. */
    fun names(typed: String): List<String> { val w = typed.trim().lowercase().takeWhile { it.isLetter() || it == ' ' }.trim(); if (w.length < 3) return emptyList()
        return Substance.all.filter { it.startsWith(w) && it != w }.sortedWith(compareByDescending<String> { often(it) }.thenBy { it.length }.thenBy { it }).take(MOST) }

    /** Other medicines on India's lists that are written almost like this one. */
    fun alike(name: String): List<String> = if (name.length < 6) emptyList() else Substance.all.filter { it != name && it.length >= 6 && often(it) > 0 && Codes.edits(it, name) <= 2 }.sortedWith(compareBy<String> { Codes.edits(it, name) }.thenBy { it }).take(MOST)

    fun check(lines: List<Written>, box: List<Kept>, today: String, child: Boolean? = null): List<Told> {
        val all = Box(rows).check(box + lines.map { it.kept }, today, child)
        return lines.map { l -> val k = l.kept; val (have, pack) = find(k, box)
            val w = if (l.unread) emptyList() else all.first { it.kept === k }.warnings.filter { it.danger in ASK && !(it.danger == Danger.TWICE && it.other in box && it.other!!.contents.names == k.contents.names) }
            Told(l, if (l.unread) emptyList() else doses(l.dose), if (l.unread) emptyList() else l.parts.flatMap { alike(it.name) }.distinct().take(MOST), if (l.unread) Have.NONE else have, if (l.unread) null else pack, w) } }

    /** The same ingredients, and then the strength. A name that is no ingredient is looked for among the names in the box. */
    private fun find(k: Kept, box: List<Kept>): Pair<Have, Kept?> { val x = k.contents.names
        if (x.isEmpty()) { val n = plain(k.name); return box.firstOrNull { n.length >= 3 && (plain(it.name) == n) }?.let { Have.SAME to it } ?: (Have.NONE to null) }
        val some = box.filter { it.contents.names == x }; if (some.isEmpty()) return Have.NONE to null
        fun strengths(c: Kept) = c.contents.parts.filter { it.name in x }.associate { it.name to it.amount }
        val mine = strengths(k)
        some.firstOrNull { b -> val o = strengths(b); x.all { mine[it].orEmpty().isNotEmpty() && mine[it] == o[it] } && b.contents.whole }?.let { return Have.SAME to it }
        some.firstOrNull { b -> val o = strengths(b); x.any { mine[it].orEmpty().isEmpty() || o[it].orEmpty().isEmpty() } || !b.contents.whole }?.let { return Have.COMPARE to it }
        return Have.STRENGTH to some[0] }
    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    companion object {
        const val LIMIT = 8_000L; const val LINES = 60; const val SIDE = 1280
        private const val MOST = 3; private const val ROWS = 24
        private const val LETTERS = 7; private const val SURE = .7f // chosen on the learning part of the handwriting set, see proof/marks_paper.yaml
        private val ASK = setOf(Danger.CHILD, Danger.PAIR, Danger.TWICE, Danger.BANNED)

        /** Names that this writing may be: seven letters or more, clearly read, one letter off at most. Only a person can choose one of them. */
        fun maybe(text: String, sure: Float): List<String> = if (sure < SURE) emptyList() else text.lowercase().split(Regex("[^a-z]+")).filter { it.length >= LETTERS }
            .flatMap { w -> Substance.all.filter { ' ' !in it && Codes.edits(w, it) <= 1 }.sortedBy { Codes.edits(w, it) } }.distinct().take(MOST)

        /** The lines of writing from top to bottom. What stands at one height is one line. */
        fun spots(p: Page): List<Writing> { if (p.wide <= 0 || p.tall <= 0) return emptyList()
            class Part(val l: Float, val t: Float, val r: Float, val b: Float) { val mid get() = (t + b) / 2 }
            val every = p.boxes.map { q -> Part(q.x.min(), q.y.min(), q.x.max(), q.y.max()) }.filter { it.b - it.t >= p.tall * .006f }; val out = ArrayList<ArrayList<Part>>()
            val high = every.map { it.b - it.t }.sorted().let { if (it.isEmpty()) 0f else it[it.size * 3 / 4] } // a speck of ink is small both ways, a short word is not
            val parts = every.filter { it.b - it.t >= high * .5f || it.r - it.l >= high * 1.5f }.sortedBy { it.mid }
            for (x in parts) { val row = out.lastOrNull(); if (row != null && x.mid < row.maxOf { it.b } - (row.maxOf { it.b } - row.minOf { it.t }) * .15f) row += x else out += arrayListOf(x) }
            return out.take(ROWS).map { row -> val t = row.minOf { it.t }; val b = row.maxOf { it.b }; val gap = (b - t) * .25f
                val read = p.lines.filter { l -> val m = (l.quad.y.min() + l.quad.y.max()) / 2; m in t..b }
                Writing(((row.minOf { it.l } - gap) / p.wide).coerceIn(0f, 1f), ((t - gap) / p.tall).coerceIn(0f, 1f), ((row.maxOf { it.r } + gap) / p.wide).coerceIn(0f, 1f), ((b + gap) / p.tall).coerceIn(0f, 1f), read.flatMap { maybe(it.text, it.sure) }.distinct().take(MOST)) } }

        /** The NHS page that explains the short words. It has no word for 1-0-1, SOS and HS. */
        val source = Source("NHS, Understanding abbreviations", "https://www.nhs.uk/nhs-app/help/understanding-abbreviations/", "2027-01-02")
        private val words = mapOf("od" to Dose.ONCE, "bd" to Dose.TWICE, "bds" to Dose.TWICE, "bid" to Dose.TWICE, "tds" to Dose.THREE, "tid" to Dose.THREE, "qds" to Dose.FOUR, "qid" to Dose.FOUR, "nocte" to Dose.NIGHTLY, "prn" to Dose.NEEDED, "stat" to Dose.NOW, "pc" to Dose.AFTER, "ac" to Dose.BEFORE, "sos" to Dose.SOS, "hs" to Dose.BED)
        private val days = Regex("^([01])\\s*[-+ ]\\s*([01])\\s*[-+ ]\\s*([01])$")

        /** What the person typed beside the medicine. One part that is not understood, and nothing is said at all: half of an instruction would be a wrong one. */
        fun doses(typed: String): List<Dose> { val s = typed.trim().lowercase(); if (s.isEmpty()) return emptyList(); val out = ArrayList<Dose>()
            for (part in s.split(Regex("[,;/]|\\s+(?=[a-z])")).map { it.trim() }.filter { it.isNotEmpty() }) {
                val d = days.find(part); if (d != null) { val (m, n, e) = d.destructured; if (m == "0" && n == "0" && e == "0") return emptyList()
                    if (m == "1") out += Dose.MORNING; if (n == "1") out += Dose.NOON; if (e == "1") out += Dose.NIGHT; continue }
                out += words[part.replace(".", "").trim()] ?: return emptyList() }
            return out.distinct() }

        private fun say(d: Dose) = when (d) { Dose.ONCE -> "once a day"; Dose.TWICE -> "twice a day"; Dose.THREE -> "three times a day"; Dose.FOUR -> "four times a day"; Dose.NIGHTLY -> "every night"; Dose.NEEDED, Dose.SOS -> "when needed"; Dose.NOW -> "at once"; Dose.AFTER -> "after food"; Dose.BEFORE -> "before food"; Dose.MORNING -> "morning"; Dose.NOON -> "noon"; Dose.NIGHT -> "night"; Dose.BED -> "at bedtime" }

        /** The card for the pharmacist: every line of the paper, and what to ask about it. In English, as the other cards. */
        fun card(all: List<Told>): List<Pair<String, List<String>>> = all.mapIndexed { i, t -> val l = t.line; val ask = ArrayList<String>()
            if (l.unread) ask += "I cannot read this line. Which medicine is it?" else {
                ask += "I read: ${l.name}${if (l.dose.isBlank()) "" else ", ${l.dose}"}. Is this right?"
                if (l.dose.isNotBlank()) ask += if (t.doses.isEmpty()) "What does ${l.dose} mean?" else "Does ${l.dose} mean ${t.doses.joinToString(", ", transform = ::say)}?"
                if (!t.known) ask += "Which ingredient is in it?"
                if (t.alike.isNotEmpty()) ask += "Almost the same name: ${t.alike.joinToString(", ")}. Which one is meant?"
                t.pack?.let { p -> ask += when (t.have) { Have.SAME -> "I have ${Note.name(p)} at home. Is it the same?"; Have.STRENGTH -> "I have ${Note.name(p)} in another strength. What should I do?"; else -> "I have ${Note.name(p)}. Is the strength the same?" } }
                for (w in t.warnings) ask += Note.line(w) }
            "Line ${i + 1}" + (if (l.unread) "" else ": ${l.name}") to ask }
        fun text(all: List<Told>) = "Questions about my prescription. I read the handwriting myself and may be wrong.\n\n" + card(all).joinToString("\n\n") { (n, l) -> n + l.joinToString("") { "\n- $it" } }
    }
}
