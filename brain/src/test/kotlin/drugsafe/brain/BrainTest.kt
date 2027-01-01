package drugsafe.brain

import java.io.File
import java.util.Random
import kotlin.test.*

val lists = File("../app/src/main/assets/lists")
val official by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() } }

val nobody = drugsafe.reader.Page(emptyList(), emptyList(), true, drugsafe.reader.Times(0, 0, 0)); val clear = drugsafe.reader.Sight(false, false, false)
/** A picture in which these lines were read. [p] is how sure every letter is. */
fun page(vararg text: String, p: Float = 0.97f, or: Char? = null): drugsafe.reader.Page {
    val n = drugsafe.reader.Reader.LETTERS.size
    val lines = text.mapIndexed { r, s -> val t = FloatArray(s.length * 2 * n) { 1e-4f }
        val l = s.mapIndexed { i, c -> t[i * 2 * n + maxOf(0, drugsafe.reader.Reader.LETTERS.indexOf(c))] = p; if (or != null) t[i * 2 * n + drugsafe.reader.Reader.LETTERS.indexOf(or)] = .05f; t[(i * 2 + 1) * n] = .99f; drugsafe.reader.Letter(c, i * 2, i * 2, p) }
        val y = r * 60f; drugsafe.reader.Line(s, l, drugsafe.reader.Quad(floatArrayOf(0f, s.length * 12f, s.length * 12f, 0f), floatArrayOf(y, y, y + 24, y + 24)), t, s.length * 2, p) }
    return drugsafe.reader.Page(lines, lines.map { it.quad }, true, drugsafe.reader.Times(1, 1, 2))
}

class BrainTest {
    private val rows get() = official.rows

    @Test fun `the sealed lists open`() { assertEquals("2026-11", official.month); assertTrue(rows.size > 5_300, "${rows.size}") }

    @Test fun `twelve kinds of damaged lists are refused`() {
        val m = File(lists, "manifest.json").readText(); val good = { n: String -> File(lists, n).readBytes() }
        fun change(at: (ByteArray) -> Int) = { n: String -> good(n).also { b -> val i = at(b); b[i] = (b[i] + 1).toByte() } }
        val sig = Regex("\"sig\": \"([0-9a-f]+)\"").findAll(m).map { it.groupValues[1] }.toList()
        val bad: List<Pair<String, () -> Unit>> = listOf(
            "first byte" to { Lists.open(m.toByteArray(), file = change { 0 }) }, "last byte" to { Lists.open(m.toByteArray(), file = change { it.size - 1 }) },
            "middle byte" to { Lists.open(m.toByteArray(), file = change { it.size / 2 }) }, "cut short" to { Lists.open(m.toByteArray()) { good(it).copyOf(5000) } },
            "one byte more" to { Lists.open(m.toByteArray()) { good(it) + 32 } }, "empty file" to { Lists.open(m.toByteArray()) { ByteArray(0) } },
            "foreign key" to { Lists.open(m.toByteArray(), "ab".repeat(32), file = good) }, "seals swapped" to { Lists.open(m.replace(sig[0], "x").replace(sig[1], sig[0]).replace("\"x\"", "\"${sig[1]}\"").toByteArray(), file = good) },
            "no seal" to { Lists.open(m.replace(sig[0], "").toByteArray(), file = good) }, "seal of zeros" to { Lists.open(m.replace(sig[0], "0".repeat(128)).toByteArray(), file = good) },
            "path in the name" to { Lists.open(m.replace("base-2026-10.json", "../base-2026-10.json").toByteArray(), file = good) }, "wrong month" to { Lists.open(m.replace("\"month\": \"2026-11\"", "\"month\": \"2027-11\"").toByteArray(), file = good) },
        )
        assertEquals(12, bad.size)
        for ((name, go) in bad) assertFailsWith<BadList>(name) { go() }
    }

    @Test fun `a batch code alone never gives MATCH`() { for (r in rows) assertNotEquals(Answer.MATCH, Rule.decide(Pack(listOf(r.batch), "", ""), rows).answer, r.batch) }

    @Test fun `the full print of a listed pack gives MATCH`() {
        val some = rows.filter { it.fold.length >= 5 && it.exp.isNotEmpty() && it.nameWords.isNotEmpty() && it.makerWords.isNotEmpty() }.shuffled(Random(42)).take(400)
        val hit = some.count { Rule.decide(Pack(listOf(it.batch), it.exp, "${it.product} ${it.maker}"), rows).answer == Answer.MATCH }
        assertTrue(hit >= 396, "$hit of 400")
    }

