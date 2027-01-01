package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import drugsafe.brain.*
import drugsafe.brain.Row as Listed

/** An ingredient in the language of the screen. The English name stands beside it, because that is what the pack says. */
@Composable
fun substance(name: String): String { val en = name.replaceFirstChar(Char::uppercase); val own = Substance.word(name, language()); return if (own == null) en else "$own ($en)" }

/** What people call the pack: the name they gave it, the name on the list, or what is in it. Nothing is guessed. */
@Composable
fun title(k: Kept, row: Listed? = null): String = k.name.ifEmpty { row?.let { it.brand.ifEmpty { null } } ?: k.contents.parts.filter { it.name in k.contents.names }.ifEmpty { k.contents.parts }.take(3).map { (substance(it.name) + " " + it.amount).trim() }.joinToString(", ").ifEmpty { row?.let(::short) ?: stringResource(R.string.no_name) } }

/** The warning in words. */
@Composable
fun text(w: Warning): String = when (w.danger) {
    Danger.FAILED -> stringResource(R.string.w_failed, month(w.row?.months?.last() ?: "")); Danger.UNSURE -> stringResource(R.string.w_unsure); Danger.EXPIRED -> stringResource(R.string.expired); Danger.SOON -> stringResource(R.string.soon)
    Danger.BANNED -> stringResource(R.string.w_banned, w.what.substringBefore(", ")); Danger.CHILD -> stringResource(if (w.strict) R.string.w_child else R.string.w_child_ask, w.age)
    Danger.PAIR -> stringResource(R.string.w_pair, title(w.other!!)); Danger.TWICE -> stringResource(R.string.w_twice, substance(w.what), title(w.other!!)) }

/** The whole box: what to do with each pack, the most urgent first. [all] is null while the list is being read. */
@Composable
fun BoxView(all: List<Checked>?, listMonth: String, trouble: Int?, child: Boolean?, onChild: (Boolean) -> Unit, onEdit: (Kept) -> Unit, onTook: (Listed) -> Unit, onRound: () -> Unit, onPlace: (Place) -> Unit) =
    Page(stringResource(R.string.mine), null, { Places(Place.MINE, onPlace) }) {
        if (trouble != null) Text(stringResource(trouble), color = Ink.text, style = Type.strong)
        if (all == null) return@Page
        if (all.isEmpty()) {
            Text(stringResource(R.string.box_empty), color = Ink.text, style = Type.body)
            Say(stringResource(R.string.box_start), Ink.action, Ink.onAction, onClick = onRound)
            return@Page
        }
        Text(stringResource(R.string.mine_checked, month(listMonth)), color = Ink.quiet, style = Type.small)
        if (child == null && all.any { c -> c.warnings.any { it.danger == Danger.CHILD } }) Column(Modifier.fillMaxWidth().background(Ink.soft, RoundedCornerShape(16.dp)).padding(18.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.child_ask), color = Ink.text, style = Type.lead)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Say(stringResource(R.string.yes), Ink.action, Ink.onAction, Modifier.weight(1f)) { onChild(true) }; Say(stringResource(R.string.no), Ink.paper, Ink.text, Modifier.weight(1f)) { onChild(false) } }
        }
        for (todo in Todo.entries) { val some = all.filter { it.todo == todo }; if (some.isEmpty()) continue
            Column(Modifier.padding(top = 6.dp)) {
                Text(stringResource(when (todo) { Todo.NO -> R.string.do_not; Todo.ASK -> R.string.ask_first; Todo.NOTHING -> R.string.nothing_found }) + "  ${some.size}", Modifier.semantics { heading() }, Ink.text, style = Type.lead)
                if (todo != Todo.NO) Text(stringResource(if (todo == Todo.ASK) R.string.ask_do else R.string.nothing_limit), color = Ink.text, style = Type.small)
            }
            for (c in some) key(c.kept.batch, c.kept.added, c.kept.name) { One(c, { onEdit(c.kept) }, onTook) }
        }
        Say(stringResource(R.string.box_more), Ink.action, Ink.onAction, onClick = onRound)
        if (child != null) TextButton({ onChild(!child) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(if (child) R.string.child_yes else R.string.child_no), color = Ink.action, style = Type.strong) }
        Draft(Ink.quiet)
    }

