package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerBroadSearch176Test {
    private val reader=Grant61("org.example.reference","signed",4,"Atlas",Access61.READ)
    private val pair=Core80.fresh()
    private val epoch=Core80.fresh()

    @Test fun noPriorReviewEnablesSearchEvenWithWebScrollAndGestures() {
        for (future in 0..1) for (extras in listOf("","/174","/175","/174/175")) {
            val raw="$pair/$epoch/123/$future$extras"
            val previous=requireNotNull(Broad172.decode(raw,pair,epoch))
            assertFalse(previous.search)
            assertEquals(raw,previous.encode())
            val opted=previous.copy(search=true)
            assertEquals(opted,Broad172.decode("$raw/176",pair,epoch))
            assertNotEquals(previous.pin(456),opted.pin(456))
            assertNotEquals(opted.pin(456),opted.pin(457))
            assertEquals(previous,opted.copy(search=false))
            assertNull(Broad172.decode(opted.encode(),Core80.fresh(),epoch))
            assertNull(Broad172.decode(opted.encode(),pair,Core80.fresh()))
            assertNull(Broad172.decode(opted.encode(),pair,null))
            for (bad in listOf("/176/176","/176/174","/176/175","/176/","/999"))
                assertNull(Broad172.decode(raw+bad,pair,epoch))
        }
    }

    @Test fun activatingSearchOrReinstatingAnExceptionAlwaysRequiresReview() {
        val handle=Any()
        val host=reader.copy(pkg="org.example.library",network=true)
        fun preview(search:Boolean)=Broad172.Preview(listOf(reader),listOf(host),true,false,false,
            pair,epoch,setOf(reader.pkg,host.pkg),mapOf(reader.pkg to 456L,host.pkg to 789L),handle,search=search)
        val excluded=setOf(host.pkg)
        val old=preview(false)
        val active=preview(true)
        assertFalse(old.matches(active))
        assertTrue(old.expands(active.options,excluded))
        assertFalse(active.expands(old.options,excluded))
        assertTrue(active.expands(active.options,emptySet()))
        assertTrue(active.expands(active.options.copy(future=true),excluded))
        assertTrue(active.expands(active.options.copy(gestures=true),excluded))
        assertTrue(active.expands(active.options.copy(webScroll=true),excluded))
    }

    @Test fun searchNeverGrantsGenericEditingOrUpgradesIndividualScopes() {
        for(network in listOf(false,true)) {
            val candidate=reader.copy(network=network)
            val app=candidate.copy(mode=Access61.NAV)
            val scopes=requireNotNull(Owner106.broad172(candidate)).scopes
            assertTrue(Owner106.Scope.BROWSE in scopes && Owner106.Scope.HYBRID149 in scopes)
            assertTrue(Owner106.broadSearch176(app))
            assertFalse(Owner106.compatible(app,scopes+Owner106.Scope.SEARCH152,true))
            assertFalse(Owner106.compatible(app,scopes+Owner106.Scope.EDIT,true))
            if(network)assertFalse(app.allows("set_text"))
            for (bad in listOf(candidate,app.copy(autoTabs=true),app.copy(mode=Access61.VISUAL),
                    app.copy(assisted95=true),app.copy(publicOnly157=true),app.copy(pkg="org.example.browser"),
                    app.copy(pkg=Apps60.packages.getValue("clock")),app.copy(label="Login")))
                assertFalse(Owner106.broadSearch176(bad))
        }
    }
}
