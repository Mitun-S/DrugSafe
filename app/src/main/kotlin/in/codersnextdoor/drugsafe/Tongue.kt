package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale

/** English, Tamil and Hindi. The two translations are drafts, and the app says so. */
object Tongue {
    val all = listOf("en" to "EN", "ta" to "த", "hi" to "हि") // the sign of the language that a tap changes to
    fun of(c: Context): String = c.getSharedPreferences("app", Context.MODE_PRIVATE).getString("language", null) ?: c.resources.configuration.locales[0].language.takeIf { l -> all.any { it.first == l } } ?: "en"
    fun next(l: String) = all[(all.indexOfFirst { it.first == l } + 1) % all.size]
    fun keep(c: Context, l: String) = c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putString("language", l).commit()
    fun config(l: String) = Configuration().apply { fontScale = 0f; setLocale(Locale.forLanguageTag("$l-IN")) } // 0: the letter size stays the phone's own
}

/** Changes the language, and reads aloud. Empty in the drawn test pictures. */
class Voices(val change: (String) -> Unit = {}, val say: (String) -> Unit = {})
val LocalVoices = staticCompositionLocalOf { Voices() }

@Composable fun language(): String = LocalConfiguration.current.locales[0].language

/** Speaks only with a voice that is stored in the phone, so the answer never goes through the internet. */
class Speaker(private val context: Context) : AutoCloseable {
    private var ready = false; private var waiting: String? = null
    private val engine: TextToSpeech = TextToSpeech(context) { ok -> ready = ok == TextToSpeech.SUCCESS; waiting?.let { waiting = null; say(it) } }
    fun say(text: String) {
        if (!ready) { waiting = text; return }
        val l = context.resources.configuration.locales[0].language
        val voice = try { engine.voices.orEmpty().filter { it.locale.language == l && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .maxWithOrNull(compareBy({ it.locale.country == "IN" }, { it.quality })) } catch (e: Exception) { null }
        if (voice == null) { Toast.makeText(context, R.string.no_voice, Toast.LENGTH_LONG).show(); return }
        engine.voice = voice; engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer")
    }
    override fun close() = engine.shutdown()
}

/** The button beside an answer. [text] is what the screen says, nothing more. */
@Composable
fun Listen(text: String, ink: Color, back: Color) { val v = LocalVoices.current; val name = stringResource(R.string.listen)
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(role = Role.Button) { v.say(text) }.background(ink).semantics { contentDescription = name }, contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_volume), null, tint = back) } }

/** One tap, next language. */
@Composable
fun Change(ink: Color, back: Color) { val v = LocalVoices.current; val (l, sign) = Tongue.next(language()); val name = stringResource(R.string.language)
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { v.change(l) }.background(back).semantics { contentDescription = "$name: $sign" }, contentAlignment = Alignment.Center) { Text(sign, color = ink, style = Type.strong) } }

/** Under a translated page. Nothing in English. */
@Composable
fun Draft(ink: Color) { if (language() != "en") Text(stringResource(R.string.draft), color = ink, style = Type.small) }
