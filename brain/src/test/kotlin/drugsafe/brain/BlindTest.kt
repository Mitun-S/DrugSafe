package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

/** Made packs in front of the live scan, as the app runs it (proof/set_s.py blind). BLIND is their folder. It writes down what was said and judges nothing: proof/blind.py counts.
 *  With SEEN it also prints what was read in each picture, to find the cause of a missed pack.
 *  Five pictures come again and again. When the scan asks for a fact, every second picture shows the stamp from nearer, as a person would. */
class BlindTest {
    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content

    @Test fun `what the scan says about made packs`() {
        val dir = File(System.getenv("BLIND") ?: return); val models = File("../app/src/main/assets/models")
        val meta = dir.listFiles { f -> f.name.startsWith("packs_") }!!.sorted().flatMap { Json.parseToJsonElement(it.readText()).jsonArray.map { e -> e.jsonObject } }
        fun photo(f: File): Picture { val i = ImageIO.read(f); return Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r ->
            for (m in meta) {
                val n = "%03d".format(m.t("n").toInt()); val shots = (0..4).map { photo(File(dir, "${n}_$it.jpg")) }; val stamp = photo(File(dir, "${n}_stamp.jpg")); r.read(shots[0], 60_000)
                var t = 0L; val live = Live(official.rows, stay = true, clock = { t }); var now = Now(); var k = 0; var read = 0L; var asked = -1L; var silent = 0; var first = -1L
                while (t < 20_000 && now.done == null) { t += 500; k++; val view = if (now.ask != null && k % 2 == 0) stamp else shots[k % 5]; val p = live.area.cut(view); val g = r.read(p, 60_000, Pick::cut, live.lines, live.side(p)); read += g.times.all; now = live.add(g, look(p)); if (System.getenv("SEEN") != null) println("seen ${m.t("n")} picture $k: " + Pick.fields(g.lines).run { "${spots.map { it.code + " %.2f".format(it.sure) }} $labelled $exp | " } + g.lines.joinToString(" | ") { it.text } + " > ${now.done?.verdict?.answer} ${now.batch} ${now.hint}")
                    if (now.batch.isNotEmpty() && first < 0) first = t; if (now.ask != null && asked < 0) asked = t; if (now.done == null && now.ask == null && t > 8_000 && !(now.choose && now.hint != null)) silent++ }
                val d = now.done; val parts = d?.pack?.contents?.names.orEmpty()
                println(buildJsonObject { put("n", m.t("n")); put("kind", m.t("kind")); put("worn", m.t("worn")); put("answer", d?.verdict?.answer?.name ?: "NONE"); put("batch_right", Codes.fold(now.batch) == Codes.fold(m.t("batch"))); put("exp_right", now.exp == m.t("exp")); put("exp_read", now.exp.isNotEmpty())
                    put("row_right", d?.verdict?.best?.row?.fold == Codes.fold(m.t("listed"))); put("ms", if (d == null) -1 else t); put("first_ms", first); put("read_ms", read); put("pictures", k); put("asked_ms", asked); put("fact_missing", d?.ask != null); put("silent", silent); put("names", parts.size) })
            }
        }
    }
}
