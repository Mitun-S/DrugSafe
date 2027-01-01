package drugsafe.reader

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class Setup(val side: Int = 640, val threads: Int = 4, val most: Int = 24, val ink: Float = Reading.INK, val sure: Float = Reading.SURE, val spread: Float = Reading.SPREAD, val gap: Float = Reading.GAP, val tune: (OrtSession.SessionOptions) -> Unit = {})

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
        setSessionLogLevel(ai.onnxruntime.OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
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

    /** [cut] picks the lines whose rest is missing: "B.No." with nothing after it. Then the print is followed further along the same line.
     *  [found] hears where print is before it is read.
     *  Beside each line it says how far to go back as well, in line heights, for labels that lost their first letters. */
    fun read(p: Picture, limitMs: Long, cut: (List<Line>) -> List<Pair<Line, Float>> = { emptyList() }, most: Int = setup.most, side: Int = setup.side, found: (List<Quad>) -> Unit = {}): Page {
        val t0 = System.nanoTime()
        fun since(t: Long) = (System.nanoTime() - t) / 1_000_000
        if (limitMs <= 0) return Page(emptyList(), emptyList(), false, Times(0, 0, 0))
        Limit(limitMs).use { limit ->
            val boxes = try { seek(p, limit, side) } catch (e: Exception) { if (limit.left() > 0) throw e; null }
            val t1 = System.nanoTime(); val findMs = since(t0)
            if (boxes == null) return Page(emptyList(), emptyList(), false, Times(findMs, 0, findMs))
            found(boxes) // the screen can show at once where print is
            var whole = true
            fun all(quads: List<Quad>): List<Line?> = quads.map { q -> team.submit(Callable { line(p, q, limit.run) }) }.map { j -> try { j.get() } catch (e: Exception) { whole = false; if (limit.left() > 5) throw e; null } }
            val lines = Reading.lines(Reading.order(boxes, most), cut, ::all)
            if (limit.left() <= 0) whole = false
            return Reading.page(lines, boxes, whole, Times(findMs, since(t1), since(t0)), p)
        }
    }

    private fun seek(p: Picture, limit: Limit, side: Int): List<Quad> {
        val s = Reading.sheet(p, side) { limit.left() > 0 } ?: throw TimeoutException()
        return Reading.found(run(find, s, limit.run), s, p, setup.ink, setup.sure, setup.spread, setup.gap)
    }

    private fun line(p: Picture, q: Quad, run: OrtSession.RunOptions) = Reading.decode(run(spell, Reading.strip(p, q), run), q)

    private fun run(model: OrtSession, s: Sheet, run: OrtSession.RunOptions): FloatArray =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(s.x), longArrayOf(1, 3, s.tall.toLong(), s.wide.toLong())).use { t -> model.run(mapOf(model.inputNames.first() to t), run).use { floats(it) } }

    private fun floats(r: OrtSession.Result): FloatArray {
        val b = (r[0] as OnnxTensor).floatBuffer
        return FloatArray(b.remaining()).also { b.get(it) }
    }

    override fun close() { guard.shutdownNow(); team.shutdown(); team.awaitTermination(4, TimeUnit.SECONDS); find.close(); spell.close() }

    companion object { val LETTERS get() = Reading.LETTERS }
}
