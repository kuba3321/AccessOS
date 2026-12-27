package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Login95Test {
    private val app=Grant61("com.example.reader","sig",2,"Reader",Access61.NAV,true)
    @Test fun anAliasCannotCarryOldPermissionAcrossReauthorization() {
        val assisted=app.copy(assisted95=true)
        assertEquals(assisted.alias,app.alias)
        val offer=Offer95(assisted,"first")
        assertTrue(offer.matches(assisted,"first"))
        assertFalse(offer.matches(assisted,"next"))
        assertFalse(offer.matches(app,"first"))
        assertFalse(offer.matches(assisted,null))
        assertFalse(Offer95(assisted,null).matches(assisted,null))
    }
    @Test fun noPromotionOfAnOrdinaryGrant() {
        val scope=app.copy(assisted95=true)
        assertFalse(scope.permits(app))
        assertNotEquals(scope.pin,app.pin)
        assertFalse(PublicLearning94.eligible(scope))
        assertTrue(scope.allows("done"))
        for(op in listOf("toggle","set_text","progress","click","up","vision","tap","back"))
            assertFalse(scope.allows(op))
    }
    @Test fun relaxationIsLimitedToBiometricsAndExplicitAssistance() {
        val perms=setOf("android.permission.INTERNET","android.permission.USE_BIOMETRIC")
        assertFalse(PublicAccess62.admit(app.pkg,app.label,perms))
        assertTrue(Login95.admit(app.pkg,app.label,perms))
        assertFalse(Login95.admit("test.bank","Reader",perms))
        assertFalse(Login95.admit(app.pkg,app.label,perms+"android.permission.READ_SMS"))
        assertFalse(Login95.admit(app.pkg,app.label,emptySet()))
    }
    @Test fun memoryRequiresDedicatedGrantAndOneSafeGoal(){
        val g=app.copy(assisted95=true)
        val q="Pokaż temperaturę wody"
        assertNull(Login95.goal(app,q,true))
        assertNull(Login95.goal(g,q,false))
        assertEquals(q,Login95.goal(g,q,true))
        listOf("Hasło jest tajne","kod 1234","PIN do konta","a@example.org","AB10CD45","", "a".repeat(200)).forEach{
            assertNull(Login95.goal(g,it,true))
        }
    }
    @Test fun moreTimeDoesNotExtendPreviousOperations(){
        assertEquals(300000L,Login95.duration(300000))
        assertEquals(120000L,Login95.duration(700000))
        val r=ReadTicket95("Pokaż temperaturę",11L,800L)
        assertNull(r.take(800L,true))
        assertNull(r.take(792L,true))
        val v=ReadTicket95("Pokaż temperaturę",11L,800L)
        assertNotNull(v.take(18L,true))
        assertNull(v.take(19L,true))
        assertNull(v.reminder)
        val x=ReadTicket95("Pokaż temperaturę",11L,800L)
        assertNull(x.take(19L,false))
        assertNull(x.take(21L,true))
    }
}
