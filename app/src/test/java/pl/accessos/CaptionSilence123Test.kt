package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CaptionSilence123Test {
    @Test fun onlyTheCurrentSessionCanClaimSilenceAfterEveryActualRelease() {
        val gate = Privacy91()
        val session = requireNotNull(gate.permit())
        val recorder = requireNotNull(gate.reserve(session) { fail("Unexpected recorder stop") })
        val transport = requireNotNull(gate.reserve(session) { fail("Unexpected transport stop") })
        assertNull(gate.silenceForCaption(session))
        recorder.released()
        recorder.released()
        assertNull(gate.silenceForCaption(session))
        transport.released()
        assertNull(gate.silenceForCaption(null))
        assertNull(gate.silenceForCaption(Any()))
        assertNull(gate.silenceForCaption(Privacy91().permit()))
        val silence = requireNotNull(gate.silenceForCaption(session))
        assertTrue(silence.current())
        assertSame(session,gate.permit())
        assertTrue(gate.valid(session))
        assertNull(gate.silenceForCaption(session))
        assertNull(gate.reserve(gate.permit()) { fail() })
        assertNull(gate.reserveLocal(Handoff91.Ticket()) { fail() })
        assertFalse(gate.send(session) { error("PCM during OCR") })
        silence.close()
        assertFalse(silence.current())
        assertFalse(gate.valid(session))
        assertNull(gate.reserve(session) { fail() })
        assertFalse(gate.send(session) { error("Delayed PCM after STOP") })
        assertNull(gate.silenceForCaption(session))
        val fresh = requireNotNull(gate.permit())
        val next = requireNotNull(gate.silenceForCaption(fresh))
        silence.close()
        assertTrue(next.current())
        assertSame(fresh,gate.permit())
        assertNull(gate.reserve(fresh) { fail() })
        next.close()
        val restarted = requireNotNull(gate.reserve(gate.permit()) {})
        assertTrue(gate.send(gate.permit()) { true })
        restarted.released()
    }

    @Test fun privateHandoffPreemptsCaptionAndLateCloseCannotReleaseItsLock() {
        val gate = Privacy91()
        val old = gate.permit()
        val silence = requireNotNull(gate.silenceForCaption(old))
        val ticket = requireNotNull(gate.block())
        assertFalse(silence.current())
        assertNull(gate.silenceForCaption(old))
        assertNull(gate.silenceForCaption(gate.permit()))
        assertTrue(gate.confirm(ticket))
        silence.close()
        assertTrue(gate.ready(ticket))
        assertNull(gate.permit())
        assertTrue(gate.end(ticket))
        val fresh = requireNotNull(gate.permit())
        silence.close()
        assertSame(fresh,gate.permit())
        assertFalse(gate.valid(old))
    }

    @Test fun neitherAProcessFaultNorAFailedReleaseCanBeClearedByCaptionCleanup() {
        val gate = Privacy91()
        val session = gate.permit()
        val silence = requireNotNull(gate.silenceForCaption(session))
        gate.fault()
        assertFalse(silence.current())
        silence.close()
        assertNull(gate.permit())
        assertNull(gate.silenceForCaption(session))
        assertFalse(gate.send(session) { error("PCM after fault") })

        val broken = Privacy91()
        val permit = broken.permit()
        requireNotNull(broken.reserve(permit) {}).released(false)
        assertNull(broken.silenceForCaption(permit))
        assertNull(broken.permit())
    }
}
