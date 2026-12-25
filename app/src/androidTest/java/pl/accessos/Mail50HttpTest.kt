package pl.accessos

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

// Uses Android's JSON and HTML implementations. The application interceptor never proceeds to the network.
class Mail50HttpTest {
    private val calls = mutableListOf<HttpUrl>()

    private fun session(vararg replies: String): Mail48 {
        calls.clear()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals("https", request.url.scheme)
            assertEquals("gmail.googleapis.com", request.url.host)
            assertEquals("Bearer fixture", request.header("Authorization"))
            val response = replies.getOrNull(calls.size) ?: throw AssertionError("Unexpected Gmail request")
            calls.add(request.url)
            Response.Builder().protocol(Protocol.HTTP_1_1).request(request)
                .code(200).message("OK").body(response.toResponseBody()).build()
        }.build()
        return Mail48(Mail48Http("fixture", client))
    }

    private val list = """{"messages":[{"id":"aa"}],"resultSizeEstimate":1}"""
    private val subject = """{"name":"Subject","value":"=?UTF-8?B?QWNjZXNzT1MgUHLDs2Jh?="}"""
    private val metadata = """{"id":"aa","threadId":"01","labelIds":["INBOX"],"payload":{"headers":[$subject]}}"""
    private val reply = """{"id":"bb","threadId":"01","payload":{"headers":[{"name":"Subject","value":"Re: AccessOS Próba"}]}}"""
    private val thread = """{"id":"01","messages":[$metadata,$reply]}"""

    @Test fun inboxWithoutMatchesIsNotAnError() {
        for (body in listOf("""{"resultSizeEstimate":0}""", """{"messages":[],"resultSizeEstimate":0}""", """{"messages":[]}""")) {
            val answer = session(body).ask("search","",0)
            assertTrue(answer.contains("Brak wyników"))
            assertEquals("/gmail/v1/users/me/messages", calls.single().encodedPath)
            assertEquals("subject:AccessOS in:inbox", calls.single().queryParameter("q"))
            assertEquals("messages(id),resultSizeEstimate", calls.single().queryParameter("fields"))
        }
    }

    @Test fun brokenListNeverMasqueradesAsAnEmptyMailbox() {
        for (body in listOf("", "{}", "Sekret", """{"resultSizeEstimate":1}""",
            """{"resultSizeEstimate":-1}""", """{"resultSizeEstimate":4294967296}""",
            """{"resultSizeEstimate":"0"}""", """{"resultSizeEstimate":null}""",
            """{"messages":[],"resultSizeEstimate":2}""", """{"messages":null,"resultSizeEstimate":0}""",
            """{"messages":[{}],"resultSizeEstimate":1}""", """{"error":"Sekret","resultSizeEstimate":0}""")) {
            val answer = session(body).ask("search","",0)
            assertTrue(answer.contains("Lista", true))
            assertFalse(answer.contains("Brak wyników") || answer.contains("Sekret"))
            assertEquals(1, calls.size)
        }
    }

    @Test fun estimateDoesNotReplaceActualMessageIds() {
        val page = """{"messages":[{"id":"aa"}],"resultSizeEstimate":12}"""
        val mail = session(page, metadata, "{}")
        assertTrue(mail.ask("search","Test",0).contains("AccessOS Próba"))
        val answer = mail.ask("read","",1)
        assertTrue(answer.contains("Treść") && !answer.contains("Próba"))
    }

    @Test fun readsEncodedSubjectAndOnlyTheChosenThread() {
        val first = """{"id":"aa","threadId":"01","payload":{"headers":[$subject],"mimeType":"text/plain","body":{"data":"UGllcndzemEgdHJlxZvEhy4="}}}"""
        val second = """{"id":"bb","threadId":"01","payload":{"headers":[{"name":"Subject","value":"Re: AccessOS Próba"}],"mimeType":"text/plain","body":{"data":"T2Rwb3dpZWTFui4="}}}"""
        val mail = session(list, metadata, thread, first, second)
        assertTrue(mail.ask("search","",0).contains("AccessOS Próba"))
        val answer = mail.ask("thread","",1)
        assertTrue(answer.contains("Pierwsza treść.") && answer.contains("Odpowiedź."))
        assertTrue(mail.ask("find","treść",0).contains("Pierwsza treść."))
        assertEquals(listOf("messages","messages/aa","threads/01","messages/aa","messages/bb"),
            calls.map { it.encodedPath.removePrefix("/gmail/v1/users/me/") })
        assertEquals(listOf(null,"metadata","metadata","full","full"),
            calls.map { it.queryParameter("format") })
    }

    @Test fun refusesUnverifiedMetadataBeforeRequestingBodies() {
        for (bad in listOf(thread.replace("Re: AccessOS","Re: Inne"),
            thread.replaceFirst("\"id\":\"01\"", "\"id\":\"02\""),
            thread.replace("\"INBOX\"","\"TRASH\""),
            thread.replace(subject,"$subject,$subject"),
            """{"id":"01"}""")) {
            val mail = session(list, metadata, bad)
            mail.ask("search","",0)
            val result = mail.ask("thread","",1)
            assertEquals(3, calls.size)
            assertFalse(result.contains("Próba") || result.contains("Inne"))
        }
    }

    @Test fun malformedMetadataIsDistinctFromMissingTestMarker() {
        for (bad in listOf("""{"payload":{"headers":[$subject]}}""", """{"id":"aa","threadId":"01"}""", "Sekret")) {
            val answer = session(list, bad).ask("search","",0)
            assertTrue(answer.contains("Nagłówek") && answer.contains("niepełna"))
            assertFalse(answer.contains("Sekret"))
        }
        val answer = session(list, metadata.replace(subject, """{"name":"Subject","value":"Sekret"}"""))
            .ask("search","",0)
        assertTrue(answer.contains("Temat") && !answer.contains("Sekret"))
    }
}
