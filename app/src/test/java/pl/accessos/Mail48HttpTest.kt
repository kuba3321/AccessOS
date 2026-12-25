package pl.accessos

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class Mail48HttpTest {
    @Test fun onlyGetWithFixedHostAndQuotedPhrase() {
        val q = "kurs języka"
        val req = Mail48Http("fiction").request(query=q)
        assertEquals("GET", req.method)
        assertEquals("https", req.url.scheme)
        assertEquals("/gmail/v1/users/me/messages", req.url.encodedPath)
        assertEquals("messages(id),resultSizeEstimate", req.url.queryParameter("fields"))
        assertEquals("gmail.googleapis.com", req.url.host)
        assertEquals("Bearer fiction", req.header("Authorization"))
        assertEquals("5", req.url.queryParameter("maxResults"))
        assertEquals("subject:AccessOS \"kurs języka\"", req.url.queryParameter("q"))
        assertEquals("subject:AccessOS in:inbox", Mail48Http("fiction").request().url.queryParameter("q"))
        assertEquals("subject:AccessOS \"test+qa@example.test\"",
            Mail48Http("fiction").request(query="test+qa@example.test").url.queryParameter("q"))
        assertEquals("no-store", req.header("Cache-Control"))
        assertThrows(IllegalArgumentException::class.java) { Mail48Http("fiction").request("../x") }
    }

    @Test fun messageReadsIncludeTheirThreadIdAndLimitMetadata() {
        val http = Mail48Http("fiction")
        val headers = http.request("ab21").url
        assertEquals("metadata", headers.queryParameter("format"))
        assertEquals(listOf("From", "Subject"), headers.queryParameterValues("metadataHeaders"))
        assertEquals("id,threadId,labelIds,payload(headers)", headers.queryParameter("fields"))
        val full = http.request("ab21", true).url
        assertEquals("full", full.queryParameter("format"))
        assertEquals("id,threadId,labelIds,payload", full.queryParameter("fields"))
    }

    @Test fun rejectsOperatorsEvenForDirectRequests() {
        val http = Mail48Http("fiction")
        for (q in listOf("kurs OR in:anywhere","from:a&maxResults=80","x\" OR \"y","-x","in:inbox","test\ntest","x OR y")) {
            assertThrows(IllegalArgumentException::class.java) { http.request(query=q) }
        }
        http.cancel()
        assertThrows(IllegalStateException::class.java) { http.request() }
    }

    @Test fun threadReadsOnlyMetadataBeforeIndividualMessages() {
        val http = Mail48Http("fiction")
        val request = http.threadRequest("ca12")
        assertEquals("GET", request.method)
        assertEquals("https",request.url.scheme)
        assertEquals("gmail.googleapis.com", request.url.host)
        assertEquals("/gmail/v1/users/me/threads/ca12", request.url.encodedPath)
        assertEquals("metadata", request.url.queryParameter("format"))
        assertEquals(listOf("Subject"), request.url.queryParameterValues("metadataHeaders"))
        assertEquals("id,messages(id,threadId,labelIds,payload(headers))", request.url.queryParameter("fields"))
        assertNull(request.body)
        assertEquals("no-store", request.header("Cache-Control"))
        assertThrows(IllegalArgumentException::class.java) { http.threadRequest("../me") }
        http.cancel()
        assertThrows(IllegalStateException::class.java) { http.threadRequest("ca12") }
    }

    @Test fun reportsDistinctFailuresWithoutRawDiagnosticOrBearer() {
        val cases = mapOf(400 to "parametr", 401 to "odmówił", 403 to "odmówił", 404 to "niedostępn",
            429 to "limit", 503 to "serwer", 302 to "odpowied", 0 to "połącze")
        for ((code, hint) in cases) {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                if (code == 0) throw java.io.IOException("Sekret")
                Response.Builder().protocol(Protocol.HTTP_1_1).request(chain.request())
                    .code(code).message("Sekret").body("Sekret".toResponseBody()).build()
            }.build()
            val answer = Mail48(Mail48Http("Sekret", client)).ask("search","",0)
            assertFalse(answer.contains("Sekret"))
            assertTrue("HTTP $code", answer.contains(hint, true))
            assertTrue("Faza HTTP $code", answer.contains("Lista", true))
        }
    }

    @Test fun blankReplyIsAnErrorWithTheFailedPhase() {
        for (body in listOf("", " \t\r\n")) {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().protocol(Protocol.HTTP_1_1).request(chain.request())
                    .code(200).message("Sekret").body(body.toResponseBody()).build()
            }.build()
            val http = Mail48Http("Sekret", client)
            fun checkPhase(phase: String, call: () -> Unit) {
                val error = assertThrows(Mail48Failure::class.java) { call() }
                assertTrue(error.hint.contains(phase, true))
                assertTrue(error.hint.contains("pust", true))
                assertFalse(error.hint.contains("Sekret"))
            }
            checkPhase("lista") { http.list("") }
            checkPhase("nagłówek") { http.get("aa", false) }
            checkPhase("treść") { http.get("aa", true) }
            checkPhase("wątku") { http.thread("aa") }
        }
    }

    @Test fun readsEncodedHeaderBeforeSubjectCheck() {
        val subject = mail50Header("=?UTF-8?B?QWNjZXNzT1MgUHLDs2Jh?=")
        assertEquals("AccessOS Próba", subject)
        assertTrue(mail48Subject(subject))
        assertEquals("Re: AccessOS Próba", mail50Header("Re: =?utf-8?Q?Access?=\r\n =?UTF-8?q?OS_Pr=C3=B3ba?="))
        assertFalse(mail48Subject(mail50Header("=?UTF-8?Q?inne?= =?UTF-8?Q?AccessOS?=")))
        assertEquals("AccessOS ABC",mail50Header("AccessOS ABC"))
        for (invalid in listOf("=?UTF-8?Q?AccessOS_=xx?=", "=?UTF-8?B??= AccessOS",
            "=?UTF-8?B?%%%?= AccessOS", "=?bad-charset?Q?AccessOS?=", "=?utf-8?Q?X=00_AccessOS?=")) {
            assertThrows(Mail48Failure::class.java) { mail50Header(invalid) }
        }
    }

    @Test fun skipsAttachmentsAndDecodesPolishMimeText() {
        val raw = java.util.Base64.getUrlEncoder().encodeToString("Środa".toByteArray())
        assertEquals("Środa", mail48Text(raw, "text/plain", ""))
        assertNull(mail48Text(raw,"text/plain","attachment"))
        assertNull(mail48Text(raw,"image/png",""))
    }
}
