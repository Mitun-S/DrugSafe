package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Sight
import java.util.Random
import kotlin.test.*

/** The live scan, used the way a hand moves: turning, shaking, taking away, holding the next pack in front of the camera. One picture takes 700 ms here. */
class LiveTest {
    private val rows get() = official.rows
    private inner class Hand(val step: Long = 700, stay: Boolean = false) { var t = 0L; val live = Live(rows, stay = stay, clock = { t }); val said = ArrayList<Now>()
        fun show(p: Page, times: Int = 1, sight: Sight = clear): Now { repeat(times) { t += step; said += live.add(p, sight) }; return said.last() }
        /** Shows it until there is an answer, but not for ever. */
        fun until(p: Page) { var n = 0; while (said.lastOrNull()?.done == null) { assertTrue(n++ < 60, "no answer"); show(p) } }
        fun nothing(ms: Long) { val end = t + ms; while (t < end) show(nobody) } }
    private fun Now.answer() = done?.verdict?.answer
    private val front = page("SAMPLEX 500 TABLETS", "Keep out of reach of children", "Marketed by Bluehill Remedies"); private val back = page("SAMPLEX 500 TABLETS", "B.No. QZX90817", "MFG 05/2026")
    private val date = page("SAMPLEX 500", "EXP 05/2028"); private val listed = page("COLDRIF SYRUP", "Batch No. SR-13", "EXP 04/2027", "SRESAN PHARMACEUTICAL MANUFACTURER")

    @Test fun `what was read once is kept while the pack turns`() {
        val h = Hand(); h.show(front); val a = h.show(date); assertEquals("2028-05", a.exp); h.nothing(2500); assertEquals("2028-05", h.said.last().exp)
        h.show(front, 6); assertEquals("2028-05", h.said.last().exp); val b = h.show(back, 2)
        assertEquals("QZX90817", b.batch); assertEquals("2028-05", b.exp); assertEquals(Answer.NOT_LISTED, b.answer()); assertNull(b.hint)
        h.show(front, 30); h.nothing(20_000); assertEquals(Answer.NOT_LISTED, h.said.last().answer(), "the answer stays"); assertEquals("2028-05", h.said.last().exp)
        h.show(back, 40); assertEquals("2028-05", h.said.last().exp, "forty more pictures without the date do not wipe it out")
    }

    @Test fun `it never asks for what it already read`() {
        val h = Hand(); h.show(page("SAMPLEX 500", "B.No. QZX90817", p = .6f)); assertEquals("QZX90817", h.said.last().batch)
        h.nothing(6000); val now = h.said.last(); assertEquals("QZX90817", now.batch); assertTrue(now.hint in setOf(Hint.STILL, Hint.CLOSER, Hint.LIGHT, Hint.GLARE), "${now.hint}")
        val n = Hand(); n.show(page("COLDRIF SYRUP", "Batch No. SR-13"), 3); assertEquals(Answer.NEAR, n.said.last().answer()); assertEquals(Ask.EXPIRY, n.said.last().done!!.ask)
        n.nothing(3000); n.show(page("COLDRIF SYRUP", "EXP 04/2027"), 3);
        assertEquals(Answer.MATCH, n.said.last().answer(), "the date alone settles it, the batch is remembered")
    }

    @Test fun `the next pack is noticed without a tap, and nothing is mixed up`() {
        val h = Hand(); h.show(back, 2); h.show(date, 2); assertEquals(Answer.NOT_LISTED, h.said.last().answer()); val at = h.t
        val m = h.show(listed); assertEquals(Answer.MATCH, m.answer()); assertEquals("SR-13", m.batch); assertEquals("2027-04", m.exp); assertTrue(h.t - at <= 700)
        val g = Hand(); g.show(listed.lines.let { page("COLDRIF SYRUP", "Batch No. SR-13") }, 3); g.show(page("ORBIDAL TABLETS", "Batch No. KTX40917", "EXP 11/2027"), 2)
        assertEquals("KTX40917", g.said.last().batch); assertEquals("2027-11", g.said.last().exp); assertEquals(Answer.NOT_LISTED, g.said.last().answer())
        val w = Hand(); w.show(back, 3); w.nothing(2100); w.show(page("ORBIDAL TABLETS", "Marketed by Greenfield Lifesciences", "Kasauli Himachal"), 2); assertNull(w.said.last().done, "another pack in view, its batch is not read yet"); assertEquals("", w.said.last().batch)
    }

