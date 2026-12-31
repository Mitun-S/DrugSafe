package drugsafe.brain

import java.io.File
import kotlinx.serialization.json.*
import kotlin.test.*

/** For each pack: the answer when only the rule asks and no limit does, and the row with most points. So `proof/match.py` can try a limit without asking again.
 *  The app's own rule answers the packs of `python -m proof.match make`: with the points in use, and with those that Splink learned. */
class MatchTest {
    @Test fun `the rule answers the made packs`() {
        val work = File("../data/out/match"); if (!File(work, "cases.json").exists()) return println("no packs here: run python -m proof.match make first")
        val sets = Json.parseToJsonElement(File(work, "cases.json").readText()).jsonObject
        val out = buildJsonObject {
            for ((name, q) in listOf("old" to Points.learned, "Splink" to Points.read(File(work, "weights.json").readText()))) put(name, buildJsonObject {
                val p = Points(q.code, q.exp, q.maker, q.name, q.common, q.match, 1e9)
                for ((set, packs) in sets) put(set, buildJsonObject {
                    val by = HashMap<String, List<Row>>()
                    val got = packs.jsonArray.toList().parallelStream().map { e -> val c = e.jsonObject; fun t(k: String) = c.getValue(k).jsonPrimitive.content
                        val rows = synchronized(by) { by.getOrPut(t("upto")) { official.rows.filter { r -> r.months.first() <= t("upto") }.onEach { it.makerWords; it.nameWords; it.brandWords } } }
                        val pack = Pack(listOf(t("batch")), t("exp"), t("text"))
                        val v = Rule.decide(pack, rows, p = p); val top = Rule.rank(pack, rows, p).firstOrNull()
                        buildJsonArray { add(v.answer.name); add(v.best?.row?.fold ?: ""); add(top?.total ?: -99.0); add(top?.row?.fold ?: "") } }.toList()
                    got.forEachIndexed { i, g -> put("$i", g) }
                })
            })
        }
        File(work, "ours.json").writeText(out.toString())
    }
}
