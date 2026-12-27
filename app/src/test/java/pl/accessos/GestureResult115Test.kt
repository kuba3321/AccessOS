package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class GestureResult115Test {
    @Test fun onlyTheDispatchedGestureCanCompleteOnceEvenOnReentry() {
        val gesture = listOf(1)
        val results = mutableListOf<Boolean>()
        lateinit var receipt: GestureResult115<List<Int>>
        receipt = GestureResult115(gesture) {
            results += it
            receipt.report(gesture, false)
        }
        receipt.report(listOf(1), true)
        assertTrue(results.isEmpty())
        receipt.report(gesture, true)
        receipt.report(gesture, false)
        assertEquals(listOf(true), results)
    }

    @Test fun cancellationCannotBecomeCompletion() {
        val gesture = Any()
        val results = mutableListOf<Boolean>()
        val receipt = GestureResult115(gesture) { results += it }
        receipt.report(gesture, false)
        receipt.report(gesture, true)
        assertEquals(listOf(false), results)
    }
}
