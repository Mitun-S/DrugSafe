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
import androidx.compose.ui.unit.sp
import drugsafe.brain.*
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** "2027-04" as people say it: April 2027. */
fun month(ym: String, l: Locale = Locale.getDefault()): String = try { YearMonth.parse(ym).let { "${it.month.getDisplayName(TextStyle.FULL_STANDALONE, l)} ${it.year}" } } catch (e: Exception) { ym }

fun expired(exp: String, today: YearMonth = YearMonth.now()) = exp.isNotEmpty() && exp < today.toString()

/** The colour of an answer and the ink on it. */
@Composable
fun ground(v: Answer): Pair<Color, Color> = when (v) { Answer.MATCH -> Ink.listed to Ink.onListed; Answer.NEAR -> Ink.again to Ink.onAgain; else -> Ink.soft to Ink.text }

/** One word, one thing to do, and both codes under each other. The colour fills the screen, so the answer is clear from across a counter. */
@Composable
fun AnswerHead(d: Step.Done, listMonth: String, modifier: Modifier = Modifier, small: Boolean = false, told: String? = null) {
    val v = d.verdict.answer; val (back, ink) = ground(v)
    Column(modifier.fillMaxWidth().background(back).padding(horizontal = 24.dp)) {
        val word = stringResource(when (v) { Answer.MATCH -> R.string.match; Answer.NEAR -> R.string.near; else -> R.string.not_listed })
        val latin = word.all { it.code < 0x250 } // Tamil and Hindi words are longer and taller
        Fixed(1.15f) { Text(if (small || !latin) word else word.replaceFirst(' ', '\n'), Modifier.semantics { heading(); contentDescription = word }, ink, style = if (!latin) Type.title.copy(lineHeight = 52.sp, letterSpacing = 0.sp) else if (small) Type.title else Type.word) }
        Spacer(Modifier.height(if (small) 2.dp else 10.dp))
        val told = told ?: when (v) {
            Answer.MATCH -> stringResource(R.string.match_do)
            Answer.NEAR -> stringResource(R.string.near_tell) // what is missing stands on the button
            else -> stringResource(R.string.not_listed_do, month(listMonth))
        }
        val code = d.pack.batches.firstOrNull() ?: ""
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(told, Modifier.weight(1f), ink, style = Type.lead)
            Listen("$word. $told. ${stringResource(R.string.batch)}: ${code.toList().joinToString(" ")}", ink, back)
        }
        Spacer(Modifier.height(if (small) 12.dp else 22.dp))
        Letters(d.pack.batches.firstOrNull() ?: "", d.verdict.best?.row?.batch, ink, back)
        Spacer(Modifier.height(if (small) 14.dp else 24.dp))
    }
}

/** The pack's letters above the list's letters. A letter that differs changes places with its ground, so the eye goes there first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Letters(pack: String, list: String?, ink: Color, back: Color) {
    val cells = if (list == null) pack.map { it to null } else Compare.lines(pack, list)
    val style = if (cells.size > 9) Type.code.copy(fontSize = 28.sp, lineHeight = 34.sp) else Type.code
    @Composable fun row(name: String, code: String, pick: (Pair<Char?, Char?>) -> Char?) = Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name: ${code.toList().joinToString(" ")}" }) {
        Text(name, color = ink, style = Type.small)
        FlowRow { for (p in cells) { val off = list != null && Compare.differs(p)
            Text((pick(p) ?: ' ').toString(), Modifier.padding(end = 2.dp).background(if (off) ink else Color.Transparent, RoundedCornerShape(5.dp)).widthIn(min = if (cells.size > 9) 18.dp else 24.dp).padding(horizontal = 2.dp),
                if (off) back else ink, style = style, textAlign = TextAlign.Center) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        row(stringResource(R.string.pack), pack) { it.first }
        if (list != null) row(stringResource(R.string.list), list) { it.second }
    }
}

@Composable
fun Fact(name: String, value: String, lines: Int = 3) = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f) Column(Modifier.fillMaxWidth()) { // large letters need the whole width
    Text(name, color = Ink.quiet, style = Type.small); Text(value, color = Ink.text, style = Type.strong, maxLines = lines + 2, overflow = TextOverflow.Ellipsis)
} else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(name, Modifier.weight(.52f), Ink.quiet, style = Type.small)
    Text(value, Modifier.weight(1f), Ink.text, style = Type.strong, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** What stands behind the answer: both prints, the medicine, the reason, the list. */
@Composable
fun AnswerFacts(d: Step.Done) {
    val r = d.verdict.best?.row; val pack = d.pack
    Column(Modifier.fillMaxWidth().padding(24.dp, 22.dp, 24.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (expired(pack.exp)) Text(stringResource(R.string.expired), color = Ink.text, style = Type.lead)
        val none = stringResource(R.string.not_read)
        if (r != null) {
            val short = r.brand.ifEmpty { r.product.substringBefore('(').trim().ifEmpty { r.product } }
            Column { Text(short, color = Ink.text, style = Type.lead); if (short != r.product) Text(r.product, color = Ink.quiet, style = Type.small, maxLines = 4, overflow = TextOverflow.Ellipsis) }
        }
        if (r == null) { if (pack.exp.isNotEmpty()) Fact(stringResource(R.string.expiry), month(pack.exp)) }
        else if (r.exp.isNotEmpty()) Fact(stringResource(R.string.expiry), if (pack.exp == r.exp) month(r.exp) else "${stringResource(R.string.pack)}: ${if (pack.exp.isEmpty()) none else month(pack.exp)}\n${stringResource(R.string.list)}: ${month(r.exp)}")
        if (r != null) {
            Fact(stringResource(R.string.failed_for), r.reason)
            Fact(stringResource(R.string.named_in), month(r.months.last()) + if (r.state.isEmpty()) "" else ", ${r.state}")
        } else Text(stringResource(R.string.not_listed_limit), color = Ink.quiet, style = Type.small)
        Draft(Ink.quiet)
    }
}
