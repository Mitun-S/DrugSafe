package drugsafe.brain

import drugsafe.reader.*
import kotlinx.serialization.json.*
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.*

/** Runs the app's own reader and rule over made packs (proof/set_s.py) and writes down what happened. It judges nothing: proof/score.py does.
 *  Without SET=folder it has nothing to do. SETUP=side,ink,sure,spread,gap changes the finder. FRAME_MS is the time one picture takes on the phone. */
class SetS {
    private fun JsonObject.t(k: String) = this[k]!!.jsonPrimitive.content
    private fun photo(f: File): Picture { val i = ImageIO.read(f); return Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)) }

    @Test fun `write down what the app says`() {
        val dir = File(System.getenv("SET") ?: return); val frame = System.getenv("FRAME_MS")?.toLong() ?: 700L
        val setup = System.getenv("SETUP")?.takeIf { it.isNotBlank() }?.split(",")?.map { it.toFloat() }?.let { (side, ink, sure, spread, gap) -> Setup(side = side.toInt(), ink = ink, sure = sure, spread = spread, gap = gap) } ?: Setup()
        val models = File("../app/src/main/assets/models"); val out = File(dir, "facts.jsonl"); out.delete()
        val meta = dir.listFiles { f -> f.name.startsWith("packs_") }!!.sorted().flatMap { Json.parseToJsonElement(it.readText()).jsonArray.map { e -> e.jsonObject } }
        val said = ArrayList<JsonObject>(); val views = ArrayList<List<Triple<Page, Sight, File>>>()
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes(), setup).use { reader ->
            for (m in meta) {
                val n = "%03d".format(m.t("n").toInt()); val times = ArrayList<Long>()
                fun see(name: String): Pair<Page, Sight> { val p = photo(File(dir, "${n}_$name.jpg")); return reader.read(p, 60_000, Pick::cut).also { times += it.times.all } to look(p) }
                fun file(name: String) = File(dir, "${n}_$name.jpg")
                val shots = List(5) { see("$it") }
                fun tell(s: Step): JsonObject = buildJsonObject {
                    when (s) {
                        is Step.Done -> { put("answer", s.verdict.answer.name); put("id", s.verdict.best?.row?.id); put("points", s.verdict.best?.total ?: -99.0); put("ask", s.ask?.name); put("ms", s.ms); put("frames", s.frames); put("batch", s.pack.batches.firstOrNull()); put("exp", s.pack.exp) }
                        is Step.Tell -> { put("answer", "TELL"); put("hint", s.hint.name); put("points", -99.0); put("ms", s.ms) }
                        else -> put("answer", "GOING")
                    }
                }
                val first = Pick.fields(shots[0].first.lines); val single = Frames().apply { add(first) }; val v = Rule.decide(single.pack(), official.rows, single.eye)
                var now = 0L; fun scan(f: Frames = Frames()) = Scan(official.rows, f, clock = { now })
                var s = scan(); var step: Step = Step.Going; var i = 0
                while (step is Step.Going) { if (s.left <= 0) { step = s.end(); break }; now += frame; val (p, g) = shots[i++ % 5]; step = s.add(p, g) }
                val many = tell(step)
                // The next best look: the person does what the app asks for, at most twice, and shows that part closer.
                var looks = 0
                while (looks < 2) {
                    val near = step is Step.Done && step.verdict.answer == Answer.NEAR
                    if (!near && step !is Step.Tell) break
                    val ask = (step as? Step.Done)?.ask; if (near && ask == null) break
                    looks++; val (p, g) = see(if (ask == Ask.NAME) "name" else "stamp")
                    s = scan(s.frames); now += frame; step = s.add(p, g); if (step is Step.Going) { now += frame; step = s.add(p, g) }; if (step is Step.Going) step = s.end()
                }
                views += shots.mapIndexed { i, x -> Triple(x.first, x.second, file("$i")) } + see("stamp").let { Triple(it.first, it.second, file("stamp")) }; said += buildJsonObject {
                    for (k in listOf("n", "kind", "id", "batch", "exp", "worn", "split", "way", "product", "maker")) put(k, m[k]!!)
                    put("read", buildJsonArray { first.spots.forEach { add(it.code) } }); put("labelled", first.labelled); put("read_exp", first.exp); put("text", first.text)
                    put("one", buildJsonObject { put("answer", v.answer.name); put("id", v.best?.row?.id); put("points", v.best?.total ?: -99.0) })
                    put("many", many); put("look", JsonObject(tell(step) + ("looks" to JsonPrimitive(looks)))); put("read_ms", times.average())
                }
            }
        }
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes(), setup).use { reader ->
        // One live scan for all packs, one after the other, without a tap. Only a warning is closed by hand, as in the app.
        var t = 0L; val live = Live(official.rows, clock = { t })
        for ((m, view) in said zip views) {
            var stale = 0; var closer = 0; val steps = ArrayList<String>(); var first = -1L; val began = t; var now = Now(); val changes = ArrayList<String>()
            for (x in view) {
                t += frame; if (live.skips(x.second)) continue
                val page = if (live.closer) { closer++; t += frame / 2; reader.read(photo(x.third), 60_000, Pick::cut, live.lines, Live.SIDE) } else x.first // as the app does it
                now = live.add(page, x.second); val d = now.done
                val f = Pick.fields(page.lines); steps += "${f.spots.map { it.code + " %.2f".format(it.sure) }} ${if (f.labelled) "label" else "no label"} ${f.exp} ${Names.telling(f.text).take(12)} > ${d?.verdict?.answer} ${now.batch}"
                if (d != null) { val same = Codes.edits(Codes.fold(d.pack.batches.first()), Codes.fold(m.t("batch"))) <= 2
                    if (!same) stale++ else if (first < 0) first = t - began
                    val a = d.verdict.answer.name + if (same) "" else " of another pack"; if (changes.lastOrNull() != a) changes += a }
            }
            val d = now.done
            out.appendText(JsonObject(m + ("live" to buildJsonObject { put("answer", d?.verdict?.answer?.name ?: "NONE"); put("id", d?.verdict?.best?.row?.id); put("batch", now.batch); put("exp", now.exp); put("hint", now.hint?.name)
                put("stale", stale); put("closer", closer); if (stale > 1 || d == null) put("steps", steps.joinToString(" | ")); put("first_ms", first); put("changes", changes.joinToString(" > ")) })).toString() + "\n")
            if (live.warned) live.forget()
        }
        }
        println("${meta.size} packs written down in $out"); TimeUnit.MILLISECONDS.sleep(1)
    }
}
