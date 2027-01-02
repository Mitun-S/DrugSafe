package `in`.codersnextdoor.drugsafe

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import drugsafe.brain.*

/** One line the person has chosen, and where it stands on the photo. */
class PaperLine(val line: Written, val spot: Writing?)
/** The photo stays in memory only, and goes away with the page. */
class PaperState(val reading: Boolean = false, val trouble: Int? = null, val photo: ImageBitmap? = null, val spots: List<Writing> = emptyList(), val lines: List<PaperLine> = emptyList(), val open: Boolean = false)
/** The line that is being written. [at] is its number, or null for a new one. */
class PaperEdit(val at: Int?, val spot: Writing?, val was: Written?)
fun shown(p: drugsafe.reader.Picture): ImageBitmap = Bitmap.createBitmap(p.pixels, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap()

/** One line, cut out of the photo and drawn as wide as the screen. */
@Composable
private fun Cut(photo: ImageBitmap, s: Writing) { val x = (s.left * photo.width).toInt(); val y = (s.top * photo.height).toInt(); val w = ((s.right - s.left) * photo.width).toInt().coerceIn(1, photo.width - x); val h = ((s.bottom - s.top) * photo.height).toInt().coerceIn(1, photo.height - y); val say = stringResource(R.string.p_line)
    Canvas(Modifier.fillMaxWidth().aspectRatio((w.toFloat() / h).coerceIn(1.6f, 12f)).clip(RoundedCornerShape(10.dp)).background(Ink.paper).semantics { contentDescription = say }) {
        val k = minOf(size.width / w, size.height / h); val a = (w * k).toInt(); val b = (h * k).toInt(); drawImage(photo, IntOffset(x, y), IntSize(w, h), IntOffset(((size.width - a) / 2).toInt(), ((size.height - b) / 2).toInt()), IntSize(a, b)) } }

@Composable
fun dose(d: Dose) = stringResource(when (d) { Dose.ONCE -> R.string.d_once; Dose.TWICE -> R.string.d_twice; Dose.THREE -> R.string.d_three; Dose.FOUR -> R.string.d_four; Dose.NIGHTLY -> R.string.d_nightly; Dose.NEEDED, Dose.SOS -> R.string.d_needed; Dose.NOW -> R.string.d_now
    Dose.AFTER -> R.string.d_after; Dose.BEFORE -> R.string.d_before; Dose.MORNING -> R.string.d_morning; Dose.NOON -> R.string.d_noon; Dose.NIGHT -> R.string.d_night; Dose.BED -> R.string.d_bed })
/** The short words in plain ones, or that the app does not explain them. */
@Composable
private fun doses(typed: String): String { val all = Paper.doses(typed); return if (all.isEmpty()) stringResource(R.string.p_no_dose) else { val words = all.map { dose(it) }.joinToString(", "); stringResource(if (all.all { it.official }) R.string.p_means else R.string.p_usual, words) } }

/** A prescription: the person reads it, line by line, and the app helps. [told] has one answer for each chosen line. */
@Composable
fun PaperView(s: PaperState, told: List<Told>, onShoot: () -> Unit, onPick: () -> Unit, onEdit: (PaperEdit) -> Unit, onPut: (Writing, Written) -> Unit, onCard: () -> Unit, onBack: () -> Unit) = Page(stringResource(R.string.paper), onBack) { Fixed(lists()) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    if (s.reading) Text(stringResource(R.string.p_looking), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.lead)
    else if (!s.open) {
        Text(stringResource(s.trouble ?: R.string.p_what), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.body)
        Say(stringResource(R.string.take_photo), Ink.action, Ink.onAction, onClick = onShoot); Say(stringResource(R.string.choose_photo), Ink.soft, Ink.text, onClick = onPick); Say(stringResource(R.string.p_type), Ink.soft, Ink.text) { onEdit(PaperEdit(null, null, null)) }
        Text(stringResource(R.string.p_limit), color = Ink.quiet, style = Type.small)
    } else {
        for ((i, t) in told.withIndex()) Chosen(t, s.lines.getOrNull(i)?.spot, s.photo) { s.lines.getOrNull(i)?.let { onEdit(PaperEdit(i, it.spot, it.line)) } }
        if (told.isNotEmpty()) { Say(stringResource(R.string.card), Ink.action, Ink.onAction, onClick = onCard); Text(stringResource(R.string.p_ask_all), color = Ink.text, style = Type.strong) }
        val photo = s.photo; val rest = s.spots.filter { x -> s.lines.none { it.spot === x } }
        if (photo != null && rest.isNotEmpty()) { Text(stringResource(R.string.p_choose), Modifier.semantics { heading() }, Ink.text, style = Type.lead)
            for (x in rest) Column(Modifier.fillMaxWidth().background(Ink.soft, RoundedCornerShape(18.dp)).padding(14.dp, 14.dp, 14.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Cut(photo, x)
                for (n in x.maybe) Name(stringResource(R.string.p_maybe, substance(n))) { onEdit(PaperEdit(null, x, Written(n.replaceFirstChar(Char::uppercase)))) }
                Press(R.string.p_write, Ink.action) { onEdit(PaperEdit(null, x, null)) }; Press(R.string.p_cannot, Ink.action) { onPut(x, Written("", unread = true)) } } }
        else if (photo != null && s.spots.isEmpty()) Text(stringResource(R.string.p_none), color = Ink.text, style = Type.body)
        Say(stringResource(R.string.p_more), Ink.soft, Ink.text) { onEdit(PaperEdit(null, null, null)) }
        Say(stringResource(R.string.take_photo), Ink.soft, Ink.text, onClick = onShoot); Text(stringResource(R.string.p_limit), color = Ink.quiet, style = Type.small); Draft(Ink.quiet)
    }
} } }

