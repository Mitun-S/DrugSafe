package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Writes down what the app says to every picture in SAME, for live/test/same.mjs, which asks the live page the same. Without SAME it has nothing to do. */
class SameTest {
    @Test fun `write down the answers for the live page`() {
        val dir = File(System.getenv("SAME") ?: return); val models = File("../app/src/main/assets/models")
        val out = Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r -> dir.listFiles { f -> f.extension == "png" }!!.sorted().associate { f ->
            val i = ImageIO.read(f); val p = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
            f.name to when (val s = Still.check(r, p, official.rows, limitMs = 60_000)) { is Step.Done -> listOf(s.verdict.answer.name, s.pack.batches.firstOrNull() ?: "", s.pack.exp, s.verdict.best?.row?.id ?: "").joinToString(" | "); else -> "UNREAD |  |  | " }
        } }
        File(dir, "answers.json").writeText(JsonObject(out.mapValues { JsonPrimitive(it.value) }).toString())
    }
}
