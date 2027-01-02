package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import drugsafe.brain.Official
import drugsafe.brain.Search
import drugsafe.brain.Row as Listed

fun short(r: Listed) = r.brand.ifEmpty { r.product.substringBefore('(').trim().ifEmpty { r.product } }

/** The official lists: the newest month, and a search. A line that is found is shown as a line of the list, never as an answer about a pack. */
@Composable
fun RecallsView(lists: Official?, search: Search?, typed: String, onType: (String) -> Unit, onRow: (Listed) -> Unit, onShop: () -> Unit = {}, onPass: () -> Unit = {}, onPlace: (Place) -> Unit) =
    Page(stringResource(R.string.recalls), null, { Places(Place.RECALLS, onPlace) }, scroll = false) {
        OutlinedTextField(typed, { onType(it.take(60)) }, Modifier.fillMaxWidth(), label = { Fixed(1.3f) { Text(stringResource(R.string.search), style = Type.small) } }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search))
        if (lists == null || search == null) return@Page
        val rows = remember(lists, typed) { if (typed.isBlank()) search.month(lists.month) else search.find(typed) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (typed.isBlank()) item { Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Say(stringResource(R.string.shop), Ink.soft, Ink.action, onClick = onShop); Say(stringResource(R.string.pass), Ink.soft, Ink.action, onClick = onPass) } }
            item { Text(when { typed.isBlank() -> pluralStringResource(R.plurals.failed, rows.size, rows.size, month(lists.month)); rows.isEmpty() -> stringResource(R.string.nothing, month(lists.month)); else -> stringResource(R.string.compare_all) }, Modifier.padding(bottom = 6.dp), Ink.text, style = Type.strong)
                if (typed.isBlank() && lists.missing.isNotEmpty()) Text(pluralStringResource(R.plurals.missing, lists.missing.size, lists.missing.size), Modifier.padding(bottom = 6.dp), Ink.quiet, style = Type.small) }
            items(rows, { it.id }) { r -> Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onRow(r) }.padding(vertical = 10.dp)) {
                Text(r.batch, color = Ink.text, style = Type.lead); Text(short(r), color = Ink.text, style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(r.maker, color = Ink.quiet, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis); Spacer(Modifier.height(10.dp)); Line()
            } }
        }
    }

/** One line of the official list, whole. */
@Composable
fun RowView(r: Listed, onTook: () -> Unit, onBack: () -> Unit) = Page(short(r), onBack) {
    Column { Text(stringResource(R.string.batch), color = Ink.quiet, style = Type.small); Text(r.batch, color = Ink.text, style = Type.code) }
    if (short(r) != r.product) Text(r.product, color = Ink.text, style = Type.body)
    if (r.exp.isNotEmpty()) Fact(stringResource(R.string.expiry), month(r.exp))
    Fact(stringResource(R.string.maker), r.maker); Fact(stringResource(R.string.failed_for), r.reason, 12)
    if (r.lab.isNotEmpty()) Fact(stringResource(R.string.lab), r.lab)
    Fact(stringResource(R.string.named_in), r.months.map { month(it) }.joinToString(", ") + if (r.state.isEmpty()) "" else "\n${r.state}", 6)
    Text(stringResource(R.string.compare_all), color = Ink.text, style = Type.strong)
    Say(stringResource(R.string.took_it), Ink.text, Ink.paper, onClick = onTook)
}
