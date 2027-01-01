package `in`.codersnextdoor.drugsafe

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import drugsafe.brain.Pick
import drugsafe.brain.Scan
import drugsafe.brain.Step
import drugsafe.reader.Picture
import drugsafe.reader.Reader
import drugsafe.reader.Setup
import drugsafe.reader.look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** 20 scans, then short comparisons of other settings. Every scan has its limit, and a camera that sends nothing counts as a failed scan, so this always ends. */
class PhoneTest(private val app: App, private val scans: Int = 20, private val say: (String) -> Unit) {
    private val newest = ArrayBlockingQueue<Picture>(1)
    @Volatile var stop = false
    fun picture(p: Picture) { newest.poll(); newest.offer(p) }

    private class One(val ms: Long, val end: String, val find: List<Long>, val read: List<Long>, val lines: Int, val boxes: Int, val whole: Int, val first: String, val codes: Set<String>)

    private fun scan(reader: Reader): One {
        val rows = app.official.get().rows; newest.clear(); val began = System.nanoTime(); val s = Scan(rows)
        val find = ArrayList<Long>(); val read = ArrayList<Long>(); var lines = 0; var boxes = 0; var whole = 0; var first = ""; val codes = HashSet<String>(); var step: Step = Step.Going
        while (step is Step.Going) {
            val p = if (s.left > 0) newest.poll(s.left, TimeUnit.MILLISECONDS) else null
            step = if (p == null) s.end() else { 
                val sight = look(p)
                if (sight.blur && s.waits()) continue
                val job = app.codes(p); val page = reader.read(p, s.left, Pick::cut); find += page.times.find; read += page.times.read; lines = page.lines.size; boxes = page.boxes.size; if (page.whole) whole++
                if (find.size == 1) first = Pick.fields(page.lines).let { f -> (if (f.labelled) "batch" else "no batch") + if (f.exp.isEmpty()) "" else "+expiry" }
                val c = soon(job); job.cancel(false); codes += c; s.add(page, sight, c)
            }
        }
        val end = when (step) { is Step.Done -> "${step.verdict.answer} ${step.pack.batches.firstOrNull()} ${step.pack.exp}"; is Step.Tell -> "no batch: ${step.hint}"; else -> "" }
        return One((System.nanoTime() - began) / 1_000_000, end, find, read, lines, boxes, whole, first, codes)
    }

    companion object { fun saved(app: App) = java.io.File(app.filesDir, "test.txt") }

    private fun mid(x: List<Long>, share: Double = .5) = if (x.isEmpty()) 0 else x.sorted()[minOf(x.size - 1, Math.ceil(share * x.size).toInt() - 1).coerceAtLeast(0)]
    private fun line(name: String, r: List<One>) = "$name: median ${mid(r.map { it.ms })} ms, slowest 1 in 20 ${mid(r.map { it.ms }, .95)} ms, find ${mid(r.flatMap { it.find })} ms, read ${mid(r.flatMap { it.read })} ms, pictures ${r.sumOf { it.find.size }}, whole ${r.sumOf { it.whole }}, lines ${r.last().lines} of ${r.last().boxes}"

    /** The moving code as this phone draws it, read by its own code reader, taken by a phone that has only the first list. */
    private fun pass(): String {
        val t = System.nanoTime(); val dir = java.io.File(app.cacheDir, "pass").apply { deleteRecursively() }
        val first = org.json.JSONObject(app.bytes("lists/manifest.json").decodeToString()).let { o -> val a = o.getJSONArray("files"); val m = (0 until a.length()).map { a.getJSONObject(it) }.minBy { it.getString("month") }; org.json.JSONObject().put("files", org.json.JSONArray().put(m)).toString().encodeToByteArray() }
        val old = drugsafe.brain.ListStore(dir) { if (it == "manifest.json") first else app.bytes("lists/$it") }; val have = old.open()
        val from = drugsafe.brain.Relay.Sender(drugsafe.brain.Relay.wrap(app.store.pass(app.official.get()))); val to = drugsafe.brain.Relay.Receiver(); var shown = 0; var got: ByteArray? = null
        while (got == null && shown < from.blocks * 4) { val b = drawn(from.part(shown++)); val big = android.graphics.Bitmap.createScaledBitmap(b, b.width * 5, b.height * 5, false)
            for (x in app.parts(Picture(big.width, big.height, IntArray(big.width * big.height).also { big.getPixels(it, 0, big.width, 0, 0, big.width, big.height) }))) got = got ?: to.add(x) }
        val end = try { got?.let { old.take(it, have).month } ?: "DID NOT ARRIVE" } catch (e: Exception) { "REFUSED $e" }; dir.deleteRecursively()
        return "passing the list: ${from.blocks} parts, $shown codes shown, ${have.month} to $end, ${(System.nanoTime() - t) / 1_000_000} ms"
    }

