package drugsafe.brain

/** One ingredient as it stands on the pack. [amount] is "500 mg", or empty when it was not read. [sure] is false when one letter of the name was guessed. */
class Part(val name: String, val amount: String = "", val sure: Boolean = true)

/** What is in the medicine. [whole] means that every ingredient of the pack was read and understood, so the pack can be compared with an order that names a combination.
 *  [form] is tablet, liquid, injection and so on, or empty. What is not read stays empty. It is never guessed from a brand name. */
class Contents(val parts: List<Part>, val whole: Boolean, val form: String = "") {
    /** The names, without what only carries or flavours the medicine. */
    val names: Set<String> get() = parts.map { it.name }.filter { it !in Substance.MINOR }.toSet()
    companion object { val NONE = Contents(emptyList(), false) }
}

/** The ingredient names this app knows: the free names of Wikidata, and those in the orders. One substance has one name here, whatever way it is written. */
object Substance {
    /** name, Tamil, Hindi. Lines made by lists/medicines.py. */
    private val lines by lazy { drugsafe.reader.textOf("medicines.txt").lines().filter { it.isNotEmpty() && it[0] != '#' }.map { it.split('\t') } }
    private val other by lazy { lines.associate { key(it[0]) to it } }
    /** The name in this language, or null: then only the English name is shown. */
    fun word(name: String, language: String): String? = other[name]?.getOrNull(when (language) { "ta" -> 1; "hi" -> 2; else -> 9 })?.ifEmpty { null }

    private fun set(s: String) = s.split(' ').toSet()
    private fun map(s: String) = s.split(';').associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
    private val SPELL = map("acetaminophen=paracetamol;pcm=paracetamol;paraceatamol=paracetamol;amoxycillin=amoxicillin;cetrizine=cetirizine;levocetrizine=levocetirizine;gentamycin=gentamicin;guaifenesin=guaiphenesin;guaiphensin=guaiphenesin;" +
        "chlorphenamine=chlorpheniramine;chlopheniramine=chlorpheniramine;chlorphenaramine=chlorpheniramine;albuterol=salbutamol;mecobalamin=methylcobalamin;cholecalciferol=colecalciferol;frusemide=furosemide;" +
        "glimepride=glimepiride;glimpiride=glimepiride;rabeprazol=rabeprazole;valporate=valproate;ammomium=ammonium;mentho=menthol;diacerin=diacerein;acelofenac=aceclofenac;pentazocin=pentazocine;levetiracitam=levetiracetam;" +
        "phenobarbitone=phenobarbital;lignocaine=lidocaine;aloes=aloe;vinpocetin=vinpocetine;riboflavine=riboflavin;salicyclic=salicylic;dpenthenol=dpanthenol;glycerine=glycerol;glycerin=glycerol;simeticone=simethicone;dimeticone=dimethicone;" +
        "levothyroxin=levothyroxine;thyroxine=levothyroxine;nitroglycerin=nitroglycerine;rifampin=rifampicin;cyclosporine=ciclosporin;cyclosporin=ciclosporin;dicycloverine=dicyclomine;clavulanic=clavulanate;valproic=valproate;divalproex=valproate;" +
        "ubidecarenone=ubiquinone;antipyrine=phenazone;oxychlorocomplex=oxychloro;bitartratee=bitartrate;flurometholone=fluorometholone;acetylcystein=acetylcysteine;nacetylcysteine=acetylcysteine;phenylpropanolamine=phenylpropanolamine;" +
        "sulfate=sulphate;hcl=hydrochloride;vit=vitamin;extracts=extract;betahistin=betahistine;estradiol=oestradiol;meclizine=meclozine;hydroxyquinone=hydroquinone;ursodeoxycholicacid=ursodeoxycholic;beclometasone=beclomethasone;" +
        "nicotinamide=niacinamide;aciclovir=acyclovir;cefalexin=cephalexin;cefadroxyl=cefadroxil;indometacin=indomethacin;torasemide=torsemide;colchicin=colchicine")
    /** Names of several words that mean one thing. */
    private val SAME = map("acetyl salicylic acid=aspirin;acetylsalicylic acid=aspirin;nitroglycerine=glyceryl trinitrate;acetyl cysteine=acetylcysteine;vitamin b6=pyridoxine;vitamin b1=thiamine;vitamin b2=riboflavin;vitamin b12=cyanocobalamin;" +
        "ascorbic acid=vitamin c;vitamin d3=colecalciferol;tocopherol=vitamin e;tocopheryl=vitamin e;alphatocopherol=vitamin e;valproate acid=valproate;clavulanate acid=clavulanate;aloe vera=aloe;aloe vera gel=aloe;aloe extract=aloe;dried extract of ginkgo biloba=ginkgo biloba;of ginkgo biloba=ginkgo biloba;" +
        "ginkgo biloba extract=ginkgo biloba;ursodeoxycholic=ursodeoxycholic acid;dexpanthenol=dpanthenol;hydroxy propyl methyl cellulose=hypromellose;hpmc=hypromellose;hydroxypropyl methylcellulose=hypromellose;hydroxypropylmethylcellulose=hypromellose;" +
        "sulphonyl methane=methylsulphonylmethane;msm=methylsulphonylmethane;methyl sufonyl methane=methylsulphonylmethane;methyl sulphonyl methane=methylsulphonylmethane;dimethyl sulphone=methylsulphonylmethane;phenyl propanolamine=phenylpropanolamine;" +
        "zpto=zinc pyrithione;gamma benzene hexachloride=lindane;gammabenzene hexachloride=lindane;octyl methoxycinnamate=octinoxate;sodium borate=borax;borate=borax;lmethylfolate=methylfolate;escitalopram oxalate=escitalopram;ferrous=iron")
    /** Salts, water and words of the pharmacopoeia: the same medicine with and without them. */
    internal val SALT = set("hydrochloride dihydrochloride hydrobromide hydrochlor maleate sodium disodium potassium calcium magnesium citrate sulphate phosphate tartrate bitartrate acetate mesylate mesilate besylate besilate fumarate succinate nitrate gluconate " +
        "propionate dipropionate valerate stearate oxalate lactate malate tosylate pamoate embonate palmitate edisylate napsylate tromethamine trometamol acetonide benzoate chloride carbonate oxide bromide iodide medoxomil proxetil axetil " +
        "trihydrate monohydrate dihydrate hemihydrate pentahydrate hydrate anhydrous mononitrate dried elemental extract micronised micronized")
    private val WATER = set("trihydrate monohydrate dihydrate hemihydrate pentahydrate hydrate anhydrous dried elemental micronised micronized light")
    private val ELEMENT = set("zinc copper manganese iron ferrous ferric calcium magnesium sodium potassium ammonium boron selenium chromium bismuth antimony silver lithium")
    /** They carry, flavour or fill. Two packs with one of them are no danger. */
    internal val MINOR = ("menthol;camphor;alcohol;glycerol;sodium chloride;sodium citrate;citric acid;boric acid;borax;hypromellose;methyl cellulose;peppermint spirit;chloroform;simethicone;dimethicone;starch;sucrose;sorbitol;lactose;water;talc;" +
        "sodium bicarbonate;calcium carbonate;ammonium chloride;zinc;zinc oxide;zinc sulphate;copper;manganese;selenium;chromium;boron;folic acid;pyridoxine;thiamine;riboflavin;niacinamide;cyanocobalamin;methylcobalamin;vitamin c;vitamin e;vitamin a;" +
        "aloe;calcium;magnesium;iron;ethanol;propylene glycol;magnesium hydroxide;glucose;dextrose;titanium dioxide;sodium benzoate;methylparaben;propylparaben;polysorbate;biotin;inositol;eucalyptol;thymol;magnesium stearate").split(';').toSet()

