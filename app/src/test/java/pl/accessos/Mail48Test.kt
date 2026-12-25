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
            return Mail48Message(id, "Autor $id", "AccessOS Temat $id", if (full) body else "", "thread-$id")
        }
        override fun thread(threadId: String): List<Mail48Message> {
            calls.add("thread $threadId")
            return emptyList()
        }
        override fun cancel() { calls.add("STOP") }
    }
    private val mail = Mail48(source)

    @Test fun listGetsOnlyHeadersAndKeepsSelectionForFollowUps() {
        val listed = mail.ask("search","test",0)
        assertTrue(listed.contains("Autor b"))
        assertFalse(listed.contains("maja"))
        assertEquals(listOf("test","a false","b false"),calls)
        assertTrue(mail.ask("read","",2).contains("18 maja"))
        assertTrue(mail.ask("find","18 maja",0).contains("18 maja"))
        assertEquals("b true",calls.last())
        assertEquals(4,calls.size)
    }

    @Test fun threadNeedsAListAndDoesNotInterpretArguments() {
        assertTrue(mail.ask("thread","",0).contains("wyszukaj",true))
        mail.ask("thread","../id",1)
        mail.ask("thread","",6)
        assertTrue(calls.isEmpty())
        mail.ask("search","test",0)
        calls.clear()
        assertTrue(mail.ask("thread","",5).contains("numer"))
        assertTrue(calls.isEmpty())
    }

    @Test fun analysisDoesNotFetchOrInfer() {
        for (action in listOf("summary","deadline","compare")) {
            val answer = mail.ask(action,"",0)
            assertFalse(answer.contains("maja") || answer.contains("Autor"))
            assertTrue(answer.contains("odczyt", true) || answer.contains("przeczyta", true))
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun draftOnlyRepeatsProvidedTextAndDoesNotSave() {
        val empty = mail.ask("draft","",0)
        assertFalse(empty.contains("Dzień dobry"))
        assertTrue(empty.contains("tekst"))
        val draft = mail.ask("draft","Dziękuję za list.",0)
        assertTrue(draft.contains("Dziękuję za list.") && draft.contains("nie wysł",true))
        assertFalse(draft.contains("propozycja",true))
        assertTrue(calls.isEmpty())
    }

    @Test fun badSearchDoesNotContactGoogle() {
        for (q in listOf("kurs OR in:anywhere","x\" OR \"poczta","{inne}","-AccessOS","x|y","from:test",
            "x AND y","Plan AROUND 4 spotkanie","(x)","*","in:inbox","x\\y")) {
            assertTrue(mail.ask("search",q,0).contains("fraz",true))
            assertTrue(calls.isEmpty())
        }
    }

    @Test fun rejectsSubjectsWithOnlyPartOfAMarker() {
        for (subject in listOf("MyAccessOS","AccessOS2","AccessOS_mail","AccessOSł","AcceſſOS","Acce\u200BssOS","")) {
            val session = Mail48(object : Mail48Source by source {
                override fun get(id: String, full: Boolean) = Mail48Message(id,"Autor",subject,"Sekret","abc")
            })
            val result = session.ask("read","",1)
            assertFalse(result.contains("Autor") || result.contains("Sekret"))
            assertTrue(result.contains("temat", true))
        }
    }

    @Test fun stopInListSkipsAllFurtherRequests() {
        lateinit var session: Mail48
        session = Mail48(object : Mail48Source by source {
            override fun list(query: String): List<String> {
                session.cancel()
                return listOf("a","b")
            }
        })
        assertTrue(session.ask("read","",1).contains("zatrzymany"))
        assertEquals(listOf("STOP"), calls)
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

    @Test fun rejectedSearchCannotReusePreviousSelection() {
        assertTrue(mail.ask("read","",2).contains("18 maja"))
        calls.clear()
        mail.ask("search","kurs OR in:anywhere",0)
        assertFalse(mail.ask("read","",0).contains("Autor"))
        assertTrue(calls.isEmpty())
    }

    @Test fun emptySearchCannotResurrectOldEmail() {
        mail.ask("read","",2)
        mail.ask("search","pusto",0)
        assertFalse(mail.ask("read","",0).contains("Autor"))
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
