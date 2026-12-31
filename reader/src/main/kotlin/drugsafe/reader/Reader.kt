package drugsafe.reader

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** One letter that was read, and the steps of the table it came from. */
class Letter(val c: Char, val from: Int, var to: Int, var p: Float)

/** One line of print. [table] holds the chance of every letter at every step, so a listed code can be tried against it. */
class Line(val text: String, val letters: List<Letter>, val quad: Quad, val table: FloatArray, val steps: Int, val sure: Float)

class Times(val find: Long, val read: Long, val all: Long)

/** What one picture says. [whole] is false when the time was used up before every line was read. */
class Page(val lines: List<Line>, val boxes: List<Quad>, val whole: Boolean, val times: Times)

class Setup(val side: Int = 640, val threads: Int = 4, val most: Int = 24, val tune: (OrtSession.SessionOptions) -> Unit = {})

/** Finds and reads print. [read] never takes longer than the time it is given: the models are stopped in the middle if they must be. */
class Reader(finder: ByteArray, letters: ByteArray, private val setup: Setup = Setup()) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
    private val find = options(setup.threads).use { env.createSession(finder, it) }
    private val spell = options(1).use { env.createSession(letters, it) } // one thread for a line, several lines at once
    private val team = Executors.newFixedThreadPool(setup.threads) { Thread(it, "read").apply { isDaemon = true } }
    private val guard: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { Thread(it, "limit").apply { isDaemon = true } }

    private fun options(threads: Int) = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setup.tune(this)
    }

    /** Stops every model run that uses [run] when the time is over. */
    private inner class Limit(ms: Long) : AutoCloseable {
        val run = OrtSession.RunOptions()
        private var closed = false
        private val end = System.nanoTime() + ms * 1_000_000
        private val alarm = guard.schedule({ synchronized(this) { if (!closed) run.setTerminate(true) } }, ms, TimeUnit.MILLISECONDS)
        fun left() = (end - System.nanoTime()) / 1_000_000
        override fun close() { alarm.cancel(false); synchronized(this) { closed = true; run.close() } }
    }

    fun read(p: Picture, limitMs: Long): Page {
        val t0 = System.nanoTime()
        fun since(t: Long) = (System.nanoTime() - t) / 1_000_000
        if (limitMs <= 0) return Page(emptyList(), emptyList(), false, Times(0, 0, 0))
        Limit(limitMs).use { limit ->
            val found = try { seek(p, limit.run) } catch (e: Exception) { if (limit.left() > 0) throw e; null }
            val t1 = System.nanoTime(); val findMs = since(t0)
            if (found == null) return Page(emptyList(), emptyList(), false, Times(findMs, 0, findMs))
            // Batch and dates are small print: very large letters are read last, and tiny specks not at all.
            val middle = found.map { it.tall }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
            val order = found.filter { it.tall >= 7 && it.wide >= it.tall }.sortedBy { if (it.tall > middle * 2.2f) 1 else 0 }.take(setup.most)
            val jobs = order.map { q -> team.submit(Callable { one(p, q, limit) }) }
            var whole = true
            val lines = jobs.mapNotNull { j -> try { j.get() } catch (e: Exception) { whole = false; if (limit.left() > 5) throw e; null } }
            if (limit.left() <= 0) whole = false
            return Page(lines.filter { it.sure > 0.35f && it.text.isNotBlank() }.sortedBy { it.quad.midY }, found, whole, Times(findMs, since(t1), since(t0)))
        }
    }

    private fun one(p: Picture, q: Quad, limit: Limit): Line {
        val a = line(p, q, limit.run)
        if (a.sure >= 0.72f || limit.left() < 200) return a
        val b = line(p, q.upsideDown(), limit.run) // perhaps the pack is held upside down
        return if (b.sure > a.sure + 0.1f) b else a
    }

    private fun seek(p: Picture, run: OrtSession.RunOptions): List<Quad> {
        val k = minOf(1.5f, setup.side.toFloat() / maxOf(p.width, p.height))
        val w = maxOf(32, (p.width * k / 32).roundToInt() * 32); val h = maxOf(32, (p.height * k / 32).roundToInt() * 32)
        val kx = p.width.toFloat() / w; val ky = p.height.toFloat() / h
        val n = w * h; val x = FloatArray(3 * n); val c = FloatArray(3)
        for (j in 0 until h) for (i in 0 until w) {
            p.sample((i + .5f) * kx - .5f, (j + .5f) * ky - .5f, c)
            val at = j * w + i
            x[at] = (c[0] / 255 - .485f) / .229f; x[n + at] = (c[1] / 255 - .456f) / .224f; x[2 * n + at] = (c[2] / 255 - .406f) / .225f
        }
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 3, h.toLong(), w.toLong())).use { t ->
            find.run(mapOf(find.inputNames.first() to t), run).use { r -> boxes(floats(r), w, h).map { it.scaled(kx, ky) } }
        }
    }

    private fun line(p: Picture, q: Quad, run: OrtSession.RunOptions): Line {
        val w = (TALL * q.wide / maxOf(q.tall, 1f)).roundToInt().coerceIn(48, 960)
        val n = TALL * w; val x = FloatArray(3 * n); val c = FloatArray(3)
        for (j in 0 until TALL) for (i in 0 until w) {
            val u = (i + .5f) / w; val v = (j + .5f) / TALL
            fun at(z: FloatArray) = (1 - v) * ((1 - u) * z[0] + u * z[1]) + v * ((1 - u) * z[3] + u * z[2])
            p.sample(at(q.x) - .5f, at(q.y) - .5f, c)
            for (b in 0..2) x[b * n + j * w + i] = c[b] / 127.5f - 1
        }
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 3, TALL.toLong(), w.toLong())).use { t ->
            spell.run(mapOf(spell.inputNames.first() to t), run).use { r -> decode(floats(r), q) }
        }
    }

    private fun floats(r: OrtSession.Result): FloatArray {
        val b = (r[0] as OnnxTensor).floatBuffer
        return FloatArray(b.remaining()).also { b.get(it) }
    }

    override fun close() { guard.shutdownNow(); team.shutdown(); team.awaitTermination(4, TimeUnit.SECONDS); find.close(); spell.close() }

    companion object {
        private const val TALL = 48 // line height the model was trained on
        /** The model's own letters, in its order. 0 is "nothing here". Every entry is one character, so places in the text and letters agree. */
        val LETTERS: CharArray = Reader::class.java.getResourceAsStream("/letters.txt")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
            .split("\n").mapIndexed { i, s -> if (i == 0) '\u0000' else if (s.length == 1) s[0] else '?' }.toCharArray()

        /** The likeliest letter at each step. Repeats and "nothing" fall away. */
        fun decode(table: FloatArray, q: Quad): Line {
            val n = LETTERS.size; val steps = table.size / n; val out = ArrayList<Letter>(); var last = 0
            for (t in 0 until steps) {
                var k = 0; val row = t * n
                for (c in 1 until n) if (table[row + c] > table[row + k]) k = c
                val p = table[row + k]
                if (k != 0 && k == last) out.last().let { it.to = t; if (p > it.p) it.p = p } else if (k != 0) out += Letter(LETTERS[k], t, t, p)
                last = k
            }
            val sure = if (out.isEmpty()) 0f else (out.sumOf { it.p.toDouble() } / out.size).toFloat()
            return Line(String(CharArray(out.size) { out[it].c }), out, q, table, steps, sure)
        }
    }
}
