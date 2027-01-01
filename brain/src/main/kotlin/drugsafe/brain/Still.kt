package drugsafe.brain

import drugsafe.reader.Page
import drugsafe.reader.Sight
import drugsafe.reader.clockMs

/** One photo from the phone instead of the live camera. It is looked at up to three times, each time finer. Three looks at one photo repeat its mistakes,
 *  so "not listed" is said only when every letter was read without doubt; otherwise the person is asked to scan the pack itself. */
object Still {
    const val LIMIT = 6_000L
    val LOOKS = listOf(640 to 24, Live.SIDE to Live.LINES, 1280 to Live.LINES)

    /** [read] runs the reader: on the phone it waits for it, on the live page it gives way until the answer is there. */
    inline fun check(rows: List<Row>, sight: Sight, codes: List<String>, limitMs: Long = LIMIT, noinline clock: () -> Long = ::clockMs, read: (left: Long, lines: Int, side: Int) -> Page): Step {
        val scan = Scan(rows, limitMs = limitMs, clock = clock); var step: Step = Step.Going
        for ((side, lines) in LOOKS) { if (step !is Step.Going || scan.left < 100) break; step = scan.add(read(scan.left, lines, side), sight, codes) }
        return answer(scan, if (step is Step.Going) scan.end() else step)
    }

    fun answer(scan: Scan, step: Step): Step {
        // A scrap of print without a label beside it, read with doubt, is no batch: found on a real pack that showed none.
        val done = step as? Step.Done ?: return step; val sure = scan.frames.sure(done.pack.batches.first())
        return if (!sure && (done.verdict.answer == Answer.NOT_LISTED || !scan.frames.labelled)) Step.Tell(Hint.AGAIN, done.ms) else done
    }
}
