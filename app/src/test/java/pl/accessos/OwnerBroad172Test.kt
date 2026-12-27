package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Choice
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Scope

class OwnerBroad172Test {
    private val reader = Grant61("org.example.reference", "signed", 4, "Atlas", Access61.READ)
    private val image = setOf(Scope.HYBRID149, Scope.VOICE_IMAGE168)
    private val navigation = image + Scope.BROWSE + Scope.WEB_TABS165
    private val pair = Core80.fresh()
    private val namespace = Core80.fresh()

    @Test fun onlyExplicitCurrentBroadTermsCanOfferAVisualGesture() {
        for (future in listOf(false,true)) {
            val old = "$pair/$namespace/123/${if(future)1 else 0}"
            val plain = requireNotNull(Broad172.decode(old,pair,namespace))
            assertFalse(plain.gestures)
            assertEquals(old,plain.encode())
            assertEquals("OWNER172/$namespace/456|",plain.pin(456))
            val opted = plain.copy(gestures=true)
            assertEquals(opted,Broad172.decode(opted.encode(),pair,namespace))
            assertNotEquals(plain.pin(456),opted.pin(456))
            assertNotEquals(opted.pin(456),opted.pin(457))
            assertEquals(plain,opted.copy(gestures=false))
            for (bad in listOf(null,"$old/","$old/1","$old/173",opted.encode()+"/174"))
                assertNull(Broad172.decode(bad,pair,namespace))
            assertNull(Broad172.decode(opted.encode(),Core80.fresh(),namespace))
            assertNull(Broad172.decode(opted.encode(),pair,Core80.fresh()))
            assertNull(Broad172.decode(opted.encode(),null,namespace))
            assertNull(Broad172.decode(opted.encode(),pair,null))
        }
    }

    @Test fun staleReviewCannotChangeTheGestureChoiceOrRemoveAnException() {
        val handle = Any()
        fun review(gestures:Boolean,excluded:Boolean=false) = Broad172.Preview(
            if(excluded) emptyList() else listOf(reader),if(excluded) listOf(reader) else emptyList(),
            true,false,gestures,pair,namespace,setOf(reader.pkg),mapOf(reader.pkg to 456L),handle)
        assertTrue(review(true).matches(review(true)))
        assertFalse(review(false).matches(review(true)))
        assertFalse(review(true).matches(review(false)))
        assertFalse(review(true).matches(review(true,excluded=true)))
    }

    @Test fun broadGestureProposalNeverUpgradesAnIndividualOrLabPermit() {
        val app = reader.copy(mode=Access61.NAV)
        assertTrue(Owner106.broadGesture174(app))
        for (entry in listOf(reader,app.copy(network=true),app.copy(autoTabs=true),
                app.copy(mode=Access61.VISUAL),app.copy(assisted95=true),app.copy(publicOnly157=true),
                app.copy(pkg=Apps60.packages.getValue("clock"),label="Zegar"),app.copy(pkg="org.example.bank")))
            assertFalse(Owner106.broadGesture174(entry))
        val permit = Permit(app,namespace,requireNotNull(Owner106.broad172(reader)).scopes)
        for (legacy in listOf(Scope.GESTURE,Scope.TITLED_GESTURE,Scope.IMAGE)) {
            assertFalse(permit.allows(legacy,microphone=false))
            assertFalse(Owner106.compatible(app,permit.scopes+legacy,true))
        }
    }

    @Test fun compatibleLauncherEntriesGetOnlyTheReviewedNavigationScopes() {
        for (entry in listOf(reader, reader.copy(network = true))) {
            val choice = requireNotNull(Owner106.broad172(entry))
            assertEquals(Choice(Access61.NAV, scopes = navigation), choice)
            val app = entry.copy(mode = choice.mode)
            assertTrue(Owner106.compatible(app, choice.scopes, false))
            for (extra in Scope.entries - navigation)
                assertFalse(Owner106.compatible(app, choice.scopes + extra, true))
            assertFalse(Owner106.voiceChange168(emptySet(), choice.scopes, true))
            assertFalse(choice in Owner106.choices(entry, null, false, microphone = true, ownerMic168 = true))
        }
    }

    @Test fun limitedHostsStayReadOnlyAndTheSystemClockHasNoImageOrBrowseScope() {
        val host = reader.copy(network = true, publicOnly157 = true)
        assertEquals(Choice(Access61.READ, scopes = image), Owner106.broad172(host))
        assertFalse(Owner106.compatible(host.copy(mode = Access61.NAV), navigation, false))
        assertFalse(Owner106.compatible(host, navigation, false))
        val clock = reader.copy(pkg = Apps60.packages.getValue("clock"), label = "Zegar")
        assertEquals(Choice(Access61.NAV), Owner106.broad172(clock))
        assertNull(Owner106.broad172(clock.copy(network = true)))
    }

    @Test fun appChoiceAloneCannotStartAudioAuthorizeWritesOrImplyStandingConsent() {
        for (entry in listOf(reader, reader.copy(network = true), reader.copy(network = true, publicOnly157 = true))) {
            val choice = requireNotNull(Owner106.broad172(entry))
            val app = entry.copy(mode = choice.mode)
            val permit = Permit(app, namespace, choice.scopes)
            val raw = permit.record(pair)
            assertTrue(raw.startsWith("171.168|"))
            assertEquals(permit, Owner106.decode(app, namespace, pair, raw, false))
            assertNull(Owner106.decode(app, namespace, Core80.fresh(), raw, false))
            assertNull(Owner106.decode(app.copy(version = 5), namespace, pair, raw, false))
            assertTrue(permit.allows(Scope.HYBRID149, microphone = false))
            assertFalse(permit.allows(Scope.VOICE_IMAGE168, microphone = false, ownerMic168 = true))
            for (scope in choice.scopes) {
                assertFalse(permit.allows(scope, microphone = true, ownerMic168 = false))
                assertTrue(permit.allows(scope, microphone = true, ownerMic168 = true))
            }
            for (scope in Scope.entries - choice.scopes) {
                assertFalse(permit.allows(scope, microphone = false))
                assertFalse(permit.allows(scope, microphone = true, ownerMic168 = true))
            }
        }
    }

    @Test fun onlyCompatibleReadCandidatesCanEnterTheGroupReview() {
        for (invalid in listOf(reader.copy(mode = Access61.NAV), reader.copy(mode = Access61.VISUAL),
                reader.copy(autoTabs = true), reader.copy(assisted95 = true, network = true),
                reader.copy(publicOnly157 = true), reader.copy(signer = ""), reader.copy(version = -1),
                reader.copy(pkg = "org.example.bank"), reader.copy(label = "Hasło"),
                reader.copy(pkg = Apps60.packages.getValue("calendar"))))
            assertNull(Owner106.broad172(invalid))
    }
}
