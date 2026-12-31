package drugsafe.brain

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import kotlinx.serialization.json.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** One sealed list file, exactly as it was sealed. */
class Sealed(val month: String, val sig: String, val raw: ByteArray)

/** Why a list from another phone was not taken. */
class NotTaken(val why: Why) : Exception(why.name) { enum class Why { OLD, GAP, BAD } }

/** Passing the newest lists from phone to phone as moving QR codes, without internet. The camera misses pictures, so after the plain parts come mixed ones (XOR):
 *  any that arrive fill any that were lost. Nothing here is trusted: the phone that takes a list checks its seal itself. */
object Relay {
    const val BLOCK = 400; internal const val HEAD = 17; private val MAGIC = byteArrayOf(0x44, 0x53, 2)
    private const val PACKET = 3_000_000; private const val OPEN = 20_000_000; private const val BLOCKS = 4000

    fun wrap(files: List<Sealed>): ByteArray {
        val head = buildJsonObject { put("files", buildJsonArray { for (f in files) add(buildJsonObject { put("size", f.raw.size); put("sig", f.sig) }) }) }.toString() + "\n"
        return ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { z -> z.write(head.encodeToByteArray()); for (f in files) z.write(f.raw) } }.toByteArray()
    }

    /** Every file in the packet must carry our seal. The month comes from the sealed text, never from the sender. */
    fun unwrap(packet: ByteArray, key: String = Lists.PUBLIC_KEY): List<Sealed> = try {
        if (packet.size > PACKET) throw IOException("size")
        val all = GZIPInputStream(ByteArrayInputStream(packet)).use { z -> val o = ByteArrayOutputStream(); val b = ByteArray(65_536); while (true) { val n = z.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > OPEN) throw IOException("size") }; o.toByteArray() }
        val end = all.indexOf(10); if (end !in 1..20_000) throw IOException("head")
        val heads = Json.parseToJsonElement(all.decodeToString(0, end)).jsonObject["files"]!!.jsonArray.map { it.jsonObject }.map { it["size"]!!.jsonPrimitive.int to it["sig"]!!.jsonPrimitive.content }
        if (heads.size !in 1..24 || heads.any { it.first < 1 } || heads.sumOf { it.first.toLong() } != (all.size - end - 1).toLong()) throw IOException("sizes")
        var at = end + 1
        heads.map { (size, sig) -> val raw = all.copyOfRange(at, at + size); at += size
            if (!Lists.sealed(raw, sig, key)) throw IOException("seal")
            val month = Json.parseToJsonElement(raw.decodeToString()).jsonObject["month"]!!.jsonPrimitive.content
            if (!Regex("20\\d\\d-(0[1-9]|1[0-2])").matches(month)) throw IOException("month"); Sealed(month, sig, raw) }
    } catch (e: Exception) { throw NotTaken(NotTaken.Why.BAD) } catch (e: StackOverflowError) { throw NotTaken(NotTaken.Why.BAD) }

    private fun mark(packet: ByteArray) = MessageDigest.getInstance("SHA-256").digest(packet).copyOf(6)

    /** Which blocks are mixed in a part. Both phones work it out from the part's number. */
    private fun mix(index: Int, blocks: Int): IntArray {
        if (index in 0 until blocks) return IntArray((blocks + 31) / 32).also { it[index shr 5] = 1 shl (index and 31) }
        var s = (index * -0x61c8864f) xor blocks
        val m = IntArray((blocks + 31) / 32) { s += 0x6d2b79f5; var t = (s xor (s ushr 15)) * (1 or s); t = (t + (t xor (t ushr 7)) * (61 or t)) xor t; t xor (t ushr 14) }
        if (blocks % 32 != 0) m[m.size - 1] = m[m.size - 1] and ((1 shl (blocks % 32)) - 1)
        if (m.all { it == 0 }) m[0] = 1
        return m
    }
    private fun has(m: IntArray, i: Int) = (m[i shr 5] ushr (i and 31)) and 1 == 1

    /** Part 0, 1, 2 and so on, without end. */
    class Sender(private val packet: ByteArray) {
        val blocks = (packet.size + BLOCK - 1) / BLOCK; private val id = mark(packet); private val padded = packet.copyOf(blocks * BLOCK)
        fun part(index: Int): ByteArray {
            val f = ByteArray(HEAD + BLOCK); ByteBuffer.wrap(f).put(MAGIC).put(id).putInt(packet.size).putInt(index); val m = mix(index, blocks)
            for (i in 0 until blocks) if (has(m, i)) for (j in 0 until BLOCK) f[HEAD + j] = (f[HEAD + j].toInt() xor padded[i * BLOCK + j].toInt()).toByte()
            return f
        }
    }

    /** Takes parts in any order. [add] gives the packet once enough have come. */
    class Receiver {
        private var id = ""; private var size = 0; private var stray = 0; private val rows = HashMap<Int, Pair<IntArray, ByteArray>>()
        var blocks = 0; private set
        val got get() = rows.size
        fun add(f: ByteArray): ByteArray? {
            if (f.size != HEAD + BLOCK || !MAGIC.indices.all { f[it] == MAGIC[it] }) return null
            val b = ByteBuffer.wrap(f, 9, 8); val n = b.int; val index = b.int; val new = f.copyOfRange(3, 13).joinToString(",")
            if (n !in 1..PACKET || (n + BLOCK - 1) / BLOCK > BLOCKS || index < 0) return null
            if (new != id) { if (id.isNotEmpty() && ++stray < 3) return null; id = new; size = n; blocks = (n + BLOCK - 1) / BLOCK; rows.clear() } // one stray code does not throw the work away
            stray = 0
            val m = mix(index, blocks); val d = f.copyOfRange(HEAD, f.size)
            for (i in 0 until blocks) if (has(m, i)) { val r = rows[i]; if (r == null) { rows[i] = m to d; break }
                for (j in m.indices) m[j] = m[j] xor r.first[j]; for (j in d.indices) d[j] = (d[j].toInt() xor r.second[j].toInt()).toByte() }
            return if (rows.size == blocks) finish() else null
        }
        private fun finish(): ByteArray? {
            val out = ByteArray(blocks * BLOCK)
            for (i in blocks - 1 downTo 0) { val (m, d) = rows.getValue(i) // every row begins at its own block, so work back from the last
                for (k in i + 1 until blocks) if (has(m, k)) for (j in 0 until BLOCK) d[j] = (d[j].toInt() xor out[k * BLOCK + j].toInt()).toByte()
                d.copyInto(out, i * BLOCK) }
            val packet = out.copyOf(size); val good = id.startsWith(mark(packet).joinToString(",") + ","); id = ""; blocks = 0; rows.clear()
            return packet.takeIf { good } // a false part among them: begin again
        }
    }

    /** The squares of one QR code, true is dark. */
    fun squares(part: ByteArray): Array<BooleanArray> { val m = Encoder.encode(String(part, Charsets.ISO_8859_1), ErrorCorrectionLevel.L).matrix; return Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } } }
}

