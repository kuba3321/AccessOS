package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerCatalog167Test {
    private fun app(i:Int, label:String) = Grant61("tools.p$i","signed",1,label,Access61.READ)
    private fun catalog(vararg entries:Grant61) = entries.associateBy { it.alias }
    private val map = app(1,"Łódź – trasy")
    private val atlas = app(2,"Atlas")
    private val clock = Grant61(Apps60.packages.getValue("clock"),"signed",1,"Zegar",Access61.READ)

    @Test fun wholeNamesOnlyFromTheSuppliedCatalog() {
        val grants = catalog(map,atlas,clock)
        assertEquals(setOf(map.alias,"clock"),OwnerCatalog167.select(grants,
            "ZEGAR, Lodz trasy i ponownie Ło\u0301dź TRASY."))
        assertEquals(setOf(atlas.alias),OwnerCatalog167.select(grants,"„Atlas”."))
        for(goal in listOf("Atlasu","przedAtlas","Atlas2","Łódź","Zegarek","","Atlas\u200B"))
            assertNull(OwnerCatalog167.select(grants,goal))
        assertNull(OwnerCatalog167.select(grants-atlas.alias,"Atlas"))
    }

    @Test fun noLongestMatchOrTieBreaking() {
        val collision = catalog(map,app(3,"Lodz trasy"))
        assertNull(OwnerCatalog167.select(collision,"Łódź trasy"))
        assertEquals(collision.keys,OwnerCatalog167.pages(collision).flatten().toSet())
        assertNull(OwnerCatalog167.select(catalog(atlas,app(4,"Atlas drzew")),"Atlas drzew"))
        assertNull(OwnerCatalog167.select(catalog(app(5,"Park miejski"),app(6,"Miejski szlak")),
            "Park miejski szlak"))
    }

    @Test fun clarificationIsASingleCompleteName() {
        val longer = app(4,"Atlas drzew")
        val grants = catalog(atlas,longer,map)
        assertEquals(setOf(longer.alias),OwnerCatalog167.exact167(grants,"Atlas drzew"))
        assertEquals(setOf(map.alias),OwnerCatalog167.exact167(grants,"ŁÓDŹ trasy."))
        for(name in listOf("Otwórz Atlas","Atlas i Atlas drzew","Atlas Atlas","trasy",""))
            assertNull(OwnerCatalog167.exact167(grants,name))
        assertNull(OwnerCatalog167.exact167(catalog(map,app(3,"Lodz trasy")),"Łódź trasy"))
    }

    @Test fun invalidMetadataNeverProducesAPartialOffer() {
        for(grants in listOf(catalog(atlas)+("clock" to map), catalog(atlas,clock.copy(signer="")),
            catalog(atlas,map.copy(version=-1)),catalog(atlas,map.copy(mode=Access61.VISUAL)),
            catalog(atlas,map.copy(pkg=atlas.pkg)),catalog(atlas,map.copy(label="Mapa\u200E")))) {
            assertNull(OwnerCatalog167.select(grants,"Atlas"))
            assertTrue(OwnerCatalog167.pages(grants).isEmpty())
        }
    }

    @Test fun pagesRespectBothBudgetsAndNeverBecomeAnImplicitSelection() {
        for(entries in listOf((1..129).map { app(it,"A$it") },
            (1..28).map { app(it,"山".repeat(34)+it) })) {
            val grants = entries.associateBy { it.alias }
            val pages = OwnerCatalog167.pages(grants)
            assertTrue(pages.size>1)
            assertEquals(grants.keys.sorted(),pages.flatten().sorted())
            assertTrue(pages.all { page -> OwnerProtocol106.apps(page.map { "app_$it" }) })
            assertEquals(pages,OwnerCatalog167.pages(entries.reversed().associateBy { it.alias }))
            assertNull(OwnerCatalog167.select(grants,entries.joinToString(" ") { it.label }))
            val chosen = pages.map { grants.getValue(it.first()) }
            assertEquals(chosen.map { it.alias }.toSet(),
                OwnerCatalog167.select(grants,chosen.joinToString(" i ") { it.label }))
        }
    }
}
