package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PagerPolicy111Test {
    private val grant = Grant61("org.example.reference","signed",2,"Zbiór",Access61.NAV,autoTabs=true)
    private val pager = Item60("n01","","ViewPager","",Box60(0,0,320,350),listOf("right"),
        pager105=true,browse106=BrowseNode106(BrowseNode106.Kind.PAGER,1))
    private val child = Item60("n02","Katalog","TextView","parent=n01",Box60(20,30,260,90),
        listOf("click","down","right"),pager105=true)
    private val view = View60(grant.pkg,3,7,320,480,listOf(pager,child))
    private val next = Move60("right",pager.id)

    @Test fun pagerMovementRequiresCurrentNativeRootOfflineNavigationAndTabConsent() {
        assertEquals(Decision60.AUTO,Guard60.classify(pager,"right",grant,view))
        assertEquals(Decision60.AUTO,Guard60.classify(pager,"right",view=view))
        for (invalid in listOf(grant.copy(autoTabs=false),grant.copy(network=true),
            grant.copy(mode=Access61.READ),grant.copy(mode=Access61.VISUAL),grant.copy(pkg="org.other.app")))
            assertEquals(Decision60.DENY,Guard60.classify(pager,"right",invalid,view))
        for (bad in listOf(pager.copy(role="View"),pager.copy(pager105=false),
            pager.copy(ops=listOf("right","click")),pager.copy(ops=listOf("right","down"))))
            assertEquals(Decision60.DENY,Guard60.classify(bad,"right",grant,view.copy(items=listOf(bad,child))))
        assertEquals(Decision60.DENY,Guard60.classify(pager,"right",grant,
            view.copy(items=view.items+pager.copy(id="n03"))))
        for (op in child.ops) assertEquals(Decision60.DENY,Guard60.classify(child,op,grant,view))
        assertEquals(Decision60.DENY,Controller106.decision(grant,view,next,null,true,true))
    }

    @Test fun runtimeWithholdsChildActionsAndConsumesOnlyTheOfferedRootEdge() {
        val unbound = Runtime60 { 0L }
        assertTrue(unbound.observe(view))
        assertFalse(unbound.allows(view,next))
        assertTrue(unbound.available(view).items.all { it.ops.isEmpty() })
        val run = Runtime60 { 0L }
        assertTrue(run.observe(view,grant))
        val available = run.available(view)
        assertEquals(listOf("right"),available.items.first().ops)
        assertTrue(available.items.last().ops.isEmpty())
        assertTrue(run.allows(view,next))
        for (m in listOf(next.copy(op="left"),next.copy(id=child.id),next.copy(percent=10),
            Move60("click",child.id),Move60("down",child.id))) assertFalse(run.allows(view,m))
        run.sent(view,next)
        run.accepted(view,next)
        val again = view.copy(revision=8)
        assertTrue(run.observe(again,grant))
        assertFalse(run.allows(again,next))
    }
}
