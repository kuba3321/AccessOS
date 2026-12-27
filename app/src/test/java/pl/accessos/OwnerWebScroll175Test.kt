package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerWebScroll175Test {
    private val reader=Grant61("org.example.reference","signed",4,"Atlas",Access61.READ,network=true)
    private val nav=reader.copy(mode=Access61.NAV)
    private val pair=Core80.fresh()
    private val epoch=Core80.fresh()

    @Test fun previousReviewsAndGesturePinsNeverImplyWebScrolling() {
        for (future in listOf(false,true)) for (gestures in listOf(false,true)) {
            val old="$pair/$epoch/123/${if(future)1 else 0}"+if(gestures)"/174" else ""
            val previous=requireNotNull(Broad172.decode(old,pair,epoch))
            assertFalse(previous.webScroll)
            assertEquals(gestures,previous.gestures)
            assertEquals(old,previous.encode())
            val reviewed=previous.copy(webScroll=true)
            assertEquals(reviewed,Broad172.decode(reviewed.encode(),pair,epoch))
            assertNotEquals(previous.pin(456),reviewed.pin(456))
            assertNotEquals(reviewed.pin(456),reviewed.pin(457))
            assertEquals(previous,reviewed.copy(webScroll=false))
            assertNull(Broad172.decode(reviewed.encode(),Core80.fresh(),epoch))
            assertNull(Broad172.decode(reviewed.encode(),pair,Core80.fresh()))
            assertNull(Broad172.decode(reviewed.encode(),pair,null))
            for (bad in listOf("/175/175","/175/174","/174/175/","/999"))
                assertNull(Broad172.decode(old+bad,pair,epoch))
        }
    }

    @Test fun enablingWebScrollNeedsAnInformedCurrentReview() {
        val handle=Any()
        fun preview(web:Boolean)=Broad172.Preview(listOf(reader),emptyList(),true,false,false,
            pair,epoch,setOf(reader.pkg),mapOf(reader.pkg to 456L),handle,webScroll=web)
        val old=preview(false)
        val opted=preview(true)
        assertFalse(old.matches(opted))
        assertTrue(old.expands(opted.options,emptySet()))
        assertFalse(opted.expands(old.options,emptySet()))
        assertFalse(opted.expands(opted.options,setOf(reader.pkg)))
        assertTrue(opted.expands(opted.options.copy(gestures=true),emptySet()))
        assertTrue(opted.expands(opted.options.copy(future=true),emptySet()))
    }

    @Test fun onlyOrdinaryPublicNetworkNavigationIsEligible() {
        assertTrue(PublicAccess62.admit(reader.pkg,reader.label,setOf(PublicAccess62.INTERNET)))
        assertFalse(PublicAccess62.admit(reader.pkg,reader.label,
            setOf(PublicAccess62.INTERNET,"android.permission.GET_ACCOUNTS")))
        val choice=requireNotNull(Owner106.broad172(reader))
        assertEquals(Access61.NAV,choice.mode)
        assertTrue(Owner106.Scope.BROWSE in choice.scopes && Owner106.Scope.HYBRID149 in choice.scopes)
        assertTrue(Owner106.broadWebScroll175(nav))
        assertFalse(Owner106.broadGesture174(nav))
        for (denied in listOf(reader,nav.copy(network=false),nav.copy(autoTabs=true),
                nav.copy(assisted95=true),nav.copy(publicOnly157=true),nav.copy(mode=Access61.VISUAL),
                nav.copy(pkg="org.example.browser"),nav.copy(label="WebView"),nav.copy(label="Login"),
                nav.copy(pkg=Apps60.packages.getValue("clock"))))
            assertFalse(Owner106.broadWebScroll175(denied))
    }
}
