package `in`.codersnextdoor.drugsafe

import android.graphics.Bitmap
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import drugsafe.brain.*
import drugsafe.reader.Quad
import drugsafe.reader.look
import kotlinx.coroutines.delay

/** Where print was found in the picture, and which lines hold the batch and the dates. */
class Seen(val boxes: List<Quad>, val wide: Int, val tall: Int, val marks: List<Quad> = emptyList(), val still: ImageBitmap? = null)

/** What the code finder has found by now. The answer never waits for it longer than a moment. */
fun soon(f: java.util.concurrent.Future<List<String>>): List<String> = try { f.get(60, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { emptyList() }

/** Feeds every camera picture to one live scan. An answer stays until the person goes on. */
class Scanner(private val app: App, private val onFound: (Seen) -> Unit, private val onNow: (Now, Seen) -> Unit) {
    private var live: Live? = null; private var with: Official? = null; private var code: java.util.concurrent.Future<List<String>>? = null; private var broken = 0; private var told: Step.Done? = null
    /** The person goes on to the next pack. */
    @Volatile private var fresh = false
    fun next() { fresh = true }
    /** The person wants to show the missing fact of a near match. */
    @Volatile private var open = false
    fun more() { open = true }
    private var noted = false
    /** The person went on, but the scan has not started again yet: what still comes in belongs to the pack before. */
    val waits get() = fresh || open
    /** False while an answer waits for the person. Asked on the camera's own thread. */
    fun wants() = waits || live?.rests != true || with !== app.official.get()

    fun picture(p: drugsafe.reader.Picture) {
        app.moment(App.PICTURE); val reader = app.reader.get(); val lists = app.official.get()
        val l = live?.takeIf { with === lists } ?: Live(lists.rows, stay = true).also { live = it; with = lists } // a new list came from another phone: scan again with it
        if (fresh) { if (l.diary.pictures > 0 && told == null && !noted) app.note("no answer, ${l.diary}"); l.forget(); fresh = false; open = false; code = null; told = null; noted = false }
        if (open) { open = false; val n = l.more(); told = null; onNow(n, Seen(emptyList(), p.width, p.height)) }
        if (l.rests) return // the answer stays on the screen until the person goes on
        val sight = look(p)
        if (l.skips(sight)) return // a sharp picture comes in a moment
        try {
            val job = code ?: app.codes(p)
            val near = l.closer
            val page = reader.read(p, LONGEST, Pick::cut, if (l.calm) 10 else if (near) Live.LINES else 24, if (near) Live.SIDE else 640) { onFound(Seen(it, p.width, p.height)) }
            app.moment("first reading"); if (fresh) return // the person went on while this picture was being read
            val now = l.add(page, sight, soon(job)); code = if (job.isDone) null else job // one code job at a time, or they pile up on a slow phone
            // The answer stands beside the very picture it was read from. It lives only in memory.
            val still = if (now.done != null && now.done !== told) Bitmap.createBitmap(p.pixels, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap() else null
            now.done?.let { if (it !== told && it.verdict.answer != told?.verdict?.answer) app.note("${it.verdict.answer}, ${l.diary.wait} ms after the batch came into view, last picture ${page.times.all} ms; ${l.diary}"); told = it }
            onNow(now, Seen(page.boxes, p.width, p.height, now.marks, still)); broken = 0
        } catch (e: Exception) { if (++broken > 5) throw e } // one bad picture does not end the scan
        if (l.calm) Thread.sleep(250) // all is known: the phone stays cool
    }

    private companion object { const val LONGEST = 2_500L }
}

/** "Near match", and one missing fact would settle it. */
val Step.Done.next get() = verdict.answer == Answer.NEAR && ask != null

enum class Place(val icon: Int, val word: Int) { SCAN(R.drawable.ic_barcode_scanner, R.string.scan), MINE(R.drawable.ic_pill, R.string.mine), RECALLS(R.drawable.ic_notifications, R.string.recalls) }

@Composable
fun hintText(h: Hint?) = stringResource(when (h) { Hint.LIGHT -> R.string.hint_light; Hint.GLARE -> R.string.hint_glare; Hint.STILL -> R.string.hint_still; Hint.CLOSER -> R.string.hint_closer; Hint.TURN -> R.string.hint_turn
    Hint.FLAP -> R.string.hint_flap; Hint.AGAIN -> R.string.hint_again; Hint.CLASH -> R.string.hint_clash; Hint.MEDICINE -> R.string.hint_medicine; Hint.NAME -> R.string.near_name; else -> R.string.hint_batch })

/** The words for the fact that is missing. */
fun askText(a: Ask) = when (a) { Ask.EXPIRY -> R.string.near_expiry; Ask.NAME -> R.string.near_name; Ask.MAKER -> R.string.near_maker; Ask.CLOSER -> R.string.near_do }

/** One fact that was read. The place for it is always there, so nothing jumps when it comes in. */
@Composable
private fun Field(name: Int, value: String, ink: Color, quiet: Color, modifier: Modifier = Modifier) = Column(modifier) {
    Text(stringResource(name), color = quiet, style = Type.small)
    Text(value.ifEmpty { stringResource(R.string.not_yet) }, color = if (value.isEmpty()) quiet else ink, style = if (value.isEmpty()) Type.body else Type.lead, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Everything on the scan screen except the camera itself, so that it can be drawn and checked without a phone. */
@Composable
fun ScanView(listMonth: String, seen: Seen?, now: Now, torch: Boolean, onTorch: () -> Unit, onNext: () -> Unit, onTest: () -> Unit = {}, onPlace: (Place) -> Unit = {}, onTook: (() -> Unit)? = null, onKeep: (() -> Unit)? = null, onMore: () -> Unit = {}, onType: () -> Unit = {}, onPhoto: () -> Unit = {}, still: ImageBitmap? = null, camera: @Composable () -> Unit) {
    val done = now.done; val match = done?.verdict?.answer == Answer.MATCH; Bars(Night.paper, if (match) Ink.paper else Night.paper)
    BoxWithConstraints(Modifier.fillMaxSize().background(Night.paper)) {
        val most = maxHeight * .64f
        // The camera keeps its size and keeps running while an answer lies over it.
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                camera(); if (done == null) Marks(seen) else if (still != null && !match) Frozen(still)
                if (!match) Fixed(1.3f) { Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.list_of, month(listMonth)), Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).clickable(onClick = onTest).background(Color(0xD90E1726)).padding(16.dp, 13.dp), Color.White, style = Type.small)
                    Spacer(Modifier.width(8.dp)); Change(Color.White, Color(0xD90E1726)); Spacer(Modifier.width(8.dp)); Row(Modifier.clip(CircleShape).clickable(role = Role.Switch, onClick = onTorch).background(if (torch) Color.White else Color(0xD90E1726)).heightIn(min = 48.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val c = if (torch) Day.text else Color.White
                        Icon(painterResource(R.drawable.ic_flashlight_on), null, tint = c); Text(stringResource(R.string.light), Modifier.padding(start = 6.dp), c, style = Type.small)
                    }
                } }
            }
            Column(Modifier.fillMaxWidth()) {
                Fixed(1.3f) { Column(Modifier.fillMaxWidth().padding(24.dp, 16.dp, 24.dp, 12.dp)) {
                    Text(if (now.ask != null) stringResource(askText(now.ask!!)) else if (now.batch.isNotEmpty() && now.hint == null) stringResource(R.string.reading) else hintText(now.hint), Modifier.semantics { liveRegion = LiveRegionMode.Polite }.heightIn(min = 44.dp), Night.text, style = Type.lead)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Field(R.string.batch, now.batch, Night.text, Night.quiet, Modifier.weight(1f)); Field(R.string.expiry, if (now.exp.isEmpty()) "" else month(now.exp), Night.text, Night.quiet, Modifier.weight(1f))
                    }
                } }
                Fixed(1.15f) { Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Other(R.drawable.ic_keyboard, R.string.type_batch, Modifier.weight(1f), onType); Other(R.drawable.ic_image, R.string.choose_photo, Modifier.weight(1f), onPhoto) } }
                Places(Place.SCAN, onPlace, Night)
            }
        }
        if (match) Column(Modifier.fillMaxSize().background(Ink.paper).semantics { liveRegion = LiveRegionMode.Assertive }) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                AnswerHead(done!!, listMonth, Modifier.background(ground(Answer.MATCH).first).statusBarsPadding().padding(top = 26.dp)); AnswerFacts(done)
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 8.dp, 24.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onTook != null) Action(R.string.took_it, Ink.text, Ink.paper, onTook)
                Action(R.string.scan_next, Ink.action, Ink.onAction, onNext)
            }
        } else if (done != null) {
            val (back, ink) = ground(done.verdict.answer); val none = done.verdict.answer == Answer.NOT_LISTED
            Fixed(1.4f) { Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = most).background(back).drawBehind { drawRect(ink, size = Size(size.width, 4.dp.toPx())) }.semantics { liveRegion = LiveRegionMode.Polite }) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    AnswerHead(done, listMonth, Modifier.padding(top = 14.dp), small = true)
                    Column(Modifier.padding(24.dp, 0.dp, 24.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (now.exp.isNotEmpty()) Field(R.string.expiry, month(now.exp), ink, ink)
                        if (expired(now.exp)) Text(stringResource(R.string.expired), color = ink, style = Type.strong)
                        if (none) Text(stringResource(R.string.not_listed_limit), color = ink, style = Type.small)
                        if (onKeep != null && none) Action(R.string.keep, Ink.text, Ink.paper, onKeep)
                    }
                }
                // The answer stays, so the way on is always in view.
                Column(Modifier.fillMaxWidth().padding(24.dp, 4.dp, 24.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val fact = done.ask?.let(::askText)
                    if (fact != null) Action(fact, Ink.text, Ink.paper, onMore)
                    Action(R.string.scan_next, Ink.action, Ink.onAction, onNext)
                }
                Places(Place.SCAN, onPlace, Night)
            } }
        }
    }
}