    /** Found with 26 packs held up one after another: the answer of the last pack stood beside the next one for up to four seconds. */
    @Test fun `not listed goes at the first sign of another pack`() {
        val h = Hand(); h.show(front); h.show(back, 2); assertEquals(Answer.NOT_LISTED, h.said.last().answer())
        assertNull(h.show(page("ORBIDAL TABLETS", "Marketed by Greenfield Lifesciences", "Kasauli Himachal")).done); assertEquals(Answer.NOT_LISTED, h.show(back).answer(), "the same pack again")
        assertNull(h.show(page("Batch No. KTX40917", p = .6f)).done); assertNull(h.show(page("Batch No. KTX4O917", p = .6f)).done); assertEquals("KTX40917", h.show(page("Batch No. KTX40917", p = .6f), 2).batch)
        val n = Hand(); n.show(page("COLDRIF SYRUP", "Batch No. SR-13"), 3); assertEquals(Answer.NEAR, n.show(page("Batch No. 7A", p = .6f)).answer(), "a warning is not wiped out by a scrap")
    }

    /** Every picture misreads another letter. Together they know all of them. */
    @Test fun `letters that flicker are settled by all pictures together`() {
        fun shaky(code: String, at: Int, wrong: Char, last: String = "EXP 05/2028") = page("SAMPLEX TABLETS", "B.No. " + code.replaceRange(at, at + 1, "$wrong"), last).also { p -> val n = drugsafe.reader.Reader.LETTERS.size; val i = 6 + at; val t = p.lines[1].table
            t[i * 2 * n + drugsafe.reader.Reader.LETTERS.indexOf(wrong)] = .5f; t[i * 2 * n + drugsafe.reader.Reader.LETTERS.indexOf(code[at])] = .4f; p.lines[1].letters[i].p = .5f }
        val h = Hand(stay = true); val code = "QZX90817"; h.show(shaky(code, 4, '8')); h.show(shaky(code, 6, '7')); assertNull(h.said.last().done)
        val now = h.show(shaky(code, 2, 'Y')); assertEquals(Answer.NOT_LISTED, now.answer()); assertEquals(code, now.batch, "no picture read this code without a fault")
        val one = Hand(stay = true); repeat(6) { one.show(shaky(code, 4, '8')) }; assertEquals("QZX98817", one.said.last().batch, "the same fault in every picture is not repaired, and not hidden")
        for (s in listOf("SR-13", "GB08DA1990")) { val w = Hand(stay = true); for (i in s.indices.filter { s[it].isDigit() }) w.show(shaky(s, i, '7', "KEEP DRY")); assertNotEquals(Answer.NOT_LISTED, w.said.last().answer(), s) }
    }

    /** Once the batch is found, only its place is read again. */
    @Test fun `the near look stays at the batch and lets go again`() {
        fun sized(p: Page) = Page(p.lines, p.boxes, true, p.times, 1000, 1000)
        val h = Hand(stay = true); val p = sized(page("SAMPLEX 500 TABLETS", "B.No. QZX90817", p = .6f)); assertEquals(Look.MIDDLE, h.live.look)
        h.show(p); assertEquals(Look.NEAR, h.live.look); val a = h.live.area; assertTrue(a.wide * a.tall <= .6f); val q = p.lines[1].quad
        assertTrue(a.left * 1000 <= q.x.min() && (a.left + a.wide) * 1000 >= q.x.max() && a.top * 1000 <= q.y.min() && (a.top + a.tall) * 1000 >= q.y.max(), "the batch is in it")
        h.show(nobody); assertEquals(Look.MIDDLE, h.live.look, "nothing there: back to the whole pack"); h.show(nobody); assertEquals(Look.WHOLE, h.live.look); assertEquals(1f, h.live.area.wide)
        val n = Hand(stay = true); n.show(sized(page("B.No. QZX90817", p = .6f))); assertEquals(Look.MIDDLE, n.live.look, "what it is must still be read")
        val e = Hand(step = 200, stay = true); val near = sized(page("COLDRIF SYRUP", "Paracetamol", "Batch No. SR-13")); val looks = List(3) { e.show(near); e.live.look }; assertNull(e.said.last().done); assertEquals(listOf(Look.NEAR, Look.NEAR), looks.take(2)); assertNotEquals(Look.NEAR, looks[2], "after two near looks the whole pack is looked at")
    }

