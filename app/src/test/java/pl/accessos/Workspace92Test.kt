package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class Workspace92Test {
    @Test fun noSilentRestFallbackOrExtraScope() {
        val deadline=Instant.parse("2027-01-31T23:00:00Z")
        assertTrue(Workspace92.legacy(deadline.minusMillis(1)))
        assertFalse(Workspace92.legacy(deadline))
        assertFalse(Workspace92.onlyRead(listOf(Workspace92.READ,"mail.send")))
        val scope= listOf(Workspace92.READ)
        assertTrue(Workspace92.onlyRead(scope))
        val server=Workspace92.MCP
        assertNull(Workspace92.resolve(server,scope,false, "search"))
        assertNull(Workspace92.resolve(server,scope,true, "send"))
        assertNull(Workspace92.resolve(server+"/other",scope,true, "thread"))
        assertEquals("get_thread",Workspace92.resolve(server,scope,true,"thread"))
    }
}
