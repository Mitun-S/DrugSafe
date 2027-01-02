package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
fun title(k: Kept, row: Listed? = null): String = k.name.ifEmpty { row?.let(::short) ?: inside(k).ifEmpty { stringResource(R.string.no_name) } }

/** The ingredients with their strength, as they were read. */
@Composable
fun inside(k: Kept, most: Int = 3): String = (if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) " " else "\u00A0").let { gap -> k.contents.parts.filter { it.name in k.contents.names }.ifEmpty { k.contents.parts }.take(most).map { (substance(it.name) + gap + it.amount.replace(' ', '\u00A0')).trim('\u00A0', ' ') }.joinToString(", ") } // with large letters name and strength may stand on two lines

/** The warning in words. */
@Composable
fun text(all: List<Warning>): String { val w = all[0]; val others = all.mapNotNull { x -> x.other?.let { title(it, x.otherRow) } }.distinct().joinToString("; "); return when (w.danger) {
    Danger.FAILED -> stringResource(R.string.w_failed, month(w.row?.months?.last() ?: "")); Danger.UNSURE -> stringResource(R.string.w_unsure); Danger.EXPIRED -> stringResource(R.string.expired); Danger.SOON -> stringResource(R.string.soon)
    Danger.BANNED -> stringResource(R.string.w_banned, w.what.substringBefore(", ")); Danger.CHILD -> stringResource(if (w.strict) R.string.w_child else R.string.w_child_ask, w.age)
    Danger.PAIR -> stringResource(R.string.w_pair, others); Danger.TWICE -> stringResource(R.string.w_twice, substance(w.what), others) } }

/** The whole box: what to do with each pack, the most urgent first. [all] is null while the list is being read. */
@Composable
fun BoxView(all: List<Checked>?, listMonth: String, trouble: Int?, child: Boolean?, onChild: (Boolean) -> Unit, onEdit: (Kept) -> Unit, onTook: (Listed) -> Unit, onRound: () -> Unit, onBill: () -> Unit, onShop: (Kept, Listed) -> Unit, onCard: () -> Unit, onThrow: () -> Unit, onList: () -> Unit, remind: Boolean, onRemind: (Boolean) -> Unit, onPaper: () -> Unit = {}, onPlace: (Place) -> Unit) =
    Page(stringResource(R.string.mine), null, { Places(Place.MINE, onPlace) }) { Fixed(lists()) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (trouble != null) Text(stringResource(trouble), color = Ink.text, style = Type.strong)
        if (all != null && all.isEmpty()) {
            Text(stringResource(R.string.box_empty), color = Ink.text, style = Type.body)
            Say(stringResource(R.string.box_start), Ink.action, Ink.onAction, onClick = onRound)
            Say(stringResource(R.string.bill), Ink.soft, Ink.text, onClick = onBill)
        } else if (all != null) {
        Text(stringResource(R.string.mine_checked, month(listMonth)), color = Ink.quiet, style = Type.small)
        val old = Shelf.months(listMonth, java.time.LocalDate.now().toString()); if (old >= 4) { Text(stringResource(R.string.list_old, old), color = Ink.text, style = Type.strong); Say(stringResource(R.string.pass_take), Ink.soft, Ink.text, onClick = onList) }
        val new = all.count { c -> c.warnings.any { w -> w.danger == Danger.FAILED && w.row!!.months.all { it == listMonth } } }; if (new > 0) Text(pluralStringResource(R.plurals.on_new, new, new, month(listMonth)), color = Ink.text, style = Type.lead)
        if (child == null && all.any { c -> c.warnings.any { it.danger == Danger.CHILD } }) Column(Modifier.fillMaxWidth().background(Ink.soft, RoundedCornerShape(16.dp)).padding(18.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.child_ask), color = Ink.text, style = Type.lead)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Say(stringResource(R.string.yes), Ink.action, Ink.onAction, Modifier.weight(1f)) { onChild(true) }; Say(stringResource(R.string.no), Ink.paper, Ink.text, Modifier.weight(1f)) { onChild(false) } }
        }
        for (todo in Todo.entries) { val some = all.filter { it.todo == todo }; if (some.isEmpty()) continue
            Column(Modifier.padding(top = 6.dp)) {
                Text(stringResource(when (todo) { Todo.NO -> R.string.do_not; Todo.ASK -> R.string.ask_first; Todo.NOTHING -> R.string.nothing_found }) + "  ${some.size}", Modifier.semantics { heading() }, Ink.text, style = Type.lead)
                if (todo != Todo.NO) Text(stringResource(if (todo == Todo.ASK) R.string.ask_do else R.string.nothing_limit), color = Ink.text, style = Type.small)
            }
            for (c in some) key(c.kept.batch, c.kept.added, c.kept.name) { One(c, { onEdit(c.kept) }, onTook, onShop, onThrow) }
        }
        Say(stringResource(R.string.box_more), Ink.action, Ink.onAction, onClick = onRound)
        Say(stringResource(R.string.bill), Ink.soft, Ink.text, onClick = onBill)
        Say(stringResource(R.string.paper), Ink.soft, Ink.text, onClick = onPaper)
        if (all.any { it.todo != Todo.NOTHING }) Say(stringResource(R.string.card), Ink.soft, Ink.text, onClick = onCard)
        if (child != null) Press(R.string.child_yes.takeIf { child } ?: R.string.child_no, Ink.action) { onChild(!child) }
        Press(if (remind) R.string.remind_on else R.string.remind_off, Ink.action) { onRemind(!remind) }
        Draft(Ink.quiet)
        }
    } } }