    /** One chosen photo is looked at up to three times, but three looks are still one photo. */
    @Test fun `one unsure photo never says not listed`() {
        fun say(p: Page, ms: Long = 500): Step { var t = 0L; return Still.check(rows, clear, emptyList(), Still.LIMIT, { t }) { _, _, _ -> t += ms; p } }
        assertEquals(Answer.NOT_LISTED, (say(back) as Step.Done).verdict.answer); assertEquals(Hint.AGAIN, (say(page("SAMPLEX 500 TABLETS", "B.No. QZX90817", "MFG 05/2026", p = .8f)) as Step.Tell).hint)
        assertEquals(Answer.MATCH, (say(listed) as Step.Done).verdict.answer); assertTrue(say(front) is Step.Tell); for (scrap in listOf("SR13", "SR-13")) assertTrue(say(page("SAMPLEX GEL", scrap, p = .53f)) is Step.Tell, "a scrap without a label is no batch"); for (scrap in listOf("SR13", "SR-13")) assertTrue(say(page("COLDRIF SYRUP", scrap, "EXP 04/2027", p = .53f)) is Step.Tell, "also when the rest agrees"); val slow = say(back, 9000); assertTrue(slow is Step.Tell, "one look is not two")
    }

    /** Found on 200 real photos: small dates on crowded packs were left out, because only the 24 clearest lines are read. */
    @Test fun `a crowded pack without a batch gets a closer look, every second picture`() {
        val crowd = page(*Array(20) { "KEEP THIS LEAFLET ${'A' + it} WORD" }); val h = Hand(); assertFalse(h.live.closer)
        h.show(crowd); assertTrue(h.live.closer); h.show(crowd); assertFalse(h.live.closer); h.show(crowd); assertTrue(h.live.closer)
        h.show(back); assertFalse(h.live.closer, "the batch is there"); h.show(crowd); assertFalse(h.live.closer, "and it is remembered")
        val n = Hand(); n.show(front); assertFalse(n.live.closer, "three lines are no crowd")
    }

    /** One of 100 packs stayed behind the warning of the pack before it: every picture after the first was held back. */
    @Test fun `one glimpse of another batch does not stop the scan`() {
        val h = Hand(); h.show(page("COLDRIF SYRUP", "Batch No. SR-1377"), 2); val size = h.said.last().batch; assertEquals("SR-1377", size)
        h.show(page("COLDRIF SYRUP", "Batch No. SR-1399")); h.show(page("COLDRIF SYRUP", "EXP 09/2028"), 3); assertEquals("2028-09", h.said.last().exp, "what is shown next is still taken in")
        assertEquals("SR-1399", h.show(page("COLDRIF SYRUP", "Batch No. SR-1399"), 1).batch)
    }

