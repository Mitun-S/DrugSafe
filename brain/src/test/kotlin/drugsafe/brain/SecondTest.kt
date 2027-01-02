package drugsafe.brain

import drugsafe.reader.*
import kotlin.random.Random
import kotlin.test.*

/** The second look at Stages 1 to 4: cases that nobody had tried before. Every pack and bill here is made up, except the listed rows and the orders. */
class SecondTest {
    private val rows by lazy { official.rows }; private val today = "2027-01-02"; private val coldrif by lazy { rows.first { it.batch == "SR-13" } }
    private fun scanned(text: String, batch: String, exp: String, said: Answer? = null, row: String = "") = Gathered().let { g -> g.add(text); Kept("", batch, exp, text, today, g.now(), said, row) }
    private fun billed(name: String, batch: String, exp: String) = Kept(name, batch, exp, "", today)
    private fun dangers(all: List<Kept>, k: Kept) = Box(rows).check(all, today, true).first { it.kept === k }.warnings.map { it.danger }
    private val banned = "Each tablet contains Cetirizine HCl 5 mg Phenylephrine HCl 10 mg Paracetamol 325 mg"

    @Test fun `a bill line never takes a warning of the same pack away`() {
        val a = Round.join(listOf(scanned(banned, "XCW60219", "2029-01")), listOf(billed("CETRIPAR Cetirizine + Phenylephrine + Paracetamol", "XCW60219", "2029-01"))); assertEquals(1, a.size); assertTrue(Danger.BANNED in dangers(a, a[0]), "${dangers(a, a[0])}"); assertEquals("325 mg", a[0].contents.parts.first { it.name == "paracetamol" }.amount)
        val b = Round.join(listOf(scanned("COLDRIF SYRUP ${coldrif.product} ${coldrif.maker}", "SR-13", "2027-04")), listOf(billed("CLDRF SYP 60ML", "SR-13", "2027-04"))).first { "COLDRIF" in it.text || it.batch == "SR-13" }; assertTrue("COLDRIF" in b.text, "the print that was read is kept")
    }
    @Test fun `a pack that was edited still hears what the camera says later`() {
        val k = Kept("", "SR-13", "", "", today).edit(name = "Cough syrup"); val all = Round.join(listOf(k), listOf(scanned("COLDRIF SYRUP ${coldrif.product}", "SR-13", "2027-04", Answer.MATCH, coldrif.id)))
        assertEquals(1, all.size); assertEquals("Cough syrup", all[0].name, "what the person wrote stays"); assertTrue(Danger.FAILED in dangers(all, all[0]), "${dangers(all, all[0])}")
        val later = Round.join(listOf(scanned("SYRUP", "SR-13", "2027-04", Answer.MATCH, coldrif.id)), listOf(scanned("SYRUP", "SR-13", "2027-04", Answer.NOT_LISTED))).single(); assertEquals(Answer.MATCH to coldrif.id, later.said to later.row, "the stronger word stays")
    }
    @Test fun `two medicines with the same batch and expiry are two packs`() {
        assertEquals(2, Round.join(emptyList(), listOf(billed("TELMAVIO 40", "B1001", "2028-05"), billed("CETRIVIN 10 TAB", "B1001", "2028-05"))).size, "on a bill")
        assertEquals(1, Round.join(emptyList(), listOf(billed("TELMAVIO 40", "B1001", "2028-05"), billed("TELMAVIO 40", "B1001", "2028-05"))).size, "the same line twice")
        val one = page("TELMISARTAN TABLETS IP", "Each tablet contains Telmisartan IP 40 mg", "B.No. QZX90817", "EXP 05/2028"); val two = page("METFORMIN TABLETS IP", "Each tablet contains Metformin IP 500 mg", "B.No. QZX90817", "EXP 05/2028")
        for (gap in listOf(3, 0)) { var t = 0L; val r = Round(rows, today = today, clock = { t }); fun show(p: Page, n: Int) = repeat(n) { t += 500; r.add(p, clear) }
            show(one, 5); show(nobody, gap); show(two, 8); show(nobody, gap); show(one, 8); val got = r.finish(); assertEquals(listOf("metformin", "telmisartan"), got.map { it.contents.parts.joinToString { p -> p.name } }.sorted(), "gap $gap") }
    }
    @Test fun `bill lines without a batch are not one pack`() = assertEquals(2, Round.join(emptyList(), listOf(billed("TELMAVIO 40", "", "2028-05"), billed("CETRIVIN 10 TAB", "", "2028-05"))).size)

