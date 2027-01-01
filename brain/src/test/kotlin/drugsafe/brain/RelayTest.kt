package drugsafe.brain

import com.google.zxing.BinaryBitmap
import com.google.zxing.LuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import java.util.Random
import kotlin.test.*
import kotlinx.serialization.json.*
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/** A list goes from one phone to another as moving QR codes. The other phone has lost pictures, wrong pictures and bad people in front of it. */
class RelayTest {
    private val dir = File.createTempFile("lists", "").let { it.delete(); it }
    @AfterTest fun clean() { dir.deleteRecursively() }
    private val file = { n: String -> File(lists, n).readBytes() }
    private val entries = Json.parseToJsonElement(file("manifest.json").decodeToString()).jsonObject["files"]!!.jsonArray
    private fun manifest(vararg e: JsonElement) = buildJsonObject { put("files", JsonArray(e.toList())) }.toString().encodeToByteArray()
    /** A phone whose app came with the lists up to October only. */
    private fun october(d: File = dir) = ListStore(d) { n -> if (n == "manifest.json") manifest(entries[0]) else file(n) }
    private val giver = ListStore(File(dir, "giver"), own = file); private val packet by lazy { Relay.wrap(giver.pass(official)) }
    private fun why(block: () -> Unit) = assertFailsWith<NotTaken> { block() }.why

    @Test fun `a phone with October gets November and keeps it`() {
        val s = october(); val have = s.open(); assertEquals("2026-10", have.month)
        val now = s.take(packet, have); assertEquals("2026-11", now.month); assertEquals(official.rows.size, now.rows.size)
        assertEquals("2026-11", october().open().month, "after a restart"); assertEquals(official.rows.map { it.id }.toSet(), october().open().rows.map { it.id }.toSet())
        assertEquals(NotTaken.Why.OLD, why { s.take(packet, now) }); assertEquals(1, s.pass(now).size, "and it can pass the list on itself")
        assertContentEquals(packet, Relay.wrap(october().pass(now)), "the same bytes as from the first phone")
    }

    @Test fun `it arrives although three of ten pictures are lost`() {
        val r = Random(42); val counts = ArrayList<Double>(); val real = Relay.Sender(packet); println("packet ${packet.size} bytes, ${real.blocks} parts, ${Relay.squares(real.part(0)).size} squares wide")
        repeat(200) { run ->
            val p = if (run < 10) packet else ByteArray(1 + r.nextInt(30_000)).also(r::nextBytes); val s = Relay.Sender(p); val to = Relay.Receiver(); var i = r.nextInt(500); var shown = 0; var got: ByteArray? = null
            while (got == null) { shown++; check(shown < s.blocks * 5 + 60) { "run $run never ended" }; if (r.nextInt(10) >= 3) got = to.add(s.part(i)); i++ }
            assertContentEquals(p, got); counts += shown.toDouble() / s.blocks
        }
        println("pictures needed for each part, 200 runs: ${"%.2f".format(java.util.Locale.ROOT, counts.sorted()[100])} in the middle")
    }

