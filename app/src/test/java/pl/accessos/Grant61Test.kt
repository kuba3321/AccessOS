package pl.accessos
import org.junit.Test
import org.junit.Assert.*

class Grant61Test {
    @Test fun ownerRegistryKeepsValidGrantsBeyondTheRequestByteBudget() {
        val active=(1..8).map { Grant61("tools.p$it","a",1,"Tool $it",Access61.READ) }
        val next=Grant61("tools.ninth","b",1,"Atlas",Access61.NAV)
        assertTrue(Registry61.ownerRoom158(active,next))
        assertFalse(Registry61.room101(active,next))
        assertFalse(Registry61.ownerRoom158(active+active.first(),next))
        assertFalse(Registry61.ownerRoom158(active,next.copy(pkg=Apps60.packages.getValue("music"))))
        val extended=(1..25).map { Grant61("tools.u$it","a",1,"山".repeat(36),Access61.READ) }
        // 125 bytes per tool, including app_, alias prefix and separators.
        assertTrue(Registry61.ownerRoom158(extended.take(23),extended[23]))
        assertTrue(Registry61.ownerRoom158(extended.take(24),extended.last()))
        assertTrue(Registry61.ownerRoom158(extended.take(24),extended[1].copy(mode=Access61.NAV)))
        assertTrue(Registry61.ownerRoom158(extended.take(24),next))
        val exact=next.copy(label="山".repeat(18)+"x")
        assertTrue(Registry61.ownerRoom158(extended.take(24),exact))
        val over=exact.copy(label=exact.label+"y")
        assertTrue(Registry61.ownerRoom158(extended.take(24),over))
        assertTrue(OwnerProtocol106.apps((extended.take(24)+exact).map { "app_"+it.alias }))
        assertFalse(OwnerProtocol106.apps((extended.take(24)+over).map { "app_"+it.alias }))
    }

    @Test fun furtherOwnerGroupsKeepTheWholeRegistryButDoNotEnlargeSingleOffers() {
        val entries=(1..136).map { Grant61("tools.p$it","a",1,"A$it",Access61.READ) }
        val active=entries.take(128)
        assertTrue(OwnerProtocol106.apps(active.map { "app_"+it.alias }))
        assertFalse(OwnerProtocol106.apps(entries.take(129).map { "app_"+it.alias }))
        for (index in 128 until entries.size)
            assertTrue(Registry61.ownerRoom158(entries.take(index),entries[index]))
        val last=entries.last()
        assertTrue(Registry61.ownerRoom158(entries,last.copy(mode=Access61.NAV)))
        assertFalse(Registry61.ownerRoom158(entries,last.copy(label="")))
        assertFalse(Registry61.ownerRoom158(entries+active.first(),last))
        assertFalse(Registry61.room101(active,last))
    }

    @Test fun ninthActiveOwnerPermissionIsBoundToTheSameVisitAndRevocation() {
        val entries=(1..9).map { Grant61("tools.p$it","a",1,"Tool $it",Access61.READ) }
        val live=entries.associate { it.alias to Owner106.Permit(it,Core80.fresh(),emptySet()) }
        val user=Any()
        val service=Any()
        val visit=Owner106.Visit(user,live,service)
        val task=visit.create("Odczytaj publiczne dane.")
        val last=entries.last()
        assertEquals(live.keys,task.applications95.keys)
        assertTrue(visit.valid(user,task,live,service,mapOf(last.alias to last)))
        assertFalse(visit.valid(user,task,live-last.alias,service))
        val renewed=live+(last.alias to Owner106.Permit(last,Core80.fresh(),emptySet()))
        assertFalse(visit.valid(user,task,renewed,service))
    }

