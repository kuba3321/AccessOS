package pl.accessos

import org.junit.Assert.*
import org.junit.Test

/** Drive the real local gates with a fake clock and explicit Android callback order. */
class RetryVoice179Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV)
    private val view = View60(grant.pkg, 8, 3, 360, 760, listOf(
        Item60("n01", "Atlas", "TextView", "heading", Box60(0, 0, 350, 55), emptyList()),
        Item60("n02", "Lipa", "Button", "", Box60(0, 80, 330, 130), listOf("click"))
    ))
    @Test fun onlyAnIdenticalCaptureCanShareTheIdleWindowCheck() {
        val token=Revision179.Window(view)
        val guard=AudioWatch137()
        guard.inspected(10L,token,1,view.revision)
        fun due(selected:View60?,screen:View60,attempt:Revision179.Window?=token)=
            guard.next(20L,guard.capture(attempt,selected,screen),1,view.revision)
        assertEquals(340L,due(view,view.copy()))
        assertEquals(0L,due(view,view.copy(items=emptyList())))
        assertEquals(0L,due(null,view))
        assertEquals(0L,due(view,view,Revision179.Window(view)))
        assertEquals(0L,due(view,view,null))
        val moved=view.copy(window=9)
        assertEquals(0L,due(moved,moved))
    }

    private var now = 1_000L
    private val run = Runtime60(12, control101 = ControlProfile101.STANDARD, owner106 = true) { now }
    private val voice = Voice61Gate()
    private val window = SpeechWindow178()
    private val audio = CaptureAudio168(run, true, Access96.OWNER, true, view)
    private var consent = true
    private val results = mutableListOf<Photo60?>()
    private val shot = Shot60({ audio.current(run, true) { consent } }) { results.add(it) }
    private val pace = CapturePace132 { now }

    private fun frame(at: Long): Photo60 {
        val jpeg = byteArrayOf(1, 2, 3)
        return Photo60(view, jpeg, Ground60.stamp(jpeg), at, "a".repeat(44))
    }

    private fun spokenPauseAndResume() {
        val held = frame(now)
        assertTrue(run.observe(view, grant))
        assertTrue(run.attachFrame149(view, grant, held) { true })
        val pause = requireNotNull(voice.arm(null, false))
        assertTrue(voice.detect(pause))
        assertTrue(window.sample(view, grant, 1))
        now += 400
        assertTrue(SpeechWindow178.sameFrame(held, held, frame(now), now))
        assertTrue(window.approve(view, grant, 1))
        assertEquals("pause", voice.resolve(requireNotNull(voice.finish(pause, "Pauza")), "pause"))
        assertTrue(run.pause())
        held.jpeg.fill(0)
        window.reset()
        val resume = requireNotNull(voice.arm(null, true))
        assertTrue(voice.detect(resume))
        assertTrue(window.sample(view, grant, 2))
        assertFalse(window.current(view, grant, 2))
        assertTrue(window.approve(view, grant, 2))
        assertFalse(window.current(view, grant, 1))
        assertTrue(window.current(view, grant, 2))
        assertEquals("resume", voice.resolve(requireNotNull(voice.finish(resume, "Wznów")), "resume"))
        assertTrue(run.resume())
    }

    @Test fun resumedCaptureCanFinishEncodingWhenThePixelsAreStillFresh() {
        spokenPauseAndResume()
        val sent = now
        val at = sent+2000L
        val callback = sent+2100L
        now = sent+2600L // clock after the live grant and window checks
        assertTrue(shot.onResponse())
        val limit = requireNotNull(FrameDeadline181.expires(sent,callback,at,now))
        assertEquals(at+2500L,limit)
        assertFalse(shot.claimTimeoutRetry())
        val image = frame(at)
        now += 80L
        shot.finish(image) { now<=limit }
        assertSame(image,results.single())
    }

    @Test fun lateOrUntrustedTimestampsNeverExtendTheImageLease() {
        assertNull(FrameDeadline181.expires(1000,3501,3400,3501))
        assertNull(FrameDeadline181.expires(1000,1100,999,1100))
        assertNull(FrameDeadline181.expires(1000,1100,1101,1100))
        assertNull(FrameDeadline181.expires(1000,1100,1010,3511))
        assertNull(FrameDeadline181.expires(1000,1100,1010,1099))
    }

    @Test fun revocationBeatsTheNewPixelDeadlineAfterAResume() {
        spokenPauseAndResume()
        assertTrue(shot.onResponse())
        val end=requireNotNull(FrameDeadline181.expires(now,now+2050,now+2000,now+2100))
        val image=frame(now+2000)
        consent=false
        now+=2600
        shot.finish(image) { now<=end }
        assertEquals(listOf<Photo60?>(null),results)
        assertArrayEquals(ByteArray(3),image.jpeg)
        assertFalse(shot.claimTimeoutRetry())
    }

    @Test fun aDelayedAndroidRefusalInvalidatesTheSecondFrameEvenAfterItsCallback() {
        spokenPauseAndResume()
        assertTrue(shot.claimTimeoutRetry())
        assertTrue(shot.onResponse()) // replacement is already in the encoder
        val image=frame(now)
        shot.platformRefused()
        assertFalse(shot.allowed())
        shot.finish(image)
        assertEquals(listOf<Photo60?>(null),results)
        assertArrayEquals(ByteArray(3),image.jpeg)
    }

    @Test fun latePrivateWindowCancelsTheWholeTurnEvenAfterDeliveringItsPicture() {
        var cancellations=0
        val privacy=CapturePrivacy181()
        val epoch=Any()
        fun failFor(origin:Any, reason:CaptureFailure106) {
            privacy.refused(origin,epoch,reason) {
                assertTrue(privacy.blocked)
                cancellations++
            }
        }
        shot.finish(frame(now))
        assertNotNull(results.single())
        failFor(Any(),CaptureFailure106.SECURE_WINDOW)
        failFor(epoch,CaptureFailure106.RATE_LIMIT)
        assertFalse(privacy.blocked)
        assertEquals(0,cancellations)
        failFor(epoch,CaptureFailure106.SECURE_WINDOW)
        failFor(epoch,CaptureFailure106.SECURE_WINDOW)
        assertTrue(privacy.blocked)
        assertEquals(1,cancellations)
    }

    @Test fun missingCallbackCannotBeRetriedAfterRevocationEvenIfAccessReturns() {
        spokenPauseAndResume()
        assertTrue(shot.allowed())
        now += 2_500
        consent = false
        assertFalse(shot.claimTimeoutRetry())
        consent = true
        assertFalse(shot.allowed())
        assertFalse(shot.claimTimeoutRetry())
    }

    @Test fun revocationBetweenMissingCallbackAndPacedRetryPermanentlyBlocksDispatch() {
        spokenPauseAndResume()
        var sent = 0
        pace.request(shot::allowed, { fail() }, { _, _ -> false }) { sent++ }
        now += 2_500
        // A separate local capture just consumed the shared Android slot.
        pace.request({ true }, { fail() }, { _, _ -> false }) {}
        assertTrue(shot.claimTimeoutRetry())
        var delayed: (() -> Unit)? = null
        pace.request(shot::allowed, { shot.finish(null) }, { delay, fire ->
            assertEquals(400L, delay)
            delayed = fire
            true
        }) { sent++ }
        consent = false
        now += 400
        requireNotNull(delayed).invoke()
        consent = true
        assertEquals(1, sent)
        assertFalse(audio.current(run, true) { true })
        assertFalse(shot.claimTimeoutRetry())
        val late = frame(now)
        shot.finish(late)
        assertEquals(listOf<Photo60?>(null), results)
        assertArrayEquals(ByteArray(3), late.jpeg)
    }

    @Test fun callbackEndsRetryEligibilityEvenIfItsFrameExpiresDuringEncoding() {
        spokenPauseAndResume()
        assertTrue(shot.allowed())
        val image = frame(now)
        assertTrue(shot.onResponse())
        now += 2_501
        assertFalse(shot.claimTimeoutRetry())
        shot.finish(image) { now - it.capturedAt in 0L..2_500L }
        assertEquals(listOf<Photo60?>(null), results)
        assertArrayEquals(ByteArray(3), image.jpeg)
    }

    @Test fun oneMissingCallbackAllowsOnlyANewCaptureAndAnIndependentMatchingFrame() {
        spokenPauseAndResume()
        assertTrue(shot.allowed())
        now += 2_500
        assertTrue(shot.claimTimeoutRetry())
        assertFalse(shot.claimTimeoutRetry())
        assertTrue(shot.onResponse())
        shot.finish(frame(now))
        val first = requireNotNull(results.single())
        val fresh = frame(now + 400)
        now += 400
        assertFalse(Pixel63.matches149(first, first) { now })
        assertTrue(Pixel63.matches149(first, fresh) { now })
        assertFalse(Pixel63.matches149(first, fresh) { now + 2_501 })
        assertTrue(run.observe(view, grant))
        assertFalse(run.allows(view, Move60("done", "n01")))
        assertFalse(run.attachFrame149(view, grant, frame(1_000L)) { true })
        assertTrue(run.attachFrame149(view, grant, fresh) { audio.current(run, true) { consent } })
        assertTrue(run.allows(view, Move60("done", "n01")))
    }

    @Test fun aNewSpeechApprovalCannotMoveThePausedOfferToAnotherWindow() {
        spokenPauseAndResume()
        val replacement = view.copy(window = view.window + 1)
        window.reset()
        assertTrue(window.approve(replacement, grant, 3))
        assertFalse(run.observe(replacement, grant))
        assertFalse(run.observe(view, grant))
    }
}