    /** Any order of scans, bills and edits of one pack. A warning may become stronger, and none goes away. */
    @Test fun `no warning goes away, whatever comes later`() {
        val r = Random(42); var steps = 0; val lost = ArrayList<String>(); val listed = rows.filter { it.exp > "2027-04" && it.fold.length >= 6 && it.nameWords.isNotEmpty() && it.batch.any(Char::isDigit) }
        repeat(150) { n -> val x = listed.random(r); val (text, batch, exp) = when (n % 4) { 0 -> Triple("${x.product} ${x.brand} Mfd. by: ${x.maker}", x.batch, x.exp); 1 -> Triple(banned, "QZX9%04d".format(n), "2029-01"); 2 -> Triple("Each tablet contains Nimesulide IP 100 mg", "QZX9%04d".format(n), "2026-11"); else -> Triple("Warfarin Sodium Tablets IP 5 mg", "QZX9%04d".format(n), "2028-02") }
            val other = scanned("Aspirin Tablets IP 75 mg", "ZZQ70001", "2029-09"); var all = listOf(other); var before = emptySet<Danger>(); var way = ""
            repeat(5) { val what = r.nextInt(5); way += " $what"; val half = exp.takeIf { r.nextBoolean() } ?: ""
                val at = all.indexOfFirst { it !== other }
                all = when (what) { 0 -> Round.join(all, listOf(scanned(text, batch, exp, if (n % 4 == 0) Answer.MATCH else Answer.NOT_LISTED, if (n % 4 == 0) x.id else ""))); 1 -> Round.join(all, listOf(billed(if (n % 4 == 1) "CETRIPAR Cetirizine + Phenylephrine + Paracetamol" else text.replace("Each tablet contains ", "").take(24), batch, half))); 2 -> Round.join(all, listOf(scanned("TABLETS", batch, half)))
                    3 -> if (at < 0) all else all.toMutableList().also { it[at] = it[at].edit(name = "My pill") }; else -> if (at < 0) all else all.toMutableList().also { it[at] = it[at].edit(contents = Contents(listOf(Part("metformin")), true), exp = "2030-01") } }
                steps++; val now = Box(rows).check(all, today, true).filter { it.kept !== other }.flatMap { it.warnings }.map { it.danger }.toSet()
                val gone = before - now - (if (Danger.FAILED in now) setOf(Danger.UNSURE) else emptySet()) - (if (Danger.EXPIRED in now) setOf(Danger.SOON) else emptySet()); if (gone.isNotEmpty()) lost += "$n:$way lost $gone"; before = now } }
        println("warnings followed through $steps steps, gone ${lost.size}"); assertTrue(lost.isEmpty(), "${lost.size}: ${lost.take(8)}")
    }

    @Test fun `the strictest age for a child is said`() {
        fun ages(text: String) = Box(rows).check(listOf(scanned(text, "QZX90817", "2029-01")), today, true).single().warnings.filter { it.danger == Danger.CHILD }.map { it.age }
        assertEquals(listOf(4, 6), ages("Each 5 ml contains: Chlorpheniramine Maleate IP 2 mg Phenylephrine Hydrochloride IP 5 mg").sorted()); assertEquals(12, ages("Each 5 ml contains: Codeine Phosphate IP 10 mg Chlorpheniramine Maleate IP 4 mg Phenylephrine HCl IP 5 mg").max()); assertEquals(listOf(16), ages("Aspirin Tablets IP 75 mg"))
    }
    @Test fun `medicines for the heart that do not go with sildenafil`() { for (s in listOf("Isosorbide Mononitrate Tablets IP 20 mg", "Each tablet contains Isosorbide Dinitrate IP 10 mg", "Each tablet contains Diluted Nitroglycerin 2.6 mg")) { val a = scanned("Sildenafil Citrate Tablets IP 50 mg", "QZX90817", "2029-01"); val b = scanned(s, "QZX90818", "2029-01"); assertTrue(Danger.PAIR in dangers(listOf(a, b), b), s) } }

