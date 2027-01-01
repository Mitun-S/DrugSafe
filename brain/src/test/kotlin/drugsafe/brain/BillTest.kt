package drugsafe.brain

import drugsafe.reader.*
import java.awt.*
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.awt.image.ConvolveOp
import java.awt.image.Kernel
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.test.*

/** Made bills, seed 42: shops, medicines, batches and prices are made up. Nobody had a real bill, so nothing here says how well a real one is read. */
class BillTest {
    private class Want(val name: String, val batch: String, val exp: String)
    private val models = File("../app/src/main/assets/models")
    private val names = "TELMAVIO 40|METFORNIX 500 SR|AMLOZEST 5|PANTOREN 40 TAB|CETRIVIN 10 TAB|AZILORA 500|MONTEKAST LC|DOLORIN 650|OMEZOLIX 20 CAP|ROSUVENT 10|CALCIBONE D3|LOSARVIA 50|GLIMERON M2|AMOXIVEX 625|LEVOTHRA 50 MCG|DICLOBAN GEL 30G|COFTARA SYP 100ML|NEUROBEX FORTE".split('|')
    private fun Random.of(s: String) = s[nextInt(s.length)]
    private fun batch(r: Random) = when (r.nextInt(4)) { 0 -> "${r.of("ABDEGKMTVX")}${r.of("ABDEGKMTVX")}${r.of("ABDEGKMTVX")}${1000 + r.nextInt(9000)}"; 1 -> "${r.of("BDGMT")}${100000 + r.nextInt(900000)}"; 2 -> "${10 + r.nextInt(80)}${r.of("ABDEGKMT")}${r.of("ABDEGKMT")}${100 + r.nextInt(900)}"; else -> "${r.of("ABDEGKMTVX")}${r.of("ABDEGKMTVX")}-${1000 + r.nextInt(9000)}" }

