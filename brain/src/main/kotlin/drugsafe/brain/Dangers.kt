package drugsafe.brain

import kotlinx.serialization.json.*

/** The official page that a warning comes from, and the day it was read. */
class Source(val name: String, val url: String, val read: String = "")

/** What can be wrong with a pack at home. SOON is only a reminder. */
enum class Danger { FAILED, EXPIRED, UNSURE, BANNED, CHILD, PAIR, TWICE, SOON }
/** What to do with the pack. NOTHING means that nothing was found. It does not mean that the medicine is good. */
enum class Todo { NO, ASK, NOTHING }

/** One warning. [what] is the ingredient or the order it is about, [other] the other pack, [age] the age in the rule for children. [strict] is false when the page only says "some medicines". */
class Warning(val danger: Danger, val source: Source, val row: Row? = null, val what: String = "", val other: Kept? = null, val age: Int = 0, val strict: Boolean = true) {
    /** The line of the list for [other], when that pack is listed. So it has the same name here as on its own card. */
    var otherRow: Row? = null; internal set
    val todo get() = when (danger) { Danger.FAILED, Danger.EXPIRED -> Todo.NO; Danger.SOON -> Todo.NOTHING; else -> Todo.ASK }
    internal val id get() = "$danger $what ${row?.id} ${other?.id}"
}

/** One pack of the box, what the lists say about it today, and all its warnings, the worst first. */
class Checked(val kept: Kept, val verdict: Verdict, val warnings: List<Warning>) { val todo get() = warnings.minOfOrNull { it.todo } ?: Todo.NOTHING }

/** An order that names a combination. */
class Ban(val order: String, val date: String, val text: String, internal val raw: List<String>, private val form: String, private val strengths: List<List<Double>>) {
    val names: List<String> = raw.map(Substance::key)
    internal fun amount(i: Int): String? = strengths.firstOrNull()?.get(i)?.let { if (it == it.toInt().toDouble()) "${it.toInt()}" else "$it" }
    /** All ingredients are the same, none more and none less. If the order names a form or strengths, these must be read and be the same too. */
    private fun fits(c: Contents): Boolean = c.parts.map { it.name }.toSet() == names.toSet() && (form.isEmpty() || form == c.form) &&
        (strengths.isEmpty() || strengths.any { s -> names.indices.all { i -> c.parts.first { it.name == names[i] }.amount.removeSuffix(" mg").removeSuffix("%").toDoubleOrNull() == s[i] } })

    companion object {
        private val j by lazy { Json.parseToJsonElement(drugsafe.reader.textOf("bans.json")).jsonObject }
        val source by lazy { j["source"]!!.jsonObject.let { Source(it["name"]!!.jsonPrimitive.content, it["url"]!!.jsonPrimitive.content) } }
        val all: List<Ban> by lazy { j["bans"]!!.jsonArray.map { e -> val o = e.jsonObject; fun t(k: String) = o[k]?.jsonPrimitive?.content ?: ""
            Ban(t("order"), t("date"), t("text"), o["parts"]!!.jsonArray.map { it.jsonPrimitive.content }, t("form"), o["strengths"]?.jsonArray?.map { s -> s.jsonArray.map { it.jsonPrimitive.double } } ?: emptyList()) } }
        /** Silent when something on the pack was not understood. */
        fun of(c: Contents): Ban? = if (c.whole && c.parts.size > 1) all.firstOrNull { it.fits(c) } else null
    }
}

/** The medicine box of a family: every pack against every rule. No model and no guess: a rule speaks only about what was read, and every warning has its official page. */
class Box(private val rows: List<Row>) {
    private val byId by lazy { rows.associateBy { it.id } }

    /** [child]: a child under 16 lives here, the highest age in the rules. Not answered yet counts as yes. */
    fun check(all: List<Kept>, today: String, child: Boolean? = null): List<Checked> {
        val done = all.map { k -> val v = verdict(k); val w = LinkedHashMap<String, Warning>()
            // What the camera read still counts after an edit: an edit can add a warning, and it never takes one away.
            for (x in k.all) for (y in alone(x, if (x === k) v else verdict(x), today, child != false) + all.filter { it !== k }.flatMap { o -> o.all.flatMap { together(x, it, o) } }) w.getOrPut(y.id) { y }
            if (w.values.any { it.danger == Danger.FAILED }) w.entries.removeAll { it.value.danger == Danger.UNSURE }; if (w.values.any { it.danger == Danger.EXPIRED }) w.entries.removeAll { it.value.danger == Danger.SOON }
            Checked(k, v, w.values.sortedBy { it.danger.ordinal }) }
        val listed = done.flatMap { c -> val r = c.warnings.firstOrNull { it.danger == Danger.FAILED }?.row; c.kept.all.map { it to r } }.toMap()
        for (c in done) for (w in c.warnings) w.other?.let { w.otherRow = listed[it] }
        return done.sortedWith(compareBy({ it.todo.ordinal }, { it.warnings.firstOrNull()?.danger?.ordinal ?: 99 }, { it.kept.name.lowercase() }))
    }