    internal fun spell(w: String): String { val s = w.replace("-", "").let { if (it.startsWith("sulf")) "sulph" + it.drop(4) else it.replace("sulfon", "sulphon") }; return SPELL[s] ?: s }

    /** One name for one substance: "Paracetamol I.P.", "Acetaminophen" and "PARACETAMOL" are the same, and so are "Cetirizine HCl" and "Cetirizine". A mineral keeps its salt, because there the salt is the medicine. */
    fun key(s: String): String {
        val all = s.lowercase().replace("-", "").split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.map(::spell).filter { it !in WATER || it == "light" }
        val base = all.filter { it !in SALT }; val use = if (base.isEmpty() || base[0] in ELEMENT) all else base
        return use.joinToString(" ").let { SAME[it] ?: it }
    }

    /** All names, as the words they are made of. The longest is looked for first. */
    private val names: Map<String, String> by lazy { val m = HashMap<String, String>()
        for (l in lines) { m[l[0]] = key(l[0]) }; for (b in Ban.all) for (p in b.raw) m[spelled(p)] = key(p); for ((a, b) in SAME) m[a] = b
        m.values.toList().forEach { m[it] = it }; m.keys.filter { it in SALT || it in WATER || it.length < 4 && it != "msm" }.forEach { m.remove(it) }; m }
    private fun spelled(s: String) = s.lowercase().replace("-", "").split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.map(::spell).joinToString(" ")
    private val long by lazy { names.keys.maxOf { k -> k.count { it == ' ' } + 1 } }
    private val single by lazy { names.keys.filter { it.length >= 7 && ' ' !in it }.groupBy { it.length } }
    private val values by lazy { names.values.toSet() }
    fun known(name: String) = name in values
    /** Every name once, for a person who types the first letters. */
    internal val all: List<String> by lazy { values.sorted() }

