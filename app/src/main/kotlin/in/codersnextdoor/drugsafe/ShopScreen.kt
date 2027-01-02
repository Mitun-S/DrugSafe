package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import drugsafe.brain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the shop sees: nothing yet, a line that counts, a refusal, or the result. */
class ShopState(val done: Int = 0, val all: Int = 0, val trouble: Int? = null, val found: List<Found>? = null)

private fun word(w: BadStock.Why) = when (w) { BadStock.Why.TOO_BIG -> R.string.shop_big; BadStock.Why.NOT_TEXT -> R.string.shop_kind; BadStock.Why.NO_BATCH_COLUMN -> R.string.shop_column; BadStock.Why.EMPTY -> R.string.shop_empty }

@Composable
fun ShopView(s: ShopState, month: String, onPick: () -> Unit, onShare: () -> Unit, onBack: () -> Unit) = Page(stringResource(R.string.shop), onBack, scroll = false) {
    val all = s.found; val listed = all.orEmpty().filter { it.answer == Answer.MATCH }; val again = all.orEmpty().filter { it.answer == Answer.NEAR }; val more = all.orEmpty().filter { it.answer != Answer.MATCH && it.answer != Answer.NEAR && (it.over || it.ban != null) }; val unread = all.orEmpty().count { it.unread }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (all == null) item { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.shop_what), color = Ink.text, style = Type.body)
            s.trouble?.let { Text(stringResource(it), color = Ink.text, style = Type.lead) }
            if (s.all > 0) Text(stringResource(R.string.shop_line, s.done, s.all), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.lead) else Say(stringResource(R.string.shop_pick), Ink.action, Ink.onAction, onClick = onPick)
        } } else {
            item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.mine_checked, month(month)), color = Ink.quiet, style = Type.small)
                for ((n, w) in listOf(listed.size to R.string.match, again.size to R.string.near, all.count { it.answer == Answer.NOT_LISTED } to R.string.not_listed, unread to R.string.shop_no_batch, all.count { it.over } to R.string.expired_short, all.count { it.ban != null } to R.string.ban_short)) if (n > 0 || w != R.string.shop_no_batch) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("$n", Modifier.widthIn(min = 64.dp), Ink.text, style = Type.lead); Text(stringResource(w), Modifier.weight(1f), Ink.text, style = Type.lead) }
                Text(stringResource(R.string.not_listed_limit), color = Ink.quiet, style = Type.small)
                if (listed.isNotEmpty()) Say(stringResource(R.string.shop_return), Ink.text, Ink.paper, onClick = onShare)
            } }
            items(listed + again + more) { f -> val (back, ink) = if (f.answer == Answer.NOT_LISTED || f.unread) ground(if (f.over) Answer.MATCH else Answer.NEAR) else ground(f.answer)
                Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(18.dp)).padding(18.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(if (f.answer == Answer.MATCH) R.string.match else if (f.answer == Answer.NEAR) R.string.near else if (f.over) R.string.expired_short else R.string.ban_short), color = ink, style = Type.lead)
                    Text(f.item.name, color = ink, style = Type.strong); Text("${stringResource(R.string.pack)}: ${f.item.batch.ifEmpty { stringResource(R.string.not_read) }}" + if (f.item.exp.isEmpty()) "" else ", ${month(f.item.exp)}", color = ink, style = Type.body)
                    if (f.ban != null) Text(stringResource(R.string.w_banned, f.ban!!.order), color = ink, style = Type.body)
                    f.row?.takeIf { f.answer != Answer.NOT_LISTED && !f.unread }?.let { r -> Text("${stringResource(R.string.list)}: ${r.batch}" + if (r.exp.isEmpty()) "" else ", ${month(r.exp)}", color = ink, style = Type.body) }
                    Text(stringResource(if (f.answer == Answer.MATCH || f.over) R.string.shop_aside else if (f.answer == Answer.NEAR) R.string.w_unsure else R.string.ask_first), color = ink, style = Type.strong)
                } }
            item { Say(stringResource(R.string.shop_pick), Ink.soft, Ink.text, onClick = onPick) }
        }
    }
}

/** Reads the file that the person picked. Android gives access to this one file only. */
@Composable
fun ShopScreen(lists: Official?, onBack: () -> Unit) {
    val context = LocalContext.current; val work = rememberCoroutineScope(); var state by remember { mutableStateOf(ShopState()) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null && lists != null) work.launch {
        state = ShopState(0, 1)
        state = try { withContext(Dispatchers.Default) { val items = Stock.read(bytes(context, uri)); ShopState(found = Stock.check(items, lists.rows, java.time.LocalDate.now().toString()) { n -> ContextCompat.getMainExecutor(context).execute { if (state.all > 0) state = ShopState(n, items.size) } }) } }
            catch (e: BadStock) { ShopState(trouble = word(e.why)) } catch (e: Exception) { ShopState(trouble = R.string.shop_kind) }
    } }
    ShopView(state, lists?.month ?: "", { pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }, {
        val note = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Stock.note(state.found.orEmpty()))
        try { context.startActivity(Intent.createChooser(note, null)) } catch (e: Exception) { }
    }, onBack)
}

internal fun bytes(c: Context, uri: Uri): ByteArray = c.contentResolver.openInputStream(uri)!!.use { s -> val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65_536)
    while (true) { val n = s.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > 6_000_000) throw BadStock(BadStock.Why.TOO_BIG) }; o.toByteArray() }
