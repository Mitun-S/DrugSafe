package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import drugsafe.brain.*
import drugsafe.reader.Picture

/** What was typed. It stays while the answer is on the screen, so a wrong letter can be changed. */
class Typed { var batch by mutableStateOf(""); var name by mutableStateOf(""); var date by mutableStateOf("") }

/** For a pack the camera cannot read: the person types what stands on it. The same rule decides, so a batch alone is never a match. */
@Composable
fun TypeView(t: Typed, onCheck: (Pack) -> Unit, onBack: () -> Unit) {
    val exp = Stock.day(t.date.trim()); val ready = Codes.fold(t.batch).isNotEmpty() && (t.date.isBlank() || exp.isNotEmpty()); val go = { if (ready) onCheck(Pack(listOf(t.batch.trim()), exp, t.name)) }
    @Composable fun ask(word: Int, value: String, last: Boolean = false, caps: KeyboardCapitalization = KeyboardCapitalization.Characters, below: String? = null, on: (String) -> Unit) =
        OutlinedTextField(value, { on(it.take(60)) }, Modifier.fillMaxWidth(), label = { Fixed(1.3f) { Text(stringResource(word), style = Type.small) } }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
            supportingText = below?.let { { Text(it, color = Ink.text, style = Type.small) } }, keyboardOptions = KeyboardOptions(caps, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Done else ImeAction.Next), keyboardActions = KeyboardActions(onDone = { go() }))
    Page(stringResource(R.string.type_batch), onBack) {
        ask(R.string.batch, t.batch) { t.batch = it }
        ask(R.string.name_it, t.name, caps = KeyboardCapitalization.Words) { t.name = it }
        ask(R.string.expiry, t.date, last = true, below = if (exp.isNotEmpty()) month(exp) else stringResource(R.string.type_like)) { t.date = it }
        Say(stringResource(R.string.check), Ink.action, Ink.onAction, on = ready) { go() }
    }
}

/** The answer about a typed pack or a chosen photo. No camera stands behind it, so it fills the screen. */
@Composable
fun ResultView(d: Step.Done, listMonth: String, onTook: () -> Unit, onKeep: () -> Unit, onShop: () -> Unit, onScan: () -> Unit, onBack: () -> Unit) {
    val v = d.verdict.answer; val (back, ink) = ground(v); Bars(back)
    Column(Modifier.fillMaxSize().background(Ink.paper).semantics { liveRegion = LiveRegionMode.Assertive }) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().background(back).statusBarsPadding().padding(start = 24.dp, top = 4.dp)) { Back(ink, onBack) }
            AnswerHead(d, listMonth, small = v != Answer.MATCH, told = if (v == Answer.NEAR) stringResource(R.string.compare_all) else null); AnswerFacts(d); if (v == Answer.MATCH) Box(Modifier.padding(horizontal = 24.dp)) { Press(R.string.shop_card, Ink.action, onShop) }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 8.dp, 24.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (v == Answer.MATCH) Action(R.string.took_it, Ink.text, Ink.paper, onTook)
            if (v != Answer.MATCH) Action(R.string.keep, Ink.text, Ink.paper, onKeep)
            Action(R.string.mine_scan, Ink.action, Ink.onAction, onScan)
        }
    }
}

/** While a chosen photo is read, and when nothing could be read from it. */
@Composable
fun PhotoView(trouble: Int?, onPick: () -> Unit, onBack: () -> Unit) = Page(stringResource(R.string.choose_photo), onBack) {
    Text(stringResource(trouble ?: R.string.reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.lead)
    if (trouble != null) { Say(stringResource(R.string.mine_scan), Ink.action, Ink.onAction, onClick = onBack); Say(stringResource(R.string.choose_photo), Ink.soft, Ink.text, onClick = onPick) }
}

/** Opens a chosen photo upright and not larger than it has to be. It is read in memory and never copied. */
fun picture(c: Context, uri: Uri): Picture? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    if (o.outWidth < 32 || o.outHeight < 32) return null
    var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= 1600) n *= 2
    val b = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = n; inPreferredConfig = Bitmap.Config.ARGB_8888 }) } ?: return null
    val turn = try { c.contentResolver.openInputStream(uri)?.use { when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f } } ?: 0f } catch (e: Exception) { 0f }
    val k = minOf(1f, 2400f / maxOf(b.width, b.height)); val u = if (turn == 0f && k == 1f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(k, k); postRotate(turn) }, true)
    return Picture(u.width, u.height, IntArray(u.width * u.height).also { u.getPixels(it, 0, u.width, 0, 0, u.width, u.height) })
}
