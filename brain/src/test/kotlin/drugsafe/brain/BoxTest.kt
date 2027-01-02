package drugsafe.brain

import java.io.File
import kotlin.random.Random
import kotlin.test.*

/** What is in a medicine, and what a whole box of them says. Every pack here is made up, except the listed rows and the orders. */
class BoxTest {
    private val rows by lazy { official.rows }; private val today = "2027-01-02"
    private fun read(s: String) = Composition.read(s)
    private fun show(c: Contents) = c.parts.joinToString("; ") { (it.name + " " + it.amount).trim() } + if (c.whole) " whole" else ""
    @Test fun `the card says when more may stand on the pack`() {
        fun card(text: String) = Note.text(box(pack(text)), "2026-11")
        assertTrue("More may stand on the pack" in card("Each tablet contains Cetirizine HCl 5 mg, Zorbexin 20 mg")); assertFalse("More may stand on the pack" in card("Each tablet contains Cetirizine HCl 5 mg Excipients")) }
    @Test fun `what a person typed is kept as it is`() = assertEquals("paracetamol 500 mg; caffeine whole", show(Composition.read("contains Paracetamol 500 mg, Caffeine", typed = true)))
    private var nr = 0
    private fun pack(text: String, batch: String = "QZX9%04d".format(nr++), exp: String = "2028-09", said: Answer? = null, row: String = "") = Gathered().let { g -> g.add(text); Kept("", batch, exp, text, today, g.now(), said, row) }
    private fun box(vararg k: Kept, child: Boolean? = false) = Box(rows).check(k.toList(), today, child)
    private fun List<Checked>.of(k: Kept) = first { it.kept === k }
    private fun Checked.dangers() = warnings.map { it.danger }

    @Test fun `ingredients and strength from the composition`() {
        for ((print, said) in listOf(
            "Each film coated tablet contains: Paracetamol IP 500 mg, Ibuprofen IP 400 mg Excipients q.s. Colour: Titanium Dioxide" to "paracetamol 500 mg; ibuprofen 400 mg whole",
            "DOLO 650 Paracetamol Tablets IP 650 mg" to "paracetamol 650 mg whole",
            "Each uncoated tablet contains Acetaminophen I.P. 325mg Tramadol Hydrochloride I.P. 37.5mg" to "paracetamol 325 mg; tramadol 37.5 mg whole",
            "Amoxycillin and Potassium Clavulanate Tablets IP 625 mg Each film coated tablet contains: Amoxycillin Trihydrate IP eq. to Amoxycillin 500 mg Potassium Clavulanate Diluted IP eq. to Clavulanic Acid 125 mg" to "amoxicillin 500 mg; clavulanate 125 mg",
            "Each 5 ml contains: Chlorpheniramine Maleate IP 2 mg Phenylephrine Hydrochloride IP 5 mg Syrup" to "chlorpheniramine 2 mg; phenylephrine 5 mg whole",
            "COLDRIF Syrup (Paracetamol, Phenylephrine Hydrochloride, Chlorpheniramine Maleate Syrup)" to "paracetamol; phenylephrine; chlorpheniramine whole",
            "Each tablet contains Cetirizine HCl 5 mg, Zorbexin 20 mg, Phenylephrine HCl 10 mg" to "cetirizine 5 mg; phenylephrine 10 mg",
            "Each tablet contains: Cetirizine Hydrochloride IP 5 mg, Paracetamol IP 325 mg, Phenylephrine Hydrochloride IP 5 mg B.No. XCW60219 MFD. 02/2026 EXP. 01/2029 M.R.P. Rs. 96.50 Manufactured by: Example" to "cetirizine 5 mg; paracetamol 325 mg; phenylephrine 5 mg whole",
            "Each capsule contains Omeprazole IP 20 mg Lot QK20417 Mkt. by Example Labs" to "omeprazole 20 mg whole",
            "Each tablet contains Paracetamol IP Zorbexin 20 mg Caffeine 30 mg" to "paracetamol; caffeine", // whose 20 mg is it
            "Each tablet contains Paracetamol IP Caffeine IP 325 mg Cetirizine IP 30 mg 5 mg Excipients" to "paracetamol; caffeine; cetirizine", // a column that slipped by one row
            "Xyzolam, Paracetamol and Caffeine Tablets" to "paracetamol; caffeine", "Vitamin D3 Capsules each softgel capsule contains Cholecalciferol IP 60000 IU" to "colecalciferol 60000 IU whole", "HAND SANITIZER 500 ml" to ""))
            assertEquals(said, show(read(print)).trim(), print)
    }
    @Test fun `a misread letter is repaired only when one name is near, and only after two pictures`() {
        val g = Gathered(); g.add("Telmisartxn Tablets IP 40 mg"); assertEquals("", show(g.now())); g.add("Telmisartxn Tablets IP 40 mg"); assertEquals("telmisartan 40 mg", g.now().parts.single().let { "${it.name} ${it.amount}" })
        val h = Gathered(); repeat(3) { h.add("Each tablet contains Glimepiride 2 mg") }; h.add("Each tablet contains Glimepiride 7 mg"); assertEquals("2 mg", h.now().parts.single().amount)
    }
    @Test fun `every ingredient of a rule is a name the reader knows`() { val no = (Box.ruled + Ban.all.flatMap { it.names }).filter { !Substance.known(it) }; assertTrue(no.isEmpty(), "$no") }
    @Test fun `every rule has an official page`() { val official = listOf("https://www.nhs.uk/", "https://www.fda.gov/", "https://cdsco.gov.in/", "https://cdscoonline.gov.in/"); val no = Box.sources.filter { s -> official.none { s.url.startsWith(it) } }; println("pages behind the warnings ${Box.sources.size}, not official ${no.size}"); assertTrue(no.isEmpty(), "${no.map { it.url }}") }
    @Test fun `names in Tamil and Hindi, and nothing where there is none`() { assertTrue(Substance.word("paracetamol", "ta")!!.all { it in '\u0B80'..'\u0BFF' }); assertTrue(Substance.word("paracetamol", "hi")!!.all { it in '\u0900'..'\u097F' }); assertNull(Substance.word("paracetamol", "en")); assertNull(Substance.word("sildenafil", "ta")) }

