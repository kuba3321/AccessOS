package pl.accessos
import android.view.accessibility.AccessibilityEvent.*
import org.junit.Test
import org.junit.Assert.*

class Pilot60Test {
    @Test fun pagerMovesKeepMonitoringTheWindowWithoutHoldingTheWholeTask() {
        val s=Settling60()
        s.turningPage(100)
        s.event(TYPE_VIEW_SCROLLED,0,460)
        assertTrue(s.changingPage104(535))
        assertFalse(s.busy(535))
        assertFalse(s.changingPage104(640))
        s.event(TYPE_VIEW_SCROLLED,0,1200)
        assertFalse(s.changingPage104(1300))
        s.observationReady()
        s.event(TYPE_WINDOW_STATE_CHANGED,0,1301)
        assertFalse(s.changingPage104(1301))
    }
    @Test fun changingLaunchCanWaitForAQuietTreeButNeverExtendsItsOwnCeiling() {
        val s=Settling60()
        s.launching(100)
        s.event(TYPE_WINDOW_STATE_CHANGED,0,600)
        assertTrue(s.changingPage104(960))
        assertFalse(s.busy(960)) // watchdog still probes the authorised surface
        s.event(TYPE_WINDOW_CONTENT_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE,1150)
        assertTrue(s.changingPage104(1350))
        assertFalse(s.changingPage104(1600))
        s.event(TYPE_WINDOW_STATE_CHANGED,0,1700)
        assertFalse(s.changingPage104(1700))
        s.launching(2000)
        s.observationReady()
        s.event(TYPE_VIEW_SCROLLED,0,2070)
        assertFalse(s.changingPage104(2080))
    }
    @Test fun onlyAnEmptyAppLaunchMayDeferTheVeryFirstObservation(){
        val settle=Settling60()
        assertFalse(settle.waitingForApp(0){error("not launching")})
        settle.launching(100)
        assertTrue(settle.waitingForApp(460){true})
        assertTrue(settle.waitingForApp(605){true})
        // A visible app, other overlay, or unknown metadata must face the real guard.
        assertFalse(settle.waitingForApp(750){false})
        assertFalse(settle.waitingForApp(751){error("never hide a later missing window")})
        settle.launching(1000)
        assertFalse(settle.waitingForApp(2200){error("no unbounded grace period")})
        settle.launching(2300)
        settle.opened(2400,true)
        assertFalse(settle.waitingForApp(2800){error("no deferral after a click")})
    }
    @Test fun windowBoundaryInvalidatesReadAndGesture(){
        val node=Item60("n01","Opcje","Button","",Box60(0,0,120,75),listOf("click"))
        val page=View60("pkg",1,1,640,1024,listOf(node))
        val next=page.copy(revision=3)
        assertFalse(Guard60.sameRead(page,next))
        assertTrue(Guard60.sameRead(page,page.copy()))
        assertFalse(Guard60.sameRead(page,next.copy(window=4)))
        assertFalse(Guard60.sameRead(page,next.copy(dialog=true)))
        assertFalse(Guard60.sameRead(page,next.copy(items=listOf(node.copy(text="Inne")))))
        assertFalse(Guard60.sameRead(page,null))
        assertFalse(HandsPolicy60.permits(page,next,Move60("click","n01")))
    }
    @Test fun temporaryPaneBlocksOnlyBoundedObservation(){
        val settle=Settling60()
        settle.opened(10)
        assertTrue(settle.busy(250))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_APPEARED,1100)
        assertTrue(settle.busy(1450))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_DISAPPEARED,6010)
        assertTrue(settle.busy(6040))
        assertFalse(settle.busy(6600))
        settle.event(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_PANE_APPEARED,6800)
        assertFalse(settle.busy(14000))
    }
    @Test fun aDismissableStatusLetsATabSettleWithoutHoldingOtherMoves() {
        val settle = Settling60()
        settle.opened(10)
        assertFalse(settle.awaitingTransientStatus(1_000, visible = true))
        settle.opened(1_000, automaticTab = true)
        assertTrue(settle.awaitingTransientStatus(5_499, visible = true))
        assertFalse(settle.awaitingTransientStatus(5_500, visible = true))
        assertFalse(settle.awaitingTransientStatus(1_400, visible = false))
        settle.observationReady()
        assertFalse(settle.awaitingTransientStatus(1_700, visible = true))
        settle.opened(1_800, automaticTab = true)
        settle.opened(1_800)
        assertFalse(settle.awaitingTransientStatus(2_000, visible = true))
    }

    @Test fun tabOfferWaitsForSubtreeQuietWhileWindowGuardStaysAvailable() {
        val settle = Settling60()
        settle.opened(1_000, automaticTab = true)
        settle.event(TYPE_WINDOW_CONTENT_CHANGED, CONTENT_CHANGE_TYPE_SUBTREE, 1_400)
        assertFalse(settle.busy(1_500))
        assertTrue(settle.awaitingOffer(1_500, visibleStatus = false))
        assertFalse(settle.awaitingOffer(1_620, visibleStatus = false))
        assertTrue(settle.awaitingOffer(1_620, visibleStatus = true))
        settle.event(TYPE_WINDOW_CONTENT_CHANGED, CONTENT_CHANGE_TYPE_SUBTREE, 5_490)
        assertFalse(settle.awaitingOffer(5_500, visibleStatus = true))
        settle.observationReady()
        assertFalse(settle.awaitingOffer(5_499, visibleStatus = true))
    }

    @Test fun onlyACompleteSampleOfTheSameWindowCanReopenAnUnsentOffer() {
        val page = View60("pkg", 2, 4, 200, 300, emptyList())
        val changed = page.copy(revision = 5, items = listOf(
            Item60("n01", "Komunikat", "TextView", "", Box60(1, 2, 20, 40), emptyList())))
        assertTrue(Guard60.sameObservationWindow(page, changed))
        assertFalse(Guard60.sameObservationWindow(page, null))
        assertFalse(Guard60.sameObservationWindow(page, changed.copy(pkg = "other")))
        assertFalse(Guard60.sameObservationWindow(page, changed.copy(window = 9)))
        assertFalse(Guard60.sameObservationWindow(page, changed.copy(dialog = true)))
        assertFalse(Guard60.sameObservationWindow(page, changed.copy(width = 201)))
        assertFalse(Guard60.sameObservationWindow(page, changed.copy(revision = 3)))
    }

    @Test fun subtreeSignalInvalidatesSnapshot(){
        assertTrue(Guard60.boundary(TYPE_WINDOW_CONTENT_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE))
        assertTrue(Guard60.boundary(TYPE_WINDOW_STATE_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE))
        assertTrue(Guard60.boundary(TYPE_VIEW_SCROLLED,0))
        assertTrue(Guard60.boundary(TYPE_WINDOW_CONTENT_CHANGED,CONTENT_CHANGE_TYPE_SUBTREE or CONTENT_CHANGE_TYPE_CONTENT_DESCRIPTION))
        val item=Item60("n01","Opcje","Button","",Box60(0,0,120,75),listOf("click"))
        val v=View60("pkg",1,1,640,1024,listOf(item))
        val changed=v.copy(items=listOf(item.copy(text="Inne")))
        assertFalse(HandsPolicy60.permits(v,changed,Move60("click","n01")))
    }
    @Test fun actuatorSeparatesReadFromDispatchAndNeverRetries() {
        val page=View60("pkg",2,3,200,300,emptyList())
        val source=Observation60 { page }
        var dispatched=0
        val remote=object:Actuator60 {
            override val capabilities=setOf("back")
            override fun dispatch(before:View60,move:Move60,onChanged:((View60)->Unit)?):Dispatch60 {
                dispatched++
                throw IllegalStateException()
            }
        }
        val fresh=source.observe("pkg")!!
        assertEquals(Dispatch60.UNSUPPORTED,remote.perform(fresh,Move60("home")))
        assertEquals(0,dispatched)
        assertEquals(Dispatch60.UNKNOWN,remote.perform(fresh,Move60("back")))
        assertEquals(1,dispatched)
    }
    @Test fun reflowCannotMoveAnyControlDuringConfirmation(){
        val tab=Item60("n01","Karta","Button","",Box60(0,0,120,75),listOf("click"))
        val other=tab.copy(id="n02",text="Przycisk",box=Box60(80,240,150,270))
        val before=View60("pkg",2,3,200,300,listOf(tab,other))
        val after=before.copy(items=listOf(tab,other.copy(box=Box60(80,220,150,250))))
        val m=Move60("click","n01")
        assertFalse(HandsPolicy60.permits(before,after,m))
        assertFalse(HandsPolicy60.permits(before,after.copy(revision=4),m))
        assertFalse(HandsPolicy60.permits(before,after,m.copy(id="n02")))
        assertFalse(HandsPolicy60.permits(before,after.copy(items=listOf(tab,other.copy(box=tab.box))),m))
        assertFalse(HandsPolicy60.permits(before,after.copy(items=listOf(tab,other.copy(text="Inny"))),m))
    }
    @Test fun noSilentGrant() {
        val s=MilaSession(online=true)
        val t=s.begin("Test")
        assertTrue(runCatching { s.event(t,MilaFrame("navigate","credentials"),emptyList()) }.isFailure)
        s.event(t,MilaFrame("navigate","clock"),emptyList())
        assertTrue(Guard60.privateText("hasło do konta"))
        assertTrue(Guard60.privateText("Verification code 486731"))
        assertFalse(Guard60.privateText("Zegar światowy"))
    }
    @Test fun ambiguousLabelsAndVisualClaims(){
        val rect=Box60(0,0,120,75)
        val a=Item60("n01","Opcje","Button","",rect,listOf("click"))
        val v=View60("pkg",1,1,640,1024,listOf(a))
        assertTrue(Guard60.distinct(v,a))
        assertFalse(Guard60.distinct(v.copy(items=listOf(a,a.copy(id="n02"))),a))
        assertTrue(Guard60.visualText(v,"Opcje",rect).second)
        assertFalse(Guard60.visualText(v,"Opcje",Box60(0,100,100,200)).second)
        assertFalse(Guard60.visualText(v,"Inna treść",rect).second)
    }
    @Test fun mutationsRequireObservedOutcome(){
        val node=Item60("n01","Głośność","Switch","checked=false",Box60(0,0,120,75),listOf("toggle"))
        val before=View60("pkg",1,1,640,1024,listOf(node))
        val after=before.copy(revision=2,items=listOf(node.copy(state="checked=true")))
        assertTrue(Guard60.applied(before,after,Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,before,Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,after.copy(window=7),Move60("toggle","n01")))
        assertFalse(Guard60.applied(before,after.copy(items=listOf(node.copy(text="Inny",state="checked=true"))),Move60("toggle","n01")))
    }

    @Test fun guard() {
        val b=Box60(1,2,350,400)
        val a=Item60("n01","Element","Button","",b,listOf("click"))
        assertEquals(Decision60.ASK,Guard60.classify(a,"click"))
        assertEquals(Decision60.DENY,Guard60.classify(a.copy(text="Usuń"),"click"))
        assertEquals(Decision60.AUTO,Guard60.classify(a.copy(role="Tab",text="Widok",verifiedTab=true),"click"))
        for (role in listOf("Tab","TabView")) {
            assertEquals(Decision60.ASK,Guard60.classify(a.copy(role=role,text="Widok"),"click"))
            assertEquals(Decision60.DENY,Guard60.classify(a.copy(role=role,text="Wyczyść"),"click"))
        }
        assertEquals(Decision60.DENY,Guard60.classify(a,"toggle"))
    }
}