    /** Letters that never agree, one thing after another, a code that says something else, and empty views between them. */
    @Test fun `after eight seconds nobody is left without a way on`() {
        val r = Random(42); val words = "WINDOW GARDEN RIVER TABLE SCHOOL MARKET ORANGE PAPER TRAFFIC MUSEUM LIBRARY STATION COFFEE SUMMER WINTER BRIDGE TEMPLE CASTLE FLOWER ENGINE".split(' '); val abc = "ABDEGHKMNPRTVWXY"; var looks = 0; var silent = 0; var stuck = 0; val which = HashMap<Int, Int>()
        repeat(60) { n -> var t = 0L; var from = 0L; val live = Live(rows, stay = true, clock = { t }); fun c() = abc[r.nextInt(abc.length)]
            repeat(50) { t += 400; val p = when (n % 6) { 0 -> page("SAMPLEX TABLETS", "B.No. ${c()}${c()}${c()}${r.nextInt(1000, 9999)}", p = .5f); 1 -> page(*Array(4) { words.random(r) + " " + words.random(r) }); 2 -> if (it % 2 == 0) page("ALPHA TABLETS", "B.No. QWK4471${r.nextInt(10)}", p = .6f) else page("OMEGA CAPSULES", "B.No. 7${c()}81${c()}2", p = .6f)
                    3 -> page("SAMPLEX TABLETS", "B.No. QZX90817"); 4 -> if (r.nextInt(3) == 0) nobody else page(words.random(r), "B.No. ${c()}${r.nextInt(100, 999)}", p = .4f); else -> page("EXP 0${r.nextInt(1, 10)}/202${r.nextInt(7, 10)}", words.random(r), p = .5f) }
                val now = live.add(p, clear, if (n % 6 == 3) listOf("(01)08901234567894(10)HHT55120(17)290331") else emptyList())
                if (now.done != null || now.ask != null) from = t else if (t - from > 8_000) { looks++; if (!now.choose) { stuck++; which[n % 6] = (which[n % 6] ?: 0) + 1 }; if (!now.choose && now.hint == null) silent++ } } }
        println("looks after 8 s without an answer $looks, without a choice $stuck, with no word at all $silent; kinds $which"); assertTrue(looks > 300, "$looks"); assertEquals(0, stuck, "$which")
    }
    @Test fun `near match never comes before its missing fact was asked for`() {
        val r = Random(42); var near = 0; var early = 0; for ((x, batch) in rows.filter { it.exp.isNotEmpty() && it.fold.length >= 5 && it.batch.any(Char::isDigit) && it.batch.length < 15 && it.nameWords.isNotEmpty() }.shuffled(r).take(300).withIndex().map { (i, x) -> x to if (i % 3 == 0) x.batch else x.batch.indexOfLast(Char::isDigit).let { at -> x.batch.replaceRange(at, at + 1, "${(x.batch[at] - '0' + 1 + i % 8) % 10}") } }) { var t = 0L; val live = Live(rows, stay = true, clock = { t }); var asked = 0L
            for (i in 1..40) { t += 400; val n = live.add(page(x.product.uppercase().take(40) + " TABLETS", "Batch No. ${batch.uppercase()}"), clear); if (n.ask != null && asked == 0L) asked = t
                val d = n.done ?: continue; if (d.verdict.answer == Answer.NEAR && d.ask != null) { near++; if (asked == 0L || t - asked < 7_000) early++ }; break } }
        println("near matches with a missing fact $near, said before it was asked for $early"); assertTrue(near > 20, "$near"); assertEquals(0, early)
    }

