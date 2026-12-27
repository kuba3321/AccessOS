package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerSurface133Test {
    private val grant=Grant61("org.example.draw","signed",1,"Rysunek",Access61.NAV)
    private val title=Item60("n01",grant.label,"TextView","",Box60(40,100,300,155),emptyList())
    private val source=View60(grant.pkg,3,7,720,1280,listOf(title))
    private val tap=Move60("tap",value="Fioletowa plama",box=Box60(80,490,320,620))

    @Test fun noCoordinatesInTheTitleBandAndNoPermissionFromTheCaption() {
        assertTrue(OwnerSurface133.eligible(grant,source))
        assertTrue(OwnerSurface133.permits(grant,source,tap))
        assertFalse(OwnerSurface133.permits(grant,source,tap.copy(box=Box60(510,130,670,239))))
        assertFalse(OwnerSurface133.permits(grant,source,tap.copy(box=Box60(80,319,320,620))))
        assertFalse(OwnerSurface133.permits(grant,source,Move60("click","n01")))
        assertFalse(OwnerSurface133.eligible(grant.copy(label="Pulpit"),source))
        assertFalse(OwnerSurface133.eligible(grant,source.copy(localOcrVeto=true)))
        assertFalse(OwnerSurface133.eligible(grant,source.copy(dialog=true)))
        assertFalse(OwnerSurface133.eligible(grant,source.copy(items=listOf(title,title.copy(id="n02")))))
    }

    @Test fun alteredOrInteractiveTitleIsNeverDiscardedAsDecoration() {
        for(bad in listOf(title.copy(role="Button"),title.copy(text="Zapisz"),title.copy(state="interactive"),
            title.copy(ops=listOf("click")),title.copy(box=title.box.copy(bottom=500)),
            title.copy(editorHint="Test"),title.copy(id="o01"),title.copy(pager105=true))) {
            assertFalse(OwnerSurface133.eligible(grant,source.copy(items=listOf(bad))))
        }
    }

    @Test fun repeatedTitleIsNotANewReading() {
        val after=source.copy(revision=8,items=listOf(title.copy(state="heading")))
        assertNull(LocalVision104.afterGesture(source,after,grant))
        assertNotNull(LocalVision104.afterGesture(source,
            after.copy(items=listOf(title.copy(text="Krajobraz",state="heading"))),grant))
    }
}
