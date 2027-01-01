package drugsafe.reader

import drugsafe.page.textFile

fun clockMs(): Long = kotlin.js.Date.now().toLong()
fun textOf(name: String): String = textFile(name)
