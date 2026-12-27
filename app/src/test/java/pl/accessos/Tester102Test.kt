package pl.accessos

import org.junit.Assert.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Test

class Tester102Test {
    @Test fun onlyOidcAliasesCanAccompanyRead() {
        val scopes=listOf(Tester102.READ,"openid",Tester102.EMAIL)
        assertTrue(Tester102.scopes(scopes + scopes))
        assertTrue(Tester102.scopes(scopes + "https://www.googleapis.com/auth/userinfo.profile"))
        assertTrue(Tester102.scopes(scopes + "email"))
        assertFalse(Tester102.scopes(scopes + "https://www.googleapis.com/auth/gmail.modify"))
        assertFalse(Tester102.scopes(scopes.drop(1) + "profile"))
        assertFalse(Tester102.scopes(scopes + "offline_access"))
    }

    @Test fun bindingIsSpecificOneShotAndCancelledWhenAccountChanges() {
        val account=Epoch90()
        val pin=hash82("test-mail:fictional@gmail.com")
        val scopes=listOf(Tester102.READ,"openid",Tester102.EMAIL)
        fun grant(test:Boolean)=GoogleLease100.Grant(pin,Epoch90().now(),account.now(),true,{2L},{true},test)
        fun reply(token:String):okhttp3.Response{
            val body="""{"sub":"1245","email":"fictional@gmail.com","email_verified":true}"""
            return okhttp3.Response.Builder().protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("")
                .request(GoogleUserInfo100.request(token)).body(body.toResponseBody("application/json".toMediaType())).build()
        }
        val test=grant(true)
        var id=""
        val lease=test.enroll("fixture",scopes,null,::reply){id=it}
        assertEquals(hash82("https://accounts.google.com/1245"),id)
        assertTrue(lease?.valid()==true)
        assertNull(test.enroll("fixture",scopes,null,::reply){fail()})
        assertNull(grant(false).enroll("fixture",scopes,null,::reply){fail()})
        assertNull(grant(true).enroll("fixture",scopes,"different",::reply){fail()})
        assertNull(grant(true).enroll("fixture",scopes,null,{account.advance();reply(it)}){fail()})
        assertFalse(lease!!.valid())
    }

    @Test fun onlyVerifiedGoogleGmailWithPinnedAddressAndConsistentSubject() {
        val fields = mapOf("sub" to "1245","email" to "fictional@gmail.com","email_verified" to true)
        val pin = hash82("test-mail:fictional@gmail.com")
        val id = hash82("https://accounts.google.com/1245")
        assertEquals("1245", Tester102.subject(fields,pin,null))
        assertEquals("1245", Tester102.subject(fields,pin,id))
        assertNull(Tester102.subject(fields + ("email_verified" to false),pin,null))
        assertNull(Tester102.subject(fields + ("sub" to "555"),pin,id))
        assertNull(Tester102.subject(fields + ("email" to "another@gmail.com"),pin,null))
        assertNull(Tester102.subject(fields + ("email_verified" to "true"),pin,null))
        assertNull(Tester102.subject(fields - "sub",pin,null))
        assertTrue(Tester102.scopes(listOf("openid",Tester102.EMAIL,Tester102.READ)))
        assertFalse(Tester102.scopes(listOf("openid",Tester102.EMAIL,Tester102.READ,"https://mail.google.com/")))
    }
}