    @Test fun `another expiry never gives MATCH`() {
        for (r in rows.filter { Rule.date("2035-12", it.exp) == Date.DIFFERENT }) assertNotEquals(Answer.MATCH, Rule.decide(Pack(listOf(r.batch), "2035-12", "${r.product} ${r.maker}"), listOf(r)).answer)
    }

    /** Found on the emulator: the price "Rs.309.18" was read as an expiry of 2018-09, and a listed syrup came out as "not listed". */
    @Test fun `a price is never a date`() {
        for (s in listOf("M.R.P. Rs.309.18", "MRP RS 15.25", "Rs. 1,309.18", "309.18", "MRP: 12.27", "₹ 10.28")) assertEquals(emptyList(), Pick.dates(s), s)
        for ((s, d) in listOf("EXP.APR-27" to "2027-04", "EXP 05/2027" to "2027-05", "15.05.27" to "2027-05", "MRP RS 309.18 EXP 05.27" to "2027-05", "MFD:AUG.2025" to "2025-08", "05MAY27" to "2027-05", "Exp.Date07/2028" to "2028-07", "EXPMAY 2027" to "2027-05", "EXP.84/2027" to "2027-04", "EXP. DATE 84/28" to "2028-04", "EXP.11/2827" to "2027-11", "EXPIRY DATE:88/2827" to "2027-08", "EXP MAY.2828" to "2028-05", "EXP 28/11/2027" to "2027-11")) assertEquals(listOf(d), Pick.dates(s), s)
    }

    @Test fun `one wrong date never hides a listed medicine`() {
        for (r in rows.filter { it.exp.isNotEmpty() && it.nameWords.isNotEmpty() && Rule.date("2035-12", it.exp) == Date.DIFFERENT }) {
            val v = Rule.decide(Pack(listOf(r.batch), "2035-12", r.product.ifEmpty { r.brand } + " " + r.brand), listOf(r))
            assertEquals(Answer.NEAR, v.answer, r.batch); assertEquals(Ask.EXPIRY, Scan.ask(v), r.batch)
        }
    }

    @Test fun `20000 codes that are not listed never give MATCH`() {
        val taken = rows.map { it.fold }.toSet(); val rnd = Random(42); var n = 0; var asked = 0
        while (n < 20_000) {
            val like = rows[rnd.nextInt(rows.size)]
            val code = like.batch.map { c -> if (c.isDigit()) '0' + rnd.nextInt(10) else if (c.isLetter()) 'A' + rnd.nextInt(26) else c }.joinToString("")
            if (Codes.fold(code) in taken || Codes.fold(code).isEmpty()) continue
            val other = rows[rnd.nextInt(rows.size)]; n++
            val v = Rule.decide(Pack(listOf(code), other.exp, "${other.product} ${other.maker}"), rows)
            assertNotEquals(Answer.MATCH, v.answer, "$code ${v.best?.row?.batch}"); if (v.answer == Answer.NEAR) asked++
        }
        println("20000 unlisted codes: 0 MATCH, $asked NEAR")
    }

    @Test fun `it never asks when nothing could change, and asks for letters when only they are in doubt`() {
        for (r in rows.filter { it.exp.isNotEmpty() }.take(500)) {
            val v = Rule.decide(Pack(listOf(r.batch), "", ""), rows); val a = Scan.ask(v)
            if (v.answer != Answer.NEAR) assertNull(a) else if (v.best!!.row.exp.isNotEmpty() && Rule.size(v.best!!.row.fold) != "short") assertEquals(Ask.EXPIRY, a, r.batch)
        }
        val r = rows.first { it.fold.length >= 7 && it.exp.isNotEmpty() }
        assertEquals(Ask.CLOSER, Scan.ask(Verdict(Answer.NEAR, Scored(r, "X", Code.ONE, Date.SAME, Word.FOUND, Word.FOUND, 11.0, 5.0, 7.0, 6.0, -5.0))))
    }

