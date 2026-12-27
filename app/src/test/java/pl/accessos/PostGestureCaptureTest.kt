package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PostGestureCaptureTest {
    private val page = View60("org.example.canvas", 3, 5, 400, 190, emptyList())
    private val grant = Grant61(page.pkg,"signed",7,"Plansza",Access61.VISUAL)
    private val move = Move60("tap",value="Koło",box=Box60(50,40,120,110))
    private val next = page.copy(revision=6)
    private fun photo(view: View60 = page, time: Long = 100L): Photo60 {
        val bytes = byteArrayOf(1,2,3)
        val stamp = Ground60.stamp(bytes)
        return Photo60(view,bytes,stamp,time,stamp)
    }

    @Test fun effectRequiresTheExactApprovedFrameAndTheOriginalLiveSession() {
        val before = photo()
        val approvals = PostGestureCapture()
        var live = true
        approvals.approved(before,Access96.OWNER,grant.copy(mode=Access61.NAV)) { true }
        assertNull(approvals.take(before))
        approvals.approved(before,Access96.DEV,grant) { live }
        approvals.approved(photo(),Access96.DEV,grant) { true } // Pre-dispatch refresh.
        assertNull(approvals.take(before.copy()))
        val session = requireNotNull(approvals.take(before))
        assertEquals(grant,session.grant)
        assertTrue(session.current())
        live = false
        assertFalse(session.current())
        assertNull(approvals.take(before))
        approvals.approved(before,Access96.DEV,grant) { true }
        approvals.clear()
        assertNull(approvals.take(before))
    }

    @Test fun acceptsOnlyTheSamePublicWindowAndAnActualVisualGesture() {
        val before = photo()
        fun allowed(view: View60 = next, action: Move60 = move, g: Grant61 = grant, now: Long = 102L) =
            PostGestureCapture.eligible(g,before,action,view,now)
        assertTrue(allowed())
        assertTrue(allowed(page)) // A canvas may change without a tree revision.
        for (v in listOf(next.copy(pkg="another"), next.copy(window=4), next.copy(width=399),
            next.copy(height=191), next.copy(dialog=true), next.copy(revision=4),
            next.copy(items=listOf(Item60("n01","","EditText","",Box60(4,5,20,30),emptyList()))))) {
            assertFalse(allowed(v))
        }
        for (g in listOf(grant.copy(mode=Access61.NAV),grant.copy(network=true),grant.copy(autoTabs=true),
            grant.copy(signer=""),grant.copy(pkg="another"))) assertFalse(allowed(g=g))
        for (op in listOf("click","vision","read_image","drag_slider","done"))
            assertFalse(allowed(action=move.copy(op=op)))
        assertFalse(allowed(now=99L))
        assertFalse(allowed(now=60_101L))
        before.jpeg.fill(0)
        assertFalse(allowed())
    }

    @Test fun uncertainOrUnchangedEffectIsNeverSuccessAndErasesOnlyTheNewFrame() {
        val before = photo()
        for (after in listOf(photo(next,101),photo(next,99),photo(next.copy(window=4),101))) {
            assertFalse(PostGestureCapture.compare(before,move,after))
            assertArrayEquals(ByteArray(3),after.jpeg)
            assertTrue(before.intact())
        }
    }
}
