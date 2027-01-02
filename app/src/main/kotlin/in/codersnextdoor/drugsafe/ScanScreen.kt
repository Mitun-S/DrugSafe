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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import drugsafe.brain.*
import drugsafe.reader.Area
import drugsafe.reader.Quad
import drugsafe.reader.look
import kotlinx.coroutines.delay

/** One picture: which part of the view it shows, its size, and the lines that hold the batch and the dates. */
class Seen(val area: Area, val wide: Int, val tall: Int, val marks: List<Quad> = emptyList(), val still: ImageBitmap? = null)

/** What the code finder has found by now. The answer never waits for it longer than a moment. */
fun soon(f: java.util.concurrent.Future<List<String>>): List<String> = try { f.get(60, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { emptyList() }

/** Feeds every camera picture to one live scan. An answer stays until the person goes on. */
class Scanner(private val app: App, private val onShot: (drugsafe.reader.Picture) -> Unit, private val onRound: (Now, Seen, List<Kept>, Boolean) -> Unit, private val onNow: (Now, Seen) -> Unit) {
    /** Pack after pack for the whole box, instead of one answer. Each switch starts a new round. */
    @Volatile var whole = false; private set
    @Volatile private var round: Round? = null
    fun switch(on: Boolean) { round = null; whole = on; if (on) fresh = true }
    private var live: Live? = null; private var with: Official? = null; private var code: java.util.concurrent.Future<List<String>>? = null; private var broken = 0; private var told: Step.Done? = null
    /** The person goes on to the next pack. */
    @Volatile private var fresh = false
    fun next() { fresh = true }
    /** The person wants to show the missing fact of a near match. */
    @Volatile private var open = false
    fun more() { open = true }
    private var noted = false
    /** The person presses the button: one picture of all that is in view, checked like a chosen photo. */
    @Volatile private var shot = false
    fun shoot() { shot = true }
    /** Which part of the view the next picture shows. Asked on the camera's own thread, like [picture]. */
    fun area() = if (shot) Area.ALL else if (whole) round?.live?.area ?: MIDDLE else live?.area ?: MIDDLE
    /** The person went on, but the scan has not started again yet: what still comes in belongs to the pack before. */
    val waits get() = fresh || open
    /** False while an answer waits for the person. Asked on the camera's own thread. */
    fun wants() = shot || whole || waits || live?.rests != true || with !== app.official.get()

    fun picture(p: drugsafe.reader.Picture) {
        if (shot) { shot = false; onShot(p); return }
        app.moment(App.PICTURE); val reader = app.reader.get(); val lists = app.official.get()
        if (whole) { pack(p, reader, round ?: Round(lists.rows, MIDDLE, java.time.LocalDate.now().toString()).also { round = it }); return }
        val old = live; val l = old?.takeIf { with === lists } ?: Live(lists.rows, stay = true, middle = MIDDLE).also { live = it; with = lists } // a new list came from another phone: scan again with it
        if (old != null && old !== l) return // this picture was taken for the scan before
        if (fresh) { if (l.diary.pictures > 0 && told == null && !noted) app.note("no answer, ${l.diary}"); l.forget(); fresh = false; open = false; code = null; told = null; noted = false; return }
        if (open) { open = false; val n = l.more(); told = null; onNow(n, Seen(l.area, p.width, p.height)); return }
        if (l.rests) return // the answer stays on the screen until the person goes on
        val sight = look(p)
        if (l.skips(sight)) return // a sharp picture comes in a moment
        try {
            val job = code ?: app.codes(p)
            val at = l.area; val page = reader.read(p, LONGEST, Pick::cut, l.lines, l.side(p))
            app.moment("first reading"); if (fresh) return // the person went on while this picture was being read
            val now = l.add(page, sight, soon(job)); code = if (job.isDone) null else job // one code job at a time, or they pile up on a slow phone
            // The answer stands beside the very picture it was read from. It lives only in memory.
            val still = if (now.done != null && now.done !== told) Bitmap.createBitmap(p.pixels, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap() else null
            now.done?.let { if (it !== told && it.verdict.answer != told?.verdict?.answer) app.note("${it.verdict.answer}, ${l.diary.wait} ms after the batch came into view, last picture ${page.times.all} ms; ${l.diary}"); told = it }
            onNow(now, Seen(at, p.width, p.height, now.marks, still)); broken = 0
        } catch (e: Exception) { if (++broken > 5) throw e } // one bad picture does not end the scan
        if (l.calm) Thread.sleep(250) // all is known: the phone stays cool
    }

    /** One picture of the round. The square code counts only for the picture it stands in, because the next picture can show another pack. */
    private fun pack(p: drugsafe.reader.Picture, reader: drugsafe.reader.Reader, r: Round) {
        val sight = look(p); val l = r.live; if (l.skips(sight)) return
        try {
            val job = if (code?.isDone != false) app.codes(p).also { code = it } else null
            val at = l.area; val page = reader.read(p, LONGEST, Pick::cut, l.lines, l.side(p)); val now = r.add(page, sight, if (job == null) emptyList() else soon(job))
            if (round === r) onRound(now, Seen(at, p.width, p.height, now.marks), r.soFar, r.again); broken = 0
        } catch (e: Exception) { if (++broken > 5) throw e }
        if (now(r)) Thread.sleep(80) // the pack is counted: the phone only waits for the next one
    }
    private fun now(r: Round) = r.live.calm

    private companion object { const val LONGEST = 2_500L }
}

/** The round for the whole box: how many packs by now, and whether the one in view was there before. */
class Tour(val packs: Int, val again: Boolean)

/** "Near match", and one missing fact would settle it. */
val Step.Done.next get() = verdict.answer == Answer.NEAR && ask != null

enum class Place(val icon: Int, val word: Int) { SCAN(R.drawable.ic_barcode_scanner, R.string.scan), MINE(R.drawable.ic_pill, R.string.mine), RECALLS(R.drawable.ic_notifications, R.string.recalls), MENU(R.drawable.ic_menu, R.string.menu) }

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
fun ScanView(listMonth: String, seen: Seen?, now: Now, torch: Boolean, onTorch: () -> Unit, onNext: () -> Unit, onTest: () -> Unit = {}, onPlace: (Place) -> Unit = {}, onTook: (() -> Unit)? = null, onKeep: (() -> Unit)? = null, onShop: () -> Unit = {}, onMore: () -> Unit = {}, onType: () -> Unit = {}, onPhoto: () -> Unit = {}, onShoot: () -> Unit = {}, zoom: Float = 1f, canZoom: Boolean = true, onZoom: () -> Unit = {}, still: Seen? = null, tour: Tour? = null, onMode: (Boolean) -> Unit = {}, onReady: () -> Unit = {}, camera: @Composable () -> Unit) {
    val done = now.done.takeIf { tour == null }; val match = done?.verdict?.answer == Answer.MATCH; Bars(Night.paper, if (match) Ink.paper else Night.paper)
    BoxWithConstraints(Modifier.fillMaxSize().background(Night.paper)) {
        val most = maxHeight * .78f
        // The camera keeps its size and keeps running while an answer lies over it.
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                camera(); if (done == null) Glow(seen) else if (still != null && !match) Frozen(still)
                if (!match) Fixed(1.3f) { Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.list_of, month(listMonth)), Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).clickable(onClick = onTest).background(VEIL).heightIn(min = 48.dp).wrapContentHeight().padding(16.dp, 8.dp), Color.White, style = Type.small)
                    Spacer(Modifier.width(8.dp)); Change(Color.White, VEIL); Spacer(Modifier.width(8.dp)); val light = stringResource(R.string.light)
                    Box(Modifier.size(48.dp).clip(CircleShape).toggleable(torch, role = Role.Switch) { onTorch() }.background(if (torch) Color.White else VEIL).semantics { contentDescription = light }, Alignment.Center) { Icon(painterResource(R.drawable.ic_flashlight_on), null, tint = if (torch) Day.text else Color.White) }
                } }
                if (done == null) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .4f to Color(0xD90E1726), 1f to Color(0xF70E1726))).padding(20.dp, 12.dp, 20.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Fixed(1.1f) { Row(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(26.dp)).background(VEIL)) { for ((w, on) in listOf(R.string.one_pack to false, R.string.whole_box to true)) { val at = (tour != null) == on
                        Text(stringResource(w), Modifier.clip(RoundedCornerShape(26.dp)).background(if (at) Color.White else Color.Transparent).selectable(at, role = Role.Tab) { if (!at) onMode(on) }.heightIn(min = 48.dp).wrapContentHeight().padding(16.dp, 6.dp), if (at) Day.text else Color.White, style = Type.small.copy(fontWeight = FontWeight(600))) } } }
                    val word = stringResource(R.string.zoom); if (canZoom) Box(Modifier.padding(start = 10.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onZoom).background(VEIL).semantics { contentDescription = word }, Alignment.Center) { Fixed(1.15f) { Text("%.1fx".format(java.util.Locale.ROOT, zoom).replace(".0", ""), color = Color.White, style = Type.strong) } }
                    }
                    val exp = if (now.exp.isEmpty()) "" else month(now.exp)
                    if (now.batch.isNotEmpty() || exp.isNotEmpty()) Fixed(1.3f) { FlowRow(Modifier.padding(bottom = 10.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(20.dp, 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), itemVerticalAlignment = Alignment.CenterVertically) { // the date goes to a second line before a batch number breaks
                        if (now.batch.isNotEmpty()) Text(now.batch, color = Day.text, style = Type.lead); if (exp.isNotEmpty()) Text(exp, color = Day.quiet, style = Type.strong) } }
                    Fixed(1.3f) { Text(if (tour != null && now.done != null) stringResource(if (tour.again) R.string.round_same else R.string.round_next) else if (now.choose) stringResource(R.string.choose_way) else if (now.ask != null) stringResource(askText(now.ask!!)) else if (now.hint != null) hintText(now.hint) else stringResource(if (now.batch.isEmpty() && exp.isEmpty()) R.string.hint_medicine else R.string.reading),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Color.White, style = Type.lead, textAlign = TextAlign.Center) }
                    if (tour != null) Fixed(1.1f) { Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Text(pluralStringResource(R.plurals.packs, tour.packs, tour.packs), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Color.White, style = Type.heading.copy(fontSize = 28.sp, lineHeight = 32.sp))
                        Button(onReady, Modifier.heightIn(min = 56.dp), tour.packs > 0, RoundedCornerShape(16.dp), ButtonDefaults.buttonColors(Color.White, Day.text, Color(0x40FFFFFF), Color(0xB3FFFFFF))) { Text(stringResource(R.string.ready), style = Type.strong) }
                    } }
                    // In a round nothing stands beside the counter, until a pack cannot be read.
                    if (tour != null) { if (now.choose) Press(R.string.type_batch, Color.White, onType) } else Fixed(1.15f) { Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                        Other(R.string.choose_photo, Modifier.weight(1f), onPhoto, now.choose) { Icon(painterResource(R.drawable.ic_image), null, Modifier.size(26.dp), it) }
                        Other(R.string.take_photo, Modifier.weight(1f), onShoot, now.choose) { c -> Canvas(Modifier.size(34.dp)) { drawCircle(c, style = Stroke(3.dp.toPx()), radius = size.minDimension / 2 - 2.dp.toPx()); drawCircle(c, size.minDimension / 2 - 7.dp.toPx()) } }
                        Other(R.string.type_batch, Modifier.weight(1f), onType, now.choose) { Icon(painterResource(R.drawable.ic_keyboard), null, Modifier.size(26.dp), it) }
                    } }
                }
            }
            Places(Place.SCAN, onPlace, Night)
        }
        if (match) Column(Modifier.fillMaxSize().background(Ink.paper).semantics { liveRegion = LiveRegionMode.Assertive }) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                AnswerHead(done!!, listMonth, Modifier.background(ground(Answer.MATCH).first).statusBarsPadding().padding(top = 26.dp)); AnswerFacts(done); Box(Modifier.padding(horizontal = 24.dp)) { Press(R.string.shop_card, Ink.action, onShop) }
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
                        if (onKeep != null) if (none) Action(R.string.keep, Ink.text, Ink.paper, onKeep) else Press(R.string.keep, ink, onKeep)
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

