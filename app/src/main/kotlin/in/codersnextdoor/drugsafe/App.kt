package `in`.codersnextdoor.drugsafe

import android.app.Application
import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import drugsafe.brain.ListStore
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
class App : Application(), androidx.camera.core.CameraXConfig.Provider {
    /** Only the camera on the back is used. Otherwise the library first looks for one on the front, and waits seconds for it if there is none. */
    override fun getCameraXConfig() = androidx.camera.core.CameraXConfig.Builder.fromConfig(androidx.camera.camera2.Camera2Config.defaultConfig()).setAvailableCamerasLimiter(androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA).build()

    private val load = Executors.newFixedThreadPool(2) { Thread(it, "load").apply { isDaemon = true } }
    @Volatile lateinit var official: Future<Official> private set
    lateinit var reader: Future<Reader> private set

    override fun onCreate() {
        super.onCreate()
        // The camera library needs the longest, so it is asked for first. Without the permission it waits for the scan screen.
        if (BuildConfig.START == "early" && checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this)
        official = load.submit(Callable { store.open().also { moment("lists ready") } })
        moment("app")
        reader = load.submit(Callable {
            newReader(Setup(threads = threads)).also { moment("reader ready") }
        })
    }

    /** The lists that came with the app, and newer ones from another phone. */
    val store by lazy { ListStore(java.io.File(filesDir, "lists")) { bytes("lists/$it") } }
    /** Checks the packet, saves it and uses it at once. Throws and changes nothing when the seal is wrong. */
    fun take(packet: ByteArray): Official = store.take(packet, official.get()).also { official = java.util.concurrent.CompletableFuture.completedFuture(it) }
    private val mover by lazy { BarcodeReader(BarcodeReader.Options(formats = setOf(BarcodeReader.Format.QR_CODE), tryHarder = false, tryRotate = false, tryInvert = false, tryDownscale = true, maxNumberOfSymbols = 1)) }
    /** The code reader wants its own copy of the picture. It is given back at once and does not wait for the clean-up. */
    private fun <T> copy(p: Picture, read: (Bitmap) -> T): T { val b = Bitmap.createBitmap(p.pixels, p.width, p.height, Bitmap.Config.ARGB_8888); try { return read(b) } finally { b.recycle() } }
    /** The moving code of another phone, as bytes. */
    fun parts(p: Picture): List<ByteArray> = try { copy(p) { mover.read(it) }.mapNotNull { it.bytes } } catch (e: Exception) { emptyList() }

    /** When each part of the start was done, in ms after the phone started the app. Only the first time counts. */
    private val moments = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun moment(name: String) { val ms = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        if (moments.putIfAbsent(name, ms) == null) { android.util.Log.i("DrugSafe", "$name $ms ms"); if (name == PICTURE) note("$name $ms ms after the start") } }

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
        try { copy(p) { finder.read(it) }.mapNotNull { it.text } } catch (e: Exception) { emptyList() }
    })

    fun newReader(s: Setup) = Reader(bytes("models/det.onnx"), bytes("models/rec.onnx"), s).also { it.read(Picture(640, 480, IntArray(640 * 480) { -1 }), 5_000) }

    companion object { const val PICTURE = "first camera picture"; val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4) }
}
