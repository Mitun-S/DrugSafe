package drugsafe.brain

import kotlinx.serialization.json.*
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/** One line of the official failed-batch lists. */
class Row(
    val id: String, val batch: String, val product: String, val brand: String, val maker: String, val mfg: String, val exp: String,
    val reason: String, val group: String, val kind: String, val months: List<String>, val lab: String, val state: String,
) {
    val bare = Codes.bare(batch); val fold = Codes.fold(batch)
    val makerWords by lazy(LazyThreadSafetyMode.NONE) { Names.telling(maker) }
    val nameWords by lazy(LazyThreadSafetyMode.NONE) { Names.telling("$product $brand") }
}

class Official(val month: String, val rows: List<Row>, val missing: List<String>)

class BadList(why: String) : Exception(why)

object Lists {
    const val PUBLIC_KEY = "1719c4b923c0c40fa7c81e0c9c097ff27c34fce563714c48236fcd44a5801487"
    private const val BIGGEST = 40_000_000

    private fun hex(s: String): ByteArray { if (s.length % 2 != 0) throw BadList("seal"); return ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }

    /** True only when these exact bytes were sealed with our key. */
    fun sealed(file: ByteArray, seal: String, key: String = PUBLIC_KEY): Boolean = try {
        val s = hex(seal)
        s.size == 64 && Ed25519Signer().run { init(false, Ed25519PublicKeyParameters(hex(key), 0)); update(file, 0, file.size); verifySignature(s) }
    } catch (_: Exception) { false }

    /** Reads the manifest, checks every seal, and joins the monthly additions. Throws [BadList] and uses nothing if one file is wrong. */
    fun open(manifest: ByteArray, key: String = PUBLIC_KEY, file: (String) -> ByteArray): Official {
        val files = Json.parseToJsonElement(manifest.decodeToString()).jsonObject["files"]!!.jsonArray.map { it.jsonObject }.sortedBy { it.text("month") }
        if (files.isEmpty()) throw BadList("empty")
        val all = LinkedHashMap<String, Row>(); var missing = emptyList<String>()
        for (f in files) {
            val name = f.text("file")
            if (!Regex("[a-z]+-\\d{4}-\\d{2}\\.json").matches(name)) throw BadList("name")
            val bytes = file(name)
            if (bytes.size > BIGGEST) throw BadList("size")
            if (!sealed(bytes, f.text("sig"), key)) throw BadList("seal")
            val j = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
            if (j.text("month") != f.text("month")) throw BadList("month")
            val at = j["cols"]!!.jsonArray.mapIndexed { i, c -> c.jsonPrimitive.content to i }.toMap()
            for (line in j["rows"]!!.jsonArray) {
                val r = line.jsonArray
                fun t(k: String) = at[k]?.let { r[it].jsonPrimitive.contentOrNull } ?: ""
                val months = r[at.getValue("months")].jsonArray.map { it.jsonPrimitive.content }
                val old = all[t("id")]
                all[t("id")] = Row(t("id"), t("batch"), t("product"), t("brand"), t("maker"), t("mfg"), t("exp"), t("reason"), t("group"),
                    if (old?.kind == "S") "S" else t("kind"), ((old?.months ?: emptyList()) + months).distinct(), t("lab"), t("state"))
            }
            missing = j["missing"]?.jsonObject?.get(j.text("month"))?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
        }
        return Official(files.last().text("month"), all.values.toList(), missing)
    }

    private fun JsonObject.text(k: String) = this[k]?.jsonPrimitive?.contentOrNull ?: ""
}