    @Test fun activeWindowNeverSilentlyDisplacesOrGrantsAnotherApp() {
        val active=(1..8).map { Grant61("tools.p$it","a",1,"Tool $it",Access61.READ) }
        val added=Grant61("tools.ninth","b",1,"Załączniki",Access61.NAV)
        assertFalse(Registry61.room101(active,added))
        assertTrue(Registry61.room101(active,active.first().copy(mode=Access61.NAV)))
        assertTrue(Registry61.room101(active.drop(1),added))
        assertFalse(Registry61.room101(active,added.copy(label=active[2].label)))
    }

    @Test fun labelIsNotIdentity() {
        val x=Grant61("org.tools.reader","s1",1,"Słownik PL",Access61.VISUAL)
        assertTrue(x.alias.matches(Regex("x[0-9a-f]{8}_Słownik_PL")))
        assertNotEquals(x.alias,x.copy(pkg="org.tools.other").alias)
        assertFalse(x.permits(x.copy(signer="s2")))
        assertFalse(x.permits(x.copy(version=2)))
        assertFalse(x.permits(x.copy(mode=Access61.READ)))
        assertTrue(x.permits(x.copy()))
    }
    @Test fun modelCannotLaunchAppsOrGoHomeThroughScreenActions() {
        for (access in Access61.entries) {
            assertFalse(access.allows("open"))
            assertFalse(access.allows("home"))
        }
    }

    @Test fun noBlindNavigationFromEmptyView(){
        val view=View60("pkg",2,3,640,1024,emptyList())
        assertEquals(listOf("vision"),Wire60.operations(view,Access61.VISUAL,false))
        assertTrue(Wire60.operations(view,Access61.READ,false).none{it=="vision"})
        assertFalse("home" in Wire60.operations(view,Access61.VISUAL,true))
    }
    @Test fun failClosed(){
        assertTrue(Guard60.privateText("HASŁO"))
        assertTrue(Guard60.blockedLabel("WYŚLIJ"))
        assertFalse(Grant61.eligible("org.app.bank","Zakupy",emptySet()))
        assertFalse(Grant61.eligible("org.game.fun","Gra",setOf("android.permission.READ_CONTACTS")))
        assertFalse(Grant61.eligible("org.tools.x","OTP",emptySet()))
        assertTrue(Grant61.eligible("org.tools.x","Miernik",emptySet()))
        assertFalse(Access61.READ.allows("click"))
        assertTrue(Access61.NAV.allows("up"))
        assertFalse(Access61.NAV.allows("tap"))
    }
}
class Pause61Test {
    @Test fun anUnissuedApprovalCanOnlyBeRequestedAgainAfterANewObservation(){
        val v=View60("pkg",4,1,640,1024,listOf(Item60("n01","Dalej","Button","",Box60(32,32,144,104),listOf("click"))))
        val click=Move60("click","n01")
        val run=Runtime60{10L}
        assertTrue(run.observe(v))
        run.sent(v,click)
        assertTrue(run.pause(unissued=true))
        assertTrue(run.resume())
        assertFalse(run.allows(v,click))
        assertTrue(run.observe(v))
        assertTrue(run.allows(v,click))
        run.sent(v,click)
        assertTrue(run.pause())
        assertTrue(run.resume())
        assertTrue(run.observe(v))
        assertFalse(run.allows(v,click))
    }
}