    /** The name that starts at [at] in these words: how many words it takes, its name, and whether every letter was right. */
    internal fun at(words: List<String>, at: Int): Triple<Int, String, Boolean>? {
        for (n in minOf(long, words.size - at) downTo 1) names[words.subList(at, at + n).joinToString(" ")]?.let { return Triple(n, it, true) }
        val w = words[at]; if (w.length < 8 || w in SALT || w in PLAIN) return null
        val near = (w.length - 1..w.length + 1).flatMap { single[it].orEmpty() }.filter { Codes.edits(w, it) == 1 }.map { names.getValue(it) }.distinct()
        return near.singleOrNull()?.let { Triple(1, it, false) } // two medicines with almost the same name: then none is said
    }

    /** Words between the ingredients of a composition that are no ingredient. */
    internal val PLAIN = set("each tablet tablets tab capsule capsules cap film coated uncoated enteric gastro resistant dispersible chewable sustained extended prolonged modified immediate delayed release hard gelatin soft softgel effervescent contains contain containing composition and with as equivalent equiv eq to of in the a an is " +
        "ip bp usp ph eur nf ep qs base form pellets granules per ml syrup suspension oral liquid solution injection drops cream ointment gel powder approx flavoured flavored vehicle aqueous sterile water for strength vial ampoule dose measured spoonful teaspoonful acid w v total " +
        "combipack kit sachet strip blister colour color mouth dissolving orally disintegrating bilayered layer extract complex compound")
}

/** Reads the composition: "Each film coated tablet contains: Paracetamol IP 500 mg, Ibuprofen IP 400 mg", or the name "Paracetamol and Ibuprofen Tablets IP". */
object Composition {
    private val token = Regex("(\\d+(?:[.,]\\d+)?)\\s?(mcg|µg|mg|gm|g|iu|ml|%)(?![a-z])|[a-z][a-z0-9\\-]*|\\d+|[+&,/();:]")
    private val end = Substance.run { "excipient excipients colour colours color colors dosage dose store storage warning caution schedule manufactured manufacturer mfd mfg marketed batch exp expiry keep protect directions indication price mrp lic not do lot bno marketed mkt mktd net nett swallow chew chewed rx registered regd trademark visit overdose read leaflet see pack use taken".split(' ').toSet() }
    private val forms = listOf("injection" to "injection injections vial ampoule ampoules infusion", "eye" to "eye ophthalmic", "soap" to "soap", "spray" to "spray inhaler", "dispersible" to "dispersible",
        "liquid" to "syrup suspension linctus liquid solution elixir drops expectorant", "tablet" to "tablet tablets capsule capsules caplet caplets", "skin" to "cream ointment gel lotion").map { (k, v) -> k to v.split(' ').toSet() }

    private class One(val name: String, var amount: String, val sure: Boolean)

    /** [typed]: a person wrote it, so a strength that is missing says nothing about the others. */
    fun read(text: String, typed: Boolean = false): Contents {
        val found = token.findAll(text.lowercase().replace(Regex("\\b(?:i\\.\\s?p|b\\.\\s?p|u\\.\\s?s\\.\\s?p)\\b\\.?"), " ")).toList(); if (found.isEmpty()) return Contents.NONE
        val words = found.map { m -> if (m.groups[1] != null) "" else Substance.spell(m.value) }
        val form = found.map { it.value }.toSet().let { all -> forms.firstOrNull { (_, v) -> v.any { it in all } }?.first ?: "" }
        val start = words.indices.filter { words[it] == "contains" || words[it] == "contain" || words[it] == "composition" }.map { it + 1 }
        // The composition itself first. A name on the front can be shortened, and a warning may name other medicines.
        for (s in start) { var e = s; while (e < words.size && e - s < 90 && !(e > s + 1 && (words[e] in end || words[e] == "b" && words.getOrNull(e + 1) == "no"))) e++
            val (all, whole) = region(words, found, s, e, typed); if (all.isNotEmpty()) return Contents(all.map { Part(it.name, it.amount, it.sure) }, whole, form) }
        val best = titles(words, found).maxByOrNull { it.first.size } ?: return Contents(emptyList(), false, form)
        return Contents(best.first.map { Part(it.name, it.amount, it.sure) }, best.second, form)
    }

