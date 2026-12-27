package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Scope
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Choice

class Owner106Test {
    private val app=Grant61("org.example.reference","test",12,"Katalog",Access61.NAV)
    private val clock=app.copy(pkg=Apps60.packages.getValue("clock"),label="Zegar")
    private val ns=Core80.fresh()
    private val pair=Core80.fresh()

    @Test fun imageReadIsAnIndividualChoiceAndNeverImpliedByReadOrNavigation() {
        val read=Choice(Access61.READ)
        val nav=Choice(Access61.NAV)
        val ocr=read.copy(scopes=setOf(Scope.LOCAL_READ))
        val picture=read.copy(scopes=setOf(Scope.HYBRID149))
        for (qa in listOf(false,true)) {
            assertEquals(listOf(read,picture,nav),Owner106.choices(app,null,qa))
            assertEquals(listOf(read,nav),Owner106.choices(app,null,qa,microphone=true))
            assertEquals(listOf(read,nav),Owner106.choices(clock,null,qa))
        }
        assertEquals(listOf(nav),Owner106.choices(clock,read,true))
        assertEquals(listOf(read),Owner106.choices(clock,nav,true))
        assertEquals(setOf(nav,ocr,picture),Owner106.choices(app,read,false).toSet())
        val combined=nav.copy(scopes=setOf(Scope.BROWSE,Scope.EDIT))
        val proposed=Owner106.choices(app,combined,false)
        assertTrue(proposed.containsAll(listOf(read,combined.copy(autoTabs=true),
            nav.copy(scopes=setOf(Scope.BROWSE)),nav.copy(scopes=setOf(Scope.EDIT)),
            combined.copy(scopes=combined.scopes+Scope.LOCAL_READ))))
        assertTrue(proposed.none { Scope.IMAGE in it.scopes })
        assertTrue(Owner106.choices(app,combined,true).any { it.scopes==combined.scopes+Scope.IMAGE })
        assertTrue(Owner106.choices(app,nav.copy(autoTabs=true),true).none {
            Scope.IMAGE in it.scopes || Scope.HYBRID149 in it.scopes || Scope.LOCAL_READ in it.scopes })
        assertTrue(Owner106.choices(app.copy(network=true,autoTabs=true),null,true).isEmpty())
    }

    @Test fun theSpokenReviewNamesExactlyTheSelectedCapabilitiesAndTheirRecipient() {
        val grant=Choice(Access61.NAV,scopes=setOf(Scope.EDIT,Scope.LOCAL_READ))
        val text=grant.notice("OpenAI")
        assertTrue(text.contains("OpenAI"))
        assertTrue(text.contains("wpis",ignoreCase=true))
        assertTrue(text.contains("na telefonie"))
        assertFalse(text.contains("prześle obraz"))
        assertFalse(text.contains("menu"))
        val full=Choice(Access61.NAV,scopes=setOf(Scope.BROWSE,Scope.IMAGE)).notice("OpenAI")
        assertTrue(full.contains("menu"))
        assertTrue(full.contains("prześle obraz"))
        assertTrue(full.contains("STOP"))
    }

    @Test fun controlsNeedTheirOwnNavChoiceAndCanBeRemovedWithoutChangingOtherPermissions() {
        val before=Choice(Access61.NAV,scopes=setOf(Scope.BROWSE,Scope.EDIT))
        val enabled=before.copy(scopes=before.scopes+Scope.CONTROLS)
        val choices=Owner106.choices(app,before,false)
        assertEquals(listOf(enabled),choices.filter { Scope.CONTROLS in it.scopes })
        assertTrue(enabled.action(before).startsWith("Włącz "))
        assertTrue(before.action(enabled).startsWith("Wyłącz "))
        val subsequent=Owner106.choices(app,enabled,false)
        assertTrue(before in subsequent)
        assertFalse(Scope.CONTROLS in subsequent.single { it.mode==Access61.READ }.scopes)
        assertTrue(Owner106.choices(app,Choice(Access61.READ),true).none { Scope.CONTROLS in it.scopes })
        for(rejected in listOf(clock,app.copy(mode=Access61.READ),app.copy(mode=Access61.VISUAL),
            app.copy(network=true),app.copy(assisted95=true),app.copy(pkg="org.example.sejf"))) {
            assertFalse(Owner106.compatible(rejected,setOf(Scope.CONTROLS),true))
        }
        val disclosure=enabled.notice("OpenAI")
        for(part in listOf("OpenAI","przełącznik","suwak","każd","potwierd","cof","STOP"))
            assertTrue(part,disclosure.contains(part,ignoreCase=true))
        assertFalse(before.notice("OpenAI").contains("suwak"))
    }

