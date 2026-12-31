package `in`.codersnextdoor.drugsafe

import android.app.Application
import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import drugsafe.brain.Lists
import drugsafe.brain.Official
import drugsafe.brain.Vault
import drugsafe.reader.Picture
import drugsafe.reader.Reader
import drugsafe.reader.Setup
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import zxingcpp.BarcodeReader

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

    /** My medicines. The key lives in the phone's own key store and cannot be copied out of it. */
    val vault by lazy { Vault(java.io.File(filesDir, "mine")) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey("mine", null) as SecretKey? ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("mine", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()); generateKey() }
    } }

    /** Times of the last live scans, for the test page. No batch and no medicine is kept here. */
    val notes = java.util.concurrent.ConcurrentLinkedDeque<String>()
    fun note(s: String) { notes += s; while (notes.size > 12) notes.poll() }

    fun bytes(name: String) = assets.open(name).use { it.readBytes() }

    /** The first run of a model is slow, so it is done here on an empty picture. */
    private val codes = Executors.newSingleThreadExecutor { Thread(it, "codes").apply { isDaemon = true } }
    private val finder by lazy {
        BarcodeReader(BarcodeReader.Options(formats = setOf(BarcodeReader.Format.QR_CODE, BarcodeReader.Format.DATA_MATRIX, BarcodeReader.Format.CODE_128),
            tryHarder = true, tryRotate = true, tryDownscale = true, maxNumberOfSymbols = 4))
    }

    /** Looks for QR, DataMatrix and bar codes while the print is being read. Their text stays text: no link is ever opened. */
    fun codes(p: Picture): Future<List<String>> = codes.submit(Callable {
        try { finder.read(Bitmap.createBitmap(p.pixels, p.width, p.height, Bitmap.Config.ARGB_8888)).mapNotNull { it.text } } catch (e: Exception) { emptyList() }
    })

    fun newReader(s: Setup) = Reader(bytes("models/det.onnx"), bytes("models/rec.onnx"), s).also { it.read(Picture(640, 480, IntArray(640 * 480) { -1 }), 5_000) }

    companion object { val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4) }
}
