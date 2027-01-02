package `in`.codersnextdoor.drugsafe

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import drugsafe.brain.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws every screen as a picture, without a phone. The answers come from the real rule and the real lists, not from made-up text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h740dp-xhdpi", application = Application::class)
class ScreensTest {
    private val lists = File("src/main/assets/lists")
    private val official by lazy { Lists.open(File(lists, "manifest.json").readBytes()) { File(lists, it).readBytes() } }
    private fun answer(batch: String, exp: String, text: String): Step.Done { val p = Pack(listOf(batch), exp, text); val v = Rule.decide(p, official.rows); return Step.Done(v, p, Scan.ask(v), 1400, 2) }
    private val match by lazy { answer("SR-13", "2027-04", "COLDRIF SYRUP SRESAN PHARMACEUTICAL MANUFACTURER") }
    private val near by lazy { answer("SR-13", "", "COLDRIF SYRUP") }
    /** One letter other than a listed code, and the picture is not clear about it. */
    private val look by lazy { val p = Pack(listOf("SR-73"), "2027-04", "COLDRIF SYRUP"); val v = Rule.decide(p, official.rows, { _, _ -> -2.0 }); Step.Done(v, p, Scan.ask(v), 1400, 2) }
    private val none by lazy { answer("KTX40917", "2028-05", "PARACETAMOL TABLETS IP 500 MG") }

    /** A batch and an expiry that were found in the middle of the view. */
    private val lit by lazy {
        fun box(y: Float) = drugsafe.reader.Quad(floatArrayOf(250f, 620f, 620f, 250f), floatArrayOf(y, y + 8, y + 52, y + 44))
        Seen(MIDDLE, 1000, 800, listOf(box(330f), box(400f))) }
    @Composable private fun Pack() { val b = javaClass.getResourceAsStream("/pack.jpg")!!.use { BitmapFactory.decodeStream(it) }; Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }

    @get:org.junit.Rule val screen = createComposeRule()
    private fun draw(name: String, dark: Boolean = false, big: Float = 1f, hint: Hint? = null, done: Step.Done? = null, ask: Ask? = null, choose: Boolean = false, batch: String = done?.pack?.batches?.first() ?: "", exp: String = done?.pack?.exp ?: "") =
        page(name, dark, big) { ScanView(official.month, if (batch.isEmpty()) null else lit, Now(batch, exp, done, hint, ask = ask, choose = choose), false, {}, {}, onTook = {}, onKeep = {}) { Pack() } }

