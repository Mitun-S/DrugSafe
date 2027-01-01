package `in`.codersnextdoor.drugsafe

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import drugsafe.brain.*
import drugsafe.reader.Picture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The newest list goes from this phone to another one, or comes from it, without internet. */
@Composable
fun PassView(listMonth: String, onShow: () -> Unit, onTake: () -> Unit, onOpen: () -> Unit, onSend: () -> Unit, trouble: String?, onBack: () -> Unit) = Page(stringResource(R.string.pass), onBack) {
    Text(stringResource(R.string.pass_what), color = Ink.text, style = Type.body); Text(stringResource(R.string.pass_have, month(listMonth)), color = Ink.text, style = Type.lead)
    Say(stringResource(R.string.pass_show), Ink.action, Ink.onAction, onClick = onShow); Say(stringResource(R.string.pass_take), Ink.soft, Ink.text, onClick = onTake)
    Say(stringResource(R.string.pass_open), Ink.soft, Ink.text, onClick = onOpen); Say(stringResource(R.string.pass_send), Ink.soft, Ink.text, onClick = onSend)
    if (trouble != null) Text(trouble, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, Ink.text, style = Type.lead)
}

/** Dark squares on white, with the quiet edge that a camera needs, in every colour scheme. */
fun drawn(part: ByteArray): Bitmap { val q = Relay.squares(part); val n = q.size + 8
    return Bitmap.createBitmap(IntArray(n * n) { if (q.getOrNull(it / n - 4)?.getOrNull(it % n - 4) == true) 0xFF000000.toInt() else -1 }, n, n, Bitmap.Config.ARGB_8888) }

@Composable
fun ShowView(code: Bitmap?, listMonth: String, onBack: () -> Unit) = Page(stringResource(R.string.list_of, month(listMonth)), onBack) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White)) { if (code != null) Image(code.asImageBitmap(), stringResource(R.string.pass_hold), Modifier.fillMaxSize(), filterQuality = FilterQuality.None) }
    Text(stringResource(R.string.pass_hold), color = Ink.text, style = Type.lead)
}

@Composable
fun ShowScreen(app: App, listMonth: String, onBack: () -> Unit) {
    var code by remember { mutableStateOf<Bitmap?>(null) }; val view = LocalView.current
    DisposableEffect(Unit) { val w = (view.context as? Activity)?.window; fun bright(b: Float) { w?.attributes = w?.attributes?.apply { screenBrightness = b } }; bright(1f); onDispose { bright(-1f) } }
    LaunchedEffect(Unit) { val s = withContext(Dispatchers.IO) { Relay.Sender(Relay.wrap(app.store.pass(app.official.get()))) }; var i = 0
        while (true) { code = withContext(Dispatchers.Default) { drawn(s.part(i++)) }; delay(180) } }
    ShowView(code, listMonth, onBack)
}

/** [month] is set when the list has arrived and its seal was right. */
class Taking(val got: Int = 0, val all: Int = 0, val trouble: Int? = null, val month: String? = null)

@Composable
fun TakeView(t: Taking, onAgain: () -> Unit, onScan: () -> Unit, onBack: () -> Unit, camera: @Composable () -> Unit) = Page(stringResource(R.string.pass_take), onBack) {
    if (t.month != null) { Text(stringResource(R.string.pass_done, month(t.month)), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, Ink.text, style = Type.lead); Say(stringResource(R.string.mine_scan), Ink.action, Ink.onAction, onClick = onScan) }
    else if (t.trouble != null) { Text(stringResource(t.trouble), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, Ink.text, style = Type.lead); Say(stringResource(R.string.pass_again), Ink.action, Ink.onAction, onClick = onAgain) }
    else {
        Text(stringResource(R.string.pass_point), color = Ink.text, style = Type.lead)
        Box(Modifier.fillMaxWidth().aspectRatio(.8f).background(Color.Black)) { camera() }
        LinearProgressIndicator({ if (t.all == 0) 0f else t.got.toFloat() / t.all }, Modifier.fillMaxWidth().height(12.dp), color = Ink.action, trackColor = Ink.soft)
        Text(if (t.all == 0) stringResource(R.string.pass_none) else stringResource(R.string.pass_parts, t.got, t.all), color = Ink.text, style = Type.body)
    }
}

@Composable
fun TakeScreen(app: App, onTaken: (Official) -> Unit, onScan: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current; val main = ContextCompat.getMainExecutor(context); var state by remember { mutableStateOf(Taking()) }; var turn by remember { mutableIntStateOf(0) }
    var may by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it }
    val taker = remember(turn) { Taker(app) { t, o -> main.execute { state = t; if (o != null) onTaken(o) } } }
    if (!may) Notice(stringResource(R.string.camera_title), stringResource(R.string.camera_why), stringResource(R.string.camera_allow)) { ask.launch(Manifest.permission.CAMERA) }
    else TakeView(state, { state = Taking(); turn++ }, onScan, onBack) { key(turn) { Camera(false, Modifier.fillMaxSize(), { main.execute { state = Taking(trouble = R.string.camera_stopped) } }, { drugsafe.reader.Area.ALL }, onPicture = taker::picture) } }
}

/** Why a list was not taken. */
fun why(e: Exception) = if (e is NotTaken) when (e.why) { NotTaken.Why.OLD -> R.string.pass_old; NotTaken.Why.GAP -> R.string.pass_gap; NotTaken.Why.BAD -> R.string.pass_bad } else R.string.mine_not_saved

/** Reads the moving codes and hands the packet to the store, which checks the seal. */
class Taker(private val app: App, private val say: (Taking, Official?) -> Unit) {
    private val to = Relay.Receiver(); private var over = false; private var last = -1
    fun picture(p: Picture) {
        if (over) return
        for (part in app.parts(p)) { val packet = to.add(part) ?: continue; over = true
            try { val o = app.take(packet); say(Taking(month = o.month), o) } catch (e: NotTaken) { say(Taking(trouble = why(e)), null) }
            catch (e: java.io.IOException) { say(Taking(trouble = R.string.mine_not_saved), null) }
            return }
        if (to.got != last) { last = to.got; say(Taking(to.got, to.blocks), null) }
    }
}
