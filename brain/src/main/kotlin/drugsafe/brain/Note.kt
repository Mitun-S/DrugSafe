package drugsafe.brain

/** What a person shows to the shop or to the pharmacist, or sends. Only facts from the pack, the list and the rules. The app itself sends nothing. */
object Note {
    /** The name as the pack or the list says it. */
    fun name(k: Kept, row: Row? = null) = k.name.ifEmpty { row?.let { it.brand.ifEmpty { it.product.substringBefore(" (") } } ?: k.contents.parts.joinToString(", ") { "${it.name.replaceFirstChar(Char::uppercase)} ${it.amount}".trim() }.ifEmpty { "Name not read" } }

    fun shop(k: Kept, r: Row): List<Pair<String, String>> = listOf("Medicine" to name(k, r), "Batch on the pack" to k.batch, "Expiry on the pack" to day(k.exp), "Batch on the official list" to r.batch, "List of" to day(r.months.last()), "Medicine on the list" to r.product, "Maker on the list" to r.maker, "Failed for" to r.reason, "Tested by" to r.lab).filter { it.second.isNotEmpty() }

    /** One warning as a pharmacist reads it. */
    fun line(w: Warning, others: String = w.other?.let { name(it, w.otherRow) } ?: ""): String = when (w.danger) {
        Danger.FAILED -> "Batch is on the official failed-batch list of ${day(w.row!!.months.last())}: ${w.row.reason}"; Danger.UNSURE -> "Batch is almost the same as ${w.row?.batch} on the failed-batch list. Please compare."; Danger.EXPIRED -> "Expired"; Danger.SOON -> "Expires soon"
        Danger.BANNED -> "Order ${w.what} names this combination"; Danger.CHILD -> "${if (w.strict) "" else "Some of these: "}not for children under ${w.age}: ${w.what}"; Danger.PAIR -> "Taken together? ${w.what}, see $others"; Danger.TWICE -> "${w.what.replaceFirstChar(Char::uppercase)} is also in $others" } + " (${w.source.name})"

    /** All packs of the box, because a pharmacist has to know all of them, and beside each what was found. */
    fun box(all: List<Checked>): List<Pair<String, List<String>>> = all.map { c -> val k = c.kept; name(k, c.warnings.firstOrNull { it.danger == Danger.FAILED }?.row) to
        listOf("Batch ${k.batch}" + (if (k.exp.isEmpty()) "" else ", expiry ${day(k.exp)}"), if (k.contents.parts.isEmpty()) "Ingredients not read" else "Contains " + k.contents.parts.joinToString(", ") { "${it.name} ${it.amount}".trim() } + if (k.contents.whole) "" else ". More may stand on the pack") + c.warnings.groupBy { "${it.danger} ${it.what}" }.values.map { same -> line(same[0], same.mapNotNull { x -> x.other?.let { name(it, x.otherRow) } }.distinct().joinToString("; ")) } }

    /** Every page that a line comes from, once, with the day it was read. */
    fun sources(all: List<Checked>): List<String> = all.flatMap { it.warnings }.map { it.source }.distinctBy { it.url }.map { "${it.name}${if (it.read.isEmpty()) "" else ", read on ${it.read}"}: ${it.url}" }

    /** 2027-04 as it stands on a pack: 04/2027. */
    private fun day(ym: String) = if (ym.length == 7) ym.drop(5) + "/" + ym.take(4) else ym
    fun text(lines: List<Pair<String, String>>) = "This batch is on an official failed-batch list of India.\n" + lines.joinToString("\n") { "${it.first}: ${it.second}" }
    fun text(all: List<Checked>, month: String) = "Medicines at home, checked with the official lists up to ${day(month)}.\n\n" + box(all).joinToString("\n\n") { (n, l) -> n + l.joinToString("") { "\n- $it" } } + sources(all).joinToString("") { "\n$it" }.let { if (it.isEmpty()) "" else "\n\nFrom:$it" }
}
