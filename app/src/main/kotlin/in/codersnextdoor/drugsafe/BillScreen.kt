package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import drugsafe.brain.*
import java.io.File

/** One line of the bill on the screen. [sure] lines are chosen already, all others wait for a person. */
class BillLine(val kept: Kept, val sure: Boolean, val take: Boolean)
/** Nothing yet, reading, a reason why not, or the lines. */
class BillState(val reading: Boolean = false, val trouble: Int? = null, val lines: List<BillLine>? = null)

/** One photo of the pharmacy bill instead of many packs. Nothing goes into the box before a person has seen the lines. */
@Composable
fun BillView(s: BillState, onShoot: () -> Unit, onPick: () -> Unit, onTurn: (Int) -> Unit, onEdit: (Int) -> Unit, onAdd: () -> Unit, onBack: () -> Unit) = Page(stringResource(R.string.bill), onBack) { Fixed(lists()) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val all = s.lines
    if (s.reading) Text(stringResource(R.string.reading), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.lead)
    else if (all == null) {
        Text(stringResource(s.trouble ?: R.string.bill_what), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Ink.text, style = Type.body)
        Say(stringResource(R.string.take_photo), Ink.action, Ink.onAction, onClick = onShoot); Say(stringResource(R.string.choose_photo), Ink.soft, Ink.text, onClick = onPick)
        Text(stringResource(R.string.bill_made), color = Ink.quiet, style = Type.small)
    } else {
        Text(stringResource(R.string.bill_compare_all), color = Ink.text, style = Type.body)
        for ((i, l) in all.withIndex()) { val (back, ink) = if (l.sure || l.take) Ink.soft to Ink.text else Ink.again to Ink.onAgain; val k = l.kept
            Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(18.dp)).padding(18.dp, 10.dp, 10.dp, 6.dp)) {
                Row(Modifier.fillMaxWidth().toggleable(l.take, role = Role.Checkbox) { onTurn(i) }.heightIn(min = 56.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(k.name.ifEmpty { stringResource(R.string.no_name) }, color = ink, style = Type.lead)
                        Text(stringResource(R.string.batch) + " " + k.batch.ifEmpty { stringResource(R.string.not_read) } + ", " + stringResource(R.string.expiry).lowercase() + " " + if (k.exp.isEmpty()) stringResource(R.string.not_read) else month(k.exp), color = ink, style = Type.small) }
                    Checkbox(l.take, null, Modifier.padding(10.dp), colors = CheckboxDefaults.colors(ink, ink, back)) }
                if (!l.sure && !l.take) Text(stringResource(R.string.bill_compare), color = ink, style = Type.strong)
                Press(R.string.edit, ink) { onEdit(i) } } }
        val n = all.count { it.take }; Say(pluralStringResource(R.plurals.bill_add, n, n), Ink.action, Ink.onAction, on = n > 0, onClick = onAdd)
        Say(stringResource(R.string.pass_again), Ink.soft, Ink.text, onClick = onShoot); Text(stringResource(R.string.bill_made), color = Ink.quiet, style = Type.small)
    }
} } }

/** Where the phone's own camera app puts the one photo. It lies in the cache of this app and goes away as soon as it was read. */
fun billFile(c: Context): File = File(File(c.cacheDir, "bill").apply { mkdirs() }, "bill.jpg")
fun shared(c: Context, f: File): Uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)

/** Facts for the shop, or the whole box for the pharmacist. The person shows the page or sends it. */
@Composable
fun NoteView(title: Int, lines: List<Pair<String, List<String>>>, from: List<String> = emptyList(), onShare: () -> Unit, onBack: () -> Unit) = Page(stringResource(title), onBack) {
    for ((name, all) in lines) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (all.size == 1) { Text(name, color = Ink.quiet, style = Type.small); Text(all[0], color = Ink.text, style = Type.lead) } else { Text(name, color = Ink.text, style = Type.lead); for (l in all) Text(l, color = Ink.text, style = Type.body) }
        Spacer(Modifier.height(6.dp)); Line() }
    for (s in from) Text(s, color = Ink.quiet, style = Type.small)
    Say(stringResource(R.string.share), Ink.action, Ink.onAction, onClick = onShare)
}

/** From the guide of the drug regulator, WI/01/DCC-P-25, page 9. */
@Composable
fun ThrowView(onBack: () -> Unit) = Page(stringResource(R.string.throw_away), onBack) { Fixed(lists()) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    for (w in listOf(R.string.throw_1, R.string.throw_2, R.string.throw_3, R.string.throw_4)) Text(stringResource(w), color = Ink.text, style = Type.lead)
    Text(stringResource(R.string.from_pages, stringResource(R.string.throw_from)), color = Ink.quiet, style = Type.small); Draft(Ink.quiet)
} } }
