package drugsafe.brain

import java.io.File
import kotlin.test.*

class ShelfTest {
    private val lists = File("../app/src/main/assets/lists")
    private val rows by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() }.rows }
    private fun kept(name: String, text: String = name, batch: String = "ZZ90817", exp: String = "2028-05") = Kept(name, batch, exp, text, "2026-12-31")

    @Test fun `a kept medicine turns red when a new list names it`() {
        val k = kept("Coldrif Syrup", "COLDRIF SYRUP SRESAN PHARMACEUTICAL", "SR-13", "2027-04")
        assertEquals(Answer.NOT_LISTED, Shelf(rows.filter { it.batch != "SR-13" }).check(k).answer); assertEquals(Answer.MATCH, Shelf(rows).check(k).answer)
    }
    @Test fun `the same ingredient under two names`() {
        val s = Shelf(rows); val a = kept("Dolo 650", "DOLO 650 PARACETAMOL TABLETS IP"); val b = kept("Coldrif", "COLDRIF SYRUP Paracetamol, Phenylephrine Hydrochloride, Chlorpheniramine"); val c = kept("Telma 40", "TELMISARTAN TABLETS IP")
        assertEquals(listOf("paracetamol"), s.twice(listOf(a, b, c)).map { it.first }); assertEquals(2, s.twice(listOf(a, b)).single().second.size)
        assertTrue(s.twice(listOf(a, a, c)).isEmpty(), "two packs of one medicine")
        assertEquals(setOf("paracetamol"), s.ingredients("Acetaminophen 500 mg"))
    }
    @Test fun `forms and salts are no ingredients`() {
        for (w in Shelf(rows).ingredients("Sodium Chloride tablets capsules injection hydrochloride syrup oral suspension sterile hospital orally colour sublingual acetyl")) fail(w)
        println(Shelf(rows).ingredients(rows.joinToString(" ") { it.product }).sorted())
    }
    @Test fun `expiry counts to the end of the month`() {
        assertFalse(Shelf.over("2026-12", "2026-12-31")); assertTrue(Shelf.over("2026-12", "2027-01-01")); assertTrue(Shelf.soon("2027-01", "2026-12-31")); assertFalse(Shelf.soon("2027-05", "2026-12-31")); assertFalse(Shelf.over("", "2026-12-31"))
    }
}
