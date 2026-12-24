package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MilaMemoryTest {
    private val memory = MilaMemory()
    private fun history(steps: String) = memory.prepare(steps) { error("Nie wolno odczytać telefonu") }.speech

    @Test fun validatesTheEntirePlanBeforeAnySystemRead() {
        for (invalid in listOf("", "battery", "now.", "last.storage ", "now.battery,last.model,",
            "now.wifi,now.wifi", "now.battery,now.battery.x", "now.battery,unknown.storage",
            "now.battery,now.account", "now.time,now.model,now.date,now.wifi", "first.wifi\n")) {
            assertFalse(invalid, MilaMemory.valid(invalid))
            assertThrows(IllegalArgumentException::class.java) {
                memory.prepare(invalid) { throw AssertionError("Przedwczesny odczyt") }
            }
        }
        for (field in "battery charging time date model android storage internet ring supply media outputs wifi network airplane saver bluetooth microphone connection".split(" ")) {
            assertEquals(listOf(field), memory.prepare("now.$field") { it }.speech)
        }
    }

    @Test fun unplayedMeasurementsAndUnmeasuredFieldsNeverTriggerAFreshRead() {
        memory.prepare("now.battery,now.charging") { "Pomiar" }
        val result = memory.prepare("first.battery,last.charging") { error("Nieoczekiwany odczyt") }
        assertFalse(result.remember)
        val missing = result.speech
        assertTrue(missing[0].contains("baterii") && missing[0].contains("brak", ignoreCase = true))
        assertTrue(missing[1].contains("ładowania") && missing[1].contains("brak", ignoreCase = true))
    }

    @Test fun firstAndLastAreIndependentAcrossFieldsAndHistoryDoesNotAdvanceThem() {
        val first = memory.prepare("now.battery,now.charging") {
            if (it == "battery") "Bateria ma 80 procent." else "Telefon się ładuje."
        }
        assertEquals(listOf("Bateria ma 80 procent.", "Telefon się ładuje."), first.speech)
        assertTrue(first.remember)
        memory.commit(first)
        val second = memory.prepare("now.battery,first.battery,last.battery") { "Bateria ma 90 procent." }
        assertTrue(second.speech[0].contains("90"))
        assertTrue(second.speech[1].contains("Pierwszy") && second.speech[1].contains("80"))
        assertTrue(second.speech[2].contains("Ostatni") && second.speech[2].contains("80"))
        memory.commit(second)
        memory.commit(memory.prepare("first.battery") { error("Nieoczekiwany odczyt") })
        memory.commit(first)
        val result = history("last.battery,first.battery,last.charging")
        assertTrue(result[0].contains("90"))
        assertTrue(result[1].contains("80"))
        assertTrue(result[2].contains("Telefon się ładuje."))
    }

    @Test fun missingHistoryIsNotACompleteTurnButFreshReadCanBeRecalledAfterPlayback() {
        val mixed = memory.prepare("first.battery,now.battery") { "Bateria ma 80 procent." }
        assertFalse(mixed.remember)
        memory.commit(mixed)
        assertTrue(history("first.battery").single().contains("80"))
    }

    @Test fun failedOrBlankReadsCannotCommitPartialHistory() {
        assertThrows(IllegalStateException::class.java) {
            memory.prepare("now.wifi,now.network") { if (it == "wifi") "Wi-Fi działa." else error("Błąd") }
        }
        assertThrows(IllegalStateException::class.java) { memory.prepare("now.charging") { " " } }
        assertTrue(history("last.wifi").single().contains("brak", ignoreCase = true))
    }

    @Test fun anotherSessionAndAClearedSessionRejectStalePlayback() {
        val stale = memory.prepare("now.date") { "Piątek." }
        val other = MilaMemory()
        other.commit(stale)
        assertFalse(other.prepare("last.date") { error("Nieoczekiwany odczyt") }.speech.single().contains("Piątek"))
        memory.clear()
        memory.commit(stale)
        assertFalse(history("last.date").single().contains("Piątek"))
    }

    @Test fun clearDuringAReadDoesNotWaitForSystemAndInvalidatesItsResult() {
        memory.commit(memory.prepare("now.wifi") { "Stan początkowy." })
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        var stale: MilaReading? = null
        val worker = thread {
            stale = memory.prepare("now.wifi") {
                started.countDown()
                check(finish.await(3, TimeUnit.SECONDS))
                "Spóźniony wynik."
            }
        }
        try {
            assertTrue(started.await(3, TimeUnit.SECONDS))
            memory.clear()
        } finally {
            finish.countDown()
            worker.join(3000)
        }
        memory.commit(checkNotNull(stale))
        assertTrue(history("first.wifi,last.wifi").all { it.contains("brak", ignoreCase = true) })
    }
}
