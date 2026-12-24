package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalTurnTest {
    private val heard = mutableListOf<String>()
    private var alarm: (() -> Unit)? = null
    private var done: (() -> Unit)? = null
    private val turn = LocalTurn(Deadline { delay, fire ->
        assertEquals(2_000L, delay)
        alarm = fire
        return@Deadline { alarm = null }
    }) { release ->
        heard += "cue"
        done = release
    }

    @Test fun delayedAnswerWaitsForCueAndOnlyFirstAnswerRuns() {
        turn.start()
        turn.start()
        assertEquals(emptyList<String>(), heard)
        val due = requireNotNull(alarm)
        due()
        turn.finish { heard += "answer" }
        turn.finish { heard += "duplicate" }
        assertEquals(listOf("cue"), heard)
        done?.invoke()
        done?.invoke()
        due()
        turn.start()
        turn.finish { heard += "late" }
        assertEquals(listOf("cue", "answer"), heard)
    }

    @Test fun fastAnswerDisarmsTimerAndRejectsLateDispatch() {
        turn.start()
        val late = requireNotNull(alarm)
        turn.finish { heard += "answer" }
        assertEquals(null, alarm)
        late()
        assertEquals(listOf("answer"), heard)
    }

    @Test fun earlyRefusalNeedsNoTimerAndCanOnlyPlayOnce() {
        turn.finish { heard += "refusal" }
        turn.start()
        turn.finish { heard += "late" }
        assertEquals(null, alarm)
        assertEquals(listOf("refusal"), heard)
    }

    @Test fun stopBeforeStartPermanentlySuppressesCallbacks() {
        turn.cancel()
        turn.start()
        alarm?.invoke()
        turn.finish { heard += "late" }
        assertEquals(emptyList<String>(), heard)
    }

    @Test fun stopBeforeCueRejectsLateResultAndQueuedTimer() {
        turn.start()
        val late = requireNotNull(alarm)
        turn.cancel()
        late()
        turn.finish { heard += "late" }
        assertEquals(null, alarm)
        assertEquals(emptyList<String>(), heard)
    }

    @Test fun stopDuringCueDropsQueuedAnswerEvenIfCompletionArrives() {
        turn.start()
        alarm?.invoke()
        turn.finish { heard += "queued" }
        turn.cancel()
        turn.cancel()
        done?.invoke()
        turn.finish { heard += "late" }
        assertEquals(listOf("cue"), heard)
    }

    @Test fun cueCanFinishBeforeAnswer() {
        turn.start()
        alarm?.invoke()
        done?.invoke()
        turn.finish { heard += "answer" }
        assertEquals(listOf("cue", "answer"), heard)
    }

    @Test fun synchronousCueFailureDoesNotStrandAnswer() {
        val broken = LocalTurn(Deadline { _, fire ->
            alarm = fire
            return@Deadline {}
        }) {
            heard += "attempt"
            throw IllegalStateException()
        }
        broken.start()
        alarm?.invoke()
        broken.finish { heard += "answer" }
        assertEquals(listOf("attempt", "answer"), heard)
    }

    @Test fun synchronousCompletionMayReleaseAReentrantAnswerOnlyOnce() {
        lateinit var active: LocalTurn
        active = LocalTurn(Deadline { _, fire ->
            alarm = fire
            return@Deadline {}
        }) { complete ->
            active.finish {
                heard += "answer"
                active.finish { heard += "nested" }
            }
            heard += "cue"
            complete()
        }
        active.start()
        alarm?.invoke()
        assertEquals(listOf("cue", "answer"), heard)
    }
}
