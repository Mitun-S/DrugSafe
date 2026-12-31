package `in`.codersnextdoor.drugsafe

import android.app.Application
import drugsafe.brain.Lists
import drugsafe.brain.Official
import drugsafe.reader.Picture
import drugsafe.reader.Reader
import drugsafe.reader.Setup
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** The lists and the reader. They load once, beside each other, while the camera is opening. */
class App : Application() {
    private val load = Executors.newFixedThreadPool(2) { Thread(it, "load").apply { isDaemon = true } }
    lateinit var official: Future<Official> private set
    lateinit var reader: Future<Reader> private set

    override fun onCreate() {
        super.onCreate()
        official = load.submit(Callable { Lists.open(bytes("lists/manifest.json")) { bytes("lists/$it") } })
        reader = load.submit(Callable { newReader(Setup(threads = threads)) })
    }

    fun bytes(name: String) = assets.open(name).use { it.readBytes() }

    /** The first run of a model is slow, so it is done here on an empty picture. */
    fun newReader(s: Setup) = Reader(bytes("models/det.onnx"), bytes("models/rec.onnx"), s).also { it.read(Picture(640, 480, IntArray(640 * 480) { -1 }), 5_000) }

    companion object { val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4) }
}
