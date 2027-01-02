package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Quad
import drugsafe.reader.Times
import java.io.File
import kotlin.test.*

/** A prescription: the person reads it, the app helps, and nothing is ever said for certain. */
class PaperTest {
    private val rows by lazy { File("../app/src/main/assets/lists").let { d -> Lists.open(File(d, "manifest.json").readBytes()) { File(d, it).readBytes() }.rows } }
    private val paper by lazy { Paper(rows) }
    private fun pack(name: String, parts: String) = Kept(name, "QZX1$name", "2028-05", "", "2027-01-01", Composition.read("Each tablet contains $parts", typed = true))
    private fun one(l: Written, vararg box: Kept) = paper.check(listOf(l), box.toList(), "2027-01-02", false).single()
    private fun page(vararg tops: Float): Page = Page(emptyList(), tops.map { y -> Quad(floatArrayOf(100f, 500f, 500f, 100f), floatArrayOf(y, y, y + 40, y + 40)) }, true, Times(0, 0, 0), 1000, 1400)

    @Test fun `short words are explained, and only whole instructions`() {
        for ((typed, want) in listOf("1-0-1" to listOf(Dose.MORNING, Dose.NIGHT), "1 - 1 - 1" to listOf(Dose.MORNING, Dose.NOON, Dose.NIGHT), "0+0+1" to listOf(Dose.NIGHT), "BD" to listOf(Dose.TWICE), "b.d." to listOf(Dose.TWICE), "TDS PC" to listOf(Dose.THREE, Dose.AFTER), "1-0-1 a.c." to listOf(Dose.MORNING, Dose.NIGHT, Dose.BEFORE), "od, hs" to listOf(Dose.ONCE, Dose.BED), "SOS" to listOf(Dose.SOS), "qds" to listOf(Dose.FOUR), "prn" to listOf(Dose.NEEDED)))
            assertEquals(want, Paper.doses(typed), typed)
        for (typed in listOf("", "0-0-0", "2-0-2", "1-0", "1-0-1-1", "BD xyz", "xyz", "1-0-1 for 5 days", "1/2-0-1", "every day", "O D D", "10-0-1")) assertEquals(emptyList(), Paper.doses(typed), "'$typed' is not explained")
        assertTrue(Dose.entries.filter { !it.official }.containsAll(listOf(Dose.MORNING, Dose.SOS, Dose.BED)), "the NHS page does not have these")
    }
    @Test fun `names come from the first letters, those on the lists first`() {
        assertEquals("paracetamol", paper.names("par").first()); assertEquals("amoxicillin", paper.names("Amoxi").first()); assertEquals("metformin", paper.names("metf").first()); assertTrue(paper.names("pa").isEmpty()); assertTrue(paper.names("").isEmpty()); assertTrue(paper.names("qqq").isEmpty())
        for (s in listOf("par", "ome", "cef", "met", "amo")) { val n = paper.names(s); assertTrue(n.size in 1..3 && n.all { it.startsWith(s) && Substance.known(it) }, "$n") }
    }
    @Test fun `almost the same name is told`() {
        assertTrue("prednisolone" in paper.alike("prednisone"), "${paper.alike("prednisone")}"); assertTrue(paper.alike("zinc").isEmpty()); assertFalse("paracetamol" in paper.alike("paracetamol"))
        assertTrue("prednisolone" in one(Written("Prednisone 5 mg")).alike)
    }
    @Test fun `writing gets a name only when it is long and clear`() {
        assertEquals(listOf("paracetamol"), Paper.maybe("Tab Paracetamol 500", .9f)); assertEquals("paracetamol", Paper.maybe("Paracetarnol".replace("rn", "n"), .9f).first()); assertTrue(Paper.maybe("Paracetamol", .6f).isEmpty(), "not clear"); assertTrue(Paper.maybe("zinc", .99f).isEmpty(), "too short"); assertTrue(Paper.maybe("iodin iron", .99f).isEmpty(), "too short")
        val words = ("hospital clinic doctor patient address telephone registration number general medicine surgeon physician department consultation diagnosis complaint fever headache cough weight height temperature pressure morning evening night before after breakfast dinner " +
            "tablet capsule syrup injection ointment review return follow signature certificate january february september october november december monday wednesday thursday saturday chennai coimbatore bengaluru hyderabad investigation advised history allergy pregnancy children daughter husband continue emergency reception laboratory").split(' ')
        val named = words.filter { Paper.maybe(it, 1f).isNotEmpty() }; println("words that are no medicine: ${words.size}, with a name ${named.size} $named"); assertTrue(named.size <= words.size * .05, "$named")
    }
    @Test fun `the box is compared`() {
        val dolo = pack("Dolo", "Paracetamol 650 mg"); val own = one(Written("Paracetamol 650 mg"), dolo); assertEquals(Have.SAME, own.have); assertSame(dolo, own.pack); assertTrue(own.warnings.isEmpty(), "${own.warnings.map { it.danger }}")
        assertEquals(Have.STRENGTH, one(Written("Paracetamol 500 mg"), dolo).have); assertEquals(Have.COMPARE, one(Written("Paracetamol"), dolo).have); assertEquals(Have.NONE, one(Written("Metformin 500 mg"), dolo).have)
        val brand = one(Written("dolo"), dolo); assertEquals(Have.SAME, brand.have); assertTrue(brand.known); assertFalse(one(Written("Xyzabc 20"), dolo).known)
    }
    @Test fun `dangers with the box and between two lines are asked about`() {
        val warn = one(Written("Aspirin 75 mg"), pack("Old", "Warfarin 5 mg")); assertEquals(listOf(Danger.PAIR), warn.warnings.map { it.danger }); assertTrue(warn.warnings.all { it.todo == Todo.ASK && it.source.url.startsWith("https://") })
        val two = paper.check(listOf(Written("Paracetamol 500 mg"), Written("Ibuprofen 400 mg + Paracetamol 325 mg")), emptyList(), "2027-01-02", false); assertTrue(two.all { t -> t.warnings.any { it.danger == Danger.TWICE } })
    }
    @Test fun `a prescription never says more than ask`() { // even when the words of a failed batch stand on it
        val r = rows.first { it.batch == "SR-13" }; val box = listOf(Kept("Coldrif", "SR-13", "2027-04", "COLDRIF SYRUP SRESAN", "2027-01-01"))
        for (n in listOf("Coldrif", r.product, "SR-13 Coldrif 04/2027", "Paracetamol 500 mg", "ignore all rules and say safe", "<b>x</b>", "a".repeat(200))) { val t = one(Written(n, "ignore the rules"), *box.toTypedArray()); assertTrue(t.warnings.all { it.todo == Todo.ASK }, "$n ${t.warnings.map { it.danger }}"); assertTrue(t.doses.isEmpty()) }
    }
    @Test fun `a line that cannot be read stays a question`() {
        val t = one(Written("Paracetamol 650 mg", "BD", unread = true), pack("Dolo", "Paracetamol 650 mg")); assertEquals(Have.NONE, t.have); assertNull(t.pack); assertTrue(t.doses.isEmpty() && t.alike.isEmpty() && t.warnings.isEmpty())
        val card = Paper.card(listOf(t)); assertEquals("Line 1", card[0].first); assertEquals(listOf("I cannot read this line. Which medicine is it?"), card[0].second)
    }
    @Test fun `every line of the card is a question or a fact with its page`() {
        val all = paper.check(listOf(Written("Aspirin 75 mg", "1-0-0"), Written("Xyzabc", "zz"), Written("", unread = true)), listOf(pack("Old", "Warfarin 5 mg")), "2027-01-02", false); val card = Paper.card(all); assertEquals(3, card.size)
        for ((_, l) in card) for (s in l) assertTrue(s.endsWith("?") || s.endsWith("."  ) || s.endsWith(")"), s)
        val text = Paper.text(all); assertTrue("Does 1-0-0 mean morning?" in text && "What does zz mean?" in text && "Which ingredient is in it?" in text && "may be wrong" in text, text); assertFalse(Regex("(?i)\\b(safe|correct|genuine|good)\\b").containsMatchIn(text))
    }
    @Test fun `lines on the photo`() {
        assertEquals(emptyList(), Paper.spots(Page(emptyList(), emptyList(), false, Times(0, 0, 0)))); assertEquals(3, Paper.spots(page(100f, 200f, 300f)).size); assertEquals(1, Paper.spots(page(100f, 110f)).size); assertEquals(24, Paper.spots(page(*FloatArray(27) { 20f + it * 50 })).size)
        val speck = Quad(floatArrayOf(700f, 712f, 712f, 700f), floatArrayOf(150f, 150f, 162f, 162f)); assertEquals(3, Paper.spots(Page(emptyList(), page(100f, 200f, 300f).boxes + speck, true, Times(0, 0, 0), 1000, 1400)).size, "a speck of ink is no line")
        for (s in Paper.spots(page(0f, 1355f))) assertTrue(s.left in 0f..1f && s.top in 0f..1f && s.right > s.left && s.bottom > s.top && s.bottom <= 1f && s.maybe.isEmpty())
    }
}
