package drugsafe.brain

import java.io.File
import kotlin.test.*

class CareTest {
    private val lists = File("../app/src/main/assets/lists")
    private val rows by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() }.rows }
    private val official = listOf("https://www.who.int/", "https://www.nhs.uk/", "https://www.mha.gov.in/", "https://nhm.gov.in/", "https://www.aiims.edu/", "https://www.ipc.gov.in/")

    @Test fun `every sentence has an official source`() {
        for (f in Care.all) { assertTrue(official.any { Care.page(f.source).startsWith(it) }, "${f.id}: ${f.source}") }
        for (c in listOf("emergency", "ambulance", "poison", "report")) assertTrue(official.any { Care.page(Care.call(c).source).startsWith(it) }, c)
        assertEquals(Care.all.size, Care.all.map { it.id }.toSet().size)
    }
    @Test fun `the help numbers are the Indian ones`() = assertEquals(listOf("112", "108", "1800116117", "18001803024"), listOf("emergency", "ambulance", "poison", "report").map { Care.call(it).number })
    @Test fun `short, and never a promise, a dose or a diagnosis`() {
        for (f in Care.all) { for (s in f.en.split(". ")) assertTrue(s.split(" ").size <= 12, s)
            assertFalse(Regex("\\b(safe|fine|harmless|genuine|don't worry|you have|\\d+ ?(mg|ml|tablets?)|stop taking)\\b", RegexOption.IGNORE_CASE).containsMatchIn(f.en), f.en) }
    }
    @Test fun `every sentence has a draft in Tamil and Hindi, written in their own letters`() {
        for (f in Care.all) for ((l, letters) in listOf("ta" to '\u0B80'..'\u0BFF', "hi" to '\u0900'..'\u097F')) { val t = f.draft(l)!!
            assertTrue(t.count { it in letters } > t.length / 2, "${f.id} $l"); val said = t.split(". ", "। "); assertEquals(f.en.split(". ").size, said.size, "${f.id} $l"); for (s in said) assertTrue(s.split(" ").size <= 12, s) }
        assertNull(Care.all.first().draft("fr"))
    }
    @Test fun `every fault on the lists has advice, and poison is urgent`() {
        for (g in rows.map { it.group }.toSet()) assertTrue(g in Care.groups, g)
        assertTrue(Care.of("contaminated").now); assertTrue(rows.first { it.batch == "SR-13" }.let { Care.of(it.group) }.signs.any { it.id == "poison_urine" })
        assertFalse(Care.of("a new kind").now)
    }
    @Test fun `the doctor card repeats the list, word for word`() {
        val r = rows.first { it.batch == "SR-13" }; val c = Care.card(r, "31 December, 08:00").toMap()
        assertEquals("SR-13", c["Batch"]); assertEquals(r.reason, c["Official result"]); assertEquals("2027-04", c["Expiry"]); assertFalse("By" in c)
    }
}
