package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.concurrent.*
import javax.imageio.ImageIO
import kotlin.test.*

/** Set R: real photos with printed dates (ExpDate, Seker and Ahn 2022, CC BY 4.0). The whole photo goes through the app's reader. Only `.github/workflows/exam_r.yml` has the photos. */
class ExamR {
    private fun plain(s: String) = s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    private fun edits(a: String, b: String): Int { var p = IntArray(b.length + 1) { it }; for (i in 1..a.length) { val c = IntArray(b.length + 1); c[0] = i; for (j in 1..b.length) c[j] = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); p = c }; return p[b.length] }
    /** Letters wrong in the piece of [seen] that fits [want] best. */
    private fun off(want: String, seen: String): Int = if (want in seen) 0 else (0..maxOf(0, seen.length - want.length)).minOfOrNull { edits(want, seen.substring(it, minOf(seen.length, it + want.length))) } ?: want.length

    @Test fun `real printed dates`() {
        val dir = File(System.getenv("EXAM") ?: return println("no photos here")); val (part, parts) = (System.getenv("PART") ?: "0/1").split("/").map { it.toInt() }
        val notes = Json.parseToJsonElement(File(dir, "annotations.json").readText()).jsonObject
        val names = notes.keys.sorted().filterIndexed { i, _ -> i % parts == part }; val models = File("../app/src/main/assets/models")
        val out = File(dir, "facts.jsonl").printWriter()
        val readers = listOf("untouched" to File("../reader/models/rec_untouched.onnx"), "tuned" to File(dir, "tuned.onnx")).filter { it.second.exists() }
        // SETUPS=640/24,960/40 tries other settings of the finder: longest side of the picture, most lines. Never in the exam itself.
        val setups = System.getenv("SETUPS")?.takeIf { it.isNotBlank() }?.split(",")?.map { it.split("/").map(String::toInt) }?.map { (a, b) -> " $a/$b" to Setup(side = a, most = b) } ?: listOf("" to Setup())
        for ((name, file) in readers) for ((more, setup) in setups) { val reader = name + more
            Reader(File(models, "det.onnx").readBytes(), file.readBytes(), setup).use { r ->
                for (n in names) for (closer in if (more.isEmpty()) listOf(false, true) else listOf(false)) { // the live scan's first look, and its closer look
                    val i = ImageIO.read(File(dir, "images/$n")); val all = notes.getValue(n).jsonObject.getValue("ann").jsonArray.map { it.jsonObject }
                    val dates = all.filter { it["transcription"]?.jsonPrimitive?.contentOrNull?.let { t -> plain(t).length >= 4 } == true }
                    fun kind(k: String) = dates.filter { it.getValue("cls").jsonPrimitive.content == k }
                    val page = r.read(Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)), 30_000, Pick::cut, if (closer) Live.LINES else setup.most, if (closer) Live.SIDE else setup.side)
                    val seen = page.lines.map { plain(it.text) } + plain(page.lines.joinToString("") { it.text }); val months = page.lines.flatMap { Pick.dates(it.text) }.toSet()
                    for ((k, d) in kind("exp").ifEmpty { kind("date") }.withIndex()) { val t = d.getValue("transcription").jsonPrimitive.content; val w = plain(t); val m = Pick.dates(t)
                        out.println(buildJsonObject { put("reader", reader); put("look", if (closer) 2 else 1); put("photo", n); put("k", k); put("kind", d.getValue("cls").jsonPrimitive.content); put("letters", w.length); put("found", d.getValue("bbox").jsonArray.map { it.jsonPrimitive.float }.let { (x0, y0, x1, y1) -> page.boxes.any { q -> q.midX in x0 - (y1 - y0)..x1 + (y1 - y0) && q.midY in y0..y1 } || page.boxes.any { q -> (x0 + x1) / 2 in q.x.min()..q.x.max() && (y0 + y1) / 2 in q.y.min()..q.y.max() } }); put("tall", d.getValue("bbox").jsonArray.map { it.jsonPrimitive.float }.let { it[3] - it[1] }); put("wrong", seen.minOf { off(w, it) })
                            put("month", if (m.isEmpty()) null else m.any { it in months }); put("ms", page.times.all) }) }
                }
            }
        }
        out.close(); assertTrue(names.isNotEmpty())
    }
}