    /** Three of 100 packs stayed behind the pack before them for up to five pictures: the label was read in one picture and lost in the next. */
    @Test fun `another batch is noticed when its label comes and goes`() {
        val with = page("COLDRIF SYRUP", "Batch No. SR-13", "EXP 04/2027", p = .84f); val without = page("COLDRIF SYRUP", "SR-13", "EXP 04/2027", p = .84f)
        assertTrue(Pick.fields(with.lines).labelled); assertFalse(Pick.fields(without.lines).labelled); assertTrue(Pick.fields(without.lines).spots.isNotEmpty())
        for ((a, b) in listOf(with to without, without to with)) { val h = Hand(); h.show(page("COLDRIF SYRUP", "B.No. QZX90817", "EXP 05/2028"), 3); assertEquals("QZX90817", h.said.last().batch)
            h.show(a); h.show(b); h.show(a); h.show(b); assertEquals(Answer.MATCH, h.said.last().answer(), h.said.takeLast(4).joinToString { "${it.answer()} ${it.batch}" }) }
        val same = Hand(); same.show(back, 3); same.show(page("SAMPLEX 500 TABLETS", "MH/2041-A", "Marketed by Bluehill Remedies"), 6); assertEquals("QZX90817", same.said.last().batch, "another number on the same pack changes nothing")
    }

    /** Two packs of one medicine, batches almost alike, held up one after the other. */
    @Test fun `almost the same batch is not the same pack`() {
        var n = 0; var fine = 0
        for (r in rows.filter { it.bare.length >= 7 && it.bare == it.batch && it.exp.isNotEmpty() && it.nameWords.isNotEmpty() && it.batch.takeLast(2).all(Char::isDigit) }.shuffled(Random(42)).take(60)) {
            val like = r.batch.dropLast(2) + "%02d".format((r.batch.takeLast(2).toInt() + 34) % 100); val name = r.brand.ifEmpty { r.product }.take(40); val exp = "EXP ${r.exp.substring(5)}/${r.exp.take(4)}"
            val h = Hand(); if (h.show(page(name, "Batch No. $like", exp), 4).answer() == Answer.MATCH) continue
            n++; val a = h.show(page(name, "Batch No. ${r.batch}", exp), 3)
            assertNotEquals(Answer.NOT_LISTED, a.answer(), "$like then ${r.batch}"); if (a.answer() == Answer.MATCH && Codes.fold(a.batch) == r.fold) fine++
        }
        println("$n listed packs shown right after an almost equal one: $fine MATCH, 0 not listed"); assertTrue(n >= 50 && fine >= n * .95, "$fine of $n")
    }

    /** The expiry of the pack before must not turn a listed batch into "not listed". */
    @Test fun `an expiry from the pack before never hides a listed one`() {
        val h = Hand(); h.show(page("EXP 05/2030"), 2); h.show(page("SAMPLEX TABLETS", "Batch No. SR-13"), 6) // the name does not help here, so only the date could hide it
        for (n in h.said) assertNotEquals(Answer.NOT_LISTED, n.answer()); assertEquals(Answer.NEAR, h.said.last().answer())
    }

    @Test fun `a warning stays until the person goes on`() {
        val h = Hand(); h.show(listed); h.show(back, 20); h.nothing(60_000); assertEquals(Answer.MATCH, h.said.last().answer()); assertEquals("SR-13", h.said.last().batch)
        h.live.forget(); assertEquals(Answer.NOT_LISTED, h.show(back, 2).answer())
    }

    @Test fun `after three seconds there is an answer or an instruction`() {
        for (step in listOf(200L, 700, 1500)) for (p in listOf(nobody, front, page("EXP 05/2028"), page("Batch No. 7A", p = .5f))) { val h = Hand(step); while (h.t < 3000 + step) h.show(p)
            assertTrue(h.said.last().let { it.done != null || it.hint != null || it.batch.isNotEmpty() }, "$step ms") ; h.nothing(3000 + 2 * step); assertTrue(h.said.last().let { it.done != null || it.hint != null }) }
    }

    @Test fun `one unsure picture never says not listed`() { val h = Hand(); assertNull(h.show(page("Batch No. QZX90817", p = .6f)).done); assertEquals("QZX90817", h.said.last().batch, "but the screen shows what was read"); assertEquals(Answer.NOT_LISTED, h.show(back).answer()) }