    /** The text of each order as a pack would print it. */
    private fun print(b: Ban, leave: Int = -1, more: String = "") = (if ("injection" in b.text.lowercase()) "Injection. " else if (Regex("syrup|oral liquid").containsMatchIn(b.text.lowercase())) "Syrup. " else if ("dispersible" in b.text.lowercase()) "Dispersible tablets. " else if ("eye ointment" in b.text.lowercase()) "Eye ointment. " else if ("soap" in b.text.lowercase()) "Soap. " else if ("spray" in b.text.lowercase()) "Spray. " else if ("tablet" in b.text.lowercase()) "Tablets. " else "") +
        "Contains: " + b.raw.withIndex().filter { it.index != leave }.joinToString(", ") { (i, r) -> r + (b.amount(i)?.let { " $it mg" } ?: "") } + more
    @Test fun `each order is found on a pack that holds the same, and not when one ingredient is missing or more`() {
        val lost = Ban.all.filter { Ban.of(read(print(it))) == null }.map { "${it.order} ${it.text} -> ${show(read(print(it)))}" }; println("orders ${Ban.all.size}, not found on a pack: $lost")
        // One order lists flavours that the reader does not know. It stays silent, and docs/LIMITATIONS.md says so.
        assertTrue(lost.all { it.startsWith("S.O. 3299(E)") }, "${lost.size} orders not found:\n" + lost.joinToString("\n"))
        var tried = 0; var wrong = 0; for (b in Ban.all) { fun no(c: Contents, why: String) { tried++; if (Ban.of(c) != null) { wrong++; println("WRONG ORDER ${b.order} $why") } }
            if (b.names.toSet().size == b.names.size) for (i in b.names.indices) Ban.of(read(print(b, leave = i)))?.let { assertEquals(b.names.toSet() - b.names[i], it.names.toSet(), "${b.order} without ${b.names[i]}") }
            no(read(print(b, more = ", Telmisartan 40 mg")), "with telmisartan"); no(read(print(b, more = ", Zorbexin 40 mg")), "with something unknown") }
        println("orders tried with other ingredients $tried, named wrongly $wrong"); assertEquals(0, wrong)
        val a = { n: Int, p: Int -> Ban.of(read("Each tablet contains Aceclofenac IP $n mg Paracetamol IP $p mg")) }; assertNotNull(a(50, 125)); assertNull(a(100, 325), "only the strengths of the order")
        assertNull(Ban.of(read("Each tablet contains Mefenamic Acid IP 250 mg Paracetamol IP 325 mg")), "the order is about the injection")
    }
    @Test fun `the six dangers`() {
        val c = rows.first { it.batch == "SR-13" }; val failed = pack("COLDRIF SYRUP ${c.product} ${c.maker}", c.batch, c.exp); val old = pack("Telmisartan Tablets IP 40 mg", exp = "2026-12"); val dolo = pack("DOLO 650 Paracetamol Tablets IP 650 mg MICRO LABS")
        val cold = pack("WIKORYL Each tablet contains Paracetamol 325 mg Chlorpheniramine Maleate 2 mg Phenylephrine HCl 10 mg ALEMBIC"); val ban = pack("Each tablet contains Cetirizine HCl 5 mg Phenylephrine HCl 10 mg Paracetamol 325 mg"); val warf = pack("Warfarin Sodium Tablets IP 5 mg"); val asp = pack("Aspirin Tablets IP 75 mg"); val clean = pack("Metformin Hydrochloride Tablets IP 500 mg")
        val r = box(failed, old, dolo, cold, ban, warf, asp, clean)
        assertEquals(Todo.NO, r.of(failed).todo); assertEquals(Danger.FAILED, r.of(failed).dangers()[0]); assertEquals(listOf(Danger.EXPIRED), r.of(old).dangers()); assertTrue(Danger.TWICE in r.of(dolo).dangers()); assertEquals(Danger.BANNED, r.of(ban).dangers()[0])
        assertEquals(listOf(Danger.PAIR), r.of(warf).dangers()); assertEquals("warfarin + aspirin", r.of(asp).warnings.single().what); assertTrue(r.of(clean).warnings.isEmpty()); assertEquals(Todo.NOTHING, r.of(clean).todo)
        assertEquals(r.map { it.todo }.sorted(), r.map { it.todo }, "the most urgent first"); assertEquals(listOf(4, 6), box(cold, child = true).single().warnings.filter { it.danger == Danger.CHILD }.map { it.age }); assertEquals(Danger.CHILD, box(cold, child = null).single().dangers()[0]); assertTrue(box(cold).single().warnings.isEmpty())
    }
    @Test fun `two strips of one medicine are no danger, two brands with one ingredient are`() {
        val a = pack("CALPOL 500 Paracetamol Tablets IP 500 mg GLAXO SMITHKLINE NASHIK"); val b = pack("CALPOL 500 Paracetamol Tablets IP 500 mg GLAXO SMITHKLINE NASHIK"); val c = pack("PACIMOL Paracetamol Tablets IP 500 mg IPCA LABORATORIES MUMBAI")
        assertTrue(box(a, b).all { it.warnings.isEmpty() }); assertTrue(box(a, c).all { it.dangers() == listOf(Danger.TWICE) })
    }
    @Test fun `an edit never takes a warning away`() {
        val c = rows.first { it.batch == "SR-13" }; val failed = pack("COLDRIF SYRUP ${c.product} ${c.maker}", c.batch, c.exp); val old = pack("Telmisartan Tablets IP 40 mg", exp = "2026-11"); val warf = pack("Warfarin Sodium Tablets IP 5 mg"); val asp = pack("Aspirin Tablets IP 75 mg")
        val near = pack("SOME TABLETS", "SR-73", "", Answer.NEAR, c.id); assertEquals(listOf(Danger.UNSURE), box(near).single().dangers())
        val gone = Contents(listOf(Part("metformin")), true)
        for ((k, d) in listOf(failed to Danger.FAILED, old to Danger.EXPIRED, near to Danger.UNSURE)) assertTrue(d in box(k.edit("X", "QQQ12345", "2029-01", gone).edit(batch = "ZZZ99999")).single().dangers(), "$d")
        val w = warf.edit(contents = gone); val r = box(w, asp); assertEquals(listOf(Danger.PAIR), r.of(w).dangers()); assertEquals(listOf(Danger.PAIR), r.of(asp).dangers())
        assertEquals(Todo.NO, box(pack("Telmisartan Tablets IP 40 mg").edit(batch = c.batch, exp = c.exp, name = "Coldrif Sresan")).single().todo, "an edit may add one")
    }