@Composable
private fun One(c: Checked, onEdit: () -> Unit, onTook: (Listed) -> Unit) {
    val k = c.kept; val (back, ink) = when (c.todo) { Todo.NO -> Ink.listed to Ink.onListed; Todo.ASK -> Ink.again to Ink.onAgain; Todo.NOTHING -> Ink.soft to Ink.text }
    val row = c.warnings.firstOrNull { it.danger == Danger.FAILED }?.row; val name = title(k, row); val say = c.warnings.map { text(it) }
    val facts = stringResource(R.string.batch) + " " + k.batch + if (k.exp.isEmpty()) "" else ", " + stringResource(R.string.expiry).lowercase() + " " + month(k.exp)
    val group = stringResource(when (c.todo) { Todo.NO -> R.string.do_not; Todo.ASK -> R.string.ask_first; Todo.NOTHING -> R.string.nothing_found }); val unread = stringResource(R.string.parts_not_read)
    Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(18.dp)).padding(18.dp, 14.dp, 14.dp, 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Column(Modifier.weight(1f)) { Text(name, color = ink, style = Type.lead); Text(facts, color = ink, style = Type.small) }
            Listen("$group. $name. $facts. ${say.joinToString(". ")}", ink, back) }
        for ((i, w) in c.warnings.withIndex()) Column { Text(say[i], color = ink, style = Type.strong); if (w.danger != Danger.SOON) Text(w.source.name, color = ink, style = Type.small) }
        if (k.contents.parts.isEmpty()) Text(unread, color = ink, style = Type.small)
        if (row != null) Say(stringResource(R.string.took_it), ink, back) { onTook(row) }
        TextButton(onEdit, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.edit), color = ink, style = Type.strong) }
    }
}

@Composable
private fun Write(word: Int, value: String, below: String? = null, last: Boolean = false, caps: KeyboardCapitalization = KeyboardCapitalization.Sentences, on: (String) -> Unit) = OutlinedTextField(value, on, Modifier.fillMaxWidth(), label = { Text(stringResource(word), style = Type.small) }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
    supportingText = below?.let { { Text(it, color = Ink.text, style = Type.small) } }, keyboardOptions = KeyboardOptions(caps, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Done else ImeAction.Next))

/** A person corrects what was read. A warning that the camera gave stays, whatever is written here. */
@Composable
fun EditView(k: Kept, onSave: (Kept) -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    val was = remember(k) { k.contents.parts.joinToString(", ") { "${it.name.replaceFirstChar(Char::uppercase)} ${it.amount}".trim() } }
    var name by rememberSaveable { mutableStateOf(k.name) }; var batch by rememberSaveable { mutableStateOf(k.batch) }; var date by rememberSaveable { mutableStateOf(if (k.exp.length == 7) k.exp.drop(5) + "/" + k.exp.take(4) else "") }; var parts by rememberSaveable { mutableStateOf(was) }; var sure by remember { mutableStateOf(false) }
    val exp = Stock.day(date.trim()); val inside = if (parts.trim() == was) k.contents else Composition.read("contains $parts"); val fine = Codes.fold(batch).isNotEmpty() && (date.isBlank() || exp.isNotEmpty())
    Page(stringResource(R.string.edit), onBack) {
        Write(R.string.name_it, name) { name = it.take(60) }
        Write(R.string.batch, batch, caps = KeyboardCapitalization.Characters) { batch = it.take(40) }
        Write(R.string.expiry, date, if (exp.isNotEmpty()) month(exp) else stringResource(R.string.type_like)) { date = it.take(20) }
        Write(R.string.parts, parts, if (parts.isNotBlank() && !inside.whole && parts.trim() != was) stringResource(R.string.parts_unknown) else null, last = true) { parts = it.take(200) }
        Text(stringResource(R.string.edit_stays), color = Ink.quiet, style = Type.small)
        Say(stringResource(R.string.save), Ink.action, Ink.onAction, on = fine) { onSave(k.edit(name.trim(), batch.trim(), exp, inside)) }
        Say(stringResource(if (sure) R.string.remove_sure else R.string.remove), Ink.soft, Ink.text) { if (sure) onRemove() else sure = true }
    }
}

/** The pack was read by the camera. Only the name is asked, because it is what people call it at home. */
@Composable
fun KeepView(k: Kept, onSave: (Kept) -> Unit, onBack: () -> Unit) {
    val own = title(k); var name by rememberSaveable { mutableStateOf("") }; val save = { onSave(Kept(name.trim().take(60), k.batch, k.exp, k.text, k.added, k.contents, k.said, k.row)) }
    Page(stringResource(R.string.keep), onBack) {
        Text(own, color = Ink.text, style = Type.lead)
        Fact(stringResource(R.string.batch), k.batch); Fact(stringResource(R.string.expiry), if (k.exp.isEmpty()) stringResource(R.string.not_read) else month(k.exp))
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name_it), style = Type.small) }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
        Text(stringResource(R.string.keep_where), color = Ink.quiet, style = Type.small)
        Say(stringResource(R.string.save), Ink.action, Ink.onAction) { save() }
    }
}
