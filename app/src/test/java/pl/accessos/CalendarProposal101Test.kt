package pl.accessos

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class CalendarProposal101Test {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val now = Instant.parse("2026-12-26T20:59:37Z")

    @Test fun resolvesOneExactRelativeTimeAndReportsBothDatesAcrossMidnight() {
        val draft = CalendarDraft101.create("event", "todayT23:50", "Spacer", 45)
        val plan = draft.resolve(now, zone)
        assertEquals(Instant.parse("2026-12-26T22:50:00Z"), plan.start)
        assertEquals(Instant.parse("2026-12-26T23:35:00Z"), plan.end)
        val speech = plan.speech(Agenda101Availability(1, true))
        assertTrue(speech.contains("Spacer") && speech.contains("23:50") && speech.contains("00:35"))
        assertTrue(speech.contains("kolizj"))
        assertEquals(plan.start, plan.check().window(zone).conflictSpan().let { Instant.ofEpochMilli(it.start) })
        assertEquals(plan.end, plan.check().window(zone).conflictSpan().let { Instant.ofEpochMilli(it.end) })
        val reminder = CalendarDraft101.create("reminder", "in:1", "Spacer").resolve(now, zone)
        assertEquals(Instant.parse("2026-12-26T21:01:00Z"), reminder.start)
        assertNull(reminder.end)
    }

    @Test fun rejectsUnknownActionsAndAmbiguousOrElapsedTimes() {
        assertThrows(IllegalArgumentException::class.java) {
            CalendarDraft101.create("reminder", "tomorrowT08:30", "Spacer", 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CalendarDraft101.create("event", "tomorrowT08:30", "A|B")
        }
        assertThrows(IllegalArgumentException::class.java) {
            CalendarDraft101.create("event", "2026-10-25T02:30", "Spacer").resolve(Instant.EPOCH, zone)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CalendarDraft101.create("event", "todayT20:00", "Spacer").resolve(now, zone)
        }
    }

    @Test fun changingAvailabilityInvalidatesExactReadbackAndAStoppedAttemptCannotDispatch() {
        val plan = CalendarDraft101.create("event", "tomorrowT08:30", "Spacer").resolve(now, zone)
        val review = CalendarReview101(plan, Agenda101Availability(0, true))
        val changed = CalendarReview101(plan, Agenda101Availability(1, true))
        val gate = CalendarConfirmation101(review, 1_000)
        assertTrue(gate.played(true))
        assertNull(gate.confirm(changed, 1_500))
        assertNull(gate.confirm(review, 1_600))
        val pending = CalendarWrite101()
        pending.cancel()
        assertFalse(pending.dispatch { true })
        val one = CalendarWrite101()
        assertTrue(one.dispatch { true })
        assertFalse(one.dispatch { true })
    }

    @Test fun anEngineCompletionWithoutAnyPlaybackDoesNotArmConfirmation() {
        val review = CalendarReview101(CalendarDraft101.create("reminder","in:20","Spacer").resolve(now,zone),null)
        val gate = CalendarConfirmation101(review,1_000)
        val silent = object : Voice {
            override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) { done(true) }
            override fun stop() {}
        }
        playCalendarReview101(silent,review,{ true }) { assertFalse(gate.played(it)) }
        assertNull(gate.confirm(review,1_100))
    }
}
