package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimePixels174Test {
    private val grant = Grant61("org.example.draw", "signed", 1, "Rysunek", Access61.NAV)
    private val view = View60(grant.pkg, 3, 7, 720, 1280, emptyList())
    private val tap = Move60("tap_image", value = "Fioletowa plama", box = Box60(80,490,320,620))
    private val pixels = OwnerProtocol106.PIXELS174
    private val jpeg = byteArrayOf(1,2,3)
    private val frame = Photo60(view, jpeg, Ground60.stamp(jpeg), 10, "a".repeat(44))
    private fun fresh(steps: Int = 12) = Runtime60(steps, control101 = ControlProfile101.STANDARD) { 0L }
    private fun attach(run: Runtime60, g: Grant61 = grant, pic: Photo60 = frame, live: () -> Boolean = { true }) {
        assertTrue(run.observe(pic.view, g))
        assertTrue(run.attachFrame149(pic.view, g, pic, live))
    }

    private fun ready(live: () -> Boolean = { true }) = fresh().also { run ->
        attach(run)
        assertTrue(run.offerPixels174(view, live))
        assertEquals(pixels, run.availableOps(view, pixels.toSet()).toList())
    }

    @Test fun onlyACompleteExplicitOfferCanExposePixelsAlongsideOrdinaryChoices() {
        val run = fresh()
        assertFalse(run.offerPixels174(view) { true })
        attach(run)
        assertTrue(run.availableOps(view, pixels.toSet()).isEmpty())
        assertFalse(run.allows(view, tap))
        assertTrue(run.offerPixels174(view) { true })
        assertFalse(run.offerPixels174(view) { true })
        assertFalse(run.allows(view, tap))
        val ordinary = linkedSetOf("wait","back","read_chart")
        assertEquals(ordinary.toList() + pixels, run.availableOps(view, ordinary + pixels).toList())
        assertTrue(run.allows(view, Move60("wait")))
        assertTrue(run.allows(view, Move60("back")))
        assertTrue(run.allows(view, Move60("abort")))
        assertFalse(run.allows(view, tap.copy(op = "tap")))
        assertFalse(run.allows(view, tap.copy(id = "n01")))
        assertFalse(run.allows(view, tap.copy(percent = 10)))
        assertTrue(run.allows(view, tap))
        val partial = fresh()
        attach(partial)
        assertTrue(partial.offerPixels174(view) { true })
        assertTrue(partial.availableOps(view, pixels.toSet() - "tap_image").isEmpty())
        assertFalse(partial.allows(view, tap))
    }

    @Test fun committingRequiresTheExactDecisionAndNeverProducesANavigationReceipt() {
        assertFalse(ready().commitPixels174(view, tap))
        for (different in listOf(tap.copy(value = "Inny obiekt"), tap.copy(op = "hold_image"),
            tap.copy(box = Box60(81,490,321,620)))) {
            val run = ready()
            assertTrue(run.allows(view, tap))
            assertFalse(run.commitPixels174(view, different))
            assertFalse(run.commitPixels174(view, tap))
        }
        val run = ready()
        assertTrue(run.allows(view, tap))
        assertTrue(run.commitPixels174(view, tap))
        run.accepted(view, tap)
        assertFalse(run.commitPixels174(view, tap))
        assertFalse(run.pause(unissued = true))
        assertFalse(run.observe(view.copy(revision = 8), grant))
        assertTrue(run.history().isEmpty())
    }

    @Test fun measuredSliderNeedsItsOriginalTargetAndALocalTrackAtCommit() {
        val drag = Move60("drag_slider", value = "Skala", box = Box60(80,490,560,580), percent = 75)
        val measured = drag.copy(track = Track63(120,520,535,210,SliderProfile63(20,20,4,87)))
        val missing = ready()
        assertTrue(missing.allows(view, drag))
        assertFalse(missing.commitPixels174(view, drag))
        val changed = ready()
        assertTrue(changed.allows(view, drag))
        assertFalse(changed.commitPixels174(view, measured.copy(percent = 80)))
        val run = ready()
        assertTrue(run.allows(view, drag))
        assertTrue(run.allows(view, measured))
        assertTrue(run.commitPixels174(view, measured))
        assertFalse(run.commitPixels174(view, measured))
    }

    @Test fun aNativeControlAnOmissionOrADiscardedFrameCannotBecomeAGesture() {
        val button = Item60("n01", "Mapa", "Button", "", requireNotNull(tap.box), listOf("click"))
        val mapped = view.copy(items = listOf(button))
        val gap = view.copy(localOcrVeto = true, omitted161 = listOf(button.box))
        val native = fresh()
        attach(native, pic = frame.copy(view = mapped))
        assertFalse(native.offerPixels174(mapped) { true })
        val partial = fresh()
        attach(partial, pic = frame.copy(view = gap, blocked63 = gap.omitted161))
        assertFalse(partial.offerPixels174(gap) { true })
        val stale = ready()
        assertTrue(stale.allows(view, tap))
        assertFalse(stale.commitPixels174(view.copy(revision = 8), tap))
        assertFalse(stale.commitPixels174(view, tap))
        val sent = ready()
        sent.sent(view, tap)
        assertFalse(sent.observe(view, grant))
        assertFalse(sent.commitPixels174(view, tap))
    }

    @Test fun lostFrameOrEitherRevocationPermanentlyClosesThePixelOffer() {
        for (loseFrame in listOf(false, true)) {
            var live = true
            val run = fresh()
            attach(run) { !loseFrame || live }
            assertTrue(run.offerPixels174(view) { loseFrame || live })
            assertEquals(pixels.toSet(), run.availableOps(view, pixels.toSet()))
            assertTrue(run.allows(view, tap))
            live = false
            assertFalse(run.allows(view, tap))
            live = true
            assertFalse(run.offerPixels174(view) { true })
            assertFalse(run.commitPixels174(view, tap))
        }
        val erased = ready()
        assertTrue(erased.allows(view, tap))
        jpeg.fill(0)
        assertFalse(erased.commitPixels174(view, tap))
    }

    @Test fun noTransferAcrossPauseAnotherTurnRestrictedDataOrProfile() {
        val paused = ready()
        assertTrue(paused.allows(view, tap))
        assertTrue(paused.pause())
        assertTrue(paused.resume())
        attach(paused, pic = frame.copy(capturedAt = 11))
        assertFalse(paused.offerPixels174(view) { true })
        val next = ready()
        next.sent(view, Move60("wait"))
        attach(next, pic = frame.copy(capturedAt = 12))
        assertFalse(next.offerPixels174(view) { true })
        for (run in listOf(fresh(1), Runtime60 { 0L })) {
            attach(run)
            assertFalse(run.offerPixels174(view) { true })
        }
        for (g in listOf(grant.copy(mode = Access61.READ), grant.copy(network = true))) {
            val run = fresh()
            attach(run, g)
            assertFalse(run.offerPixels174(view) { true })
        }
        val masked = fresh()
        attach(masked, pic = frame.copy(blocked63 = listOf(Box60(5,5,20,20))))
        assertFalse(masked.offerPixels174(view) { true })
    }
}
