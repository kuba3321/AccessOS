package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Mail50ThreadTest {
    private fun row(id: String, thread: String = "wybrany", subject: String = "Re: [AccessOS] Próba",
                    body: String = "", labels: Set<String> = emptySet()) =
        Mail48Message(id, "Autor $id", subject, body, thread, labels)

    private val calls = mutableListOf<String>()
    private var entries = listOf(row("b"), row("c"))
    private var load: (String) -> Mail48Message = { id ->
        row(id, body = if (id == "b") "Zapisy na kurs." else "Odpowiedź $id.")
    }
    private val source = object : Mail48Source {
        override fun list(query: String) = listOf("a", "b")
        override fun get(id: String, full: Boolean): Mail48Message {
            if (!full) return if (id == "a") row(id, "inny") else row(id)
            calls.add(id)
            return load(id)
        }
        override fun thread(threadId: String): List<Mail48Message> {
            calls.add("thread $threadId")
            return entries
        }
        override fun cancel() { calls.add("STOP") }
    }
    private val mail = Mail48(source).also { it.ask("search","",0) }

    @Test fun selectedThreadKeepsAnchor() {
        val reply = mail.ask("thread", "", 2)
        assertTrue(reply.contains("Wątek") && reply.contains("Odpowiedź c."))
        assertTrue(reply.indexOf("Zapisy na kurs.") in 0 until reply.indexOf("Odpowiedź c."))
        assertEquals(listOf("thread wybrany", "b", "c"), calls)
        calls.clear()
        assertTrue(mail.ask("find", "kurs", 0).contains("Zapisy na kurs."))
        assertTrue(calls.isEmpty())
        assertTrue(mail.ask("thread", "", 0).contains("Odpowiedź c."))
        assertEquals(listOf("thread wybrany", "c"), calls)
    }

    @Test fun fullReaderStartsAtOldestAndContinuesPastFiveWithoutSkippingLongBodies() {
        entries = listOf("r1","r2","r3","r4","r5","b","r7").map { row(it) }
        load = { id -> row(id,body = if(id=="r1") "start " + "x".repeat(13000) + " koniec" else "List $id.") }
        val full=Mail48(source,refresh=true)
        full.ask("search","",0)
        val answers = mutableListOf(full.ask("thread","",2))
        assertTrue(answers.first().contains("start"))
        repeat(15) { if(!answers.last().contains("List r7.")) answers += full.ask("next","",0) }
        val text=answers.joinToString("")
        assertTrue(text.contains("koniec"))
        assertEquals(13000,text.count { it=='x' })
        assertTrue(text.indexOf("koniec") < text.indexOf("List r2."))
        assertTrue(text.indexOf("List b.") in 1 until text.indexOf("List r7."))
        calls.clear()
        full.ask("next","",0)
        assertTrue(calls.isEmpty())
    }

    @Test fun differentMessageOrChangedOrderInvalidatesRemainingReading() {
        for(changeBody in listOf(true,false)) {
            entries=listOf(row("b"), row("c"))
            load = { id -> row(id,body="x".repeat(13000)+" koniec") }
            val full=Mail48(source,refresh=true)
            full.ask("search","",0)
            assertTrue(full.ask("thread","",2).contains("xxx"))
            if(changeBody) load={ id -> row(id,body="x".repeat(13000)+" poufne") }
            else entries=entries.reversed()
            val answer=full.ask("next","",0)
            assertFalse(answer.contains("xxx") || answer.contains("poufne"))
            assertTrue(answer.contains("zmien",true))
        }
    }

    @Test fun noBodyFetchedUntilAllThreadMetadataMatches() {
        for (invalid in listOf(
            emptyList(), listOf(row("c")), listOf(row("b"), row("b")),
            listOf(row("b"),row("c", "inny")),
            listOf(row("b"),row("c", subject = "AccessOSXYZ")),
            listOf(row("b"),row("c", labels = setOf("TRASH"))),
            listOf(row("b"),row("c", labels = setOf("SPAM"))),
            listOf(row("b"),row("c", labels = setOf("DRAFT"))),
            listOf(row("b"),row("../x"))
        )) {
            entries = invalid
            mail.ask("search","",0)
            calls.clear()
            val reply = mail.ask("thread","",2)
            assertFalse(reply.contains("Autor") || reply.contains("kurs") || reply.contains("Odpowiedź c."))
            assertEquals(listOf("thread wybrany"), calls)
        }
    }

    @Test fun longThreadIsBoundedAnnouncedAndIncludesAnchor() {
        entries = listOf("r1","r2","r3","r4","r5","b","r7").map { row(it) }
        val reply = mail.ask("thread","",2)
        assertEquals(listOf("thread wybrany","r3","r4","r5","b","r7"), calls)
        assertTrue(reply.contains("od 3 do 7 z 7") && reply.contains("Zapisy na kurs."))
        assertFalse(reply.contains("Autor r1"))
        entries = listOf("b","r2","r3","r4","r5","r6","r7").map { row(it) }
        assertTrue(mail.ask("thread","",2).contains("od 1 do 5 z 7"))
    }

    @Test fun changedBodyIdentityDoesNotReturnPartialContent() {
        for (invalid in listOf(row("c", "inny"), row("d"), row("c", subject = "Inne"),
            row("c", labels = setOf("TRASH")))) {
            load = { id -> if (id == "c") invalid else row(id, body = "Sekret") }
            mail.ask("search","",0)
            calls.clear()
            val reply = mail.ask("thread","",2)
            assertEquals(listOf("thread wybrany", "b", "c"), calls)
            assertFalse(reply.contains("Autor") || reply.contains("Sekret"))
            assertFalse(mail.ask("read","",0).contains("Sekret"))
        }
    }

    @Test fun stopInterruptsBetweenBodiesAndDropsLateResult() {
        load = { id -> mail.cancel(); row(id, body = "Sekret") }
        val reply = mail.ask("thread","",2)
        assertTrue(reply.contains("zatrzymany"))
        assertFalse(reply.contains("Sekret") || reply.contains("Autor"))
        mail.ask("thread","",2)
        assertEquals(listOf("thread wybrany","b","STOP"), calls)
    }

    @Test fun failedSecondMessageNeedsFreshSearch() {
        load = { id -> if (id == "c") throw java.io.IOException("Sekret") else row(id, body = "Pierwsza") }
        val reply = mail.ask("thread","",2)
        assertFalse(reply.contains("Sekret") || reply.contains("Pierwsza"))
        assertTrue(reply.contains("połącze",true))
        assertEquals(listOf("thread wybrany","b","c"), calls)
        assertFalse(mail.ask("read","",2).contains("Pierwsza"))
        mail.ask("search","",0)
        assertTrue(mail.ask("read","",2).contains("Pierwsza"))
    }

    @Test fun privateReadingSplitsThreadIntoResumableSentencesWithoutRefetching() {
        val chunks = privateChunks(mail.ask("thread","",2))
        val i = chunks.indexOf("Zapisy na kurs.")
        assertTrue(i >= 0)
        assertTrue(chunks.indexOf("Odpowiedź c.") > i)
        assertTrue(chunks.all { it.length <= 280 })
        assertEquals(listOf("thread wybrany","b","c"), calls)
    }
}
