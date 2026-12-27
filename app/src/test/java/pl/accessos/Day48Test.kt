package pl.accessos

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class Day48Test {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val date = LocalDate.parse("2026-03-29")
    private val entries = listOf(
        Day48Notice("example.mail", "Poczta", false, false),
        Day48Notice("example.mail", "Poczta", true, false),
        Day48Notice("example.call", "Telefon", false, true),
        Day48Notice("example.game", "Klocki", false, false),
        Day48Notice("example.bank", "Finanse", true, false),
        Day48Notice("example.bad", "Kod 782145", true, false)
    )

    @Test fun spokenSummaryUsesPolishInflection() {
        val n=Day48Notice("com.android.systemui","System UI",true,false)
        fun notices(k:Int)=day48Summary(List(k){ n },"all")
        assertTrue(notices(1).startsWith("Masz jedno powiadomienie. System Android"))
        assertTrue(notices(4).startsWith("Masz 4 powiadomienia."))
        assertTrue(notices(12).startsWith("Masz 12 powiadomień."))
        assertTrue(notices(22).startsWith("Masz 22 powiadomienia."))
    }
    @Test fun onlySafeAppsAreCountedOncePerGroup() {
        val result = day48Summary(entries, "all")
        assertTrue(result, result.contains("Poczta, 2"))
        assertTrue(result.contains("Telefon"))
        assertFalse(result.contains("782145"))
        assertFalse(result.contains("Finanse"))
        assertEquals(1, Regex("Poczta").findAll(result).count())
    }

    @Test fun priorityIncludesMissedCallsButNotQuietItems() {
        val result = day48Summary(entries, "important")
        assertTrue(result, result.contains("Poczta, 1"))
        assertTrue(result.contains("Telefon"))
        assertFalse(result.contains("Klocki"))
    }

    @Test fun missedCallsAreNotificationsAndNeverCountedAsCallHistory() {
        val result = day48Summary(entries, "calls")
        assertTrue(result, result.contains("Telefon") && result.contains("nieodebranych"))
        assertFalse(result.contains("Poczta"))
        assertTrue(day48Summary(emptyList(), "calls").contains("powiadomień"))
        assertFalse(day48Summary(entries, "unknown").contains("Poczta"))
    }

    @Test fun civilDayUsesRealLocalMidnightsAndUtcForAllDayEntries() {
        val day = Day48Window(date, zone)
        assertEquals(23 * 3600000L, day.end - day.start)
        assertTrue(day.includes(day.start, day.start, false))
        assertFalse(day.includes(day.start - 1, day.start, false))
        assertFalse(day.includes(day.end, day.end + 1, false))
        assertTrue(day.includes(day.start - 300, day.start + 1, false))
        val utc = java.time.Instant.parse("2026-03-29T00:00:00Z").toEpochMilli()
        assertFalse(day.includes(utc - 86400000L, utc, true))
        assertTrue(day.includes(utc, utc + 86400000L, true))
    }

    @Test fun privateEventsAndVerificationCodesAreNotReadAloud() {
        val day = Day48Window(date, zone)
        assertFalse(day.line(day.start, false, "Wizyta", true).contains("Wizyta"))
        assertFalse(day.line(day.start, false, "Kod 123 456", false).contains("123"))
        assertTrue(day.line(day.start, true, "Spacer", false).contains("Spacer"))
        assertTrue(day.line(day.start + 8 * 3600000L, false, "Spacer", false).contains("09:00"))
    }

    @Test fun newEventHasAnUnambiguousTimeAndSafeTitle() {
        fun start(time: String, title: String = "Spacer") =
            day48Start(title, LocalDateTime.parse(time), zone)
        assertEquals(java.time.Instant.parse("2026-03-29T07:00:00Z").toEpochMilli(), start("2026-03-29T09:00"))
        assertThrows(IllegalArgumentException::class.java) { start("2026-03-29T02:30") }
        assertThrows(IllegalArgumentException::class.java) { start("2026-10-25T02:30") }
        assertThrows(IllegalArgumentException::class.java) { start("2026-03-29T09:00", "   ") }
        assertThrows(IllegalArgumentException::class.java) { start("2026-03-29T09:00", "A\nB") }
    }

    @Test fun onlyShortPublicTextIsReadAndNeverInASummary() {
        val n = Day48Notice("example.weather", "Pogoda", false, false, "Będzie padać")
        assertTrue(day48Summary(listOf(n), "read").contains("Będzie padać"))
        assertFalse(day48Summary(listOf(n), "all").contains("Będzie padać"))
        assertNull(day48Public(false, "Będzie padać"))
        assertEquals("Będzie padać", day48Public(true, "Będzie padać"))
        listOf("Kod ABCDEF", "Dostawa 1 2 3 4", "Zaloguj się", "Bank", "A@B", "Link\nTekst",
            "A".repeat(200), "kod\u200B ABC", "Hasło reset", "Token sesji").forEach {
            assertNull(it, day48Public(true, it))
        }
    }

    @Test fun reminderMustBeInTheFuture() {
        val at = LocalDateTime.parse("2026-03-29T09:00")
        val millis = java.time.Instant.parse("2026-03-29T07:00:00Z").toEpochMilli()
        assertTrue(day48ReminderStart("Spacer", at, zone, millis - 1000) == millis)
        assertThrows(IllegalArgumentException::class.java) { day48ReminderStart("Spacer", at, zone, millis) }
    }

    @Test fun concealedTitleAndPrivateVisibilityBlockEvenHarmlessLookingText() {
        assertNull(day48Public(true, "zielona róża", "Hasło do konta"))
        assertNull(day48Public(false, "Spacer", "Przerwa"))
        assertNull(day48Public(true, "zielona róża", "KOD"))
        assertEquals("Będzie padać", day48Public(true, "Będzie padać", "Pogoda"))
    }

    @Test fun publicNumbersNeedAnUnambiguousTimeOrRecognizedUnit() {
        fun notice(text: String, title: String? = null) = day48Public(true, text, title, allowNumbers = true)
        assertEquals("Spotkanie w piątek o 18:30", notice("Spotkanie w piątek o 18:30"))
        assertEquals("Autobus za 12 minut", notice("Autobus za 12 minut"))
        assertEquals("Temperatura -5 °C", notice("Temperatura -5 °C"))
        assertNull(notice("Piątek o 26:30"))
        assertNull(notice("Piątek 18:30"))
        assertNull(notice("Przesyłka 123456"))
        assertNull(notice("Kod ważny 2 minuty"))
        assertNull(notice("Autobus za 3 minuty. 2541"))
        assertNull(notice("Autobus za 3 minuty", "Kod zdarzenia"))
        assertNull(day48Public(true, "Spotkanie w piątek o 18:30"))
    }

    @Test fun longAutumnDayIncludesLateNightButExcludesTomorrow() {
        val day = Day48Window(LocalDate.parse("2026-10-25"), zone)
        assertEquals(25 * 3600000L, day.end - day.start)
        assertTrue(day.includes(day.end - 60000, day.end, false))
        assertFalse(day.includes(day.end, day.end, false))
    }
}
