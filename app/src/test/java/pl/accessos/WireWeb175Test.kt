package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class WireWeb175Test {
    private val grant=Grant61("org.example.reference","signed",2,"Przewodnik",Access61.NAV,network=true)
    private val host=Item60("n01","","WebView","",Box60(0,0,400,700),listOf("down"))
    private val label=Item60("n02","Pogoda","TextView","parent=n01",Box60(10,20,110,80),emptyList())
    private val page=View60(grant.pkg,4,9,400,700,listOf(host,label),localOcrVeto=true)

    @Test fun theSameLiveCheckBindsTheOfferAndResponseToTheOriginalDirection() {
        var current=true
        val live={current}
        assertTrue(Wire60.nativeAction149(host,"down",grant,page,live))
        assertFalse(Wire60.nativeAction149(host,"up",grant,page,live))
        assertFalse(Wire60.nativeAction149(host.copy(ops=listOf("up")),"up",grant,page,live))
        assertFalse(Wire60.nativeAction149(label,"down",grant,page,live))
        for(op in listOf("click","set_text","tap","left","right","swipe_down"))
            assertFalse(Wire60.nativeAction149(host,op,grant,page,live))
        current=false
        assertFalse(Wire60.nativeAction149(host,"down",grant,page,live))
        assertFalse(Wire60.nativeAction149(host,"down",grant,page))
        assertFalse(Wire60.nativeAction149(host,"down",grant,page){ error("access lost") })
    }

    @Test fun aGrantOrAnUntrustedTreeCannotSupplyTheMissingAuthority() {
        for(g in listOf(grant.copy(mode=Access61.READ),grant.copy(mode=Access61.VISUAL),
                grant.copy(pkg="org.example.other"),grant.copy(assisted95=true),grant.copy(publicOnly157=true),
                grant.copy(label="WebView Reader")))
            assertFalse(Wire60.nativeAction149(host,"down",g,page){true})
        for(other in listOf(label.copy(role="Tab"),label.copy(ops=listOf("click")),
                label.copy(role="EditText",editable=true),label.copy(text="Kod PIN"),
                label.copy(role="WebView"),label.copy(state="masked"))) {
            val invalid=page.copy(items=listOf(host,other))
            assertFalse(Wire60.nativeAction149(host,"down",grant,invalid){true})
        }
    }

    @Test fun theProjectedScrollHostIsUniqueAndItsSiblingsArePassive() {
        for(ops in listOf(listOf("up"),listOf("down"),listOf("up","down")))
            assertTrue(OwnerProtocol106.webProjection175(listOf(host.copy(ops=ops),label)))
        for(ops in listOf(listOf("click"),listOf("up","up"),listOf("down","up"),listOf("up","left")))
            assertFalse(OwnerProtocol106.webProjection175(listOf(host.copy(ops=ops),label)))
        for(bad in listOf(host.copy(role="CustomWebView"),host.copy(state="parent=n02"),
                host.copy(state="focused"),host.copy(ops=emptyList())))
            assertFalse(OwnerProtocol106.webProjection175(listOf(bad,label)))
        for(bad in listOf(label.copy(role="Tab"),label.copy(ops=listOf("click")),
                label.copy(role="WebView"),label.copy(role="EditText"),label.copy(state="editable")))
            assertFalse(OwnerProtocol106.webProjection175(listOf(host,bad)))
    }
}