    private fun page(name: String, dark: Boolean = false, big: Float = 1f, view: @Composable () -> Unit) {
        screen.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, big)) { Look(dark, view) } }
        screen.onRoot().captureRoboImage("build/screens/$name.png")
        val all = faults(); if (all.isNotEmpty()) File("build/screens/found.txt").appendText("$name\n" + all.joinToString("") { "  $it\n" }); assertTrue("$name: $all", all.isEmpty())
    }

    /** Every button is at least 48 dp by itself, and none of our words is cut off or broken in the middle. Text of the official lists may end with dots. */
    private fun faults(): List<String> {
        val dp = screen.density.density
        val small = screen.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.size.width < 47.5f * dp || it.size.height < 47.5f * dp }.map { "small: ${it.size.width / dp} x ${it.size.height / dp} ${it.config}" }
        val texts = screen.onAllNodes(SemanticsMatcher("text") { SemanticsProperties.Text in it.config }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n -> ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) } }
        return small + texts.filter { it.layoutInput.text.text !in theirs }.mapNotNull { t -> val s = t.layoutInput.text.text; if (cutOff(t)) "cut off: $s" else if (broken(t) || torn(t)) "broken: $s (${t.size}, ${t.lineCount} lines, ${t.multiParagraph.height} high)" else null }
    }
    private val theirs by lazy { official.rows.flatMap { listOf(it.product, it.maker, it.reason, it.brand, it.batch, short(it)) }.toSet() }
    /** Compose's own hasVisualOverflow compares with the widest room a text may take, so it is true for short words as well. Here the lines themselves are measured. */
    private fun cutOff(t: TextLayoutResult) = t.multiParagraph.didExceedMaxLines || t.multiParagraph.height > t.size.height + 1 || (0 until t.lineCount).any { t.isLineEllipsized(it) || t.getLineEnd(it, visibleEnd = true).let { e -> val a = t.getLineStart(it); e > a && t.getBoundingBox(e - 1).right - t.getBoundingBox(a).left > t.size.width + 1 } } // its own width, because centred words are handed back in a wider box; the space at the end does not count
    private fun ofWord(c: Char) = c.isLetterOrDigit() || c.category.code.startsWith("M") // a batch number may not break either; Tamil and Hindi letters can end in a mark
    private fun broken(t: TextLayoutResult): Boolean { val s = t.layoutInput.text.text; return (0 until t.lineCount - 1).any { val e = t.getLineEnd(it); e in 1 until s.length && ofWord(s[e - 1]) && ofWord(s[e]) } }

    /** Compose works the lines out again for this check. When the text on the screen is taller than that by a whole line, it was drawn with one line more: a word broke. A text with a forced height would look the same, the app has none. */
    private fun torn(t: TextLayoutResult) = t.size.height - t.multiParagraph.height > .7f * (t.getLineBottom(0) - t.getLineTop(0))

    /** The check itself, on texts and a button that are wrong on purpose, and on one that is right. */
    @Test fun theCheckSeesFaults() {
        var now by mutableStateOf<@Composable () -> Unit>({}); screen.setContent { now() }
        fun of(v: @Composable () -> Unit): String { now = v; screen.waitForIdle(); return faults().joinToString().also { File("build/screens").mkdirs(); File("build/screens/self_check.txt").appendText("$it\n") } }
        assertTrue("dots", "cut off" in of { Text("Do not use this medicine", Modifier.width(60.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) })
        assertTrue("height", "cut off" in of { Text("Do not use this medicine", Modifier.width(60.dp).height(12.dp)) })
        assertTrue("inside a word", "broken" in of { Text("Unmistakably", Modifier.width(30.dp)) })
        assertTrue("a tight Hindi word", "broken" in of { Text("सूची", style = Type.title) })
        assertTrue("inside a Tamil word", "broken" in of { Text("தேர்ந்தெடுங்கள்", Modifier.width(44.dp)) })
        assertTrue("inside a batch number", "broken" in of { Look(false) { Text("XAS70335", Modifier.width(60.dp), style = Type.strong) } })
        assertTrue("small", "small" in of { Text("Go", Modifier.clickable { }.size(30.dp)) })
        assertEquals("", of { Look(false) { Say("Do not use this medicine", Ink.soft, Ink.quiet, Modifier.width(150.dp)) { } } })
        assertEquals("", of { Look(false) { Back(Ink.quiet) { } } })
        assertEquals("", of { Look(false) { Text("Scan", style = Type.strong, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } })
    }
    private val coldrif by lazy { official.rows.first { it.batch == "SR-13" } }; private val germs by lazy { official.rows.first { it.group == "not_sterile" } }; private val search by lazy { Search(official.rows) }
    private val home by lazy { listOf(Kept("Coldrif", "SR-13", "2027-04", "COLDRIF SYRUP SRESAN PHARMACEUTICAL MANUFACTURER PARACETAMOL", "2026-12-31"), Kept("Samplex 500", "QZX90817", "2028-05", "SAMPLEX PARACETAMOL TABLETS IP", "2026-12-31"), Kept("Eye drops", "ZZT5521", "2026-10", "EYE DROPS", "2026-12-31")) }
    private fun kept(print: String, batch: String, exp: String, name: String = "") = Gathered().let { g -> g.add(print); Kept(name, batch, exp, print, "2026-12-31", g.now()) }
    /** A made box with every kind of warning. Only the Coldrif row and the order are real. */
    private val full by lazy { home + listOf(kept("DOLORIN Each tablet contains Paracetamol IP 650 mg", "QZX90101", "2028-09"), kept("Each tablet contains Cetirizine HCl 5 mg Phenylephrine HCl 10 mg Paracetamol 325 mg", "QZX90102", "2028-09"),
        kept("Warfarin Sodium Tablets IP 5 mg", "QZX90103", "2028-09"), kept("Aspirin Tablets IP 75 mg", "QZX90104", "2028-09"), kept("Metformin Hydrochloride Tablets IP 500 mg", "QZX90105", "2027-01"), kept("TABLETS", "QZX90106", "2028-09")) }
    @Composable private fun Mine(all: List<Kept>, child: Boolean? = null) = BoxView(remember { Box(official.rows) }.check(all, "2026-12-31", child), official.month, null, child, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, false, {}, {})

    @Test fun took() = page("a_took_poison") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test fun tookGerms() = page("a_took_germs") { TookView(germs, null, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w320dp-h1400dp-xhdpi") fun tookBig() = page("a_took_big_letters", big = 2f) { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w360dp-h1300dp-xhdpi") fun tookLong() = page("a_took_whole") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test fun card() = page("b_card") { CardView(coldrif, taken(Taken.TODAY, java.time.LocalDate.of(2026, 12, 31)), {}) }
    @Test fun mine() { check(Box(official.rows).check(home, "2026-12-31").first().todo == Todo.NO); page("c_mine") { Mine(home) } }
    @Test fun mineNight() = page("c_mine_night", dark = true) { Mine(home) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun mineBig() = page("c_mine_big_letters", big = 2f) { Mine(home) }
    @Test fun mineEmpty() = page("c_mine_empty") { Mine(emptyList()) }
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun boxFull() { val all = Box(official.rows).check(full, "2026-12-31"); val seen = all.flatMap { c -> c.warnings.map { it.danger } }.toSet(); check(seen.containsAll(Danger.entries - Danger.UNSURE)) { "$seen" }; page("c_box_whole") { Mine(full) } }
    @Test @Config(qualifiers = "ta-rIN-w360dp-h3400dp-xhdpi") fun boxTamil() = page("c_ta_box_whole") { Mine(full, true) }
    @Test @Config(qualifiers = "hi-rIN-w360dp-h3400dp-xhdpi") fun boxHindi() = page("c_hi_box_whole") { Mine(full, false) }
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun boxTamilBig() = page("c_ta_box_big", big = 2f) { Mine(full) }
    @Test fun edit() = page("d_edit") { EditView(full[3], {}, {}, {}) }
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun editTamil() = page("d_ta_edit_big", big = 2f) { EditView(full[3], {}, {}, {}) }
    private fun round(name: String, packs: Int, again: Boolean = false, big: Float = 1f, done: Step.Done? = null, hint: Hint? = null) =
        page(name, big = big) { ScanView(official.month, if (done == null) null else lit, Now(done?.pack?.batches?.first() ?: "", done?.pack?.exp ?: "", done, hint), false, {}, {}, onTook = {}, onKeep = {}, tour = Tour(packs, again)) { Pack() } }
    @Test fun round() = round("1_round", 5, done = none)
    @Test fun roundStart() = round("1_round_start", 0)
    @Test fun roundListed() = round("1_round_listed", 3, done = match)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun roundBig() = round("1_round_big", 12, again = true, big = 2f, done = none)
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun roundTamil() = round("1_ta_round_big", 12, again = true, big = 2f, done = none)
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun roundHindi() = round("1_hi_round", 1, hint = Hint.MEDICINE)
    private val lines get() = listOf(BillLine(Kept("DOLORIN 650 TAB", "QZX90101", "2028-09", "", ""), true, true), BillLine(Kept("TELMAVIO 40", "KTX40917", "2027-11", "", ""), true, true), BillLine(Kept("COFTARA SYP 100ML", "BD-77", "", "", ""), false, false))
    private val hand by lazy { BitmapFactory.decodeFile("../demo/box/bill.jpg").asImageBitmap() }
    private val asked by lazy { listOf(Written("Aspirin 75 mg", "1-0-0"), Written("Prednisone 5 mg", "BD PC"), Written("Xyzabc", "zz"), Written("", unread = true)) }
    private val cutOut by lazy { listOf(Writing(.05f, .22f, .9f, .27f, emptyList()), Writing(.05f, .27f, .9f, .32f, listOf("paracetamol"))) }
    private val sheet by lazy { PaperState(photo = hand, spots = cutOut, lines = asked.map { PaperLine(it, null) }, open = true) }
    @Composable private fun Sheet(s: PaperState, t: List<Told> = Paper(official.rows).check(s.lines.map { it.line }, full, "2026-12-31")) = PaperView(s, t, {}, {}, {}, { _, _ -> }, {}) {}
    @Composable private fun Menu() = MenuView({}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    @Test fun menu() = page("q_menu") { Menu() }
    @Test @Config(qualifiers = "w360dp-h1700dp-xhdpi") fun menuWhole() = page("q_menu_whole") { Menu() }
    @Test @Config(qualifiers = "ta-rIN-w360dp-h1700dp-xhdpi") fun menuTamil() = page("q_ta_menu") { Menu() }
    @Test @Config(qualifiers = "w360dp-h1900dp-xhdpi") fun paperWhole() = page("q_paper") { Sheet(sheet) }
    private fun bill(name: String, s: BillState, big: Float = 1f) = page(name, big = big) { BillView(s, {}, {}, {}, {}, {}, {}) }
    @Test fun billStart() = bill("l_bill", BillState())
    @Test fun billLines() = bill("l_bill_lines", BillState(lines = lines))
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun billTamil() = bill("l_ta_bill_big", BillState(lines = lines), 2f)
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun billHindi() = bill("l_hi_bill_none", BillState(trouble = R.string.bill_none))
    @Test fun toShop() = page("m_shop_card") { NoteView(R.string.shop_card, Note.shop(home[0], coldrif).map { it.first to listOf(it.second) }, onShare = {}, onBack = {}) }
    @Test fun toPharmacist() = page("m_pharmacist") { val all = Box(official.rows).check(full, "2026-12-31"); NoteView(R.string.card, Note.box(all), Note.sources(all), {}, {}) }
    @Test fun throwAway() = page("n_throw") { ThrowView {} }
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun throwTamil() = page("n_ta_throw_big", big = 2f) { ThrowView {} }
    @Test fun keep() = page("d_keep") { KeepView(Kept("Paracetamol", "QZX90817", "2028-05", "", ""), {}, {}) }
    @Test fun recalls() = page("e_recalls") { RecallsView(official, search, "", {}, {}, {}, {}, {}) }
    @Test fun recallsFind() { check(search.find("SR-13").first().batch == "SR-13"); page("e_recalls_find") { RecallsView(official, search, "SR-13", {}, {}, {}, {}, {}) } }
    @Test fun recallsNone() = page("e_recalls_none") { RecallsView(official, search, "QZX90817", {}, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun recallsBig() = page("e_recalls_big_letters", big = 2f) { RecallsView(official, search, "", {}, {}, {}, {}, {}) }
    @Test fun row() = page("f_row") { RowView(coldrif, {}, {}) }

    /** The ways beside the live camera, and passing the list on. */
    private val typed get() = Typed().apply { batch = "SR-13"; name = "Coldrif"; date = "04/2027" }
    @Test fun type() = page("j_type") { TypeView(typed, {}, {}) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun typeBig() = page("j_type_big_letters", big = 2f) { TypeView(Typed(), {}, {}) }
    private fun result(name: String, d: Step.Done, big: Float = 1f) = page(name, big = big) { ResultView(d, official.month, {}, {}, {}, {}, {}) }
    @Test fun resultMatch() = result("j_result_match", answer("SR-13", "2027-04", "Coldrif"))
    @Test fun resultNear() = result("j_result_near", answer("SR-13", "", ""))
    @Test fun resultNone() = result("j_result_none", none)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun resultBig() = result("j_result_big_letters", none, 2f)
    @Test fun photoNone() = page("j_photo_none") { PhotoView(R.string.photo_none, {}, {}) }
    private val code by lazy { drawn(Relay.Sender(Relay.wrap(listOf(Sealed(official.month, "0".repeat(128), File(lists, "update-2026-11.json").readBytes())))).part(3)) }
    @Test fun pass() = page("k_pass") { PassView(official.month, {}, {}, {}, {}, null, {}) }
    @Test fun show() = page("k_show") { ShowView(code, official.month, {}) }
    @Test fun showNight() = page("k_show_night", dark = true) { ShowView(code, official.month, {}) }
    @Test fun take() = page("k_take") { TakeView(Taking(31, 53), {}, {}, {}) { Image(code.asImageBitmap(), null, Modifier.fillMaxSize()) } }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun takeBig() = page("k_take_big_letters", big = 2f) { TakeView(Taking(trouble = R.string.pass_gap), {}, {}, {}) {} }
    @Test @Config(qualifiers = "ta-rIN-w360dp-h740dp-xhdpi") fun takeTamil() = page("k_ta_done") { TakeView(Taking(month = official.month), {}, {}, {}) {} }
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun passTamil() = page("k_ta_pass_big", big = 2f) { PassView(official.month, {}, {}, {}, {}, null, {}) }
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun typeHindi() = page("j_hi_type") { TypeView(Typed(), {}, {}) }

    /** Every screen that a person can come to, by name. */
    private fun scans(): List<Pair<String, @Composable () -> Unit>> {
        fun v(n: Now, tour: Tour? = null, lights: Seen? = lit): @Composable () -> Unit = { ScanView(official.month, lights, n, false, {}, {}, onTook = {}, onKeep = {}, tour = tour) { Pack() } }
        fun say(d: Step.Done) = Now(d.pack.batches.first(), d.pack.exp, d)
        return listOf("scan_start" to v(Now(), lights = null), "scan_batch" to v(Now("SR-13", "2027-04")), "scan_long" to v(Now("GTDI606825", "2028-09")), "scan_asks" to v(Now("SR-13", ask = Ask.EXPIRY)), "scan_asks_name" to v(Now("SR-13", ask = Ask.NAME)), "scan_asks_maker" to v(Now("SR-13", ask = Ask.MAKER)), "scan_chooses" to v(Now(hint = Hint.MEDICINE, choose = true), lights = null), "match" to v(say(match)), "near" to v(say(near)), "near_letter" to v(say(look)), "not_listed" to v(say(none)),
            "round_start" to v(Now(), Tour(0, false), null), "round_next" to v(say(none), Tour(5, false)), "round_same" to v(say(none), Tour(12, true)), "round_chooses" to v(Now(hint = Hint.SHOW_BATCH, choose = true), Tour(3, false), null)) + Hint.entries.map { "hint_${it.name.lowercase()}" to v(Now(hint = it), lights = null) } }
    private fun pages(): List<Pair<String, @Composable () -> Unit>> { val shop = Stock.check(Stock.read(File("../demo/shop_test.csv").readBytes()).let { it + Item("Made syrup", "", "2026-01", "", "", "") }, official.rows, "2026-12-31").sortedBy { it.answer }; val all = Box(official.rows).check(full, "2026-12-31")
        fun take(t: Taking): @Composable () -> Unit = { TakeView(t, {}, {}, {}) { Image(code.asImageBitmap(), null, Modifier.fillMaxSize()) } }
        fun lists(s: String): @Composable () -> Unit = { RecallsView(official, search, s, {}, {}, {}, {}, {}) }
        fun typed(d: Step.Done): @Composable () -> Unit = { ResultView(d, official.month, {}, {}, {}, {}, {}) }
        return listOf<Pair<String, @Composable () -> Unit>>("box" to { Mine(full) }, "box_child" to { Mine(full, true) }, "box_no_child" to { Mine(home, false) }, "box_empty" to { Mine(emptyList()) }, "edit" to { EditView(full[3], {}, {}, {}) }, "keep" to { KeepView(home[1], {}, {}) }, "took_poison" to { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }, "took_germs" to { TookView(germs, null, {}, {}, {}, {}) },
            "doctor" to { CardView(coldrif, taken(Taken.TODAY, java.time.LocalDate.of(2026, 12, 31)), {}) }, "to_shop" to { NoteView(R.string.shop_card, Note.shop(home[0], coldrif).map { it.first to listOf(it.second) }, onShare = {}, onBack = {}) }, "to_pharmacist" to { NoteView(R.string.card, Note.box(all), Note.sources(all), {}, {}) }, "throw" to { ThrowView {} },
            "menu" to { Menu() }, "paper_start" to { Sheet(PaperState()) }, "paper_lines" to { Sheet(sheet) }, "paper_none" to { Sheet(PaperState(photo = hand, open = true)) }, "paper_reading" to { Sheet(PaperState(reading = true)) }, "paper_edit" to { PaperEditView(PaperEdit(0, cutOut[0], Written("Par", "1-0-1")), hand, { Paper(official.rows).names(it) }, {}, {}, {}) }, "paper_edit_empty" to { PaperEditView(PaperEdit(null, null, null), null, { emptyList() }, {}, null, {}) },
            "paper_card" to { val t = Paper(official.rows).check(asked, full, "2026-12-31"); NoteView(R.string.card, Paper.card(t), listOf(Paper.source.url), {}, {}) }, "bill_start" to { BillView(BillState(), {}, {}, {}, {}, {}, {}) }, "bill_reading" to { BillView(BillState(reading = true), {}, {}, {}, {}, {}, {}) }, "bill_lines" to { BillView(BillState(lines = lines), {}, {}, {}, {}, {}, {}) }, "bill_none" to { BillView(BillState(trouble = R.string.bill_none), {}, {}, {}, {}, {}, {}) }, "type" to { TypeView(typed, {}, {}) },
            "typed_match" to typed(answer("SR-13", "2027-04", "Coldrif")), "typed_near" to typed(answer("SR-13", "", "")), "typed_none" to typed(none), "photo_none" to { PhotoView(R.string.photo_none, {}, {}) }, "photo_bad" to { PhotoView(R.string.photo_bad, {}, {}) }, "recalls" to lists(""), "recalls_found" to lists("SR-13"), "recalls_nothing" to lists("QZX90817"), "recall" to { RowView(coldrif, {}, {}) },
            "shop_start" to { ShopView(ShopState(), official.month, {}, {}, {}) }, "shop_done" to { ShopView(ShopState(found = shop), official.month, {}, {}, {}) }, "shop_trouble" to { ShopView(ShopState(trouble = R.string.shop_column), official.month, {}, {}, {}) }, "pass" to { PassView(official.month, {}, {}, {}, {}, null, {}) }, "pass_show" to { ShowView(code, official.month, {}) },
            "take" to take(Taking(31, 53)), "take_done" to take(Taking(month = official.month)), "take_gap" to take(Taking(trouble = R.string.pass_gap)), "take_bad" to take(Taking(trouble = R.string.pass_bad)), "camera" to { Notice(androidx.compose.ui.res.stringResource(R.string.camera_title), androidx.compose.ui.res.stringResource(R.string.camera_why), androidx.compose.ui.res.stringResource(R.string.camera_allow), {}) {} }) }

    /** All of them in one language and one letter size. The pages are drawn on a tall screen, so that nothing hides below the edge. */
    private fun every(tag: String, big: Float, all: List<Pair<String, @Composable () -> Unit>>) {
        var now by mutableStateOf(all.first()); val wrong = ArrayList<String>(); val small = com.github.takahirom.roborazzi.RoborazziOptions(recordOptions = com.github.takahirom.roborazzi.RoborazziOptions.RecordOptions(resizeScale = .5))
        screen.setContent { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, big)) { androidx.compose.runtime.key(now.first) { Look(false, now.second) } } }
        for (v in all) { now = v; screen.waitForIdle(); screen.onRoot().captureRoboImage("build/screens/all/${v.first}.$tag.png", roborazziOptions = small); wrong += faults().map { "${v.first}: $it" } }
        println("$tag: ${all.size} screens, ${wrong.size} faults"); if (wrong.isNotEmpty()) File("build/screens/found.txt").appendText("$tag\n" + wrong.joinToString("") { "  $it\n" }); assertTrue("$tag: ${wrong.joinToString("\n")}", wrong.isEmpty())
    }
    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi") fun everyScanEnglish() = every("1en", 1f, scans())
    @Test @Config(qualifiers = "ta-rIN-w360dp-h740dp-xhdpi") fun everyScanTamil() = every("2ta", 1f, scans())
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun everyScanHindi() = every("3hi", 1f, scans())
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun everyScanEnglishBig() = every("4en_big", 2f, scans())
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun everyScanTamilBig() = every("5ta_big", 2f, scans())
    @Test @Config(qualifiers = "hi-rIN-w320dp-h640dp-xhdpi") fun everyScanHindiBig() = every("6hi_big", 2f, scans())
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun everyPageEnglish() = every("1en", 1f, pages())
    @Test @Config(qualifiers = "ta-rIN-w360dp-h3000dp-xhdpi") fun everyPageTamil() = every("2ta", 1f, pages())
    @Test @Config(qualifiers = "hi-rIN-w360dp-h3000dp-xhdpi") fun everyPageHindi() = every("3hi", 1f, pages())
    @Test @Config(qualifiers = "w320dp-h3000dp-xhdpi") fun everyPageEnglishBig() = every("4en_big", 2f, pages())
    @Test @Config(qualifiers = "ta-rIN-w320dp-h3000dp-xhdpi") fun everyPageTamilBig() = every("5ta_big", 2f, pages())
    @Test @Config(qualifiers = "hi-rIN-w320dp-h3000dp-xhdpi") fun everyPageHindiBig() = every("6hi_big", 2f, pages())

    /** Every ink on every ground it is used on, day and night. */
    @Test fun contrast() { fun Color.on(b: Color): Float { val x = luminance() + .05f; val y = b.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }
        val low = listOf("day" to Day, "night" to Night).flatMap { (n, i) -> listOf("text on paper" to i.text.on(i.paper), "quiet on paper" to i.quiet.on(i.paper), "text on soft" to i.text.on(i.soft), "quiet on soft" to i.quiet.on(i.soft), "action on paper" to i.action.on(i.paper), "action on soft" to i.action.on(i.soft),
            "button" to i.onAction.on(i.action), "listed" to i.onListed.on(i.listed), "again" to i.onAgain.on(i.again)).onEach { println("$n ${it.first} ${"%.1f".format(it.second)}") }.filter { it.second < 4.5f }.map { "$n ${it.first} ${it.second}" } }
        assertTrue("$low", low.isEmpty()) }

    @Test fun shopEmpty() = page("i_shop") { ShopView(ShopState(), official.month, {}, {}, {}) }
    @Test fun shop() { val f = Stock.check(Stock.read(File("../demo/shop_test.csv").readBytes()), official.rows, "2026-12-31").sortedBy { it.answer }; page("i_shop_done") { ShopView(ShopState(found = f), official.month, {}, {}, {}) } }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun shopBig() = page("i_shop_big_letters", big = 2f) { ShopView(ShopState(trouble = R.string.shop_column), official.month, {}, {}, {}) }
    @Test @Config(qualifiers = "ta-rIN-w360dp-h740dp-xhdpi") fun scanTamil() = draw("g_ta_scan", hint = Hint.TURN)
    @Test @Config(qualifiers = "ta-rIN-w360dp-h740dp-xhdpi") fun matchTamil() = draw("g_ta_match", done = match)
    @Test @Config(qualifiers = "ta-rIN-w360dp-h740dp-xhdpi") fun noneTamil() = draw("g_ta_none", done = none)
    @Test @Config(qualifiers = "ta-rIN-w360dp-h1500dp-xhdpi") fun tookTamil() = page("g_ta_took") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun matchHindi() = draw("h_hi_match", done = match)
    @Test @Config(qualifiers = "hi-rIN-w320dp-h640dp-xhdpi") fun nearHindi() = draw("h_hi_near_big", big = 2f, done = near)
    @Test @Config(qualifiers = "hi-rIN-w360dp-h1500dp-xhdpi") fun tookHindi() = page("h_hi_took") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun mineHindi() = page("h_hi_mine") { Mine(home) }

    @Test fun scan() = draw("1_scan", hint = Hint.CLOSER)
    @Test fun reading() = draw("1_scan_expiry_known", exp = "2027-04")
    @Test fun batch() = draw("1_scan_batch_known", batch = "SR-13", exp = "2027-04")
    @Test fun start() = draw("1_scan_start")
    @Test fun asks() = draw("1_scan_asks", batch = "SR-13", ask = Ask.EXPIRY)
    @Test fun chooses() = draw("1_scan_chooses", hint = Hint.SHOW_BATCH, choose = true)
    @Test @Config(qualifiers = "ta-rIN-w320dp-h640dp-xhdpi") fun choosesTamil() = draw("1_ta_scan_chooses_big", big = 2f, hint = Hint.MEDICINE, choose = true)
    @Test @Config(qualifiers = "hi-rIN-w360dp-h740dp-xhdpi") fun choosesHindi() = draw("1_hi_scan_chooses", hint = Hint.MEDICINE, choose = true, batch = "GB08DA1990")
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun bigNone() = draw("9_none_big_letters", big = 2f, done = none)
    @Test fun match() { check(match.verdict.answer == Answer.MATCH); draw("2_match", done = match) }
    @Test fun near() { check(near.verdict.answer == Answer.NEAR && near.next) { "${near.verdict.answer} ${near.ask}" }; draw("3_near", done = near) }
    @Test fun look() { check(look.verdict.answer == Answer.NEAR) { "${look.verdict.answer} ${look.ask}" }; draw("3_near_letter", done = look) }
    @Test fun none() { check(none.verdict.answer == Answer.NOT_LISTED); draw("4_not_listed", done = none) }
    @Test fun night() = draw("5_match_night", dark = true, done = match)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun big() = draw("6_match_big_letters", big = 2f, done = match)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun bigNear() = draw("7_near_big_letters", big = 2f, done = near)
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun bigScan() = draw("8_scan_big_letters", big = 2f, hint = Hint.CLASH)
}
