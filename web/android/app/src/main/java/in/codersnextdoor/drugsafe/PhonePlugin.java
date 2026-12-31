package in.codersnextdoor.drugsafe;

import android.content.Context;
import android.os.Build;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.speech.tts.TextToSpeech;
import android.webkit.WebView;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.Locale;

/** What a web page inside an Android app cannot do by itself: speak with the phone's voice, print, and name the phone. */
@CapacitorPlugin(name = "Phone")
public class PhonePlugin extends Plugin {

    private TextToSpeech voice;
    private boolean ready = false;

    @Override
    public void load() {
        voice = new TextToSpeech(getContext(), status -> ready = status == TextToSpeech.SUCCESS);
    }

    /** Answers ok = false when the phone has no voice for the language, so the app can say so. */
    @PluginMethod
    public void speak(PluginCall call) {
        boolean ok = false;
        if (ready) {
            int can = voice.setLanguage(new Locale(call.getString("lang", "en"), "IN"));
            if (can >= TextToSpeech.LANG_AVAILABLE) {
                voice.setSpeechRate(0.95f);
                ok = voice.speak(call.getString("text", ""), TextToSpeech.QUEUE_FLUSH, null, "answer") == TextToSpeech.SUCCESS;
            }
        }
        call.resolve(new JSObject().put("ok", ok));
    }

    @PluginMethod
    public void print(PluginCall call) {
        getActivity().runOnUiThread(() -> {
            WebView page = getBridge().getWebView();
            PrintManager printer = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
            printer.print("DrugSafe-Link", page.createPrintDocumentAdapter("DrugSafe-Link"), new PrintAttributes.Builder().build());
            call.resolve();
        });
    }

    @PluginMethod
    public void about(PluginCall call) {
        call.resolve(new JSObject().put("model", Build.MANUFACTURER + " " + Build.MODEL).put("android", Build.VERSION.RELEASE));
    }

    @Override
    protected void handleOnDestroy() {
        if (voice != null) voice.shutdown();
    }
}
