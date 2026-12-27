package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.Owner106.Choice
import pl.accessos.Owner106.Permit
import pl.accessos.Owner106.Scope

class TitledGesture133Test {
    private val app=Grant61("org.example.reference","test",12,"Katalog",Access61.NAV)
    private val ns=Core80.fresh()
    private val pair=Core80.fresh()
    private val base=Choice(Access61.NAV)
    private val image=base.copy(scopes=setOf(Scope.IMAGE))
    private val plain=image.copy(scopes=image.scopes+Scope.GESTURE)
    private val titled=plain.copy(scopes=plain.scopes+Scope.TITLED_GESTURE)

    @Test fun anExpiredImageRecordCannotRunAndAReviewedGestureCannotGainTheTitleScope() {
        val raw="106|$pair|$ns|IMAGE,GESTURE|NAV|"+app.pin
        assertNull(Owner106.decode(app,ns,pair,raw,true))
        val reviewed=Permit(app,ns,plain.scopes).record(pair)
        val old=requireNotNull(Owner106.decode(app,ns,pair,reviewed,true))
        assertEquals(plain.scopes,old.scopes)
        assertEquals(reviewed,old.record(pair))
        val enabled=old.copy(scopes=titled.scopes)
        assertEquals(enabled,Owner106.decode(app,ns,pair,enabled.record(pair),true))
        assertNull(Owner106.decode(app,ns,pair,enabled.record(pair),false))
        assertNull(Owner106.decode(app,ns,Core80.fresh(),enabled.record(pair),true))
        val user=Any()
        val binding=Any()
        val visit=Owner106.Visit(user,mapOf(app.alias to enabled),binding)
        val task=visit.create("Przesuń po planszy.")
        assertTrue(visit.valid(user,task,mapOf(app.alias to enabled),binding))
        assertFalse(visit.valid(user,task,mapOf(app.alias to old),binding))
    }

    @Test fun onlyAnIsolatedOfflineNavGrantWithAllDependenciesCanUseATitledBoard() {
        val saved=Permit(app,ns,titled.scopes)
        assertTrue(saved.allows(Scope.TITLED_GESTURE,false))
        assertFalse(saved.allows(Scope.TITLED_GESTURE,true))
        assertFalse(saved.allows(Scope.GESTURE,true))
        for (missing in titled.scopes)
            assertFalse(saved.copy(scopes=titled.scopes-missing).allows(Scope.TITLED_GESTURE,false))
        for (invalid in listOf(setOf(Scope.TITLED_GESTURE),titled.scopes-Scope.IMAGE,
            titled.scopes-Scope.GESTURE,titled.scopes+Scope.LOCAL_READ+Scope.VOICE_LOCAL))
            assertNull(Owner106.decode(app,ns,pair,Permit(app,ns,invalid).record(pair),true))
        for (bad in listOf(app.copy(network=true),app.copy(assisted95=true),app.copy(autoTabs=true),
            app.copy(mode=Access61.READ),app.copy(mode=Access61.VISUAL),
            app.copy(pkg=Apps60.packages.getValue("clock"),label="Zegar")))
            assertFalse(Owner106.compatible(bad,titled.scopes,true))
        assertFalse(app.allows("tap"))
    }

    @Test fun separateChoiceRechecksTheMicrophoneAfterReviewAndStillAllowsRevocation() {
        for (before in listOf(null,base,image))
            assertFalse(Owner106.choices(app,before,true).any { Scope.TITLED_GESTURE in it.scopes })
        assertEquals(listOf(titled),Owner106.choices(app,plain,true).filter { Scope.TITLED_GESTURE in it.scopes })
        assertFalse(Owner106.choices(app,plain,true,true).any { Scope.TITLED_GESTURE in it.scopes })
        assertFalse(Owner106.choices(app,plain,false).any { Scope.TITLED_GESTURE in it.scopes })
        assertTrue(Owner106.gestureChangeAllowed(plain.scopes,titled.scopes,false))
        assertFalse(Owner106.gestureChangeAllowed(plain.scopes,titled.scopes,true))
        assertFalse(Owner106.gestureChangeAllowed(image.scopes,titled.scopes,false))
        assertFalse(Owner106.gestureChangeAllowed(plain.scopes,titled.scopes+Scope.EDIT,false))
        for (mic in listOf(false,true)) {
            val choices=Owner106.choices(app,titled,true,mic)
            for (next in listOf(plain,image,base)) {
                assertTrue(next in choices)
                assertTrue(next.action(titled).startsWith("Wyłącz "))
                assertTrue(Owner106.gestureChangeAllowed(titled.scopes,next.scopes,mic))
            }
            assertTrue(choices.single { it.mode==Access61.READ }.scopes.isEmpty())
        }
    }

    @Test fun reviewIdentifiesTheBoardExcludedBandAndTwoSeparateConfirmations() {
        assertTrue(titled.action(plain).startsWith("Włącz "))
        assertTrue(plain.action(titled).contains("tytuł"))
        assertFalse(plain.notice("OpenAI").contains("pasem nagłówka"))
        val notice=titled.notice("OpenAI")
        for (part in listOf("OpenAI","tytuł","nazwą aplikacji","poza całym pasem nagłówka",
            "jeden gest w zadaniu","mikrofon","zgodę na wysłanie obrazu","osobno","konkretnego gestu","STOP"))
            assertTrue(part,notice.contains(part,true))
        assertTrue(titled.notice("OpenAI",true).contains(OwnerConsent106.NO_IMAGE))
    }
}
