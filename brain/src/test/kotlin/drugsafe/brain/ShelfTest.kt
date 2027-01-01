package drugsafe.brain

import java.io.File
import kotlin.test.*

class ShelfTest {
    private val lists = File("../app/src/main/assets/lists")
    private val rows by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() }.rows }
    private fun kept(name: String, text: String = name, batch: String = "ZZ90817", exp: String = "2028-05") = Kept(name, batch, exp, text, "2026-12-31")

    private fun said(rows: List<Row>, k: Kept) = Box(rows).check(listOf(k), "2026-12-31").single()

    @Test fun `a kept medicine turns red when a new list names it`() {
        val k = kept("Coldrif Syrup", "COLDRIF SYRUP SRESAN PHARMACEUTICAL", "SR-13", "2027-06")
        assertEquals(Answer.NOT_LISTED, said(rows.filter { it.batch != "SR-13" }, k).verdict.answer)
        val c = kept("Coldrif Syrup", "COLDRIF SYRUP SRESAN PHARMACEUTICAL", "SR-13", "2027-04"); assertEquals(Answer.MATCH, said(rows, c).verdict.answer); assertEquals(Todo.NO, said(rows, c).todo)
    }
    @Test fun `the reminder comes on the 25th, and the list is old after two months`() {
        for ((today, next) in listOf("2027-01-02" to "2027-01-25", "2027-01-25" to "2027-02-25", "2026-12-31" to "2027-01-25", "2027-11-26" to "2027-12-25")) assertEquals(next, Shelf.remind(today), today)
        assertEquals(2, Shelf.months("2026-11", "2027-01-02")); assertEquals(1, Shelf.months("2026-12", "2027-01-02")); assertEquals(0, Shelf.months("", "2027-01-02"))
    }
    @Test fun `expiry counts to the end of the month`() {
        assertFalse(Shelf.over("2026-12", "2026-12-31")); assertTrue(Shelf.over("2026-12", "2027-01-01")); assertTrue(Shelf.soon("2027-01", "2026-12-31")); assertFalse(Shelf.soon("2027-05", "2026-12-31")); assertFalse(Shelf.over("", "2026-12-31"))
    }
}