/** Lies over the camera picture, so that white letters can be read on any pack. */
private val VEIL = Color(0xB30E1726)

/** Another way than the live camera. After a while without an answer the ways stand out: [now]. */
@Composable
private fun Other(word: Int, modifier: Modifier, onClick: () -> Unit, now: Boolean, icon: @Composable (Color) -> Unit) = Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(2.dp, 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(54.dp).clip(CircleShape).background(if (now) Color.White else Color(0x40FFFFFF)), Alignment.Center) { icon(if (now) Day.text else Color.White) }
    Text(stringResource(word), Modifier.padding(top = 4.dp), Color.White, style = Type.small, textAlign = TextAlign.Center) }

@Composable
fun Action(word: Int, back: Color, ink: Color, onClick: () -> Unit) = Button(onClick, Modifier.fillMaxWidth().heightIn(min = 58.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(back, ink)) { Text(stringResource(word), style = Type.strong, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }

/** How far letters may grow on a page with long words: on a narrow phone a Tamil word must still fit into one line. */
@Composable
fun roomy() = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 350) 1.15f else 1.4f

/** Letters grow with the phone's own setting, up to twice. Tamil words are long, and on a narrow phone they would break in the middle. */
@Composable
fun largest() = if (language() == "ta") roomy() else 2f

/** Cards in a list have less room than a whole page. */
@Composable
fun lists() = if (language() == "ta") roomy() else 1.4f

/** Short labels beside an icon grow with the phone's letter size only up to [most], so that no word breaks. */
@Composable
fun Fixed(most: Float, content: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, most)), content = content) }