    @Test fun anExistingGrantNeverAcquiresControlsAndRevocationInvalidatesTheVisit() {
        val old="106|$pair|$ns|BROWSE,EDIT|NAV|"+app.pin
        val original=checkNotNull(Owner106.decode(app,ns,pair,old,false))
        assertEquals(setOf(Scope.BROWSE,Scope.EDIT),original.scopes)
        val controls=original.copy(scopes=original.scopes+Scope.CONTROLS)
        val user=Any()
        val connection=Any()
        val grants=mapOf(app.alias to controls)
        val visit=Owner106.Visit(user,grants,connection)
        val task=visit.create("Zmień wskazanie.")
        assertTrue(visit.valid(user,task,grants,connection))
        assertFalse(visit.valid(user,task,mapOf(app.alias to original),connection))
        assertFalse(visit.valid(user,task,mapOf(app.alias to controls.copy(namespace=Core80.fresh())),connection))
    }

    @Test fun noSilentReplacementOfA105PairingOrBroadVisualGrant() {
        assertTrue(Owner106.eligible(app))
        assertTrue(Owner106.eligible(clock))
        assertFalse(Owner105.eligible(clock))
        assertFalse(Access96.OWNER.permits(clock))
        for (invalid in listOf(app.copy(network=true,autoTabs=true),app.copy(assisted95=true),app.copy(version=-1),
            app.copy(signer=""),app.copy(pkg="com.android.calendar"),app.copy(pkg="org.example.sejf"),
            app.copy(mode=Access61.VISUAL),app.copy(mode=Access61.READ,autoTabs=true),
            clock.copy(autoTabs=true),clock.copy(network=true))) assertFalse(Owner106.eligible(invalid))
        for (record in listOf(null,"",app.mode.name+"|"+app.pin,"105|"+ns))
            assertNull(Owner106.decode(app,ns,pair,record,true))
    }

    @Test fun aPinnedRoleStillNeedsAPublicLabelAndARealPackage() {
        for (invalid in listOf(clock.copy(label=""),clock.copy(label="Zegar\nOtwórz"),
            clock.copy(label="Zapisz"),app.copy(pkg=""),app.copy(label="Wykonaj"),
            app.copy(pkg="org.example.non app"))) assertFalse(Owner106.eligible(invalid))
    }

    @Test fun aReconnectedServiceCannotFinishAnEarlierTask() {
        val own=Any()
        val connection=Any()
        val grants=mapOf(app.alias to Permit(app,ns,emptySet()))
        val visit=Owner106.Visit(own,grants,connection)
        val task=visit.create("Odczytaj publiczne dane.")
        assertTrue(visit.valid(own,task,grants,connection))
        assertFalse(visit.valid(own,task,grants,null))
        assertFalse(visit.valid(own,task,grants,Any()))
    }

    @Test fun voiceLocalIsASeparateReversibleChoiceOnlyAfterLocalRead() {
        for(mode in listOf(Access61.READ,Access61.NAV)) {
            val base=Choice(mode)
            val local=base.copy(scopes=setOf(Scope.LOCAL_READ))
            val voice=local.copy(scopes=local.scopes+Scope.VOICE_LOCAL)
            assertFalse(Owner106.choices(app,base,true).any { Scope.VOICE_LOCAL in it.scopes })
            assertEquals(listOf(voice),Owner106.choices(app,local,false).filter { Scope.VOICE_LOCAL in it.scopes })
            val choices=Owner106.choices(app,voice,true)
            assertTrue(local in choices && base in choices)
            assertFalse(choices.any { it.autoTabs || Scope.IMAGE in it.scopes })
            assertTrue(voice.action(local).startsWith("Włącz pytanie głosowe"))
            assertTrue(local.action(voice).startsWith("Wyłącz pytanie głosowe"))
            assertTrue(base.action(voice).contains("odczyt napisu i pytanie głosowe"))
            assertFalse(local.summary().contains("głosowe"))
            assertTrue(local.notice("OpenAI",microphone=true).contains("wyłącz mikrofon w ustawieniach"))
            val notice=voice.notice("OpenAI",microphone=true)
            assertFalse(notice.contains("wyłącz mikrofon w ustawieniach"))
            for(part in listOf("głosowo","jeden odczyt","wyłączy mikrofon przed analizą",
                "Obraz i odczyt zostaną na telefonie","nowej rozmowy","STOP na pasku"))
                assertTrue(part,notice.contains(part))
        }
        val image=Choice(Access61.NAV,scopes=setOf(Scope.LOCAL_READ,Scope.IMAGE))
        assertTrue(Owner106.choices(app,image,true).none { Scope.VOICE_LOCAL in it.scopes })
        assertTrue(image.notice("OpenAI",microphone=true).contains(OwnerConsent106.NO_IMAGE))
    }

