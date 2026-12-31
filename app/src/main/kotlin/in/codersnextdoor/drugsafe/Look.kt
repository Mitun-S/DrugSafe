package `in`.codersnextdoor.drugsafe

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Ink {
    val text = Color(0xFF0E1726); val quiet = Color(0xFF4A5568); val paper = Color(0xFFFFFFFF); val edge = Color(0xFFD5DAE1)
    val action = Color(0xFF1F3FBF); val listed = Color(0xFFC4121A); val again = Color(0xFFF2A900)
}

@Composable
fun Look(content: @Composable () -> Unit) = MaterialTheme(
    lightColorScheme(primary = Ink.action, onPrimary = Ink.paper, surface = Ink.paper, onSurface = Ink.text, background = Ink.paper, onBackground = Ink.text, outline = Ink.edge), content = content)
