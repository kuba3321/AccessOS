package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BroadSelection172Test {
    private val known = setOf("tools.old", "tools.excluded", "tools.incompatible")
    private val atlas = Grant61("tools.atlas","signed",1,"Atlas",Access61.READ)

    @Test fun noImplicitOptInOrRecoveryFromAMissingBaseline() {
        assertTrue(BroadSelection172.select(known,listOf(atlas),emptySet(),false).isEmpty())
        assertTrue(BroadSelection172.select(emptySet(),listOf(atlas),emptySet(),true).isEmpty())
        assertTrue(BroadSelection172.select(setOf(" "),listOf(atlas),emptySet(),true).isEmpty())
        assertTrue(BroadSelection172.select(known + atlas.pkg,listOf(atlas),emptySet(),true).isEmpty())
    }

    @Test fun returningFromAnUninstallIsNotNewAndDiscoveryDoesNotChooseOneWinner() {
        val fresh = listOf(atlas,atlas.copy(pkg="tools.trails",label="Trasy"))
        assertEquals(fresh,BroadSelection172.select(known,fresh,emptySet(),true))
        val reviewed = known + fresh.map { it.pkg }
        assertTrue(BroadSelection172.select(reviewed,emptyList(),emptySet(),true).isEmpty())
        assertTrue(BroadSelection172.select(reviewed,fresh,emptySet(),true).isEmpty())
    }

    @Test fun changedMetadataNeverReopensAnEarlierDecision() {
        val occupied = setOf("tools.paused", "tools.manual")
        val changed = (known + occupied).mapIndexed { i,pkg ->
            atlas.copy(pkg=pkg,signer="replacement",version=9,label="Mapa $i")
        }
        val result = BroadSelection172.select(known,changed + atlas,occupied,true)
        assertSame(atlas,result.single())
        assertEquals(Access61.READ,result.single().mode)
    }

    @Test fun ambiguityIsCheckedBeforeIgnoringKnownOccupiedOrIneligibleEntries() {
        val duplicate = atlas.copy(pkg="tools.other",label="Át-las")
        for (conflict in listOf(
            atlas, atlas.copy(version=2,label="Mapy"), duplicate,
            duplicate.copy(pkg="tools.old"), duplicate.copy(pkg="tools.manual"),
            duplicate.copy(mode=Access61.VISUAL)
        )) {
            val other = atlas.copy(pkg="tools.trails",label="Trasy")
            for (installed in listOf(listOf(conflict,other,atlas),listOf(atlas,other,conflict)))
                assertEquals(listOf(other),BroadSelection172.select(known,installed,setOf("tools.manual"),true))
        }
    }

    @Test fun onlyIntactDiscoveryRecordsAreCandidates() {
        for (g in listOf(
            atlas.copy(mode=Access61.NAV), atlas.copy(mode=Access61.VISUAL),
            atlas.copy(autoTabs=true), atlas.copy(assisted95=true), atlas.copy(version=-1),
            atlas.copy(signer=""), atlas.copy(signer="bad/pin"), atlas.copy(label="Atlas "),
            atlas.copy(pkg="tools.bank")
        )) assertTrue(BroadSelection172.select(known,listOf(g),emptySet(),true).isEmpty())
    }
}
