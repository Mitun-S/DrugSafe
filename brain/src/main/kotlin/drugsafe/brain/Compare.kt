package drugsafe.brain

/** Two codes under each other, letter by letter: SR-13 and SR-73. A gap is null. */
object Compare {
    fun lines(pack: String, list: String): List<Pair<Char?, Char?>> {
        val a = pack.uppercase().trim(); val b = list.uppercase().trim()
        val cost = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) cost[i][j] = minOf(cost[i - 1][j] + 1, cost[i][j - 1] + 1, cost[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        val out = ArrayList<Pair<Char?, Char?>>(); var i = a.length; var j = b.length
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && cost[i][j] == cost[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1) out += a[--i] to b[--j]
            else if (i > 0 && cost[i][j] == cost[i - 1][j] + 1) out += a[--i] to null
            else out += null to b[--j]
        }
        return out.reversed()
    }
    /** Dashes and spaces are not a difference that counts. */
    fun differs(p: Pair<Char?, Char?>) = p.first != p.second && (p.first?.isLetterOrDigit() == true || p.second?.isLetterOrDigit() == true)
}
