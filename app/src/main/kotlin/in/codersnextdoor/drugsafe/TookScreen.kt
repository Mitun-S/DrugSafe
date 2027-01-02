package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import drugsafe.brain.Care
import drugsafe.brain.Row as Listed
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Taken(val word: Int) { TODAY(R.string.today), YESTERDAY(R.string.yesterday), EARLIER(R.string.earlier) }

/** The words for the doctor's card. It stays in English, like the official result. */
fun taken(t: Taken?, today: LocalDate): String { val f = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    return when (t) { null -> ""; Taken.TODAY -> today.format(f); Taken.YESTERDAY -> today.minusDays(1).format(f); Taken.EARLIER -> "before " + today.minusDays(1).format(f) } }

/** A listed medicine was already taken. What it may do, when to call, and whom. Every sentence comes from an official page, chosen by the reason in the list. */
@Composable
fun TookView(row: Listed, at: Taken?, onAt: (Taken) -> Unit, onCall: (String) -> Unit, onCard: () -> Unit, onBack: () -> Unit) {
    val care = Care.of(row.group); val back = if (care.now) Ink.listed else Ink.soft; val ink = if (care.now) Ink.onListed else Ink.text
    val help = Care.call("emergency").number; val ambulance = Care.call("ambulance").number; val poison = Care.call("poison").number; val report = Care.call("report").number
    Bars(back)
    Column(Modifier.fillMaxSize().background(Ink.paper).navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(back).statusBarsPadding().padding(24.dp, 4.dp, 24.dp, 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Back(ink, onBack)
            Fixed(1.4f) { Text(stringResource(R.string.took_title), Modifier.fillMaxWidth().semantics { heading() }, ink, style = Type.heading) }
            val l = language(); val words = care.say.draft(l) ?: care.say.en
            for (s in words.split(Regex("(?<=[.।]) "))) Text(s, color = ink, style = Type.lead)
            if (words != care.say.en) Text(care.say.en, color = ink, style = Type.small) // the official sentence always stands beside a draft
            Listen(words + " " + stringResource(R.string.signs) + ": " + (care.signs + Care.always).joinToString(". ") { it.draft(l) ?: it.en }, ink, back)
            if (care.now) Say(stringResource(R.string.call, help), Ink.onListed, Ink.listed) { onCall(help) }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp, 20.dp, 24.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.signs), Modifier.semantics { heading() }, Ink.text, style = Type.lead)
            Column { for (f in care.signs + Care.always) { val own = f.draft(language())
                Column(Modifier.padding(vertical = 9.dp)) { Text(own ?: f.en, color = Ink.text, style = Type.strong); if (own != null) Text(f.en, color = Ink.quiet, style = Type.small) }; Line() } }
            if (!care.now) Say(stringResource(R.string.call, help), Ink.listed, Ink.onListed) { onCall(help) }
            Say(stringResource(R.string.call_ambulance, ambulance), Ink.text, Ink.paper) { onCall(ambulance) }
            Say(stringResource(R.string.call_poison, spaced(poison)), Ink.text, Ink.paper) { onCall(poison) }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.when_taken), Modifier.semantics { heading() }, Ink.text, style = Type.lead)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { // large letters take a new row, no word breaks
                for (t in Taken.entries) Text(stringResource(t.word), Modifier.clip(RoundedCornerShape(14.dp)).selectable(t == at, role = Role.RadioButton) { onAt(t) }.background(if (t == at) Ink.text else Ink.soft).heightIn(min = 52.dp).wrapContentHeight().padding(22.dp, 0.dp),
                    if (t == at) Ink.paper else Ink.text, style = Type.strong, textAlign = TextAlign.Center)
            }
            Say(stringResource(R.string.doctor_card), Ink.action, Ink.onAction, onClick = onCard)
            Say(stringResource(R.string.call_report, spaced(report)), Ink.soft, Ink.text) { onCall(report) }
            val from = (listOf(care.say) + care.signs + Care.always).map { it.source }.distinct().mapNotNull { Care.sources[it] }
            Text(stringResource(R.string.from_pages, from.joinToString("; ")), color = Ink.quiet, style = Type.small)
            Draft(Ink.quiet)
        }
    }
}

/** Held in front of the doctor: what the pack and the official list say, large and without anything else. */
@Composable
fun CardView(row: Listed, taken: String, onBack: () -> Unit) = Page(stringResource(R.string.for_doctor), onBack) {
    for ((name, value) in Care.card(row, taken)) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, color = Ink.quiet, style = Type.small)
        Text(if (name == "Expiry" || name == "Official list") month(value, Locale.ENGLISH) else value, color = Ink.text, style = if (name == "Batch") Type.code else Type.lead)
        Spacer(Modifier.height(6.dp)); Line()
    }
}