    /** What is shown to a shop or a pharmacist: every line comes from the pack, the list or a rule. */
    @Test fun `a listed pack has the same name on its own card and in a warning about another one`() { val r = rows.first { it.batch == "SR-13" && "Coldrif" in it.product }
        val all = box(pack("Coldrif Syrup Paracetamol 125 mg", "SR-13", "2027-04", Answer.MATCH, r.id), pack("Each tablet contains Paracetamol IP 650 mg", "QZX90105")); val own = Note.box(all).first().first
        assertTrue("Coldrif" in own, own); assertTrue(Note.box(all)[1].second.any { "is also in $own" in it }, "${Note.box(all)[1]}") }
    @Test fun `the card says the same warning about several packs in one line`() { val all = box(pack("Each tablet contains Paracetamol IP 650 mg", "QZX90101"), pack("Each tablet contains Paracetamol IP 500 mg", "QZX90102"), pack("Each 5 ml contains Paracetamol IP 125 mg", "QZX90103"))
        for ((n, l) in Note.box(all)) { val same = l.filter { "is also in" in it }; assertEquals(1, same.size, "$n: $l"); assertEquals(1, same[0].count { it == ';' }, same[0]) } }
    @Test fun `the cards say only what the pack and the list say`() {
        val c = rows.first { it.batch == "SR-13" }; val k = pack("COLDRIF SYRUP ${c.product} ${c.maker}", c.batch, c.exp); val w = pack("Warfarin Sodium Tablets IP 5 mg"); val a = pack("Aspirin Tablets IP 75 mg")
        val s = Note.shop(k, c); val known = setOf(k.batch, "04/2027", c.batch, "10/2025", c.product, c.maker, c.reason, c.lab, c.brand, c.product.substringBefore(" (")); assertTrue(s.all { it.second in known }, "$s"); assertTrue(s.any { it.first == "Failed for" && it.second == c.reason })
        val t = Note.text(box(k, w, a), "2026-11"); for (x in listOf("SR-13", "Warfarin 5 mg", "warfarin + aspirin", "NHS, warfarin", "https://www.nhs.uk/medicines/warfarin/", "read on 2027-01-02", c.reason, w.batch)) assertTrue(x in t, "$x is missing in:\n$t"); assertFalse(Regex("(?i)\\b(safe|genuine|good)\\b").containsMatchIn(t.replace(c.reason, "")), t)
    }
    @Test fun `a pack that came on the new list warns, and only that pack`() {
        val new = rows.filter { r -> r.months.all { it == official.month } && r.exp > today && r.fold.length >= 6 && r.nameWords.isNotEmpty() && r.batch.any(Char::isDigit) && "," !in r.batch }; val before = rows.filter { r -> r.months.any { it < official.month } }; assertTrue(new.size >= 200, "${new.size}")
        var silent = ArrayList<String>(); var early = 0
        for (r in new) { val k = pack("${r.product} ${r.brand} ${r.maker}", r.batch, r.exp); val other = pack("Telmisartan Tablets IP 40 mg"); if (Box(rows).check(listOf(k, other), today).of(k).warnings.none { it.danger == Danger.FAILED }) silent += r.batch
            if (Box(before).check(listOf(k, other), today).of(k).warnings.any { it.danger == Danger.FAILED }) early++ }
        println("new list: ${new.size} packs, without a warning ${silent.size} $silent, already warned with the older lists $early"); assertTrue(silent.isEmpty(), "$silent")
    }

