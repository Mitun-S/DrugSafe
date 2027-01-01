package drugsafe.brain

import drugsafe.reader.Letter
import drugsafe.reader.Line
import drugsafe.reader.Quad
import drugsafe.reader.Reading

/** What a QR code, DataMatrix or bar code on the pack says. Since August 2023 the 300 largest brands in India must carry batch and expiry in it.
 *  The text is data: it is never opened, never run and never shown as a link. */
object PackCode {
    private val part = Regex("\\((\\d{2,4})\\)([^(]*)")

    /** Null when the code holds no batch, like a bar code with only the product number. */
    fun read(text: String): Fields? {
        if (text.length > 2000) return null
        val gs1 = part.findAll(text).associate { it.groupValues[1] to it.groupValues[2].trim() }
        if (text.startsWith("(") && gs1["10"] != null) return fields(gs1.getValue("10"), day(gs1["17"]), day(gs1["11"]))
        // GS1 Digital Link: https://.../01/08901234567894/10/AB123?17=270331
        Regex("^https?://\\S+?/01/\\d{8,14}\\S*?/10/([A-Za-z0-9._%\\-]{1,30})").find(text)?.let { m ->
            return fields(m.groupValues[1].replace("%2F", "/", true), day(Regex("[?&]17=(\\d{6})").find(text)?.groupValues?.get(1)), day(Regex("[?&]11=(\\d{6})").find(text)?.groupValues?.get(1)))
        }
        if (Regex("^\\s*https?://\\S+\\s*$").matches(text)) return null
        // Words with labels, one under the other or parted by signs: "Batch No: AB123 | Exp: 03/2027"
        val lines = text.split(Regex("[\\r\\n|;,\\t]+|\\s{3,}")).filter { it.isNotBlank() }.take(40).mapIndexed { i, s -> line(s.trim(), i) }
        val f = Pick.fields(lines)
        return if (f.labelled && f.spots.isNotEmpty()) Fields(f.spots.take(1), true, f.exp, f.mfg, "", true) else null
    }

    private fun day(s: String?): String {
        if (s == null || !Regex("\\d{6}").matches(s)) return ""
        return if (s.substring(2, 4) in "01".."12") "20${s.substring(0, 2)}-${s.substring(2, 4)}" else ""
    }

    private fun fields(batch: String, exp: String, mfg: String): Fields? {
        val b = batch.trim().uppercase()
        if (b.length !in 1..30 || b.none { it.isLetterOrDigit() }) return null
        return Fields(listOf(Spot(line(b, 0), 0, b.length - 1, b)), true, exp, mfg, "", true)
    }

    /** A line without any doubt: every letter has one step for itself. */
    private fun line(s: String, row: Int): Line {
        val n = Reading.LETTERS.size; val table = FloatArray(maxOf(1, s.length * 2) * n)
        val letters = s.mapIndexed { i, c -> table[i * 2 * n + maxOf(0, Reading.LETTERS.indexOf(c))] = 1f; table[(i * 2 + 1) * n] = 1f; Letter(c, i * 2, i * 2, 1f) }
        val y = row * 100f
        return Line(s, letters, Quad(floatArrayOf(0f, s.length * 10f, s.length * 10f, 0f), floatArrayOf(y, y, y + 20, y + 20)), table, maxOf(1, s.length * 2), 1f)
    }
}
