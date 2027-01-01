package drugsafe.brain

import drugsafe.reader.*
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.awt.image.ConvolveOp
import java.awt.image.Kernel
import java.io.File
import java.util.Random
import kotlin.test.*

/** Ingredients and strengths read from 120 made packs, seed 42, each shown as six slightly moved pictures. The brands, makers and batches are made up, the ingredients are common ones in India.
 *  What is printed is known here without the app's own reading of a composition, so a fault in that is seen too. */
class PartsTest {
    private class Drug(val name: String, val print: String, vararg val mg: String)
    private val drugs = listOf(Drug("paracetamol", "Paracetamol IP", "325", "500", "650"), Drug("ibuprofen", "Ibuprofen IP", "200", "400"), Drug("telmisartan", "Telmisartan IP", "20", "40", "80"), Drug("amlodipine", "Amlodipine Besilate IP", "2.5", "5"),
        Drug("metformin", "Metformin Hydrochloride IP", "500", "850", "1000"), Drug("glimepiride", "Glimepiride IP", "1", "2"), Drug("cetirizine", "Cetirizine Hydrochloride IP", "5", "10"), Drug("ambroxol", "Ambroxol Hydrochloride IP", "30", "75"),
        Drug("levocetirizine", "Levocetirizine Hydrochloride IP", "2.5", "5"), Drug("montelukast", "Montelukast Sodium IP", "4", "10"), Drug("pantoprazole", "Pantoprazole Sodium IP", "20", "40"), Drug("domperidone", "Domperidone IP", "10", "30"),
        Drug("azithromycin", "Azithromycin IP", "250", "500"), Drug("amoxicillin", "Amoxycillin Trihydrate IP", "250", "500"), Drug("clavulanate", "Potassium Clavulanate IP", "125"), Drug("aceclofenac", "Aceclofenac IP", "100", "200"),
        Drug("serratiopeptidase", "Serratiopeptidase IP", "10", "15"), Drug("cefixime", "Cefixime IP", "100", "200"), Drug("ofloxacin", "Ofloxacin IP", "200", "400"), Drug("ornidazole", "Ornidazole IP", "500"), Drug("rosuvastatin", "Rosuvastatin Calcium IP", "5", "10", "20"),
        Drug("atorvastatin", "Atorvastatin Calcium IP", "10", "20", "40"), Drug("losartan", "Losartan Potassium IP", "25", "50"), Drug("hydrochlorothiazide", "Hydrochlorothiazide IP", "12.5", "25"), Drug("diclofenac", "Diclofenac Sodium IP", "50", "75"),
        Drug("tramadol", "Tramadol Hydrochloride IP", "37.5", "50"), Drug("rabeprazole", "Rabeprazole Sodium IP", "10", "20"), Drug("ondansetron", "Ondansetron Hydrochloride IP", "4", "8"), Drug("vildagliptin", "Vildagliptin IP", "50"), Drug("teneligliptin", "Teneligliptin", "20"))
    private val models = File("../app/src/main/assets/models")

    private class Made(val sheet: BufferedImage, val want: Map<String, String>)
    private fun made(n: Int): Made { val r = Random(42_000L + n); val want = drugs.shuffled(r).take(1 + r.nextInt(3)).associateWith { it.mg[r.nextInt(it.mg.size)] }
        val i = BufferedImage(1240, 900, BufferedImage.TYPE_INT_RGB); val g = i.createGraphics(); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.color = Color(246, 246, 242); g.fillRect(0, 0, 1240, 900)
        val face = listOf(Font.SANS_SERIF, Font.SERIF, Font.SANS_SERIF)[n % 3]; val size = 27 + r.nextInt(8); val dark = Color(25 + r.nextInt(40), 25 + r.nextInt(30), 30 + r.nextInt(70)); g.color = Color(20, 60 + r.nextInt(60), 120); g.font = Font(face, Font.BOLD, 62)
        g.drawString("${"ZYLO MERA KAVI TORA NEXI".split(' ')[r.nextInt(5)]}${"DAX VEL RIN FOR".split(' ')[r.nextInt(4)]}", 50, 96); g.color = dark; g.font = Font(face, Font.PLAIN, size); var y = 170
        fun line(s: String, x: Int = 50) { g.drawString(s, x, y); y += size + 13 }
        val kind = listOf("film coated tablet", "uncoated tablet", "hard gelatin capsule", "tablet")[r.nextInt(4)]; line(if (n % 2 == 0) "Composition: Each $kind contains" else "Each $kind contains:")
        if (n % 5 < 3) for ((d, mg) in want) { g.drawString("$mg mg", 820, y); if (n % 2 == 0) g.drawString("." .repeat(12), 620, y); line(d.print) } // a table, as on most packs
        else { var s = ""; for ((k, e) in want.entries.withIndex()) { val p = "${e.key.print} ${e.value} mg" + if (k < want.size - 1) ", " else ""; if (g.fontMetrics.stringWidth(s + p) > 1120) { line(s); s = "" }; s += p }; line(s) }
        line(listOf("Excipients q.s.", "Colour: Titanium Dioxide IP", "Excipients q.s. Colour: Sunset Yellow FCF")[r.nextInt(3)]); y += 10; g.font = Font(Font.MONOSPACED, Font.BOLD, 42)
        val b = "QZ${"ABDEGKMT"[r.nextInt(8)]}${10_000 + r.nextInt(90_000)}"; for (s in listOf("B.No. $b", "MFD. 0${1 + r.nextInt(9)}/2026", "EXP. 0${1 + r.nextInt(9)}/2029")) { g.drawString(s, 50, y + 20); y += 54 }
        g.font = Font(face, Font.PLAIN, 24); y += 16; line("Dosage: As directed by the physician. Store below 30°C."); line("Keep out of reach of children."); line("Manufactured by: Example Remedies, Mfg. Lic. No. 70/UA/2023"); g.dispose()
        return Made(i, want.entries.associate { (d, mg) -> d.name to "$mg mg" }) }

