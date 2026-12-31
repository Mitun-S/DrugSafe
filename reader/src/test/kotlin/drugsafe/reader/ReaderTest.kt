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
    @Test fun `reading stops when the time is over`() = reader(Setup(side = 2400, threads = 1)).use { r -> // one thread and a very large picture: without a limit this takes long
        val a = photo(shots[1]); val p = Picture(a.width * 2, a.height * 2, IntArray(a.width * a.height * 4) { i -> a.pixels[(i / (a.width * 2) % a.height) * a.width + i % (a.width * 2) % a.width] })
        val whole = System.nanoTime().let { t -> r.read(p, 20_000); (System.nanoTime() - t) / 1_000_000 }; println("without a limit: $whole ms")
        var cut = 0
        for (limit in listOf(1L, 5, 20, 60, 120, 250, 400, 700)) {
            val t = System.nanoTime(); val page = r.read(p, limit); val ms = (System.nanoTime() - t) / 1_000_000
            println("limit $limit ms, took $ms ms, ${page.lines.size} lines, whole ${page.whole}")
            assertTrue(ms < limit + 150, "limit $limit, took $ms"); if (!page.whole) cut++
        }
        assertTrue(cut >= 3, "the limits were too kind to test anything")
        assertTrue(r.read(p, 20_000).whole, "a stopped read must not spoil the next one")
    }

    @Test fun `a picture full of specks does not take long`() = reader().use { r ->
        val rnd = Random(7); val dots = IntArray(960 * 720) { -1 }; repeat(2500) { val x = rnd.nextInt(950); val y = rnd.nextInt(710); for (j in 0..5) for (i in 0..8) dots[(y + j) * 960 + x + i] = 0 }
        val p = Picture(960, 720, dots); r.read(p, 5_000); val t = System.nanoTime(); r.read(p, 300); val ms = (System.nanoTime() - t) / 1_000_000; println("specks: $ms ms"); assertTrue(ms < 500, "$ms ms")
    }

    @Test fun `odd pictures do not crash it`() = reader().use { r ->
        val rnd = Random(42)
        for (p in listOf(Picture(1, 1, intArrayOf(0)), Picture(3, 900, IntArray(2700) { -1 }), Picture(900, 3, IntArray(2700)), Picture(640, 480, IntArray(640 * 480)),
            Picture(640, 480, IntArray(640 * 480) { rnd.nextInt() }))) r.read(p, 5_000)
    }
}