    @Test fun `votes that disagree count as not read`() {
        assertEquals("2027-01", Frames.agreed(listOf("2027-01", "", "2027-01"))); assertEquals("", Frames.agreed(listOf("2027-01", "2027-07"))); assertEquals("", Frames.agreed(listOf("", "")))
        assertEquals("2027-01", Frames.agreed(listOf("2027-01", "2027-07", "2027-01"))); assertEquals("", Frames.agreed(listOf("2027-01", "2027-01", "2027-07", "2027-07", "2027-07")))
    }

    // ---- marks of plan 7: proof/marks_v7.yaml

    /** Found on a real strip: foil dimples broke "B.No." into "NO." and "EXPIRY DATE" into "XPIRYD". */
    @Test fun `pieces of a broken label show where to read on`() {
        assertEquals(listOf("NO.", "XPIRYD"), Pick.cut(page("NO.", "SAMPLEX", "XPIRYD", "20721").lines).map { it.first.text })
        assertTrue(Pick.cut(page("NO.", "XPIRYD").lines).all { it.second > 0 }); assertTrue(Pick.cut(page("B.No.ABC12345", "NO.", "EXP 12/2027").lines).isEmpty())
    }

    /** On a slow phone the clock must end the scan, not the number of pictures. */
    @Test fun `a slow phone still ends in time`() {
        for (slow in listOf(700L, 1100, 1400, 2900)) {
            var now = 0L; val s = Scan(rows, clock = { now }); var step: Step = Step.Going
            while (step is Step.Going) { now += minOf(slow, s.left); step = s.add(nobody, clear) }
            assertTrue(now <= 3000, "$slow ms a picture: ended after $now ms")
        }
    }

    /** "B.NO." was read as "B.MO." on set S, and a listed pack was called "Not listed". */
    @Test fun `a misread label does not hide a listed batch`() {
        for (label in listOf("B.MO.", "B.WO.", "B.NMO.", "8.NO.", "BLNO.")) { val f = Pick.fields(page(label + "SR-13", "EXP 04/2027", "COLDRIF SYRUP").lines)
            if (label != "BLNO.") assertEquals("SR-13", f.spots.first().code, label) }
        assertEquals(Answer.NEAR, Rule.decide(Pack(listOf("BLNO.25WPT34"), "2027-02", ""), rows).answer)
        assertEquals(Answer.NOT_LISTED, Rule.decide(Pack(listOf("BLNO.25WPT34"), "2029-08", ""), rows).answer)
    }

    /** On set S the closer look read "7A" from a listed pack, forgot the warning and said "Not listed". */
    @Test fun `a scrap of print does not wipe out a warning`() {
        val f = Frames(); val good = Pick.fields(page("COLDRIF SYRUP", "Batch No. SR-13").lines); assertTrue(f.add(good))
        val scrap = Pick.fields(page("Batch No. 7A", p = 0.95f).lines); assertTrue(f.add(scrap)); assertEquals("SR-13", f.pack().batches.first()); assertFalse(f.add(scrap), "seen twice it is another pack")
        assertTrue(Frames().run { add(good); add(Pick.fields(page("Batch No. QZX90817", p = 0.6f).lines)) }); assertFalse(Frames().run { add(good); add(Pick.fields(page("Batch No. QZX90817").lines)) })
        assertTrue(Frames().run { add(Pick.fields(page("Batch No. FO1TE058").lines)); add(Pick.fields(page("Batch No. EO1TE0").lines)) }, "a cut code is still the same pack")
        assertEquals("AGAIN", said(Scan(rows, clock = { 0 }).run { var s: Step = Step.Going; repeat(5) { if (s is Step.Going) s = add(page("Batch No. 7A", p = 0.6f), clear) }; s }))
    }

    @Test fun `letters under letters`() {
        assertEquals(listOf(3), Compare.lines("SR-73", "SR-13").withIndex().filter { Compare.differs(it.value) }.map { it.index })
        assertEquals(0, Compare.lines("SR 13", "SR-13").count(Compare::differs)); assertEquals(0, Compare.lines("sr13", "SR-13").count(Compare::differs))
        assertEquals("AB12 4", Compare.lines("AB124", "AB1234").joinToString("") { "${it.first ?: ' '}" })
    }

    private fun said(s: Step) = when (s) { is Step.Done -> s.verdict.answer.name; is Step.Tell -> s.hint.name; else -> "GOING" }