@Composable
fun Press(word: Int, ink: Color, onClick: () -> Unit) = Text(stringResource(word), Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).widthIn(min = 64.dp).padding(end = 16.dp).wrapContentHeight(), ink, style = Type.strong)

@Composable
private fun One(c: Checked, onEdit: () -> Unit, onTook: (Listed) -> Unit, onShop: (Kept, Listed) -> Unit, onThrow: () -> Unit) {
    val k = c.kept; val (back, ink) = when (c.todo) { Todo.NO -> Ink.listed to Ink.onListed; Todo.ASK -> Ink.again to Ink.onAgain; Todo.NOTHING -> Ink.soft to Ink.text }
    val row = c.warnings.firstOrNull { it.danger == Danger.FAILED }?.row; val name = title(k, row); val parts = inside(k, 20).takeIf { it.isNotEmpty() && it != name }
    // A pack that nobody should take shows only why. The same warning about several other packs is one line.
    val shown = c.warnings.filter { c.todo != Todo.NO || it.todo == Todo.NO || it.danger == Danger.BANNED }.groupBy { "${it.danger} ${it.what}" }.values.toList(); val say = shown.map { text(it) }
    val facts = stringResource(R.string.batch) + " " + k.batch + if (k.exp.isEmpty()) "" else ", " + stringResource(R.string.expiry).lowercase() + " " + month(k.exp)
    val group = stringResource(when (c.todo) { Todo.NO -> R.string.do_not; Todo.ASK -> R.string.ask_first; Todo.NOTHING -> R.string.nothing_found }); val unread = if (k.contents.whole && k.contents.parts.isNotEmpty()) null else stringResource(if (k.contents.parts.isEmpty()) R.string.parts_not_read else R.string.parts_maybe_more)
    Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(18.dp)).padding(18.dp, 14.dp, 14.dp, 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column { Text(name, color = ink, style = Type.lead); if (parts != null) Text(parts, color = ink, style = Type.body); Text(facts, color = ink, style = Type.small) }
        for ((i, w) in shown.map { it[0] }.withIndex()) Column { Text(say[i], color = ink, style = Type.strong); if (w.danger != Danger.SOON) Text(w.source.name, color = ink, style = Type.small) }
        if (unread != null) Text(unread, color = ink, style = Type.small)
        if (row != null) Say(stringResource(R.string.took_it), ink, back) { onTook(row) }
        if (row != null) Press(R.string.shop_card, ink) { onShop(k, row) } else if (c.warnings.any { it.danger == Danger.EXPIRED }) Press(R.string.throw_away, ink, onThrow)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Press(R.string.edit, ink, onEdit); Listen("$group. $name. ${parts?.plus(". ") ?: ""}$facts. ${(say + listOfNotNull(unread)).joinToString(". ")}", ink, back) }
    }
}

@Composable
fun Write(word: Int, value: String, below: String? = null, last: Boolean = false, caps: KeyboardCapitalization = KeyboardCapitalization.Sentences, on: (String) -> Unit) = OutlinedTextField(value, on, Modifier.fillMaxWidth(), label = { Fixed(1.3f) { Text(stringResource(word), style = Type.small) } }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
    supportingText = below?.let { { Text(it, color = Ink.text, style = Type.small) } }, keyboardOptions = KeyboardOptions(caps, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Done else ImeAction.Next))

/** A person corrects what was read. A warning that the camera gave stays, whatever is written here. */
@Composable
fun EditView(k: Kept, onSave: (Kept) -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    val was = remember(k) { k.contents.parts.joinToString(", ") { "${it.name.replaceFirstChar(Char::uppercase)} ${it.amount}".trim() } }
    var name by rememberSaveable { mutableStateOf(k.name) }; var batch by rememberSaveable { mutableStateOf(k.batch) }; var date by rememberSaveable { mutableStateOf(if (k.exp.length == 7) k.exp.drop(5) + "/" + k.exp.take(4) else "") }; var parts by rememberSaveable { mutableStateOf(was) }; var sure by remember { mutableStateOf(false) }
    val exp = Stock.day(date.trim()); val inside = if (parts.trim() == was) k.contents else Composition.read("contains $parts", typed = true); val fine = Codes.fold(batch).isNotEmpty() && (date.isBlank() || exp.isNotEmpty())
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
    val own = title(k); var name by rememberSaveable { mutableStateOf("") }; val save = { onSave(Kept(name.trim().ifEmpty { k.name }.take(60), k.batch, k.exp, k.text, k.added, k.contents, k.said, k.row)) }
    Page(stringResource(R.string.keep), onBack) {
        Text(own, color = Ink.text, style = Type.lead)
        Fact(stringResource(R.string.batch), k.batch); Fact(stringResource(R.string.expiry), if (k.exp.isEmpty()) stringResource(R.string.not_read) else month(k.exp))
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Fixed(1.3f) { Text(stringResource(R.string.name_it), style = Type.small) } }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
        Text(stringResource(R.string.keep_where), color = Ink.quiet, style = Type.small)
        Say(stringResource(R.string.save), Ink.action, Ink.onAction) { save() }
    }
}
