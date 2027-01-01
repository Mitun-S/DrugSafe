package drugsafe.brain

/** Is a medicine in view at all? A biscuit has a batch and an expiry too, and a book is full of numbers.
 *  Found on a phone: the scan said "Near match" for any object. So nothing is said before the print shows a sign of a medicine. */
class Medicine private constructor(private val rows: List<Row>) {
    /** Ingredients, as the official lists write them. */
    val known: Set<String> by lazy(LazyThreadSafetyMode.NONE) { Shelf.known(rows) }

    /** One strong sign is enough: an ingredient, a form, "each tablet contains", the words that the law puts on medicines. Weak ones, like "mg", stand on food as well: three are needed, and none of them counts beside a food table. */
    fun sign(text: String): Boolean {
        val words = Shelf.words(text)
        if (words.any { it in known && it !in EATEN || it in FORMS || it.length >= 7 && FORMS.any { f -> f.length >= 7 && Codes.edits(it, f) <= 1 } }) return true
        val s = text.uppercase()
        return LAW.containsMatchIn(s) || !FOOD.containsMatchIn(s) && WEAK.count { it.containsMatchIn(s) } >= 3
    }

    companion object {
        private val FORMS = "tablets tablet capsules capsule injection ointment suspension linctus expectorant inhaler suppository physician pharmacist prescription practitioner medicine medicament medicinal dosage".split(' ').toSet()
        private val EATEN = "caffeine sucrose sorbitol biotin inositol niacinamide nicotinamide thiamine pyridoxine glycerin menthol iodine paraffin carnitine lycopene electrolytes rehydration ascorbic cyanocobalamin salicylic diastase pepsin magnesia".split(' ').toSet()
        private val LAW = Regex("SCHEDULE\\s*[HGX]1?\\b|EACH\\s.{0,40}\\bCONTAINS?\\b.{0,80}\\b(?:I\\.?P|B\\.?P|U\\.?S\\.?P)\\b")
        private val WEAK = listOf("REACH OF CHILDREN", "\\d\\s?M[CG]?G\\b", "\\b(?:I\\.P\\.?|B\\.P\\.?|U\\.?S\\.?P\\.?|IP)(?![A-Z])", "\\bSYRUP\\b", "\\bDROPS?\\b", "\\bCREAM\\b|\\bGEL\\b", "\\bM[FL][GD]?\\.?\\s?LIC", "\\bDOSE\\b", "EACH\\s", "PROTECT(?:ED)? FROM", "\\b\\d+\\s?X\\s?\\d+\\b|\\b10\\s?'?S\\b").map(::Regex)
        private val FOOD = Regex("FSSAI|NUTRITION|KCAL|PROTEIN|CARBOHYDRATE|CALORIES|SERVING|INGREDIENTS")

        private var last: Medicine? = null
        /** The words are counted once for each list. */
        fun of(rows: List<Row>): Medicine = last?.takeIf { it.rows === rows } ?: Medicine(rows).also { last = it }
    }
}
