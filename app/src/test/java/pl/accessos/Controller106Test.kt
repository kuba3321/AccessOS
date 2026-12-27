package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Controller106Test {
    private val grant = Grant61("org.example.reference","test",12,"Katalog",Access61.NAV)
    private val view = View60(grant.pkg, 3, 5, 400, 190, emptyList())
    private val goal = "Co tutaj napisano?"
    private val read = Move60("read_local")
    private fun run()=Runtime60(12,control101=ControlProfile101.STANDARD){0L}

    @Test fun ocrRequestIsScopedToOneProposalAndCanNeverSupplyItsOwnAnswer() {
        val run=run()
        assertTrue(run.observe(view,grant))
        assertFalse(run.allows(view,read))
        assertFalse(run.offerLocal106(Access96.OWNER,view,goal){false})
        var consent=true
        assertTrue(run.offerLocal106(Access96.OWNER,view,goal){consent})
        assertFalse(run.allows(view.copy(revision=6),read))
        assertFalse(run.allows(view,read.copy(value="Dopisek")))
        assertTrue(run.allows(view,read))
        consent=false
        assertFalse(run.allows(view,read))
        run.stop()
        consent=true
        assertFalse(run.allows(view,read))
    }

    @Test fun onlyAnExplicitOwnerGrantCanNavigateMenusAndItCannotGrantWrites() {
        val menu=view.copy(items=listOf(
            Item60("n01","Kategorie","TextView","heading",Box60(0,0,320,32),emptyList()),
            Item60("n02","Kolory","View","",Box60(0,40,320,90),listOf("click"),browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4)),
            Item60("n03","Formy","View","",Box60(0,100,320,150),listOf("click"),browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,4))))
        val browse=Browse106(grant,true)
        assertTrue(browse.observe(menu))
        val click=Move60("click","n02")
        fun accept(b:Browse106?,m:Move60)=Controller106.decision(grant,menu,m,b,false)
        assertEquals(Decision60.DENY,accept(null,click))
        assertNotEquals(Decision60.DENY,accept(browse,click))
        for (m in listOf(Move60("back"),Move60("set_text","n02","tekst"),Move60("home"),Move60("toggle","n02"),click.copy(value="dopisek")))
            assertEquals(Decision60.DENY,accept(browse,m))
        browse.stop()
        assertEquals(Decision60.DENY,accept(browse,click))
    }
}
