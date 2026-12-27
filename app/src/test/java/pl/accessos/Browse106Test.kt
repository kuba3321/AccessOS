package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class Browse106Test {
    private val grant = Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,autoTabs=true)
    private fun browse(g: Grant61 = grant) = Browse106(g,approved = true)
    private fun view(rev: Long, items: List<Item60>) = View60(grant.pkg,8,rev,360,760,items)
    private fun title(value: String) = Item60("n01",value,"TextView","heading",Box60(0,0,320,55),emptyList())
    private val menu = view(1,listOf(title("Katalog")) + listOf("Drzewa","Kwiaty","Zwierzęta").mapIndexed { i,name ->
        Item60("n0${i+2}",name,"View","",Box60(0,60+80*i,320,130+80*i),listOf("click"),
            browse106=BrowseNode106(Kind.NAVIGATION,4))
    })
    private val names = listOf("Lipa","Klon","Brzoza","Buk","Dąb","Sosna","Grab","Świerk")
    private fun list(rev: Long = 2, start: Int = 0, rows: List<String> = names, heading: String = "Drzewa",
                     kind: Kind = Kind.CELL): View60 {
        val container = Item60("n05","","ScrollView","",Box60(0,160,360,660),
            if (start==0) listOf("down") else listOf("up","down"))
        val entries = List(4) { i ->
            Item60("n${i+10}",rows[start+i],"View","parent=n05",Box60(0,160+125*i,360,285+125*i),
                listOf("click"),browse106=BrowseNode106(kind,7,start+i,rows.size))
        }
        return view(rev,listOf(title(heading),container) + entries)
    }
    private val details = view(3,listOf(title("Klon"),
        Item60("n02","Wysokość do 30 m","TextView","",Box60(5,90,320,140),emptyList()),
        Item60("n03","Liście dłoniaste","TextView","",Box60(5,150,320,200),emptyList())))
    private val openMenu = Move60("click","n02")
    private val openRow = Move60("click","n11")
    private val back = Move60("back")
    private val down = Move60("down","n05")
    @Test fun standingNavigationStillRequiresTheCurrentUnambiguousIndexedList() {
        val g=grant.copy(autoTabs=false)
        val base=change(list(),"n05"){it.copy(role="RecyclerView")}
        fun routine(v:View60,m:Move60=openRow,hybrid:Boolean=true):Boolean {
            val run=Browse106(g,approved=true,hybrid149=hybrid)
            if(!run.observe(v))return false
            return Controller106.routine172(g,v,m,run)
        }
        assertTrue(routine(base))
        assertFalse(routine(base,hybrid=false))
        assertFalse(routine(base,Move60("toggle",openRow.id)))
        assertFalse(routine(base,Move60("click",openRow.id,"value")))
        assertFalse(routine(base,Move60("click","n10")))
        assertFalse(routine(base.copy(dialog=true)))
        assertFalse(routine(base.copy(localOcrVeto=true)))
        assertFalse(routine(change(base,"n11"){it.copy(text="Usuń")}))
        assertFalse(routine(change(base,"n11"){it.copy(role="Button")}))
        assertFalse(routine(change(base,"n12"){it.copy(browse106=null)}))
        assertFalse(routine(change(list(kind=Kind.ROW),"n05"){it.copy(role="RecyclerView")}))
        val run=Browse106(g,approved=true,hybrid149=true)
        assertTrue(run.observe(base))
        assertEquals(Decision60.ASK,run.decision(base,openRow))
        assertFalse(Controller106.routine172(g,base.copy(revision=3),openRow,run))
        run.stop()
        assertFalse(Controller106.routine172(g,base,openRow,run))
    }

    private fun change(v: View60, id: String, edit: (Item60)->Item60) =
        v.copy(items=v.items.map { if(it.id==id) edit(it) else it })

    private fun level159(index:Int,revision:Long=index+1L):View60 {
        fun name(n:Int)="Sala "+('A'+n/26)+('a'+n%26)
        return menu.copy(revision=revision,items=menu.items.map { item ->
            when(item.id) {
                "n01" -> item.copy(text=name(index))
                "n02" -> item.copy(text=name(index+1))
                else -> item
            }
        })
    }

    private fun hybrid166()=Browse106(grant.copy(autoTabs=false),true,hybrid149=true)

    private val vacant166=Item60("n07","","EditText","editable",Box60(0,670,360,750),
        listOf("click","set_text"),editable=true,vacant166=true)

    private fun rows166(revision:Long,start:Int,field:Item60?)=list(revision,start).let {
        it.copy(items=it.items+listOfNotNull(field))
    }

    private fun advanced166(editor:Item60?,budget:Int=4)=
        Browse106(grant.copy(autoTabs=false),true,actions159={budget}).apply {
            val top=rows166(1,0,editor)
            assertTrue(observe(top))
            assertTrue(accepted(top,down,100))
            assertTrue(observe(rows166(2,1,editor)))
            assertEquals(1,verifiedMoves)
        }

    @Test fun recyclerRenumberingDoesNotChangeTheOnlyUntouchedMaskedField() {
        val run=Browse106(grant.copy(autoTabs=false),true,actions159={4})
        val top=rows166(1,0,vacant166)
        val moved=rows166(2,1,vacant166.copy(id="n08"))
        val restored=top.copy(revision=3)
        assertTrue(run.observe(top))
        assertTrue(run.accepted(top,down,100))
        assertTrue(run.observe(moved))
        assertTrue(run.withdrawUnissued(moved,restored,down))
        assertTrue(run.observe(restored))
        assertEquals(down.id,run.restoredDown166(restored))
    }

    @Test fun exactManualReturnRequiresAnotherObservationAndOneNewDownDecision() {
        val hint=vacant166.copy(text="Szukaj",searchField=true,editorHint="Szukaj",emptyEditor=true)
        for(field in listOf(null,vacant166,hint)) {
            val run=advanced166(field)
            val source=rows166(2,1,field)
            val top=rows166(3,0,field)
            assertTrue(run.withdrawUnissued(source,top,down))
            assertNull(run.restoredDown166(top))
            assertTrue(run.offer(top,top).items.isEmpty())
            assertTrue(run.observe(top))
            assertTrue(run.confirmedReplacement(top))
            assertEquals(down.id,run.restoredDown166(top))
            assertNull(run.spokenProgress())
            assertEquals(1,run.verifiedMoves)
            assertEquals(0,run.verifiedReturns)
            val offer=run.offer(top,top)
            assertTrue(offer.items.none { it.editable || "set_text" in it.ops })
            assertEquals(listOf("down"),offer.items.single { it.id==down.id }.ops)
            assertFalse(run.allows(top,openRow))
            assertFalse(run.allows(top,Move60("set_text","n07","Lipa")))
            assertFalse(run.allows(source,down))
            assertEquals(Decision60.AUTO,run.decision(top,down))
            assertTrue(run.accepted(top,down,200))
            assertNull(run.restoredDown166(top))
            val middle=source.copy(revision=4)
            assertTrue(run.observe(middle))
            assertEquals(2,run.verifiedMoves)
            assertTrue(run.allows(middle,down))
            assertFalse(run.withdrawUnissued(middle,top.copy(revision=5),down))
        }
    }

    @Test fun manualReturnRequiresAPublicUnchangedListAndTheSameVacantField() {
        val source=rows166(2,1,vacant166)
        val top=rows166(3,0,vacant166)
        for(bad in listOf(top.copy(window=9),top.copy(revision=2),
            change(top,"n01"){it.copy(text="Las")},change(top,"n07"){it.copy(vacant166=false)},
            change(top,"n07"){it.copy(state="editable focused")},change(top,"n07"){it.copy(editorText="Dąb")},
            change(top,"n07"){it.copy(box=it.box.copy(top=680))},change(top,"n07"){it.copy(searchField=true)},
            change(top,"n07"){it.copy(role="View",searchField=true)},rows166(3,0,null))) {
            assertFalse(advanced166(vacant166).withdrawUnissued(source,bad,down))
        }
        val occupied=vacant166.copy(vacant166=false,editorText="Modrzew")
        assertFalse(advanced166(occupied).withdrawUnissued(rows166(2,1,occupied),rows166(3,0,occupied),down))
        assertFalse(advanced166(vacant166).withdrawUnissued(change(source,"n07"){it.copy(editorText="Modrzew")},top,down))
        val run=advanced166(vacant166)
        assertTrue(run.withdrawUnissued(source,top,down))
        assertFalse(run.observe(change(top,"n07"){it.copy(editorText="Dąb")}))
        assertNull(run.restoredDown166(top))
    }

    @Test fun restoredDownConsumesTheExistingBudgetAndStopDropsTheOffer() {
        val source=list(2,1)
        val top=list(3)
        fun restored()=advanced166(null,2).apply {
            assertTrue(withdrawUnissued(source,top,down))
            assertTrue(observe(top))
        }
        val run=restored()
        assertTrue(run.accepted(top,down,200))
        val middle=source.copy(revision=4)
        assertTrue(run.observe(middle))
        assertFalse(run.allows(middle,down))
        val stopped=restored()
        stopped.stop()
        assertNull(stopped.restoredDown166(top))
        assertFalse(stopped.allows(top,down))
    }

    @Test fun twoUnissuedFramesRequireSeparateObservationsAndCannotRestoreAnOldOffer() {
        val run=hybrid166()
        val first=level159(0)
        val next=level159(1)
        val last=level159(2)
        assertTrue(run.observe(first))
        assertTrue(run.withdrawFrame154(first,next,openMenu))
        assertFalse(run.withdrawFrame154(next,last,openMenu))
        assertFalse(run.confirmedReplacement(next))
        assertTrue(run.observe(next))
        assertTrue(run.confirmedReplacement(next))
        val recycled=change(first.copy(revision=3),"n02") { it.copy(id="n08") }
        assertFalse(run.withdrawFrame154(next,recycled,openMenu))
        assertTrue(run.withdrawFrame154(next,last,openMenu))
        assertFalse(run.confirmedReplacement(next))
        for(page in listOf(first,next,last))assertTrue(run.offer(page,page).items.isEmpty())
        assertTrue(run.observe(last))
        assertTrue(run.confirmedReplacement(last))
        assertFalse(run.withdrawFrame154(last,level159(3),openMenu))
        assertFalse(run.allows(next,openMenu))
        assertFalse(run.allows(last,back))
        assertEquals(0,run.verifiedMoves)
        assertNull(run.spokenProgress())
        run.stop()
        assertFalse(run.confirmedReplacement(last))
        assertFalse(run.observe(last))
    }

    @Test fun secondImageWithdrawalPreservesPriorDispatchAndCannotReplaceAPendingMove() {
        val run=hybrid166()
        val a=level159(0)
        val b=level159(1)
        val c=level159(2)
        val d=level159(3)
        assertTrue(run.observe(a))
        assertTrue(run.withdrawFrame154(a,b,openMenu))
        assertTrue(run.observe(b))
        assertTrue(run.accepted(b,openMenu,100))
        assertFalse(run.withdrawFrame154(b,c,openMenu))
        assertTrue(run.observe(c))
        assertTrue(run.withdrawFrame154(c,d,openMenu))
        assertTrue(run.observe(d))
        assertEquals(1,run.verifiedMoves)
        assertEquals(1,run.depth)
        assertTrue(run.accepted(d,back,200))
        val restored=b.copy(revision=5)
        assertTrue(run.observe(restored))
        assertFalse(run.confirmedReplacement(restored))
        assertFalse(run.allows(restored,openMenu))
    }

    @Test fun consecutiveUnobservedScrollGapsCannotResetTheMinimumOffset() {
        val run=hybrid166()
        assertTrue(run.observe(list(1,0)))
        for(index in 1..2) {
            val fresh=list(index+1L,index)
            assertTrue(run.withdrawFrame154(list(index.toLong(),index-1),fresh,down))
            assertTrue(run.observe(fresh))
            assertTrue(run.confirmedReplacement(fresh))
            assertFalse(run.allows(fresh,Move60("up",down.id)))
        }
        val latest=list(3,2)
        assertTrue(run.accepted(latest,down,100))
        run.scroll(Scroll106.Sample(grant.pkg,8,4,110,latest.items[1].box,2,500,1))
        assertFalse(run.observe(list(4,3)))
        assertEquals(0,run.verifiedMoves)
    }

    @Test fun liveBudgetAllowsLongerBranchesWithoutForgettingTheFirstAttempt() {
        var actions=54
        val run=Browse106(grant,true,actions159={actions})
        var revision=1L
        var current=level159(0,revision)
        assertTrue(run.observe(current))
        fun move(to:Int,m:Move60) {
            assertTrue(run.allows(current,m))
            assertTrue(run.accepted(current,m,100*revision))
            actions--
            current=level159(to,++revision)
            assertTrue(run.observe(current))
            assertEquals(to,run.depth)
        }
        for(i in 1..26)move(i,openMenu)
        for(i in 25 downTo 0)move(i,back)
        assertEquals(52,run.verifiedMoves)
        assertFalse(run.allows(current,openMenu))
        assertTrue(run.allows(current,Move60("click","n03")))
    }

    @Test fun shrinkingTaskBudgetVetoesEvenAnOfferedMoveWithoutLosingTheRead() {
        var actions=2
        val run=Browse106(grant,true,actions159={actions})
        assertTrue(run.observe(menu))
        assertTrue(run.accepted(menu,openMenu,10))
        val view=list()
        assertTrue(run.observe(view))
        actions=1
        assertTrue(run.allows(view,down))
        assertTrue(run.allows(view,back))
        actions=0
        assertTrue(run.offer(view,view).items.all { it.ops.isEmpty() })
        assertTrue(run.operations(view,setOf("wait","back")).isEmpty())
        assertTrue(run.allows(view,Move60("done","n01")))
        assertTrue(run.allows(view,Move60("abort")))
        actions=20
        assertFalse(run.allows(view,down))
        assertFalse(run.accepted(view,down,20))
    }

    @Test fun withdrawalCannotRestoreAnActionSpentByTheSupersededChoice() {
        var actions=1
        val run=Browse106(grant,true,actions159={actions})
        val initial=list()
        val shifted=list(3,2)
        assertTrue(run.observe(initial))
        assertTrue(run.withdrawUnissued(initial,shifted,down))
        actions=0
        assertTrue(run.observe(shifted))
        assertEquals(0,run.verifiedMoves)
        assertFalse(run.allows(shifted,down))
        assertTrue(run.allows(shifted,Move60("done","n01")))
    }

    @Test fun aConstantCallbackCannotRefillTheBudgetAndLegacyDepthStaysBounded() {
        for ((run,limit) in listOf(browse() to 4, Browse106(grant,true,actions159={6}) to 6,
            Browse106(grant,true,actions159={Int.MAX_VALUE}) to 80)) {
            assertTrue(run.observe(level159(0)))
            for(i in 0 until limit) {
                assertTrue(run.accepted(level159(i),openMenu,i.toLong()))
                assertTrue(run.observe(level159(i+1)))
            }
            assertFalse(run.allows(level159(limit),openMenu))
        }
    }

    @Test fun webPaneCannotActOrLendItsGeometryToAnotherTarget() {
        val g=grant.copy(autoTabs=false,network=true)
        val host=Item60("n07","Opis","WebView","",Box60(0,670,360,760),listOf("down"))
        val child=Item60("n08","Las","TextView","parent=n07",Box60(0,680,320,720),listOf("click"))
        val source=list().let { it.copy(items=it.items+host+child,localOcrVeto=true) }
        val run=Browse106(g,true,true)
        assertTrue(run.observe(source))
        assertEquals(Decision60.AUTO,run.decision(source,down))
        assertEquals(Decision60.ASK,run.decision(source,openRow))
        val offered=run.offer(source,source).items.associateBy { it.id }
        assertEquals(listOf("down"),offered.getValue(down.id).ops)
        assertEquals(listOf("click"),offered.getValue(openRow.id).ops)
        for (i in listOf(host,child)) assertTrue(offered.getValue(i.id).ops.isEmpty())
        assertFalse(run.allows(source,Move60("down",host.id)))
        assertFalse(run.allows(source,Move60("click",child.id)))
        val detached=change(source,"n08"){it.copy(box=Box60(0,65,320,120),role="ScrollView",ops=listOf("down"))}
        assertFalse(Controller106.nativeTarget158(detached,detached.items.last()))
        val covered=change(source,"n07"){it.copy(box=Box60(0,300,360,760))}
        assertFalse(Controller106.nativeTarget158(covered,covered.items.single { it.id==openRow.id }))
        assertTrue(run.accepted(source,openRow,22))
        assertTrue(run.observe(details))
        assertTrue(run.accepted(details,back,40))
        assertTrue(run.observe(source.copy(revision=4)))
        assertEquals(1,run.verifiedReturns)
    }

    @Test fun hybridWebDestinationNeedsNewIndependentContentAfterNativeClick() {
        val g=grant.copy(autoTabs=false,network=true)
        val host=Item60("n07","Opis","WebView","",Box60(0,320,360,760),emptyList())
        val source=menu.copy(items=menu.items+host,localOcrVeto=true)
        val heading=Item60("n08","Drzewa","TextView","parent=n07 heading",Box60(0,340,320,380),emptyList())
        val content=Item60("n09","Lipa","TextView","parent=n07",Box60(0,410,320,450),emptyList())
        fun enter(leaf:Item60):Boolean {
            val run=Browse106(g,true,true)
            assertTrue(run.observe(source))
            assertTrue(run.accepted(source,openMenu,10))
            return run.observe(source.copy(revision=2,items=listOf(host,heading,leaf)))
        }
        assertTrue(enter(content))
        assertFalse(enter(content.copy(text=host.text)))
        assertFalse(enter(content.copy(state="")))
    }

    @Test fun multipleIsolatedEmptyFieldsDoNotGrantWritesOrClicksDuringBrowse() {
        val first=Item60("n07","Autor","EditText","editable",Box60(0,670,170,740),listOf("set_text"),
            editable=true,emptyEditor=true,editorHint="Autor")
        val second=first.copy(id="n08",text="Tytuł",editorHint="Tytuł",box=Box60(185,670,355,740))
        val v=list().let { it.copy(items=it.items+first+second) }
        val run=browse()
        assertTrue(run.observe(v))
        assertEquals(Browse106.Field.EDITOR,run.field)
        assertTrue(run.allows(v,down))
        assertTrue(run.allows(v,Move60("done","n11")))
        assertFalse(run.allows(v,openRow))
        val offer=Controller106.offer(grant,v,v,run,true,Owner105.Scroll())
        assertTrue(offer.items.any { it.id==down.id && "down" in it.ops })
        assertFalse(offer.items.any { it.editable || "click" in it.ops || "set_text" in it.ops })
        assertEquals(Decision60.DENY,Controller106.decision(grant,v,Move60("set_text","n07","Klon"),run,true))
        for (blocked in listOf(second.copy(editorText="Dane"),second.copy(box=first.box),
            second.copy(state="editable focused"),second.copy(nativeSearch152=true))) {
            val fresh=v.copy(items=v.items.dropLast(1)+blocked)
            assertFalse(browse().observe(fresh))
            assertFalse(run.allows(fresh,down))
        }
    }

    @Test fun statusGivesPriorityToTheDecisionAndDoesNotClaimUnverifiedProgress() {
        fun status(paused:Boolean=false, confirmation:Boolean=false, verifying:Boolean=false) =
            controlStatus50("Atlas",0,paused,confirmation,verifying,"Przewinęłam listę.")
        assertEquals("Aplikacja Atlas. Zadanie wstrzymane.",status(true,true,true))
        assertEquals("Aplikacja Atlas. Czekam na Twoją decyzję.",status(confirmation=true))
        assertEquals("Aplikacja Atlas. Sprawdzam skutek czynności.",status(verifying=true))
        assertEquals("Aplikacja Atlas. Przewinęłam listę.",status())
    }

    @Test fun statusReflectsVerifiedNavigationAndNeverSpeaksTheScreenContents() {
        val run=browse()
        fun status()=run.spokenProgress()
        assertTrue(run.observe(menu))
        assertNull(status())
        assertTrue(run.accepted(menu,openMenu,10))
        assertEquals("Sprawdzam, czy widok się zmienił.",status())
        assertTrue(run.observe(list()))
        assertEquals("Otworzyłam sekcję.",status())
        assertTrue(run.accepted(list(),openRow,20))
        assertEquals("Sprawdzam, czy widok się zmienił.",status())
        assertTrue(run.observe(details))
        assertEquals("Otworzyłam szczegóły.",status())
        assertTrue(run.accepted(details,back,30))
        assertTrue(run.observe(list(4)))
        assertEquals("Wróciłam do poprzedniego widoku.",status())
        run.stop()
        assertNull(status())
    }

    @Test fun liveMenuListDetailsAndTwoIndependentVerifiedReturns() {
        val run=browse()
        val runtime=Runtime60(12,110_000) { 0L }
        fun step(v:View60, move:Move60, depth:Int) {
            assertTrue(run.observe(v))
            assertEquals(depth,run.depth)
            assertTrue(runtime.observe(v,grant))
            assertTrue(runtime.allows(v,move))
            val offer=run.offer(v,runtime.available(v))
            val global=run.operations(v,runtime.availableOps(v,setOf("back","wait","vision","home")))
            if(move.op=="back") assertTrue("back" in global)
            else assertTrue(move.op in offer.items.single{it.id==move.id}.ops)
            if(depth==0) assertFalse("back" in global)
            assertEquals(if(move==openRow) Decision60.ASK else Decision60.AUTO,run.decision(v,move))
            runtime.sent(v,move)
            runtime.accepted(v,move)
            assertTrue(run.accepted(v,move,100L*v.revision))
            assertFalse(run.allows(v,move))
            assertFalse(run.allows(v,Move60("done","n01")))
        }
        step(menu,openMenu,0)
        step(list(),openRow,1)
        step(details,back,2)
        step(list(4),back,1)
        val home=menu.copy(revision=5)
        assertTrue(run.observe(home))
        assertEquals(0,run.depth)
        assertEquals(4,run.verifiedMoves)
        assertEquals(2,run.verifiedReturns)
        assertFalse(run.allows(home,back))
        assertFalse(run.allows(home,openMenu))
        assertTrue(run.allows(home,Move60("done","n01")))
        run.stop()
        assertFalse(run.observe(home))
        assertFalse(run.allows(home,Move60("done","n01")))
    }

    @Test fun aGrantOrCaptionAloneCannotTurnAButtonIntoNavigation() {
        val v=list()
        for (blocked in listOf(Browse106(grant,false), browse(grant.copy(network=true)),
            browse(grant.copy(assisted95=true)),browse(grant.copy(mode=Access61.READ)),
            browse(grant.copy(signer="")),browse(grant.copy(version=-1)))) {
            assertFalse(blocked.observe(v))
            assertFalse(blocked.allows(v,openRow))
        }
        for (bad in listOf(
            change(v,"n11"){it.copy(browse106=null)},
            change(v,"n11"){it.copy(role="Button")},
            change(v,"n11"){it.copy(text="Usuń wpis")},
            change(v,"n11"){it.copy(text="Zapisz")},
            change(v,"n11"){it.copy(text="Kup teraz")},
            change(v,"n11"){it.copy(text="Lipa")},
            change(v,"n11"){it.copy(ops=listOf("click","long"))},
            change(v,"n11"){it.copy(state="parent=n05 checked=true")},
            change(v,"n11"){it.copy(state="parent=n13")},
            change(v,"n11"){it.copy(browse106=BrowseNode106(Kind.CELL,7,0,8))},
            change(v,"n11"){it.copy(id="n10")},
            change(v,"n11"){it.copy(box=Box60(0,200,360,330))},
            change(v,"n05"){it.copy(pager105=true)},
            v.copy(window=-1),v.copy(dialog=true),v.copy(pkg="different")
        )) {
            val run=browse()
            run.observe(bad)
            assertFalse(run.allows(bad,openRow))
        }
    }

    @Test fun onlyLocalUnambiguousRowMayAskAndFieldIsExcludedFromEveryOffer() {
        val base = list(kind=Kind.ROW)
        val field=Item60("n07","Wyszukaj","EditText","editable",Box60(0,670,360,750),listOf("set_text"),
            editable=true,searchField=true,editorText="Test")
        val v=base.copy(items=base.items + field)
        val run=browse()
        assertTrue(run.observe(v))
        assertEquals(Browse106.Field.SEARCH,run.field)
        assertEquals(Decision60.ASK,run.decision(v,openRow))
        val exposed=run.offer(v,v)
        assertTrue(exposed.items.none { it.editable || it.text==field.text || it.id==field.id })
        assertFalse(run.allows(v,Move60("set_text",field.id,"Test")))
        assertFalse(run.allows(v,Move60("done",field.id)))
        assertFalse(run.allows(v,Move60("click","n11","accepted")))
        assertFalse(run.allows(change(v,field.id){it.copy(state="editable focused")},openRow))
        assertTrue(run.offer(v,v.copy(items=v.items+field)).items.isEmpty())
        assertTrue(run.offer(v,change(v,"n11"){it.copy(ops=listOf("toggle"))}).items.isEmpty())
        assertTrue(run.offer(v,change(v,"n11"){it.copy(ops=emptyList())}).items.single{it.id=="n11"}.ops.isEmpty())
        val renamed=change(v,"n11"){it.copy(text="Utwórz")}
        assertFalse(run.allows(renamed,openRow))
        assertTrue(run.accepted(v,openRow,100))
        assertTrue(run.observe(details))
        assertTrue(run.allows(details,Move60("done","n03")))
        assertTrue(run.accepted(details,back,120))
        assertFalse(run.observe(change(v.copy(revision=4),"n10"){it.copy(text="Olsza")}))
        assertEquals(0,run.verifiedReturns)
    }

    private fun choices(selected:Int, rev:Long, start:Int, tabs:Boolean=false):View60 {
        val root = list(rev,start)
        val strip = listOf("Park","Las").mapIndexed { i,name ->
            Item60("n0${2+i}",name,if(tabs)"Tab" else "View",if(i==selected)"selected" else "",
                Box60(i*180,70,i*180+178,135),if(i==selected) emptyList() else listOf("click"),
                externalTab=tabs,browse106=if(tabs)null else BrowseNode106(Kind.CHOICE,3,i,2))
        }
        return root.copy(items=strip+root.items)
    }

    @Test fun selectedSectionOrLocalFilterMustChangeSelectionAndActualContents() {
        val other=Move60("click","n03")
        for (tabs in listOf(true,false)) {
            val root=choices(0,1,0,tabs)
            val fresh=choices(1,2,2,tabs)
            val run=browse()
            assertTrue(run.observe(root))
            assertEquals(if(tabs) Decision60.AUTO else Decision60.ASK,run.decision(root,other))
            assertTrue(run.accepted(root,other,110))
            assertTrue(run.observe(fresh))
            assertEquals(0,run.depth)
            assertFalse(run.allows(fresh,back))
            assertEquals(1,run.verifiedMoves)
            assertTrue(run.accepted(fresh,Move60("click","n02"),120))
            assertTrue(run.observe(root.copy(revision=3)))
            assertEquals(1,run.verifiedReturns)
            for (bad in listOf(choices(0,2,2,tabs),choices(1,2,0,tabs),
                change(fresh,"n02"){it.copy(text="Nowy")},change(fresh,"n03"){it.copy(state="")})) {
                val unsafe=browse()
                assertTrue(unsafe.observe(root))
                assertTrue(unsafe.accepted(root,other,100))
                assertFalse(unsafe.observe(bad))
            }
        }
        val tab=choices(0,1,0,true)
        val unapproved=browse(grant.copy(autoTabs=false))
        unapproved.observe(tab)
        assertFalse(unapproved.allows(tab,other))
        val filter=choices(0,1,0)
        for (bad in listOf(change(filter,"n03"){it.copy(ops=listOf("toggle"))},
            change(filter,"n03"){it.copy(role="Switch")},change(filter,"n02"){it.copy(state="")},
            change(filter,"n03"){it.copy(browse106=BrowseNode106(Kind.CHOICE,3,0,2))})) {
            val unsafe=browse()
            unsafe.observe(bad)
            assertFalse(unsafe.allows(bad,other))
        }
    }

    @Test fun noPopupWithoutNativeMarkerOrFollowupGroupAndNeverAnArbitraryBack() {
        val open=Item60("n02","Kategorie","ImageButton","",Box60(0,80,170,135),listOf("click"),
            browse106=BrowseNode106(Kind.POPUP,2))
        val before=view(0,listOf(title("Katalog"),open))
        val run=browse()
        assertTrue(run.observe(before))
        assertEquals(Decision60.ASK,run.decision(before,openMenu))
        assertTrue(run.accepted(before,openMenu,10))
        assertTrue(run.observe(menu))
        assertTrue(run.allows(menu,back))
        assertTrue(run.accepted(menu,back,20))
        assertTrue(run.observe(before.copy(revision=2)))
        assertFalse(run.allows(before.copy(revision=2),back))
        val missing=browse()
        val unmarked=before.copy(items=listOf(open.copy(browse106=null)))
        assertTrue(missing.observe(unmarked))
        assertFalse(missing.allows(unmarked,openMenu))
        val unrelated=browse()
        assertTrue(unrelated.observe(before))
        assertTrue(unrelated.accepted(before,openMenu,1))
        assertFalse(unrelated.observe(details))
    }

    @Test fun directionalProgressNeedsTwoMatchingAnchorsAndNewRows() {
        val before=list()
        val fresh=list(3,2)
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,down,100))
        assertTrue(run.observe(fresh))
        assertTrue(run.accepted(fresh,Move60("up","n05"),120))
        assertTrue(run.observe(before.copy(revision=4)))
        assertEquals(1,run.verifiedReturns)
        assertFalse(run.allows(before.copy(revision=4),down))
        for (bad in listOf(before.copy(revision=3),list(3,4),list(3,2,heading="Inne"),
            change(fresh,"n11"){it.copy(text="Jesion")},change(fresh,"n05"){it.copy(pager105=true)})) {
            val unsafe=browse()
            assertTrue(unsafe.observe(before))
            assertTrue(unsafe.accepted(before,down,120))
            assertFalse(unsafe.observe(bad))
        }
    }

    private val up=Move60("up","n05")

    @Test fun recycledRowsNeedConsistentIndicesAndTwoAnchorsEvenWhenClipped() {
        fun recycler(start:Int) = change(list(2L+start,start),"n05"){it.copy(role="RecyclerView")}
        val before=recycler(0)
        val next=recycler(2)
        // All rows moved by 270 px. Android clips the top 20 px of the first row.
        val clipped=next.copy(items=next.items.map { item ->
            if (item.state!="parent=n05") item else item.copy(box=item.box.copy(
                top=maxOf(160,item.box.top-20),bottom=item.box.bottom-20))
        })
        fun moved(to:View60):Boolean {
            val run=browse()
            assertTrue(run.observe(before))
            assertTrue(run.accepted(before,down,100))
            return run.observe(to)
        }
        assertTrue(moved(clipped))
        assertFalse(moved(change(clipped,"n10"){it.copy(box=it.box.copy(bottom=264))}))
        assertFalse(moved(change(next,"n13"){it.copy(browse106=BrowseNode106(Kind.CELL,7,4,8))}))
        assertFalse(moved(change(next,"n13"){it.copy(text="LIPA\n10 m")}))
        assertFalse(moved(recycler(3)))
    }

    @Test fun renumberingAReturnedListCannotUnlockTheSameMove() {
        val run=browse()
        val before=change(list(),"n05"){it.copy(role="RecyclerView")}
        val second=change(list(3,2),"n05"){it.copy(role="RecyclerView")}
        val restored=before.copy(revision=4,items=before.items.map {
            if (it.state=="parent=n05") it.copy(id=it.id.replace("n1","n2")) else it
        })
        assertTrue(run.initialObservation)
        assertTrue(run.observe(before))
        assertFalse(run.initialObservation)
        assertTrue(run.accepted(before,down,100))
        assertTrue(run.observe(second))
        assertTrue(run.accepted(second,up,120))
        assertTrue(run.observe(restored))
        assertFalse(run.allows(restored,down))
        run.stop()
        assertFalse(run.initialObservation)
    }
    private fun sample(rev:Long,y:Int) = Scroll106.Sample(grant.pkg,8,rev,110,Box60(0,160,360,660),y,900,-1)

    @Test fun boundMotionAndIndependentRowsAllowFullPageWithNoSharedTitle() {
        val run=browse()
        val before=list()
        val next=list(3,4)
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,down,100))
        run.scroll(sample(3,500))
        assertTrue(run.observe(next))
        assertTrue(run.accepted(next,up,105))
        run.scroll(sample(4,0))
        assertTrue(run.observe(before.copy(revision=4)))
        assertEquals(1,run.verifiedReturns)
        val reversed=change(next,"n05"){it.copy(ops=listOf("down"))}
        for (bad in listOf(before.copy(revision=3),reversed,change(next,"n12"){it.copy(text="Buk")},
            change(next,"n01"){it.copy(text="Kwiaty")},change(next,"n01"){it.copy(box=Box60(0,0,320,50))})) {
            val check=browse()
            assertTrue(check.observe(before))
            assertTrue(check.accepted(before,down,100))
            check.scroll(sample(3,500))
            assertFalse(check.observe(bad))
        }
    }

    @Test fun contradictoryOrStaleMotionCannotBeOutvotedByLabelsOrTriggerAnotherMove() {
        val before=list()
        val next=list(3,2)
        val sample=sample(3,250)
        for (bad in listOf(null,sample.copy(at=99),sample.copy(delta=-250),sample.copy(y=0),
            sample.copy(pkg="another"),sample.copy(window=3),sample.copy(revision=2),
            sample.copy(revision=4),sample.copy(box=Box60(0,160,360,659)))) {
            val check=browse()
            assertTrue(check.observe(before))
            assertTrue(check.accepted(before,down,100))
            check.scroll(bad)
            assertFalse(check.observe(next))
            assertFalse(check.allows(next,up))
        }
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,down,100))
        run.scroll(sample)
        assertTrue(run.observe(next))
        assertTrue(run.accepted(next,down,101))
        run.scroll(sample(4,200))
        assertFalse(run.observe(list(4,4)))
    }

    @Test fun aChangedEditorCannotExposeItsValueThroughAnOtherwiseUnchangedList() {
        val source=list()
        val field=Item60("n07","Wyszukaj","EditText","editable",Box60(0,670,360,750),listOf("set_text"),
            editable=true,searchField=true,editorText="Test")
        val run=browse()
        val v=source.copy(items=source.items+field)
        assertTrue(run.observe(v))
        val mirror=change(v,field.id){it.copy(editorText="Klon")}
        assertTrue(run.offer(mirror,mirror).items.isEmpty())
        assertFalse(run.allows(mirror,openRow))
    }

    @Test fun noDropOrReorderOfEvidenceAndNoWriteOrFocusEvenWithASeparateEditor() {
        val run=browse()
        val field=Item60("n07","Tytuł","EditText","editable",Box60(0,670,360,750),listOf("set_text"),
            editable=true,emptyEditor=true,editorHint="Tytuł")
        val v=list().let { it.copy(items=it.items+field) }
        assertTrue(run.observe(v))
        assertEquals(Browse106.Field.EDITOR,run.field)
        assertFalse(run.allows(v,Move60("set_text","n07","Klon")))
        assertFalse(run.allows(v,Move60("click","n07")))
        assertTrue(run.offer(v,v).items.none { it.id==field.id })
        assertTrue(run.offer(v,v.copy(items=v.items.reversed())).items.isEmpty())
        assertTrue(run.offer(v,v.copy(items=v.items.dropLast(2))).items.isEmpty())
        assertTrue(run.offer(v,change(v,"n11"){it.copy(ops=listOf("click","click"))}).items.isEmpty())
        val unknown=v.copy(items=v.items+field.copy(id="n08"))
        assertFalse(run.observe(unknown))
        assertEquals(Browse106.Field.BLOCKED,run.field)
        assertFalse(run.allows(v,openRow))
    }

    @Test fun anUnmarkedRowTitleCannotOverrideTheHeadingOfANativeControlPanel() {
        val before=change(list(),"n11"){it.copy(text="12\nKl\nKlon\n20 m")}
        val range=Slider62(0f,10f,2f,android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT)
        val next=change(details,"n01"){it.copy(state="")}.let { it.copy(items=it.items+listOf(
            Item60("n04","Kl","TextView","",Box60(0,225,320,265),emptyList()),
            Item60("n05","Legenda","TextView","heading",Box60(0,270,320,310),emptyList()),
            Item60("n06","Rozmiar","SeekBar",range.description(),Box60(0,320,320,380),listOf("progress"),slider=range))) }
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,openRow,100))
        assertFalse(Controller106.observe(grant,next,run,false,false,true))
        assertEquals(0,run.verifiedMoves)
    }

    @Test fun exactSecondaryIndependentCaptionAndNewBodyRequiredForAnUnmarkedDetailHeading() {
        val before=change(list(),"n11"){it.copy(text="12\nKl\nKlon\n20 m")}
        val next=change(details,"n01"){it.copy(state="")}.let { it.copy(items=it.items+
            Item60("n04","Kl","TextView","",Box60(0,225,320,265),emptyList())) }
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,openRow,100))
        assertTrue(run.observe(next))
        assertTrue(run.allows(next,back))
        for (invalid in listOf(change(next,"n04"){it.copy(text="K")},
            change(next,"n04"){it.copy(ops=listOf("click"))},change(next,"n01"){it.copy(text="Inne")},
            change(next,"n03"){it.copy(text="Buk")},next.copy(items=next.items.filter { it.id!="n02" }))) {
            val check=browse()
            assertTrue(check.observe(before))
            assertTrue(check.accepted(before,openRow,100))
            assertFalse(check.observe(invalid))
            assertFalse(check.allows(invalid,back))
        }
    }

    @Test fun aSelectionInASettingsGridOrAMutatingCommandIsNeverAFilterOrARow() {
        for (caption in listOf("Edytuj","Przenieś","Skasuj","Oznacz","Zastosuj","Anuluj","Move","Bookmark")) {
            for (v in listOf(change(menu,"n02"){it.copy(text=caption)},change(list(),"n11"){it.copy(text=caption)})) {
                val run=browse()
                run.observe(v)
                assertFalse(caption,run.allows(v,if(v.revision==1L) openMenu else openRow))
            }
        }
        val selected=choices(0,2,0)
        val mixed=change(selected,"n03"){it.copy(box=Box60(180,77,358,150))}
        val run=browse()
        assertTrue(run.observe(mixed))
        assertFalse(run.allows(mixed,Move60("click","n03")))
    }

    @Test fun aReturnFromDetailsRestoresTheScrollEvidenceForItsExactBranch() {
        val before=list()
        val second=list(3,4)
        val next=change(details.copy(revision=4),"n01"){it.copy(text="Sosna")}
        val restored=second.copy(revision=5)
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,down,100))
        run.scroll(sample(3,500))
        assertTrue(run.observe(second))
        assertTrue(run.accepted(second,openRow,101))
        assertTrue(run.observe(next))
        assertTrue(run.accepted(next,back,102))
        assertTrue(run.observe(restored))
        assertTrue(run.accepted(restored,up,103))
        run.scroll(sample(6,0))
        assertTrue(run.observe(before.copy(revision=6)))
        assertEquals(2,run.verifiedReturns)
        assertEquals(4,run.verifiedMoves)
    }

    @Test fun matchingOffsetsWithDifferentRowsCannotProveAReturn() {
        val before=list()
        val next=list(3,4)
        val run=browse()
        assertTrue(run.observe(before))
        assertTrue(run.accepted(before,down,100))
        run.scroll(sample(3,500))
        assertTrue(run.observe(next))
        assertTrue(run.accepted(next,up,101))
        run.scroll(sample(4,0))
        val different=change(before.copy(revision=4),"n12"){it.copy(text="Jesion")}
        assertFalse(run.observe(different))
        assertFalse(run.allows(different,openRow))
        assertEquals(0,run.verifiedReturns)
    }

    @Test fun oneMaskedSearchViewDoesNotTurnAnyEditorIntoANavigationAction() {
        val root=list()
        // SearchView.SearchAutoComplete is exposed as a generic View by Perception62.
        val search=Item60("n07","Wyszukaj","View","editable",Box60(0,670,360,750),
            listOf("click","set_text"),editable=true,searchField=true,emptyEditor=true,editorHint="Wyszukaj")
        val run=browse()
        val v=root.copy(items=root.items+search)
        assertTrue(run.observe(v))
        assertEquals(Browse106.Field.SEARCH,run.field)
        assertTrue(run.allows(v,down))
        assertFalse(run.allows(v,Move60("click","n07")))
        assertFalse(run.allows(v,Move60("set_text","n07","Klon")))
        assertTrue(run.offer(v,v).items.none { it.id==search.id || it.text==search.text })
        for (blocked in listOf(search.copy(searchField=false), search.copy(state="editable focused"),
            search.copy(ops=listOf("toggle","set_text")), search.copy(state="editable masked"))) {
            assertFalse(browse().observe(root.copy(items=root.items+blocked)))
        }
    }

    @Test fun clickableSelectedChoiceMayIdentifyAFilterButCannotBeActivated() {
        val current=change(choices(0,1,0),"n02"){it.copy(ops=listOf("click"))}
        val fresh=change(choices(1,2,2),"n03"){it.copy(ops=listOf("click"))}
        val run=browse()
        val other=Move60("click","n03")
        val active=Move60("click","n02")
        assertTrue(run.observe(current))
        assertFalse(run.allows(current,active))
        assertEquals(Decision60.ASK,run.decision(current,other))
        val offer=run.offer(current,current)
        assertTrue(offer.items.single { it.id==active.id }.ops.isEmpty())
        assertTrue(run.accepted(current,other,110))
        assertTrue(run.observe(fresh))
        assertFalse(run.allows(fresh,other))
    }

    @Test fun externalChangeOrMissedArrivalCannotUnlockASecondAction() {
        val before=list()
        for (wrong in listOf(before.copy(revision=3),details.copy(window=4),details.copy(pkg="other"),
            details.copy(revision=2),details.copy(dialog=true),change(details,"n01"){it.copy(text="Buk")},
            change(details,"n02"){it.copy(text="KLON")},
            details.copy(items=listOf(title("Klon"))),details.copy(items=details.items+title("Klon").copy(id="n04")))) {
            val run=browse()
            assertTrue(run.observe(before))
            assertTrue(run.accepted(before,openRow,100))
            assertFalse(run.observe(wrong))
            assertFalse(run.observe(details))
            assertEquals(0,run.verifiedMoves)
        }
        val run=browse()
        assertTrue(run.observe(before))
        assertFalse(run.observe(details))
        assertFalse(run.allows(details,back))
    }
}
