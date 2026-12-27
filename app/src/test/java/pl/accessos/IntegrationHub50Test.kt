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

    @Test fun legacyContactOfferNeedsDailyConsentAndNeverSharesTheMailboxOffer() {
        val contacts = ready.copy(gmail = false, contactVoice = true)
        val grant = ContactVoice102.TOOL
        assertTrue(grant in contacts.offered)
        assertFalse(grant in contacts.copy(daily = false).offered)
        assertFalse(grant in contacts.copy(unlocked = false).offered)
        assertFalse(grant in contacts.copy(contactVoice = false).offered)
        assertFalse(grant in contacts.copy(gmail = true).offered)
        val mcp = contacts.copy(gmail = true, mcp100 = true, voice100 = true)
        assertTrue(Wire100.GMAIL in mcp.offered)
        assertFalse(grant in mcp.offered)
        assertTrue(grant in mcp.copy(voice100 = false).offered)
    }

    @Test fun negotiatedOfferKeepsOnlyIndependentlyApprovedLocalSources() {
        val both = ready.copy(control=false, mcp100=true, voice100=true, contactVoice=true, sharedReader103=true)
        assertEquals(listOf("notifications", "agenda", "gmail_mcp", "contact_lookup"), both.offered)
        assertEquals(listOf("notifications", "agenda", "gmail_mcp"), both.copy(contactVoice=false).offered)
        assertEquals(listOf("notifications", "agenda", "proposal", "contact_lookup"), both.copy(voice100=false).offered)
        assertFalse("contact_lookup" in both.copy(mcp100=false).offered)
        assertFalse("contact_lookup" in both.copy(sharedReader103=false).offered)
        assertTrue(both.copy(unlocked=false).offered.isEmpty())
        assertTrue(both.copy(daily=false).offered.isEmpty())
    }

    @Test fun clarificationCanReturnOnlyOriginalReadTypesForTheCurrentProtocol() {
        val tools=listOf("agenda","notifications","gmail_mcp","contact_lookup")
        val commands=listOf(MilaFrame("daily","mail|read|16|"), MilaFrame("daily","contact|lookup|0|Irena Lis"),
            MilaFrame("daily","notice|important"), MilaFrame("bundle","agenda.today,notifications.all"))
        for(command in commands) {
            assertTrue(MilaWire.afterQuestion103(command,tools,true,true,1))
            assertFalse(MilaWire.afterQuestion103(command,tools,true,false,1))
            assertFalse(MilaWire.afterQuestion103(command,tools,false,true,1))
            assertFalse(MilaWire.afterQuestion103(command,emptyList(),true,true,1))
        }
        assertTrue(MilaWire.afterQuestion103(MilaFrame("agenda_range"),tools,true,false,1))
        assertFalse(MilaWire.afterQuestion103(MilaFrame("daily","mail|draft|0|Treść"),tools,true,true,1))
        assertFalse(MilaWire.afterQuestion103(MilaFrame("daily","mail|read|1|"),listOf("gmail_read"),true,true,1))
        assertFalse(MilaWire.afterQuestion103(MilaFrame("navigate","clock"),tools,true,true,1))
        assertFalse(MilaWire.afterQuestion103(MilaFrame("ask"),tools,true,true,5))
    }

    @Test fun revokingTheContactDuringDisclosureOrTheLastPermissionReadBlocksUse() {
        val access=Epoch90()
        val approved=access.now()
        assertTrue(IntegrationHub50.contactCurrent103(approved){true})
        assertFalse(IntegrationHub50.contactCurrent103(approved,null))
        assertFalse(IntegrationHub50.contactCurrent103(approved){false})
        assertFalse(IntegrationHub50.contactCurrent103(approved){throw SecurityException()})
        assertFalse(IntegrationHub50.contactCurrent103(approved){access.advance();true})
        assertFalse(IntegrationHub50.contactCurrent103(approved){true})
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
