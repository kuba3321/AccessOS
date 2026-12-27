package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Vision60Test {
    @Test fun callbackDuringRevocationIsTerminalEvenIfTheSameWindowReturns() {
        var current = true
        val received = mutableListOf<Photo60?>()
        val shot = Shot60({ current }) { received.add(it) }
        assertTrue(shot.allowed())
        current = false
        assertFalse(shot.onResponse())
        current = true
        assertFalse(shot.claimTimeoutRetry())
        shot.finish(photo)
        assertEquals(listOf<Photo60?>(null), received)
        assertArrayEquals(ByteArray(2), photo.jpeg)
    }

    @Test fun timeoutDuringEncodingNeverRequestsAnotherScreenshot() {
        val received = mutableListOf<Photo60?>()
        val shot = Shot60({ true }) { received.add(it) }
        assertTrue(shot.onResponse())
        assertFalse(shot.claimTimeoutRetry())
        shot.finish(null)
        shot.finish(photo)
        assertEquals(listOf<Photo60?>(null), received)
        assertArrayEquals(ByteArray(2), photo.jpeg)
    }

    @Test fun atMostOneLocalRetryOfAnUnansweredCapture(){
        var available=true
        var sent=0
        val shot=Shot60({available}){sent++}
        assertTrue(shot.claimTimeoutRetry())
        assertFalse(shot.claimTimeoutRetry())
        shot.finish(null)
        assertFalse(shot.claimTimeoutRetry())
        val cancelled=Shot60({available}){sent++}
        available=false
        assertFalse(cancelled.claimTimeoutRetry())
        assertEquals(1,sent)
    }
    @Test fun regionCanSurviveMotionOutsideButCannotVerifyItself(){
        val header=Item60("n01","Tekst","TextView","",Box60(0,0,120,75),emptyList())
        val fab=header.copy(id="n02",text="Przycisk",box=Box60(80,240,150,270))
        val before=View60("pkg",2,3,200,300,listOf(header,fab))
        val shifted=before.copy(items=listOf(header,fab.copy(box=Box60(80,220,150,250))))
        assertTrue(Ground60.sameRegion(before,shifted,header.box))
        assertFalse(Ground60.sameRegion(before,shifted,Box60(80,210,150,241)))
        assertFalse(Ground60.sameRegion(before,shifted.copy(window=4),header.box))
        assertFalse(Ground60.sameRegion(before,shifted.copy(items=listOf(header.copy(text="Inny"),fab)),header.box))
    }
    private val button = Item60("n1", "Szczegóły lotu", "Button", "", Box60(30, 40, 200, 80), listOf("click"))
    private val box = Box60(42, 44, 170, 72)
    private val view = View60("test", 4, 17, 256, 512, listOf(button))
    private fun plus(item: Item60) = view.copy(items = listOf(button, item))
    private val photo = byteArrayOf(1, 2).let { Photo60(view, it, Ground60.stamp(it)) }

    @Test fun resolvesOneClickableNodeBehindTextEvenWithIdenticalLabelElsewhere() {
        val label = button.copy(id = "n2", box = box, ops = emptyList())
        val other = button.copy(id = "n3", box = Box60(30, 80, 200, 120))
        val screen = view.copy(items = listOf(other, label, button))
        assertSame(button, Ground60.match(screen, box))
        assertSame(other, Ground60.match(screen, other.box))
    }

    @Test fun overlappingControlsOrDuplicateIdsBlockTheTap() {
        assertNull(Ground60.match(plus(button.copy(id = "n2", box = box)), box))
        assertNull(Ground60.match(plus(button.copy(box = Box60(30, 80, 200, 120))), box))
        assertNull(Ground60.match(plus(button.copy(id = "n2", box = Box60(168, 50, 180, 90))), box))
    }

    @Test fun rejectsEmptyOffscreenOversizedAndSliverIntersections() {
        for (invalid in listOf(box.copy(left = -1), box.copy(left = Int.MIN_VALUE),
            box.copy(top = 72), box.copy(right = 41), box.copy(bottom = 513),
            Box60(0, 0, 256, 512), Box60(195, 50, 212, 65))) {
            assertNull(Ground60.match(view, invalid))
        }
        assertNull(Ground60.match(view.copy(items = listOf(button.copy(box = box.copy(left = -1)))), box))
        assertNull(Ground60.match(view.copy(items = listOf(button.copy(ops = listOf("scroll")))), box))
    }

    @Test fun ocrDoesNotReplaceTreeOrCreateTargetsFromUntrustedActions() {
        val duplicate = button.copy(text = "  SZCZEGÓŁY  LOTU ", box = box)
        val newLine = duplicate.copy(box = Box60(20, 200, 220, 270))
        val merged = Ground60.ocr(view, listOf(duplicate, newLine, newLine, button.copy(text = "  "),
            newLine.copy(box = newLine.box.copy(bottom = 550))))
        assertEquals(2, merged.size)
        assertSame(button, merged.first())
        assertEquals(Item60("o1", "SZCZEGÓŁY LOTU", "ocr", "", newLine.box, emptyList()), merged.last())
        assertNull(Ground60.match(view.copy(items = merged), newLine.box))
    }

    @Test fun aMatchingStampNeverOverridesAChangedWindowOrNode() {
        assertTrue(Ground60.sameTarget(photo, photo, box))
        for (changed in listOf(view.copy(window = 9), view.copy(pkg = "other"), view.copy(width = 384),
            view.copy(dialog = true), view.copy(items = listOf(button.copy(text = "Inna pozycja"))),
            view.copy(items = listOf(button.copy(box = box))))) {
            assertFalse(Ground60.sameTarget(photo, photo.copy(view = changed), box))
        }
        assertFalse(Ground60.sameTarget(photo, photo.copy(stamp = "other"), box))
        assertFalse(Ground60.sameTarget(photo, photo, box.copy(top = -5)))
    }

    @Test fun pixelComparisonMapsFullScreenToJpegAndIncludesEdges() {
        val target = Box60(30, 41, 201, 80)
        assertEquals(Box60(15, 20, 101, 40), Ground60.crop(view, target, 128, 256))
        assertNull(Ground60.crop(view, target, 256, 128))
        assertNull(Ground60.crop(view, target.copy(left = -1), 128, 256))
        assertNull(Ground60.crop(view, target, 0, 0))
    }

    @Test fun revokedPermissionAndLateResultsNeverExposePixels() {
        var current = true
        val received = mutableListOf<Photo60?>()
        val shot = Shot60({ current }) { received.add(it) }
        assertTrue(shot.allowed())
        current = false
        shot.finish(photo)
        assertFalse(shot.allowed())
        assertArrayEquals(byteArrayOf(0, 0), photo.jpeg)
        current = true
        val late = photo.copy(jpeg = byteArrayOf(42))
        shot.finish(late)
        assertArrayEquals(byteArrayOf(0), late.jpeg)
        assertEquals(listOf<Photo60?>(null), received)
    }

    @Test fun rejectsBrokenOrDeniedCaptureAndEndsOnlyOnce() {
        val received = mutableListOf<Photo60?>()
        val shot = Shot60({ error("window closed") }) { received.add(it) }
        assertFalse(shot.allowed())
        shot.finish(null)
        shot.finish(photo)
        assertEquals(listOf<Photo60?>(null), received)
    }

    @Test fun sendsOnlyACurrentFrameAndLeavesItsBytesForTheCaller() {
        val received = mutableListOf<Photo60?>()
        val shot = Shot60({ true }) { received.add(it) }
        shot.finish(photo)
        shot.finish(null)
        assertFalse(shot.allowed())
        assertSame(photo, received.single())
        assertArrayEquals(byteArrayOf(1, 2), photo.jpeg)
    }

    @Test fun ambiguousOrNonClickControlsNeverBecomeUnmappedTargets() {
        assertTrue(Ground60.unmapped(view.copy(items = emptyList()), box))
        assertFalse(Ground60.unmapped(view.copy(items = emptyList()), box.copy(left = -1)))
        assertFalse(Ground60.unmapped(view, box))
        for (action in listOf("toggle", "progress", "set_text", "click", "long")) {
            val control = button.copy(id = "n2", ops = listOf(action))
            assertNull(Ground60.match(plus(control), box))
            assertFalse(Ground60.unmapped(plus(control), box))
        }
        assertFalse(Ground60.unmapped(view.copy(items = listOf(button.copy(state = "disabled", ops = emptyList()))), box))
    }

    @Test fun oneChangedPixelOnTheLastRowBlocksTheAction() {
        val area = Box60(3, 5, 6, 8)
        val rows = listOf(intArrayOf(1,2,3), intArrayOf(4,5,6), intArrayOf(7,8,9))
        val fresh = rows.map { it.copyOf() }
        fun same() = Ground60.equalRows(area) { y, a, b ->
            rows[y - area.top].copyInto(a)
            fresh[y - area.top].copyInto(b)
        }
        assertTrue(same())
        fresh.last()[2] = 0
        assertFalse(same())
    }

    @Test fun stampRequiresSameBytesAndRevisionAndRejectsClearedBuffers() {
        val first = photo.copy(stamp = Ground60.stamp(photo.jpeg))
        val changed = first.copy(jpeg = byteArrayOf(1, 3))
        assertNotEquals(first.stamp, Ground60.stamp(changed.jpeg))
        assertFalse(Ground60.samePixels(first, changed, box))
        assertFalse(Ground60.samePixels(first, first.copy(view = view.copy(revision = 18)), box))
        assertTrue(Ground60.samePixels(first, first, box))
        first.jpeg.fill(0)
        assertFalse(Ground60.samePixels(first, first, box))
    }
}
