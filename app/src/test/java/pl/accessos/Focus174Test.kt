package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Focus174Test {
    @Test fun awaitingFocusIsNotAuthorityToReadOrTouch() {
        val box=Box60(0,0,500,700)
        val stop=Layer60(73,"assistant",box,overlay=true)
        val front=Layer60(54,"app",box)
        val layers=listOf(stop,front)
        fun wait(pair:List<Layer60>)=HandsPolicy60.waitingFocus174(pair,"app","assistant",73)
        assertTrue(wait(layers))
        assertNull(HandsPolicy60.target(layers,"app","assistant"))
        assertFalse(wait(layers+front))
        assertFalse(wait(listOf(stop.copy(id=63),front)))
        assertFalse(wait(listOf(stop,front.copy(owner="other"))))
        assertFalse(wait(listOf(stop,front.copy(focused=true))))
        assertFalse(wait(listOf(stop,front.copy(parent=10))))
        assertEquals(54,HandsPolicy60.target(listOf(stop,front.copy(active=true,focused=true)),"app","assistant")?.id)
    }
}