    /** Found on a phone: the answer went away and the scan began again when the phone was lowered. */
    @Test fun `the answer stays until the person goes on`() {
        val h = Hand(stay = true); assertEquals(Answer.NOT_LISTED, h.show(back, 2).answer()); val a = h.said.last()
        h.show(listed, 2); assertSame(a, h.said.last(), "another pack right after the answer"); h.show(page("ORBIDAL TABLETS", "Batch No. KTX40917", "EXP 11/2027"), 10); h.show(front, 5); h.show(listed, 10); h.nothing(60_000)
        assertSame(a, h.said.last()); assertTrue(h.live.rests); h.live.forget(); assertFalse(h.live.rests); assertEquals(Answer.MATCH, h.show(listed).answer())
    }

    @Test fun `after the answer a warning can only get stronger`() {
        val n = Hand(stay = true); n.until(page("COLDRIF SYRUP", "Batch No. SR-13")); assertEquals(Answer.NEAR, n.said.last().answer())
        assertEquals(Answer.MATCH, n.show(listed).answer(), "the same pack, now with its expiry")
        fun rank(x: Now) = listOf(Answer.NOT_LISTED, Answer.NEAR, Answer.MATCH).indexOf(x.answer())
        val rnd = Random(42); var answers = 0
        val some = listOf(front, back, date, nobody, listed, page("COLDRIF SYRUP", "Batch No. SR-13"), page("Batch No. SR-18", p = .6f), page("COLDRIF SYRUP", "Batch No. SR-73", "EXP 04/2027", p = .5f, or = '1'), page("ORBIDAL TABLETS", "Batch No. KTX40917", "EXP 11/2027"))
        repeat(200) { val h = Hand(300, stay = true); var was = -1
            repeat(40) { val now = rank(h.show(some[rnd.nextInt(some.size)])); assertTrue(now >= was, "$was to $now"); was = now }; if (was >= 0) answers++ }
        assertTrue(answers > 150, "only $answers answers")
    }

    /** Found on a phone: "Near match" for any object. Each of these holds a code that is on the list, or one letter beside it. */
    @Test fun `nothing is said about a thing that is no medicine`() {
        val codes = listOf("SR-13", "SR-73", "GB08DA1990", "FO1TJ062") + rows.filter { it.batch.length >= 5 && it.batch.any(Char::isDigit) }.shuffled(Random(42)).take(200).map { it.batch }
        for (c in codes) for (p in listOf(page("THE ART OF COOKING", c, "SECOND EDITION 1998"), page("ROAD WORKS AHEAD", "$c 24 KM"),
            page("CRUNCHY BISCUITS", "Batch No. $c", "BEST BEFORE 05/2031", "NUTRITION per 100 g: Protein 7 g, Energy 480 kcal, Sodium 210 mg", "FSSAI LIC. NO. 10012011000123", "Glucose syrup"))) {
            val h = Hand(stay = true); h.show(p, 20); assertNull(h.said.last().done, "$c ${p.lines.joinToString { it.text }}"); assertTrue(h.said.last().hint in setOf(Hint.MEDICINE, Hint.NAME), "$c ${h.said.last().hint}") }
        // A food supplement. With the batch and the name of a listed vitamin it would be asked about, and rightly so; with any other batch nothing is said.
        val oil = Hand(stay = true); oil.show(page("SOFTGEL CAPSULES", "Each capsule contains refined fish oil and Vitamin E", "Suggested Use: take 1 capsule daily", "Batch No. QZX90817", "EXP 10/2029"), 20); assertNull(oil.said.last().done)
        val h = Hand(stay = true); h.show(page("Batch No. QZX90817"), 2); assertEquals(Hint.NAME, h.said.last().hint); assertEquals(Answer.NOT_LISTED, h.show(front, 2).let { h.show(back).answer() }, "its other side says what it is")
    }