    private fun sheet(vararg rows: List<Pair<String, Int>>) = Page(rows.flatMapIndexed { r, cells -> cells.map { (s, x) -> val n = Reader.LETTERS.size; val t = FloatArray(s.length * 2 * n) { 1e-4f }
        val l = s.mapIndexed { i, c -> t[i * 2 * n + maxOf(0, Reader.LETTERS.indexOf(c))] = .99f; t[(i * 2 + 1) * n] = .99f; Letter(c, i * 2, i * 2, .99f) }; val y = r * 50f; Line(s, l, Quad(floatArrayOf(x * 1f, x + s.length * 12f, x + s.length * 12f, x * 1f), floatArrayOf(y, y, y + 24, y + 24)), t, s.length * 2, .99f) } }, emptyList(), true, Times(1, 1, 2))
    /** A line of print at a place, with its own sureness. */
    private fun at(s: String, x: Int, y: Int, p: Float = .97f) = page(s, p = p).lines[0].let { l -> Line(l.text, l.letters, Quad(floatArrayOf(x * 1f, x + s.length * 12f, x + s.length * 12f, x * 1f), floatArrayOf(y * 1f, y * 1f, y + 24f, y + 24f)), l.table, l.steps, l.sure) }
    private fun seen(vararg l: Line) = Page(l.toList(), l.map { it.quad }, true, Times(1, 1, 2))
    @Test fun `a batch with a letter in brackets is read whole`() {
        for ((s, code) in listOf("B.NO: (N)25479" to "(N)25479", "B.NO: N)25479" to "N)25479", "Batch No. APSDN 2506" to "APSDN 2506", "B. NO: EXPN-24004" to "EXPN-24004", "B.NO: RSPI25091B" to "RSPI25091B", "B.No. ABT 24001" to "ABT 24001")) Pick.fields(page("SAMPLEX TABLETS", s).lines).let { f -> assertTrue(f.labelled, s); assertEquals(code, f.spots[0].code); assertEquals(code.length, f.spots[0].run { to - from + 1 }) }
        for (s in listOf("B.NO: EXP 03/2027", "B.NO: EXPIRY 03/2027", "B.NO: MFG 04/2025")) assertFalse(Pick.fields(page("SAMPLEX TABLETS", s).lines).labelled, s)
        val x = rows.first { it.batch == "(N)25479" }; var t = 0L; val live = Live(rows, clock = { t }); var n = Now(); repeat(3) { t += 400; n = live.add(seen(at(x.product.uppercase().take(40) + " INJECTION", 0, 0), at("B.NO:", 0, 60), at("(N)25479", 200, 60)), clear) }
        assertTrue(n.done?.verdict?.answer == Answer.MATCH || n.ask != null, "${n.done?.verdict?.answer} ${n.batch}"); assertEquals(x.batch, n.batch)
    }
    @Test fun `scraps of a stamp never hide the batch beside them and never give not listed`() {
        val f = Pick.fields(seen(at("SODIUM CHLORIDE INJECTION", 0, 0), at("B.NO:KNSM1", 0, 60, .2f), at("(N)25479", 200, 60), at("139.12", 200, 100)).lines); assertEquals("(N)25479", f.spots[0].code)
        assertEquals("KNSM1", Pick.fields(seen(at("B.NO:KNSM1", 0, 60, .2f), at("139.12", 200, 60)).lines).spots[0].code, "a price is no batch")
        for (p in listOf(.2f, .45f, .55f)) { var t = 0L; val live = Live(rows, stay = true, clock = { t }); var n = Now(); repeat(40) { t += 400; n = live.add(page("SAMPLEX TABLETS", "B.No. QZW7731", "EXP 03/2029", p = p), clear); assertNotEquals(Answer.NOT_LISTED, n.done?.verdict?.answer, "sureness $p") }; assertTrue(n.choose, "there is always a way on") }
        var t = 0L; val live = Live(rows, stay = true, clock = { t }); var n = Now(); repeat(6) { t += 400; n = live.add(page("SAMPLEX TABLETS", "B.No. QZW7731", "EXP 03/2029"), clear) }; assertEquals(Answer.NOT_LISTED, n.done?.verdict?.answer, "a sure reading still gets its answer")
    }
    /** Not a sample: each listed batch, printed as the list writes it, with its medicine and its expiry. */
    @Test fun `no listed batch is ever called not listed`() {
        val hidden = ArrayList<String>(); val none = ArrayList<String>(); var match = 0; var near = 0
        for (x in rows) { val f = Pick.fields(page(x.product.uppercase().take(40) + " TABLETS", "Batch No. ${x.batch.uppercase()}", if (x.exp.length == 7) "EXP ${x.exp.drop(5)}/${x.exp.take(4)}" else "STORE COOL").lines)
            when (Rule.decide(Pack(f.spots.map { it.code }, f.exp, f.text), rows).answer) { Answer.MATCH -> match++; Answer.NEAR -> near++; Answer.UNREAD -> none += x.batch; Answer.NOT_LISTED -> if (!f.labelled) none += x.batch /* then the app says nothing and asks for the batch */ else hidden += "${x.batch} read as ${f.spots.map { it.code }} ${f.exp}" } }
        println("all ${rows.size} listed batches: match $match, near $near, no batch read ${none.size}, called not listed ${hidden.size}"); println("hidden $hidden"); println("unread ${none.take(80)}"); assertEquals(0, hidden.size, "${hidden.take(20)}")
    }
    @Test fun `what stands under the table of a bill is no part of a medicine`() {
        val head = listOf("Item" to 0, "Batch" to 500, "Exp" to 800); val one = listOf("TELMAVIO 40" to 0, "TLM4481" to 500, "05/28" to 800); val two = listOf("CETRIVIN 10 TAB" to 0, "CTV7712" to 500, "11/27" to 800)
        fun read(p: Page) = Bill.read(p, p)
        val long = read(sheet(head, one, two, listOf("STRIP OF TEN" to 0))); assertEquals(listOf("TELMAVIO 40", "CETRIVIN 10 TAB STRIP OF TEN"), long.map { it.name }, "a long name goes on in the next line")
        for (end in listOf(listOf(listOf<Pair<String, Int>>(), listOf("Thank you, visit again" to 0)), listOf(listOf(), listOf(), listOf("Pharmacist signature" to 0)))) { val got = read(sheet(head, one, two, *end.toTypedArray())); assertEquals(listOf("TELMAVIO 40", "CETRIVIN 10 TAB"), got.map { it.name }); assertTrue(got.all { it.sure }) }
        val loud = read(sheet(head, one, two, listOf("Thank you" to 0), listOf("Get well soon" to 0), listOf("Open on Sunday" to 0))); assertEquals(2, loud.size); assertFalse(loud[1].sure && "Sunday" in loud[1].name, loud[1].name)
    }
}
