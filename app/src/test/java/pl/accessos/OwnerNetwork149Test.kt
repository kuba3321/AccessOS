package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Choice
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Scope

class OwnerNetwork149Test {
    private val app=Grant61("org.example.reference","signed",4,"Atlas",Access61.NAV,network=true)
    private val read=Choice(Access61.READ)
    private val picture=read.copy(scopes=setOf(Scope.HYBRID149))
    private val browse=Choice(Access61.NAV,scopes=setOf(Scope.BROWSE))
    private val hybrid=Choice(Access61.NAV,scopes=setOf(Scope.HYBRID149))
    private val both=hybrid.copy(scopes=hybrid.scopes+Scope.BROWSE)
    private val pair=Core80.fresh()
    private val ns=Core80.fresh()

    @Test fun publicNetworkCandidateSeparatesImageReadFromTextAndNavigation() {
        val candidate=app.copy(mode=Access61.READ)
        val publicOnly=candidate.copy(publicOnly157=true)
        assertTrue(PublicAccess62.admit(app.pkg,app.label,setOf(PublicAccess62.INTERNET)))
        for (blocked in listOf("GET_ACCOUNTS","READ_CONTACTS","CAMERA","BIND_ACCESSIBILITY_SERVICE"))
            assertFalse(PublicAccess62.admit(app.pkg,app.label,setOf(PublicAccess62.INTERNET,"android.permission."+blocked)))
        for (qa in listOf(false,true)) {
            assertEquals(listOf(read,picture,browse),Owner106.choices(candidate,null,qa))
            assertEquals(listOf(read,browse),Owner106.choices(candidate,null,qa,microphone=true))
            assertEquals(listOf(picture),Owner106.choices(publicOnly,null,qa))
            assertTrue(Owner106.choices(publicOnly,null,qa,microphone=true).isEmpty())
            assertFalse(Owner106.compatible(publicOnly,emptySet(),qa))
            assertFalse(Owner106.compatible(publicOnly.copy(mode=Access61.NAV),hybrid.scopes,qa))
            assertFalse(Owner106.compatible(publicOnly,picture.scopes+Scope.REPEAT155,qa))
            assertTrue(picture in Owner106.choices(candidate,read,qa))
            assertTrue(browse in Owner106.choices(candidate,read,qa))
            assertTrue(read in Owner106.choices(candidate,browse,qa))
            assertTrue(Owner106.compatible(candidate,emptySet(),qa))
            assertTrue(Owner106.compatible(app,browse.scopes,qa))
            assertFalse(Owner106.compatible(app,emptySet(),qa))
        }
        assertFalse(Owner105.eligible(app))
        assertFalse(Access96.OWNER.permits(app))
        for (g in listOf(app.copy(autoTabs=true),app.copy(assisted95=true),app.copy(mode=Access61.VISUAL),
            app.copy(pkg=Apps60.packages.getValue("clock")),app.copy(pkg="org.example.bank"),
            app.copy(label="Prywatne"),app.copy(signer=""))) assertFalse(Owner106.eligible(g))
        for (scope in Scope.entries-Scope.BROWSE-Scope.HYBRID149)
            assertFalse(Owner106.compatible(app,browse.scopes+scope,true))
        for (op in listOf("set_text","vision","tap","toggle","long")) assertFalse(app.allows(op))
    }

    @Test fun pageTabsRequireSeparateConsentPerAppAndNeverAReadOnlyGrant() {
        for(g in listOf(app,app.copy(network=false))) {
            val tabs=both.copy(scopes=both.scopes+Scope.WEB_TABS165)
            assertTrue(tabs in Owner106.choices(g,both,true))
            assertTrue(both in Owner106.choices(g,tabs,true))
            assertFalse(Owner106.choices(g,browse,true).any { Scope.WEB_TABS165 in it.scopes })
            assertFalse(Owner106.compatible(g,tabs.scopes+Scope.REPEAT155,true))
            assertFalse(Owner106.compatible(g.copy(mode=Access61.READ),tabs.scopes,true))
            assertFalse(Owner106.compatible(g,tabs.scopes-Scope.BROWSE,true))
            assertFalse(Owner106.compatible(g,tabs.scopes-Scope.HYBRID149,true))
            assertTrue(Owner106.choices(g,tabs,true).all { it.action(tabs).isNotBlank() })
        }
    }