    fun run(): String {
        val out = object : ArrayList<String>() { // saved line by line: a crash must not lose the result
            override fun add(element: String) = super.add(element).also { saved(app).writeText(joinToString("\n")) }
        }
        out += "DrugSafe ${app.packageManager.getPackageInfo(app.packageName, 0).versionName}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Runtime.getRuntime().availableProcessors()} cores"
        out += "live scans: " + if (app.notes.isEmpty()) "none yet" else app.notes.joinToString("") { "\n- $it" }
        try {
            val t = System.nanoTime(); val main = app.reader.get(); app.official.get(); out += "waited for lists and reader ${(System.nanoTime() - t) / 1_000_000} ms"
            newest.clear(); newest.poll(3, TimeUnit.SECONDS)?.let { out += "picture ${it.width} x ${it.height}" } ?: run { out += "THE CAMERA SENT NO PICTURE" }
            val all = ArrayList<One>()
            val memory = ArrayList<Long>(); val inside = ArrayList<String>() // every 20 scans: all of it, and the two parts inside
            fun weigh() { System.gc(); Thread.sleep(300); val j = Runtime.getRuntime(); memory += android.os.Debug.getPss() / 1024; inside += "${(j.totalMemory() - j.freeMemory()) shr 20}+${android.os.Debug.getNativeHeapAllocatedSize() shr 20}" }
            for (i in 1..scans) { if (stop) break; say("Scan $i of $scans"); all += scan(main); if (i % 20 == 0 && scans > 20) weigh() }
            if (memory.size > 1) { out += "memory after 20 scans ${memory[0]} MB, after ${memory.size * 20} scans ${memory.last()} MB"; out += "memory every 20 scans, MB: ${memory.joinToString(" ")}; Java + native: ${inside.joinToString(" ")}" }
            if (all.isNotEmpty()) { out += line("main", all); out += "ends: " + all.groupingBy { it.end }.eachCount().entries.joinToString("; ") { "${it.value} x ${it.key}" }; out += "over the limit: ${all.count { it.ms > Scan.LIMIT + 200 }}" }
            if (all.isNotEmpty()) { out += "first picture: " + all.groupingBy { it.first }.eachCount().entries.joinToString("; ") { "${it.value} x ${it.key}" }; out += "square codes: " + all.flatMap { it.codes }.distinct().take(3).joinToString(" ; ") { it.take(60) }.ifEmpty { "none" } }
            say("Passing the list"); out += pass()
            for ((name, setup) in listOf(
                "side 512" to Setup(side = 512, threads = App.threads), "side 768" to Setup(side = 768, threads = App.threads), "2 threads" to Setup(threads = 2),
                "no spinning" to Setup(threads = App.threads, tune = { it.addConfigEntry("session.intra_op.allow_spinning", "0") }))) {
                if (stop) break
                say("Trying $name")
                try { app.newReader(setup).use { r -> out += line(name, List(4) { scan(r) }) } } catch (e: Throwable) { out += "$name failed: ${e.message?.take(120)}" }
            }
        } catch (e: Throwable) { out += "STOPPED: $e ${e.stackTrace.take(4).joinToString(" < ")}" }
        if (stop) out += "stopped by hand"
        return out.joinToString("\n")
    }
}

@Composable
fun TestScreen(app: App, scans: Int = 20, onBack: () -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val main = ContextCompat.getMainExecutor(context)
    var now by remember { mutableStateOf("") }; var result by remember { mutableStateOf(PhoneTest.saved(app).run { if (exists()) readText() else "" }) }; var fault by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val test = remember { PhoneTest(app, scans) { s -> main.execute { now = s } } }
    DisposableEffect(Unit) { onDispose { test.stop = true } }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Camera(false, Modifier.fillMaxWidth().weight(1f), { e -> main.execute { fault = e.toString() } }, onPicture = test::picture)
        Column(Modifier.fillMaxWidth().background(Ink.paper).navigationBarsPadding().padding(20.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (busy) now else if (result.isEmpty()) "Hold a pack still, then start." else "Finished", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (fault.isNotEmpty()) Text(fault, fontSize = 15.sp)
            if (result.isNotEmpty()) SelectionContainer { Text(result, fontSize = 14.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (result.isEmpty() || busy) Button({ busy = true; test.stop = false; scope.launch { result = withContext(Dispatchers.Default) { test.run() }; busy = false } }, Modifier.weight(1f).height(54.dp), enabled = !busy) { Text("Start", fontSize = 18.sp) }
                else Button({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, listOf(result, fault).joinToString("\n")), null)) }, Modifier.weight(1f).height(54.dp)) { Text("Send result", fontSize = 18.sp) }
                OutlinedButton({ if (busy) test.stop = true else if (result.isEmpty()) onBack() else { PhoneTest.saved(app).delete(); result = "" } }, Modifier.weight(1f).height(54.dp)) { Text(if (busy) "Stop" else if (result.isEmpty()) "Back" else "Again", fontSize = 18.sp) }
            }
        }
    }
}
