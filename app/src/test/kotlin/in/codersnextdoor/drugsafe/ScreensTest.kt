package `in`.codersnextdoor.drugsafe

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
