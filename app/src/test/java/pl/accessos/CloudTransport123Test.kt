package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CloudTransport123Test {
    @Test fun captionSilenceAndExpiredSessionsNeverStartTheSocketFactory() {
        val gate = Privacy91()
        val old = gate.permit()
        val silence = requireNotNull(gate.silenceForCaption(old))
        var calls = 0
        fun denied() {
            val transport = CloudTransport123(gate,old)
            assertTrue(runCatching { transport.open({ calls++ },{ fail() },{}) }.isFailure)
            assertEquals(0,calls)
        }
        denied()
        silence.close()
        denied()
    }

    @Test fun setupFailureReleasesTheReservationWithoutCancellingAnUninitialisedSocket() {
        val gate = Privacy91()
        val transport = CloudTransport123(gate,gate.permit())
        val failure = IllegalArgumentException("Invalid request")
        var stops = 0
        val result = runCatching {
            transport.open<Any>({ throw failure },{ error("No socket exists") },{ stops++ })
        }
        assertSame(failure,result.exceptionOrNull())
        transport.close()
        assertEquals(1,stops)
        requireNotNull(gate.silenceForCaption(gate.permit())).close()
    }

    @Test fun handoffDuringOpenWaitsForCancellationOfTheReturnedSocket() {
        val gate = Privacy91()
        val transport = CloudTransport123(gate,gate.permit())
        val socket = Any()
        lateinit var ticket: Handoff91.Ticket
        val order = mutableListOf<String>()
        val result = runCatching {
            transport.open({
                assertFalse(Thread.holdsLock(gate))
                assertNull(gate.silenceForCaption(gate.permit()))
                ticket = requireNotNull(gate.block())
                assertFalse(gate.confirm(ticket))
                assertTrue(order.isEmpty())
                socket
            }, {
                assertSame(socket,it)
                assertFalse(Thread.holdsLock(gate))
                assertFalse(gate.confirm(ticket))
                order += "cancel"
            }, { order += "stop" })
        }
        transport.close()
        assertTrue(result.isFailure)
        assertEquals(listOf("cancel","stop"),order)
        assertTrue(gate.confirm(ticket))
    }

    @Test fun successfulConnectionHoldsTheGateUntilExactlyOneStop() {
        val gate = Privacy91()
        val transport = CloudTransport123(gate,gate.permit())
        var cancelled = 0
        var stopped = 0
        val socket = Any()
        assertSame(socket,transport.open({ socket },{ cancelled++ },{ stopped++ }))
        assertNull(gate.silenceForCaption(gate.permit()))
        val ticket = requireNotNull(gate.block())
        transport.close()
        assertEquals(1,cancelled)
        assertEquals(1,stopped)
        assertTrue(gate.confirm(ticket))
    }

    @Test fun failedSocketCancellationFaultsTheProcessGate() {
        val gate = Privacy91()
        val transport = CloudTransport123(gate,gate.permit())
        transport.open({ Any() },{ error("cancel failed") },{})
        transport.close()
        assertNull(gate.permit())
    }
}
