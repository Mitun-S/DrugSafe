package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

/** Photos of real packs, each with a licence on its own page (data/real/SOURCES.csv). They are not in this repository: python proof/real_fetch.py get.
 *  Most are not Indian, so no official list names them. Each photo is asked three times, each time with another test copy of the list:
 *  with the row of this pack, with a row one letter away, and with nothing like it. The test copies are never sealed and never in the app.
 *  REAL is the folder of the photos, PART is "learn" or "blind". The blind part is opened once. */
class RealTest {
    private val asked = System.getenv("REAL")
    @Test fun `photos of real packs`() {
        val dir = File(asked ?: return); val part = System.getenv("PART") ?: "learn"; val models = File("../app/src/main/assets/models")
        val packs = Json.parseToJsonElement(File(dir, "labels.json").readText()).jsonArray.map { it.jsonObject }.filter { it.t("part") == part }
        val out = Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r -> packs.map { m ->
            val i = ImageIO.read(File(dir, m.t("name"))); val p = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
            val began = System.nanoTime(); val seen = Pick.fields(r.read(p, 30_000, Pick::cut).lines); val ms = (System.nanoTime() - began) / 1_000_000
            val own = row(m, m.t("batch")); val near = row(m, other(m.t("batch")))
            fun say(extra: List<Row>) = when (val s = Still.check(r, p, official.rows + extra, limitMs = 60_000)) { is Step.Done -> s.verdict.answer.name; else -> "UNREAD" }
            buildJsonObject {
                put("name", m.t("name")); put("ms", ms); put("own", say(listOf(own))); put("one_letter", say(listOf(near))); put("nothing", say(emptyList()))
                put("batch", seen.spots.any { Codes.fold(it.code) == Codes.fold(m.t("batch")) }); put("expiry", seen.exp == m.t("expiry")); put("saw", seen.spots.joinToString(" ") { it.code } + " | " + seen.exp)
                // What a plain search would do with the same reading.
                put("exact", seen.spots.any { Codes.bare(it.code) == Codes.bare(m.t("batch")) })
            }
        } }
        for (o in out) println(o)
        File(dir, "answers_$part.json").writeText(JsonArray(out).toString())
    }

    /** The row next to the pack's own is only useful if it really differs, in letters that do not look alike. */
    @Test fun `one letter away`() {
        for (c in listOf("SR-13", "4742", "AB12C", "X", "B8I0")) { val o = other(c); assertEquals(c.length, o.length); assertEquals(1, c.indices.count { c[it] != o[it] }); assertNotEquals(Codes.fold(c), Codes.fold(o)) }
    }

    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content
    private fun row(m: JsonObject, batch: String) = Row("real-test", batch, m.t("medicine"), "", m.t("maker"), "", m.t("expiry"), "", "", "", listOf("2026-11"), "", "")
    private fun other(code: String): String {
        val at = code.indexOfLast { it.isLetterOrDigit() }
        return ("47KX2").map { code.replaceRange(at, at + 1, "$it") }.first { it != code && Codes.fold(it) != Codes.fold(code) }
    }
}
