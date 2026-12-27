package pl.accessos

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class NoticeWindow101Test {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val now = Instant.parse("2026-03-29T22:30:00Z").toEpochMilli()
    private fun millis(utc: String) = Instant.parse(utc).toEpochMilli()

    @Test fun todayUsesLocalMidnightAcrossTheDstTransition() {
        val today = NoticeWindow101.TODAY.range(now, zone)
        assertFalse(today.includes(millis("2026-03-29T21:59:59Z")))
        assertTrue(today.includes(millis("2026-03-29T22:00:00Z")))
        assertFalse(today.includes(millis("2026-03-29T22:30:01Z")))
    }

    @Test fun lastHourRollsAcrossLocalMidnightAndUsesSystemPostTime() {
        val range = NoticeWindow101.LAST_HOUR.range(now, zone)
        val recent = Day48Notice("example.weather", "Pogoda", false, false, "Autobus za 5 minut",
            postedAt = millis("2026-03-29T21:30:00Z"))
        val old = Day48Notice("example.news", "Wiadomości", true, false, "Starsze wydarzenie",
            postedAt = millis("2026-03-29T21:29:59Z"))
        val unknown = Day48Notice("example.other", "Inne", false, false, "Nieznana data")
        val review = day48Summary(listOf(recent, old, unknown), "read", range = range)
        assertTrue(review.contains("Autobus za 5 minut"))
        assertFalse(review.contains("Starsze wydarzenie"))
        assertFalse(review.contains("Nieznana data"))
        assertTrue(review.contains("ostatniej godziny"))
    }

    @Test fun lastDayMeansRollingTwentyFourHoursAndDoesNotExposeNotificationBodyInCounts() {
        val range = NoticeWindow101.LAST_DAY.range(now, zone)
        assertTrue(range.includes(millis("2026-03-28T22:30:00Z")))
        assertFalse(range.includes(millis("2026-03-28T22:29:59Z")))
        val recent = Day48Notice("example.calls", "Telefon", true, true, "Przykładowa treść", postedAt = now)
        val result = day48Summary(listOf(recent), "calls", range = range)
        assertTrue(result.contains("jedno powiadomienie o nieodebranych połączeniach"))
        assertFalse(result.contains("Przykładowa treść"))
    }
}
