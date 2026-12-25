package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class IntegrationHub50Test {
    private val ready = IntegrationStatus50(
        unlocked = true, daily = true, control = true, build = "pilot", api = 33,
        navigation = true, signed = true, listenerAllowed = true, listenerConnected = true,
        calendarRead = true, calendarWrite = true, gmail = true,
        now = Instant.parse("2027-01-31T22:59:59.999Z")
    )

    @Test fun lockBlocksEvenAnExistingSessionAndDefaultIsClosed() {
        assertTrue(ready.copy(unlocked = false).offered.isEmpty())
        assertTrue(IntegrationStatus50().offered.isEmpty())
        assertTrue(IntegrationStatus50(unlocked = true).offered.isEmpty())
    }

    @Test fun controlHasAnIndependentConsentAndRequiresAllFourPrerequisites() {
        val only = ready.copy(daily = false)
        assertEquals(listOf("android_control"), only.offered)
        assertEquals(listOf("android_control"), only.copy(build = "mobileQa", api = 36).offered)
        for (invalid in listOf(
            only.copy(control = false), only.copy(build = "debug"), only.copy(build = "release"),
            only.copy(api = 32), only.copy(navigation = false), only.copy(signed = false)
        )) assertTrue(invalid.offered.isEmpty())
        assertEquals(listOf("notifications", "agenda", "proposal", "gmail_read"),
            ready.copy(control = false).offered)
    }

    @Test fun notificationsRequireBothPermissionAndLiveListener() {
        assertFalse("notifications" in ready.copy(listenerAllowed = false).offered)
        assertFalse("notifications" in ready.copy(listenerConnected = false).offered)
        assertTrue("notifications" in ready.offered)
    }

    @Test fun proposalsSurviveLossOfPermissionsWithoutExposingCalendarOrMail() {
        val only = ready.copy(control = false, listenerAllowed = false, calendarRead = false, gmail = false)
        assertEquals(listOf("proposal"), only.offered)
        assertEquals(listOf("agenda", "proposal"),
            only.copy(calendarRead = true, calendarWrite = false).offered)
        assertFalse("gmail_read" in ready.copy(gmail = false).offered)
    }

    @Test fun gmailCutoffIsWarsawMidnightAndLeavesManualSessionAlone() {
        assertTrue("gmail_read" in ready.offered)
        val later = ready.copy(now = Instant.parse("2027-01-31T23:00:00Z"))
        assertTrue(later.gmail)
        assertEquals(listOf("android_control", "notifications", "agenda", "proposal"), later.offered)
    }

    @Test fun threadUsesOnlyIndexAndDraftRequiresOwnText() {
        assertEquals("mail|thread|0|", mailRequest50("thread", "", "stara fraza"))
        assertEquals("mail|thread|5|", mailRequest50("thread", "5", ""))
        assertEquals("mail|read|0|", mailRequest50("read", "0", "inny tekst"))
        assertNull(mailRequest50("thread", "6", ""))
        assertNull(mailRequest50("draft", "2", " "))
        assertEquals("mail|draft|2|Dziękuję.", mailRequest50("draft", "2", " Dziękuję. "))
        assertEquals("mail|search|0|", mailRequest50("search", "", ""))
        assertEquals("mail|search|0|test@example.org", mailRequest50("search", "", "test@example.org"))
        assertNull(mailRequest50("search", "", "a|b"))
        assertNull(mailRequest50("find", "1", ""))
        for (mode in listOf("summary", "deadline", "compare")) assertNull(mailRequest50(mode, "1", ""))
    }

    private class Speaker : Voice {
        val queue = mutableListOf<String>()
        lateinit var finish: (Boolean) -> Unit
        override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
            queue += text
            finish = done
        }
        override fun stop() = Unit
    }

    @Test fun disclosureFinishesOnlyAfterEverySentence() {
        val speaker = Speaker()
        val done = mutableListOf<Boolean>()
        sayInfo50(speaker, "Pierwsze zdanie. Drugie zdanie.", { true }) { done += it }
        assertEquals(listOf("Pierwsze zdanie."), speaker.queue)
        speaker.finish(true)
        assertEquals(listOf("Pierwsze zdanie.", "Drugie zdanie."), speaker.queue)
        assertTrue(done.isEmpty())
        speaker.finish(true)
        assertEquals(listOf(true), done)
    }

    @Test fun failedOrLateSpeechDoesNotEnableConsent() {
        val speaker = Speaker()
        val done = mutableListOf<Boolean>()
        var active = true
        sayInfo50(speaker, "Zdanie. Następne.", { active }) { done += it }
        speaker.finish(false)
        assertEquals(listOf(false), done)
        assertEquals(1, speaker.queue.size)
        sayInfo50(speaker, "Zdanie.", { active }) { done += it }
        active = false
        speaker.finish(true)
        assertEquals(listOf(false), done)
    }

    @Test fun aSecondCallbackCannotTurnFailureIntoConsent() {
        val speaker = Speaker()
        val done = mutableListOf<Boolean>()
        sayInfo50(speaker, "Zasady.", { true }) { done += it }
        speaker.finish(false)
        speaker.finish(true)
        assertEquals(listOf(false), done)
    }

    @Test fun unavailableVoiceLeavesTheUserAbleToRetry() {
        val unavailable = object : Voice {
            override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) =
                throw IllegalStateException()
            override fun stop() = Unit
        }
        val done = mutableListOf<Boolean>()
        sayInfo50(unavailable, "Zasady.", { true }) { done += it }
        assertEquals(listOf(false), done)
    }
}
