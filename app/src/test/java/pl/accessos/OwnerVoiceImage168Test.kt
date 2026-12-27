package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Choice
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Scope

class OwnerVoiceImage168Test {
    private val reader = Grant61("tools.atlas", "test", 1, "Atlas", Access61.READ)
    private val nav = reader.copy(mode = Access61.NAV)
    private val web = reader.copy(network = true, publicOnly157 = true)
    private val image = setOf(Scope.HYBRID149)
    private val voice = image + Scope.VOICE_IMAGE168
    private val ns = Core80.fresh()
    private val pair = Core80.fresh()

    @Test fun onlyASeparateReviewWithOwnerAudioCanAddVoiceToAnExistingImageGrant() {
        for (g in listOf(reader, reader.copy(network = true), web, nav, nav.copy(network = true))) {
            val base = Choice(g.mode, scopes = image)
            val both = Choice(g.mode, scopes = voice)
            val initial = Owner106.choices(g, null, false, microphone = true, ownerMic168 = true)
            assertTrue(initial.any { it.scopes == image })
            assertTrue(initial.none { Scope.VOICE_IMAGE168 in it.scopes })
            assertTrue(both in Owner106.choices(g, base, false, microphone = true, ownerMic168 = true))
            assertFalse(both in Owner106.choices(g, base, false, microphone = true))
            assertFalse(both in Owner106.choices(g, base, false))
            for (mic in listOf(true, false)) {
                assertTrue(base in Owner106.choices(g, both, false, mic))
                assertTrue(Owner106.voiceChange168(voice, image, mic))
            }
            assertTrue(both.action(base).startsWith("Włącz"))
            assertTrue(base.action(both).startsWith("Wyłącz"))
            val notice = both.notice("OpenAI", microphone = true, network = g.network)
            for (part in listOf("mikrofon", "ElevenLabs Scribe", "OpenAI", "zapyta", "STOP"))
                assertTrue(part, notice.contains(part, true))
            assertFalse(notice.contains("musi być wyłączony"))
        }
        assertTrue(Owner106.voiceChange168(image, voice, true))
        assertFalse(Owner106.voiceChange168(image, voice, false))
        assertFalse(Owner106.voiceChange168(emptySet(), voice, true))
        assertFalse(Owner106.voiceChange168(image, voice + Scope.BROWSE, true))
        assertFalse(Owner106.voiceChange168(image + Scope.REPEAT155, voice, true))
        assertFalse(Owner106.compatible(web.copy(mode = Access61.NAV), voice, false))
        assertFalse(Owner106.compatible(web, voice + Scope.BROWSE, false))
    }

    @Test fun noSilentUpgradeOrReuseWithAChangedPairOrAnotherMicrophone() {
        for (g in listOf(web, reader, nav)) {
            val old = Permit(g, ns, image)
            val permit = Permit(g, ns, voice)
            val record = permit.record(pair)
            assertTrue(record.startsWith("171.168|"))
            assertTrue(old.record(pair).startsWith("171.157|"))
            assertEquals(permit, Owner106.decode(g, ns, pair, record, false))
            for (prefix in listOf("106", "157", "165", "168", "171.157", "171.165"))
                assertNull(Owner106.decode(g, ns, pair, prefix + "|" + record.substringAfter('|'), true))
            assertNull(Owner106.decode(g, ns, Core80.fresh(), record, true))
            assertNull(Owner106.decode(g, Core80.fresh(), pair, record, true))
            assertFalse(old.allows(Scope.HYBRID149, true, true))
            assertFalse(permit.allows(Scope.HYBRID149, true, false))
            assertTrue(permit.allows(Scope.HYBRID149, false))
            assertFalse(permit.allows(Scope.VOICE_IMAGE168, false))
            for (scope in voice) assertTrue(permit.allows(scope, true, true))
        }
    }

    @Test fun pageTabsMustPrecedeVoiceAndAutomaticReuseIsIncompatible() {
        val tabs = image + Scope.BROWSE + Scope.WEB_TABS165
        val all = tabs + Scope.VOICE_IMAGE168
        assertTrue(Owner106.compatible(nav, all, false))
        assertTrue(Owner106.voiceChange168(tabs, all, true))
        assertFalse(Owner106.voiceChange168(voice + Scope.BROWSE, all, true))
        assertTrue(Owner106.voiceChange168(all, tabs, true))
        assertTrue(Owner106.voiceChange168(all, voice, false))
        assertFalse(Owner106.compatible(nav, setOf(Scope.VOICE_IMAGE168), true))
        for (other in listOf(Scope.REPEAT155, Scope.EDIT, Scope.GESTURE, Scope.IMAGE, Scope.VOICE_LOCAL))
            assertFalse(Owner106.compatible(nav, voice + other, true))
        assertFalse(Owner106.repeatChangeAllowed(voice, voice + Scope.REPEAT155, false))
        val active = Choice(Access61.NAV, scopes = all)
        val choices = Owner106.choices(nav, active, false, true, true)
        assertTrue(choices.any { it.scopes == tabs })
        assertTrue(choices.any { it.scopes == setOf(Scope.BROWSE) })
        assertTrue(choices.all { it.action(active).isNotBlank() })
    }
}