    @Test fun existingLocalReadNeverIncludesVoiceAndRevocationInvalidatesTheVisit() {
        val record="106|$pair|$ns|LOCAL_READ|NAV|"+app.pin
        val old=checkNotNull(Owner106.decode(app,ns,pair,record,false))
        assertEquals(setOf(Scope.LOCAL_READ),old.scopes)
        assertEquals(record,old.record(pair))
        val scopes=old.scopes+Scope.VOICE_LOCAL
        val enabled=old.copy(scopes=scopes)
        assertEquals(enabled,Owner106.decode(app,ns,pair,enabled.record(pair),false))
        for(invalid in listOf(setOf(Scope.VOICE_LOCAL),scopes+Scope.IMAGE)) {
            assertNull(Owner106.decode(app,ns,pair,old.copy(scopes=invalid).record(pair),true))
        }
        for(invalid in listOf(clock,app.copy(autoTabs=true),app.copy(network=true),
            app.copy(assisted95=true),app.copy(pkg="org.example.sejf"),app.copy(mode=Access61.VISUAL)))
            assertFalse(Owner106.compatible(invalid,scopes,true))
        val user=Any()
        val connection=Any()
        val visit=Owner106.Visit(user,mapOf(app.alias to enabled),connection)
        val task=visit.create("Odczytaj napis.")
        assertTrue(visit.valid(user,task,mapOf(app.alias to enabled),connection))
        assertFalse(visit.valid(user,task,mapOf(app.alias to old),connection))
    }

    @Test fun gestureIsASeparateChoiceAndLosingImageAlsoRemovesIt() {
        val base=Choice(Access61.NAV,scopes=setOf(Scope.BROWSE))
        val image=base.copy(scopes=base.scopes+Scope.IMAGE)
        val gesture=image.copy(scopes=image.scopes+Scope.GESTURE)
        assertFalse(Owner106.choices(app,base,true).any { Scope.GESTURE in it.scopes })
        assertEquals(listOf(gesture),Owner106.choices(app,image,true).filter { Scope.GESTURE in it.scopes })
        assertFalse(Owner106.choices(app,image,true,microphone=true).any { Scope.GESTURE in it.scopes })
        assertTrue(gesture.action(image).startsWith("Włącz gest"))
        for(mic in listOf(false,true)) {
            val choices=Owner106.choices(app,gesture,true,microphone=mic)
            assertTrue(image in choices && base in choices)
            assertTrue(image.action(gesture).startsWith("Wyłącz gest"))
            assertTrue(base.action(gesture).contains("obraz") && base.action(gesture).contains("gest"))
            assertTrue(choices.none { Scope.GESTURE in it.scopes && Scope.IMAGE !in it.scopes })
        }
        val notice=gesture.notice("OpenAI")
        for(part in listOf("OpenAI","bez dostępnych elementów","jeden gest w zadaniu","mikrofon",
            "dotknięcie","przesunięcie","suwak","osobno","potwierdzenie","STOP"))
            assertTrue(part,notice.contains(part,ignoreCase=true))
        assertFalse(image.notice("OpenAI").contains("gest"))
    }

    @Test fun gestureRequiresIsolatedImageAndNeverUpgradesAnOlderProfileOrNavGrant() {
        val oldRecord="106|$pair|$ns|IMAGE|NAV|"+app.pin
        assertNull(Owner106.decode(app,ns,pair,oldRecord,true))
        val reviewed=Permit(app,ns,setOf(Scope.IMAGE))
        val old=requireNotNull(Owner106.decode(app,ns,pair,reviewed.record(pair),true))
        assertEquals(setOf(Scope.IMAGE),old.scopes)
        val enabled=old.copy(scopes=old.scopes+Scope.GESTURE)
        val record=enabled.record(pair)
        assertEquals(enabled,Owner106.decode(app,ns,pair,record,true))
        assertNull(Owner106.decode(app,ns,pair,record,false))
        for(invalid in listOf(setOf(Scope.GESTURE),enabled.scopes+Scope.LOCAL_READ+Scope.VOICE_LOCAL))
            assertNull(Owner106.decode(app,ns,pair,old.copy(scopes=invalid).record(pair),true))
        for(g in listOf(clock,app.copy(network=true),app.copy(autoTabs=true),app.copy(assisted95=true),
            app.copy(mode=Access61.READ),app.copy(mode=Access61.VISUAL)))
            assertFalse(Owner106.compatible(g,enabled.scopes,true))
        for(op in listOf("vision","tap","swipe_left","drag_slider"))assertFalse(enabled.grant.allows(op))
        val user=Any()
        val binding=Any()
        val visit=Owner106.Visit(user,mapOf(app.alias to enabled),binding)
        val task=visit.create("Przesuń po planszy.")
        assertTrue(visit.valid(user,task,mapOf(app.alias to enabled),binding))
        assertFalse(visit.valid(user,task,mapOf(app.alias to old),binding))
    }

