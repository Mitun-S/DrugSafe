package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.*

/** The whole way from picture to answer, with the same reader that runs on the phone. */
class PhotoTest {
    private val dir = File("../proof/photos"); private val models = File("../app/src/main/assets/models")
    private val meta = Json.parseToJsonElement(File(dir, "packs.json").readText()).jsonArray.map { it.jsonObject }
    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content
    private fun photo(n: String): Picture { val i = ImageIO.read(File(dir, n)); return Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }
    private val reader = Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes())
    @AfterTest fun shut() = reader.close()

    private fun lev(a: String, b: String): Int { var p = IntArray(b.length + 1) { it }; for (i in 1..a.length) { val c = IntArray(b.length + 1); c[0] = i; for (j in 1..b.length) c[j] = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); p = c }; return p[b.length] }

    @Test fun `60 saved photos`() {
        var wrong = 0; var letters = 0; var wrongWorn = 0; var lettersWorn = 0; var found = 0; var listed = 0; val falseMatch = ArrayList<String>(); val times = ArrayList<Long>()
        for (m in meta) {
            val page = reader.read(photo(m.t("file")), 30_000, Pick::cut); val f = Pick.fields(page.lines); val fr = Frames().apply { add(f) }; times += page.times.all
            val v = Rule.decide(fr.pack(), official.rows, fr.eye); val print = Codes.bare(m.t("printed"))
            val off = f.spots.minOfOrNull { lev(Codes.bare(it.code), print) } ?: print.length
            if (m.t("worn") == "true") { wrongWorn += off; lettersWorn += print.length } else { wrong += off; letters += print.length }
            if (off > 0) println("${m.t("file")} printed ${m.t("printed")} read ${f.spots.map { it.code }} exp ${f.exp} ${v.answer} worn ${m.t("worn")}")
            if (m.t("want") == "listed") { listed++; if (v.answer == Answer.MATCH && v.best!!.row.id == m.t("id")) found++ } else if (v.answer == Answer.MATCH) falseMatch += m.t("file")
        }
        println("batch letters wrong: clear $wrong of $letters, worn $wrongWorn of $lettersWorn; listed packs with MATCH $found of $listed; look-alikes with MATCH $falseMatch; median ${times.sorted()[times.size / 2]} ms on this computer")
        assertTrue(wrong <= letters * 0.03, "clear print: $wrong of $letters"); assertTrue(falseMatch.isEmpty(), "$falseMatch")
    }

    /** A photo chosen from the phone: one picture, looked at up to three times. */
    @Test fun `one chosen photo`() {
        var match = 0; var ask = 0; var none = 0; val wrong = ArrayList<String>(); val hidden = ArrayList<String>(); val times = ArrayList<Long>(); val others = HashMap<String, Int>()
        for (m in meta) { val t = System.nanoTime(); val s = Still.check(reader, photo(m.t("file")), official.rows, limitMs = 30_000); times += (System.nanoTime() - t) / 1_000_000; val a = (s as? Step.Done)?.verdict?.answer
            if (m.t("want") == "listed") when (a) { Answer.MATCH -> match++; Answer.NOT_LISTED -> hidden += m.t("file"); Answer.NEAR -> ask++; else -> none++ } else { others.merge("${a ?: "scan it"}", 1, Int::plus); if (a == Answer.MATCH) wrong += m.t("file") } }
        println("one photo, listed: $match match, $ask again, $none scan it, not listed $hidden; others $others; median ${times.sorted()[times.size / 2]} ms, longest ${times.max()} ms on this computer")
        assertTrue(hidden.isEmpty(), "$hidden"); assertTrue(wrong.isEmpty(), "$wrong")
        val t = System.nanoTime(); Still.check(reader, photo(meta[0].t("file")), official.rows, limitMs = 1); assertTrue((System.nanoTime() - t) / 1_000_000 < 1500, "a limit is a limit")
    }

    /** The six packs that people see in the demo. */
    @Test fun `demo photos`() {
        for (f in File("../demo").listFiles { f -> f.extension == "jpg" }!!.sorted()) {
            val i = ImageIO.read(f); val p = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
            val fr = Frames().apply { add(Pick.fields(reader.read(p, 30_000, Pick::cut).lines)) }; val v = Rule.decide(fr.pack(), official.rows, fr.eye); val a = v.answer
            println("${f.name} ${p.width}x${p.height} $a read ${fr.pack().batches} exp ${fr.pack().exp} listed ${v.best?.row?.batch} ask ${Scan.ask(v)}")
            when { "_listed_coldrif" in f.name -> assertEquals(Answer.MATCH, a); "_listed_worn" in f.name -> assertTrue(a == Answer.MATCH || a == Answer.NEAR); "not_listed" in f.name -> assertEquals(Answer.NOT_LISTED, a, f.name); else -> assertNotEquals(Answer.MATCH, a) }
        }
    }

    @Test fun `five copies of one photo say what one photo says`() {
        var tried = 0
        for (m in meta.take(20)) {
            val f = Pick.fields(reader.read(photo(m.t("file")), 30_000, Pick::cut).lines)
            fun say(n: Int): String { val fr = Frames(); repeat(n) { fr.add(f) }; val v = Rule.decide(fr.pack(), official.rows, fr.eye); return "${v.answer} ${v.best?.row?.id} ${v.best?.total?.let { Math.round(it * 1000) }}" }
            assertEquals(say(1), say(5), m.t("file"))
            // The evidence itself, for codes that were NOT read: five copies must not make a wrong code five times less likely, or a right one five times more.
            val read = f.spots.firstOrNull()?.code ?: continue
            for (i in read.indices.filter { read[it].isDigit() }) {
                val other = read.replaceRange(i, i + 1, "${(read[i].digitToInt() + 3) % 10}")
                fun eye(n: Int) = Frames().apply { repeat(n) { add(f) } }.eye!!(read, other)
                assertEquals(eye(1), eye(5), 1e-9, "$read against $other"); if (eye(1) < 0) tried++
            }
        }
        assertTrue(tried > 50, "only $tried codes tried")
    }

    /** 200 scans: good photos, and black, white, blurred, tiny and noisy pictures. Each one must end by itself in 3 seconds. */
    @Test fun `every scan ends in time`() {
        val rnd = Random(42); val w = 720; val h = 540
        fun soft(p: Picture): Picture { val s = Picture(p.width / 24, p.height / 24, IntArray((p.width / 24) * (p.height / 24)) { i -> p.pixels[(i / (p.width / 24)) * 24 * p.width + (i % (p.width / 24)) * 24] }); return Picture(w, h, IntArray(w * h) { i -> s.pixels[(i / w * s.height / h) * s.width + i % w * s.width / w] }) }
        val odd = listOf(Picture(w, h, IntArray(w * h)), Picture(w, h, IntArray(w * h) { -1 }), Picture(w, h, IntArray(w * h) { rnd.nextInt() }), Picture(40, 30, IntArray(1200) { rnd.nextInt() }), soft(photo("000.jpg")))
        val good = meta.map { photo(it.t("file")) }; reader.read(good[0], 10_000) // the app warms it up as well
        var slowest = 0L; val ends = HashMap<String, Int>()
        val part = System.getenv("PART")?.toInt() // GitHub runs the 200 scans as four parts of 50 on four computers; without PART all 200 run here
        for (n in if (part == null) 0 until 200 else part * 50 until part * 50 + 50) {
            val p = if (n % 10 == 9) odd[n / 10 % odd.size] else good[n % good.size]; val began = System.nanoTime(); val scan = Scan(official.rows); var step: Step = Step.Going
            while (step is Step.Going) step = if (scan.left <= 0) scan.end() else scan.add(reader.read(p, scan.left, Pick::cut), look(p))
            val ms = (System.nanoTime() - began) / 1_000_000; slowest = maxOf(slowest, ms)
            val key = when (val s = step) { is Step.Done -> s.verdict.answer.name; is Step.Tell -> "TELL ${s.hint}"; else -> "?" }; ends[key] = (ends[key] ?: 0) + 1
            assertTrue(ms <= Scan.LIMIT + 200, "scan $n took $ms ms, $key")
        }
        println("${ends.values.sum()} scans ended: $ends; slowest $slowest ms")
    }

    private fun turned(p: Picture, k: Int): Picture = if (k == 0) p else turned(Picture(p.height, p.width, IntArray(p.width * p.height) { i -> val x = i % p.height; val y = i / p.height; p.pixels[(p.height - 1 - x) * p.width + y] }), k - 1)

    /** Real strips are often printed sideways. A turned picture must say what the upright one says. */
    @Test fun `sideways and upside down`() {
        var same = 0; var all = 0
        for (m in meta.filter { it.t("worn") != "true" }.take(12)) for (k in 0..3) {
            val f = Pick.fields(reader.read(turned(photo(m.t("file")), k), 30_000, Pick::cut).lines); all++
            if (f.spots.any { Codes.fold(it.code) == Codes.fold(m.t("printed")) }) same++ else println("${m.t("file")} turned $k: printed ${m.t("printed")} read ${f.spots.map { it.code }}")
        }
        println("turned pictures: $same of $all batches read"); assertTrue(same >= all * 0.95, "$same of $all")
    }

    /** Photos of real packs stay on one laptop and are not in this repository. Elsewhere this test has nothing to do. */
    @Test fun `real packs at home`() {
        val home = File("../data/raw/home"); if (!File(home, "want.json").exists()) return
        val want = Json.parseToJsonElement(File(home, "want.json").readText()).jsonObject; var right = 0; var still = 0; val wrong = ArrayList<String>()
        for (f in home.listFiles { f -> f.extension == "jpg" }!!.sorted()) {
            val i = ImageIO.read(f); val p = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width))
            val scan = Scan(official.rows, limitMs = 30_000); var step: Step = Step.Going; var got: Fields? = null
            while (step is Step.Going) { val g = reader.read(p, 30_000, Pick::cut); got = Pick.fields(g.lines); step = scan.add(g, look(p)) }
            val say = when (val s = step) { is Step.Done -> "${s.verdict.answer}"; is Step.Tell -> "TELL ${s.hint}"; else -> "" }; val w = want[f.nameWithoutExtension]?.jsonArray?.map { it.jsonPrimitive.content }
            val one = Still.check(reader, p, official.rows, limitMs = 30_000); if (one is Step.Done) { if (w == null) wrong += "${f.name} as one photo"; if (Codes.fold(one.pack.batches.first()) == w?.let { Codes.fold(it[0]) }) still++ }
            println("${f.name} $say batch ${got!!.spots.map { it.code }} exp ${got.exp}")
            if (w == null) { if (step is Step.Done) wrong += "${f.name} $say" } else if (got.spots.any { Codes.fold(it.code) == Codes.fold(w[0]) } && got.exp == w[1]) right++
        }
        println("real packs: as one chosen photo $still answered with the right batch; live $right of ${want.size} with batch and expiry read; packs without a batch that got an answer: $wrong"); assertTrue(wrong.isEmpty(), "$wrong")
    }
}