    /** The sheet in a hand: turned a little, nearer or farther, softer, darker to one side, with grain. */
    private fun held(s: BufferedImage, r: Random): Picture { val w = 1180; val h = 880; val i = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); val g = i.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.color = Color(120, 105, 90); g.fillRect(0, 0, w, h); val k = .78 + r.nextDouble() * .16; val t = AffineTransform.getTranslateInstance(w / 2.0 + r.nextInt(30) - 15, h / 2.0 + r.nextInt(30) - 15); t.rotate(Math.toRadians(r.nextDouble() * 8 - 4)); t.scale(k, k * (.96 + r.nextDouble() * .04)); t.translate(-620.0, -450.0); g.drawImage(s, t, null); g.dispose()
        val soft = .05f + r.nextFloat() * .06f; val b = ConvolveOp(Kernel(3, 3, FloatArray(9) { if (it == 4) 1 - 8 * soft else soft }), ConvolveOp.EDGE_NO_OP, null).filter(i, null); val px = b.getRGB(0, 0, w, h, null, 0, w); val light = .7f + r.nextFloat() * .3f
        for (j in px.indices) { val a = light * (1 - .2f * (j % w) / w); val e = r.nextGaussian() * 7; fun c(sh: Int) = ((px[j] shr sh and 255) * a + e).toInt().coerceIn(0, 255)
            px[j] = (c(16) shl 16) or (c(8) shl 8) or c(0) }
        return Picture(w, h, px) }

    @Test fun `ingredients of made packs`() {
        var all = 0; var shown = 0; var wrong = 0; var strengths = 0; var bad = 0; var whole = 0; val false_ = ArrayList<String>()
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { reader -> for (n in 0 until 120) { val m = made(n); val r = Random(7_000L + n); var t = 0L; val live = Live(official.rows, stay = true, clock = { t })
            repeat(6) { t += 450; val p = live.area.cut(held(m.sheet, r)); val g = reader.read(p, 60_000, Pick::cut, live.lines, live.side(p)); live.add(g, look(p)) }
            val c = live.contents; all += m.want.size; shown += c.parts.size
            for (p in c.parts) { val right = m.want[p.name]; if (right == null) { wrong++; println("pack $n: WRONG NAME ${p.name}, on it is ${m.want}") } else if (p.amount.isNotEmpty()) { strengths++; if (p.amount != right) { bad++; println("pack $n: WRONG STRENGTH ${p.name} ${p.amount}, on it is $right") } } }
            if (c.whole) { whole++; if (c.parts.map { it.name }.toSet() != m.want.keys) false_ += "pack $n: ${c.parts.map { it.name }} called complete, on it is ${m.want.keys}" } } }
        println("made packs 120, ingredients $all, shown $shown, wrong names $wrong; strengths shown $strengths, wrong $bad; called complete $whole, falsely ${false_.size} $false_")
        assertTrue(wrong <= shown * .01, "$wrong of $shown names"); assertTrue(bad <= strengths * .01, "$bad of $strengths strengths"); assertTrue(false_.isEmpty(), "$false_"); assertTrue(shown >= all * .8, "only $shown of $all are shown"); assertTrue(strengths >= all * .8, "only $strengths of $all strengths are shown")
    }
}
