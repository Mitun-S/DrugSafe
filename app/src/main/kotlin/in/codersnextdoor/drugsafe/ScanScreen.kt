package `in`.codersnextdoor.drugsafe

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import drugsafe.brain.*
import drugsafe.reader.Quad
import drugsafe.reader.look
import kotlinx.coroutines.delay

/** What the scanner shows right now. */
class Seen(val boxes: List<Quad>, val wide: Int, val tall: Int)

/** What the code finder has found by now. The answer never waits for it longer than a moment. */
fun soon(f: java.util.concurrent.Future<List<String>>): List<String> = try { f.get(60, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { emptyList() }

/** Feeds camera pictures to one scan after another. Each scan ends by itself; this class only starts the next one. */
class Scanner(private val app: App, private val onStep: (Step, Seen) -> Unit) {
    private var scan: Scan? = null
    @Volatile var paused = false
    /** Forget the pack that was in view. */
    @Volatile private var fresh = false
    fun next() { fresh = true; paused = false }

    fun picture(p: drugsafe.reader.Picture) {
        if (paused) return
        val reader = app.reader.get(); val rows = app.official.get().rows
        if (fresh) { scan = null; fresh = false }
        val s = scan ?: Scan(rows).also { scan = it }
        val sight = look(p)
        if (sight.blur && s.waits()) return // a sharp picture comes in a moment
        val codes = app.codes(p)
        val page = if (s.left > 0) reader.read(p, s.left, Pick::cut) else null
        val step = if (page == null) s.end() else s.add(page, sight, soon(codes))
        // One instruction was given, but the batch was seen: the next pictures of the same pack go on from here.
        if (step !is Step.Going) scan = when {
            step is Step.Tell && step.hint == Hint.AGAIN -> Scan(rows, s.frames)
            step is Step.Done && step.next -> Scan(rows, s.frames) // the next best look: the camera stays on and waits for the missing fact
            else -> null
        }
        if (step is Step.Done && !step.next) paused = true
        onStep(step, Seen(page?.boxes ?: emptyList(), p.width, p.height))
    }
}

/** "Near match", and one missing fact would settle it. */
val Step.Done.next get() = verdict.answer == Answer.NEAR && ask != null

enum class Place(val icon: Int, val word: Int) { SCAN(R.drawable.ic_barcode_scanner, R.string.scan), MINE(R.drawable.ic_pill, R.string.mine), RECALLS(R.drawable.ic_notifications, R.string.recalls) }

@Composable
fun hintText(h: Hint?) = stringResource(when (h) { Hint.LIGHT -> R.string.hint_light; Hint.GLARE -> R.string.hint_glare; Hint.STILL -> R.string.hint_still; Hint.CLOSER -> R.string.hint_closer; Hint.TURN -> R.string.hint_turn
    Hint.FLAP -> R.string.hint_flap; Hint.AGAIN -> R.string.hint_again; Hint.CLASH -> R.string.hint_clash; else -> R.string.hint_batch })

/** Everything on the scan screen except the camera itself, so that it can be drawn and checked without a phone. */
@Composable
fun ScanView(listMonth: String, seen: Seen?, hint: Hint?, done: Step.Done?, torch: Boolean, onTorch: () -> Unit, onNext: () -> Unit, onTest: () -> Unit = {}, onPlace: (Place) -> Unit = {}, onTook: (() -> Unit)? = null, onKeep: (() -> Unit)? = null, camera: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Night.paper)) {
        // The camera keeps its size while an answer lies over it, so the next scan starts at once.
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                camera(); Marks(if (done == null) seen else null, done?.verdict?.answer)
                if (done == null) Fixed(1.3f) { Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.list_of, month(listMonth)), Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).clickable(onClick = onTest).background(Color(0xD90E1726)).padding(16.dp, 13.dp), Color.White, style = Type.small)
                    Spacer(Modifier.width(8.dp)); Row(Modifier.clip(CircleShape).clickable(role = Role.Switch, onClick = onTorch).background(if (torch) Color.White else Color(0xD90E1726)).heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val c = if (torch) Day.text else Color.White
                        Icon(painterResource(R.drawable.ic_flashlight_on), null, tint = c); Text(stringResource(R.string.light), Modifier.padding(start = 6.dp), c, style = Type.small)
                    }
                } }
            }
            Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
                Fixed(1.3f) { Text(hintText(hint), Modifier.fillMaxWidth().padding(24.dp, 18.dp, 24.dp, 14.dp).heightIn(min = 76.dp).wrapContentHeight(), Night.text, style = Type.title) }
                Places(Place.SCAN, onPlace, Night)
            }
        }
        if (done != null && done.next) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive }.background(Ink.again)) {
            AnswerHead(done, listMonth, Modifier.padding(top = 14.dp), small = true); Spacer(Modifier.navigationBarsPadding())
        } else if (done != null) {
            val (back, _) = ground(done.verdict.answer)
            Column(Modifier.fillMaxSize().background(Ink.paper).semantics { liveRegion = LiveRegionMode.Assertive }) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    AnswerHead(done, listMonth, Modifier.background(back).statusBarsPadding().padding(top = 26.dp)); AnswerFacts(done)
                }
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 8.dp, 24.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onTook != null && done.verdict.answer == Answer.MATCH) Action(R.string.took_it, Ink.text, Ink.paper, onTook)
                    if (onKeep != null && done.verdict.answer == Answer.NOT_LISTED) Action(R.string.keep, Ink.soft, Ink.text, onKeep)
                    Action(R.string.scan_next, Ink.action, Ink.onAction, onNext)
                }
            }
        }
    }
}

