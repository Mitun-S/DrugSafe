package `in`.codersnextdoor.drugsafe

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import drugsafe.reader.Picture
import java.nio.ByteOrder
import java.util.concurrent.Executors

/** The part of the camera picture that is read, as shares of what the person sees. */
class Area(val left: Float, val top: Float, val wide: Float, val tall: Float) { companion object { val GUIDE = Area(Guide.LEFT, Guide.TOP, Guide.WIDE, Guide.TALL); val ALL = Area(0f, 0f, 1f, 1f) } }
object Guide { const val LEFT = 0.04f; const val WIDE = 0.92f; const val TOP = 0.16f; const val TALL = 0.42f }

/** Shows the back camera. [onPicture] gets the newest picture, one at a time, on its own thread. Older ones are dropped, and so is every picture that nobody [wants]: the phone stays cool. */
@Composable
fun Camera(torch: Boolean, modifier: Modifier, onError: (Throwable) -> Unit, area: Area = Area.GUIDE, wants: () -> Boolean = { true }, onPicture: (Picture) -> Unit) {
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current; val now = rememberUpdatedState(onPicture)
    val app = context.applicationContext as? App; val worker = remember { Executors.newSingleThreadExecutor() }
    val controller = remember { app?.moment("screen"); controller(context) }
    DisposableEffect(owner) {
        controller.setImageAnalysisAnalyzer(worker) { image ->
            try { val p = image.use { if (wants()) upright(it, area) else null }; if (p != null) now.value(p) } catch (e: Throwable) { onError(e) }
        }
        try { controller.bindToLifecycle(owner) } catch (e: Exception) { onError(e) }
        controller.initializationFuture.addListener({ try { controller.initializationFuture.get(); app?.moment("camera library") } catch (e: Exception) { onError(e) } }, ContextCompat.getMainExecutor(context))
        onDispose { controller.clearImageAnalysisAnalyzer(); controller.unbind(); worker.shutdown() }
    }
    controller.enableTorch(torch)
    AndroidView({ PreviewView(it).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; this.controller = controller; previewStreamState.observe(owner) { if (it == PreviewView.StreamState.STREAMING) app?.moment("picture on the screen") } } }, modifier)
}

private fun controller(context: Context) = LifecycleCameraController(context).apply {
    cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
    imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
    imageAnalysisOutputImageFormat = ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
    imageAnalysisResolutionSelector = ResolutionSelector.Builder()
        .setResolutionStrategy(ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
}

/** Cuts the guide out of the camera picture and turns it upright. The picture lives only in memory. */
private fun upright(image: ImageProxy, a: Area): Picture? {
    val plane = image.planes[0]; val px = plane.buffer.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer(); val row = plane.rowStride / 4
    val c = image.cropRect; val turn = image.imageInfo.rotationDegrees; val side = turn == 90 || turn == 270
    val vw = if (side) c.height() else c.width(); val vh = if (side) c.width() else c.height() // as the person sees it
    val w = (vw * a.wide).toInt(); val h = (vh * a.tall).toInt(); val x0 = (vw * a.left).toInt(); val y0 = (vh * a.top).toInt()
    if (w < 32 || h < 32) return null
    val out = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val u = x + x0; val v = y + y0
        val sx = when (turn) { 90 -> v; 180 -> vw - 1 - u; 270 -> vh - 1 - v; else -> u }
        val sy = when (turn) { 90 -> vw - 1 - u; 180 -> vh - 1 - v; 270 -> u; else -> v }
        val p = px.get((c.top + sy) * row + c.left + sx) // memory order R, G, B, A
        out[y * w + x] = (255 shl 24) or ((p and 255) shl 16) or (p and 0xFF00) or (p shr 16 and 255)
    }
    return Picture(w, h, out)
}
