package `in`.codersnextdoor.drugsafe

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.content.ContextCompat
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
    var now by mutableStateOf(Now()); var seen by mutableStateOf<Seen?>(null); var still by mutableStateOf<Seen?>(null); var shot by mutableStateOf<drugsafe.reader.Picture?>(null)
    /** The round for the whole box. */
    var whole by mutableStateOf(false); private set
    var packs by mutableStateOf<List<Kept>>(emptyList()); var again by mutableStateOf(false); var felt = 0
    fun mode(on: Boolean) { whole = on; packs = emptyList(); felt = 0; again = false; now = Now(); seen = null; still = null; scanner.switch(on) }
    val scanner: Scanner = Scanner(app, { p -> main.execute { shot = p } }, { n, s, all, twice -> main.execute { if (whole) { now = n; seen = s; packs = all; again = twice } } }) { n, s -> main.execute { come(n, s) } }
    /** What was read before the tap must not bring the old answer back. */
    private fun come(n: Now, s: Seen) { if (scanner.waits || whole) return; now = n; seen = s; if (n.done == null) still = null else if (s.still != null) still = s }
    fun next() { scanner.next(); now = Now(); seen = null; still = null }
    fun more() { scanner.more(); now = Now(now.batch, now.exp); seen = null; still = null }
}

/** What lies over the scan besides the camera: typing, a chosen photo and its answer, passing the list on. */
private enum class Side { PAPER, BILL, THROW, TYPE, PHOTO, PASS, SHOW, TAKE }

