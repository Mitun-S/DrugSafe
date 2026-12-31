package drugsafe.brain

import java.io.File
import java.util.Random
import kotlin.test.*

val lists = File("../app/src/main/assets/lists")
val official by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() } }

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
            "foreign key" to { Lists.open(m.toByteArray(), "ab".repeat(32), good) }, "seals swapped" to { Lists.open(m.replace(sig[0], "x").replace(sig[1], sig[0]).replace("\"x\"", "\"${sig[1]}\"").toByteArray(), file = good) },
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
        for ((s, d) in listOf("EXP.APR-27" to "2027-04", "EXP 05/2027" to "2027-05", "15.05.27" to "2027-05", "MRP RS 309.18 EXP 05.27" to "2027-05", "MFD:AUG.2025" to "2025-08", "05MAY27" to "2027-05")) assertEquals(listOf(d), Pick.dates(s), s)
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
}
