package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Picture
import drugsafe.reader.Reader
import drugsafe.reader.Sight
import drugsafe.reader.look

/** One photo from the phone instead of the live camera. It is looked at up to three times, each time finer. Three looks at one photo repeat its mistakes,
 *  so "not listed" is said only when every letter was read without doubt; otherwise the person is asked to scan the pack itself. */
object Still {
    const val LIMIT = 6_000L
    private val LOOKS = listOf(640 to 24, Live.SIDE to Live.LINES, 1280 to Live.LINES)

    fun check(reader: Reader, p: Picture, rows: List<Row>, codes: List<String> = emptyList(), limitMs: Long = LIMIT, clock: () -> Long = { System.nanoTime() / 1_000_000 }) = check(rows, look(p), codes, limitMs, clock) { left, lines, side -> reader.read(p, left, Pick::cut, lines, side) }

    internal fun check(rows: List<Row>, sight: Sight, codes: List<String>, limitMs: Long, clock: () -> Long, read: (left: Long, lines: Int, side: Int) -> Page): Step {
        val scan = Scan(rows, limitMs = limitMs, clock = clock); var step: Step = Step.Going
        for ((side, lines) in LOOKS) { if (step !is Step.Going || scan.left < 100) break; step = scan.add(read(scan.left, lines, side), sight, codes) }
        if (step is Step.Going) step = scan.end()
        // A scrap of print without a label beside it, read with doubt, is no batch: found on a real pack that showed none.
        val done = step as? Step.Done ?: return step; val sure = scan.frames.sure(done.pack.batches.first())
        return if (!sure && (done.verdict.answer == Answer.NOT_LISTED || !scan.frames.labelled)) Step.Tell(Hint.AGAIN, done.ms) else done
    }
}
