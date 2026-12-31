package drugsafe.brain

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.*

/** The words on the screens, in three languages: short, complete, and never a promise. */
class WordsTest {
    private fun words(folder: String): Map<String, String> { val d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("../app/src/main/res/$folder/strings.xml")).documentElement
        return listOf("string", "item").flatMap { tag -> d.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) } } }.associate { n -> (n.attributes.getNamedItem("name")?.nodeValue ?: "${n.parentNode.attributes.getNamedItem("name").nodeValue}/${n.attributes.getNamedItem("quantity").nodeValue}") to n.textContent } }
    private val all = listOf("values", "values-ta", "values-hi").associateWith(::words)

    @Test fun `at most 12 words in a sentence`() { val long = all.flatMap { (l, w) -> w.flatMap { (k, v) -> v.split(Regex("[.।?!](?:\\s|$)")).filter { s -> s.trim().split(Regex("\\s+")).size > 12 }.map { "$l $k: $it" } } }; assertTrue(long.isEmpty(), long.joinToString("\n")) }
    @Test fun `every language has every text with the same places for numbers`() { val en = all.getValue("values"); val place = Regex("%\\d\\\$[sd]")
        for ((l, w) in all) { assertEquals(en.keys.map { it.substringBefore('/') }.toSet(), w.keys.map { it.substringBefore('/') }.toSet(), l); for ((k, v) in w) en[k]?.let { assertEquals(place.findAll(it).map { m -> m.value }.toSet(), place.findAll(v).map { m -> m.value }.toSet(), "$l $k") } } }
    /** Nothing may say or hint that a medicine is fine, and no long dashes. */
    @Test fun `no promise`() { val no = Regex("(?i)\\b(safe|safely|genuine|good|fine|approved|verified|trusted|okay)\\b|[–—]|பாதுகாப்பான|सुरक्षित"); val bad = all.flatMap { (l, w) -> w.filter { no.containsMatchIn(it.value) }.map { "$l ${it.key}: ${it.value}" } }; assertTrue(bad.isEmpty(), bad.joinToString("\n")) }
}
