package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeWindow162Test {
    private val grant=Grant61("org.example.cards","signed",2,"Atlas",Access61.NAV,autoTabs=true)
    private val window=Box60(30,75,510,975)
    private val shifted=Box60(40,75,520,975)
    private val local=Box60(0,100,480,800)
    private val screen=Box60(30,175,510,875)
    private val toggle=Item60("n01","Tryb","Switch","checked=false",local,listOf("toggle"))
    private val before=View60(grant.pkg,7,1,480,900,listOf(toggle),window162=window)

    @Test fun scrollEventsAreInScreenCoordinatesAndCannotFollowTheWindow() {
        val sample=Scroll106.Sample(grant.pkg,7,2,130,screen,150,500,150)
        val after=before.copy(revision=3)
        val motion=Scroll106(before,local,100)
        motion.observe(sample)
        assertTrue(motion.confirmed(after))
        assertFalse(motion.confirmed(after.copy(window162=shifted)))
        assertFalse(motion.confirmed(after.copy(window162=null)))
        val wrong=Scroll106(before,local,100)
        wrong.observe(sample.copy(box=local))
        assertFalse(wrong.confirmed(after))
    }

    @Test fun pagerRequiresAnExactScreenSampleAndUnmovedWindow() {
        fun page(a:String,b:String,ops:List<String>)=before.copy(items=listOf(
            Item60("n02","","ViewPager","",local,ops,pager105=true,browse106=BrowseNode106(BrowseNode106.Kind.PAGER,5)),
            Item60("n03",a,"TextView","parent=n02",Box60(0,110,330,160),emptyList(),pager105=true),
            Item60("n04",b,"TextView","parent=n02",Box60(0,170,330,210),emptyList(),pager105=true)))
        val first=page("Brzoza","Biała kora",listOf("right"))
        val next=page("Lipa","Pachnące kwiaty",listOf("left","right")).copy(revision=3)
        fun confirmed(box:Box60,after:View60):Boolean {
            val run=Browse106(grant,true)
            assertTrue(run.observe(first))
            assertTrue(run.accepted(first,Move60("right","n02"),100))
            run.pagerEvent(Browse106.PagerSample(grant.pkg,7,2,130,box,1,3))
            return run.observe(after)
        }
        assertTrue(confirmed(screen,next))
        assertFalse(confirmed(local,next))
        assertFalse(confirmed(screen,next.copy(window162=shifted)))
    }

    @Test fun sameLocalBoxesAfterMovingNeitherConfirmAnEffectNorStartAnotherAction() {
        val move=Move60("toggle",toggle.id)
        val after=before.copy(revision=2,items=listOf(toggle.copy(state="checked=true")))
        val moved=after.copy(window162=shifted)
        assertTrue(Guard60.applied(before,after,move))
        assertFalse(Guard60.applied(before,moved,move))
        val run=Runtime60 { 0L }
        assertTrue(run.observe(before,grant))
        assertTrue(run.allows(before,move))
        run.sent(before,move)
        run.accepted(before,move)
        assertFalse(run.observe(moved,grant))
        assertTrue(run.history().isEmpty())
        assertFalse(run.allows(moved,move))
    }

    @Test fun independentReadMayStartAtANewPositionWithoutLearningAReturn() {
        val run=Runtime60 { 0L }
        val read=Move60("done",toggle.id)
        assertTrue(run.observe(before,grant))
        assertTrue(run.advance(before,read))
        val moved=before.copy(revision=2,window162=shifted)
        assertTrue(run.observe(moved,grant))
        assertTrue(run.history().isEmpty())
        assertTrue(run.allows(moved,read))
    }

    @Test fun staleReservationCannotBeReboundToANewOrigin() {
        val click=Move60("click",toggle.id)
        val menu=before.copy(items=listOf(toggle.copy(role="View",state="",ops=listOf("click"))))
        val moved=menu.copy(window162=shifted)
        val different=moved.copy(revision=2,items=listOf(moved.items.single().copy(text="Katalog")))
        val run=Runtime60(control101=ControlProfile101.STANDARD) { 0L }
        assertTrue(run.observe(menu,grant))
        run.sent(menu,click)
        assertFalse(run.stale104(moved,different,click,1,Dispatch60.STALE))
    }
}
