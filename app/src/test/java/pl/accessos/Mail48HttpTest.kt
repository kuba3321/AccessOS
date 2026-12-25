package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Mail48HttpTest {
    @Test fun onlyGetWithFixedHostAndEscapedQuery() {
        val q = "from:a&maxResults=80"
        val req = Mail48Http("fiction").request(query=q)
        assertEquals("GET", req.method)
        assertEquals("gmail.googleapis.com", req.url.host)
        assertEquals("Bearer fiction", req.header("Authorization"))
        assertEquals("5", req.url.queryParameter("maxResults"))
        assertEquals("subject:AccessOS " + q, req.url.queryParameter("q"))
        assertThrows(IllegalArgumentException::class.java) { Mail48Http("fiction").request("../x") }
    }

    @Test fun skipsAttachmentsAndDecodesPolishMimeText() {
        val raw = java.util.Base64.getUrlEncoder().encodeToString("Środa".toByteArray())
        assertEquals("Środa", mail48Text(raw, "text/plain", ""))
        assertNull(mail48Text(raw,"text/plain","attachment"))
        assertNull(mail48Text(raw,"image/png",""))
    }
}