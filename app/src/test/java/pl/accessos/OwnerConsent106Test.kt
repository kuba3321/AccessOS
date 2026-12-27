package pl.accessos

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class OwnerConsent106Test {
    private val openAI=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val old="https://oai-runtime103---mila-example.invalid"
    private val origin=OwnerConsent106.ORIGIN

    @Test fun onlyTheReviewedOriginCanOffer106() {
        assertTrue(OwnerConsent106.available(origin,openAI))
        assertFalse(OwnerConsent106.available(origin,Recipient70.standard))
        for(other in listOf("",origin+"/",origin.replace("oai-","untrusted-"),origin.replace("mila-","other-")))
            assertFalse(OwnerConsent106.available(other,openAI))
    }

    @Test fun pilot74UsesOneExactNoTrafficEndpointAndDoesNotInheritAnOlderOwner() {
        val fresh="https://oai-pilot74---mila-example.invalid"
        fun offered(type:String,url:String)=OwnerConsent106.reviewedOrigin170(type,url)
        assertEquals(fresh,offered("pilot",fresh))
        assertEquals(old,offered("pilot",old))
        for(url in listOf(fresh+"/",fresh.replace("pilot74","stageiv"),fresh.replace("74","75"),
            fresh.replace("mila-","else-"),fresh+"?p=1",fresh.replace("https:","http:")))
            assertNotEquals(url,offered("pilot",url))
        assertNotEquals(fresh,offered("release",fresh))
        assertNotEquals(fresh,offered("mobileQa",fresh))
        assertFalse(MilaEndpoint.trusted(old,fresh))
        assertFalse(MilaEndpoint.trusted(fresh,old))
    }

    @Test fun pilot75IsIsolatedFromPreviousApprovalsAndLookalikeAddresses() {
        val current="https://oai-stageclose---mila-example.invalid"
        fun offered(origin:String)=OwnerConsent106.reviewedOrigin170("pilot",origin)
        assertEquals(current,offered(current))
        assertFalse(MilaEndpoint.trusted(OwnerConsent106.PILOT74,current))
        assertFalse(MilaEndpoint.trusted(current,OwnerConsent106.PILOT74))
        for(url in listOf(current+"/",current.replace("stageclose","stageclose2"),current+"?trial=1",
            current.replace("https:","http:"),current.replace("mila-","else-")))assertNotEquals(url,offered(url))
        assertNotEquals(current,OwnerConsent106.reviewedOrigin170("release",current))
    }

    @Test fun profileHandlesAreBoundOnlyAfterAVaultReadAndCannotSurviveAWrite() {
        val grants=OwnerConsent106.Bindings()
        val handle=Any()
        assertFalse(grants.matches(handle,"A"))
        grants.bind(handle,"A")
        assertTrue(grants.matches(handle,"A"))
        assertFalse(grants.matches(Any(),"A"))
        assertFalse(grants.matches(handle,null))
        assertFalse(grants.matches(handle,"B"))
        grants.invalidate()
        assertFalse(grants.matches(handle,"A"))
        val next=Any()
        grants.bind(next,"A")
        assertFalse(grants.matches(handle,"A"))
        assertTrue(grants.matches(next,"A"))
        assertTrue(runCatching { grants.bind(Any(),"") }.isFailure)
    }

    @Test fun privateModeScreenLockHandoffOrLostIdentityEachBlockDisclosure() {
        fun valid(identity:Boolean=true,privateMode:Boolean=false,unlocked:Boolean=true,
                  interactive:Boolean=true,handoff:Boolean=false)=
            OwnerConsent106.live(identity,privateMode,unlocked,interactive,handoff)
        assertTrue(valid())
        assertFalse(valid(identity=false))
        assertFalse(valid(privateMode=true))
        assertFalse(valid(unlocked=false))
        assertFalse(valid(interactive=false))
        assertFalse(valid(handoff=true))
    }

    @Test fun theSpokenDisclosureSeparatesAudioFromSynthesisAndMentionsHowToStop() {
        for(stt in listOf(true,false))for(tts in listOf(true,false)){
            val text=OwnerConsent106.notice(stt,tts)
            assertEquals(stt,text.contains("Scribe"))
            assertEquals(tts,text.contains("Flash"))
            assertTrue(text.contains("OpenAI") && text.contains("Stop") && text.contains("Mów"))
            assertTrue(text.contains("publiczn") && text.contains("osobn"))
            assertTrue(text.contains("przełącznik") && text.contains("suwak"))
        }
    }

    @Test fun navigationAndCorrectionsNeedIndependentCurrentPermissions() {
        val off=OwnerConsent106.Navigation.OFF
        val commands=OwnerConsent106.Navigation.COMMANDS
        val corrections=OwnerConsent106.Navigation.CORRECTIONS
        assertEquals(off,OwnerConsent106.navigation(false,true,true,true))
        assertEquals(off,OwnerConsent106.navigation(true,false,true,true))
        assertEquals(off,OwnerConsent106.navigation(true,true,false,true))
        assertEquals(commands,OwnerConsent106.navigation(true,true,true,false))
        assertEquals(corrections,OwnerConsent106.navigation(true,true,true,true))
        assertTrue(runCatching { OwnerConsent106.notice(false,false,commands) }.isFailure)
        val basic=OwnerConsent106.notice(true,false,commands)
        val extended=OwnerConsent106.notice(true,false,corrections)
        for(text in listOf(basic,extended)) {
            assertTrue(text.contains("Scribe") && text.contains("OpenAI") && text.contains("obrazu"))
            assertTrue(text.contains("podczas sterowania",ignoreCase=true))
            assertTrue(text.contains("nie prześlę obrazu do chmury"))
            assertTrue(text.contains("STOP na pasku"))
            assertFalse(text.contains("Odczyt obrazu niedostępny"))
        }
        assertFalse(basic.contains("lokalnie"))
        assertTrue(extended.contains("lokalnie"))
        for(overlap in listOf(false,true)) {
            val review=OwnerConsent106.navigationConsent(overlap,"OpenAI")
            for(word in listOf("OpenAI","STOP","cof","sterowania"))assertTrue(word,review.contains(word))
            assertTrue(review.contains("nie prześlę obrazu do chmury"))
            assertTrue(review.contains("osobnej zgody"))
            assertEquals(overlap,review.contains("wznowienie"))
        }
    }

    @Test fun voiceListAndSelectionNeedTheirOwnCurrentPermissionEvenAfterScribeStarts() {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        val owner=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,scribe=true,processor=openAI,
            identityServer90=true,access96=Access96.OWNER,owner106=true,orchestration71=true)
        assertFalse(OwnerConsent106.remoteVoice(null){true})
        assertFalse(OwnerConsent106.remoteVoice(owner){true})
        val enabled=OwnerConsent106.withAudio(owner,externalVoice=true)
        assertTrue(OwnerConsent106.remoteVoice(enabled){it===enabled})
        assertFalse(OwnerConsent106.remoteVoice(enabled){false})
        assertFalse(OwnerConsent106.remoteVoice(enabled){error("lost permission")})
        val legacy=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),true)
        assertTrue(OwnerConsent106.remoteVoice(legacy){false})
    }

    @Test fun changingOneVoicePermissionCannotEnableTheOtherOrPromote105() {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        val lease=Epoch90()
        val old=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,processor=openAI,
            identityServer90=true,access96=Access96.OWNER)
        assertTrue(runCatching{OwnerConsent106.withAudio(old,scribe=true)}.isFailure)
        val owner=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,processor=openAI,
            identityServer90=true,identity90=lease.now(),access96=Access96.OWNER,owner106=true,orchestration71=true)
        val listening=OwnerConsent106.withAudio(owner,scribe=true)
        assertTrue(listening.scribe && !listening.externalVoice)
        val both=OwnerConsent106.withAudio(listening,externalVoice=true)
        assertTrue(both.scribe && both.externalVoice)
        val speech=OwnerConsent106.withAudio(both,scribe=false)
        assertTrue(!speech.scribe && speech.externalVoice && speech.owner106 && speech.orchestration71)
        assertFalse(speech.supports81 || speech.context93 || speech.paths82 || speech.offers103 || speech.integrations100)
        lease.advance()
        assertFalse(speech.identity90.current)
        assertTrue(runCatching{OwnerConsent106.withAudio(speech,scribe=true)}.isFailure)
    }
}
