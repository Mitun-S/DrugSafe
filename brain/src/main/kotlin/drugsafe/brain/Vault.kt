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

    fun read(): List<Kept> {
        if (!file.exists()) return emptyList()
        return try {
            val b = file.readBytes(); val c = Cipher.getInstance(HOW); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 1, b[0].toInt()))
            Json.parseToJsonElement(c.doFinal(b, 1 + b[0], b.size - 1 - b[0]).decodeToString()).jsonArray.map { val o = it.jsonObject
                fun t(k: String) = o[k]?.jsonPrimitive?.contentOrNull ?: ""
                Kept(t("name"), t("batch"), t("exp"), t("text"), t("added")) }
        } catch (_: Exception) { lost = true; val aside = File(file.path + ".broken"); aside.delete(); file.renameTo(aside); emptyList() }
    }

    /** First written beside the old file, then put in its place, so an empty battery cannot destroy both. */
    fun write(all: List<Kept>) {
        val text = buildJsonArray { for (k in all) add(buildJsonObject { put("name", k.name); put("batch", k.batch); put("exp", k.exp); put("text", k.text); put("added", k.added) }) }.toString()
        val c = Cipher.getInstance(HOW); c.init(Cipher.ENCRYPT_MODE, key()); val body = c.doFinal(text.encodeToByteArray())
        val new = File(file.path + ".new"); new.outputStream().use { it.write(c.iv.size); it.write(c.iv); it.write(body); it.fd.sync() }
        if (!new.renameTo(file)) { file.delete(); if (!new.renameTo(file)) throw IOException("My medicines could not be saved") }
    }

    private companion object { const val HOW = "AES/GCM/NoPadding" }
}
