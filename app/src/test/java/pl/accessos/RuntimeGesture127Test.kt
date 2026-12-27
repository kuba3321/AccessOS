package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeGesture127Test {
    private val v = View60("org.example.canvas",2,4,400,200,emptyList())
    private val g = Grant61(v.pkg,"signed",1,"Plansza",Access61.NAV)
    private val tap = Move60("tap",value="Wybrana karta",box=Box60(80,40,164,94))
    private fun fresh(steps:Int=12)=Runtime60(steps,control101=ControlProfile101.STANDARD){0L}
    private fun arm(run:Runtime60, live:()->Boolean) {
        assertTrue(run.observe(v,g))
        assertTrue(run.offerGesture127(v,live))
        assertFalse(run.allows(v,tap))
        run.sent(v,Move60("vision"))
    }

    @Test fun anImageAloneCannotPromoteNavigationToAGesture() {
        val run=fresh()
        assertTrue(run.observe(v,g))
        run.sent(v,Move60("vision"))
        assertTrue(run.observe(v,g))
        assertFalse(run.offerGesture127(v){true})
        assertFalse(run.allows(v,tap))
        assertTrue(run.availableOps(v,setOf("tap")).isEmpty())
        assertFalse(g.allows("tap"))
    }

    @Test fun onlyOneProposalOnTheSameFrameAndGrant() {
        var current=true
        val run=fresh()
        arm(run){current}
        assertTrue(run.observe(v,g))
        assertEquals(setOf("tap","drag_slider","swipe_right"),
            run.availableOps(v,setOf("tap","drag_slider","swipe_right")))
        assertTrue(run.allows(v,tap))
        current=false
        assertFalse(run.allows(v,tap))
        current=true
        assertFalse(run.allows(v,tap))
        val once=fresh()
        arm(once){true}
        assertTrue(once.observe(v,g))
        assertTrue(once.allows(v,tap))
        once.sent(v,tap)
        assertFalse(once.allows(v,tap))
        assertTrue(once.observe(v,g))
        assertFalse(once.offerGesture127(v){true})
        assertFalse(once.allows(v,tap))
        once.stop()
        assertFalse(once.allows(v,tap))
    }

    @Test fun staleOrUntrustedObservationsAndShortBudgetsNeverAcquireATap() {
        for (page in listOf(v.copy(revision=6),v.copy(window=6),v.copy(localOcrVeto=true))) {
            val run=fresh()
            arm(run){true}
            run.observe(page,g)
            assertFalse(run.allows(page,tap))
        }
        for (replacement in listOf(g.copy(version=7),g.copy(mode=Access61.VISUAL))) {
            val run=fresh()
            arm(run){true}
            run.observe(v,replacement)
            assertFalse(run.allows(v,tap))
        }
        for (page in listOf(v.copy(dialog=true),v.copy(localOcrVeto=true),
            v.copy(items=listOf(Item60("n01","Menu","TextView","",Box60(1,1,80,40),emptyList()))))) {
            val short=fresh()
            short.observe(page,g)
            assertFalse(short.offerGesture127(page){true})
        }
        val short=fresh(2)
        assertTrue(short.observe(v,g))
        assertFalse(short.offerGesture127(v){true})
    }
}
