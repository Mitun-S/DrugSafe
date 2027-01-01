package drugsafe.reader

/** What only the phone and the JVM can do. The live page has its own file with the same names; everything else is shared, line for line. */
fun clockMs(): Long = System.nanoTime() / 1_000_000
/** A small text file that comes with the code. */
fun textOf(name: String): String = Platform::class.java.getResourceAsStream("/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
private object Platform
