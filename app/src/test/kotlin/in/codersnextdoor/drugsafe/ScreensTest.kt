package `in`.codersnextdoor.drugsafe

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import drugsafe.brain.*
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

    @Composable private fun Pack() { val b = javaClass.getResourceAsStream("/pack.jpg")!!.use { BitmapFactory.decodeStream(it) }; Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }

    private fun draw(name: String, dark: Boolean = false, big: Float = 1f, hint: Hint? = null, done: Step.Done? = null, batch: String = done?.pack?.batches?.first() ?: "", exp: String = done?.pack?.exp ?: "") = captureRoboImage("build/screens/$name.png") {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, big)) { Look(dark) { ScanView(official.month, null, Now(batch, exp, done, hint), false, {}, {}, onTook = {}, onKeep = {}) { Pack() } } }
    }

    private fun page(name: String, dark: Boolean = false, big: Float = 1f, view: @Composable () -> Unit) = captureRoboImage("build/screens/$name.png") { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, big)) { Look(dark, view) } }
    private val coldrif by lazy { official.rows.first { it.batch == "SR-13" } }; private val germs by lazy { official.rows.first { it.group == "not_sterile" } }; private val search by lazy { Search(official.rows) }
    private val home by lazy { listOf(Kept("Coldrif", "SR-13", "2027-04", "COLDRIF SYRUP SRESAN PHARMACEUTICAL MANUFACTURER PARACETAMOL", "2026-12-31"), Kept("Samplex 500", "QZX90817", "2028-05", "SAMPLEX PARACETAMOL TABLETS IP", "2026-12-31"), Kept("Eye drops", "ZZT5521", "2026-10", "EYE DROPS", "2026-12-31")) }
    @Composable private fun Mine(all: List<Kept>) { val s = remember { Shelf(official.rows) }; MineView(all.map { Checked(it, s.check(it)) }, s.twice(all), official.month, "2026-12-31", null, {}, {}, {}) }

    @Test fun took() = page("a_took_poison") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test fun tookGerms() = page("a_took_germs") { TookView(germs, null, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w320dp-h1400dp-xhdpi") fun tookBig() = page("a_took_big_letters", big = 2f) { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w360dp-h1300dp-xhdpi") fun tookLong() = page("a_took_whole") { TookView(coldrif, Taken.TODAY, {}, {}, {}, {}) }
    @Test fun card() = page("b_card") { CardView(coldrif, taken(Taken.TODAY, java.time.LocalDate.of(2026, 12, 31)), {}) }
    @Test fun mine() { check(Shelf(official.rows).check(home[0]).answer == Answer.MATCH); page("c_mine") { Mine(home) } }
    @Test fun mineNight() = page("c_mine_night", dark = true) { Mine(home) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun mineBig() = page("c_mine_big_letters", big = 2f) { Mine(home) }
    @Test fun mineEmpty() = page("c_mine_empty") { Mine(emptyList()) }
    @Test fun keep() = page("d_keep") { KeepView(Kept("Paracetamol", "QZX90817", "2028-05", "", ""), {}, {}) }
    @Test fun recalls() = page("e_recalls") { RecallsView(official, search, "", {}, {}, {}, {}) }
    @Test fun recallsFind() { check(search.find("SR-13").first().batch == "SR-13"); page("e_recalls_find") { RecallsView(official, search, "SR-13", {}, {}, {}, {}) } }
    @Test fun recallsNone() = page("e_recalls_none") { RecallsView(official, search, "QZX90817", {}, {}, {}, {}) }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun recallsBig() = page("e_recalls_big_letters", big = 2f) { RecallsView(official, search, "", {}, {}, {}, {}) }
    @Test fun row() = page("f_row") { RowView(coldrif, {}, {}) }

    @Test fun shopEmpty() = page("i_shop") { ShopView(ShopState(), official.month, {}, {}, {}) }
    @Test fun shop() { val f = Stock.check(Stock.read(File("../demo/shop_test.csv").readBytes()), official.rows).sortedBy { it.answer }; page("i_shop_done") { ShopView(ShopState(found = f), official.month, {}, {}, {}) } }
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
