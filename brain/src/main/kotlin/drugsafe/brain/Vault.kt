package drugsafe.brain

import kotlinx.serialization.json.*
import java.io.File
import java.io.IOException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** My medicines on the phone, encrypted with a key that never leaves it (AES-GCM). A changed file does not open. */
class Vault(private val file: File, private val key: () -> SecretKey) {
    /** The saved file could not be opened. It is put aside, not deleted, and the person is told. */
    var lost = false; private set
    /** A child under 16 lives here: yes, no, or not asked yet. */
    var child: Boolean? = null; private set

    fun read(): List<Kept> {
        if (!file.exists()) return emptyList()
        return try {
            val b = file.readBytes(); val c = Cipher.getInstance(HOW); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 1, b[0].toInt()))
            val j = Json.parseToJsonElement(c.doFinal(b, 1 + b[0], b.size - 1 - b[0]).decodeToString()); child = (j as? JsonObject)?.get("child")?.jsonPrimitive?.booleanOrNull
            ((j as? JsonObject)?.get("packs") ?: j).jsonArray.map(::pack) // before version 70 the file held only the packs
        } catch (_: Exception) { lost = true; val aside = File(file.path + ".broken"); aside.delete(); file.renameTo(aside); emptyList() }
    }

    /** First written beside the old file, then put in its place, so an empty battery cannot destroy both. */
    @Synchronized fun write(all: List<Kept>, child: Boolean? = this.child) {
        val text = buildJsonObject { put("child", child); put("packs", buildJsonArray { for (k in all) add(json(k)) }) }.toString()
        val c = Cipher.getInstance(HOW); c.init(Cipher.ENCRYPT_MODE, key()); val body = c.doFinal(text.encodeToByteArray())
        val new = File(file.path + ".new"); new.outputStream().use { it.write(c.iv.size); it.write(c.iv); it.write(body); it.fd.sync() }
        if (!new.renameTo(file)) { file.delete(); if (!new.renameTo(file)) throw IOException("My medicines could not be saved") }
        this.child = child
    }

    private fun json(k: Kept): JsonObject = buildJsonObject { put("name", k.name); put("batch", k.batch); put("exp", k.exp); put("text", k.text); put("added", k.added)
        put("parts", buildJsonArray { for (p in k.contents.parts) add(buildJsonArray { add(p.name); add(p.amount) }) }); put("whole", k.contents.whole); put("form", k.contents.form); k.said?.let { put("said", it.name) }; put("row", k.row); k.seen?.let { put("seen", json(it)) } }
    private fun pack(e: JsonElement): Kept { val o = e.jsonObject; fun t(k: String) = o[k]?.jsonPrimitive?.contentOrNull ?: ""
        val parts = o["parts"]?.jsonArray ?: return Kept(t("name"), t("batch"), t("exp"), t("text"), t("added"))
        return Kept(t("name"), t("batch"), t("exp"), t("text"), t("added"), Contents(parts.map { Part(it.jsonArray[0].jsonPrimitive.content, it.jsonArray[1].jsonPrimitive.content) }, t("whole") == "true", t("form")),
            Answer.entries.firstOrNull { it.name == t("said") }, t("row"), o["seen"]?.let(::pack)) }

    private companion object { const val HOW = "AES/GCM/NoPadding" }
}
