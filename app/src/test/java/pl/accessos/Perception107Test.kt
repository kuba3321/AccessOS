package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Perception107Test {
    private val grant=Grant61("org.example.canvas","pin",3,"Atlas",Access61.NAV)
    private val blank=View60(grant.pkg,3,7,640,480,emptyList())
    private val graphic=Item60("n01","","ImageView","",Box60(80,90,400,200),emptyList())
    private val task="Przeczytaj napis z obrazka."

    @Test fun initialCanvasMayBeReadLocallyButDoesNotAuthorizeNavigationOrTransfer() {
        for(v in listOf(blank,blank.copy(items=listOf(graphic)))) {
            val browse=Browse106(grant,true)
            val runtime=Runtime60 { 0L }
            assertTrue(runtime.observe(v,grant))
            var consent=true
            val local=runtime.offerLocal106(Access96.OWNER,v,task){consent}
            assertTrue(local)
            assertTrue(Controller106.observe(grant,v,browse,local,false))
            assertTrue(runtime.allows(v,Move60("read_local",v.items.singleOrNull()?.id.orEmpty())))
            assertFalse(runtime.allows(v,Move60("vision")))
            assertFalse(browse.allows(v,Move60("click","n01")))
            consent=false
            assertFalse(runtime.allows(v,Move60("read_local",v.items.singleOrNull()?.id.orEmpty())))
        }
    }

    @Test fun blankWindowNeverConfirmsAChangeOrOverridesRevocation() {
        fun start()=Browse106(grant,true)
        assertFalse(Controller106.observe(grant,blank,start(),false,false))
        assertFalse(Controller106.observe(grant,blank,start().apply { stop() },true,false))
        assertFalse(Controller106.observe(grant.copy(version=7),blank,start(),true,false))
        assertFalse(Controller106.observe(grant,blank.copy(dialog=true),start(),false,true))
        val page=blank.copy(items=listOf(graphic.copy(text="Katalog",role="TextView")))
        val browse=start()
        assertTrue(browse.observe(page))
        assertFalse(Controller106.observe(grant,blank.copy(revision=8),browse,false,true))
    }
}
