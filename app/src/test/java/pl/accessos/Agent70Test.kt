package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Agent70Test {
    private val request = "now.battery,agenda.today,notifications.calls"
    private val grants = listOf("agenda","notifications")

    @Test fun parallelReadsJoinInRequestOrderAndRecheckRevocation() {
        val gate=java.util.concurrent.CountDownLatch(3)
        val active=java.util.concurrent.atomic.AtomicBoolean(true)
        val ordered=ReadSequence70.run(request,grants,active::get,{grants},concurrent=true) {
            gate.countDown()
            if(gate.await(3,java.util.concurrent.TimeUnit.SECONDS)) LocalEvidence70(it,true) else null
        }
        assertEquals(request.split(','),ordered?.evidence?.map{ it?.speech })
        assertNull(ReadSequence70.run(request,grants,active::get,{grants},concurrent=true) {
            if(it=="agenda.today") active.set(false)
            LocalEvidence70(it,true)
        })
    }

    @Test fun exactScopeAndNoForeignOperation() {
        assertTrue(ReadSequence70.allowed(request,grants))
        assertFalse(ReadSequence70.allowed(request,grants.drop(1)))
        for (invalid in listOf("agenda.today", "agenda.today,agenda.tomorrow", "now.battery,now.storage",
            "agenda.today,notifications.read", "agenda.today,mail.thread", "agenda.today,proposal.reminder",
            "agenda.today,now.battery,now.battery", "agenda.today,now.time,now.model,now.date,now.storage"))
            assertFalse(invalid,ReadSequence70.valid(invalid))
    }

    @Test fun partialEvidenceIsNotAClaimOrACachedPrivateResult() {
        val batch=ReadSequence70.run(request,grants,{true},{grants}) {
            if(it=="agenda.today") null else LocalEvidence70(it,true)
        }!!
        assertEquals(Outcome70.PARTIAL,batch.status)
        assertEquals(listOf("now.battery","notifications.calls"),batch.evidence.filterNotNull().map{it.speech})
        val session=MilaSession(online=true)
        val id=session.begin("Cel testowy")
        session.event(id,MilaFrame("bundle",request),listOf("local"))
        session.event(id,MilaFrame("done"),listOf("local"))
        assertTrue(session.played(id))
        assertTrue(session.history.isEmpty())
    }

    @Test fun revokeOrStopDiscardsEvenTheLastResult() {
        for(stop in listOf(true,false)) {
            var active=true
            var offered=grants
            val calls=mutableListOf<String>()
            val batch=ReadSequence70.run(request,grants,{active},{offered}) {
                calls.add(it)
                if(stop) active=false else offered=emptyList()
                LocalEvidence70("Prywatny odczyt",true)
            }
            assertNull(batch)
            assertEquals(listOf("now.battery"),calls)
        }
    }

    @Test fun structuralProgressCannotIncludeTextOrOverstateGoals() {
        assertEquals("1.2.1.1.0.0",Progress70.encode(2,1,true,0,false))
        assertThrows(IllegalArgumentException::class.java){ Progress70.encode(3,5,false,0,true) }
    }

    @Test fun onlyMostRecentPauseCanResumeAndRevocationErasesTheCandidate() {
        val bookmark=MilaBookmark()
        val memory=MilaMemory()
        val pending=memory.prepare("now.battery"){ "Odczyt." }
        bookmark.pausePrivate(listOf("Prywatny."),setOf("agenda"),pending)
        bookmark.start("Objaśnienie.")
        bookmark.pause(emptyList())
        assertNull(bookmark.takePrivate { true })
        assertEquals(listOf("Objaśnienie."),bookmark.take())
        bookmark.start("Stary tekst.")
        bookmark.pause(emptyList())
        bookmark.pausePrivate(listOf("Prywatny."),setOf("agenda"),pending)
        assertTrue(bookmark.take().isEmpty())
        assertSame(pending,bookmark.takePrivate { true }?.reading)
        bookmark.pausePrivate(listOf("Prywatny."),setOf("agenda"),pending)
        assertNull(bookmark.takePrivate { false })
        assertFalse(bookmark.available)
        assertNull(bookmark.takePrivate { true })
    }

    @Test fun changingRecipientRequiresADistinctRouteAndGrantScope() {
        val old=Recipient70.parse("qwen-sg")
        val tag="a".repeat(64)+".RHJ1Z2k.RXVyb3Bh"
        val new=Recipient70.parse(tag)
        assertEquals("Drugi",new.name)
        assertEquals("Europa",new.region)
        assertEquals("/v2/agent",new.route("/v2/turn"))
        assertEquals("/v2/turn",old.route("/v2/turn"))
        assertEquals("/v1/speech",new.route("/v1/speech"))
        assertNotEquals(old.store("pilot61"),new.store("pilot61"))
        assertThrows(IllegalArgumentException::class.java){new.route("/v1/turn")}
        for(bad in listOf("other",tag+".",tag.replace("RHJ1Z2k","Cg"),tag.replace("RHJ1Z2k","Lw")))
            assertThrows(IllegalArgumentException::class.java){Recipient70.parse(bad)}
    }
}