package `in`.codersnextdoor.drugsafe

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    fun picture(p: drugsafe.reader.Picture) {
        if (paused) return
        val reader = app.reader.get(); val rows = app.official.get().rows
        val s = scan ?: Scan(rows).also { scan = it }
        val sight = look(p)
        if (sight.blur && s.waits()) return // a sharp picture comes in a moment
        val codes = app.codes(p)
        val page = if (s.left > 0) reader.read(p, s.left, Pick::cut) else null
        val step = if (page == null) s.end() else s.add(page, sight, soon(codes))
        // One instruction was given, but the batch was seen: the next pictures of the same pack go on from here.
        if (step !is Step.Going) scan = if (step is Step.Tell && step.hint == Hint.AGAIN) Scan(rows, s.frames) else null
        if (step is Step.Done) paused = true
        onStep(step, Seen(page?.boxes ?: emptyList(), p.width, p.height))
    }
}

@Composable
fun ScanScreen(app: App, onTest: () -> Unit) {
    val context = LocalContext.current; val touch = LocalHapticFeedback.current
    var may by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it; refused = !it }
    LaunchedEffect(Unit) { if (!may) ask.launch(Manifest.permission.CAMERA) }

    var done by remember { mutableStateOf<Step.Done?>(null) }; var hint by remember { mutableStateOf<Hint?>(null) }
    var seen by remember { mutableStateOf<Seen?>(null) }; var fault by remember { mutableStateOf<String?>(null) }; var torch by remember { mutableStateOf(false) }
    val main = context.mainExecutor
    val scanner = remember { Scanner(app) { step, s -> main.execute { seen = s; if (step is Step.Tell) hint = step.hint; if (step is Step.Done) { done = step; hint = null } } } }
    LaunchedEffect(done) { if (done != null) touch.performHapticFeedback(HapticFeedbackType.Confirm) }
    LaunchedEffect(seen) { delay(700); if (done == null) seen = null } // old marks do not stay

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (may) Camera(torch, Modifier.fillMaxSize(), { e -> main.execute { fault = e.toString() } }, scanner::picture)
            Marks(seen)
            if (may) TextButton({ torch = !torch }, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) { Text(if (torch) "Light off" else "Light", color = Color.White, fontSize = 17.sp) }
            TextButton(onTest, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) { Text("Phone test", color = Color.White, fontSize = 17.sp) }
        }
        Surface(shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), color = Ink.paper, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.navigationBarsPadding().heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val d = done; val f = fault
                when {
                    f != null -> { Text("The camera or reader stopped", fontSize = 22.sp, fontWeight = FontWeight.Bold); Text(f, fontSize = 15.sp, color = Ink.quiet) }
                    !may -> {
                        Text("Allow the camera to scan", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Button({ if (refused) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) else ask.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth().height(54.dp)) { Text("Allow camera", fontSize = 18.sp) }
                    }
                    d != null -> AnswerSheet(d) { done = null; seen = null; scanner.paused = false }
                    else -> Text(when (hint) { Hint.LIGHT -> "Too dark. Turn on the light."; Hint.GLARE -> "Tilt the pack away from the light."; Hint.STILL -> "Hold still."; Hint.CLOSER -> "Move closer."; Hint.SHOW_BATCH -> "Show the batch number."; Hint.TURN -> "Turn the pack. Find the batch number."; Hint.FLAP -> "Open the flap. The batch is there."; Hint.AGAIN -> "Hold still. Reading the batch again."; Hint.CLASH -> "Code and print name different batches. Ask the shop."; null -> "Show the batch number." }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The guide, and a line under each piece of print that was found. */
@Composable
private fun Marks(seen: Seen?) = Canvas(Modifier.fillMaxSize()) {
    val x = size.width * Guide.LEFT; val y = size.height * Guide.TOP; val w = size.width * Guide.WIDE; val h = size.height * Guide.TALL
    val c = 28.dp.toPx(); val s = Stroke(4.dp.toPx())
    for ((cx, cy, sx, sy) in listOf(listOf(x, y, 1f, 1f), listOf(x + w, y, -1f, 1f), listOf(x, y + h, 1f, -1f), listOf(x + w, y + h, -1f, -1f)))
        drawPath(Path().apply { moveTo(cx + sx * c, cy); lineTo(cx, cy); lineTo(cx, cy + sy * c) }, Color.White, style = s)
    seen?.let { v -> val k = w / v.wide; val m = h / v.tall
        for (q in v.boxes) drawLine(Color.White, Offset(x + q.x[3] * k, y + q.y[3] * m), Offset(x + q.x[2] * k, y + q.y[2] * m), 3.dp.toPx()) }
}

@Composable
private fun AnswerSheet(d: Step.Done, onNext: () -> Unit) {
    val v = d.verdict; val r = v.best?.row
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (v.answer == Answer.MATCH) Canvas(Modifier.size(6.dp, 44.dp).padding(end = 0.dp)) { drawRect(Ink.listed, size = Size(size.width, size.height)) }
        Text(when (v.answer) { Answer.MATCH -> "Match"; Answer.NEAR -> "Near match"; else -> "Not listed" }, Modifier.padding(start = if (v.answer == Answer.MATCH) 12.dp else 0.dp), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold,
            color = if (v.answer == Answer.MATCH) Ink.listed else Ink.text)
    }
    Text(when (v.answer) {
        Answer.MATCH -> "This batch is on the official failed list. Do not use it."
        Answer.NEAR -> when (d.ask) { Ask.EXPIRY -> "Show the expiry date."; Ask.NAME -> "Show the medicine name."; Ask.MAKER -> "Show the maker's name."; else -> "Compare the letters below." }
        else -> "This batch is not on the lists in this phone."
    }, fontSize = 18.sp)
    if (d.pack.exp.isNotEmpty() && d.pack.exp < java.time.YearMonth.now().toString()) Text("The expiry date is over. Do not use it.", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Fact("On the pack", listOfNotNull(d.pack.batches.firstOrNull(), d.pack.exp.ifEmpty { null }?.let { "expiry $it" }).joinToString(", "))
    if (r != null) { Fact("On the list", listOf(r.batch, if (r.exp.isEmpty()) "" else "expiry ${r.exp}").filter { it.isNotEmpty() }.joinToString(", ")); Fact("Medicine", r.product); Fact("Reason", r.reason) }
    Text("${"%.1f".format(d.ms / 1000.0)} s, ${d.frames} pictures", fontSize = 14.sp, color = Ink.quiet)
    Button(onNext, Modifier.fillMaxWidth().height(54.dp)) { Text("Scan next", fontSize = 18.sp) }
}

@Composable
private fun Fact(name: String, value: String) = Column { Text(name, fontSize = 14.sp, color = Ink.quiet); Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
