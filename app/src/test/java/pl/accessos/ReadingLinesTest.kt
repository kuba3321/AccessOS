package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ReadingLinesTest {
    private val grant = Grant61("org.example.reference","test",12,"Katalog",Access61.READ)
    private val card = Item60("n01","3\nWybrzeże\nSzlak pieszy", "View", "",
        Box60(30,200,600,700),listOf("click"))
    private val screen = View60(grant.pkg, 8, 23, 800, 1400, listOf(card))

    @Test fun lineRetainsCompleteParentEvidenceAndCannotCarryAnAction() {
        val view = ReadingLines.project(grant,screen)
        assertSame(card,view.items.first())
        val line = view.items.single { it.text=="Wybrzeże" }
        assertTrue(line.ops.isEmpty())
        assertFalse(Owner105.permits(grant,view,Move60("click",line.id)))
        assertTrue(Owner105.permits(grant,view,Move60("done",line.id)))
        val proof = checkNotNull(ScreenReading60.capture(view,line.id))
        assertEquals("Wybrzeże",proof.read(ReadingLines.project(grant,screen.copy(revision=29))))
        val changed = screen.copy(items=listOf(card.copy(text="3\nWybrzeże\nTrasa rowerowa")))
        assertNull(proof.read(ReadingLines.project(grant,changed)))
        assertTrue(view.items.drop(1).none { it.text=="3" })
    }

    @Test fun noProjectionAcrossPrivateOrActionSurfacesOrOutsideDisclosedText() {
        for(source in listOf(card.copy(editable=true),card.copy(state="masked"),card.copy(role="WebView"),
            card.copy(text="Wstęp\n"+"x".repeat(300)),card.copy(text="PIN\n123456"),card.copy(state="checked=true"),
            card.copy(text="Linia pojedyncza"))) {
            val view=screen.copy(items=listOf(source))
            assertSame(view,ReadingLines.project(grant,view))
        }
        assertSame(screen,ReadingLines.project(grant.copy(mode=Access61.NAV),screen))
        assertSame(screen,ReadingLines.project(grant.copy(network=true),screen))
        assertSame(screen,ReadingLines.project(grant.copy(pkg="org.other.app"),screen))
        val dialog=screen.copy(dialog=true)
        assertSame(dialog,ReadingLines.project(grant,dialog))
    }
}
