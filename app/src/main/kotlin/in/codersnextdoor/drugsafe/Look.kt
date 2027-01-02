package `in`.codersnextdoor.drugsafe

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Red is only for a listed batch, amber only for "look again". There is no green in this app. */
class Inks(val text: Color, val quiet: Color, val paper: Color, val soft: Color, val edge: Color, val action: Color, val onAction: Color) {
    val listed = Color(0xFFC4121A); val onListed = Color.White
    val again = Color(0xFFF2A900); val onAgain = Color(0xFF0E1726)
}
val Day = Inks(Color(0xFF0E1726), Color(0xFF4A5568), Color.White, Color(0xFFE8ECF2), Color(0xFFC3CAD5), Color(0xFF1F3FBF), Color.White)
val Night = Inks(Color(0xFFF1F4F9), Color(0xFFB4BDCB), Color(0xFF121A28), Color(0xFF243044), Color(0xFF46536A), Color(0xFFA9BCFF), Color(0xFF0E1726))
private val Now = staticCompositionLocalOf { Day }
val Ink: Inks @Composable get() = Now.current

@OptIn(ExperimentalTextApi::class)
private fun anek(w: Int, wide: Float = 100f) = Font(R.font.anek, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.width(wide)))
private val Wide = FontFamily(anek(800, 112f))
val Anek = FontFamily(anek(400), anek(500), anek(600), anek(700), anek(800))

object Type {
    /** The answer. It must be read from across a counter. */
    val word = TextStyle(fontFamily = Wide, fontWeight = FontWeight(800), fontSize = 74.sp, lineHeight = 66.sp, letterSpacing = (-2).sp)
    val title = TextStyle(fontFamily = Wide, fontWeight = FontWeight(800), fontSize = 36.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp)
    val lead = TextStyle(fontFamily = Anek, fontWeight = FontWeight(600), fontSize = 24.sp, lineHeight = 29.sp)
    val body = TextStyle(fontFamily = Anek, fontWeight = FontWeight(400), fontSize = 18.sp, lineHeight = 25.sp)
    val strong = body.copy(fontWeight = FontWeight(600))
    val small = body.copy(fontSize = 16.sp, lineHeight = 21.sp)
    val code = TextStyle(fontFamily = Anek, fontWeight = FontWeight(700), fontSize = 38.sp, lineHeight = 44.sp)
}

/** The tight spacing of a title is made for Latin letters. In Tamil and Hindi it breaks single words. */
val Type.heading: TextStyle @Composable get() = if (language() == "en") title else title.copy(letterSpacing = 0.sp, lineHeight = 44.sp)

@Composable
fun Look(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val i = if (dark) Night else Day
    val s = if (dark) darkColorScheme(primary = i.action, onPrimary = i.onAction, surface = i.paper, onSurface = i.text, background = i.paper, onBackground = i.text, outline = i.edge)
        else lightColorScheme(primary = i.action, onPrimary = i.onAction, surface = i.paper, onSurface = i.text, background = i.paper, onBackground = i.text, outline = i.edge)
    CompositionLocalProvider(Now provides i) { MaterialTheme(s, typography = Typography(bodyLarge = Type.body, labelLarge = Type.strong)) { Fixed(largest(), content) } }
}
