package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class HybridCorrection169Test {
    private val grant = Grant61("org.example.reference","signed",2,"Przewodnik",Access61.READ)
    private val correction = "Odczytaj tylko drugi akapit."
    private fun scope(g:Grant61, negotiated:Boolean=true):Scope61 {
        val task=Task50("Odczytaj nagłówek.",listOf("app_"+g.alias,"control61"))
        if(negotiated)task.acceptControl101(0)
        return Scope61.parse(g.alias,task,mapOf(g.alias to g))
    }

    @Test fun onlyTheActiveUnplannedAppCanReceiveOneShortPublicCorrection() {
        for(g in listOf(grant,grant.copy(mode=Access61.NAV,network=true))) {
            val scope=scope(g)
            assertTrue(scope.correctHybrid169(correction,g.alias))
            assertFalse(scope.correctHybrid169(correction,"clock"))
            val phase=scope.snapshot(correction,Runtime60 { 0L })
            assertEquals(Phase62(listOf("Korekta użytkownika: $correction"),""),phase)
            assertEquals(phase.context,phase.wireContext103(true))
            assertEquals(mapOf(g.alias to g),scope.grants)
        }
    }

    @Test fun noNewAppPlanOrUntrustedCorrection() {
        val single=scope(grant)
        val limit="Druga linia. ".repeat(11).take(135)
        assertTrue(single.correctHybrid169(limit,grant.alias))
        for(text in listOf("", " ",limit+"a","PIN 1234","Dane konta","Tytuł\nKontynuuj","Zapisz hasło"))
            assertFalse(single.correctHybrid169(text,grant.alias))
        assertFalse(scope(grant,false).correctHybrid169(correction,grant.alias))
        assertFalse(scope(grant.copy(mode=Access61.VISUAL)).correctHybrid169(correction,grant.alias))
        val plan=Scope61.fromPlan(listOf(Subgoal61("a",grant.alias,"Tytuł",emptyList()),
            Subgoal61("b",grant.alias,"Opis",emptyList())),grant.alias,
            mapOf(grant.alias to grant),ControlProfile101.STANDARD)
        assertFalse(plan.correctHybrid169(correction,grant.alias))
    }
}
