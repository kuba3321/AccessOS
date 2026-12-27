package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class WebFind176Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV, network = true)
    private val host = Item60("n01", "Mapa", "WebView", "", Box60(0,0,400,700), listOf("down"))
    private val group = Item60("n02", "Mapa", "GridView", "parent=n01", Box60(5,5,390,350), emptyList())
    private val first = Item60("n03", "Mapa wybrzeża", "TextView", "parent=n02", Box60(10,20,370,90), emptyList())
    private val second = Item60("n04", "Druga mapa", "View", "parent=n01", Box60(12,400,300,460), emptyList())
    private val outside = Item60("n05", "Mapa", "TextView", "", Box60(0,720,390,790), emptyList())
    private val view = View60(grant.pkg, 7, 12, 400, 800,
        listOf(host, group, first, second, outside), localOcrVeto = true)

    @Test fun passiveDocumentMayDescribeAnActionButCannotDispatchIt() {
        val paragraph=first.copy(text="The update is included in the installation guide.")
        val doc=view.copy(items=listOf(host,group,paragraph,second,outside))
        val browse=Browse106(grant,true,hybrid149=true,webScroll175={true})
        assertTrue(browse.observe(doc))
        val offer=browse.offer(doc,doc)
        assertEquals(paragraph,WebFind176.corroborate(grant,doc,offer,paragraph.text,paragraph.box))
        assertTrue(browse.allows(doc,Move60("done",paragraph.id)))
        val page=requireNotNull(BrowsePage106.read(grant,doc,hybrid149=true))
        assertFalse(page.readable(paragraph.id,terminal=false))
        assertFalse(browse.allows(doc,Move60("click",paragraph.id)))
        assertFalse(browse.allows(doc,Move60("down",paragraph.id)))
        assertNull(WebFind176.corroborate(grant,doc,offer,"update",paragraph.box))
        assertNull(WebFind176.matches(grant,doc,offer,"PIN 1234"))
    }

    @Test fun searchesOnlyCitableDescendantsAndKeepsAmbiguousResultsSeparate() {
        val hits = WebFind176.matches(grant, view, view, "Mapa")
        assertEquals(listOf("n03","n04"), hits)
        val browse = Browse106(grant, true, hybrid149 = true, webScroll175 = { false })
        assertTrue(browse.observe(view))
        for (id in requireNotNull(hits)) {
            assertTrue(browse.allows(view, Move60("done", id)))
            assertFalse(browse.allows(view, Move60("click", id)))
            assertNotNull(ScreenReading60.capture(view, id)?.read(view))
        }
        assertEquals(emptyList<String>(), WebFind176.matches(grant, view, view, "wybrzeża Druga"))
        assertEquals(emptyList<String>(), WebFind176.matches(grant, view, view, "Mapa.*"))
    }

    @Test fun certificationNeedsTheEntireUniqueLabelAndMatchingRegion() {
        assertEquals(first,WebFind176.corroborate(grant,view,view,first.text,first.box))
        assertNull(WebFind176.corroborate(grant,view,view,first.text,second.box))
        assertNull(WebFind176.corroborate(grant,view,view,"wybrzeża",first.box))
        assertNull(WebFind176.corroborate(grant,view,view.copy(items=listOf(second)),first.text,first.box))
    }

    @Test fun comparesLiteralPolishTextWithCanonicalAccentsAndSpaceVariants() {
        val query = "MAPA\u00a0 WYBRZEZ\u0307A"
        assertEquals(listOf("n03"), WebFind176.matches(grant.copy(mode = Access61.READ), view, view, query))
        assertEquals(emptyList<String>(), WebFind176.matches(grant, view, view, "Mapa wybrzeza"))
    }

    @Test fun omittedCitationsStayOmittedEvenWhenTheFullViewMatches() {
        val allowed = view.copy(items = listOf(second, host.copy(ops = emptyList())))
        assertEquals(listOf("n04"), WebFind176.matches(grant, view, allowed, "mapa"))
        assertEquals(emptyList<String>(), WebFind176.matches(grant, view, allowed, "wybrzeża"))
        val onlySource = view.copy(items = listOf(first))
        assertEquals(listOf("n03"), WebFind176.matches(grant, view, onlySource, "mapa"))
    }

    @Test fun documentAdmissionDoesNotOverrideEitherCitationVeto() {
        val repeated = first.copy(id = "n06")
        val blocked = second.copy(text = "Restore the original files")
        val page = view.copy(items = listOf(host, group, first, repeated, blocked))
        assertTrue(WebScroll175.target(page, host))
        assertNull(ScreenReading60.capture(page, first.id))
        assertFalse(requireNotNull(BrowsePage106.read(grant, page, hybrid149 = true)).readable(blocked.id))
        assertEquals(emptyList<String>(), WebFind176.matches(grant, page, page, "wybrzeża"))
        assertEquals(emptyList<String>(), WebFind176.matches(grant, page, page, "original"))
    }

    @Test fun rejectsChangedOrFabricatedOffers() {
        for (bad in listOf(
            view.copy(window = 9), view.copy(revision = 13), view.copy(pkg = "org.example.other"),
            view.copy(items = listOf(first, first)), view.copy(items = listOf(first.copy(id = "n09"))),
            view.copy(items = listOf(first.copy(text = "Mapa"))),
            view.copy(items = listOf(first.copy(state = "parent=n01"))),
            view.copy(items = listOf(first.copy(box = second.box))),
            view.copy(items = listOf(host.copy(ops = listOf("up")), first))
        )) assertNull(WebFind176.matches(grant, view, bad, "Mapa"))
    }

    @Test fun narrowedOfferCannotConcealAnUnsafeOriginal() {
        val allowed = view.copy(items = listOf(first))
        for (bad in listOf(second.copy(text = "Kod SMS"), second.copy(editable = true),
            second.copy(ops = listOf("click")), second.copy(role = "WebView"),
            second.copy(state = "parent=n99"), second.copy(role = "ocr"))) {
            assertNull(WebFind176.matches(grant, view.copy(items = listOf(host, group, first, bad)), allowed, "Mapa"))
        }
        for (bad in listOf(view.copy(dialog = true), view.copy(localOcrVeto = false),
            view.copy(omitted161 = listOf(first.box)), view.copy(revision = -1)))
            assertNull(WebFind176.matches(grant, bad, bad, "Mapa"))
    }

    @Test fun requiresPublicReadAccessAndAnExplicitUsablePhrase() {
        for (bad in listOf(grant.copy(signer = ""), grant.copy(pkg = "org.example.other"),
            grant.copy(assisted95 = true), grant.copy(mode = Access61.VISUAL)))
            assertNull(WebFind176.matches(bad, view, view, "Mapa"))
        for (bad in listOf("", " ", "\u202eMapa", "Kod SMS", "a".repeat(301)))
            assertNull(WebFind176.matches(grant, view, view, bad))
    }
}
