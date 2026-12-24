package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaExperienceTest {
    private val samples = MilaVoices.profiles.flatMap { (group, item) ->
        item.names.indices.map { MilaVoices.variantId(group, it + 1) }
    }

    @Test fun conversationAndAuditionsAreDisjointEvenBeforeCheckingTheServer() {
        val shelf = VoiceShelf(samples)
        assertEquals(listOf("elara", "hekate", "lira"), shelf.conversation)
        assertEquals(12, shelf.previewOnly.size)
        assertEquals(samples.toSet(), (shelf.conversation + shelf.previewOnly).toSet())
        assertTrue(shelf.conversation.intersect(shelf.previewOnly.toSet()).isEmpty())
    }

    @Test fun partialInstallDoesNotAdvertiseMissingSamples() {
        val shelf = VoiceShelf(listOf("luna", "hekate"))
        assertEquals(listOf("hekate"), shelf.conversation)
        assertEquals(listOf("luna"), shelf.previewOnly)
        assertTrue(VoiceShelf(emptyList()).conversation.isEmpty())
    }

    @Test fun spokenHelpFitsOneLocalUtteranceAndIncludesAStopAndRecovery() {
        assertTrue(MILA_GUIDE_SUMMARY.length in 1..160)
        assertTrue(MILA_GUIDE_SUMMARY.contains("STOP"))
        assertTrue(MILA_GUIDE_SUMMARY.contains("bez internetu"))
        assertTrue(MILA_GUIDE_SUMMARY.contains("Mów"))
    }

    @Test fun audioReactionIsLimitedToInputAndOutputStages() {
        for (caption in listOf("Słucham pytania", "Słucham lokalnie", "Odpowiadam")) {
            assertTrue(milaStage(caption).audio)
        }
        for (caption in listOf("Mikrofon wyłączony", "Analizuję", "Wykonuję", "Rozmowa przerwana", "")) {
            assertFalse(milaStage(caption).audio)
        }
        assertNotEquals(milaStage("Analizuję"), milaStage("Wykonuję"))
    }
}
