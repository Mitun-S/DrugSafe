package drugsafe.brain

/** One medicine kept on the phone. [text] is the print that was read, so that the same pack can be checked again with every new list. */
class Kept(val name: String, val batch: String, val exp: String, val text: String, val added: String)

/** My medicines: checked again with each list, expiry, and the same ingredient in two packs. */
class Shelf(private val rows: List<Row>) {
    /** The same rule as for a scan. Nothing is remembered as "not listed": each new list is asked again. */
    fun check(k: Kept): Verdict = Rule.decide(Pack(listOf(k.batch), k.exp, k.text), rows)

    /** Ingredients are the words that official product names use often, without words for form, salt and strength. Nothing here is typed from memory except the spellings. */
    private val known get() = Medicine.of(rows).known
    fun ingredients(text: String): Set<String> = words(text).filter { it in known }.toSet()

    /** Packs that hold the same ingredient: ingredient, and the packs. Two packs of one medicine under one name are no surprise and are left out. */
    fun twice(all: List<Kept>): List<Pair<String, List<Kept>>> = all.flatMap { k -> ingredients(k.name + " " + k.text).map { it to k } }.groupBy({ it.first }, { it.second })
        .filter { (_, ks) -> ks.map { words(it.name).toSet() }.toSet().size > 1 }.map { it.key to it.value }.sortedBy { it.first }

    companion object {
        internal fun known(rows: List<Row>): Set<String> = rows.flatMap { r -> words(r.product).toSet() }.groupingBy { it }.eachCount().filter { (w, n) -> n >= 4 && w.length >= 6 && w !in PLAIN }.keys
        /** Over means: the month printed on the pack has passed. A medicine may be used until the end of that month. */
        fun over(exp: String, today: String) = exp.length == 7 && exp < today.take(7)
        private fun number(ym: String) = ym.substring(0, 4).toInt() * 12 + ym.substring(5, 7).toInt()
        fun soon(exp: String, today: String) = exp.length == 7 && !over(exp, today) && number(exp) - number(today) <= 2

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
}