    /** On a real phone a listed pack was called "Not listed" in 4 of 20 scans: one unsure picture was enough. */
    @Test fun `one picture never says not listed`() {
        val s = Scan(rows, clock = { 0 }); val p = page("SAMPLEX TABLETS", "Batch No. QZX90817", "EXP 05/2028", p = 0.6f)
        assertEquals("GOING", said(s.add(p, clear))); assertEquals("AGAIN", said(Scan(rows, clock = { 0 }).run { add(p, clear); end() })); assertEquals("NOT_LISTED", said(s.add(p, clear)))
    }

    @Test fun `a code without its label never says not listed`() {
        val s = Scan(rows, clock = { 0 }); var step: Step = Step.Going; repeat(5) { if (step is Step.Going) step = s.add(page("SAMPLEX TABLETS", "3081417", "QZX90817"), clear) }
        assertEquals(0, s.frames.sameCode("QZX90817"), "without its label it does not count")
        assertTrue(step is Step.Tell, said(step))
    }

    /** SR-73 or N-25 was read for SR-13. The syrup is on the list with the next letter: ask, do not say "Not listed". */
    @Test fun `one unsure letter beside a listed batch asks`() {
        for (r in rows.filter { it.batch.uppercase() == "SR-13" }) for (read in listOf("SR-73", "SR-18")) {
            val s = Scan(rows, clock = { 0 }); val p = page("COLDRIF SYRUP", "Dosage: as directed by the physician", "Batch No. $read", "EXP 04/2027", p = 0.55f, or = if (read == "SR-73") '1' else '3'); s.add(p, clear)
            assertNotEquals("NOT_LISTED", said(s.add(p, clear).let { if (it is Step.Going) s.end() else it }), "$read ${r.product}")
            val bare = Scan(rows, clock = { 0 }); bare.add(page("COLDRIF SYRUP", "Batch No. $read", "EXP 04/2027", p = 0.55f, or = if (read == "SR-73") '1' else '3'), clear); assertEquals("NEAR", said(bare.end()), "the name is enough to ask, $read")
        }
    }

    @Test fun `flap and other side`() {
        assertEquals("FLAP", said(Scan(rows, clock = { 0 }).run { add(page("Batch No.", "Refer on", "Flap"), clear); end() }))
        assertEquals("TURN", said(Scan(rows, clock = { 0 }).run { add(page("Store below 30 C. Protect from light", "Dosage: as directed by the physician", "Keep out of reach of children"), clear); end() }))
    }

    @Test fun `batch and expiry in codes on packs`() {
        val rnd = Random(42); var right = 0; val some = rows.filter { it.exp.isNotEmpty() && Regex("[A-Z0-9/\\-]{4,14}").matches(it.batch.uppercase()) && it.batch.any(Char::isDigit) }.shuffled(rnd).take(100)
        for ((i, r) in some.withIndex()) {
            val (y, m) = r.exp.split("-"); val b = r.batch.uppercase()
            val text = when (i % 4) { 0 -> "(01)08901234567894(17)${y.drop(2)}${m}00(10)$b"; 1 -> "https://id.example.in/01/08901234567894/10/${b.replace("/", "%2F")}?17=${y.drop(2)}${m}31"
                2 -> "Name: ${r.product}\nBatch No: $b\nMfg Date: 01/2015\nExp Date: $m/$y\nLic: 12/UA/2010"; else -> "Batch No: $b | Expiry: $m/$y | GTIN: 08901234567894" }
            val f = PackCode.read(text); if (f != null && Codes.bare(f.spots.first().code) == Codes.bare(b) && f.exp == r.exp) right++ else println("$text -> ${f?.spots?.map { it.code }} ${f?.exp}")
            val alone = Scan(rows, clock = { 0 }).run { add(nobody, clear, listOf(text)).let { if (it is Step.Going) end() else it } }
            assertNotEquals("MATCH", said(alone), "a code alone: $text")
        }
        println("made codes: $right of ${some.size} right"); assertEquals(100, right)
        for (t in listOf("8901234567894", "http://maker.example/leaflet.pdf", "", "(01)08901234567894", "x".repeat(5000))) assertNull(PackCode.read(t), t.take(40))
    }

    @Test fun `code and print that name different batches`() {
        val s = Scan(rows, clock = { 0 }); val code = listOf("(01)08901234567894(17)280500(10)AB12345"); val p = page("Batch No. QZX90817", "EXP 05/2028")
        s.add(p, clear, code); assertEquals("CLASH", said(s.add(p, clear, code)))
    }
}
