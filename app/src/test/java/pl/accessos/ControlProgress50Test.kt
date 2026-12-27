package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ControlProgress50Test {
    private class Alarm(val at: Long, val ring: () -> Unit) {
        var cancelled = false
    }

    private var now = 0L
    private val alarms = mutableListOf<Alarm>()
    private val heard = mutableListOf<String>()
    private val progress = ControlProgress50(::schedule) { heard += it }

    private fun schedule(delay: Long, action: () -> Unit): () -> Unit {
        val alarm = Alarm(now + delay, action)
        alarms += alarm
        return { alarm.cancelled = true }
    }

    private fun advance(to: Long) {
        while (true) {
            val next = alarms.filter { it.at <= to }.minByOrNull { it.at } ?: break
            alarms.remove(next)
            now = next.at
            if (!next.cancelled) next.ring()
        }
        now = to
    }

    @Test fun freshMicrophoneGetsOneBoundedWindowBeforeAProgressCueAndStopCancelsIt() {
        var waiting=true
        val delayed = ControlProgress50(::schedule, { waiting }) { heard += it }
        delayed.start()
        delayed.stage("open")
        advance(2_000)
        assertTrue(heard.isEmpty())
        delayed.stage("search")
        waiting=false
        advance(3_200)
        assertEquals(listOf("Szukam."),heard)
        delayed.close()
        waiting=true
        val cancelled = ControlProgress50(::schedule, { waiting }) { heard += it }
        cancelled.start()
        advance(5_200)
        cancelled.close()
        waiting=false
        advance(7_500)
        assertEquals(1,heard.size)
    }

    @Test fun stillOpeningAtSecondDeadlineSkipsCueAndNeverMutesInput() {
        var waiting=true
        val delayed = ControlProgress50(::schedule, { waiting }) { heard += it }
        delayed.start()
        delayed.stage("open")
        advance(3_200)
        assertTrue(heard.isEmpty())
        waiting=false
        delayed.stage("search")
        advance(8_200)
        assertEquals(listOf("Szukam."),heard)
        delayed.close()
    }

    @Test fun terminalNoticeWaitsOnlyForTheActiveStatusAndIsLostOnInterruption() {
        val notice = ControlHandoff50()
        assertFalse(notice.waiting)
        notice.offer(true) { heard += "rejected" }
        assertTrue(notice.waiting)
        notice.cancel()
        assertFalse(notice.waiting)
        assertFalse(notice.completed())
        notice.offer(true) { assertFalse(notice.waiting); heard += "error" }
        assertTrue(notice.completed())
        assertFalse(notice.completed())
        assertEquals(listOf("error"), heard)
    }

    @Test fun conversationCueFinishesBeforeOpeningAndCannotResurrectStoppedWork() {
        val handoff = ControlHandoff50()
        handoff.offer(true) { heard += "cancelled" }
        assertTrue(heard.isEmpty())
        handoff.cancel()
        assertFalse(handoff.completed())
        handoff.offer(true) { heard += "open" }
        assertTrue(heard.isEmpty())
        assertTrue(handoff.completed())
        assertFalse(handoff.completed())
        assertEquals(listOf("open"),heard)
        handoff.offer(false) { heard += "immediate" }
        assertEquals(listOf("open","immediate"),heard)
    }

    @Test fun noSecondCueTwoSecondsAfterTheConversationJustAnnouncedTheTask() {
        progress.start(alreadySpoke = true)
        progress.stage("search")
        advance(4999)
        assertTrue(heard.isEmpty())
        progress.close()
        advance(5100)
        assertTrue(heard.isEmpty())
    }

    @Test fun beginsQuietlyAndUsesLatestStageWithoutPostponingFirstCue() {
        progress.start()
        progress.stage("open")
        advance(1999)
        progress.start()
        progress.stage("search")
        assertTrue(heard.isEmpty())
        advance(2000)
        assertEquals(listOf("Szukam."), heard)
    }

    @Test fun fastAnswerInvalidatesEvenAnAlreadyDequeuedCue() {
        progress.start()
        val alarm = alarms.single()
        advance(1999)
        progress.close()
        progress.close()
        progress.start()
        progress.stage("error")
        alarm.ring()
        advance(20000)
        assertTrue(alarm.cancelled)
        assertTrue(heard.isEmpty())
    }

    @Test fun repeatsNeitherStaleNorUnchangedStagesAndResumesAfterQuietPeriod() {
        progress.start()
        progress.stage("check")
        val stale = alarms.single()
        advance(2000)
        progress.stage("back")
        progress.stage("verify")
        stale.ring()
        advance(6999)
        assertEquals(listOf("Sprawdzam."), heard)
        advance(7000)
        assertEquals(listOf("Sprawdzam.", "Sprawdzam wynik."), heard)
        progress.stage("verify")
        advance(20000)
        progress.stage("scroll")
        advance(20001)
        assertEquals(listOf("Sprawdzam.", "Sprawdzam wynik.", "Przewijam."), heard)
    }

    @Test fun overdueProgressCannotStartARecorderBetweenActionChecksAndDispatch() {
        var moving=false
        val nav=ControlProgress50(::schedule, { moving }) { heard += it }
        nav.start()
        nav.stage("search")
        advance(7_000) // first cue finished, duplicate suppressed, no timer remains
        nav.stage("verify", dispatching=true)
        assertEquals(listOf("Szukam."),heard)
        moving=true
        advance(7_000)
        assertEquals(listOf("Szukam."),heard)
        moving=false
        nav.stage("back")
        advance(8_200)
        assertEquals(listOf("Szukam.","Wracam."),heard)
        nav.close()
    }

    @Test fun stopAtTheDispatchBoundaryDiscardsALateNotice() {
        progress.start()
        advance(7_000)
        progress.stage("verify", dispatching=true)
        progress.close()
        advance(8_500)
        assertEquals(listOf("Zaczynam."),heard)
    }

    @Test fun stopDuringCooldownInvalidatesPendingChange() {
        progress.start()
        progress.stage("wait")
        advance(2000)
        progress.stage("open")
        val late = alarms.single()
        progress.close()
        late.ring()
        advance(10000)
        assertEquals(listOf("Czekam na odpowiedź."), heard)
    }

    @Test fun arbitraryInputCannotBecomeSpeech() {
        progress.start()
        progress.stage("open\nFikcyjny tekst z ekranu")
        advance(2000)
        assertEquals(listOf("Sprawdzam."), heard)
    }

    @Test fun failureOfVoiceOrTimerDoesNotTakeDownSession() {
        val unavailable = ControlProgress50(::schedule) { throw IllegalStateException() }
        unavailable.start()
        advance(2000)
        unavailable.close()
        val noClock = ControlProgress50({ _, _ -> throw IllegalStateException() }) { heard += it }
        noClock.start()
        noClock.stage("error")
        noClock.close()
        assertTrue(heard.isEmpty())
    }

    @Test fun callbackMayStopItsOwnSession() {
        lateinit var task: ControlProgress50
        task = ControlProgress50(::schedule) {
            heard += it
            task.close()
        }
        task.start()
        advance(2000)
        task.stage("search")
        advance(9000)
        assertEquals(listOf("Zaczynam."), heard)
    }
}
