package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class BrowseSearch176Test {
    private val grant=Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,network=true)
    private val heading=Item60("n01","Szukaj w katalogu","TextView","heading",Box60(0,0,320,55),emptyList())
    private val field=Item60("n02","Szukaj","View","editable",Box60(10,80,330,136),
        listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
        editorHint="Szukaj",nativeSearch152=true)
    private val source=View60(grant.pkg,8,2,360,760,listOf(heading,field))
    private val offered=field.copy(ops=listOf("set_text"))
    private val available=source.copy(items=listOf(heading,offered))
    private val move=Move60("set_text",field.id,"drzewa")
    private val goal="Wyszukaj drzewa"
    private fun browse()=Browse106(grant,true,hybrid149=true)

    @Test fun onlyAnEmptyNativeSearchSlotSurvivesAndNeverAsAnImage() {
        for (g in listOf(grant,grant.copy(network=false))) {
            val run=Browse106(g,true,hybrid149=true)
            assertFalse(ImageGate104.eligible(Access96.OWNER,g,source,hybrid149=true))
            assertFalse(Mask62.whole171(source))
            assertTrue(Controller106.observeSearch176(g,source,run) { true })
            assertFalse(Controller106.permitsSearch176(g,source,move,run,goal))
            assertEquals(listOf(offered),Controller106.offerSearch176(g,source.copy(),available,run)?.items)
            assertTrue(Controller106.permitsSearch176(g,source,move,run,goal))
            assertFalse(Controller106.permitsSearch176(g,source,move.copy(value="krzewy"),run,goal))
            assertFalse(run.allows(source,Move60("click",field.id)))
            assertFalse(run.allows(source,Move60("wait")))
            run.stop()
            assertFalse(Controller106.permitsSearch176(g,source,move,run,goal))
        }
    }

    @Test fun noImplicitSearchThroughExistingNavigationOrPopulatedEditors() {
        for (run in listOf(null,Browse106(grant,true),Browse106(grant,false,true),
            Browse106(grant,true,true,actions159={0})))
            assertFalse(Controller106.observeSearch176(grant,source,run) { true })
        assertFalse(Controller106.observeSearch176(grant,source,browse()) { false })
        assertNull(Controller106.offerSearch176(grant,source,available,browse()))
        assertFalse(Controller106.observeSearch176(grant,source,browse()) { error("expired") })
        for (bad in listOf(
            source.copy(dialog=true),source.copy(items=listOf(heading,field.copy(nativeSearch152=false))),
            source.copy(items=listOf(heading,field.copy(editorText="treść",emptyEditor=false))),
            source.copy(items=listOf(heading,field,field.copy(id="n03"))),
            source.copy(items=listOf(heading.copy(role="WebView"),field)),
            source.copy(items=listOf(heading.copy(text="Logowanie"),field))
        )) assertFalse(Controller106.observeSearch176(grant,bad,browse()) { true })
    }

    @Test fun staleFreshReadOrRevocationRetiresTheOfferPermanently() {
        for (changed in listOf(null,source.copy(revision=3),source.copy(window=9),
            source.copy(items=listOf(heading.copy(text="Wynik"),field)),
            source.copy(items=listOf(heading,field.copy(state="editable focused"))))) {
            val run=browse()
            assertTrue(Controller106.observeSearch176(grant,source,run) { true })
            assertNull(Controller106.offerSearch176(grant,changed,available,run))
            assertNull(Controller106.offerSearch176(grant,source,available,run))
        }
        var live=true
        val run=browse()
        assertTrue(Controller106.observeSearch176(grant,source,run) { live })
        assertNotNull(Controller106.offerSearch176(grant,source,available,run))
        live=false
        assertFalse(Controller106.permitsSearch176(grant,source,move,run,goal))
        live=true
        assertFalse(Controller106.permitsSearch176(grant,source,move,run,goal))
    }

    @Test fun stableEarlierObservationCannotBeUsedAsASearchReceipt() {
        val first=source.copy(revision=1,items=listOf(heading.copy(text="Atlas")))
        val run=browse()
        assertTrue(run.observe(first))
        assertTrue(Controller106.observeSearch176(grant,source,run) { true })
        assertEquals(0,run.verifiedMoves)
        assertNotNull(Controller106.offerSearch176(grant,source,available,run))
        assertFalse(Controller106.permitsSearch176(grant,source.copy(revision=3),move,run,goal))
        assertFalse(Controller106.permitsSearch176(grant,source,move,run,goal))
    }

    @Test fun noRetryAfterAChangedProjectionAndNoSubstitutionForAPendingClick() {
        for (bad in listOf(available.copy(items=available.items.reversed()),
            available.copy(items=listOf(heading,offered.copy(ops=emptyList()))),
            available.copy(items=listOf(heading,offered.copy(text="Inna podpowiedź"))))) {
            val run=browse()
            assertTrue(Controller106.observeSearch176(grant,source,run) { true })
            assertNull(Controller106.offerSearch176(grant,source,bad,run))
            assertNull(Controller106.offerSearch176(grant,source,available,run))
        }
        val run=browse()
        val menu=source.copy(revision=1,items=listOf(heading.copy(text="Katalog"))+
            listOf("Drzewa","Kwiaty","Zwierzęta").mapIndexed { i,name ->
                Item60("n0"+(i+2),name,"View","",Box60(0,60+80*i,320,130+80*i),listOf("click"),
                    browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4))
            })
        assertTrue(run.observe(menu))
        assertTrue(run.accepted(menu,Move60("click","n02"),100))
        assertFalse(Controller106.observeSearch176(grant,source,run) { true })
        assertEquals(0,run.verifiedMoves)
    }
}