/** Moves between the places. Everything that lies over a place closes with the back key, the newest first. */
@Composable
fun Home(app: App, onTest: () -> Unit) {
    val context = LocalContext.current; val work = rememberCoroutineScope(); val scan = remember { ScanState(app, ContextCompat.getMainExecutor(context)) }
    var place by rememberSaveable { mutableStateOf(Place.SCAN) }; var typed by rememberSaveable { mutableStateOf("") }
    var took by remember { mutableStateOf<Listed?>(null) }; var at by remember { mutableStateOf<Taken?>(null) }; var card by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Listed?>(null) }; var shop by remember { mutableStateOf(false) }; var keep by remember { mutableStateOf<Kept?>(null) }
    var lists by remember { mutableStateOf<Official?>(null) }; val search = remember(lists) { lists?.let { Search(it.rows) } }; val box = remember(lists) { lists?.let { Box(it.rows) } }; var edit by remember { mutableStateOf<Kept?>(null) }
    var mine by remember { mutableStateOf<List<Kept>?>(null) }; var child by remember { mutableStateOf<Boolean?>(null) }; var trouble by remember { mutableStateOf<Int?>(null) }; val today = LocalDate.now()
    LaunchedEffect(Unit) { while (!app.official.isDone) delay(50); lists = try { app.official.get() } catch (e: Exception) { null } }
    LaunchedEffect(Unit) { mine = withContext(Dispatchers.IO) { app.vault.read() }; child = app.vault.child; if (app.vault.lost) trouble = R.string.mine_lost }
    val checked by produceState<List<Checked>?>(null, mine, box, child) { val m = mine; val b = box; if (m != null && b != null) value = withContext(Dispatchers.Default) { b.check(m, today.toString(), child) } }

    var side by remember { mutableStateOf<Side?>(null) }; val typing = remember { Typed() }; var result by remember { mutableStateOf<Step.Done?>(null) }; var bad by remember { mutableStateOf<Int?>(null) }
    /** One photo is read at a time, and only as long as the person waits for it. */
    var reading by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun look(load: () -> drugsafe.reader.Picture?) { reading?.cancel(); bad = null; result = null; side = Side.PHOTO; reading = work.launch {
        val s = try { withContext(Dispatchers.Default) { val p = load(); if (p == null) null else { val codes = app.codes(p); Still.check(app.reader.get(), p, app.official.get().rows, try { codes.get(800, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: Exception) { emptyList() }) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null }
        if (side == Side.PHOTO) when (s) { is Step.Done -> result = s; null -> bad = R.string.photo_bad; else -> bad = R.string.photo_none } } }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) look { picture(context, uri) } }
    LaunchedEffect(scan.shot) { scan.shot?.let { p -> scan.shot = null; look { p } } }
    val pick = { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    fun close() { reading?.cancel(); result = null; bad = null; side = null; typing.batch = ""; typing.name = ""; typing.date = "" }
    fun scanNow() { close(); scan.next(); place = Place.SCAN }
    fun hold(d: Step.Done, exp: String = d.pack.exp) { keep = Kept(if (side == Side.TYPE) typing.name.trim() else "", d.pack.batches.first(), exp, d.pack.text, today.toString(), d.pack.contents, d.verdict.answer, d.verdict.best?.row?.takeIf { d.verdict.answer != Answer.NOT_LISTED }?.id ?: "") }

    /** A bill: read twice, shown, and only what the person chose goes into the box. */
    var bill by remember { mutableStateOf(BillState()) }; var billEdit by remember { mutableStateOf<Int?>(null) }; var note by remember { mutableStateOf<Pair<Kept, Listed>?>(null) }; var cards by remember { mutableStateOf(false) }; var passed by remember { mutableStateOf<String?>(null) }
    fun toShop(d: Step.Done) { d.verdict.best?.row?.let { r -> note = Kept("", d.pack.batches.first(), d.pack.exp, d.pack.text, today.toString()) to r } }
    fun readBill(load: () -> drugsafe.reader.Picture?) { reading?.cancel(); bill = BillState(reading = true); side = Side.BILL; reading = work.launch {
        val got = try { withContext(Dispatchers.Default) { load()?.let { p -> val r = app.reader.get(); val (a, b) = Bill.LOOKS.map { r.read(p, Bill.LIMIT, most = Bill.LINES, side = it) }; Bill.read(a, b) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null }
        if (side == Side.BILL) bill = if (got == null) BillState(trouble = R.string.photo_bad) else if (got.isEmpty()) BillState(trouble = R.string.bill_none) else BillState(lines = got.map { BillLine(Kept(it.name, it.batch, it.exp, "", today.toString()), it.sure, it.sure) }) } }
    val billPick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) readBill { picture(context, uri) } }
    val billShoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val f = billFile(context); if (ok) readBill { try { picture(context, Uri.fromFile(f)) } finally { f.delete() } } else f.delete() }
    val billAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may -> if (may) billShoot.launch(shared(context, billFile(context))) }
    fun shoot() { if (context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) try { billShoot.launch(shared(context, billFile(context))) } catch (e: Exception) { billPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } else billAsk.launch(android.Manifest.permission.CAMERA) }
    /** A prescription: the photo is cut into lines, and the person reads them. Nothing of it is saved. */
    var paper by remember { mutableStateOf(PaperState()) }; var line by remember { mutableStateOf<PaperEdit?>(null) }; var asks by remember { mutableStateOf(false) }; val helper = remember(lists) { lists?.let { Paper(it.rows) } }
    val told by produceState<List<Told>>(emptyList(), paper.lines, helper, mine, child) { val h = helper; val l = paper.lines.map { it.line }; value = if (h == null) emptyList() else withContext(Dispatchers.Default) { h.check(l, mine.orEmpty(), today.toString(), child) } }
    fun readPaper(load: () -> drugsafe.reader.Picture?) { reading?.cancel(); paper = PaperState(reading = true); side = Side.PAPER; reading = work.launch {
        val got = try { withContext(Dispatchers.Default) { load()?.let { p -> shown(p) to Paper.spots(app.reader.get().read(p, Paper.LIMIT, most = Paper.LINES, side = Paper.SIDE)) } } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null }
        if (side == Side.PAPER) paper = if (got == null) PaperState(trouble = R.string.photo_bad) else PaperState(photo = got.first, spots = got.second, open = true) } }
    val paperPick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) readPaper { picture(context, uri) } }
    val paperShoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val f = billFile(context); if (ok) readPaper { try { picture(context, Uri.fromFile(f)) } finally { f.delete() } } else f.delete() }
    val paperAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may -> if (may) paperShoot.launch(shared(context, billFile(context))) }
    fun pickPaper() = paperPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun shootPaper() { if (context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) try { paperShoot.launch(shared(context, billFile(context))) } catch (e: Exception) { pickPaper() } else paperAsk.launch(android.Manifest.permission.CAMERA) }
    fun put(all: List<PaperLine>) { paper = PaperState(photo = paper.photo, spots = paper.spots, lines = all, open = paper.photo != null || all.isNotEmpty()); line = null }
    fun openPaper() { paper = PaperState(); side = Side.PAPER }
    fun share(text: String) { try { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) } catch (e: Exception) { } }
    val words = LocalResources.current // follows a change of the language
    /** The list as a file, for phones that are far apart. The seal is checked in the same way as with the moving code. */
    val listOpen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) work.launch {
        passed = try { val o = withContext(Dispatchers.IO) { app.take(bytes(context, uri)) }; lists = o; words.getString(R.string.pass_done, month(o.month)) } catch (e: BadStock) { words.getString(R.string.pass_bad) } catch (e: Exception) { words.getString(why(e)) } } }
    fun send() { work.launch { try { val f = withContext(Dispatchers.IO) { val o = app.official.get(); java.io.File(java.io.File(context.cacheDir, "list").apply { mkdirs() }, "DrugSafe-${o.month}.list").also { it.writeBytes(Relay.wrap(app.store.pass(o))) } }
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, shared(context, f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (e: Exception) { passed = words.getString(R.string.mine_not_saved) } } }

    /** Shown as saved only when it is saved. */
    fun save(all: List<Kept>, then: () -> Unit = {}) { work.launch { try { withContext(Dispatchers.IO) { app.vault.write(all, child) }; mine = all; trouble = null; then() } catch (e: Exception) { trouble = R.string.mine_not_saved; place = Place.MINE; keep = null; edit = null } } }
    fun tour() { close(); scan.mode(true); place = Place.SCAN }
    // A round that was left is not lost: what was counted by then goes into the box.
    LaunchedEffect(place) { val old = mine; if (place != Place.SCAN && scan.whole && scan.packs.isNotEmpty() && old != null) save(Round.join(old, scan.packs)) { scan.mode(true) } } // a new round, or a pack that is removed now would come back
    // The phone may end an app that is not in view.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { val old = mine; if (scan.whole && scan.packs.isNotEmpty() && old != null) save(Round.join(old, scan.packs)) }
    var remind by remember { mutableStateOf(Reminder.on(context)) }
    LaunchedEffect(Unit) { if (remind) Reminder.plan(context) } // an update of the app, or stopping it, takes its alarms away
    val remindAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may -> if (may) { Reminder.set(context, true); remind = true; trouble = null } else trouble = R.string.remind_not }
    fun reminds(on: Boolean) { if (on && android.os.Build.VERSION.SDK_INT >= 33) remindAsk.launch(android.Manifest.permission.POST_NOTIFICATIONS) else { Reminder.set(context, on); remind = on } }
    fun ready() { val old = mine; val new = scan.packs; if (old != null) save(Round.join(old, new)) { scan.mode(false); place = Place.MINE } }
    val call = { n: String -> try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null))) } catch (e: Exception) { } }
    val start = { r: Listed -> at = null; card = false; took = r }

    val back: (() -> Unit)? = when { note != null -> { { note = null } }; cards -> { { cards = false } }; asks -> { { asks = false } }; line != null -> { { line = null } }; billEdit != null -> { { billEdit = null } }; card -> { { card = false } }; took != null -> { { took = null } }; keep != null -> { { keep = null } }; edit != null -> { { edit = null } }; open != null -> { { open = null } }; result != null && side == Side.TYPE -> { { result = null } }; side == Side.SHOW || side == Side.TAKE -> { { side = Side.PASS } }; side != null -> { { close() } }; shop -> { { shop = false } }; place != Place.SCAN -> { { place = Place.SCAN } }; else -> null }
    val t = took; val k = keep; val e = edit; val o = open; val r = result; val listMonth = lists?.month ?: ""
    when {
        t != null && card -> CardView(t, taken(at, today)) { card = false }
        t != null -> TookView(t, at, { at = it }, call, { card = true }) { took = null }
        note != null -> { val n = note!!; val l = Note.shop(n.first, n.second); NoteView(R.string.shop_card, l.map { it.first to listOf(it.second) }, onShare = { share(Note.text(l)) }) { note = null } }
        cards -> NoteView(R.string.card, Note.box(checked.orEmpty()), Note.sources(checked.orEmpty()), { share(Note.text(checked.orEmpty(), listMonth)) }) { cards = false }
        asks -> NoteView(R.string.card, Paper.card(told), listOf(Paper.source).map { "${it.name}, read on ${it.read}: ${it.url}" }, { share(Paper.text(told)) }) { asks = false }
        line != null -> { val x = line!!; PaperEditView(x, paper.photo, { helper?.names(it).orEmpty() }, { new -> put(if (x.at == null) paper.lines + PaperLine(new, x.spot) else paper.lines.mapIndexed { i, l -> if (i == x.at) PaperLine(new, l.spot) else l }) }, x.at?.let { n -> { put(paper.lines.filterIndexed { i, _ -> i != n }) } }) { line = null } }
        billEdit != null -> { val n = billEdit!!; val all = bill.lines.orEmpty(); EditView(all[n].kept, { new -> bill = BillState(lines = all.mapIndexed { i, l -> if (i == n) BillLine(if (new.contents === l.kept.contents) Kept(new.name, new.batch, new.exp, "", new.added) else Kept(new.name, new.batch, new.exp, "", new.added, new.contents), l.sure, true) else l }); billEdit = null }, { bill = BillState(lines = all.filterIndexed { i, _ -> i != n }); billEdit = null }) { billEdit = null } }
        k != null -> KeepView(k, { new -> val old = mine; if (old != null) save(Round.join(old, listOf(new))) { keep = null; place = Place.MINE; close(); scan.next() } }) { keep = null }
        e != null -> EditView(e, { new -> save(mine.orEmpty().map { if (it === e) new else it }) { edit = null } }, { save(mine.orEmpty().filter { it !== e }) { edit = null } }) { edit = null }
        o != null -> RowView(o, { start(o) }) { open = null }
        r != null -> ResultView(r, listMonth, { r.verdict.best?.row?.let(start) }, { hold(r) }, { toShop(r) }, ::scanNow) { if (side == Side.TYPE) result = null else close() }
        side == Side.TYPE -> TypeView(typing, { p -> lists?.let { l -> val v = Rule.decide(p, l.rows); result = Step.Done(v, p, null, 0, 0) } }) { close() }
        side == Side.PHOTO -> PhotoView(bad, pick) { close() }
        side == Side.BILL -> BillView(bill, ::shoot, { billPick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, { n -> if (Codes.fold(bill.lines.orEmpty()[n].kept.batch).isEmpty()) billEdit = n /* without a batch there is nothing to check */ else bill = BillState(lines = bill.lines.orEmpty().mapIndexed { i, l -> if (i == n) BillLine(l.kept, l.sure, !l.take) else l }) }, { billEdit = it },
            { val old = mine; if (old != null) save(Round.join(old, bill.lines.orEmpty().filter { it.take }.map { it.kept })) { close(); place = Place.MINE } }) { close() }
        side == Side.PAPER -> PaperView(paper, told, ::shootPaper, ::pickPaper, { line = it }, { s, w -> put(paper.lines + PaperLine(w, s)) }, { asks = true }) { paper = PaperState(); close() }
        side == Side.THROW -> ThrowView { close() }
        side == Side.PASS -> PassView(listMonth, { side = Side.SHOW }, { side = Side.TAKE }, { listOpen.launch(arrayOf("*/*")) }, ::send, passed) { close() }
        side == Side.SHOW -> ShowScreen(app, listMonth) { side = Side.PASS }
        side == Side.TAKE -> TakeScreen(app, { lists = it }, ::scanNow) { side = Side.PASS }
        shop -> ShopScreen(lists) { shop = false }
        place == Place.MINE -> BoxView(checked, listMonth, trouble, child, { c -> child = c; save(mine.orEmpty()) }, { edit = it }, start, ::tour, { bill = BillState(); side = Side.BILL }, { a, b -> note = a to b }, { cards = true }, { side = Side.THROW }, { passed = null; side = Side.PASS }, remind, ::reminds, ::openPaper) { place = it }
        place == Place.MENU -> MenuView({ place = it }, { side = Side.TYPE }, ::tour, { bill = BillState(); side = Side.BILL }, ::openPaper, { if (checked.isNullOrEmpty()) place = Place.MINE else cards = true }, { side = Side.THROW }, { shop = true }, { passed = null; side = Side.PASS }, call)
        place == Place.RECALLS -> RecallsView(lists, search, typed, { typed = it }, { open = it }, { shop = true }, { passed = null; side = Side.PASS }) { place = it }
        else -> ScanScreen(app, scan, onTest, { place = it }, { scan.now.done?.verdict?.best?.row?.let(start) }, { scan.now.done?.let { d -> hold(d, scan.now.exp) } }, { scan.now.done?.let(::toShop) }, { side = Side.TYPE }, pick, ::ready)
    }
    BackHandler(back != null) { back?.invoke() } // last, so it goes before the scan's own back key
}
