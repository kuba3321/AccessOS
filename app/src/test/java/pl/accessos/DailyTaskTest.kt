package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class DailyTaskTest {
    @Test fun deniesUnexpectedActionsAndInvalidParameters() {
        for (s in listOf("notice|send","agenda|2027-02-29","mail|send|1|hi","mail|find|0|",
            "mail|read|0|text","mail|read|9|","mail|draft|0|a\nb","event|tomorrowT25:00|Go",
            "reminder|in:0|Go","event|tomorrowT11:30|A|B","notice|read|extra")) assertFalse(s, DailyTask.valid(s))
    }
    @Test fun datesAndMidnight() {
        val now = LocalDateTime.parse("2026-12-31T23:59:30")
        assertEquals("2027-01-01T00:01",DailyTask.parse("reminder|in:1|Test").at(now).toString())
        assertEquals("2027-01-01T08:30",DailyTask.parse("event|tomorrowT08:30|Test").at(now).toString())
        assertTrue(DailyTask.valid("notice|calls"))
    }
    @Test fun noPrivateResultInHistory() {
        val s=MilaSession(true)
        val n=s.begin("Co mnie ominęło?")
        s.event(n,MilaFrame("daily","notice|all"),emptyList())
        s.event(n,MilaFrame("done"),emptyList())
        assertEquals("notice|all",s.command(n)?.value)
        assertTrue(s.played(n))
        assertTrue(s.history.isEmpty())
        assertTrue(runCatching { s.event(s.begin("Test"),MilaFrame("daily","mail|send|1|"),emptyList()) }.isFailure)
    }
}