/** The lists in use: those that came with the app, and newer ones taken from another phone. Each start checks every seal again. */
class ListStore(private val dir: File, private val key: String = Lists.PUBLIC_KEY, private val own: (String) -> ByteArray) {
    private class Entry(val file: String, val month: String, val sig: String)
    private val entries by lazy { Json.parseToJsonElement(own("manifest.json").decodeToString()).jsonObject["files"]!!.jsonArray.map { it.jsonObject }.map { o -> Entry(o.text("file"), o.text("month"), o.text("sig")) }.sortedBy { it.month } }
    private fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
    private fun taken(): List<Sealed> = dir.listFiles { f -> Regex("20\\d\\d-\\d\\d\\.list").matches(f.name) }.orEmpty().sortedBy { it.name }.mapNotNull { f ->
        val b = f.readBytes(); if (b.size < 130) null else Sealed(f.name.take(7), b.decodeToString(0, 128), b.copyOfRange(128, b.size)) }.filter { it.month > entries.last().month }

    private fun join(more: List<Sealed>, have: Official? = null): Official {
        val m = buildJsonObject { put("files", buildJsonArray { for (e in entries) add(one(e.file, e.month, e.sig)); for (s in more) add(one("update-${s.month}.json", s.month, s.sig)) }) }
        return Lists.open(m.toString().encodeToByteArray(), key, have) { n -> more.firstOrNull { "update-${it.month}.json" == n }?.raw ?: own(n) }
    }
    private fun one(file: String, month: String, sig: String) = buildJsonObject { put("file", file); put("month", month); put("sig", sig) }

    /** A damaged taken list never stops the app: then the lists that came with it are used. */
    fun open(): Official { val more = try { taken() } catch (_: Exception) { emptyList() }
        if (more.isNotEmpty()) try { return join(more) } catch (_: BadList) { }
        return Lists.open(own("manifest.json"), key, file = own) }

    /** What this phone can pass on: the monthly additions, not the long first list. */
    fun pass(have: Official): List<Sealed> = (entries.drop(1).map { Sealed(it.month, it.sig, own(it.file)) } + taken()).filter { it.month <= have.month }

    /** Takes what is newer than [have]. A list with a month left out would say "not listed" too often, so it is refused. The new list is opened whole before anything is saved. */
    fun take(packet: ByteArray, have: Official): Official {
        val new = Relay.unwrap(packet, key).sortedBy { it.month }.distinctBy { it.month }.filter { it.month > have.month }
        if (new.isEmpty()) throw NotTaken(NotTaken.Why.OLD)
        var m = have.month; for (s in new) { if (s.month != Lists.next(m)) throw NotTaken(NotTaken.Why.GAP); m = s.month }
        val all = taken().filter { it.month <= have.month } + new; val now = try { join(all, have) } catch (_: BadList) { throw NotTaken(NotTaken.Why.BAD) }
        dir.mkdirs()
        for (s in new) { val f = File(dir, "${s.month}.list"); val w = File(dir, "new"); w.outputStream().use { it.write(s.sig.encodeToByteArray()); it.write(s.raw); it.fd.sync() }; if (!w.renameTo(f)) { f.delete(); if (!w.renameTo(f)) throw IOException("The list could not be saved") } }
        return now
    }
}
