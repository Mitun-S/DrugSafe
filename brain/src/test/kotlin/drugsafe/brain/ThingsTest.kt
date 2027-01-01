package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.*

/** One picture of [view], taken and read the way the live scan asks for it. */
fun Live.see(r: Reader, view: Picture): Now { val p = area.cut(view); return add(r.read(p, 60_000, Pick::cut, lines, side(p)), look(p)) }

/** Books, signs, bottles and food packs in front of the live scan. Found on a phone: it said "Near match" for any object.
 *  THINGS is the folder of proof/things.py, PART is "learn" or "blind", SHARE is "2/4" for the third of four shares. It writes down what was said and judges nothing. */
class ThingsTest {
    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content

    /** What a hand does: the same thing, a little nearer, further to one side, a little smaller. */
    private fun moved(i: java.awt.image.BufferedImage, rnd: Random): Picture {
        val zoom = .8 + rnd.nextDouble() * .2; val w = (i.width * zoom).toInt(); val h = (i.height * zoom).toInt(); val x = rnd.nextInt(i.width - w + 1); val y = rnd.nextInt(i.height - h + 1)
        val k = minOf(1.0, 1280.0 / maxOf(w, h)) * (.85 + rnd.nextDouble() * .15); val b = java.awt.image.BufferedImage((w * k).toInt(), (h * k).toInt(), 1); val g = b.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(i.getSubimage(x, y, w, h), 0, 0, b.width, b.height, null); g.dispose()
        return Picture(b.width, b.height, b.getRGB(0, 0, b.width, b.height, null, 0, b.width))
    }

    @Test fun `what the scan says about things`() {
        val dir = File(System.getenv("THINGS") ?: return); val part = System.getenv("PART") ?: "learn"; val (mine, of) = (System.getenv("SHARE") ?: "0/1").split("/").map { it.toInt() }; val models = File("../app/src/main/assets/models")
        val all = Json.parseToJsonElement(File(dir, "things.json").readText()).jsonArray.map { it.jsonObject }.filter { it.t("part") == part }.filterIndexed { i, _ -> i % of == mine }
        val out = Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r -> all.mapNotNull { m ->
            val i = ImageIO.read(File(dir, m.t("name"))) ?: return@mapNotNull null; val rnd = Random(42); var t = 0L; val live = Live(official.rows, stay = true, clock = { t }); var now = Now(); var n = 0
            while (n < 12 && now.done == null) { n++; val p = moved(i, rnd); t += 700; now = live.see(r, p) }
            val d = now.done; val s = d?.verdict?.best
            buildJsonObject { for (k in listOf("name", "kind", "what")) put(k, m.t(k)); put("answer", d?.verdict?.answer?.name ?: "NONE"); put("batch", now.batch); put("hint", now.hint?.name); put("pictures", n)
                if (d != null) { put("read", d.pack.batches.joinToString(" ")); put("listed", s?.row?.batch); put("code", s?.code?.name); put("exp", d.pack.exp); put("words", Names.telling(d.pack.text).take(14).joinToString(" ")) } }
        } }
        for (o in out) if (o.t("answer") != "NONE") println(o)
        println("$part: " + out.groupingBy { it.t("kind") + " " + it.t("answer") }.eachCount().toSortedMap())
        File(dir, "said_${part}_$mine.json").writeText(JsonArray(out).toString())
    }
}
