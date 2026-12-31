package `in`.codersnextdoor.drugsafe

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import drugsafe.brain.*
import drugsafe.brain.Row as Listed
import java.time.LocalDate
import java.util.concurrent.Executor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The one live scan of the app. It is kept while the person looks at another place, so nothing has to be read twice. */
class ScanState(app: App, main: Executor) {
    var now by mutableStateOf(Now()); var seen by mutableStateOf<Seen?>(null)
    val scanner = Scanner(app, { s -> main.execute { seen = Seen(s.boxes, s.wide, s.tall, seen?.marks ?: emptyList()) } }) { n, s -> main.execute { now = n; seen = s } }
    fun next() { now = Now(); seen = null; scanner.next() }
}

/** Moves between the places. Everything that lies over a place closes with the back key, the newest first. */
@Composable
fun Home(app: App, onTest: () -> Unit) {
    val context = LocalContext.current; val work = rememberCoroutineScope(); val scan = remember { ScanState(app, context.mainExecutor) }
    var place by rememberSaveable { mutableStateOf(Place.SCAN) }; var typed by rememberSaveable { mutableStateOf("") }
    var took by remember { mutableStateOf<Listed?>(null) }; var at by remember { mutableStateOf<Taken?>(null) }; var card by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Listed?>(null) }; var shop by remember { mutableStateOf(false) }; var keep by remember { mutableStateOf<Kept?>(null) }
    var lists by remember { mutableStateOf<Official?>(null) }; val search = remember(lists) { lists?.let { Search(it.rows) } }; val shelf = remember(lists) { lists?.let { Shelf(it.rows) } }
    var mine by remember { mutableStateOf<List<Kept>?>(null) }; var trouble by remember { mutableStateOf<Int?>(null) }; val today = LocalDate.now()
    LaunchedEffect(Unit) { while (!app.official.isDone) delay(50); lists = try { app.official.get() } catch (e: Exception) { null } }
    LaunchedEffect(Unit) { mine = withContext(Dispatchers.IO) { app.vault.read() }; if (app.vault.lost) trouble = R.string.mine_lost }
    val checked by produceState<Pair<List<Checked>, List<Pair<String, List<Kept>>>>?>(null, mine, shelf) { val m = mine; val s = shelf; if (m != null && s != null) value = withContext(Dispatchers.Default) { m.map { Checked(it, s.check(it)) } to s.twice(m) } }

    /** Shown as saved only when it is saved. */
    fun save(all: List<Kept>, then: () -> Unit = {}) { work.launch { try { withContext(Dispatchers.IO) { app.vault.write(all) }; mine = all; trouble = null; then() } catch (e: Exception) { trouble = R.string.mine_not_saved; place = Place.MINE; keep = null } } }
    val call = { n: String -> try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null))) } catch (e: Exception) { } }
    val start = { r: Listed -> at = null; card = false; took = r }

    val back: (() -> Unit)? = when { card -> { { card = false } }; took != null -> { { took = null } }; keep != null -> { { keep = null } }; open != null -> { { open = null } }; shop -> { { shop = false } }; place != Place.SCAN -> { { place = Place.SCAN } }; else -> null }
    val t = took; val k = keep; val o = open
    when {
        t != null && card -> CardView(t, taken(at, today)) { card = false }
        t != null -> TookView(t, at, { at = it }, call, { card = true }) { took = null }
        k != null -> KeepView(k, { new -> val old = mine; if (old != null) save(old.filter { it.batch != new.batch || !it.name.equals(new.name, true) } + new) { keep = null; place = Place.MINE; scan.next() } }) { keep = null }
        o != null -> RowView(o, { start(o) }) { open = null }
        shop -> ShopScreen(lists) { shop = false }
        place == Place.MINE -> MineView(checked?.first, checked?.second ?: emptyList(), lists?.month ?: "", today.toString(), trouble, { gone -> save(mine.orEmpty().filter { it !== gone }) }, start) { place = it }
        place == Place.RECALLS -> RecallsView(lists, search, typed, { typed = it }, { open = it }, { shop = true }) { place = it }
        else -> ScanScreen(app, scan, onTest, { place = it }, { scan.now.done?.verdict?.best?.row?.let(start) }) {
            val d = scan.now.done; if (d != null) { val name = shelf?.ingredients(d.pack.text)?.sorted()?.take(2)?.joinToString(", ")?.replaceFirstChar(Char::uppercase) ?: ""
                keep = Kept(name, d.pack.batches.first(), scan.now.exp, d.pack.text, today.toString()) }
        }
    }
    BackHandler(back != null) { back?.invoke() } // last, so it goes before the scan's own back key
}