    @Test fun expiredImageRecordsAreIdentifiedOnlyForRemovalAndNeverSupplyConsent() {
        val candidate=app.copy(mode=Access61.READ)
        val tabs=setOf(Scope.BROWSE,Scope.HYBRID149,Scope.WEB_TABS165)
        for ((version,scopes) in listOf(
            "106" to setOf(Scope.IMAGE,Scope.GESTURE,Scope.TITLED_GESTURE),
            "157" to setOf(Scope.HYBRID149),
            "157" to setOf(Scope.HYBRID149,Scope.REPEAT155),
            "165" to tabs,
            "168" to tabs+Scope.VOICE_IMAGE168
        )) {
            val names=Scope.entries.filter { it in scopes }.joinToString(","){it.name}
            val raw="$version|$pair|$ns|$names|NAV|"+app.pin
            for(qa in listOf(false,true))assertNull(Owner106.decode(app,ns,pair,raw,qa))
            assertTrue(Owner106.expiredImage171(candidate,ns,pair,raw))
            assertFalse(Owner106.expiredImage171(candidate,Core80.fresh(),pair,raw))
            assertFalse(Owner106.expiredImage171(candidate,ns,Core80.fresh(),raw))
            assertFalse(Owner106.expiredImage171(candidate.copy(signer="other"),ns,pair,raw))
            assertFalse(Owner106.expiredImage171(candidate,ns,pair,raw+"|extra"))
            val permit=Permit(app,ns,scopes)
            assertFalse(Owner106.expiredImage171(candidate,ns,pair,permit.record(pair)))
            assertEquals(permit,Owner106.decode(app,ns,pair,permit.record(pair),true))
        }
        val local="106|$pair|$ns|BROWSE,LOCAL_READ|NAV|"+app.pin
        assertNotNull(Owner106.decode(app,ns,pair,local,false))
        for(raw in listOf(null,"paused158",local))
            assertFalse(Owner106.expiredImage171(candidate,ns,pair,raw))
    }

    @Test fun allOnlineImageOptionsAnnounceTheWholeWindowAndTheRiskBeforeSaving() {
        for(scopes in listOf(setOf(Scope.IMAGE),setOf(Scope.HYBRID149),
            setOf(Scope.HYBRID149,Scope.REPEAT155),setOf(Scope.HYBRID149,Scope.VOICE_IMAGE168))) {
            val text=Choice(Access61.NAV,scopes=scopes).notice("OpenAI")
            for(part in listOf("OpenAI","całego okna","bez zasłaniania","prywatne dane","wstrzyma","cofn","STOP"))
                assertTrue(part,text.contains(part,true))
            assertFalse(text.contains("Maskowanie"))
        }
        assertFalse(Choice(Access61.READ,scopes=setOf(Scope.LOCAL_READ)).notice("OpenAI").contains("całego okna"))
    }

