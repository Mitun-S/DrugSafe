package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import drugsafe.brain.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** "2027-04" as people say it: April 2027. */
fun month(ym: String): String = try { YearMonth.parse(ym).let { "${it.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())} ${it.year}" } } catch (e: Exception) { ym }

fun expired(exp: String, today: YearMonth = YearMonth.now()) = exp.isNotEmpty() && exp < today.toString()

/** One word, one thing to do. The colour fills the top, so the answer is clear from across a counter. */
@Composable
fun AnswerHead(v: Answer, ask: Ask?, listMonth: String, modifier: Modifier = Modifier) {
    val (ground, ink) = when (v) { Answer.MATCH -> Ink.listed to Ink.onListed; Answer.NEAR -> Ink.again to Ink.onAgain; else -> Ink.soft to Ink.text }
    Column(modifier.fillMaxWidth().background(ground).padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text(stringResource(when (v) { Answer.MATCH -> R.string.match; Answer.NEAR -> R.string.near; else -> R.string.not_listed }), Modifier.semantics { heading() }, ink, style = Type.word)
        Text(when (v) {
            Answer.MATCH -> stringResource(R.string.match_do)
            Answer.NEAR -> stringResource(when (ask) { Ask.EXPIRY -> R.string.near_expiry; Ask.NAME -> R.string.near_name; Ask.MAKER -> R.string.near_maker; else -> R.string.near_do })
            else -> stringResource(R.string.not_listed_do, month(listMonth))
        }, color = ink, style = Type.lead)
    }
}

/** The pack's letters above the list's letters. A letter that differs stands on dark ground, so the eye goes there first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Letters(pack: String, list: String?) {
    val cells = if (list == null) pack.map { it to null } else Compare.lines(pack, list)
    @Composable fun row(name: String, code: String, pick: (Pair<Char?, Char?>) -> Char?) = Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name: ${code.toList().joinToString(" ")}" }, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.widthIn(min = 56.dp).padding(end = 12.dp), Ink.quiet, style = Type.small)
        FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (p in cells) { val off = list != null && Compare.differs(p)
                Text((pick(p) ?: ' ').toString(), Modifier.padding(end = 2.dp).background(if (off) Ink.text else Color.Transparent, RoundedCornerShape(3.dp)).widthIn(min = 17.dp).padding(horizontal = 1.dp),
                    if (off) Ink.paper else Ink.text, style = Type.code, textAlign = TextAlign.Center) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        row(stringResource(R.string.pack), pack) { it.first }
        if (list != null) row(stringResource(R.string.list), list) { it.second }
    }
}

@Composable
fun Fact(name: String, value: String, lines: Int = 3) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(name, Modifier.weight(.52f), Ink.quiet, style = Type.small)
    Text(value, Modifier.weight(1f), Ink.text, style = Type.strong, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** What stands behind the answer: both prints, the medicine, the reason, the list. */
@Composable
fun AnswerFacts(d: Step.Done) {
    val r = d.verdict.best?.row; val pack = d.pack
    Column(Modifier.fillMaxWidth().padding(24.dp, 18.dp, 24.dp, 0.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (expired(pack.exp)) Text(stringResource(R.string.expired), color = Ink.text, style = Type.lead)
        Letters(pack.batches.firstOrNull() ?: "", r?.batch)
        val none = stringResource(R.string.not_read)
        if (r == null) { if (pack.exp.isNotEmpty()) Fact(stringResource(R.string.expiry), month(pack.exp)) }
        else if (r.exp.isNotEmpty()) Fact(stringResource(R.string.expiry), if (pack.exp == r.exp) month(r.exp) else "${stringResource(R.string.pack)}: ${if (pack.exp.isEmpty()) none else month(pack.exp)}\n${stringResource(R.string.list)}: ${month(r.exp)}")
        if (r != null) {
            val short = r.brand.ifEmpty { r.product.substringBefore('(').trim().ifEmpty { r.product } }
            Column { Text(short, color = Ink.text, style = Type.lead); if (short != r.product) Text(r.product, color = Ink.quiet, style = Type.small, maxLines = 4, overflow = TextOverflow.Ellipsis) }
            Fact(stringResource(R.string.failed_for), r.reason)
            Fact(stringResource(R.string.named_in), month(r.months.last()) + if (r.state.isEmpty()) "" else ", ${r.state}")
        } else Text(stringResource(R.string.not_listed_limit), color = Ink.quiet, style = Type.small)
    }
}
