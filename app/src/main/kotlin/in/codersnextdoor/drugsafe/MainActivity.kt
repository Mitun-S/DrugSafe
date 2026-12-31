package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val speaker = lazy { Speaker(this) }
    override fun attachBaseContext(base: Context) { val l = Tongue.of(base); super.attachBaseContext(base); applyOverrideConfiguration(Tongue.config(l)); Locale.setDefault(Locale.forLanguageTag("$l-IN")) }
    override fun onDestroy() { if (speaker.isInitialized()) speaker.value.close(); super.onDestroy() }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            CompositionLocalProvider(LocalVoices provides Voices({ if (Tongue.keep(this, it)) recreate() }, { speaker.value.say(it) })) { Look {
                var test by rememberSaveable { mutableStateOf(intent.getBooleanExtra("test", false)) }
                BackHandler(test) { test = false }
                if (test) TestScreen(application as App, intent.getIntExtra("scans", 20).coerceIn(20, 200)) { test = false } else Home(application as App) { test = true }
            } }
        }
    }
}
