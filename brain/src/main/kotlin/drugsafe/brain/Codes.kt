package drugsafe.brain

/** Batch codes: how two of them compare. */
object Codes {
    private const val FROM = "OQDILSBZG"
    private const val TO = "000115826"

    /** Capitals and digits only. Leading zeros go, because the official portal drops them itself. */
    fun bare(s: String): String = strip(s) { it }

    /** The same, with letters that print and cameras confuse with digits turned into that digit. */
    fun fold(s: String): String = strip(s, ::alike)

    fun alike(c: Char): Char { val i = FROM.indexOf(c); return if (i < 0) c else TO[i] }

    private inline fun strip(s: String, turn: (Char) -> Char): String {
        val b = StringBuilder(s.length)
        for (ch in s) { val c = ch.uppercaseChar(); if (c in 'A'..'Z' || c in '0'..'9') b.append(turn(c)) }
        var i = 0
        while (i < b.length - 1 && b[i] == '0') i++
        return b.substring(i)
    }

    /** How many letters must change to turn one code into the other. 3 means "more than two". */
    fun edits(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        var prev = IntArray(b.length + 1) { it }; var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i; var low = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                if (cur[j] < low) low = cur[j]
            }
            if (low > 2) return 3
            val t = prev; prev = cur; cur = t
        }
        return minOf(prev[b.length], 3)
    }

    /** Places in [listed] that differ from [read], for the two lines on the answer. An O read as 0 counts only when nothing else differs. */
    fun differing(read: String, listed: String): List<Int> = places(read, listed, ::alike).ifEmpty { places(read, listed) { it } }

    private fun places(read: String, listed: String, turn: (Char) -> Char): List<Int> {
        fun keep(s: String) = s.uppercase().mapIndexedNotNull { i, c -> if (c in 'A'..'Z' || c in '0'..'9') turn(c) to i else null }
        val a = keep(read); val b = keep(listed)
        val d = Array(a.size + 1) { i -> IntArray(b.size + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.size) for (j in 1..b.size) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1].first == b[j - 1].first) 0 else 1)
        val out = ArrayList<Int>(); var i = a.size; var j = b.size
        while (j > 0) {
            val same = i > 0 && a[i - 1].first == b[j - 1].first
            if (i > 0 && d[i][j] == d[i - 1][j - 1] + if (same) 0 else 1) { if (!same) out += b[j - 1].second; i--; j-- }
            else if (d[i][j] == d[i][j - 1] + 1) { out += b[j - 1].second; j-- } else i--
        }
        return out.sorted()
    }
}

/** Medicine and maker names. */
object Names {
    private val short: Map<String, String> = Names::class.java.getResourceAsStream("/names.txt")!!.bufferedReader().useLines { l -> l.filter { it.isNotBlank() }.associate { it.substringBefore(' ') to it.substringAfter(' ') } }
    private val common = ("tablet tablets capsule capsules injection syrup suspension solution oral sodium hydrochloride acid with and for the usp prolonged release gastro " +
        "resistant dispersible film coated drops cream ointment gel powder infusion phosphate sulphate maleate citrate water sterile limited private pharma pharmaceutical " +
        "pharmaceuticals pharmaceutials healthcare laboratories labs lifesciences life sciences health care drugs industries india biotech under investigation mentioned " +
        "not applicable company products remedies medicines manufacturer manufactured").split(' ').toSet()
    private val dotted = Regex("\\b([a-z])\\.(?=[a-z]\\b)")
    private val gaps = Regex("[^a-z]+")

    /** Lower-case words, short names written out, sulf- spelt sulph-. */
    fun plain(s: String): List<String> = s.lowercase().replace(dotted, "$1").split(gaps).filter { it.isNotEmpty() }
        .map { w -> short[w] ?: (if (w.startsWith("sulf")) "sulph" + w.drop(4) else w).replace("ceph", "cef") }

    /** Only the words that tell one medicine or maker from another. */
    fun telling(s: String): List<String> = plain(s).filter { it.length >= 4 && it !in common }.distinct()

    /** Packs and bills cut long names short, so the start of a word counts, and one or two misread letters are forgiven. */
    fun same(seen: String, listed: String) = seen == listed || (seen.length >= 5 && listed.startsWith(seen)) ||
        (listed.length >= 5 && Codes.edits(seen, listed) <= if (listed.length >= 8) 2 else 1)
}