    @Test fun everyExtraPermissionIsBoundToItsAppGeneration() {
        val read=app.copy(mode=Access61.READ)
        for (scope in Scope.entries) {
            val p=Permit(app,ns,when(scope) {
                Scope.WEB_TABS165 -> setOf(Scope.BROWSE,Scope.HYBRID149,scope)
                Scope.REPEAT155,Scope.VOICE_IMAGE168 -> setOf(Scope.HYBRID149,scope)
                Scope.VOICE_LOCAL -> setOf(Scope.LOCAL_READ,scope)
                Scope.GESTURE -> setOf(Scope.IMAGE,scope)
                Scope.TITLED_GESTURE -> setOf(Scope.IMAGE,Scope.GESTURE,scope)
                else -> setOf(scope)
            })
            val record=p.record(pair)
            assertEquals(p,Owner106.decode(app,ns,pair,record,true))
            assertEquals(p.takeUnless { Scope.IMAGE in it.scopes },Owner106.decode(app,ns,pair,record,false))
            assertNull(Owner106.decode(app,Core80.fresh(),pair,record,true))
            assertNull(Owner106.decode(app,ns,Core80.fresh(),record,true))
            assertNull(Owner106.decode(app,ns,pair,record+"|extra",true))
            for (other in listOf(app.copy(version=13),app.copy(signer="other"),app.copy(label="Inna"),
                read,clock,app.copy(pkg="org.other.index"),app.copy(autoTabs=true)))
                assertNull(Owner106.decode(other,ns,pair,record,true))
            assertFalse(Owner106.compatible(clock,setOf(scope),true))
            assertEquals(scope in setOf(Scope.LOCAL_READ,Scope.HYBRID149),Owner106.compatible(read,setOf(scope),true))
            assertEquals(scope in setOf(Scope.BROWSE,Scope.EDIT,Scope.CONTROLS),
                Owner106.compatible(app.copy(autoTabs=true),setOf(scope),true))
        }
        assertTrue(Owner106.compatible(clock,emptySet(),false))
        assertTrue(Owner106.compatible(app,setOf(Scope.BROWSE,Scope.EDIT,Scope.LOCAL_READ),false))
        val simple=Permit(app,ns,emptySet())
        assertEquals(simple,Owner106.decode(app,ns,pair,simple.record(pair),false))
        assertNull(Owner106.decode(app,null,pair,simple.record(pair),false))
        assertNull(Owner106.decode(app,ns,null,simple.record(pair),false))
    }

    @Test fun theRouteMustMatchTheSameLiveGrantsAsTheEntireOwnerVisit() {
        val user=Any()
        val service=Any()
        val permit=Permit(app,ns,setOf(Scope.BROWSE))
        val other=Permit(clock,Core80.fresh(),emptySet())
        val live=mapOf(app.alias to permit,clock.alias to other)
        val visit=Owner106.Visit(user,live,service)
        val task=visit.create("Odczytaj publiczne dane.")
        val route=mapOf(app.alias to app)
        assertTrue(visit.valid(user,task,live,service,route))
        assertTrue(visit.valid(user,task,live,service,route+(clock.alias to clock)))
        assertFalse(visit.valid(user,task,live,service,emptyMap()))
        assertFalse(visit.valid(user,task,live,service,mapOf(clock.alias to app)))
        for (changed in listOf(app.copy(mode=Access61.READ),app.copy(autoTabs=true),
            app.copy(signer="other"),app.copy(version=13),app.copy(label="Inna"),
            app.copy(network=true),app.copy(assisted95=true))) {
            assertFalse(visit.valid(user,task,live,service,mapOf(app.alias to changed)))
        }
        val later=app.copy(pkg="org.example.another")
        val extended=live+(later.alias to Permit(later,Core80.fresh(),emptySet()))
        assertFalse(visit.valid(user,task,extended,service,route+(later.alias to later)))
        assertFalse(visit.valid(user,task,live-app.alias,service,route))
        assertFalse(visit.valid(user,task,live-clock.alias,service,route))
        assertFalse(visit.valid(user,task,live+(app.alias to permit.copy(namespace=Core80.fresh())),service,route))
        assertFalse(visit.valid(user,task,live+(app.alias to permit.copy(scopes=emptySet())),service,route))
        assertFalse(visit.valid(Any(),task,live,service,route))
        assertFalse(visit.valid(user,task,live,Any(),route))
    }

    @Test fun theOriginalSnapshotBindsEveryApplicationAndCannotBeRepairedAfterRevocation() {
        val user=Any()
        val p=Permit(app,ns,setOf(Scope.BROWSE))
        val q=Permit(clock,Core80.fresh(),emptySet())
        val grants=mapOf(app.alias to p,clock.alias to q)
        val service=Any()
        val visit=Owner106.Visit(user,grants,service)
        val task=visit.create("Porównaj publiczne informacje.")
        assertEquals(listOf("app_clock","app_"+app.alias,"control61"),task.offered)
        assertTrue(OwnerProtocol106.start(task.offered,Turn71()))
        assertTrue(visit.valid(user,task,grants,service))
        assertFalse(visit.valid(Any(),task,grants,service))
        assertFalse(visit.valid(user,task,grants-clock.alias,service))
        for (changed in listOf(p.copy(namespace=Core80.fresh()),p.copy(scopes=setOf(Scope.EDIT)),
            p.copy(grant=app.copy(version=42)))) {
            assertFalse(visit.valid(user,task,grants+(app.alias to changed),service))
        }
        val forged=Task50(task.goal,task.offered).apply { applications95=task.applications95 }
        assertFalse(visit.valid(user,forged,grants,service))
        task.applications95=task.applications95-clock.alias
        assertFalse(visit.valid(user,task,grants,service))
    }
}