    @Test fun `what the camera found almost the same becomes certain with the new list`() {
        val r = rows.first { it.batch == "GTDI6068" }; val before = rows.filter { x -> x.months.any { it < official.month } }; val near = before.first()
        val k = pack("${r.product} ${r.brand} ${r.maker}", r.batch, r.exp, Answer.NEAR, near.id)
        assertEquals(Danger.UNSURE, Box(before).check(listOf(k), today).of(k).warnings.first().danger); val now = Box(rows).check(listOf(k), today).of(k).warnings.first(); assertEquals(Danger.FAILED, now.danger); assertEquals(r.id, now.row!!.id)
    }

    /** 50 made boxes, seed 42: three to eight clean packs and up to three planted dangers in each. Marks: no planted danger missed, at most one false warning in fifty packs. */
    @Test fun `fifty made boxes`() {
        val r = Random(42); val clean = ("Metformin:500 mg|Telmisartan:40 mg|Amlodipine:5 mg|Rosuvastatin:10 mg|Pantoprazole:40 mg|Levothyroxine:50 mcg|Azithromycin:500 mg|Montelukast:10 mg|Losartan:50 mg|Glimepiride:2 mg|Domperidone:10 mg|Ranitidine:150 mg|Cefixime:200 mg|Ofloxacin:200 mg|Albendazole:400 mg|Fluconazole:150 mg|" +
            "Loratadine:10 mg|Gabapentin:300 mg|Vildagliptin:50 mg|Acyclovir:400 mg").split('|').map { it.split(':') }
        val others = "nimesulid famotidin serratio diethylcarb chlorphen dextrometh guaiphen guaifen clopidog omepraz phenyleph pseudoeph phenylprop codeine aspirin acetylsal xylomet oxymet pholcod amoxycillin".split(' ')
        val made = listOf("Arvion Remedies Solan", "Kestrel Lifecare Baddi", "Northwind Pharma Indore", "Bluepine Healthcare Surat", "Tamarind Biotech Hosur"); val listed = rows.filter { it.exp > "2027-02" && it.fold.length >= 6 && it.nameWords.isNotEmpty() && it.batch.any(Char::isDigit) }
            .filter { x -> val s = "${x.product} ${x.brand}".lowercase(); clean.none { it[0].lowercase() in s } && others.none { it in s } } // a listed pack with an ingredient of another pack in the box would be a second, true warning
        var missed = 0; var planted = 0; var extra = 0; var packs = 0; val say = ArrayList<String>()
        repeat(50) { n -> val all = ArrayList<Kept>(); val want = HashMap<Kept, MutableSet<Danger>>(); fun add(text: String, batch: String = "QZX9%04d".format(nr++), exp: String = "20${r.nextInt(28, 31)}-0${r.nextInt(1, 10)}", vararg d: Danger) { val k = pack(text, batch, exp); all += k; want[k] = d.toMutableSet() }
            fun tab(name: String, mg: String) = "${name.uppercase()} $mg Each film coated tablet contains: $name IP $mg Excipients q.s. Mfd. by: ${made.random(r)}"
            for ((name, mg) in clean.shuffled(r).take(r.nextInt(3, 9))) add(tab(name, mg))
            for (what in (0..5).shuffled(r).take(r.nextInt(0, 4))) when (what) {
                0 -> { val x = listed.random(r); add("${x.product} ${x.brand} Mfd. by: ${x.maker}", x.batch, x.exp, Danger.FAILED) }
                1 -> add(tab("Famotidine", "20 mg"), exp = "2026-${r.nextInt(10, 13)}", d = arrayOf(Danger.EXPIRED))
                2 -> { add("DOLORIN ${tab("Nimesulide", "100 mg")} blue pack", d = arrayOf(Danger.TWICE)); add("PAINEX Each tablet contains Nimesulide IP 100 mg Serratiopeptidase 15 mg Mfd. by: Zenwell Jammu", d = arrayOf(Danger.TWICE)) }
                3 -> add("Each tablet contains: Diethylcarbamazine Citrate IP 250 mg, Chlorpheniramine Maleate IP 5 mg", d = arrayOf(Danger.BANNED))
                4 -> add("Each 5 ml of syrup contains: Dextromethorphan Hydrobromide IP 10 mg, Guaiphenesin IP 50 mg", d = arrayOf(Danger.CHILD))
                else -> { add(tab("Clopidogrel", "75 mg"), d = arrayOf(Danger.PAIR)); add("Each enteric coated capsule contains Omeprazole IP 20 mg", d = arrayOf(Danger.PAIR)) } }
            packs += all.size
            for (c in Box(rows).check(all, today, true)) { val got = c.warnings.map { it.danger }.filter { it != Danger.SOON }.toSet(); val w = want.getValue(c.kept); planted += w.size; (w - got).let { missed += it.size; if (it.isNotEmpty()) say += "box $n missed $it: ${c.kept.text}" }; (got - w).let { extra += it.size; if (it.isNotEmpty()) say += "box $n too much $it: ${c.kept.batch} ${c.kept.text}" } } }
        println("boxes 50, packs $packs, planted $planted, missed $missed, false warnings $extra"); say.forEach(::println); assertEquals(0, missed, "$say"); assertTrue(extra * 50 <= packs, "$say")
    }
}
