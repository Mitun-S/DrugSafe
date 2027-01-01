package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

/** The near look against the full look, on the made packs for choosing settings (proof/set_s.py tune). TUNE is their folder.
 *  The same pictures go through the same live scan twice. Only how the next picture is taken differs. */
class NearTest {
    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content
    private class End(val answer: String, val right: Boolean, val readMs: Long, val pictures: Int, val near: Int)

    @Test fun `near look and full look`() {
        val dir = File(System.getenv("TUNE") ?: return); val models = File("../app/src/main/assets/models")
        val meta = dir.listFiles { f -> f.name.startsWith("packs_") }!!.sorted().flatMap { Json.parseToJsonElement(it.readText()).jsonArray.map { e -> e.jsonObject } }
        fun photo(f: File): Picture { val i = ImageIO.read(f); return Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r ->
            for (m in meta) {
                val n = "%03d".format(m.t("n").toInt()); val shots = (0..4).map { photo(File(dir, "${n}_$it.jpg")) }; r.read(shots[0], 60_000)
                fun scan(near: Boolean): End { var t = 0L; val live = Live(official.rows, stay = true, clock = { t }); var now = Now(); var ms = 0L; var k = 0; var nears = 0
                    while (k < 12 && now.done == null) { t += 500; val view = shots[k++ % 5]
                        now = if (near || live.look != Look.NEAR) { if (live.look == Look.NEAR) nears++; val p = live.area.cut(view); val g = r.read(p, 60_000, Pick::cut, live.lines, live.side(p)); ms += g.times.all; live.add(g, look(p)) }
                            else { val g = r.read(view, 60_000, Pick::cut); ms += g.times.all; live.add(Page(g.lines, g.boxes, g.whole, g.times), look(view)) } }
                    val a = now.done?.verdict; return End(a?.answer?.name ?: "NONE", Codes.fold(now.batch) == Codes.fold(m.t("batch")), ms, k, nears) }
                val full = scan(false); val near = scan(true)
                fun e(x: End) = buildJsonObject { put("answer", x.answer); put("batch_right", x.right); put("read_ms", x.readMs); put("pictures", x.pictures); put("near", x.near) }
                println(buildJsonObject { put("n", m.t("n")); put("kind", m.t("kind")); put("full", e(full)); put("look", e(near)) })
            }
        }
    }
}
