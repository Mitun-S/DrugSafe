package `in`.codersnextdoor.drugsafe

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Clock and battery on top of the screen stay readable on this ground. */
@Composable
fun Bars(top: Color, bottom: Color = Ink.paper) { val view = LocalView.current
    SideEffect { (view.context as? Activity)?.window?.let { w -> WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = top.luminance() > .5f; isAppearanceLightNavigationBars = bottom.luminance() > .5f } } } }

/** One page: a title, what belongs to it, and what stays at the bottom. */
@Composable
fun Page(title: String, onBack: (() -> Unit)?, bottom: @Composable () -> Unit = {}, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Bars(Ink.paper)
    Column(Modifier.fillMaxSize().background(Ink.paper).navigationBarsPadding()) { // the system buttons never lie on top of the page
        Column(Modifier.weight(1f).then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier).statusBarsPadding().imePadding().padding(24.dp, 4.dp, 24.dp, if (scroll) 16.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (onBack != null) Back(Ink.action, onBack) else Spacer(Modifier.height(10.dp))
            Fixed(1.4f) { Text(title, Modifier.fillMaxWidth().semantics { heading() }, Ink.text, style = Type.heading) }
            content()
        }
        bottom()
    }
}

@Composable
fun Back(ink: Color, onBack: () -> Unit) = Text(stringResource(R.string.back), Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onBack).heightIn(min = 48.dp).padding(end = 20.dp).wrapContentHeight(), ink, style = Type.strong)

@Composable
fun Say(word: String, back: Color, ink: Color, modifier: Modifier = Modifier, on: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 58.dp), on, RoundedCornerShape(16.dp), ButtonDefaults.buttonColors(back, ink, Ink.soft, Ink.quiet), contentPadding = PaddingValues(12.dp, 8.dp)) { Text(word, style = Type.strong, textAlign = TextAlign.Center) }

@Composable
fun Line() = HorizontalDivider(color = Ink.edge)

/** "1800116117" as people read it aloud: 1800 116 117. */
fun spaced(number: String) = if (number.length < 8) number else listOf(number.take(4), number.drop(4).take(3), number.drop(7)).joinToString("\u00A0") // never broken over two lines
