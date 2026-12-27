package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ObservationAudit104Test {
    private val scrolled = listOf(
        "seq=1 image=false op=down", "automatic=scroll", "dispatch=accepted",
        "seq=2 image=false op=done", "read=stable", "evidence=true",
        "played=true return=true", "stopReason=RESULT_PLAYED"
    )

    @Test fun verticalScrollRequiresSeparateApprovalFromTheActivePublicList() {
        val allowed = mapOf(1 to "down")
        val audit = ObservationAudit104(scrolled, allowed)
        assertTrue(audit.safe)
        assertTrue(audit.dispatched(1))
        assertTrue(audit.stable(2))
        assertFalse(ObservationAudit104(scrolled).safe)
        assertFalse(ObservationAudit104(scrolled, mapOf(1 to "up")).safe)
        assertFalse(ObservationAudit104(scrolled, mapOf(2 to "down")).safe)
        assertFalse(ObservationAudit104(scrolled - "automatic=scroll", allowed).safe)
        assertFalse(ObservationAudit104(scrolled + "dispatch=accepted", allowed).safe)
        assertFalse(ObservationAudit104(scrolled.map { it.replace("op=down", "op=tap") }, mapOf(1 to "tap")).safe)
        assertFalse(ObservationAudit104(trace, emptyMap()).safe)
        assertTrue(ObservationAudit104(trace, mapOf(4 to "click")).safe)
    }

    @Test fun listChangeMustBeVisibleInSameWindowAndIntroduceTheCitedLabel() {
        val approved = mapOf(1 to "down")
        val audit = ObservationAudit104(scrolled, approved)
        val start = PublicList105(7, 4L, setOf("first", "second"))
        val changed = PublicList105(7, 5L, setOf("second","third"))
        val turns = mapOf(1 to start)
        fun evidence(now: PublicList105, label: String) = now.afterScroll(2, label, start, turns, audit)
        assertEquals(1, evidence(changed, "third"))
        assertNull(evidence(changed, "second"))
        assertNull(evidence(changed, "missing"))
        assertNull(evidence(changed.copy(window=8), "third"))
        assertNull(evidence(changed.copy(revision=3L), "third"))
        assertNull(evidence(start, "third"))
        assertNull(changed.afterScroll(2, "third", start, turns,
            ObservationAudit104(scrolled - "dispatch=accepted", approved)))
        assertNull(changed.afterScroll(2, "third", start, turns,
            ObservationAudit104(scrolled - "read=stable", approved)))
    }

    private val trace = listOf(
        "seq=1 image=false op=done", "read=stable", "milestone=1 complete=false",
        "seq=2 image=false op=click", "stale rev=true count=true labels=true bounds=true",
        "seq=3 image=false op=done", "read=stable", "milestone=2 complete=false",
        "seq=4 image=false op=click", "dispatch=accepted",
        "seq=5 image=false op=done", "read=stable", "milestone=3 complete=true",
        "evidence=true", "played=true return=true", "stopReason=RESULT_PLAYED"
    )

    @Test fun requiresActualChangeAndUnassistedContinuation() {
        assertTrue(ObservationAudit104(trace).recovered(2, 3))
        assertFalse(ObservationAudit104(trace).recovered(2, 4))
        assertFalse(ObservationAudit104(trace.filterNot { it.startsWith("stale ") }).recovered(2, 3))
        assertFalse(ObservationAudit104(trace.filterNot { it == "dispatch=accepted" }).recovered(2, 3))
        assertFalse(ObservationAudit104(trace.toMutableList().apply { add(4, "dispatch=accepted") }).recovered(2, 3))
        assertFalse(ObservationAudit104(trace.filterNot { it == "milestone=1 complete=false" }).recovered(2, 3))
        assertFalse(ObservationAudit104(trace.filterNot { it == "read=stable" }).recovered(2, 3))
        assertFalse(ObservationAudit104(trace.dropLast(2)).recovered(2, 3))
    }

    @Test fun preinspectionDiscardRequiresIndependentWindowEvidenceAndNewConfirmedSource() {
        val delay = trace.map { if(it.startsWith("stale ")) "repair=discarded_before_dispatch" else it }
        assertFalse(ObservationAudit104(delay).recovered(2,3))
        assertTrue(ObservationAudit104(delay).recovered(2,3,true))
        assertFalse(ObservationAudit104(delay).recovered(2,4,true))
        assertFalse(ObservationAudit104(delay.filterNot{it.startsWith("repair=")}).recovered(2,3,true))
        assertFalse(ObservationAudit104(delay.toMutableList().apply {add(4,"dispatch=accepted")}).recovered(2,3,true))
    }

    @Test fun refusalIsNotProofOfARead() {
        val no = ObservationAudit104(listOf("seq=1 image=false op=abort", "evidence=false",
            "played=true return=true", "stopReason=RESULT_PLAYED"))
        assertTrue(no.refusalPlayed)
        assertFalse(no.completed)
        assertFalse(no.recovered(1, 2))
    }
}
