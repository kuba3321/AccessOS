package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CapturePace132Test {
    private var now=1000L
    private var active=true
    private var sent=0
    private var refusals=0
    private var waiting:(()->Unit)?=null
    private val clock=CapturePace132 { now }
    private fun request() = clock.request({ active },{ ++refusals },{ delay,action ->
        assertNull(waiting)
        assertTrue(delay in 1..400)
        waiting=action
        true
    }) { ++sent }
    private fun resume() { val call=checkNotNull(waiting);waiting=null;call() }

    @Test fun delayedAuthorizationCannotSpendOrExtendTheOsCaptureDeadline() {
        var started = -1L
        clock.request({ now+=2100; true },{ ++refusals },{ _,_->false },2500L) { started=now }
        assertEquals(3100L,started)
        now+=500
        clock.request({ now+=2501; true },{ ++refusals },{ _,_->false },2500L) { ++sent }
        assertEquals(0,sent)
        assertEquals(1,refusals)
    }

    @Test fun noDelayOnFirstFrameOrAfterAQuietInterval() {
        request()
        now+=800
        request()
        assertEquals(2,sent)
        assertNull(waiting)
    }

    @Test fun shortIntervalWaitsThenRechecksWithoutRetry() {
        request()
        now+=333
        request()
        assertEquals(1,sent)
        now+=67
        resume()
        assertEquals(2,sent)
        assertEquals(0,refusals)
    }

    @Test fun cancelledWhileWaitingNeverTouchesTheWindow() {
        request()
        request()
        active=false
        now+=400
        resume()
        assertEquals(1,sent)
        assertEquals(1,refusals)
    }

    @Test fun racingCaptureDoesNotQueueAnotherRetry() {
        request()
        request()
        now+=401
        request()
        resume()
        assertEquals(2,sent)
        assertEquals(1,refusals)
        assertNull(waiting)
    }

    @Test fun refusedSchedulerDoesNotCapture() {
        request()
        clock.request({true},{++refusals},{ _,_->false }) { ++sent }
        assertEquals(1,sent)
        assertEquals(1,refusals)
    }
}
