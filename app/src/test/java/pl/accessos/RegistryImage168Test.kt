package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Scope

class RegistryImage168Test {
    private val base = setOf(Scope.HYBRID149)
    private val voice = base + Scope.VOICE_IMAGE168

    @Test fun storingAnInactiveBaseDoesNotAlsoGrantVoice() {
        assertTrue(Registry61.imageChange168(emptySet(), base, owner = true, dev = false))
        assertFalse(Registry61.imageChange168(emptySet(), voice, owner = true, dev = false))
        assertTrue(Registry61.imageChange168(base, voice, owner = true, dev = false))
        assertFalse(Registry61.imageChange168(base, voice + Scope.BROWSE, owner = true, dev = false))
        assertFalse(Registry61.imageChange168(base, voice, owner = false, dev = false))
        assertFalse(Registry61.imageChange168(base, base + Scope.REPEAT155, owner = true, dev = false))
    }

    @Test fun devMicCannotAddImageOrVoiceAndNeverBlocksRemoval() {
        for (owner in listOf(false, true)) {
            assertFalse(Registry61.imageChange168(emptySet(), base, owner, dev = true))
            assertFalse(Registry61.imageChange168(base, voice, owner, dev = true))
            assertTrue(Registry61.imageChange168(voice, base, owner, dev = true))
            assertTrue(Registry61.imageChange168(voice, emptySet(), owner, dev = true))
            assertTrue(Registry61.imageChange168(voice, base, owner, dev = false))
        }
    }

    @Test fun publicOnlyPinStaysReadOnlyAndRequiresImageEvenWithVoice() {
        val g = Grant61("test.reader", "signer", 1, "Atlas", Access61.READ,
            network = true, publicOnly157 = true)
        assertTrue(Registry61.publicScope168(g, base))
        assertTrue(Registry61.publicScope168(g, voice))
        assertFalse(Registry61.publicScope168(g, setOf(Scope.VOICE_IMAGE168)))
        assertFalse(Registry61.publicScope168(g, voice + Scope.BROWSE))
        assertFalse(Registry61.publicScope168(g.copy(mode = Access61.NAV), voice))
        assertFalse(Registry61.publicScope168(g.copy(autoTabs = true), voice))
    }
}
