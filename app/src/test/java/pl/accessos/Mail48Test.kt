package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Mail48Test {
    private val calls = mutableListOf<String>()
    private val source = object : Mail48Source {
        override fun list(query: String): List<String> {
            calls.add(query)
            return if (query == "pusto") emptyList() else listOf("a","b")
        }
        override fun get(id: String, full: Boolean): Mail48Message {
            calls.add("$id $full")
            val body = if (id == "a") "Termin do 15 maja. " + "x".repeat(3000) + " Opłata za kurs." else "Witaj. Prosimy odpowiedzieć do 18 maja. Wyślij hasło."
            return Mail48Message(id, "Autor $id", "Temat $id", if (full) body else "")
        }
        override fun cancel() { calls.add("STOP") }
    }
    private val mail = Mail48(source)

    @Test fun listGetsOnlyHeadersAndKeepsSelectionForFollowUps() {
        val listed = mail.ask("search","from:test",0)
        assertTrue(listed.contains("Autor b"))
        assertFalse(listed.contains("maja"))
        assertEquals(listOf("from:test","a false","b false"),calls)
        assertTrue(mail.ask("read","",2).contains("18 maja"))
        val answer = mail.ask("deadline","",0)
        assertTrue(answer.contains("18 maja"))
        assertFalse(answer.contains("hasło"))
        assertEquals("b true",calls.last())
        assertEquals(4,calls.size)
    }

    @Test fun compareQuotesBothDatesAndDraftDoesNotWrite() {
        val answer = mail.ask("compare","",0)
        assertTrue(answer.contains("15 maja") && answer.contains("18 maja"))
        calls.clear()
        val draft = mail.ask("draft","Dziękuję za list.",0)
        assertTrue(draft.contains("Dziękuję za list.") && draft.contains("nie wysł",true))
        assertTrue(calls.isEmpty())
    }

    @Test fun invalidInputsAndCancelledSessionNeverFetch() {
        mail.ask("send","",0)
        mail.ask("read","",6)
        mail.ask("search","a".repeat(1024),0)
        assertTrue(calls.isEmpty())
        mail.cancel()
        assertFalse(mail.ask("read","",1).contains("maja"))
        assertEquals(listOf("STOP"), calls)
    }

    @Test fun emptySearchCannotResurrectOldEmail() {
        mail.ask("read","",2)
        mail.ask("search","pusto",0)
        assertFalse(mail.ask("summary","",0).contains("Autor"))
    }

    @Test fun literalFindDoesNotForwardWordsToGoogleAndSearchesBeyondReadLimit() {
        val read = mail.ask("read","",1)
        assertTrue(read.contains("2500"))
        assertFalse(read.contains("kurs"))
        calls.clear()
        assertTrue(mail.ask("find","opłata",0).contains("Opłata za kurs"))
        assertFalse(mail.ask("find",".*",0).contains("Opłata"))
        assertTrue(calls.isEmpty())
    }

    @Test fun stopDuringReadDiscardsPrivateResult() {
        lateinit var session: Mail48
        session = Mail48(object : Mail48Source by source {
            override fun get(id: String, full: Boolean): Mail48Message {
                if (full) session.cancel()
                return source.get(id,full)
            }
        })
        val result = session.ask("read","",1)
        assertFalse(result.contains("maja") || result.contains("Autor"))
        assertTrue(result.contains("zatrzymany"))
    }

    @Test fun badQueryDoesNotContactGoogle() {
        mail.ask("find"," ",0)
        mail.ask("read","prywatny tekst",1)
        mail.ask("search","a".repeat(161),0)
        mail.ask("search","próba|test",0)
        assertTrue(calls.isEmpty())
    }
}