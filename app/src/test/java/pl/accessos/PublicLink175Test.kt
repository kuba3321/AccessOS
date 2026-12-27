package pl.accessos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PublicLink175Test {
    private val host = "https://docs.example.org"
    private val root = "$host/manual/en/"
    private val current = root + "index.html"
    private val proposed = root + "first-steps.html"

    @Test fun acceptsOnlyAChangedDocumentInTheApprovedDirectory() {
        assertEquals(current, PublicLink175.document(current, root))
        assertEquals(proposed, PublicLink175.target(current, proposed, root))
        assertEquals(proposed, PublicLink175.target(current, proposed, "$host/manual/en"))
        assertNull(PublicLink175.target(current, current, root))
        val directory = "$host/releases/stable/amd64/"
        val next = directory + "ch02s03.en.html"
        assertEquals(next, PublicLink175.target(directory + "ch02.en.html", next, directory))
    }

    @Test fun neitherDocumentCanEscapeThePinnedHostOrDirectory() {
        for (url in listOf(
            "https://mirror.docs.example.org/manual/en/start.html",
            "https://docs.example.org.other.org/manual/en/start.html",
            "$host/manual/en-old/start.html", "$host/manual/en/sub/start.html",
            "$host/manual/start.html", "$host/manual/EN/start.html",
            "start.html", "/manual/en/start.html", "//docs.example.org/manual/en/start.html"
        )) {
            assertNull(url, PublicLink175.target(current, url, root))
            assertNull(url, PublicLink175.target(url, proposed, root))
        }
        for (unapproved in listOf("", "/manual/en/", "$host/", "$host/manual/", "$root/", current,
            root + "?", root + "#", root + "../en/", "https://other.org/manual/en/")) {
            assertNull(unapproved, PublicLink175.target(current, proposed, unapproved))
        }
    }

    @Test fun evenAMatchingRootCannotAuthorizePrivateOrAmbiguousOrigins() {
        for (origin in listOf(
            "http://docs.example.org", "HTTPS://docs.example.org", "https://DOCS.example.org",
            "https://docs.example.org:443", "https://docs.example.org:", "https://user:pass@docs.example.org",
            "https://@docs.example.org", "https://docs.example.org\\@other.org",
            "https://docs%2eexample.org", "https://docs.example.org.", "https://docs..org",
            "https://xn--bcher-kva.org", "https://dócs.example.org", "https://localhost",
            "https://docs.localhost", "https://printer.local", "https://internal", "https://host.home.arpa",
            "https://192.168.1.1", "https://127.1", "https://2130706433", "https://[::1]",
            "https://0x7f.0x1", "https://docs.example.org\n"
        )) {
            val pin = "$origin/guide/"
            assertNull(origin, PublicLink175.target(pin + "a.html", pin + "b.html", pin))
        }
    }

    @Test fun rejectsEvenConsistentDirectoryRewrites() {
        for (path in listOf("/", "//en/", "/guide//", "/guide/./", "/../guide/", "/%65n/",
            "/en\\sub/", "/guide;sid=abc/", "/12345678/", "/chapter123456789/")) {
            val pin = host + path
            assertNull(pin, PublicLink175.target(pin + "a.html", pin + "b.html", pin))
        }
    }

    @Test fun rejectsNonStaticNamesIdentifiersAndNormalizationOnBothSides() {
        for (name in listOf("", ".html", "read", "a.pdf", "a.html/", "a.html?", "a.html#",
            "a.html?next=b.html", "a.html#section", "a.html;sid=user", "%61.html", "%2e%2e/a.html",
            "a%252fb.html", "./a.html", "x/../a.html", "a\\b.html", "a.html\n", "a.html ",
            "a.html\u0000", "a\u202eb.html", "a.php.html", "a..html", "123456.html",
            "entry12345678.html", "abcdef0123456789.html", "d1141df1-a4c1-4c12-8f66-f129bc0dd903.html")) {
            val url = root + name
            assertNull(name, PublicLink175.target(current, url, root))
            assertNull(name, PublicLink175.target(url, proposed, root))
        }
    }
}