    /** A near match is no answer as long as one fact would settle it. */
    @Test fun `the missing fact is asked for before near match is said`() {
        val h = Hand(stay = true); val p = page("COLDRIF SYRUP", "Batch No. SR-13"); h.show(p, 2); val a = h.said.last(); assertNull(a.done); assertEquals(Ask.EXPIRY, a.ask); assertEquals("SR-13", a.batch)
        h.nothing(3000); assertEquals(Ask.EXPIRY, h.said.last().ask, "it is still asked for while the pack turns"); assertEquals(Answer.MATCH, h.show(page("COLDRIF SYRUP", "EXP 04/2027"), 2).answer())
        val n = Hand(stay = true); n.show(p, 2); n.nothing(Live.GIVE_UP + 700); assertEquals(Answer.NEAR, n.said.last().answer(), "nobody showed it: then it is said"); val from = n.said.indexOfFirst { it.ask != null }; assertTrue(n.said.take(from).all { it.done == null })
    }

    @Test fun `after eight seconds without a batch there is a choice`() {
        for (p in listOf(nobody, front, page("ROAD WORKS AHEAD"))) { val h = Hand(stay = true); h.show(p, 11); assertFalse(h.said.last().choose); h.show(p, 2); assertTrue(h.said.last().choose) }
    }

    @Test fun `the missing fact can be shown, and the warning comes back without it`() {
        val a = Hand(stay = true); a.until(page("COLDRIF SYRUP", "Batch No. SR-13")); a.nothing(5000)
        assertNull(a.live.more().done); assertFalse(a.live.rests); a.show(page("COLDRIF SYRUP", "EXP 04/2027"), 3); assertEquals(Answer.MATCH, a.said.last().answer(), "the batch is remembered")
        val b = Hand(stay = true); b.until(page("COLDRIF SYRUP", "Batch No. SR-13")); b.live.more(); b.show(page("KEEP UPRIGHT ALWAYS", "Marketed by Greenfield Lifesciences", "Kasauli Himachal"), 6); b.nothing(Live.GIVE_UP + 1000); assertEquals(Answer.NEAR, b.said.last().answer())
        val m = Hand(stay = true); m.show(listed); assertEquals(Answer.MATCH, m.live.more().answer(), "a match is not opened again")
    }

    @Test fun `turning the pack over does not wipe out its batch`() {
        val h = Hand(stay = true); h.show(page("SAMPLEX 500", "Marketed by Bluehill Remedies", "B.No. QZX90817", p = .6f)); assertNull(h.said.last().done)
        h.show(page("KEEP UPRIGHT ALWAYS", "Marketed by Greenfield Lifesciences", "Kasauli Himachal"), 4); assertEquals("QZX90817", h.said.last().batch); assertEquals(Answer.NOT_LISTED, h.show(back).answer())
    }

    @Test fun `the diary tells why, and no code or name`() {
        val h = Hand(stay = true); h.nothing(1400); h.show(front, 2); h.show(back, 2); val d = h.live.diary
        assertEquals(listOf(6, 2, 2, 1), listOf(d.pictures, d.empty, d.unlabelled, d.undecided)); assertEquals(700, d.wait); assertFalse(Regex("QZX|SAMPLEX|90817").containsMatchIn("$d"), "$d")
    }

    @Test fun `ten minutes without a stop`() {
        val rnd = Random(42); val h = Hand(300); val some = listOf(front, back, date, nobody, page("ORBIDAL TABLETS", "Batch No. KTX40917", "EXP 11/2027"), page("x", "88", "EXP", "B.No.", "MFG 13/2099"), page("COLDRIF SYRUP", "Batch No. SR-73", p = .5f, or = '1'))
        val t = System.nanoTime(); var slow = 0L
        repeat(2000) { val one = System.nanoTime(); h.show(some[rnd.nextInt(some.size)], 1, Sight(rnd.nextInt(9) == 0, rnd.nextInt(9) == 0, rnd.nextInt(3) == 0)); slow = maxOf(slow, (System.nanoTime() - one) / 1_000_000)
            assertNotEquals(Answer.MATCH, h.said.last().answer()) }
        println("2000 pictures: ${(System.nanoTime() - t) / 2_000_000_000.0} ms each, slowest $slow ms")
    }
}