@Composable
private fun Name(word: String, onClick: () -> Unit) = Text(word, Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).widthIn(min = 64.dp).padding(end = 16.dp).wrapContentHeight(), Ink.action, style = Type.strong)

/** One chosen line: what the person read, what the short words mean, and what to ask. Never a green sign, never "right". */
@Composable
private fun Chosen(t: Told, spot: Writing?, photo: ImageBitmap?, onEdit: () -> Unit) { val l = t.line; val ask = l.unread || !t.known || t.alike.isNotEmpty() || t.warnings.isNotEmpty() || t.have == Have.STRENGTH || t.have == Have.COMPARE; val (back, ink) = if (ask) Ink.again to Ink.onAgain else Ink.soft to Ink.text
    val all = if (l.unread) listOf(stringResource(R.string.p_unread)) else listOfNotNull(if (l.dose.isBlank()) null else l.dose + ": " + doses(l.dose), if (t.known) null else stringResource(R.string.p_unknown), if (t.alike.isEmpty()) null else stringResource(R.string.p_alike, t.alike.joinToString(", ") { it.replaceFirstChar(Char::uppercase) })) +
        t.warnings.groupBy { "${it.danger} ${it.what}" }.values.map { text(it) } + stringResource(when (t.have) { Have.NONE -> R.string.p_not_in; Have.SAME -> R.string.p_same; Have.STRENGTH -> R.string.p_strength; Have.COMPARE -> R.string.p_compare }, t.pack?.let { title(it) } ?: "")
    Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(18.dp)).padding(18.dp, 14.dp, 14.dp, 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (spot != null && photo != null) Cut(photo, spot)
        if (!l.unread) Text(l.name, color = ink, style = Type.lead)
        for (w in all) Text(w, color = ink, style = Type.strong)
        for (n in t.warnings.map { it.source.name }.distinct()) Text(n, color = ink, style = Type.small)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Press(R.string.edit, ink, onEdit); Listen((listOf(l.name).filter { it.isNotEmpty() } + all).joinToString(". "), ink, back) }
    } }

