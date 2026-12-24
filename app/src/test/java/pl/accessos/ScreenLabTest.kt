package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLabTest {
    private val first = listOf("Wizyta serwisanta", "Zmień termin", "Potwierdź")
    private val second = listOf("Rozkład zajęć", "Poprzedni dzień", "Następny dzień")

    @Test fun exactTuplesOnly() {
        val a = labReading(first, true) as LabReading.Page
        val b = labReading(second, false) as LabReading.Page
        assertEquals(first, listOf(a.title) + a.options)
        assertEquals(second, listOf(b.title) + b.options)
        assertTrue(a.confirmation)
        assertFalse(b.confirmation)
        assertEquals(LabReading.Empty, labReading(emptyList(), false))
    }

    @Test fun rejectsUnknownMixedPartialAndConversationLabels() {
        for (fields in listOf(
            first.dropLast(1), first + "STOP", first.reversed(), first.take(1) + second.drop(1),
            listOf("Wizyta serwisanta", "Mów", "Potwierdź"), listOf("", "", ""),
            first.dropLast(1) + "Potwierdź i wyślij", first.dropLast(1) + "Potwierdź\u200B"
        )) {
            assertEquals(LabReading.Denied, labReading(fields, false))
            assertEquals(LabReading.Denied, labReading(fields, true))
        }
    }

    @Test fun labelWithoutButtonOrButtonWithoutLabelIsNotConfirmation() {
        assertEquals(LabReading.Denied, labReading(first, false))
        assertEquals(LabReading.Denied, labReading(second, true))
        assertEquals(LabReading.Denied, labReading(emptyList(), true))
    }

    @Test fun noReadWithoutPermissionOrRetryOnFailure() {
        assertEquals(LabReading.Denied, stableLabReading({ false }) { error("unexpected read") })
        assertEquals(LabReading.Denied, stableLabReading({ true }) { throw SecurityException() })
        var reads = 0
        assertEquals(LabReading.Denied, stableLabReading({ true }) {
            reads++
            LabReading.Denied
        })
        assertEquals(1, reads)
    }

    @Test fun rejectsStaleWindowEvenWhenItReturnsToSamePage() {
        for (lossOn in 1..2) {
            var generation = 0
            var reads = 0
            assertEquals(LabReading.Changed, stableLabReading({ generation == 0 }) {
                if (++reads == lossOn) generation += 2
                labReading(first, true)
            })
            assertEquals(lossOn, reads)
        }
    }

    @Test fun requiresTwoConsistentSamplesIncludingBlankPage() {
        val states = listOf(labReading(first, true), labReading(second, false), LabReading.Empty)
        for (before in states) for (after in states + LabReading.Denied) {
            val sequence = listOf(before, after).iterator()
            val actual = stableLabReading({ true }) { sequence.next() }
            assertEquals(if (before == after) before else LabReading.Changed, actual)
            assertFalse(sequence.hasNext())
        }
    }
}
