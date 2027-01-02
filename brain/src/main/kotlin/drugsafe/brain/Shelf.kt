package drugsafe.brain

/** One medicine kept on the phone. [text] is the print that was read, so that the same pack can be checked again with every new list. */
class Kept(val name: String, val batch: String, val exp: String, val text: String, val added: String,
           /** The ingredients. Without the composition of the pack only names that stand in the text count. */ val contents: Contents = Composition.read("$name $text").let { c -> Contents(c.parts.map { Part(it.name) }, false, c.form) },
           /** What the camera said, and the row of the list it meant. */ val said: Answer? = null, val row: String = "",
           /** What the camera read, when a person has changed it since. */ val seen: Kept? = null) {
    internal val id get() = "$batch $exp $name $added ${contents.names}"
    /** What stands here now, and before that what the camera read. */
    internal val all: List<Kept> get() = generateSequence(this) { it.seen }.toList()
    /** A person corrects the pack. The camera's own reading stays beside it, with every warning it gave. */
    fun edit(name: String = this.name, batch: String = this.batch, exp: String = this.exp, contents: Contents = this.contents) = Kept(name, batch, exp, text, added, contents, said, row, seen ?: this)
}

/** Dates and words for My medicines. The checks themselves are in [Box]. */
object Shelf {
    /** The same pack, seen again: the batch is the same, the expiry does not differ, and nothing says that it is another medicine. Two makers can use one batch number. */
    fun samePack(a: Kept, b: Kept): Boolean { val x = Codes.fold(a.batch)
        return x == Codes.fold(b.batch) && (a.exp == b.exp || a.exp.isEmpty() || b.exp.isEmpty()) && !other(a, b) && (x.isNotEmpty() || a.name.isNotEmpty() && a.name.equals(b.name, true)) }
    /** Surely two medicines: the ingredients of both are known and none is the same. On a bill there is only a name, so then the names have to differ. */
    private fun other(a: Kept, b: Kept): Boolean { val x = a.contents.names; val y = b.contents.names; if (x.isNotEmpty() && y.isNotEmpty()) return x.none { it in y }
        if (a.text.isNotEmpty() && b.text.isNotEmpty()) return false
        val p = Names.telling("${a.name} ${a.text}"); val q = Names.telling("${b.name} ${b.text}")
        return if (p.isEmpty() || q.isEmpty()) a.text.isEmpty() && b.text.isEmpty() && !a.name.equals(b.name, true) else p.none { w -> q.any { Names.same(w, it) || Names.same(it, w) } } }

    /** Two strips of one medicine are no "same ingredient twice": the same ingredients in the same strength, and the print is mostly the same as well. */
    fun sameProduct(a: Kept, b: Kept): Boolean {
        if (samePack(a, b)) return true
        fun set(k: Kept) = k.contents.parts.map { it.name }.toSet()
        fun own(k: Kept) = Names.telling(k.text.ifEmpty { k.name }).filter { w -> !Substance.known(w) && w !in PLAIN }
        if (set(a) != set(b)) return false
        if (a.contents.parts.any { p -> p.amount.isNotEmpty() && b.contents.parts.any { it.name == p.name && it.amount.isNotEmpty() && it.amount != p.amount } }) return false
        val x = own(a); val y = own(b); if (x.isEmpty() || y.isEmpty()) return a.name.isNotEmpty() && a.name.equals(b.name, true)
        return x.count { w -> y.any { Names.same(w, it) } } * 2 >= minOf(x.size, y.size).coerceAtLeast(2)
    }