    private fun amount(m: MatchResult) = m.groups[1]!!.value.replace(',', '.').let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it } + when (val u = m.groups[2]!!.value) { "%" -> "%"; "gm" -> " g"; "µg" -> " mcg"; "iu" -> " IU"; else -> " $u" }

    /** Everything between "contains" and the next part of the label. An amount without a name, or a word nobody knows, means: not all was understood. */
    private fun region(words: List<String>, found: List<MatchResult>, from: Int, to: Int, typed: Boolean): Pair<List<One>, Boolean> {
        val out = ArrayList<One>(); var last: One? = null; var open = false; var strange = 0; var stray = false; var other = false; var i = from
        while (i < to) { val m = found[i]
            if (m.groups[1] != null) { if (m.groups[2]!!.value != "ml") { val l = last; if (other) other = false /* the strength of a word nobody knows */ else if (l == null || !open && l.amount.isNotEmpty()) { strange++; stray = true } else { l.amount = amount(m); open = false } }; i++; continue }
            val w = words[i]; if (!w[0].isLetter()) { i++; continue }
            val hit = Substance.at(words, i)
            if (hit == null || i + hit.first > to) { if (w.length >= 4 && w !in Substance.PLAIN && w !in Substance.SALT) { strange++; other = true }; i++; continue }
            other = false
            val same = out.firstOrNull { it.name == hit.second }; if (same != null) { last = same; open = true } else { last = One(hit.second, "", hit.third); out += last; open = true }
            i += hit.first; while (i < to && words[i] in Substance.SALT) i++ // "hydrochloride" belongs to the name before it
        }
        // One strength without a name, or one name without a strength: then the others may stand beside the wrong name too, and none is said.
        if (!typed && (stray || out.any { it.amount.isEmpty() })) out.forEach { it.amount = "" }
        return out to (strange == 0 && out.isNotEmpty())
    }

    /** Names beside each other, with "and", "+" or a comma between them. Something unknown at either end of the row means that it is not all. */
    private fun titles(words: List<String>, found: List<MatchResult>): List<Pair<List<One>, Boolean>> {
        val out = ArrayList<Pair<List<One>, Boolean>>(); var i = 0
        fun joins(k: Int) = k in words.indices && (words[k] in setOf("+", "&", ",", "and", "with", "/"))
        while (i < words.size) {
            if (found[i].groups[1] != null || Substance.at(words, i) == null) { i++; continue }
            val row = ArrayList<One>(); var whole = !joins(i - 1); var k = i
            while (true) { val hit = if (k < words.size && found[k].groups[1] == null) Substance.at(words, k) else null
                if (hit == null) { whole = false; break }
                val one = One(hit.second, "", hit.third); if (row.none { it.name == one.name }) row += one; k += hit.first
                while (k < words.size && (words[k] in Substance.SALT || words[k] == "ip" || words[k] == "bp" || words[k] == "usp")) k++
                if (k < words.size && found[k].groups[1] != null && found[k].groups[2]!!.value != "ml") { one.amount = amount(found[k]); k++ }
                if (!joins(k)) break; while (joins(k)) k++
            }
            if (row.size == 1 && row[0].amount.isEmpty()) { var n = k; while (n < words.size && n < k + 4 && found[n].groups[1] == null && words[n] in Substance.PLAIN) n++ // "Paracetamol Tablets IP 500 mg"
                if (n < words.size && n > k && found[n].groups[1] != null && found[n].groups[2]!!.value != "ml") row[0].amount = amount(found[n]) }
            out += row to whole; i = maxOf(k, i + 1)
        }
        return out
    }
}

/** The composition over many pictures. A name with a guessed letter needs two pictures, an amount needs the votes, and "whole" must fit everything that was seen. */
class Gathered {
    private val names = LinkedHashMap<String, Int>(); private val amounts = HashMap<String, ArrayList<String>>(); private val rows = HashMap<Set<String>, Int>(); private val forms = ArrayList<String>()
    fun add(text: String) { val c = Composition.read(text); if (c.form.isNotEmpty() && forms.size < 30) forms += c.form
        for (p in c.parts) { names[p.name] = (names[p.name] ?: 0) + if (p.sure) 2 else 1; if (p.amount.isNotEmpty()) amounts.getOrPut(p.name) { ArrayList() }.let { if (it.size < 30) it += p.amount } }
        if (c.whole) { val k = c.parts.map { it.name }.toSet(); rows[k] = (rows[k] ?: 0) + 1 } }
    fun now(): Contents { val shown = names.filter { it.value >= 2 }.keys; val row = rows.maxByOrNull { it.value }?.key
        return Contents(shown.map { Part(it, Frames.agreed(amounts[it].orEmpty())) }, row != null && row == shown, Frames.agreed(forms)) }
}
