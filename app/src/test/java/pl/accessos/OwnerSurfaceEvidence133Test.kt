package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerSurfaceEvidence133Test {
    private val grant = Grant61("org.example.canvas","signed",7,"Plansza",Access61.NAV)
    private val title = Item60("n01",grant.label,"TextView","",Box60(30,5,220,35),emptyList())
    private val page = View60(grant.pkg,3,5,400,200,listOf(title))
    private val renamed = page.copy(items=listOf(title.copy(text="Inna plansza")))
    private val tap = Move60("tap",value="Koło",box=Box60(80,50,164,94))
    private val high = tap.copy(box=Box60(80,49,164,94))
    private fun runtime() = Runtime60(12,control101=ControlProfile101.STANDARD) { 0L }
    private fun photo(view:View60=page, at:Long=100):Photo60 {
        val jpeg = byteArrayOf(1,2,3)
        val hash = Ground60.stamp(jpeg)
        return Photo60(view,jpeg,hash,at,hash)
    }

    @Test fun onlyAnExplicitOfferOnTheSameTitledPageCanProposeAGestureBelowTheStrip() {
        for (next in listOf(page,renamed,page.copy(items=emptyList()),page.copy(revision=6))) {
            val run=runtime()
            assertTrue(run.observe(page,grant))
            assertTrue(run.offerGesture127(page){true})
            run.sent(page,Move60("vision"))
            assertTrue(run.observe(next,grant))
            assertFalse(run.allows(next,high))
            assertFalse(run.allows(next,high.copy(op="swipe_left")))
            assertEquals(next==page,run.allows(next,tap))
            assertEquals(next==page,"tap" in run.availableOps(next,setOf("tap")))
        }
        val plain=runtime()
        assertTrue(plain.observe(page,grant))
        plain.sent(page,Move60("vision"))
        assertTrue(plain.observe(page,grant))
        assertFalse(plain.allows(page,tap))
    }

    @Test fun refreshRequiresTheExactOriginalTitleAndBothProposedAndMeasuredRegions() {
        val registry=PostGestureCapture { g,v -> g==grant && v==page }
        val before=photo()
        val approval=requireNotNull(registry.approval(page,Access96.OWNER,grant){true})
        val wrong=photo(renamed)
        registry.approved(wrong,approval)
        assertNull(registry.take(wrong))
        registry.approved(before,approval)
        val session=requireNotNull(registry.begin(before,Access96.OWNER,grant,tap,110))
        assertFalse(session.eligible(before,tap,renamed,111))
        assertFalse(session.eligible(before,tap,page.copy(items=emptyList()),111))
        val target=requireNotNull(PostGestureCapture.target(before,tap))
        assertTrue(target.sample(page,emptyList(),120){ _,_,row -> row.fill(1) })
        assertFalse(registry.bind(before,grant,photo(renamed,120),target))
        val changedSample=requireNotNull(PostGestureCapture.target(before,tap))
        assertTrue(changedSample.sample(renamed,emptyList(),120){ _,_,row -> row.fill(1) })
        assertFalse(registry.bind(before,grant,photo(at=120),changedSample))
        val wrongBox=PostGestureCapture.Target(before,tap,requireNotNull(high.box))
        assertTrue(wrongBox.sample(page,emptyList(),120){ _,_,row -> row.fill(1) })
        assertFalse(session.bind(wrongBox))
        assertTrue(registry.bind(before,grant,photo(at=120),target))
        assertFalse(session.eligible(before,tap,renamed,125))
        assertSame(session,registry.take(before))
        assertTrue(session.eligible(before,tap,renamed.copy(revision=6),130))
        assertNull(session.baseline(high))
    }

    @Test fun titleNeverAuthorisesAnOwnerTapInsideTheTopQuarterOrChangesDev() {
        val before=photo()
        val registry=PostGestureCapture { _,_ -> true }
        registry.approved(before,Access96.OWNER,grant){true}
        assertNull(registry.begin(before,Access96.OWNER,grant,high,110))
        assertNull(registry.begin(before,Access96.OWNER,grant,tap,110))
        val dev=grant.copy(mode=Access61.VISUAL)
        val run=runtime()
        assertTrue(run.observe(page,dev))
        run.sent(page,Move60("vision"))
        assertTrue(run.observe(page,dev))
        assertTrue(run.allows(page,high))
        assertTrue(PostGestureCapture.eligible(dev,before,high,page,110))
    }
}
