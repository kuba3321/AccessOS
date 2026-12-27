package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Discovery105Test {
    private val grant = Grant61("org.example.guide", "signed", 7, "Atlas", Access61.NAV, autoTabs = true)
    private val titles = listOf("Opis", "Szlaki", "Parki")
    private val names = listOf("Tarnica", "Skrzyczne", "Babia Góra", "Łysica", "Śnieżka")
    private val down = Move60("down", "n06")
    private val second = Move60("click", "n02")
    private val third = Move60("click", "n03")
    private val first = Move60("click", "n01")
    private fun visit(g: Grant61 = grant, budget: Int = 12) =
        Explore83(g, extended = true, steps = budget, discover105 = true)

    private fun screen(selected: Int, revision: Long, offset: Int = 0, count: Int = 3,
                       rows: List<String> = names, heading: String = "Regiony"): View60 {
        val items = titles.take(count).mapIndexed { i, label ->
            Item60("n0${i + 1}",label,"Tab",if (i == selected) "selected" else "",
                Box60(i * 120,0,i * 120 + 120,50),if (i == selected) emptyList() else listOf("click"),
                externalTab = true)
        }.toMutableList()
        items += Item60("n04", heading, "TextView", "heading", Box60(0,55,360,90), emptyList())
        if (selected == 1 || count == 0) {
            items += Item60("n05","","FrameLayout","",Box60(0,95,360,570),emptyList())
            items += Item60("n06","","RecyclerView","parent=n05",Box60(0,100,360,550),
                if (offset == 0) listOf("down") else listOf("up","down"))
            repeat(4) { n ->
                val y = 100 + 105*n
                val row = "n${10+n*3}"
                items += Item60(row,"","LinearLayout","parent=n06",Box60(10,y,350,y+100),emptyList())
                items += Item60("n${11+n*3}",rows[n+offset],"TextView","parent=$row heading",
                    Box60(20,y+5,340,y+45),emptyList())
                items += Item60("n${12+n*3}","Szczyt","TextView","parent=$row",
                    Box60(20,y+50,340,y+98),emptyList())
            }
        }
        return View60(grant.pkg, 8, revision, 360, 640, items)
    }

    private fun View60.change(id: String, edit: (Item60) -> Item60) =
        copy(items = items.map { if (it.id == id) edit(it) else it })

    private fun chart(offset: Int = 0): View60 {
        val places = listOf("Opole", "Katowice", "Sopot", "Szczecin", "Kraków", "Lublin", "Sanok", "Poznań")
        val chrome = listOf(
            Item60("n01","Odległości","TextView","",Box60(0,0,180,50),emptyList()),
            Item60("n02","Pomoc","Button","",Box60(190,0,260,50),listOf("click")),
            Item60("n03","","EditText","editable",Box60(0,55,360,95),listOf("set_text"),editable = true),
            Item60("n06","","ScrollView","",Box60(0,100,360,500),
                if (offset == 0) listOf("down") else listOf("up","down"))
        )
        val items = List(4) { i ->
            val top = 100 + 100*i
            Item60("n${10+i}","${places[i+offset]}\n${i+offset+1} km\nOdległość 10.245 km","View","parent=n06",
                Box60(0,top,360,top+95),listOf("click"))
        }
        return View60(grant.pkg,8,1L + offset,360,640,chrome + items)
    }

    @Test fun offlineListOfClickableRowsOnlyExposesTheContainerAndCannotBeLearned() {
        val view = chart()
        val trial = visit()
        assertEquals(listOf(down),trial.options(view))
        assertNull(PublicLearning94.scroll(grant,view))
        assertNull(Paths82.structure(grant,view))
        assertNull(Paths82.index105(grant.copy(network = true),view))
        assertTrue(Paths82.learn(byteArrayOf(),grant,view,down,chart(1),true,"a".repeat(32),10).isEmpty())
        assertEquals(down,trial.next(view,listOf(Move60("click","n10"),down),remainingMs = 80_000))
        assertFalse(trial.confirmed(view,chart(4),down))
        assertFalse(trial.verified())
    }

    @Test fun separateMaskedEditorAndMeasurementsAreNeverOfferedOrQuoted() {
        val view = chart().change("n01") { it.copy(role = "View") }
            .change("n03") { it.copy(text = "Podpowiedź wyszukiwania",editorText = null) }
            .change("n10") { it.copy(text = "12\nOP\nOpole\nTrasa • 137.2501 km") }
        val trial = visit()
        assertEquals(listOf(down),trial.options(view))
        assertNull(trial.next(view,listOf(Move60("click","n10"),Move60("set_text","n03")),remainingMs = 80_000))
        assertTrue(trial.verified())
        val summary = trial.summary()
        assertTrue(summary.contains("Opole"))
        assertFalse(summary.contains("Podpowiedź") || summary.contains("137") || summary.contains("OP"))
        assertTrue(visit().options(view.change("n03") { it.copy(editorText = "Wpis") }).isEmpty())
        assertTrue(visit().options(view.change("n10") { it.copy(text = "Opole\nKod • 1234567 km") }).isEmpty())
        assertTrue(visit().options(view.change("n10") { it.copy(text = "Opole\n123 456") }).isEmpty())
    }

    @Test fun neverNavigateAroundPrivateDataOtherWidgetsOrAmbiguousRows() {
        val view = chart()
        for (invalid in listOf(
            view.change("n03") { it.copy(text = "Wpis",editorText = "Wpis") },
            view.change("n03") { it.copy(state = "editable focused") },
            view.change("n03") { it.copy(box = Box60(0,55,300,120)) },
            view.change("n06") { it.copy(pager105 = true) },
            view.change("n06") { it.copy(ops = listOf("down","click")) },
            view.change("n10") { it.copy(text = "Moje konto\n123") },
            view.change("n10") { it.copy(text = "Opis\nZapisz") },
            view.change("n10") { it.copy(text = "Odległość\n1234567 km") },
            view.change("n10") { it.copy(state = "") },
            view.change("n10") { it.copy(ops = listOf("long")) },
            view.change("n10") { it.copy(role = "EditText",editable = true) },
            view.change("n10") { it.copy(text = view.items.last().text) },
            view.change("n10") { it.copy(box = it.box.copy(bottom = 250)) },
            view.change("n02") { it.copy(role = "WebView") },
            view.change("n02") { it.copy(text = "Profil") },
            view.copy(dialog = true)
        )) {
            assertNull(Paths82.index105(grant,invalid))
            assertTrue(visit().options(invalid).isEmpty())
        }
    }

    @Test fun fullViewportScrollNeedsAnAcceptedMoveBoundToTheSameListAndANewUpAction() {
        val before = chart()
        val after = chart(4)
        val signal = Scroll106.Sample(grant.pkg,8,2,110,Box60(0,100,360,500),400,900,400)
        fun verify(samples: List<Scroll106.Sample>, destination: View60 = after,
                   accepted: Boolean = true, stopped: Boolean = false): Boolean {
            val trial = visit()
            assertEquals(down,trial.next(before,listOf(down),remainingMs = 80_000))
            if (accepted) trial.accepted106(before,down,100)
            if (stopped) trial.stop()
            samples.forEach { trial.scroll106(it) }
            val proved = trial.confirmed(before,destination,down)
            assertNull(trial.next(destination,listOf(down),remainingMs = 70_000))
            assertEquals(proved,trial.verified())
            assertEquals(proved,"Kraków" in trial.summary())
            return proved
        }
        assertTrue(verify(listOf(signal)))
        assertFalse(verify(emptyList()))
        assertFalse(verify(listOf(signal),accepted = false))
        assertFalse(verify(listOf(signal),stopped = true))
        for (invalid in listOf(signal.copy(pkg = "different"),signal.copy(window = 9),
            signal.copy(revision = 1),signal.copy(revision = 9),signal.copy(at = 99),
            signal.copy(at = 18_000),signal.copy(box = signal.box.copy(bottom = 501)),
            signal.copy(y = 0),signal.copy(y = 1001),signal.copy(delta = -40)))
            assertFalse(verify(listOf(invalid)))
        assertFalse(verify(listOf(signal,signal.copy(revision = 3,y = 200,delta = -200,at = 120))))
        assertFalse(verify(listOf(signal),after.change("n06") { it.copy(ops = listOf("down")) }))
        assertFalse(verify(listOf(signal),after.change("n01") { it.copy(text = "Inne") }))
        assertFalse(verify(listOf(signal),after.change("n11") { it.copy(text = before.items.last().text) }))
        assertFalse(verify(listOf(signal),after.copy(window = 3)))
        assertFalse(verify(listOf(signal),before.copy(revision = 3).change("n06") { it.copy(ops = listOf("up")) }))
    }

    private val up = Move60("up","n06")
    private val moved = chart(4)
    private val restored = chart().copy(revision = 8)
    private val end = Scroll106.Sample(grant.pkg,8,7,210,Box60(0,100,360,500),0,900,-400)

    @Test fun oneReplacedRowAllowsOneReturnOnlyWhenTheAnchorsAndScrollPositionAgree() {
        val before = chart()
        val next = chart(1).let { page ->
            page.copy(items = page.items.map { item ->
                when (item.role) {
                    "ScrollView" -> item.copy(ops = listOf("up"))
                    "View" -> item.copy(box = item.box.copy(
                        top = maxOf(100,item.box.top-20), bottom = item.box.bottom-20))
                    else -> item
                }
            })
        }
        val signal = end.copy(revision = 2,at = 110,y = 120,max = 120,delta = 120)
        fun run(after:View60, sample:Scroll106.Sample, expect:Boolean):Explore83 {
            val trial = visit()
            assertEquals(down,trial.next(before,trial.options(before),remainingMs = 80_000))
            trial.accepted106(before,down,100)
            trial.scroll106(sample)
            assertEquals(expect,trial.confirmed(before,after,down))
            if (!expect) {
                assertTrue(trial.options(after).isEmpty())
                assertFalse(trial.verified())
            }
            return trial
        }
        val trial = run(next,signal,true)
        assertEquals(listOf(up),trial.options(next))
        assertEquals(up,trial.next(next,listOf(up),remainingMs = 60_000))
        trial.accepted106(next,up,200)
        trial.scroll106(end.copy(max = 120,delta = -120))
        assertTrue(trial.confirmed(next,restored,up))
        assertNull(trial.next(restored,trial.options(restored),remainingMs = 50_000))
        assertTrue(trial.summary().contains("Wróciłam na początek listy"))
        run(next,signal.copy(y = 119,delta = 119),false)
        for (bad in listOf(
            chart(4),
            next.change("n10") { it.copy(box = it.box.copy(top = 101)) },
            next.change("n11") { it.copy(box = it.box.copy(right = 359)) },
            next.change("n12") { it.copy(box = it.box.copy(bottom = 374)) },
            next.change("n12") { it.copy(text = it.text.replace("4 km","9 km")) },
            next.change("n13") { it.copy(text = before.items.first { old -> old.id=="n10" }.text) },
            next.change("n06") { it.copy(ops = listOf("down")) }
        )) run(bad,signal,false)
    }

    private fun movedFromTop(): Explore83 {
        val before = chart()
        val trial = visit()
        assertEquals(down,trial.next(before,trial.options(before),remainingMs = 80_000))
        trial.accepted106(before,down,100)
        trial.scroll106(end.copy(revision = 2,at = 110,y = 400,delta = 400))
        assertTrue(trial.confirmed(before,moved,down))
        return trial
    }

    @Test fun restoreOnlyThePreviousTopWithOneFreshAcceptedReverseScrollAndExactRows() {
        val trial = movedFromTop()
        assertEquals(listOf(up),trial.options(moved))
        assertEquals(up,trial.next(moved,trial.options(moved),remainingMs = 70_000))
        assertEquals(listOf(up),trial.options(moved))
        trial.accepted106(moved,up,200)
        assertTrue(trial.options(moved).isEmpty())
        trial.scroll106(end.copy(revision = 6,at = 205,y = 180,delta = -220))
        trial.scroll106(end.copy(delta = -180))
        assertTrue(trial.confirmed(moved,restored,up))
        assertTrue(trial.options(restored).isEmpty())
        assertNull(trial.next(restored,listOf(down),remainingMs = 60_000))
        assertTrue(trial.verified())
        assertTrue(trial.summary().contains("Wróciłam na początek listy"))
        assertTrue(trial.summary().contains("Opole"))
        assertFalse(trial.summary().contains("Kraków") || trial.summary().contains("nowym położeniu"))
        trial.stop()
        assertFalse(trial.verified())
    }

    @Test fun noReverseForAnUnknownStartMissingOfferOrShortBudget() {
        assertTrue(visit().options(moved).isEmpty())
        for ((live,time) in listOf(listOf(down,Move60("back")) to 70_000L,listOf(up) to 20_000L)) {
            val trial = movedFromTop()
            assertNull(trial.next(moved,live,remainingMs = time))
            assertTrue(trial.verified())
            assertTrue(trial.summary().contains("częściowy") && trial.summary().contains("nowym położeniu"))
            assertFalse(trial.summary().contains("Wróciłam"))
            assertTrue(trial.options(moved).isEmpty())
        }
    }

    @Test fun rejectUnboundStaleReversedOrInexactReturnsWithoutAnotherMovement() {
        fun refused(events: List<Scroll106.Sample> = listOf(end), screen: View60 = restored,
                    accept: Boolean = true, stop: Boolean = false) {
            val trial = movedFromTop()
            assertEquals(up,trial.next(moved,listOf(up),remainingMs = 70_000))
            if (accept) trial.accepted106(moved,up,200)
            if (stop) trial.stop()
            events.forEach { trial.scroll106(it) }
            assertFalse(trial.confirmed(moved,screen,up))
            assertFalse(trial.verified())
            assertTrue(trial.options(screen).isEmpty())
            assertFalse(trial.summary().contains("Wróciłam"))
        }
        refused(emptyList())
        refused(accept = false)
        refused(stop = true)
        for (invalid in listOf(end.copy(pkg = "other"),end.copy(window = 9),end.copy(y = 1),
            end.copy(delta = 5),end.copy(max = 0),end.copy(revision = 5),end.copy(revision = 9),
            end.copy(at = 199),end.copy(at = 4300),end.copy(box = end.box.copy(bottom = 501))))
            refused(listOf(invalid))
        refused(listOf(end.copy(y = 410,revision = 6),end))
        refused(listOf(end.copy(y = 50,revision = 6),end.copy(y = 90),end.copy(revision = 8)))
        for (wrong in listOf(restored.change("n03") { it.copy(box = it.box.copy(top = 56)) },
            restored.change("n01") { it.copy(text = "Inne miejsce") },
            restored.change("n10") { it.copy(text = it.text + " Inna") },
            restored.change("n11") { it.copy(box = it.box.copy(top = 201)) },
            restored.change("n06") { it.copy(ops = listOf("up","down")) },
            restored.change("n06") { it.copy(pager105 = true) },
            restored.change("n10") { it.copy(id = "n11") },restored.copy(window = 9),
            restored.copy(revision = 5),restored.copy(dialog = true))) refused(screen = wrong)
    }

    @Test fun recycledRowsMayRenumberAnUnmovedMaskedFieldButCannotMoveIt() {
        fun page(next: Boolean): View60 {
            val base = chart(if (next) 3 else 0)
            val field = base.items.single { it.editable }.copy(id = if (next) "n15" else "n14",
                box = Box60(0,510,360,600))
            val rest = base.items.filter { it.role != "View" && !it.editable }
            val rows = base.items.filter { it.role == "View" }.mapIndexed { i,item ->
                if (!next) item else {
                    val top = 100*i + 30
                    item.copy(box = Box60(0,maxOf(top,100),360,top+95))
                }
            }.toMutableList()
            if (next) rows += rows.last().copy(id = "n14",text = "Poznań\n8 km",box = Box60(0,430,360,500))
            return base.copy(items = rest + rows + field)
        }
        val before = page(false)
        val after = page(true)
        fun verify(next: View60, expected: Boolean) {
            val trial = visit()
            assertEquals(down,trial.next(before,trial.options(before),remainingMs = 80_000))
            trial.accepted106(before,down,100)
            trial.scroll106(Scroll106.Sample(grant.pkg,8,2,110,Box60(0,100,360,500),370,900,370))
            assertEquals(expected,trial.confirmed(before,next,down))
            assertNull(trial.next(next,emptyList(),remainingMs = 70_000))
            assertEquals(expected,trial.verified())
            assertEquals(expected,"Kraków" in trial.summary())
            assertFalse("Szczecin" in trial.summary())
        }
        verify(after,true)
        verify(after.change("n15") { it.copy(box = it.box.copy(top = 520)) },false)
        verify(after.change("n01") { it.copy(text = "Inne miejsce") },false)
        verify(after.change("n10") { it.copy(text = it.text + " Inna") },false)
    }

    @Test fun listInPagerIsNeverASafeVerticalDiscoveryMove() {
        val view = screen(0,1,count = 0).change("n06") { it.copy(pager105 = true) }
        val trial = visit()
        assertTrue(trial.options(view).isEmpty())
        assertNull(trial.next(view,listOf(down),remainingMs = 80_000))
        assertFalse(trial.verified())
    }

    @Test fun offlineVerticalScrollViewRequiresAnExplicitDiscoveryAndVerifiedRows() {
        fun page(offset: Int) = screen(0,1L + offset,offset,count = 0)
            .change("n06") { it.copy(role = "ScrollView") }
        val before = page(0)
        val after = page(1)
        val trial = visit()
        assertFalse(PublicLearning94.safe(grant,before))
        assertNull(Paths82.index105(grant.copy(network = true),before))
        assertEquals(listOf(down),trial.options(before))
        assertEquals(down,trial.next(before,listOf(down),remainingMs = 80_000))
        assertTrue(trial.confirmed(before,after,down))
        assertNull(trial.next(after,listOf(down),remainingMs = 70_000))
        assertTrue(trial.verified())
        assertTrue(trial.summary().contains("Skrzyczne"))
    }

    @Test fun liveRuntimeOffersConfirmSeveralSectionsOneListAndFreshReturn() {
        val visit = visit()
        val runtime = Runtime60(12,110_000) { 0L }
        val screens = listOf(screen(0,1), screen(1,2), screen(1,3,1), screen(2,4),
            screen(0,5,heading = "Przewodnik"))
        var prior: Pair<View60,Move60>? = null
        screens.forEachIndexed { index, screen ->
            assertTrue(runtime.observe(screen,grant))
            prior?.let { (from,move) -> assertTrue(visit.confirmed(from,screen,move)) }
            val live = visit.options(screen).filter { runtime.allows(screen,it) }
            val action = visit.next(screen,live,remainingMs = 95_000)
            assertEquals(listOf(second,down,third,first,null)[index],action)
            if (action != null) {
                assertTrue(action in visit.options(screen))
                runtime.sent(screen,action)
                runtime.accepted(screen,action)
                prior = screen to action
                assertFalse(visit.verified())
            }
        }
        assertTrue(visit.verified())
        val text = visit.summary()
        for (word in titles + listOf("Przewodnik", "Wróciłam", "list", "przewinię")) assertTrue(text,text.contains(word))
        assertFalse(text,text.contains("Regiony") || text.contains("częściow") || names.any { it in text })
        assertTrue(visit.options(screens.last()).isEmpty())
    }

    @Test fun nestedListOnlyLeavesANewReadWithoutClaimingReturnOrRememberingRows() {
        val before = screen(0,1,count = 0)
        val after = screen(0,2,1,count = 0)
        val visit = visit()
        assertEquals(listOf(down),visit.options(before))
        assertEquals(down,visit.next(before,listOf(down), remainingMs = 80_000))
        assertTrue(visit.confirmed(before,after,down))
        assertNull(visit.next(after,visit.options(after),remainingMs = 70_000))
        assertTrue(visit.verified())
        val text = visit.summary()
        assertTrue(text,text.contains("częściow") && text.contains("Skrzyczne"))
        assertFalse(text,text.contains("Tarnica") || text.contains("Wróciłam"))
        visit.stop()
        assertFalse(visit.verified())
        assertFalse(names.any { it in visit.summary() })
        assertTrue(visit.options(before).isEmpty())
    }

    @Test fun insufficientRuntimeOrImmediateReversalReportsOnlyObservedSections() {
        val before = screen(0,1)
        val after = screen(2,2)
        val visit = visit()
        assertEquals(third,visit.next(before,visit.options(before),setOf("n02"),80_000))
        assertTrue(visit.confirmed(before,after,third))
        assertNull(visit.next(after,listOf(Move60("back"),first.copy(value = "x")),remainingMs = 80_000))
        val text = visit.summary()
        assertTrue(text,text.contains("częściow") && text.contains("Parki"))
        assertFalse(text,text.contains("Wróciłam") || text.contains("Szlaki"))
        val short = visit()
        assertNull(short.next(before,short.options(before),remainingMs = 10))
        assertFalse(short.verified())
        assertTrue(short.summary().contains("czasu"))
    }

    @Test fun explicitVisitOnlyAndNoCrossingExistingLearningBoundaries() {
        val view = screen(0,1,count = 0)
        assertTrue(Explore83(grant,extended = true,steps = 12).options(view).isEmpty())
        assertTrue(Explore83(grant,steps = 12,discover105 = true).options(screen(0,1)).isEmpty())
        assertTrue(Explore83(grant,extended = true,listOnly = true,steps = 12,discover105 = true).options(view).isEmpty())
        assertTrue(visit(budget = 10).options(view).isEmpty())
        for (invalid in listOf(grant.copy(network = true),grant.copy(mode = Access61.READ),
            grant.copy(mode = Access61.VISUAL),grant.copy(assisted95 = true),grant.copy(signer = ""),
            grant.copy(autoTabs = false),grant.copy(pkg = Apps60.packages.getValue("clock"))))
            assertTrue(visit(invalid).options(view.copy(pkg = invalid.pkg)).isEmpty())
        for (bad in listOf(view.copy(dialog = true), view.change("n11") { it.copy(text = "Profil") },
            view.change("n11") { it.copy(text = "Dodaj") },view.change("n11") { it.copy(text = "Logowanie") },
            view.change("n11") { it.copy(editorText = "Dane") },view.change("n11") { it.copy(editable = true) },
            view.change("n11") { it.copy(ops = listOf("click")) }, view.change("n06") { it.copy(ops = listOf("down","click")) },
            view.change("n11") { it.copy(role = "WebView") }, view.change("n11") { it.copy(state = "parent=n11") },
            view.change("n11") { it.copy(state = "parent=n07") },view.change("n11") { it.copy(id = "o11") },
            view.change("n11") { it.copy(text = "skrzyczne") },view.change("n11") { it.copy(state = "") },
            view.change("n10") { it.copy(box = it.box.copy(bottom = 230)) },
            view.copy(items = view.items + view.items[2].copy(id = "n09")))) {
            val trial = visit()
            assertTrue(trial.options(bad).isEmpty())
            assertNull(trial.next(bad,listOf(down),remainingMs = 80_000))
            assertFalse(trial.verified())
        }
    }

    @Test fun rejectedOrMissingEvidenceRetiresTheProposalAndNeverRebindsIt() {
        val before = screen(0,1,count = 0)
        val after = screen(0,2,1,count = 0)
        for (invalid in listOf(before.copy(revision = 2),after.copy(revision = 1),after.copy(window = 9),
            after.copy(width = 400),after.copy(pkg = "other"), after.change("n04") { it.copy(text = "Zmiana") },
            after.change("n12") { it.copy(text = "Zmiana") },
            after.change("n17") { it.copy(box = it.box.copy(top = 319)) },
            after.change("n14") { it.copy(text = "Giewont") },after.change("n20") { it.copy(text = "Tarnica") })) {
            val trial = visit()
            assertEquals(down,trial.next(before,listOf(down),remainingMs = 80_000))
            assertFalse(trial.confirmed(before,invalid,down))
            assertFalse(trial.confirmed(before,after,down))
            assertNull(trial.next(after,listOf(down),remainingMs = 80_000))
            assertFalse(trial.verified())
        }
        val trial = visit()
        assertEquals(second,trial.next(screen(0,1),listOf(second),remainingMs = 80_000))
        assertTrue(trial.confirmed(screen(0,1),screen(1,2),second))
        assertNull(trial.next(screen(1,3),listOf(down),remainingMs = 80_000))
        assertFalse(trial.verified())
    }

    @Test fun shortListsAndNestedHeadingsRemainReadableWithoutInventingAnAction() {
        val short = screen(0,1,count = 0).let { it.copy(items = it.items.dropLast(6)) }
        val root = short.items.single { it.id == "n05" }.copy(box = Box60(0,0,360,600))
        val heading = short.items.first().copy(state = "parent=n05 heading")
        val index = short.copy(items = listOf(root,heading))
        for ((view,word) in listOf(short to "Tarnica", index to "Regiony")) {
            val trial = visit()
            assertTrue(trial.options(view).isEmpty())
            assertNull(trial.next(view,listOf(down,second),remainingMs = 80_000))
            assertTrue(trial.verified())
            val text = trial.summary()
            assertTrue(text,text.contains("częściow") && text.contains(word))
            assertFalse(text,text.contains("Wróciłam") || text.contains("przewinię"))
        }
    }

    @Test fun removedWrapperOrChangedStripBreaksEvidenceEvenWhenTitlesAndBoundsMatch() {
        fun wrap(view: View60): View60 {
            val wrapper = Item60("n07","","RelativeLayout","parent=n06",Box60(0,100,360,550),emptyList())
            return view.copy(items = view.items.map {
                if (it.state == "parent=n06") it.copy(state = "parent=n07") else it
            } + wrapper)
        }
        val firstList = wrap(screen(0,1,count = 0))
        val secondList = screen(0,2,1,count = 0)
        val trial = visit()
        assertEquals(down,trial.next(firstList,trial.options(firstList),remainingMs = 80_000))
        assertFalse(trial.confirmed(firstList,secondList,down))
        val tab = visit()
        val firstTab = screen(0,1)
        val nextTab = screen(2,2).let { view ->
            view.copy(items = view.items.map { item ->
                if (item.role == "Tab") item.copy(state = "parent=n07 ${item.state}".trim()) else item
            } + Item60("n07","","TabLayout","",Box60(0,0,360,50),emptyList()))
        }
        assertEquals(third,tab.next(firstTab,listOf(third),remainingMs = 80_000))
        assertFalse(tab.confirmed(firstTab,nextTab,third))
    }

    @Test fun optionsNeverRepeatAConfirmedScrollAndStopReleasesTheOnlyLiveView() {
        val before = screen(0,1,count = 0)
        val after = screen(0,2,1,count = 0)
        val trial = visit()
        assertEquals(down,trial.next(before,listOf(down),remainingMs = 80_000))
        assertTrue(trial.options(after).isEmpty())
        assertTrue(trial.confirmed(before,after,down))
        assertTrue(trial.options(after).isEmpty())
        trial.stop()
        assertNull(trial.next(after,listOf(down),remainingMs = 80_000))
        assertFalse(trial.verified())
        assertFalse(trial.confirmed(before,after,down))
    }

    @Test fun renamingRowsDoesNotChangeTheExistingLearningStore() {
        fun record(rows: List<String>): ByteArray {
            val before = screen(1,1,rows = rows)
            val after = screen(1,2,1,rows = rows)
            val visit = visit()
            val origin = screen(0,0)
            assertEquals(second,visit.next(origin,listOf(second),remainingMs = 80_000))
            assertTrue(visit.confirmed(origin,before,second))
            assertEquals(down,visit.next(before,listOf(down),remainingMs = 80_000))
            assertTrue(visit.confirmed(before,after,down))
            return Paths82.learn(byteArrayOf(),grant,before,down,after,true,"f".repeat(32),10)
        }
        val original = record(names)
        assertEquals(1,Paths82.count(original))
        assertArrayEquals(original,record(listOf("Wisła","Odra","Pilica","Warta","Bug")))
    }

    @Test fun finalActionBudgetIsReservedForTheActualSourceAndNeverRestoresANodeId() {
        fun page(selected: Int, step: Int) = View60(grant.pkg,9,step.toLong(),1400,600,List(14) { n ->
            Item60("n${20+step*20+n}","Widok "+('A'+n),"Tab",if (n == selected) "selected" else "",
                Box60(n*100,0,n*100+100,60),if (n == selected) emptyList() else listOf("click"),externalTab = true)
        })
        val visit = visit()
        var current = page(13,0)
        for (i in 0..10) {
            val chosen = checkNotNull(visit.next(current,visit.options(current),remainingMs = 80_000))
            val destination = if (i == 10) 13 else i
            assertEquals(Move60("click","n${20+i*20+destination}"),chosen)
            val after = page(destination,i+1)
            assertTrue(visit.confirmed(current,after,chosen))
            current = after
        }
        assertNull(visit.next(current,visit.options(current),remainingMs = 80_000))
        val report = visit.summary()
        assertTrue(report,report.contains("Wróciłam do karty Widok N") && report.contains("częściow"))
        assertTrue(report,report.contains("11 z 14"))
    }

    @Test fun aCoveredHeadingIsNotEvidenceAndAnUnprovedMovementNeverSpeaksTheSource() {
        val v = screen(0,1).let { it.copy(items = listOf(it.items.last(),it.items.last().copy(id = "n09",
            text = "Inny",state = ""))) }
        val trial = visit()
        assertNull(trial.next(v,emptyList(),remainingMs = 70_000))
        assertFalse(trial.verified())
        assertFalse(trial.summary().contains("Regiony"))
        val interrupted = visit()
        val initial = screen(0,1)
        assertEquals(second,interrupted.next(initial,listOf(second),remainingMs = 80_000))
        interrupted.stop()
        assertFalse(interrupted.confirmed(initial,screen(1,2),second))
        assertFalse(interrupted.verified())
        assertFalse(titles.any { it in interrupted.summary() })
    }

    @Test fun repeatedCategoryAboveTheUniqueRowHeadingIsPartOfTheEvidence() {
        fun page(offset: Int): View60 {
            val v = screen(0,1L + offset,offset,count = 0)
            return v.copy(items = v.items.map { item ->
                if (item.role != "TextView" || !item.state.startsWith("parent=")) item else {
                    val delta = if ("heading" in item.state) 50 else -50
                    item.copy(box = item.box.copy(top = item.box.top+delta,bottom = item.box.bottom+delta))
                }
            })
        }
        val before = page(0)
        val after = page(1)
        val visit = visit()
        assertEquals(down,visit.next(before,visit.options(before),remainingMs = 80_000))
        assertTrue(visit.confirmed(before,after,down))
        assertNull(visit.next(after,emptyList(),remainingMs = 70_000))
        assertTrue(visit.summary().contains("Skrzyczne"))
    }
}