    /** The lists of today, asked again each time. What the camera said with its picture stays when it was the stronger word. */
    private fun verdict(k: Kept): Verdict { val now = Rule.decide(Pack(listOf(k.batch), k.exp, "${k.name} ${k.text}".trim(), k.contents), rows); val said = k.said ?: return now
        if (now.answer == Answer.MATCH || now.answer == said || said == Answer.NOT_LISTED) return now
        val r = byId[k.row] ?: now.best?.row ?: return now
        return Verdict(said, Scored(r, k.batch, Code.EXACT, Date.MISSING, Word.MISSING, Word.MISSING, 0.0, 0.0, 0.0, 0.0)) }

    private fun alone(k: Kept, v: Verdict, today: String, child: Boolean): List<Warning> { val out = ArrayList<Warning>()
        if (v.answer == Answer.MATCH) out += Warning(Danger.FAILED, source("list"), v.best?.row) else if (v.answer == Answer.NEAR) out += Warning(Danger.UNSURE, source("list"), v.best?.row)
        if (Shelf.over(k.exp, today)) out += Warning(Danger.EXPIRED, source("fda_expired")) else if (Shelf.soon(k.exp, today)) out += Warning(Danger.SOON, source("fda_expired"))
        Ban.of(k.contents)?.let { out += Warning(Danger.BANNED, Ban.source, what = "${it.order}, ${it.date}") }
        if (child) { val has = k.contents.parts.map { it.name }.toSet(); val fit = rules.filter { r -> r.all.isNotEmpty() && has.containsAll(r.all) || r.any.any { it in has } }
            // An order that names the combination, and of the other pages the one with the highest age. A page that only says "some medicines" counts when there is no other.
            for (r in fit.filter { it.all.isNotEmpty() } + listOfNotNull(fit.filter { it.all.isEmpty() }.maxWithOrNull(compareBy({ it.strict }, { it.age })))) out += Warning(Danger.CHILD, r.source, what = r.all.ifEmpty { r.any.filter { it in has } }.joinToString(" + "), age = r.age, strict = r.strict) }
        return out }

    private fun together(a: Kept, b: Kept, shown: Kept): List<Warning> { val x = a.contents.names; val y = b.contents.names; val out = ArrayList<Warning>()
        for (p in pairs) { if (p.a in x && y.containsAll(p.b)) out += Warning(Danger.PAIR, p.source, what = p.a + " + " + p.b.joinToString(", "), other = shown) else if (p.a in y && x.containsAll(p.b)) out += Warning(Danger.PAIR, p.source, what = p.a + " + " + p.b.joinToString(", "), other = shown) }
        if (!Shelf.sameProduct(a, b)) for (n in x.intersect(y)) out += Warning(Danger.TWICE, source(same[n] ?: same.getValue("other")), what = n, other = shown)
        return out }

    private class Pair2(val a: String, val b: Set<String>, val source: Source)
    private class Young(val all: List<String>, val any: List<String>, val age: Int, val strict: Boolean, val source: Source)
    companion object {
        private val j by lazy { Json.parseToJsonElement(drugsafe.reader.textOf("dangers.json")).jsonObject }
        private fun JsonElement.t(k: String) = jsonObject[k]!!.jsonPrimitive.content
        fun source(id: String) = j["sources"]!!.jsonObject.getValue(id).let { Source(it.t("name"), it.t("url"), it.t("read")) }
        private val pairs by lazy { j["pairs"]!!.jsonArray.map { e -> Pair2(Substance.key(e.t("a")), e.t("b").split(" + ").map(Substance::key).toSet(), source(e.t("source"))) } }
        private val rules by lazy { j["child"]!!.jsonArray.map { e -> fun l(k: String) = e.jsonObject[k]?.jsonArray?.map { Substance.key(it.jsonPrimitive.content) } ?: emptyList()
            Young(l("all"), l("any"), e.t("age").toInt(), e.jsonObject["ask"] == null, source(e.t("source"))) } }
        private val same by lazy { j["same"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content } }
        /** Every ingredient that a rule names, for the test: a rule about a name that the reader does not know would never speak. */
        internal val ruled by lazy { (pairs.flatMap { it.b + it.a } + rules.flatMap { it.all + it.any }).toSet() }
        internal val sources by lazy { j["sources"]!!.jsonObject.keys.map(::source) + Ban.source }
    }
}
