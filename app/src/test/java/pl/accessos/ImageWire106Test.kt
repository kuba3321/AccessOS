package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ImageWire106Test {
    private val page=View60("org.example.canvas",2,4,400,200,emptyList())
    private val grant=Grant61(page.pkg,"signed",1,"Plansza",Access61.NAV)
    private val jpeg=byteArrayOf(-1,-40,-1,-39)
    private val image=Photo60(page,jpeg,Ground60.stamp(jpeg),1L,Ground60.stamp(byteArrayOf(4)))
    private val upload:()->Boolean={true}
    private fun offer(ops:Set<String>?,photo:Photo60?=null,local:Boolean=false,live:(()->Boolean)?=upload,
                      g:Grant61=grant,view:View60=page,charts:Boolean=true) =
        runCatching { Wire60.projected106("Odczytaj wskazanie.",view,g,photo,ops,local,live,charts) }.getOrNull()

    @Test fun explicitOwnerChoiceBindsTwoPermissionsToOnePassiveSurface() {
        val pair=linkedSetOf("read_local","vision")
        val leaf=Item60("n01","","ImageView","focused",Box60(20,40,360,180),emptyList())
        val picture=page.copy(items=listOf(leaf))
        assertEquals(pair.toList(),offer(pair,local=true))
        assertEquals(pair.toList(),offer(pair,local=true,view=picture))
        assertNull(offer(pair,local=true,live=null))
        assertNull(offer(pair,local=true,live={false}))
        assertNull(offer(pair,local=true,live={error("revoked")}))
        assertNull(offer(pair,local=false))
        assertNull(offer(pair,image,local=true))
        for(ops in listOf(emptySet(),setOf("read_local"),setOf("vision"),linkedSetOf("vision","read_local"),
            pair+"tap",pair+"done",pair+"read_chart"))assertNull(offer(ops,local=true))
        for(g in listOf(grant.copy(mode=Access61.READ),grant.copy(mode=Access61.VISUAL),
            grant.copy(network=true),grant.copy(autoTabs=true)))assertNull(offer(pair,local=true,g=g))
        val label=Item60("n02","Mapa","TextView","",Box60(20,10,160,30),emptyList())
        for(nodes in listOf(listOf(leaf,label),listOf(label),listOf(leaf.copy(text="Mapa")),
            listOf(leaf.copy(editable=true)),listOf(label.copy(role="EditText")),
            listOf(leaf.copy(ops=listOf("click"))),listOf(leaf.copy(state="interactive"))))
            assertNull(offer(pair,local=true,view=page.copy(items=nodes)))
        assertNull(offer(pair,local=true,view=page.copy(localOcrVeto=true)))
    }

    @Test fun eitherALocalReadOrASeparateOwnerImageNeverBoth() {
        val local=setOf("read_local")
        val vision=setOf("vision")
        assertEquals(local.toList(),offer(local,local=true,live=null))
        assertEquals(vision.toList(),offer(vision))
        assertNull(offer(local,local=true))
        assertNull(offer(local,local=true,live=null,photo=image))
        assertNull(offer(vision,live=null))
        assertNull(offer(vision,live={false}))
        assertNull(offer(vision,live={error("revoked")}))
        assertNull(offer(vision+local))
        assertNull(offer(vision,g=grant.copy(network=true)))
        assertNull(offer(vision,g=grant.copy(mode=Access61.VISUAL)))
        assertNull(offer(vision,g=grant.copy(autoTabs=true)))
        assertNull(offer(vision,view=page.copy(dialog=true)))
    }

    @Test fun onlyAReadMayFollowTheBoundAndUnchangedImage() {
        assertEquals(emptyList<String>(),offer(emptySet(),image))
        assertEquals(listOf("read_chart"),offer(setOf("read_chart"),image))
        assertNull(offer(setOf("read_chart"),image,charts=false))
        for(op in listOf("vision","tap","read_local","swipe_up","drag_slider","wait","click"))
            assertNull(op,offer(setOf(op),image))
        assertNull(offer(emptySet(),image.copy(view=page.copy(window=6))))
        assertNull(offer(emptySet(),image.copy(jpeg=byteArrayOf(0))))
        assertNull(offer(emptySet(),image,live={false}))
        assertNull(offer(null,image))
    }
}
