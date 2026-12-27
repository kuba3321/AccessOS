package pl.accessos

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.*
import org.junit.Test

class HandsSearch176Test {
    private val grant = Grant61("org.example.reference","signed",4,"Atlas",Access61.NAV,network=true)
    private val key = HandsSearch176.Field(grant,8,"n03",Box60(10,80,330,136),"Szukaj","EditText",
        "android.widget.EditText","android:id/search_src_text",false)
    private val search = HandsSearch176()
    private var writes = 0
    private var approvals = 0
    private fun send(old:String?, next:String, approved:Boolean=true) =
        search.send(key,old,next,{true},{ approvals++; approved }) { writes++; true }

    @Test fun onlyTheSameDriverAndFieldCanSeeTheLastConfirmedQuery() {
        assertFalse(search.accepts(key,"drzewa"))
        assertEquals(Dispatch60.STALE,send("drzewa","ptaki"))
        assertEquals(Dispatch60.ACCEPTED,send(null,"drzewa"))
        assertTrue(search.accepts(key,"drzewa"))
        assertFalse(HandsSearch176().accepts(key,"drzewa"))
        assertFalse(search.accepts(key,"drzewa "))
        for (different in listOf(key.copy(window=9),key.copy(id="n04"),key.copy(hint="Inne"),
            key.copy(source="org.example.reference:id/search_src_text"),key.copy(ime=true),
            key.copy(box=key.box.copy(top=81)),key.copy(grant=grant.copy(version=5))))
            assertFalse(search.accepts(different,"drzewa"))
        assertEquals(Dispatch60.STALE,send("drzewa","drzewa"))
        assertEquals(Dispatch60.ACCEPTED,send("drzewa","ptaki"))
        assertFalse(search.accepts(key,"drzewa"))
        assertTrue(search.accepts(key,"ptaki"))
        assertEquals(Dispatch60.STALE,send("ptaki","ryby"))
        assertEquals(2,approvals)
        assertEquals(2,writes)
        search.clear()
        assertFalse(search.accepts(key,"ptaki"))
    }

    @Test fun aMissingEditorEndsTheReceiptEvenWhenItComesBack() {
        for (replacement in listOf(false,true)) {
            val driver=HandsSearch176()
            assertTrue(driver.continues(null))
            assertEquals(Dispatch60.ACCEPTED,driver.send(key,null,"drzewa",{true},{true}){true})
            val expected=if(replacement)"ptaki" else "drzewa"
            if(replacement)assertEquals(Dispatch60.ACCEPTED,driver.send(key,"drzewa",expected,{true},{true}){true})
            assertTrue(driver.continues(key))
            assertFalse(driver.continues(null))
            assertFalse(driver.accepts(key,expected))
            assertFalse(driver.accepts(key,null))
        }
    }

    @Test fun revocationInsideAndroidFieldRefreshDropsTheWrite() {
        for(lostAt in 1..2) {
            var checks=0
            var permitted=true
            val driver=HandsSearch176()
            val result=driver.send(key,null,"drzewa",current={permitted},authorize={true},
                refresh={ if(++checks==lostAt) permitted=false; true }) { writes++; true }
            assertEquals(Dispatch60.STALE,result)
            assertEquals(0,writes)
            assertFalse(driver.accepts(key,"drzewa"))
            assertFalse(driver.accepts(key,null))
        }
    }

    @Test fun noSecretNoStoppedWriteAndNoReplayOfUnknownDispatch() {
        assertEquals(Dispatch60.STALE,send(null,"hasło 784932"))
        assertEquals(0,approvals)
        assertEquals(Dispatch60.STALE,send(null,"drzewa",approved=false))
        var current=true
        val stopped=HandsSearch176().send(key,null,"drzewa",{current},{current=false; true}) { writes++; true }
        assertEquals(Dispatch60.STALE,stopped)
        assertEquals(0,writes)
        val uncertain=HandsSearch176()
        repeat(2) { attempt ->
            val result=uncertain.send(key,null,"ptaki",{true},{true}) { writes++; false }
            assertEquals(if (attempt==0) Dispatch60.UNKNOWN else Dispatch60.STALE,result)
        }
        assertFalse(uncertain.accepts(key,"ptaki"))
        assertEquals(1,writes)
    }

    @Test fun theSearchRoleCanReplaceAnAbsentHintButNeverAnInvalidOrPrivateOne() {
        assertEquals("Wyszukaj",HandsSearch176.hint(true,null,null,false))
        assertNull(HandsSearch176.hint(false,null,null,false))
        assertNull(HandsSearch176.hint(true,null,null,true))
        assertNull(HandsSearch176.hint(true,"Login",null,false))
        assertNull(HandsSearch176.hint(true,"Szukaj","Hasło",false))
        assertEquals("Szukaj",HandsSearch176.hint(false,"Szukaj",null,true))
    }

    @Test fun imeActionMustBeSearchForTheExactNativeField() {
        val source=grant.pkg+":id/query"
        fun verified(pkg:String=grant.pkg, id:String=source, type:Int=InputType.TYPE_CLASS_TEXT,
                     options:Int=EditorInfo.IME_ACTION_SEARCH) =
            HandsSearch176.ime(grant.pkg,source,InputType.TYPE_CLASS_TEXT,pkg,id,type,options)
        assertTrue(verified(options=EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI))
        assertFalse(verified(pkg="org.example.other"))
        assertFalse(verified(id=grant.pkg+":id/other"))
        assertFalse(verified(type=InputType.TYPE_CLASS_NUMBER))
        assertFalse(verified(options=EditorInfo.IME_ACTION_GO))
        assertFalse(verified(options=EditorInfo.IME_ACTION_SEND))
    }
}
