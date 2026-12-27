package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimePause178Test {
    private val grant = Grant61("org.example.guide","signed",2,"Atlas",Access61.NAV)
    private val view = View60(grant.pkg,8,3,360,760,listOf(
        Item60("n01","Atlas","TextView","heading",Box60(0,0,350,55),emptyList()),
        Item60("n02","Lipa","Button","",Box60(0,80,330,130),listOf("click"))
    ))
    private val click = Move60("click","n02")
    private val done = Move60("done","n01")
    private val wait = Move60("wait")
    private fun owner(steps: Int=12) = Runtime60(steps,control101=ControlProfile101.STANDARD,owner106=true) { 0L }
    private fun plan() = Scope61.fromPlan(listOf(Subgoal61("A","a","Pierwszy odczyt"),
        Subgoal61("B","a","Następny odczyt",listOf("A"))),"a",mapOf("a" to grant),ControlProfile101.STANDARD)
    private fun frame(at: Long): Photo60 {
        val jpeg = byteArrayOf(1,2,3)
        return Photo60(view,jpeg,Ground60.stamp(jpeg),at,"a".repeat(44))
    }

    @Test fun anInterruptedHybridWaitNeedsANewerFrameBeforeReleasingThePlan() {
        val run = owner()
        val scope = plan()
        val planner = requireNotNull(scope.planner)
        assertTrue(scope.observe("a",view,run))
        assertTrue(planner.verify("a",view,view,done))
        assertTrue(run.advance(view,done))
        assertTrue(scope.observe("a",view,run))
        assertTrue(run.attachFrame149(view,grant,frame(100)) { true })
        assertTrue(run.reserve175(view,wait))
        assertTrue(run.pause(remaining=planner.remaining))
        assertTrue(planner.pause())
        assertTrue(run.resume())
        assertTrue(planner.resume("a"))
        assertTrue(scope.observe("a",view,run))
        assertTrue(planner.context().isEmpty())
        assertFalse(planner.verify("a",view,view,done))
        assertFalse(run.allows(view,click))
        assertFalse(run.attachFrame149(view,grant,frame(100)) { true })
        assertFalse(run.attachFrame149(view,grant,frame(101)) { false })
        assertTrue(planner.context().isEmpty())
        assertTrue(run.attachFrame149(view,grant,frame(102)) { true })
        assertEquals(1,planner.completed)
        assertTrue(planner.context().last().contains("Atlas"))
        assertEquals("2.1.1.1.0.1",run.progress70(planner.remaining,planner.completed))
        assertTrue(run.allows(view,done))
    }

    @Test fun anOwnerPauseRechecksTheNativeWindowAndGrantButNeverPinsAnUnstartedApp() {
        for ((target,g) in listOf(view.copy(window=9) to grant,view.copy(revision=1) to grant,
            view.copy(dialog=true) to grant,view to grant.copy(signer="other"))) {
            val run = owner()
            assertTrue(run.observe(view,grant))
            assertTrue(run.pause())
            assertTrue(run.resume())
            assertFalse(run.observe(target,g))
            assertFalse(run.observe(view,grant))
        }
        val run = owner()
        assertTrue(run.pause())
        assertTrue(run.resume())
        assertTrue(run.observe(view,grant))
        assertTrue(run.advance(view,done))
        assertTrue(run.pause())
        assertTrue(run.resume())
        val next = grant.copy(pkg="org.example.other")
        assertTrue(run.observe(view.copy(pkg=next.pkg,window=9),next))
    }

    @Test fun aPausedSameWindowImageMilestoneDoesNotReleaseTheNextReadEarly() {
        val run = owner()
        val scope = plan()
        val planner = requireNotNull(scope.planner)
        val read = Move60("read_image",value="Lipa",box=view.items.last().box)
        assertTrue(scope.observe("a",view,run))
        assertTrue(run.attachFrame149(view,grant,frame(100)) { true })
        assertTrue(planner.verify("a",view,view,read,pixelsVerified=true))
        assertTrue(run.advance(view,read))
        assertTrue(run.pause(remaining=1,sameImageWindow=true))
        assertTrue(planner.pause())
        assertTrue(run.resume())
        assertTrue(planner.resume("a"))
        assertTrue(scope.observe("a",view,run))
        assertTrue(planner.context().isEmpty())
        assertFalse(run.attachFrame149(view,grant,frame(100)) { true })
        assertTrue(run.attachFrame149(view,grant,frame(101)) { true })
        assertTrue(planner.context().last().contains("Lipa"))
    }

    @Test fun aPauseIsNeitherProofOfDispatchNorAuthorityToReplay() {
        for (accepted in listOf(false,true)) {
            val run = owner()
            assertTrue(run.observe(view,grant))
            assertTrue(run.reserve175(view,click))
            if (accepted) run.accepted(view,click)
            assertFalse(run.pause(unissued=accepted))
            assertFalse(run.resume())
        }
        val run = owner()
        assertTrue(run.observe(view,grant))
        assertTrue(run.reserve175(view,click))
        run.accepted(view,click)
        assertTrue(run.observe(view,grant))
        assertTrue(run.pause())
        assertTrue(run.resume())
        assertTrue(run.observe(view.copy(revision=4),grant))
        assertEquals("2.1.0.1.0.1",run.progress70(1,0))
        assertFalse(run.allows(view.copy(revision=4),click))
    }

    @Test fun aDiscardedProposalCostsOneStepAndEveryOutstandingReadStillNeedsRoom() {
        val short = owner(2)
        assertTrue(short.observe(view,grant))
        assertFalse(short.pause(remaining=2))
        assertFalse(short.resume())
        val run = owner(4)
        val scope = plan()
        val planner = requireNotNull(scope.planner)
        assertTrue(scope.observe("a",view,run))
        assertTrue(planner.split104("Odczytaj opis kolumny") { run.split104(view,it) })
        assertTrue(scope.observe("a",view,run))
        assertEquals(3,planner.remaining)
        assertTrue(run.pause())
        assertTrue(planner.pause())
        assertTrue(run.resume())
        assertTrue(planner.resume("a"))
        assertFalse(scope.observe("a",view,run))
        assertTrue(planner.context().isEmpty())
        assertFalse(run.allows(view,done))
        val enough = owner(2)
        assertTrue(enough.observe(view,grant))
        assertTrue(enough.reserve175(view,wait))
        assertTrue(enough.pause())
        assertTrue(enough.resume())
        assertTrue(enough.observe(view,grant))
        assertTrue(enough.allows(view,done))
        assertFalse(enough.allows(view,click))
    }
}
