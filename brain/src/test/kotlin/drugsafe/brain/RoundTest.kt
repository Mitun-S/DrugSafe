package drugsafe.brain

import drugsafe.reader.Page
import kotlin.test.*

/** Pack after pack, held up by a hand. One picture takes 500 ms here. All packs but the listed ones are made up. */
class RoundTest {
    private inner class Hand { var t = 0L; val round = Round(official.rows, today = "2027-01-02", clock = { t }); var now = Now()
        fun show(p: Page, times: Int = 1): Hand { repeat(times) { t += 500; now = round.add(p, clear) }; return this }
        fun away(ms: Long = 1000) = show(nobody, (ms / 500).toInt()) }
    private fun made(name: String, mg: String, batch: String, exp: String, maker: String) = page("$name TABLETS IP", "Each tablet contains $name IP $mg mg", "B.No. $batch", "EXP $exp", "Mfd by $maker")
    private val a = made("TELMISARTAN", "40", "QZX90817", "05/2028", "ARVION REMEDIES SOLAN"); private val b = made("METFORMIN", "500", "KTX40917", "11/2028", "KESTREL LIFECARE BADDI"); private val c = made("AMLODIPINE", "5", "BWL77310", "03/2029", "NORTHWIND PHARMA INDORE")
    private val listed = page("COLDRIF SYRUP", "Batch No. SR-13", "EXP 04/2027", "SRESAN PHARMACEUTICAL MANUFACTURER")
    private fun Hand.batches() = round.packs.map { it.batch }

    @Test fun `ten packs, one after the other, without a tap`() {
        val h = Hand(); val all = listOf(a, b, listed, c) + (1..6).map { made("LOSARTAN", "${it * 25}", "MRV${it}582$it", "0$it/2029", "TAMARIND BIOTECH HOSUR") }
        for (p in all) h.show(p, 4).away(); assertEquals(listOf("QZX90817", "KTX40917", "SR-13", "BWL77310") + (1..6).map { "MRV${it}582$it" }, h.batches())
        val m = h.round.packs[0]; assertEquals("2028-05", m.exp); assertEquals("telmisartan 40 mg", m.contents.parts.joinToString { "${it.name} ${it.amount}" }); assertEquals(Answer.MATCH, h.round.packs[2].said); assertTrue(h.round.packs[2].row.isNotEmpty())
        assertEquals(Todo.NO, Box(official.rows).check(h.round.finish(), "2027-01-02").first().todo)
    }
    @Test fun `the next pack is noticed without an empty view between them`() { val h = Hand(); h.show(a, 4).show(b, 6).show(listed, 6).show(c, 6); assertEquals(listOf("QZX90817", "KTX40917", "SR-13", "BWL77310"), h.batches()) }
    @Test fun `the same pack is not counted twice`() {
        val h = Hand(); h.show(a, 30); assertEquals(1, h.batches().size); assertFalse(h.round.again); h.away().show(a, 4); assertEquals(1, h.batches().size); assertTrue(h.round.again); h.away().show(b, 4); assertFalse(h.round.again); h.away().show(a, 4); assertEquals(2, h.batches().size); assertTrue(h.round.again)
    }
    @Test fun `packs of one maker with almost the same batch are two packs`() { val h = Hand(); h.show(made("TELMISARTAN", "40", "GTF1234A", "05/2028", "ARVION SOLAN"), 4).away().show(made("TELMISARTAN", "40", "GTF1235A", "05/2028", "ARVION SOLAN"), 4); assertEquals(listOf("GTF1234A", "GTF1235A"), h.batches()) }
    @Test fun `a near match is kept when the person goes on without the missing fact`() {
        val h = Hand(); h.show(page("COLDRIF SYRUP", "Batch No. SR-13"), 4); assertNull(h.now.done, "the date is asked for first"); assertEquals(0, h.batches().size)
        h.away().show(a, 5); h.round.finish(); val near = h.round.packs.single { it.batch == "SR-13" }; assertEquals(Answer.NEAR, near.said); assertTrue("QZX90817" in h.batches())
        assertEquals(Todo.ASK, Box(official.rows).check(h.round.packs, "2027-01-02").single { it.kept === near }.todo)
        val e = Hand(); e.show(page("COLDRIF SYRUP", "Batch No. SR-13"), 3); assertEquals(listOf("SR-13"), e.round.finish().map { it.batch }, "also when it was the last one")
    }
    @Test fun `things that are no medicine are not counted`() { val h = Hand(); h.show(page("CREAM BISCUITS", "Batch No. QZX90817", "Best before 05/2028", "NUTRITION per serving ENERGY KCAL"), 20).away().show(page("ROAD WORKS AHEAD", "SR-13 24 KM"), 20); assertTrue(h.round.finish().isEmpty()) }
}
