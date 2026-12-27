package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class FullGrant171Test {
    private val grant = Grant61("org.example.gallery","a",24,"Galeria",Access61.VISUAL)

    @Test fun previousImagePermissionCannotReleaseAnUnmaskedFrame() {
        assertNotEquals("VISUAL|" + grant.pin, grant.record171())
        assertNull(Registry61.recordMode171("VISUAL|" + grant.pin))
        assertEquals(Access61.VISUAL, Registry61.recordMode171(grant.record171()))
        assertNull(Registry61.recordMode171("VISUAL171"))
        assertNull(Registry61.recordMode171("VISUAL171|"))
    }

    @Test fun unrelatedModesKeepTheirEncoding() {
        for(mode in listOf(Access61.READ,Access61.NAV)) {
            val entry=grant.copy(mode=mode)
            assertEquals(mode.name+"|"+entry.pin,entry.record171())
            assertEquals(mode,Registry61.recordMode171(entry.record171()))
        }
    }
}
