package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PostGestureOwner127Test {
    private val canvas = View60("org.example.canvas",3,5,400,192,emptyList())
    private val grant = Grant61(canvas.pkg,"signed",7,"Plansza",Access61.NAV)
    private val tap = Move60("tap",value="Koło",box=Box60(50,40,120,110))
    private val label = Item60("n01","Mapa","TextView","",Box60(40,40,90,75),emptyList())
    private val changed = canvas.copy(revision=6,items=listOf(label))
    private fun photo(view: View60 = canvas, at: Long = 100): Photo60 {
        val jpeg = byteArrayOf(1,2,3)
        val hash = Ground60.stamp(jpeg)
        return Photo60(view,jpeg,hash,at,hash)
    }

    @Test fun noGestureLeaseFromImageConsentAloneAnotherRoleOrANonemptySource() {
        val before = photo()
        val plain = PostGestureCapture()
        plain.approved(before,Access96.OWNER,grant) { true }
        assertNull(plain.take(before))
        val registry = PostGestureCapture { _,_ -> true }
        for (access in listOf(Access96.READER,Access96.NONE,Access96.DEV)) {
            registry.approved(before,access,grant) { true }
            assertNull(registry.take(before))
        }
        for (bad in listOf(grant.copy(mode=Access61.VISUAL),grant.copy(mode=Access61.READ),
            grant.copy(network=true),grant.copy(autoTabs=true),grant.copy(pkg="org.other"))) {
            registry.approved(before,Access96.OWNER,bad) { true }
            assertNull(registry.take(before))
        }
        for (v in listOf(canvas.copy(localOcrVeto=true),changed,canvas.copy(dialog=true),
            canvas.copy(items=listOf(label.copy(text="",role="ImageView"))))) {
            val source = photo(v)
            registry.approved(source,Access96.OWNER,grant) { true }
            assertNull(registry.take(source))
        }
    }

    @Test fun oneExactRefreshAndLocalVerificationStayBoundToTheOriginalCanvas() {
        val before = photo()
        var consent = true
        val registry = PostGestureCapture { g,original -> consent && g==grant && original==canvas }
        registry.approved(before,Access96.OWNER,grant) { true }
        assertNull(registry.begin(before.copy(),Access96.OWNER,grant,tap,110))
        assertNull(registry.begin(before,Access96.DEV,grant,tap,110))
        assertNull(registry.begin(before,Access96.OWNER,grant.copy(version=8),tap,110))
        val session = requireNotNull(registry.begin(before,Access96.OWNER,grant,tap,110))
        assertNull(registry.begin(before,Access96.OWNER,grant,tap,110))
        val target = requireNotNull(PostGestureCapture.target(before,tap))
        assertTrue(target.sample(canvas,emptyList(),120) { _,_,row -> row.fill(1) })
        assertTrue(registry.bind(before,grant,photo(at=120),target))
        assertSame(session,registry.take(before))
        assertNull(registry.take(before))
        assertSame(target,session.baseline(tap))
        assertNull(session.baseline(tap.copy(op="swipe_left")))
        assertTrue(session.eligible(before,tap,changed,150))
        assertFalse(session.eligible(before.copy(),tap,changed,150))
        for (bad in listOf(changed.copy(window=4),changed.copy(revision=4),changed.copy(width=399),
            changed.copy(dialog=true),changed.copy(items=listOf(label.copy(role="EditText")))))
            assertFalse(session.eligible(before,tap,bad,150))
        assertFalse(session.eligible(before,tap,changed,60_101))
        consent = false
        assertFalse(session.eligible(before,tap,changed,150))
        consent = true
        assertFalse(session.current())
    }

    @Test fun approvalCannotBeTransferredRestoredOrBoundAfterRevocation() {
        var consent = true
        val registry = PostGestureCapture { _,_ -> consent }
        val before = photo()
        val other = photo(canvas.copy(window=4))
        val original = requireNotNull(registry.approval(canvas,Access96.OWNER,grant) { true })
        registry.approved(other,original)
        assertNull(registry.take(other))
        consent = false
        assertFalse(original.current())
        consent = true
        registry.approved(before,original)
        assertNull(registry.take(before))
        registry.approved(before,Access96.OWNER,grant) { true }
        assertNotNull(registry.begin(before,Access96.OWNER,grant,tap,110))
        val target = requireNotNull(PostGestureCapture.target(before,tap))
        assertTrue(target.sample(canvas,emptyList(),120) { _,_,row -> row.fill(1) })
        consent = false
        assertFalse(registry.bind(before,grant,photo(at=120),target))
        consent = true
        assertFalse(registry.bind(before,grant,photo(at=120),target))
        registry.clear()
        assertNull(registry.take(before))
    }

    @Test fun onlyExactCanvasMovesWithContinuousApprovalCanStart() {
        val drag = Move60("drag_slider",value="Skala",box=Box60(40,60,360,135),percent=75,
            track=Track63(60,340,97,120,SliderProfile63(20,20,4,87)))
        fun allowed(move: Move60, started: Boolean = true, live: Boolean = true): Boolean {
            val source = photo()
            var consent = started
            var identity = true
            val registry = PostGestureCapture { _,_ -> consent }
            registry.approved(source,Access96.OWNER,grant) { identity }
            consent = true
            identity = live
            return registry.begin(source,Access96.OWNER,grant,move,110) != null
        }
        for (op in listOf("tap","swipe_right","swipe_left","swipe_up","swipe_down"))
            assertTrue(allowed(tap.copy(op=op)))
        assertTrue(allowed(drag))
        for (move in listOf(tap.copy(op="click"),tap.copy(op="vision"),tap.copy(op="read_image"),
            tap.copy(op="drag_slider"),tap.copy(percent=40),tap.copy(id="n01"),drag.copy(chart="Dane")))
            assertFalse(allowed(move))
        assertFalse(allowed(tap,started=false))
        assertFalse(allowed(tap,live=false))
    }
}
