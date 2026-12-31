package drugsafe.reader

import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.*

val models = File("../app/src/main/assets/models")
fun reader(s: Setup = Setup()) = Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes(), s)
fun photo(f: File): Picture { val i = ImageIO.read(f); return Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }

class ReaderTest {
    private val shots = File("../proof/photos").listFiles { f -> f.extension == "jpg" }!!.sorted()

    @Test fun `the letters are the ones the model was trained with`() {
        assertEquals(438, Reader.LETTERS.size); assertEquals(' ', Reader.LETTERS.last()); assertEquals('0', Reader.LETTERS[1]); assertEquals('A', Reader.LETTERS[11])
    }

    @Test fun `print is read on a saved photo, also upside down`() = reader().use { r ->
        val p = photo(shots[0]); val turned = Picture(p.width, p.height, p.pixels.reversedArray())
        for (x in listOf(p, turned)) { val t = r.read(x, 20_000); assertTrue(t.whole); assertTrue(t.lines.any { "418TAT001" in it.text.replace(" ", "") }, t.lines.joinToString("|") { it.text }) }
    }

    /** The limit must hold even when it falls in the middle of a model run. */
    @Test fun `reading stops when the time is over`() = reader(Setup(threads = 1)).use { r ->
        val p = photo(shots[1]); r.read(p, 20_000)
        var cut = 0
        for (limit in listOf(1L, 5, 20, 40, 60, 80, 120, 200)) {
            val t = System.nanoTime(); val page = r.read(p, limit); val ms = (System.nanoTime() - t) / 1_000_000
            println("limit $limit ms, took $ms ms, ${page.lines.size} lines, whole ${page.whole}")
            assertTrue(ms < limit + 150, "limit $limit, took $ms"); if (!page.whole) cut++
        }
        assertTrue(cut >= 3, "the limits were too kind to test anything")
        assertTrue(r.read(p, 20_000).whole, "a stopped read must not spoil the next one")
    }

    @Test fun `odd pictures do not crash it`() = reader().use { r ->
        val rnd = Random(42)
        for (p in listOf(Picture(1, 1, intArrayOf(0)), Picture(3, 900, IntArray(2700) { -1 }), Picture(900, 3, IntArray(2700)), Picture(640, 480, IntArray(640 * 480)),
            Picture(640, 480, IntArray(640 * 480) { rnd.nextInt() }))) r.read(p, 5_000)
    }
}