/** The person writes what stands on the paper. Names come from the first letters and go in only with a tap. */
@Composable
fun PaperEditView(e: PaperEdit, photo: ImageBitmap?, names: (String) -> List<String>, onSave: (Written) -> Unit, onRemove: (() -> Unit)?, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(e.was?.name ?: "") }; var time by rememberSaveable { mutableStateOf(e.was?.dose ?: "") }; val some = remember(name) { names(name) }
    Page(stringResource(R.string.p_write), onBack) {
        if (photo != null && e.spot != null) Cut(photo, e.spot)
        Write(R.string.p_name, name) { name = it.take(80) }
        for (n in some) Name(substance(n)) { name = n.replaceFirstChar(Char::uppercase) + name.dropWhile { it.isLetter() } }
        Write(R.string.p_when, time, if (time.isBlank()) stringResource(R.string.p_like) else doses(time), last = true, caps = KeyboardCapitalization.Characters) { time = it.take(40) }
        Say(stringResource(R.string.save), Ink.action, Ink.onAction, on = name.isNotBlank()) { onSave(Written(name.trim(), time.trim())) }
        Say(stringResource(R.string.p_cannot), Ink.soft, Ink.text) { onSave(Written("", unread = true)) }
        if (onRemove != null) Say(stringResource(R.string.remove), Ink.soft, Ink.text, onClick = onRemove)
    }
}

private class Item(val icon: Int, val word: String, val below: Int?, val on: () -> Unit)

/** Every feature in its own section, in the order in which a family needs them. */
@Composable
fun MenuView(onPlace: (Place) -> Unit, onType: () -> Unit, onRound: () -> Unit, onBill: () -> Unit, onPaper: () -> Unit, onCard: () -> Unit, onThrow: () -> Unit, onShop: () -> Unit, onPass: () -> Unit, onCall: (String) -> Unit) = Page(stringResource(R.string.menu), null, { Places(Place.MENU, onPlace) }) { Fixed(lists()) { Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Group(R.string.g_check, Item(R.drawable.ic_barcode_scanner, stringResource(R.string.mine_scan), R.string.m_scan) { onPlace(Place.SCAN) }, Item(R.drawable.ic_keyboard, stringResource(R.string.type_batch), R.string.m_type, onType), Item(R.drawable.ic_notifications, stringResource(R.string.recalls), R.string.m_recalls) { onPlace(Place.RECALLS) })
    Group(R.string.g_doctor, Item(R.drawable.ic_paper, stringResource(R.string.paper), R.string.m_paper, onPaper), Item(R.drawable.ic_paper, stringResource(R.string.card), R.string.m_card, onCard))
    Group(R.string.g_home, Item(R.drawable.ic_pill, stringResource(R.string.mine), R.string.m_mine) { onPlace(Place.MINE) }, Item(R.drawable.ic_barcode_scanner, stringResource(R.string.box_start), R.string.m_round, onRound), Item(R.drawable.ic_image, stringResource(R.string.bill), R.string.m_bill, onBill), Item(R.drawable.ic_pill, stringResource(R.string.throw_away), R.string.m_throw, onThrow))
    val help = Care.call("emergency").number; val ambulance = Care.call("ambulance").number; val poison = Care.call("poison").number
    Group(R.string.g_help, Item(R.drawable.ic_call, stringResource(R.string.call, help), R.string.m_help) { onCall(help) }, Item(R.drawable.ic_call, stringResource(R.string.call_ambulance, ambulance), null) { onCall(ambulance) }, Item(R.drawable.ic_call, stringResource(R.string.call_poison, spaced(poison)), R.string.m_poison) { onCall(poison) })
    Group(R.string.g_lists, Item(R.drawable.ic_paper, stringResource(R.string.shop), R.string.m_shop, onShop), Item(R.drawable.ic_notifications, stringResource(R.string.pass), R.string.m_pass, onPass))
    Draft(Ink.quiet)
} } }

@Composable
private fun Group(word: Int, vararg all: Item) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(stringResource(word), Modifier.semantics { heading() }, Ink.text, style = Type.lead)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink.soft)) { for ((n, i) in all.withIndex()) { if (n > 0) Line()
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = i.on).heightIn(min = 64.dp).padding(16.dp, 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Icon(painterResource(i.icon), null, tint = Ink.action)
            Column(Modifier.weight(1f)) { Text(i.word, color = Ink.text, style = Type.strong); if (i.below != null) Text(stringResource(i.below), color = Ink.quiet, style = Type.small) } } } } }
