package pl.accessos

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class Agenda101Test {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val date = "2026-03-29"

    private fun request(mode: String, start: String? = null, end: String? = null) =
        Agenda101Request.parse(mode, date, date, start, end)

    private fun millis(instant: String) = Instant.parse(instant).toEpochMilli()

    @Test fun validatesRangeAndLocalClocks() {
        assertThrows(IllegalArgumentException::class.java) {
            Agenda101Request.parse("list", "2026-02-29", date)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Agenda101Request.parse("list", date, "2026-04-05")
        }
        assertThrows(IllegalArgumentException::class.java) { request("conflict", "09:00") }
        assertThrows(IllegalArgumentException::class.java) { request("free", "18:00", "09:00") }
        assertThrows(IllegalArgumentException::class.java) { request("list", "09:00", "18:00") }
        assertThrows(IllegalArgumentException::class.java) {
            request("conflict", "02:30", "03:30").window(zone)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Agenda101Request.parse("conflict", "2026-10-25", "2026-10-25", "02:30", "03:30").window(zone)
        }
        assertEquals(millis("2026-03-28T23:00:00Z"), request("list").window(zone).queryStart)
        assertEquals(millis("2026-03-30T00:00:00Z"), request("list").window(zone).queryEnd)
    }

    @Test fun mapsUtcAllDayToCivilDayAndKeepsHiddenTitlesOutOfPlayback() {
        val window = request("list").window(zone)
        val event = window.item(millis("2026-03-29T00:00:00Z"), millis("2026-03-30T00:00:00Z"),
            allDay = true, busy = true, title = null)!!
        assertEquals(millis("2026-03-28T23:00:00Z"), event.span.start)
        assertEquals(millis("2026-03-29T22:00:00Z"), event.span.end)
        assertNull(window.item(millis("2026-03-28T00:00:00Z"), millis("2026-03-29T00:00:00Z"),
            allDay = true, busy = true, title = "Poprzedni dzień"))
        val text = window.explain(listOf(event), complete = true)
        assertTrue(text.contains("Cały dzień"))
        assertTrue(text.contains("wydarzenie bez odczytu tytułu"))
    }

    @Test fun mergesBusySpansAndIgnoresFreeAndAdjacentEvents() {
        val window = request("free", "09:00", "13:00").window(zone)
        val events = listOf(
            window.item(millis("2026-03-29T08:30:00Z"), millis("2026-03-29T09:00:00Z"), false, true, null)!!,
            window.item(millis("2026-03-29T08:00:00Z"), millis("2026-03-29T08:45:00Z"), false, true, null)!!,
            window.item(millis("2026-03-29T09:15:00Z"), millis("2026-03-29T10:00:00Z"), false, false, "Spacer")!!
        )
        val text = window.explain(events, complete = true)
        assertTrue(text.contains("09:00 do 10:00"))
        assertTrue(text.contains("11:00 do 13:00"))
        assertFalse(text.contains("Spacer"))
        assertFalse(window.explain(events, complete = false).contains("09:00 do 10:00"))
        assertTrue(window.explain(events, complete = false).contains("niepełny"))
        val conflict = request("conflict", "09:00", "10:00").window(zone)
        assertTrue(conflict.explain(events, complete = true).contains("Nie widzę kolizji"))
        assertTrue(request("conflict", "10:00", "11:00").window(zone)
            .explain(events, complete = false).contains("kolizję"))
    }

    @Test fun preservesOvernightPortionsAndReportsTruncatedListings() {
        val window = Agenda101Request.parse("list", date, "2026-03-30").window(zone)
        val overnight = window.item(millis("2026-03-28T22:00:00Z"), millis("2026-03-29T03:00:00Z"),
            false, true, "Spacer")!!
        assertTrue(window.explain(listOf(overnight), complete = false).contains("Z poprzedniego dnia"))
        val list = List(21) { overnight }
        val text = window.explain(list, complete = true)
        assertTrue(text.contains("kolejne"))
        assertTrue(Regex("Spacer").findAll(text).count() < list.size)
    }

    @Test fun freeWindowsOnlyReportMinutesFullyOutsideBusyTime() {
        val window = request("free", "09:00", "12:00").window(zone)
        val events = listOf(
            window.item(millis("2026-03-29T07:00:00Z"), millis("2026-03-29T07:00:30Z"), false, true, null)!!,
            window.item(millis("2026-03-29T09:30:30Z"), millis("2026-03-29T10:00:00Z"), false, true, null)!!
        )
        val text = window.explain(events, complete = true)
        assertTrue(text.contains("09:01 do 11:30"))
        assertFalse(text.contains("09:00 do 11:30"))
    }
}
