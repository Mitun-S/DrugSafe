package drugsafe.brain

import kotlinx.serialization.json.*

/** One sentence with the official page it comes from. */
class Fact(val id: String, val en: String, val source: String, private val other: Map<String, String> = emptyMap()) {
    /** The draft translation, or null: then only the official sentence is shown. */
    fun draft(language: String): String? = other[language]
}
class Call(val number: String, val source: String)

/** What to do after a listed medicine was taken. Only sentences from official pages, chosen by the reason in the list. No dose, no diagnosis. */
class Care(val now: Boolean, val say: Fact, val signs: List<Fact>) {
    companion object {
        private val j by lazy { Json.parseToJsonElement(Care::class.java.getResourceAsStream("/care.json")!!.bufferedReader().use { it.readText() }).jsonObject }
        private fun JsonElement.t(k: String) = jsonObject[k]!!.jsonPrimitive.content
        private fun fact(e: JsonElement) = Fact(e.t("id"), e.t("en"), e.t("source"), LANGUAGES.associateWith { e.t(it) })

        /** Languages with draft translations beside English. */
        val LANGUAGES = listOf("ta", "hi")
        val sources: Map<String, String> by lazy { j["sources"]!!.jsonObject.mapValues { it.value.t("name") } }
        fun page(source: String) = j["sources"]!!.jsonObject[source]!!.t("url")
        fun call(what: String) = j["calls"]!!.jsonObject[what]!!.let { Call(it.t("number"), it.t("source")) }
        val always: List<Fact> by lazy { j["always"]!!.jsonArray.map(::fact) }
        val groups: Set<String> by lazy { j["of"]!!.jsonObject.keys }

        /** [group] is the kind of fault of the list row. An unknown kind gets the general advice. */
        fun of(group: String): Care {
            val g = j["groups"]!!.jsonObject.getValue(j["of"]!!.jsonObject[group]?.jsonPrimitive?.content ?: "unknown").jsonObject
            return Care(g["now"]!!.jsonPrimitive.boolean, fact(g["say"]!!), g["signs"]!!.jsonArray.map(::fact))
        }
        /** Every sentence, for the test and for the translations. */
        val all: List<Fact> by lazy { always + j["groups"]!!.jsonObject.values.flatMap { g -> listOf(fact(g.jsonObject["say"]!!)) + g.jsonObject["signs"]!!.jsonArray.map(::fact) } }

        /** The card for the doctor: what the pack and the list say. Nothing here is a guess. */
        fun card(row: Row, taken: String, who: String = ""): List<Pair<String, String>> = listOf(
            "Medicine" to listOf(row.brand, row.product).filter { it.isNotEmpty() }.distinct().joinToString(", "), "Batch" to row.batch, "Expiry" to row.exp, "Maker" to row.maker,
            "Official result" to row.reason, "Tested by" to row.lab, "Official list" to row.months.last(), "Taken" to taken, "By" to who).filter { it.second.isNotBlank() }
    }
}
