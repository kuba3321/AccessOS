package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Planning104Test {
    @Test fun muteAndCheckSurfaceDuringTransientNoticeAfterAutomaticTab() {
        val window = Settling60()
        window.opened(10,true)
        // The first complete frame includes a dismissible live region.
        assertFalse(window.waitForNotice106(780,false))
        assertTrue(window.waitForNotice106(900,true))
        assertTrue(window.waitForNotice106(2600,true))
        window.event(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE,2620)
        assertTrue(window.waitForNotice106(2790,true))
        assertFalse(window.waitForNotice106(2870,true))
        assertFalse(window.waitForNotice106(4511,true))
        window.opened(5000,false)
        assertFalse(window.waitForNotice106(5700,true))
        window.opened(6000,true)
        window.observationReady()
        assertFalse(window.waitForNotice106(7000,true))
    }

    private val grant = Grant61("test.nav","sig",2,"Próba",Access61.NAV)
    private val tap = Move60("click","n03")
    private val label = Item60("n01","Odczyt","TextView","",Box60(0,5,30,20),emptyList())
    private val other = Item60("n03","Druga","Tab","",Box60(20,30,90,65),listOf("click"),true)
    private val view = View60(grant.pkg,42,1,100,100,listOf(label, other))
    private fun controller(steps:Int=35) = Runtime60(steps,control101=ControlProfile101.STANDARD){0L}

    @Test fun plannedTabWaitsForRecycledRowsBeforeReadingAndHasOneFixedDeadline() {
        val settling=Settling60()
        settling.launching(0)
        assertTrue(settling.changingPage104(470))
        assertFalse(settling.changingPage104(770))
        settling.opened(10,true)
        assertFalse(settling.busy(460))
        assertTrue(settling.changingPage104(460))
        assertFalse(settling.changingPage104(760))
        settling.opened(900,true)
        settling.observationReady()
        assertFalse(settling.changingPage104(1040))
        settling.opened(1200)
        assertFalse(settling.changingPage104(1610))
    }

    @Test fun muteTabWatchUsesTheSameWindowOnlyWhileTheProposalIsOutstanding() {
        val wait=Settling60()
        wait.holdProposal106(grant,view,100)
        // The watchdog may be ahead of both the selection event and the new revision.
        assertEquals(42,wait.surfaceOnly106(120,true))
        assertNull(wait.surfaceOnly106(125,false))
        assertNull(wait.surfaceOnly106(8_100,true))
        wait.holdProposal106(grant,view,9_000)
        wait.endProposal106()
        assertNull(wait.surfaceOnly106(9_200,true))
        for (invalid in listOf(view.copy(dialog=true),view.copy(items=listOf(label)),
                view.copy(items=listOf(other.copy(editable=true))))) {
            wait.holdProposal106(grant,invalid,10_000)
            assertNull(wait.surfaceOnly106(10_002,true))
        }
        wait.holdProposal106(grant.copy(network=true),view,10_000)
        assertNull(wait.surfaceOnly106(10_002,true))
    }

    @Test fun oldTabProposalWaitsOnlyForRecentStructuralChangeAndCannotExtendDeadline() {
        val window=Settling60()
        assertEquals(0L,window.beforeTab104(100,14,14))
        window.event(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT,120)
        assertEquals(0L,window.beforeTab104(140,14,15))
        window.event(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE,160)
        assertEquals(0L,window.beforeTab104(170,15,15))
        assertEquals(700L,window.beforeTab104(210,14,15))
        assertTrue(window.changingPage104(909))
        window.event(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,0,860)
        assertFalse(window.changingPage104(910))
        window.observationReady()
        assertEquals(0L,window.beforeTab104(950,15,16))
    }

    @Test fun abandonedDecisionIsNotAWaitOrAnExecutedActionAndUsesOneReplan() {
        val run = controller()
        assertTrue(run.observe(view,grant))
        val fresh = view.copy(revision=2,items=listOf(label,other.copy(state="selected",ops=emptyList())))
        assertFalse(run.stale104(view,fresh.copy(window=99),tap,2))
        assertFalse(run.stale104(view,fresh.copy(dialog=true),tap,2))
        assertFalse(run.stale104(view,fresh,Move60("set_text","n01","nie"),2))
        assertFalse(run.stale104(view,fresh,Move60("done","n01"),2))
        assertTrue(run.stale104(view,fresh,tap,2))
        assertFalse(run.stale104(view,fresh,tap,2))
        assertTrue(run.observe(fresh,grant))
        assertTrue(run.history().any { "nie wykonano" in it && "click" in it })
        assertEquals("2.2.1.1.1.0",run.progress70(2,1))
        assertFalse(run.allows(fresh,tap))
        assertTrue(run.allows(fresh,Move60("done","n03")))
    }

    @Test fun extraReadCannotSpendTimeOrStepsReservedForMainGoal() {
        val run=controller(3)
        assertTrue(run.observe(view,grant))
        assertFalse(run.split104(view,3))
        assertTrue(run.split104(view,2))
        assertTrue(run.observe(view,grant))
        assertEquals("2.2.0.0.1.0",run.progress70(2,0))
        assertFalse(run.split104(view,2))
        run.stop()
        assertFalse(run.split104(view,2))
        val legacy=Runtime60 { 0L }
        assertTrue(legacy.observe(view,grant))
        assertFalse(legacy.split104(view,2))
    }

    @Test fun explorationDuringExtraReadDoesNotEnableAnyWriteOrUntrustedNode() {
        assertTrue(Planning104.guard(grant,view,tap))
        assertTrue(Planning104.guard(grant,view,Move60("done","n01")))
        assertFalse(Planning104.guard(grant,view,Move60("open",value="inna")))
        assertFalse(Planning104.guard(grant,view,Move60("toggle","n03")))
        assertFalse(Planning104.guard(grant,view.copy(items=listOf(other.copy(verifiedTab=false))),tap))
        assertFalse(Planning104.guard(grant,view.copy(dialog=true),tap))
        assertFalse(Planning104.guard(grant.copy(network=true),view,tap))
        assertFalse(Planning104.guard(grant.copy(mode=Access61.READ),view,tap))
    }

    @Test fun interveningReadResumesAtRequiredParentWithCorrectionAndProof() {
        val scope = Scope61.fromPlan(listOf(Subgoal61("a","app","Główny odczyt"),Subgoal61("b","app","Następny",listOf("a"))),
            "app",mapOf("app" to grant),ControlProfile101.STANDARD)
        val planner=requireNotNull(scope.planner)
        val run=controller()
        assertTrue(scope.observe("app",view,run))
        assertTrue(planner.split104("Jednostka odczytu"){run.split104(view,it)})
        assertTrue(scope.observe("app",view,run))
        val answer=Move60("done","n01")
        assertTrue(planner.verify("app",view,view,answer,cited=true))
        assertTrue(run.advance(view,answer))
        assertTrue(run.pause() && planner.pause())
        assertTrue(run.resume() && planner.resume("app"))
        assertTrue(scope.observe("app",view.copy(revision=2),run))
        val corrected=scope.snapshot("W innej jednostce",run,true)
        assertTrue(corrected.context.first().endsWith("W innej jednostce"))
        assertTrue(corrected.context.last().endsWith(label.text))
        assertNull(corrected.defer)
        assertEquals(0,scope.completed)
        assertEquals("a",planner.current!!.id)
        assertFalse(planner.canSplit104)
    }

    @Test fun changingALiveNumberNeverSuppliesFalseEvidence() {
        val clock = label.copy(role="Chronometer",text="10:20")
        val first = view.copy(items=listOf(clock, other))
        val now = first.copy(revision=2,items=listOf(clock.copy(text="10:21"),other))
        val proof = requireNotNull(ScreenReading60.capture(first,clock.id))
        assertNull(proof.read(now))
        assertFalse(Guard60.sameRead(first,now))
        assertTrue(Planning104.settled(first,now))
        assertFalse(Planning104.settled(first,now.copy(window=43)))
        assertFalse(Planning104.settled(first,now.copy(items=listOf(clock.copy(text="12:30 Alarm"),other))))
        assertFalse(Planning104.settled(first,now.copy(items=listOf(clock,other.copy(text="Zmiana")))))
    }

    @Test fun meaningfulLongCorrectionAndGoalMustBothReachTheNegotiatedServer() {
        val goal = "Odczytaj wartości dla wskazanego wcześniej okresu, pomijając pozycje nieobowiązujące i archiwalne."
        val update = "Interesuje mnie wyłącznie pierwsza połowa okresu w strefie urządzenia."
        val scope = Scope61.fromPlan(listOf(Subgoal61("a","app",goal),Subgoal61("b","app","Drugi odczyt")),
            "app",mapOf("app" to grant),ControlProfile101.STANDARD)
        val run = controller()
        assertTrue(scope.observe("app",view,run))
        assertFalse(scope.correct(update))
        val data = scope.snapshot(update,run,planning104=true)
        assertTrue(data.wireContext103(true,planning104=true).first().endsWith(update))
        assertTrue(data.wireContext103(true,planning104=true).first().startsWith(goal))
        assertTrue(data.wireContext103(false).first().length<=160)
        assertFalse(scope.correct("PIN 1234"))
    }
}