class Navigation61Test {
    @Test fun summarizeNumericControlsAndReadDurationOnceWithoutGuessing() {
        val tab = Item60("n01","Czas","Tab","selected",Box60(0,0,180,60),emptyList(),true)
        val time=tab.copy(id="n02",role="TextView",text="01h 22m 14s · 1 hour, 22 minutes, 14 seconds",state="",verifiedTab=false)
        val pad=(0..9).map { time.copy(id="n1$it",text=it.toString(),ops=listOf("click")) }
        val screen=View60("pkg",2,4,300,600,listOf(tab,time)+pad)
        val summary=Navigation61.describe(screen)
        assertTrue(summary.contains("1 godzina, 22 minuty, 14 sekund"))
        assertTrue(summary.contains("przyciski od 0 do 9"))
        val chosen=pad.map { if(it.text=="9")it.copy(state="selected") else it }
        assertTrue(Navigation61.describe(screen.copy(items=listOf(tab,time)+chosen)).contains("9 Zaznaczone"))
        assertFalse(summary.contains("hour"))
        assertFalse(summary.contains("0, 1, 2"))
        val mismatch=time.copy(text=time.text.replace("14 seconds","15 seconds"))
        assertEquals(mismatch.text,Guard60.spoken(mismatch))
        assertEquals("0 godzin, 0 minut, 0 sekund",Guard60.spoken(time.copy(text="00h 00m 00s")))
        assertEquals("05:10",Guard60.spoken(time.copy(text="05:10")))
        assertFalse(Navigation61.describe(screen.copy(items=screen.items.dropLast(1))).contains("przyciski od 0 do 9"))
    }
    @Test fun tabsNeedMultipleIndependentSignals(){
        fun tab(id:String,name:String,x:Int,selected:Boolean=false)=Item60(id,name,"LinearLayout",
            if(selected)"selected" else "",Box60(x,10,x+100,90),if(selected)emptyList() else listOf("click"))
        fun caption(a:Item60)=a.copy(id=a.id+"b",role="TextView",ops=emptyList(),state="parent="+a.id)
        val a=tab("n01","Zasoby",1,true)
        val b=tab("n03","Zbiory",102)
        fun detect(second:Item60,signature:Boolean=true,role:String="tabs")=
            Navigation61.semanticTabs(listOf(a,caption(a),second,caption(second)),signature,role)
        assertEquals(setOf("n03"),detect(b))
        assertTrue(detect(b,false).isEmpty())
        assertTrue(detect(b,true,"buttons").isEmpty())
        assertTrue(detect(b.copy(text="WYŚLIJ")).isEmpty())
        assertTrue(detect(b.copy(state="selected")).isEmpty())
        assertTrue(detect(b.copy(box=a.box)).isEmpty())
        assertTrue(detect(b.copy(ops=listOf("toggle"))).isEmpty())
    }
}

class Recovery61Test {
    @Test fun revisitingAViewKeepsReadingsButRemovesTriedEdges(){
        val first=Item60("n01","Widok A","Tab","selected",Box60(0,0,90,90),emptyList(),verifiedTab=true)
        val second=Item60("n02","Widok B","Tab","",Box60(90,0,180,90),listOf("click"),verifiedTab=true)
        val third=second.copy(id="n03",text="Widok C",box=Box60(180,0,270,90))
        val data=Item60("n04","12 kg","TextView","",Box60(0,100,180,190),emptyList())
        val a=View60("pkg",5,0,400,700,listOf(first,second,third,data))
        val b=a.copy(items=listOf(first.copy(state="",ops=listOf("click")),second.copy(state="selected",ops=emptyList()),third,data))
        val r=Runtime60{0L}
        assertTrue(r.observe(a))
        r.sent(a,Move60("click","n02"))
        assertTrue(r.observe(b))
        assertTrue(r.history().last().contains("Widok B"))
        assertTrue(Navigation61.describe(b).contains("12 kg"))
        // Before reversing a tab selection, consider the new content or alternate edges.
        assertTrue(r.history().last().contains("n02"))
        assertTrue(r.available(b).items.first().ops.isEmpty())
        assertFalse(r.allows(b,Move60("click","n01")))
        assertTrue(r.allows(b,Move60("done","n02")))
        assertTrue(r.allows(b,Move60("click","n03")))
        r.sent(b,Move60("wait"))
        assertTrue(r.observe(b))
        assertTrue(r.allows(b,Move60("click","n01")))
        r.sent(b,Move60("click","n01"))
        assertTrue(r.observe(a))
        val offer=r.available(a)
        assertTrue(offer.items[1].ops.isEmpty())
        assertEquals(listOf("click"),offer.items[2].ops)
        assertEquals(second.text,offer.items[1].text)
        assertTrue(r.allows(a,Move60("click","n03")))
    }
}
