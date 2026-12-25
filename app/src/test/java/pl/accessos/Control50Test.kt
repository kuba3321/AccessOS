package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Control50Test {
    @Test fun neverDropRequiredChecksOrTheirMultiplicity() {
        val a=Proof50("window","before","fresh","1")
        val b=a.copy(whenRequired="after")
        assertFalse(preserves50(listOf(a,a),listOf(a,b)))
        assertFalse(preserves50(listOf(a),listOf(a.copy(parent="2"))))
        assertTrue(preserves50(listOf(a),listOf(b,a)))
    }
    @Test fun noCycleAndNoGuessedTarget() {
        val f=NavFrame(listOf(NavItem("n02","Czytaj",true)),false,true)
        val g=f.copy(nodes=listOf(NavItem("n03","Dalej",true)))
        val h=Trail50()
        assertTrue(h.observe(f))
        assertTrue(h.observe(g))
        assertFalse(h.observe(f))
        assertFalse(NavPolicy.permits(f,NavStep("click","n03")))
        assertNull(step50("done:n02",f))
        assertNull(step50("click:n02:ignored",f))
        assertEquals(NavStep("click","n02"),step50("click:n02",f))
    }
    @Test fun backtrackingLeavesOnlyUntriedOptionsAndStillRequiresFreshProof() {
        val task=Task50("Cel testowy",listOf("android_control"))
        val earlier=NavFrame(listOf(NavItem("n20","Szczegóły",true),
            NavItem("n06","Menu",false)),true,true)
        val other=NavFrame(listOf(NavItem("n38","Powrót",true)),false,true)
        assertTrue(task.observed(earlier))
        assertEquals(NavStep("click","n20"),task.proposed("click:n20"))
        assertTrue(task.observed(other))
        assertEquals(NavStep("click","n38"),task.proposed("click:n38"))
        assertTrue(task.observed(earlier))
        assertEquals(listOf("click:n20","click:n38"),task.trail)
        assertNull(task.proposed("click:n20"))
        assertTrue(task.valid(task.offered,true,true,true))
        assertFalse(task.valid(emptyList(),true,true,true))
        assertEquals(NavStep("scroll"), task.proposed("scroll"))
    }

    @Test fun separatedControlAndAnswer() {
        val s=MilaSession(true)
        val n=s.begin("Cel testowy")
        s.event(n,MilaFrame("control"),listOf("local"))
        assertTrue(runCatching{s.event(n,MilaFrame("say","Wykonano."),listOf("local"))}.isFailure)
        s.interrupt()
        assertNull(s.event(n,MilaFrame("done"),listOf("local")))
        assertNull(s.command(n))
    }
}
