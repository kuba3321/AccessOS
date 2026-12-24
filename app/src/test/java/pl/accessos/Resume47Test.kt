package pl.accessos
import org.junit.Assert.*
import org.junit.Test

class Resume47Test {
    @Test fun onlyCompletedSentencesAdvance() {
        val mark = MilaBookmark()
        mark.start("Pierwsze.")
        mark.completed()
        mark.start("Drugie.")
        mark.pause(listOf("Trzecie."))
        assertTrue(mark.available)
        mark.start("Dygresja.")
        mark.completed()
        assertEquals(listOf("Drugie.","Trzecie."),mark.take())
        assertFalse(mark.available)
        mark.start("Kolejne.")
        mark.pause(emptyList())
        mark.clear()
        assertFalse(mark.available)
    }
}