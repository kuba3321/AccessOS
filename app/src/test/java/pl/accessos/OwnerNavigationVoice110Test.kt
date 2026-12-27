package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class OwnerNavigationVoice110Test {
    private val pair = "ab".repeat(16)

    @Test fun noLegacyVoiceFlagOrForeignPairCanEnableOwnerAudio() {
        val full = OwnerAudio110.OVERLAP.record(pair)
        assertEquals(OwnerAudio110.OVERLAP, OwnerAudio110.read(pair,full))
        for (invalid in listOf(null, "true", "voice", "overlap63", pair, " $full", "$full|other"))
            assertEquals(OwnerAudio110.OFF, OwnerAudio110.read(pair,invalid))
        for (other in listOf(null, "", "ab", "cd".repeat(16)))
            assertEquals(OwnerAudio110.OFF, OwnerAudio110.read(other,full))
        assertEquals(OwnerAudio110.OFF, OwnerAudio110.read("broken", "110|broken|MIC"))
        assertNull(OwnerAudio110.OFF.record(pair))
    }

    @Test fun overlapRequiresAnExistingMicGrantAndCannotSurviveItsRevocation() {
        val off = OwnerAudio110.OFF
        assertNull(off.change(overlap = true, on = true))
        val mic = requireNotNull(off.change(overlap = false, on = true))
        assertEquals(OwnerAudio110.MIC, OwnerAudio110.read(pair,mic.record(pair)))
        val both = requireNotNull(mic.change(overlap = true, on = true))
        assertEquals(OwnerAudio110.OVERLAP,both)
        assertEquals(mic,both.change(overlap = true, on = false))
        val revoked = requireNotNull(both.change(overlap = false, on = false))
        assertEquals(off,revoked)
        assertEquals(mic,revoked.change(overlap = false, on = true))
        assertEquals(off,off.change(overlap = true, on = false))
    }
}
