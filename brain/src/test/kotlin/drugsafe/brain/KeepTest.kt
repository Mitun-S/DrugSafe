package drugsafe.brain

import java.io.File
import javax.crypto.KeyGenerator
import kotlin.test.*

/** Search in the lists, and the encrypted file of My medicines. */
class KeepTest {
    private val rows get() = official.rows
    private val dir = File.createTempFile("mine", "").let { it.delete(); it.mkdirs(); it }
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val two = listOf(Kept("Samplex 500", "QZX90817", "2028-05", "SAMPLEX 500 TABLETS", "2026-12-31"), Kept("மாத்திரை \"A\"", "B-1", "", "", "2026-12-31"))
    @AfterTest fun clean() { dir.deleteRecursively() }

    @Test fun `every listed batch is found when it is typed as printed`() {
        val s = Search(rows); s.find("SR-13"); val bad = rows.filter { it.fold.length >= 2 && it.batch.any(Char::isLetterOrDigit) }.filter { r -> s.find(r.batch, 400).none { it.id == r.id } }
        assertTrue(bad.isEmpty(), "${bad.size} not found: ${bad.take(5).map { it.batch }}")
        assertTrue(s.find("SR-13").all { "SR13" in it.bare }, "only batches when a batch was typed"); assertTrue(rows.none { it.brand.lowercase().trim('.', ' ') in setOf("nil", "na", "none") })
        assertEquals("SR-13", s.find("sr 13").first().batch); assertEquals("SR-13", s.find("SR-l3").first().batch); assertTrue(s.find("coldrif").any { it.batch == "SR-13" })
        assertTrue(s.find("").isEmpty() && s.find("?").isEmpty() && s.find("ZZQQ99887766").isEmpty()); assertTrue(s.month(official.month).size >= 300)
    }
    @Test fun `a search takes less than a tenth of a second`() {
        val s = Search(rows); s.find("para"); val ms = listOf("p", "pa", "para", "paracetamol", "SR", "SR-13", "2505", "himachal", "a b c").map { q -> val t = System.nanoTime(); s.find(q); (System.nanoTime() - t) / 1_000_000 }
        println("search ms $ms"); assertTrue(ms.max() < 100, "$ms")
    }
    @Test fun `what is kept comes back, and the file shows nothing`() {
        val f = File(dir, "mine"); assertTrue(Vault(f) { key }.read().isEmpty()); Vault(f) { key }.write(two); Vault(f) { key }.write(two)
        val v = Vault(f) { key }; assertEquals(two.map { it.name + it.batch + it.exp + it.text }, v.read().map { it.name + it.batch + it.exp + it.text }); assertFalse(v.lost)
        val full = Kept("A", "B1", "2027-01", "PRINT", "2026-12-31", Contents(listOf(Part("paracetamol", "500 mg"), Part("caffeine")), true, "tablet"), Answer.NEAR, "row7").edit(batch = "B2", exp = "")
        Vault(f) { key }.write(listOf(full), false); val w = Vault(f) { key }; val k = w.read().single(); assertEquals(false, w.child)
        assertEquals("B2 B1 2027-01 NEAR row7", "${k.batch} ${k.seen!!.batch} ${k.seen!!.exp} ${k.said} ${k.row}"); assertEquals("paracetamol 500 mg, caffeine , true tablet", k.contents.parts.joinToString(", ") { "${it.name} ${it.amount}" } + ", ${k.contents.whole} ${k.contents.form}")
        Vault(f) { key }.write(two)
        val raw = f.readBytes().toString(Charsets.ISO_8859_1); for (w in listOf("Samplex", "SAMPLEX", "QZX90817", "batch")) assertFalse(w in raw, w)
        val once = f.readBytes(); Vault(f) { key }.write(two); assertFalse(once.contentEquals(f.readBytes()), "the same number must never be used twice")
    }
    @Test fun `a changed, cut or foreign file does not open and is not deleted`() {
        val f = File(dir, "mine"); Vault(f) { key }.write(two); val good = f.readBytes()
        val bad = listOf(good.copyOf(good.size - 1), good.copyOf().also { it[20] = (it[20] + 1).toByte() }, good.copyOf(5), ByteArray(0), byteArrayOf(-3, 1, 2), "hello there".toByteArray())
        for (b in bad) { f.writeBytes(b); val v = Vault(f) { key }; assertTrue(v.read().isEmpty()); assertTrue(v.lost); assertTrue(File(dir, "mine.broken").readBytes().contentEquals(b)) }
        f.writeBytes(good); val other = Vault(f) { KeyGenerator.getInstance("AES").generateKey() }; assertTrue(other.read().isEmpty() && other.lost)
    }
}
