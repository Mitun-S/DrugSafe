package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.Random
import java.util.zip.ZipFile
import javax.imageio.ImageIO
import kotlin.test.*

/** Real handwriting: words cut from prescriptions in Bangladesh (RxHandBD, MIT). HAND is the zip, PART is "learn" or "blind", SHARE is "2/6". It writes down what happened and judges nothing.
 *  The set squeezes every word into a square of 128 dots. Here each word gets a natural width again, 2.5 times as wide as tall. */
class HandTest {
    private val models = File("../app/src/main/assets/models")
    private fun plain(s: String) = s.lowercase().filter { it in 'a'..'z' }
    private fun paint(w: Int, h: Int, all: List<Triple<BufferedImage, Int, Int>>): Picture { val b = BufferedImage(w, h, 1); val g = b.createGraphics(); g.color = Color(all[0].first.getRGB(1, 1)); g.fillRect(0, 0, w, h); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        for ((i, x, y) in all) g.drawImage(i, x, y, i.width * 5, i.height * 2, null); g.dispose(); return Picture(w, h, b.getRGB(0, 0, w, h, null, 0, w)) }

    @Test fun `what the app says about handwriting`() {
        val zip = ZipFile(File(System.getenv("HAND") ?: return)); val part = System.getenv("PART") ?: "learn"; val (mine, of) = (System.getenv("SHARE") ?: "0/1").split("/").map { it.toInt() }
        val (csv, dir) = if (part == "blind") "Test_Labels.csv" to "Test" else "Train_Label.csv" to "Train"; val path = zip.entries().asSequence().map { it.name }.filter { it.startsWith(dir) && it.endsWith(".jpg") }.associateBy { it.substringAfterLast('/') }
        val labels = zip.getInputStream(zip.getEntry(csv)).bufferedReader().readLines().drop(1).filter { ',' in it }.map { it.substringBefore(',').trim() to it.substringAfter(',').trim().trim('"') }.filterIndexed { i, _ -> i % of == mine }
        fun image(n: String) = zip.getInputStream(zip.getEntry(path.getValue(n))).use { ImageIO.read(it) }
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { r ->
            var exact = 0; var found = 0; var named = 0; var right = 0; var listed = 0; var foreign = 0; val wrong = ArrayList<String>()
            for ((n, text) in labels) { val i = image(n); val p = r.read(paint(960, 480, listOf(Triple(i, 480 - i.width * 5 / 2, 240 - i.height))), 60_000, most = Paper.LINES, side = Paper.SIDE); val spots = Paper.spots(p); val maybe = spots.flatMap { it.maybe }.distinct()
                val own = text.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 4 }; val on = own.any(Substance::known); if (on) listed++; if (spots.isNotEmpty()) found++; if (plain(p.lines.joinToString("") { it.text }) == plain(text)) exact++
                if (maybe.isNotEmpty()) { named++; if (own.any { it in maybe }) right++ else { wrong += "$text: ${maybe.joinToString()}"; if (!on) foreign++ } } }
            // Whole pages, put together from these words: eight lines with two words each. No real page was free to use.
            val rnd = Random(42L + mine); val ms = ArrayList<Long>(); var lines = 0; val pages = 8
            repeat(pages) { val all = (0 until 8).flatMap { y -> (0..1).map { x -> Triple(image(labels[rnd.nextInt(labels.size)].first), 130 + x * 680, 20 + y * 270) } }; val p = paint(1600, 2200, all); val t = System.nanoTime(); val got = Paper.spots(r.read(p, Paper.LIMIT, most = Paper.LINES, side = Paper.SIDE)); ms += (System.nanoTime() - t) / 1_000_000; lines += got.size }
            val out = buildJsonObject { put("part", part); put("share", mine); put("words", labels.size); put("writing_found", found); put("read_letter_by_letter", exact); put("name_on_our_list", listed); put("got_a_suggestion", named); put("right_one_among_them", right); put("not_on_our_list_but_named", foreign); put("wrong", JsonArray(wrong.map { JsonPrimitive(it) })); put("made_pages", pages); put("lines_on_them", pages * 8); put("lines_cut", lines); put("page_ms", JsonArray(ms.map { JsonPrimitive(it) })) }
            println("$part: $out"); File("build/hand").mkdirs(); File("build/hand/${part}_$mine.json").writeText(out.toString()) }
    }
}