    private fun draw(n: Int): Pair<Picture, List<Want>> { val r = Random(42L * 1000 + n); val w = 1700; val h = 1250; val i = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); val g = i.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON); g.color = Color(150 + r.nextInt(60), 140 + r.nextInt(50), 120 + r.nextInt(50)); g.fillRect(0, 0, w, h)
        g.transform(AffineTransform.getRotateInstance(Math.toRadians(r.nextDouble() * 4 - 2), w / 2.0, h / 2.0)); g.color = Color(244, 243, 238); g.fillRect(50, 40, w - 100, h - 80); g.color = Color(35, 35, 45)
        val font = listOf(Font.SANS_SERIF, Font.MONOSPACED, Font.SERIF)[n % 3]; val size = 25 + r.nextInt(5); g.font = Font(font, Font.BOLD, 40); g.drawString("${listOf("SRI KAVERI", "NEW LOTUS", "GREEN CROSS")[r.nextInt(3)]} MEDICALS", 90, 110)
        g.font = Font(font, Font.PLAIN, size); g.drawString("GSTIN 33ABCDE${1000 + r.nextInt(9000)}F1Z5   D.L.No. TN/CBE/20B/${100 + r.nextInt(900)}", 90, 160); g.drawString("Bill No. ${1000 + r.nextInt(9000)}   Date 2${r.nextInt(9)}/12/2026   Patient: Cash", 90, 205)
        // Three ways that billing programs order their columns.
        val cols = listOf(listOf("S.No" to 90, "Particulars" to 170, "Mfr" to 640, "Batch" to 770, "Exp" to 1010, "Qty" to 1150, "MRP" to 1260, "Amount" to 1420), listOf("Qty" to 90, "Item Name" to 190, "HSN" to 680, "Batch No." to 850, "Expiry" to 1080, "Rate" to 1260, "Amount" to 1420),
            listOf("Sl" to 90, "Product" to 160, "Pack" to 620, "MRP" to 760, "B.No" to 900, "Exp.Dt" to 1140, "Qty" to 1310, "Total" to 1420))[(n / 3) % 3]
        g.font = Font(font, Font.BOLD, size); for ((t, x) in cols) g.drawString(t, x, 280); if (n % 2 == 0) { g.drawLine(80, 245, 1590, 245); g.drawLine(80, 294, 1590, 294) }; g.font = Font(font, Font.PLAIN, size)
        val want = ArrayList<Want>(); val k = 3 + r.nextInt(7); var y = 335
        for (m in names.shuffled(r).take(k).withIndex()) { val mo = 1 + r.nextInt(12); val ye = 2027 + r.nextInt(3); val b = batch(r); want += Want(m.value, b, "%d-%02d".format(ye, mo)); val price = "%.2f".format(java.util.Locale.ROOT, 10 + r.nextDouble() * 300)
            for ((t, x) in cols) g.drawString(when (t) { "S.No", "Sl" -> "${m.index + 1}"; "Particulars", "Item Name", "Product" -> m.value; "Mfr" -> listOf("ARV", "KES", "NWP", "BLU")[r.nextInt(4)]; "Batch", "Batch No.", "B.No" -> b
                "Exp", "Expiry", "Exp.Dt" -> if (n % 4 == 0) "%s-%02d".format("JAN FEB MAR APR MAY JUN JUL AUG SEP OCT NOV DEC".split(' ')[mo - 1], ye % 100) else if (n % 4 == 1) "%02d/%d".format(mo, ye) else "%02d/%02d".format(mo, ye % 100); "Qty" -> "${1 + r.nextInt(30)}"; "HSN" -> "3004"; "Pack" -> "10S"; else -> price }, x, y); y += size + 22 }
        g.font = Font(font, Font.BOLD, size); g.drawString("Total", 1240, y + 30); g.drawString("${200 + r.nextInt(900)}.00", 1420, y + 30); g.drawString("Goods once sold will not be taken back", 90, y + 90); g.dispose()
        val soft = .04f + r.nextFloat() * .07f; val blur = ConvolveOp(Kernel(3, 3, FloatArray(9) { if (it == 4) 1 - 8 * soft else soft }), ConvolveOp.EDGE_NO_OP, null).filter(i, null); val px = blur.getRGB(0, 0, w, h, null, 0, w); val light = .75f + r.nextFloat() * .25f
        for (j in px.indices) { val s = light * (1 - .18f * (j % w) / w); val e = r.nextGaussian() * 6; fun c(sh: Int) = ((px[j] shr sh and 255) * s + e).toInt().coerceIn(0, 255)
            px[j] = (c(16) shl 16) or (c(8) shl 8) or c(0) }
        if (n < 3) { File("build/bills").mkdirs(); blur.setRGB(0, 0, w, h, px, 0, w); ImageIO.write(blur, "jpg", File("build/bills/$n.jpg")) }
        return Picture(w, h, px) to want }

    @Test fun `made bills`() {
        var all = 0; var right = 0; var marked = 0; val wrong = ArrayList<String>(); val times = ArrayList<Long>()
        Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { reader -> for (n in 0 until 36) { val (p, want) = draw(n); val t = System.nanoTime(); val (a, b) = Bill.LOOKS.map { reader.read(p, 60_000, most = Bill.LINES, side = it) }; val got = Bill.read(a, b); times += (System.nanoTime() - t) / 1_000_000; all += want.size
            for (g in got) { val x = want.firstOrNull { it.batch == g.batch && it.exp == g.exp && g.name.take(6).equals(it.name.take(6), true) }; if (!g.sure) marked++; if (x == null) (if (g.sure) "WRONG WITHOUT A MARK" else "marked").let { println("bill $n $it: ${g.name} | ${g.batch} | ${g.exp}"); if (g.sure) wrong += "$n ${g.batch}" } }
            val ok = want.count { x -> got.any { it.batch == x.batch && it.exp == x.exp && it.name.take(6).equals(x.name.take(6), true) } }; right += ok; if (ok < want.size) println("bill $n: $ok of ${want.size} right, ${got.size} lines read") } }
        println("made bills 36, lines $all, right $right (${right * 1000 / all / 10.0}%), with a mark $marked, wrong without a mark ${wrong.size}; median ${times.sorted()[times.size / 2]} ms, longest ${times.max()} ms on this computer")
        assertTrue(wrong.isEmpty(), "$wrong"); assertTrue(right >= all * .9, "$right of $all")
    }
    @Test fun `what only one of two readings says is marked`() { Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { reader -> val (p, _) = draw(0); val (a, b) = Bill.LOOKS.map { reader.read(p, 60_000, most = Bill.LINES, side = it) }
        val whole = Bill.read(a, b); assertTrue(whole.isNotEmpty() && whole.all { it.sure }, "the bill itself is read well"); assertTrue(Bill.read(a, null).none { it.sure }, "one reading alone is not enough")
        val one = whole.first().batch; val other = Page(b.lines.map { l -> if (one in l.text) Line(l.text.replace(one, one.dropLast(1) + if (one.last() == '7') "4" else "7"), l.letters, l.quad, l.table, l.steps, l.sure) else l }, b.boxes, b.whole, b.times, b.wide, b.tall)
        val said = Bill.read(a, other); assertFalse(said.first { it.batch == one }.sure, "the second reading saw another batch"); assertEquals(whole.size - 1, said.count { it.sure }) } }
    @Test fun `a page without a batch column gives nothing`() { Reader(File(models, "det.onnx").readBytes(), File(models, "rec.onnx").readBytes()).use { reader -> val i = ImageIO.read(File("../demo/1_listed_coldrif.jpg")); val p = Picture(i.width, i.height, i.getRGB(0, 0, i.width, i.height, null, 0, i.width)); val a = reader.read(p, 60_000, most = Bill.LINES, side = 1280); assertTrue(Bill.read(a, a).isEmpty()) } }
}
