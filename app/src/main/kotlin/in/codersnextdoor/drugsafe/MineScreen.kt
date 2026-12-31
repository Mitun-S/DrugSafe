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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import drugsafe.brain.*
import drugsafe.brain.Row as Listed

/** A kept medicine and what the lists in this phone say about it today. */
class Checked(val kept: Kept, val verdict: Verdict)

/** Listed first, then unclear, over, soon over, and the rest by name. */
fun order(all: List<Checked>, today: String) = all.sortedWith(compareBy({ when { it.verdict.answer == Answer.MATCH -> 0; it.verdict.answer == Answer.NEAR -> 1; Shelf.over(it.kept.exp, today) -> 2; Shelf.soon(it.kept.exp, today) -> 3; else -> 4 } }, { it.kept.name.lowercase() }))

/** [all] is null while the list is being read. */
@Composable
fun MineView(all: List<Checked>?, twice: List<Pair<String, List<Kept>>>, listMonth: String, today: String, trouble: Int?, onRemove: (Kept) -> Unit, onTook: (Listed) -> Unit, onPlace: (Place) -> Unit) =
    Page(stringResource(R.string.mine), null, { Places(Place.MINE, onPlace) }) {
        if (trouble != null) Text(stringResource(trouble), color = Ink.text, style = Type.strong)
        if (all == null) return@Page
        if (all.isEmpty()) {
            Text(stringResource(R.string.mine_empty), color = Ink.text, style = Type.body)
            Say(stringResource(R.string.mine_scan), Ink.action, Ink.onAction) { onPlace(Place.SCAN) }
            return@Page
        }
        Text(stringResource(R.string.mine_checked, month(listMonth)), color = Ink.quiet, style = Type.small)
        val (loud, rest) = order(all, today).partition { it.verdict.answer != Answer.NOT_LISTED }
        for (c in loud) key(c.kept.name, c.kept.batch, c.kept.added) { One(c, today, { onRemove(c.kept) }, onTook) }
        for ((what, packs) in twice) Column(Modifier.fillMaxWidth().background(Ink.soft, RoundedCornerShape(16.dp)).padding(18.dp, 14.dp)) {
            Text(stringResource(R.string.twice, what.replaceFirstChar(Char::uppercase)), color = Ink.text, style = Type.strong)
            Text(packs.joinToString(", ") { it.name }, color = Ink.text, style = Type.body); Text(stringResource(R.string.twice_do), color = Ink.text, style = Type.body)
        }
        for (c in rest) key(c.kept.name, c.kept.batch, c.kept.added) { One(c, today, { onRemove(c.kept) }, onTook) }
    }

@Composable
private fun One(c: Checked, today: String, onRemove: () -> Unit, onTook: (Listed) -> Unit) {
    val k = c.kept; val a = c.verdict.answer; var sure by remember { mutableStateOf(false) }
    val (back, ink) = when (a) { Answer.MATCH -> Ink.listed to Ink.onListed; Answer.NEAR -> Ink.again to Ink.onAgain; else -> Color.Transparent to Ink.text }
    val loud = a == Answer.MATCH || a == Answer.NEAR
    Column(Modifier.fillMaxWidth().background(back, RoundedCornerShape(16.dp)).padding(if (loud) 18.dp else 0.dp, if (loud) 14.dp else 0.dp).semantics(mergeDescendants = false) {}) {
        if (a == Answer.MATCH) Text(stringResource(R.string.match), color = ink, style = Type.title) else if (a == Answer.NEAR) Text(stringResource(R.string.near), color = ink, style = Type.title)
        Text(k.name, color = ink, style = Type.lead)
        Text(stringResource(R.string.batch) + " " + k.batch + if (k.exp.isEmpty()) "" else ", " + stringResource(R.string.expiry).lowercase() + " " + month(k.exp), color = ink, style = Type.body)
        val say = when { a == Answer.MATCH -> R.string.match_do; a == Answer.NEAR -> R.string.near_kept; Shelf.over(k.exp, today) -> R.string.expired; Shelf.soon(k.exp, today) -> R.string.soon; else -> R.string.not_listed }
        Text(stringResource(say), color = ink, style = if (say == R.string.not_listed) Type.body else Type.strong)
        val row = c.verdict.best?.row
        if (a == Answer.MATCH && row != null) { Spacer(Modifier.height(8.dp)); Say(stringResource(R.string.took_it), Ink.onListed, Ink.listed) { onTook(row) } }
        TextButton({ if (sure) onRemove() else sure = true }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(0.dp)) { Text(stringResource(if (sure) R.string.remove_sure else R.string.remove), color = if (loud) ink else Ink.action, style = Type.strong) }
        if (!loud) Line()
    }
}

/** The pack was read by the camera. Only the name is asked, because it is what people call it at home. */
@Composable
fun KeepView(k: Kept, onSave: (Kept) -> Unit, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(k.name) }; val save = { if (name.isNotBlank()) onSave(Kept(name.trim().take(60), k.batch, k.exp, k.text, k.added)) }
    Page(stringResource(R.string.keep), onBack) {
        Fact(stringResource(R.string.batch), k.batch); Fact(stringResource(R.string.expiry), if (k.exp.isEmpty()) stringResource(R.string.not_read) else month(k.exp))
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name_it), style = Type.small) }, textStyle = Type.lead.copy(color = Ink.text), singleLine = true, shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
        Text(stringResource(R.string.keep_where), color = Ink.quiet, style = Type.small)
        Say(stringResource(R.string.save), Ink.action, Ink.onAction, on = name.isNotBlank(), onClick = { save() })
    }
}