/** Another way than the live camera. */
@Composable
private fun Other(icon: Int, word: Int, modifier: Modifier, onClick: () -> Unit) = Row(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).background(Night.soft).heightIn(min = 50.dp).padding(10.dp, 6.dp), Arrangement.Center, Alignment.CenterVertically) {
    Icon(painterResource(icon), null, Modifier.size(22.dp), Night.text); Text(stringResource(word), Modifier.padding(start = 8.dp).weight(1f, fill = false), Night.text, style = Type.small) }

@Composable
fun Action(word: Int, back: Color, ink: Color, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(back, ink)) { Text(stringResource(word), style = Type.strong, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }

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

/** The picture the answer was read from, in the place where the camera showed it. */
@Composable
private fun Frozen(picture: ImageBitmap) = Canvas(Modifier.fillMaxSize().background(Night.paper)) {
    drawImage(picture, dstOffset = IntOffset((size.width * Guide.LEFT).toInt(), (size.height * Guide.TOP).toInt()), dstSize = IntSize((size.width * Guide.WIDE).toInt(), (size.height * Guide.TALL).toInt()))
}

/** The four corners of the frame, a line under each piece of print that was found, and a light field over the batch and the dates. */
@Composable
private fun Marks(seen: Seen?) = Canvas(Modifier.fillMaxSize()) {
    val x = size.width * Guide.LEFT; val y = size.height * Guide.TOP; val w = size.width * Guide.WIDE; val h = size.height * Guide.TALL
    val c = 38.dp.toPx(); val s = Stroke(7.dp.toPx())
    for ((cx, cy, sx, sy) in listOf(listOf(x, y, 1f, 1f), listOf(x + w, y, -1f, 1f), listOf(x, y + h, 1f, -1f), listOf(x + w, y + h, -1f, -1f)))
        drawPath(Path().apply { moveTo(cx + sx * c, cy); lineTo(cx, cy); lineTo(cx, cy + sy * c) }, Color.White, style = s)
    seen?.let { v -> val k = w / v.wide; val m = h / v.tall
        for (q in v.boxes) drawLine(Color.White, Offset(x + q.x[3] * k, y + q.y[3] * m), Offset(x + q.x[2] * k, y + q.y[2] * m), 3.dp.toPx())
        for (q in v.marks) drawPath(Path().apply { moveTo(x + q.x[0] * k, y + q.y[0] * m); for (n in 1..3) lineTo(x + q.x[n] * k, y + q.y[n] * m); close() }, Color(0x664D7CFF)) }
}

@Composable
fun ScanScreen(app: App, scan: ScanState, onTest: () -> Unit, onPlace: (Place) -> Unit, onTook: () -> Unit, onKeep: () -> Unit, onType: () -> Unit, onPhoto: () -> Unit) {
    val context = LocalContext.current; val touch = LocalHapticFeedback.current; val main = ContextCompat.getMainExecutor(context); val now = scan.now; val answer = now.done?.verdict?.answer
    var may by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it; refused = !it }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }

    var fault by remember { mutableStateOf<String?>(null) }; var torch by remember { mutableStateOf(false) }
    var listMonth by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (!app.official.isDone) delay(50); listMonth = try { app.official.get().month } catch (e: Exception) { fault = "The list in this phone is damaged: ${e.cause}"; "" } }
    val code = now.done?.pack?.batches?.firstOrNull(); var felt by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(answer, code) { val key = "$answer $code"; if (answer != null && key != felt) touch.performHapticFeedback(HapticFeedbackType.Confirm); felt = key }
    LaunchedEffect(scan.seen) { delay(2500); scan.seen = null } // old marks do not stay
    BackHandler(answer != null) { scan.next() }

    val f = fault
    if (f != null) Notice(stringResource(R.string.camera_stopped), f, null) {}
    else if (!may) Notice(stringResource(R.string.camera_title), stringResource(R.string.camera_why), stringResource(R.string.camera_allow), onPlace) {
        if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) else ask.launch(Manifest.permission.CAMERA) }
    else ScanView(listMonth, scan.seen, now, torch, { torch = !torch }, scan::next, onTest, onPlace, onTook, onKeep, scan::more, onType, onPhoto, scan.still) { Camera(torch && answer != Answer.MATCH, Modifier.fillMaxSize(), { e -> main.execute { fault = e.toString() } }, wants = scan.scanner::wants, onPicture = scan.scanner::picture) }
}

/** Without the camera the lists and My medicines still work, so the way to them stays. */
@Composable
fun Notice(title: String, text: String, button: String?, onPlace: ((Place) -> Unit)? = null, onButton: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding()) {
    Bars(Ink.paper)
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text(title, color = Ink.text, style = Type.title); Text(text, color = Ink.text, style = Type.body)
        if (button != null) Button(onButton, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) { Text(button, style = Type.strong) }
    }
    if (onPlace != null) Places(Place.SCAN, onPlace)
}
