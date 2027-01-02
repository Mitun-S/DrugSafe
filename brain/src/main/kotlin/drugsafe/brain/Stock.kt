package drugsafe.brain

/** One line of a shop's stock file. */
class Item(val name: String, val batch: String, val exp: String, val maker: String, val from: String, val quantity: String)
/** [over]: the expiry date has passed. [ban]: an order names this combination. */
class Found(val item: Item, val answer: Answer, val row: Row?, val over: Boolean = false, val ban: Ban? = null) {
    /** No batch stood in this line, so nobody knows whether it is listed. */ val unread get() = answer == Answer.UNREAD
}
class BadStock(val why: Why) : Exception(why.name) { enum class Why { TOO_BIG, NOT_TEXT, NO_BATCH_COLUMN, EMPTY } }

/** A shop's stock file against the lists, inside the phone. The file is only read: its text stays text, whatever it says. */
object Stock {
    private const val BYTES = 5_000_000; private const val LINES = 20_000; private const val CELL = 300
    private val names = mapOf( // how billing programs call their columns
        "batch" to listOf("batch", "batchno", "batchnumber", "bno", "lot", "lotno", "bn"), "name" to listOf("itemname", "item", "product", "productname", "medicine", "name", "description", "particulars", "brand"),
        "exp" to listOf("expiry", "exp", "expirydate", "expdate", "expdt"), "maker" to listOf("mfr", "maker", "manufacturer", "mfg", "company", "mfgby", "mfrname"), "from" to listOf("supplier", "vendor", "party", "distributor"),
        "quantity" to listOf("qty", "quantity", "stock", "closingstock", "balance"))

    fun read(file: ByteArray): List<Item> {
        if (file.size > BYTES) throw BadStock(BadStock.Why.TOO_BIG)
        if (file.any { it == 0.toByte() }) throw BadStock(BadStock.Why.NOT_TEXT) // an Excel or PDF file
        val rows = cells(file.decodeToString().removePrefix("\uFEFF"))
        val at = rows.take(10).indexOfFirst { r -> column(r, "batch") >= 0 }
        if (at < 0) throw BadStock(BadStock.Why.NO_BATCH_COLUMN)
        val cols = names.keys.associateWith { column(rows[at], it) }
        val items = rows.drop(at + 1).mapNotNull { r -> fun t(k: String) = r.getOrNull(cols.getValue(k))?.trim()?.take(CELL) ?: ""
            if (r.all { it.isBlank() }) null else Item(t("name"), t("batch"), day(t("exp")), t("maker"), t("from"), t("quantity")) }
        return items.ifEmpty { throw BadStock(BadStock.Why.EMPTY) }
    }

    private fun column(head: List<String>, what: String): Int { val h = head.map { it.lowercase().filter(Char::isLetterOrDigit) }; return names.getValue(what).firstNotNullOfOrNull { n -> h.indexOf(n).takeIf { it >= 0 } } ?: -1 }
    private val iso = Regex("^(20\\d\\d)[-/](0[1-9]|1[0-2])(?:[-/]\\d\\d)?(?:[ T].*)?$")
    /** "04/2027", "Apr-27" or "2027-04-30" as 2027-04. */
    fun day(s: String) = iso.find(s)?.let { "${it.groupValues[1]}-${it.groupValues[2]}" } ?: Pick.dates(s).firstOrNull() ?: ""

    /** Comma, semicolon or tab, with or without quotes. */
    private fun cells(s: String): List<List<String>> {
        val first = s.lineSequence().firstOrNull { it.isNotBlank() } ?: throw BadStock(BadStock.Why.EMPTY); val cut = listOf(',', ';', '\t').maxBy { c -> first.count { it == c } }
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val b = StringBuilder(); var quoted = false; var i = 0
        fun cell() { row.add(b.toString()); b.clear() }
        fun line() { cell(); out += row; row = ArrayList(); if (out.size > LINES) throw BadStock(BadStock.Why.TOO_BIG) }
        while (i < s.length) { val c = s[i++]
            when { quoted -> if (c != '"') b.append(c) else if (i < s.length && s[i] == '"') { b.append('"'); i++ } else quoted = false
                c == '"' && b.isBlank() -> { b.clear(); quoted = true }; c == cut -> cell(); c == '\n' -> line(); c != '\r' -> b.append(c) } }
        if (b.isNotEmpty() || row.isNotEmpty()) line()
        return out
    }

    /** Listed lines first, then those to look at again. [tell] hears how many lines are done. */
    fun check(items: List<Item>, rows: List<Row>, today: String = "", tell: (Int) -> Unit = {}): List<Found> = items.mapIndexed { i, it ->
        if (i % 50 == 0) tell(i); val v = Rule.decide(Pack(listOf(it.batch), it.exp, "${it.name} ${it.maker}"), rows); Found(it, v.answer, v.best?.row, today.isNotEmpty() && Shelf.over(it.exp, today), Ban.of(Composition.read(it.name))) }

    /** What goes back, for one supplier or for all: only facts of the list and of the shop's own file. A person reads it and sends it. */
    fun note(found: List<Found>): String = found.filter { it.answer == Answer.MATCH }.groupBy { it.item.from }.entries.sortedBy { it.key }.map { (from, all) ->
        (if (from.isEmpty()) "" else "To: $from\n") + "These batches are on the official failed-batch lists of India. Please take them back.\n" + all.joinToString("\n") { f ->
            "- ${f.item.name}, batch ${f.item.batch}, ${if (f.item.quantity.isEmpty()) "" else "quantity ${f.item.quantity}, "}list of ${f.row!!.months.last()}: ${f.row.batch}, ${f.row.reason}" } }.joinToString("\n\n")
}