@Composable
fun Places(at: Place, onPlace: (Place) -> Unit, inks: Inks = Ink) = Fixed(1.05f) { Row(Modifier.fillMaxWidth().background(inks.paper).navigationBarsPadding().padding(4.dp, 0.dp, 4.dp, 8.dp)) {
    for (p in Place.entries) { val c = if (p == at) inks.text else inks.quiet
        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Tab) { onPlace(p) }.heightIn(min = 56.dp).padding(1.dp, 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(p.icon), null, tint = c); Text(stringResource(p.word), color = c, style = Type.small.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight(if (p == at) 700 else 400)), textAlign = TextAlign.Center) }
    }
} }

/** The picture the answer was read from, with its batch lit. */
@Composable
private fun Frozen(s: Seen) = Canvas(Modifier.fillMaxSize().background(Night.paper)) {
    val k = minOf(size.width * .92f / s.wide, size.height * .36f / s.tall); val w = s.wide * k; val h = s.tall * k; val x = (size.width - w) / 2; val y = size.height * .1f + (size.height * .36f - h) / 2
    drawImage(s.still!!, dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize(w.toInt(), h.toInt())); for (q in s.marks) glow(q, x, y, k, k)
}

/** A soft light over the batch and the dates, at the place where the camera shows them. Nothing else is drawn over the pack. */
@Composable
private fun Glow(seen: Seen?) = Canvas(Modifier.fillMaxSize()) { seen?.let { s -> val a = s.area; for (q in s.marks) glow(q, size.width * a.left, size.height * a.top, size.width * a.wide / s.wide, size.height * a.tall / s.tall) } }