    @Test fun hybridIsIndependentRequiresSilenceAndCanBeRemovedWithTheMicOn() {
        for (g in listOf(app,app.copy(network=false))) {
            val reader=g.copy(mode=Access61.READ)
            assertTrue(picture in Owner106.choices(g,both,false))
            assertTrue(read in Owner106.choices(reader,picture,false,microphone=true))
            for (op in listOf("click","back","up","down","left","right","set_text","tap","toggle"))
                assertFalse(reader.allows(op))
            assertTrue(both in Owner106.choices(g,browse,true))
            assertTrue(hybrid in Owner106.choices(g,both,true))
            assertTrue(browse in Owner106.choices(g,both,true,microphone=true))
            assertFalse(Owner106.choices(g,browse,true,microphone=true).any { Scope.HYBRID149 in it.scopes })
            for (choice in listOf(hybrid,both)) {
                assertTrue(Owner106.compatible(g,choice.scopes,true))
                assertTrue(Owner106.compatible(g,choice.scopes,false))
                assertEquals(!g.network && choice==both,Owner106.compatible(g.copy(autoTabs=true),choice.scopes,true))
                for (qa in listOf(false,true))
                    assertEquals(choice==hybrid,Owner106.compatible(reader,choice.scopes,qa))
                for (other in Scope.entries-both.scopes)
                    assertEquals(other==Scope.VOICE_IMAGE168 || !g.network && other==Scope.REPEAT155 ||
                        choice==both && other==Scope.WEB_TABS165,
                        Owner106.compatible(g,choice.scopes+other,true))
                val permit=Permit(g,ns,choice.scopes)
                assertTrue(permit.allows(Scope.HYBRID149,false))
                assertFalse(permit.allows(Scope.HYBRID149,true))
                assertFalse(permit.allows(Scope.BROWSE,true))
                assertFalse(permit.allows(Scope.IMAGE,false))
            }
        }
        assertTrue(Permit(app,ns,browse.scopes).allows(Scope.BROWSE,true))
        val spoken=both.notice("OpenAI",network=true)
        for (part in listOf("OpenAI","internet","obraz","etykiet","sesj","krok","Zapyta przed wyborem","mikrofon","STOP"))
            assertTrue(part,spoken.contains(part,true))
        val readNotice=picture.notice("OpenAI",network=true)
        assertTrue(readNotice.contains("Tylko odczyt. Bez klikania ani przewijania."))
        assertFalse(readNotice.contains("otwierać rozpoznane sekcje"))
        assertFalse(browse.notice("OpenAI",network=true).contains("automatycz",true))
    }

    @Test fun newRecordsAreBoundToPackageAndPairAndCannotDecodeFromAnOlderGrant() {
        val reader=app.copy(mode=Access61.READ)
        val offline=app.copy(network=false)
        for (permit in listOf(Permit(reader,ns,emptySet()),Permit(app,ns,browse.scopes),
            Permit(reader,ns,picture.scopes),Permit(reader.copy(publicOnly157=true),ns,picture.scopes),
            Permit(app,ns,both.scopes),Permit(offline,ns,hybrid.scopes),
            Permit(offline,ns,hybrid.scopes+Scope.REPEAT155))) {
            val record=permit.record(pair)
            val g=permit.grant
            val image=Scope.HYBRID149 in permit.scopes
            assertTrue(record.startsWith(if(image)"171.157|" else "149|"))
            for (qa in listOf(false,true)) {
                assertEquals(permit,Owner106.decode(g,ns,pair,record,qa))
                if (image) for (old in listOf("149","155","157","165","168"))
                    assertNull(Owner106.decode(g,ns,pair,old+"|"+record.substringAfter('|'),qa))
            }
            assertNull(Owner106.decode(g,ns,pair,"106|"+record.substringAfter('|'),true))
            assertNull(Owner106.decode(g,Core80.fresh(),pair,record,true))
            assertNull(Owner106.decode(g,ns,Core80.fresh(),record,true))
            assertNull(Owner106.decode(g.copy(network=!g.network),ns,pair,record,true))
        }
        assertNull(Owner106.decode(offline,ns,pair,"106|$pair|$ns|IMAGE|NAV|"+offline.pin,true))
        assertFalse(Permit(offline,ns,setOf(Scope.IMAGE)).allows(Scope.HYBRID149,false))
        val handle=Any()
        val binding=Any()
        val saved=mapOf(app.alias to Permit(app,ns,both.scopes))
        val visit=Owner106.Visit(handle,saved,binding)
        val task=visit.create("Odczytaj opis.")
        assertTrue(visit.valid(handle,task,saved,binding))
        assertFalse(visit.valid(handle,task,emptyMap(),binding))
        assertFalse(visit.valid(handle,task,mapOf(app.alias to Permit(app,ns,browse.scopes)),binding))
    }
}