@Composable
fun Action(word: Int, back: Color, ink: Color, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(back, ink)) { Text(stringResource(word), style = Type.strong) }

/** Short labels beside an icon grow with the phone's letter size only up to [most], so that no word breaks. */
@Composable
fun Fixed(most: Float, content: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, most)), content = content) }

@Composable
fun Places(at: Place, onPlace: (Place) -> Unit, inks: Inks = Ink) = Fixed(1.15f) { Row(Modifier.fillMaxWidth().background(inks.paper).navigationBarsPadding().padding(8.dp, 0.dp, 8.dp, 8.dp)) {
    for (p in Place.entries) { val c = if (p == at) inks.text else inks.quiet
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Tab) { onPlace(p) }.heightIn(min = 56.dp).padding(4.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(p.icon), null, tint = c); Text(stringResource(p.word), color = c, style = if (p == at) Type.small.copy(fontWeight = FontWeight(700)) else Type.small, textAlign = TextAlign.Center) }
    }
} }

/** The four corners of the frame, and a line under each piece of print that was found. */
@Composable
private fun Marks(seen: Seen?, answer: Answer?) = Canvas(Modifier.fillMaxSize()) {
    val x = size.width * Guide.LEFT; val y = size.height * Guide.TOP; val w = size.width * Guide.WIDE; val h = size.height * Guide.TALL
    val c = 38.dp.toPx(); val s = Stroke(7.dp.toPx())
    if (answer == null || answer == Answer.NEAR) for ((cx, cy, sx, sy) in listOf(listOf(x, y, 1f, 1f), listOf(x + w, y, -1f, 1f), listOf(x, y + h, 1f, -1f), listOf(x + w, y + h, -1f, -1f)))
        drawPath(Path().apply { moveTo(cx + sx * c, cy); lineTo(cx, cy); lineTo(cx, cy + sy * c) }, Color.White, style = s)
    seen?.let { v -> val k = w / v.wide; val m = h / v.tall
        for (q in v.boxes) drawLine(Color.White, Offset(x + q.x[3] * k, y + q.y[3] * m), Offset(x + q.x[2] * k, y + q.y[2] * m), 3.dp.toPx()) }
}

@Composable
fun ScanScreen(app: App, onTest: () -> Unit) {
    val context = LocalContext.current; val touch = LocalHapticFeedback.current; val main = context.mainExecutor
    var may by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it; refused = !it }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }

    var done by remember { mutableStateOf<Step.Done?>(null) }; var hint by remember { mutableStateOf<Hint?>(null) }
    var seen by remember { mutableStateOf<Seen?>(null) }; var fault by remember { mutableStateOf<String?>(null) }; var torch by remember { mutableStateOf(false) }
    val scanner = remember { Scanner(app) { step, s -> main.execute { seen = s; if (step is Step.Tell) { hint = step.hint; if (step.hint != Hint.AGAIN) done = null }; if (step is Step.Done) { done = step; hint = null } } } }
    var listMonth by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (!app.official.isDone) delay(50); listMonth = try { app.official.get().month } catch (e: Exception) { fault = "The list in this phone is damaged: ${e.cause}"; "" } }
    LaunchedEffect(done?.verdict?.answer) { if (done != null) touch.performHapticFeedback(HapticFeedbackType.Confirm) }
    LaunchedEffect(seen) { delay(700); if (done == null) seen = null } // old marks do not stay
    val next = { done = null; seen = null; hint = null; scanner.next() }
    BackHandler(done != null, next)

    val f = fault
    if (f != null) Notice(stringResource(R.string.camera_stopped), f, null) {}
    else if (!may) Notice(stringResource(R.string.camera_title), stringResource(R.string.camera_why), stringResource(R.string.camera_allow)) {
        if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) else ask.launch(Manifest.permission.CAMERA) }
    else ScanView(listMonth, seen, hint, done, torch, { torch = !torch }, next, onTest) { Camera(torch && done == null, Modifier.fillMaxSize(), { e -> main.execute { fault = e.toString() } }, scanner::picture) }
}

@Composable
fun Notice(title: String, text: String, button: String?, onButton: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.paper).systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
    Text(title, color = Ink.text, style = Type.title); Text(text, color = Ink.text, style = Type.body)
    if (button != null) Button(onButton, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) { Text(button, style = Type.strong) }
}
