package drugsafe.brain

/** Finds lines of the official lists by batch, medicine or maker. It shows what the list says and never gives an answer about a pack: a typed code alone is not enough for that. */
class Search(private val rows: List<Row>) {
    private class Line(val row: Row, val words: String)
    private val lines by lazy { rows.sortedByDescending { it.months.last() }.map { Line(it, " " + (it.brand + " " + it.product + " " + it.maker).lowercase().replace(Regex("[^a-z0-9]+"), " ")) } }

    fun month(ym: String): List<Row> = lines.filter { it.row.months.last() == ym }.map { it.row }

    /** The same batch first, then batches that begin with the letters, then those that hold them, then names. O and 0 and other letters that look alike count as the same. */
    fun find(typed: String, most: Int = 100): List<Row> {
        val code = Codes.fold(typed); val words = typed.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        if (code.length < 2 || words.isEmpty()) return emptyList()
        val number = typed.any(Char::isDigit)
        return lines.mapNotNull { l ->
            val f = l.row.fold
            val place = when { f == code -> 0; number && code.length >= 3 && f.startsWith(code) -> 1; number && code.length >= 4 && code in f -> 2; words.all { " $it" in l.words } -> 3; else -> return@mapNotNull null }
            place to l.row
        }.let { all -> if (number && all.any { it.first < 3 }) all.filter { it.first < 3 } else all }.sortedBy { it.first }.take(most).map { it.second }
    }
}