    internal fun known(rows: List<Row>): Set<String> = rows.flatMap { r -> words(r.product).toSet() }.groupingBy { it }.eachCount().filter { (w, n) -> n >= 4 && w.length >= 6 && w !in PLAIN }.keys
    /** Anything else is no expiry, wherever it came from. */
    private val MONTH = Regex("20\\d\\d-(?:0[1-9]|1[0-2])")
    /** Over means: the month printed on the pack has passed. A medicine may be used until the end of that month. */
    fun over(exp: String, today: String) = MONTH.matches(exp) && exp < today.take(7)
    /** The day of the next reminder: the 25th. By then the list of the month before is out. */
    fun remind(today: String): String { val n = number(today) + if (today.drop(8).toInt() < 25) 0 else 1; return "${(n - 1) / 12}-${((n - 1) % 12 + 1).toString().padStart(2, '0')}-25" }
    /** How many months the list is behind today. */
    fun months(list: String, today: String) = if (list.length < 7) 0 else number(today) - number(list)
    private fun number(ym: String) = ym.substring(0, 4).toInt() * 12 + ym.substring(5, 7).toInt()
    fun soon(exp: String, today: String) = MONTH.matches(exp) && !over(exp, today) && number(exp) - number(today) <= 2

    private val SPELL = mapOf("acetaminophen" to "paracetamol", "pcm" to "paracetamol", "amoxycillin" to "amoxicillin", "cetrizine" to "cetirizine", "levocetrizine" to "levocetirizine", "gentamycin" to "gentamicin",
        "guaifenesin" to "guaiphenesin", "chlorphenamine" to "chlorpheniramine", "albuterol" to "salbutamol", "mecobalamin" to "methylcobalamin", "cholecalciferol" to "colecalciferol", "frusemide" to "furosemide", "clavulanic" to "clavulanate",
        "glimepride" to "glimepiride", "glimpiride" to "glimepiride", "paraceatamol" to "paracetamol", "paracetamo" to "paracetamol", "rabeprazol" to "rabeprazole", "valporate" to "valproate", "valproic" to "valproate", "guaiphensin" to "guaiphenesin")
    private val PLAIN = ("tablet tablets capsule capsules injection syrup suspension ointment solution cream drops powder lotion eye ear oral dispersible extended release prolonged sustained modified enteric gastro resistant coated film chewable " +
        "hydrochloride hydrobromide sodium potassium calcium magnesium phosphate sulphate sulfate maleate tartrate besylate acetate citrate chloride carbonate hydroxide trihydrate dihydrate monohydrate disodium mesylate fumarate succinate " +
        "nitrate gluconate oxide acid diluted dilute strength sterile water infusion intravenous paediatric pediatric combination release liquid absorbent cotton surgical gloves bandage gauze rubber roller elastic " +
        "vitamin complex compound antacid flavour flavoured sugar orange medicated mouth washing tincture purified dextrose glucose saline lactate compound pellets granules inhalation respirator softgel gelatin delayed uncoated " +
        "single double cough expectorant multivitamin mineral minerals syringe needle needles disposable hypodermic catheter cannula benzoate linctus alkaline aqueous spirit examination " +
        "acetonide acetyl aemcal albekal aluminium ammonium anhydrous ascorbate ashialben aspartate axetil beauty bicarbonate bitartrate calxia carboxymaltose caspules chymoral clavam colour concentrate controlled dialysis diethylamine " +
        "dihydrochloride disinfectant disintegrating dissolving eldervit extract folate fungal glycol golden granule hexachloride hospital hydrochlori hydrogen jkmscl junior kwikpen lactic lipoic liposomal lipstick medoxomil mehandi methyl " +
        "monopropylen mounjaro multiple natural nebuliser ophthalmic opthalmic orally orotate pantothenate pebammyl peritoneal peroxide picolinate propionate propylene proxetil released ringer ringers rolled rosuvas sachet salicylate " +
        "sanitizer sencal shampoo spores stearate sterilized sublingual supply tables tabletsip tonzee urimax valerate veterinary vitamins wellmox ferric ferrous bacillus chromium selenium linseed aloevera benzene benzyl formaldehyde").split(' ').toSet()
    internal fun words(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.length > 2 }.map { SPELL[it] ?: it.replace(Regex("^sulf"), "sulph").replace(Regex("^ceph"), "cef") }
}