private fun DrawScope.glow(q: Quad, x: Float, y: Float, kx: Float, ky: Float) {
    val path = Path().apply { moveTo(x + q.x[0] * kx, y + q.y[0] * ky); for (n in 1..3) lineTo(x + q.x[n] * kx, y + q.y[n] * ky); close() }
    for (wide in listOf(26f, 18f, 10f)) drawPath(path, Color(0x1FBFD4FF), style = Stroke(wide.dp.toPx(), join = StrokeJoin.Round)); drawPath(path, Color(0x4DBFD4FF))
}

@Composable
fun ScanScreen(app: App, scan: ScanState, onTest: () -> Unit, onPlace: (Place) -> Unit, onTook: () -> Unit, onKeep: () -> Unit, onShop: () -> Unit, onType: () -> Unit, onPhoto: () -> Unit, onReady: () -> Unit) {
    val context = LocalContext.current; val touch = LocalHapticFeedback.current; val main = ContextCompat.getMainExecutor(context); val now = scan.now; val answer = now.done?.verdict?.answer.takeIf { !scan.whole }
    var may by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it; refused = !it }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }

    var fault by remember { mutableStateOf<String?>(null) }; var torch by remember { mutableStateOf(false) }; var zoom by remember { mutableFloatStateOf(1f) }; var nearest by remember { mutableFloatStateOf(1f) }
    var listMonth by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (!app.official.isDone) delay(50); listMonth = try { app.official.get().month } catch (e: Exception) { fault = "The list in this phone is damaged: ${e.cause}"; "" } }
    val code = now.done?.pack?.batches?.firstOrNull(); var felt by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(answer, code) { val key = "$answer $code"; if (answer != null && key != felt) touch.performHapticFeedback(HapticFeedbackType.Confirm); felt = key }
    LaunchedEffect(scan.packs.size) { if (scan.packs.size > scan.felt) touch.performHapticFeedback(HapticFeedbackType.Confirm); scan.felt = scan.packs.size }
    LaunchedEffect(scan.seen) { delay(2500); scan.seen = null } // old marks do not stay
    BackHandler(answer != null) { scan.next() }; BackHandler(scan.whole) { scan.mode(false) }

    val f = fault
    if (f != null) Notice(stringResource(R.string.camera_stopped), f, null) {}
    else if (!may) Notice(stringResource(R.string.camera_title), stringResource(R.string.camera_why), stringResource(R.string.camera_allow), onPlace) {
        if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) else ask.launch(Manifest.permission.CAMERA) }
    else ScanView(listMonth, scan.seen, now, torch, { torch = !torch }, scan::next, onTest, onPlace, onTook, onKeep, onShop, scan::more, onType, onPhoto, scan.scanner::shoot, zoom, nearest >= 1.5f, { zoom = if (zoom > 1f) 1f else minOf(2f, nearest) }, scan.still, if (scan.whole) Tour(scan.packs.size, scan.again) else null, scan::mode, onReady) { Camera(torch && answer != Answer.MATCH, Modifier.fillMaxSize(), { e -> main.execute { fault = e.toString() } }, area = scan.scanner::area, zoom = zoom, onZoomed = { at, most -> zoom = at; nearest = most }, wants = scan.scanner::wants, onPicture = scan.scanner::picture) }
}

/** Without the camera the lists and My medicines still work, so the way to them stays. */
@Composable
fun Notice(title: String, text: String, button: String?, onPlace: ((Place) -> Unit)? = null, onButton: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.paper).statusBarsPadding()) {
    Bars(Ink.paper)
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text(title, Modifier.fillMaxWidth(), Ink.text, style = Type.heading); Text(text, color = Ink.text, style = Type.body)
        if (button != null) Button(onButton, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp)) { Text(button, style = Type.strong) }
    }
    if (onPlace != null) Places(Place.SCAN, onPlace)
}