    @Test fun `every drawn code is read back byte for byte`() {
        if (System.getenv("FRAMES") != null) File("build/november.list").writeBytes(packet)
        val s = Relay.Sender(packet); val to = Relay.Receiver(); var out: ByteArray? = null
        for (i in 0 until s.blocks + 20) { val part = s.part(i); val q = Relay.squares(part); val k = 4; val w = (q.size + 8) * k
            val light = object : LuminanceSource(w, w) { override fun getRow(y: Int, row: ByteArray?) = ByteArray(w) { x -> dot(x, y) }; override fun getMatrix() = ByteArray(w * w) { dot(it % w, it / w) }
                private fun dot(x: Int, y: Int): Byte = if (q.getOrNull(y / k - 4)?.getOrNull(x / k - 4) == true) 0 else -1 }
            if (System.getenv("FRAMES") != null) { val dots = light.matrix; val im = java.awt.image.BufferedImage(w, w, java.awt.image.BufferedImage.TYPE_INT_RGB); for (y in 0 until w) for (x in 0 until w) im.setRGB(x, y, if (dots[y * w + x].toInt() == 0) 0 else 0xFFFFFF)
                File("build/frames").mkdirs(); javax.imageio.ImageIO.write(im, "png", File("build/frames/%03d.png".format(i))) } // for the emulator, which holds them before its camera
            val back = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(light)), mapOf(com.google.zxing.DecodeHintType.PURE_BARCODE to true)); assertContentEquals(part, (back.resultMetadata[com.google.zxing.ResultMetadataType.BYTE_SEGMENTS] as List<*>).single() as ByteArray); if (out == null) out = to.add(part) }
        assertContentEquals(packet, out)
    }

    @Test fun `nothing damaged and nobody else's list is taken`() {
        val s = october(); val have = s.open(); val r = Random(42); val key = Ed25519PrivateKeyParameters(java.security.SecureRandom())
        fun seal(b: ByteArray) = Ed25519Signer().run { init(true, key); update(b, 0, b.size); generateSignature() }.joinToString("") { "%02x".format(it) }
        val good = giver.pass(official).single(); val text = good.raw.decodeToString(); val bomb = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { z -> repeat(700) { z.write(ByteArray(65_536) { 32 }) } } }.toByteArray()
        val bad = listOf(Relay.wrap(listOf(Sealed("", good.sig, text.replaceFirst("2026-11", "2026-12").encodeToByteArray()))), Relay.wrap(listOf(Sealed("", seal(good.raw), good.raw))), Relay.wrap(emptyList()), bomb, ByteArray(0), ByteArray(4_000_000), ByteArray(900).also(r::nextBytes),
            packet.copyOf(packet.size - 9), Relay.wrap(listOf(Sealed("", good.sig, "[".repeat(60_000).encodeToByteArray())))) + List(200) { packet.copyOf().also { p -> val i = 12 + r.nextInt(p.size - 12); p[i] = (p[i].toInt() xor (1 shl r.nextInt(8))).toByte() } }
        for ((i, b) in bad.withIndex()) assertEquals(NotTaken.Why.BAD, why { s.take(b, have) }, "packet $i")
        assertEquals("2026-10", october().open().month, "the list in use is unchanged"); assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".list") })
        val to = Relay.Receiver(); val from = Relay.Sender(packet); repeat(2000) { assertNull(to.add(ByteArray(r.nextInt(500)).also(r::nextBytes))) }
        to.add(from.part(0)); to.add(Relay.Sender(ByteArray(9000)).part(1)); assertEquals(1, to.got, "one stray code does not throw the work away")
        // One false part: the packet is refused as a whole and the work begins again.
        var out: ByteArray? = null; for (i in 1 until from.blocks) out = to.add(from.part(i).also { if (i == 7) it[40] = (it[40] + 1).toByte() }); assertNull(out); assertEquals(0, to.got)
        for (i in 0 until from.blocks) out = to.add(from.part(i)); assertContentEquals(packet, out)
    }

    @Test fun `a month left out is refused, and a damaged saved list does not stop the app`() {
        val key = Ed25519PrivateKeyParameters(java.security.SecureRandom()); val pub = key.generatePublicKey().encoded.joinToString("") { "%02x".format(it) }
        fun sealed(m: String, b: ByteArray) = Sealed(m, Ed25519Signer().run { init(true, key); update(b, 0, b.size); generateSignature() }.joinToString("") { "%02x".format(it) }, b)
        val base = sealed("2026-10", file("base-2026-10.json")); val nov = file("update-2026-11.json").decodeToString(); fun month(m: String) = sealed(m, nov.replace("\"2026-11\"", "\"$m\"").encodeToByteArray())
        val s = ListStore(dir, pub) { n -> if (n == "manifest.json") manifest(buildJsonObject { put("file", "base-2026-10.json"); put("month", "2026-10"); put("sig", base.sig) }) else base.raw }
        val have = s.open(); assertEquals(NotTaken.Why.GAP, why { s.take(Relay.wrap(listOf(month("2026-12"))), have) })
        assertEquals("2026-12", s.take(Relay.wrap(listOf(month("2026-12"), month("2026-11"))), have).month, "both months together are fine, in any order"); assertEquals("2026-12", s.open().month)
        val f = File(dir, "2026-12.list"); f.writeBytes(f.readBytes().also { it[5000] = (it[5000] + 1).toByte() }); assertEquals("2026-10", s.open().month); f.writeText("x"); assertEquals("2026-11", s.open().month)
    }
}
