package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RouteEvidence163Test {
    private val first = Way63(Motion63.CLICK,0)
    private val other = Way63(Motion63.CLICK,1)
    private val down = Way63(Motion63.DOWN,2)
    private val offer = linkedMapOf(first to "click n01",other to "click n02",down to "down n03")

    @Test fun anUnchangedTreeIsEvidenceAndDoesNotDemoteAnotherClick() {
        val route = Route63()
        route.arrive(1,1,null)
        assertNull(route.hint(offer,false,Learning63.local))
        route.arrive(1,2,first)
        val hint = requireNotNull(route.hint(offer,false,Learning63.local))
        assertTrue("click n02, down n03" in hint)
        assertTrue("bez zmiany ×1" in hint)
        assertFalse("n01" in hint || "rozważ" in hint || "Sprawdź" in hint)
        route.arrive(3,3,other)
        assertTrue("back" in requireNotNull(route.hint(emptyMap(),true,Learning63.local)))
        route.arrive(1,4,Way63(Motion63.BACK))
        val returned = requireNotNull(route.hint(offer,false,Learning63.local))
        assertTrue("zmiana drzewa ×1, bez zmiany ×1" in returned)
        assertTrue("down n03" in returned)
        assertFalse("click" in returned || "back" in returned)
    }

    @Test fun anUntrustedDescriptionCannotEnterHistoryOrSupplyABranch() {
        val route = Route63()
        route.arrive(1,1,null)
        route.arrive(1,2,first)
        val unsafe = mapOf(other to "click n02 Konto",down to "click n03")
        val hint = route.hint(unsafe,false,Learning63.local).orEmpty()
        assertFalse("Konto" in hint || "n02" in hint || "n03" in hint)
        route.arrive(3,3,down)
        assertFalse("back" in route.hint(emptyMap(),true,Learning63.local).orEmpty())
    }
}
