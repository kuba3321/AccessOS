package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Planner61Split104Test {
    private val packages=mapOf("a" to "test.a","b" to "test.b")
    private val first=Subgoal61("h1","a","Pierwszy odczyt")
    private val second=Subgoal61("B","a","Drugi odczyt",listOf(first.id))
    private val third=Subgoal61("C","b","Odczyt w drugiej aplikacji",listOf(second.id))
    private val extra="Odczytaj opis kolumny"
    private val item=Item60("n01","Lipa","Label","",Box60(3,5,65,28),emptyList())
    private val view=View60("test.a",7,42,100,100,listOf(item))
    private val read=Move60("done",item.id)
    private fun screen(text:String)=view.copy(items=listOf(item.copy(text=text)))
    private fun plan(vararg goals:Subgoal61, profile:ControlProfile101?=ControlProfile101.STANDARD)=
        requireNotNull(Planner61.create(goals.toList(),"a",packages.keys,packages,profile))
    private fun Planner61.prove(v:View60)=verify("a",v,v,read,cited=true)

    @Test fun splitKeepsOldPrerequisitesAndGivesFullLocalEvidenceOnlyToItsParent() {
        val p=plan(first,second,third)
        val shape=p.shape83.toList()
        assertTrue(p.prove(view))
        assertTrue(p.canSplit104)
        assertTrue(p.split104(extra){ count ->
            assertEquals(3,count)
            assertEquals(second,p.current)
            assertEquals(2,p.remaining)
            true
        })
        val helper=checkNotNull(p.current)
        assertTrue(p.helper104)
        assertEquals("a",helper.app)
        assertTrue(helper.id !in listOf(first.id,second.id,third.id))
        assertTrue(helper.id.matches(Regex("[A-Za-z0-9_-]{1,24}")))
        assertEquals(listOf(extra),p.context())
        assertEquals(3,p.remaining)
        assertEquals(1,p.index83)
        val full="Fikcyjna próbka ".repeat(13)+"koniec"
        assertTrue(p.prove(screen(full)))
        assertFalse(p.helper104)
        assertEquals(second.copy(dependsOn=second.dependsOn+helper.id),p.current)
        assertEquals(listOf(second.objective,"h1 — Lipa",helper.id+" — "+full),p.context())
        assertEquals(shape,p.shape83)
        assertEquals(1,p.completed83)
        assertEquals(1,p.completed)
        assertTrue(p.report().contains("1 z 3"))
        assertFalse(p.report().contains(full))
        assertTrue(p.prove(screen("Buk")))
        assertEquals(listOf(third.objective,"B — Buk"),p.context())
        val other=screen("Dąb").copy(pkg="test.b")
        assertTrue(p.verify("b",other,other,read,cited=true))
        assertEquals("Odczytałam kolejno. Lipa. Buk. Dąb",p.report())
        assertEquals(3,p.completed)
        assertEquals(7,p.completed83)
        assertFalse(p.canSplit104)
    }

    @Test fun noProposedTextGestureImageOrUncitedReadCanCompleteTheHelper() {
        val p=plan(first,third.copy(dependsOn=emptyList()))
        assertTrue(p.split104(extra){true})
        assertFalse(p.canSplit104)
        assertNull(p.alternativeApp)
        assertFalse(p.defer{throw AssertionError("must not switch apps")})
        assertFalse(p.split104("Dalszy krok"){throw AssertionError("nested split")})
        assertFalse(p.verify("a",view,view,read))
        assertFalse(p.verify("a",view,view,read.copy(op="click"),cited=true))
        assertFalse(p.verify("a",view,view,Move60("read_image",value=item.text,box=item.box),true))
        assertFalse(p.verify("a",view,screen("Inny"),read,cited=true))
        val other=view.copy(pkg="test.b")
        assertFalse(p.verify("b",other,other,read,cited=true))
        assertFalse(p.prove(screen("PIN 1234")))
        assertTrue(p.prove(view))
        assertEquals(Outcome61.BLOCKED,p.outcome)
        assertEquals(0,p.completed)
        assertEquals("Nie potwierdziłam żadnego odczytu.",p.report())
        assertFalse(p.canSplit104)
        assertFalse(p.defer{throw AssertionError("do not detach helper from parent")})
        assertTrue(p.prove(screen("Buk")))
        assertFalse(p.split104(extra){throw AssertionError("reuse")})
    }

    @Test fun helperDoesNotAlterCapsuleOrResumeOrdinalsOrSkipAFreshObservation() {
        val p=plan(first,second)
        val turns=listOf("Sprawdź pozycje")
        assertTrue(p.split104(extra){true})
        val uncertain=checkNotNull(p.capsule96(turns,true))
        assertEquals(setOf(first.id),uncertain.uncertain)
        assertTrue(uncertain.ready.isEmpty())
        val runtime=Runtime60 {0L}
        assertTrue(runtime.observe(view))
        assertTrue(runtime.pause())
        assertTrue(p.pause())
        assertTrue(runtime.resume())
        assertFalse(p.resume("b"))
        assertTrue(p.resume("a"))
        assertTrue(p.context().isEmpty())
        assertFalse(p.prove(view))
        assertFalse(p.restore(runtime))
        assertTrue(runtime.observe(view))
        assertTrue(p.restore(runtime))
        assertTrue(runtime.history().any { "Punkt 1 z 2" in it && "Potwierdzono 0" in it })
        assertTrue(p.helper104)
        assertTrue(p.prove(view))
        val capsule=checkNotNull(p.capsule96(turns,false))
        assertTrue(capsule.completed.isEmpty())
        assertEquals(listOf(first,second),capsule.remaining)
        assertEquals(listOf(first.objective),capsule.goals)
        assertTrue(runtime.pause())
        assertTrue(p.pause())
        assertTrue(p.context().isEmpty())
        assertTrue(runtime.resume())
        assertTrue(p.resume("a"))
        assertFalse(p.prove(view))
        assertTrue(runtime.observe(view))
        assertTrue(p.restore(runtime))
        assertTrue(p.context().last().endsWith("Lipa"))
        p.stop()
        assertTrue(p.context().isEmpty())
        assertFalse(p.helper104)
        assertNull(p.capsule96(turns,false))
        assertFalse(p.split104(extra){throw AssertionError("stopped")})
    }

    @Test fun splitIsAtomicAndRejectsLateBudgetApprovalAfterStopOrPause() {
        val p=plan(first,second)
        assertFalse(p.split104(extra){false})
        assertEquals(first,p.current)
        assertEquals(2,p.remaining)
        assertTrue(p.canSplit104)
        assertFalse(p.split104(extra){
            assertFalse(p.split104("Podział wewnętrzny"){throw AssertionError("reentry")})
            assertFalse(p.prove(view))
            p.pause()
        })
        assertFalse(p.canSplit104)
        assertFalse(p.split104(extra){throw AssertionError("paused")})
        assertTrue(p.resume("a"))
        assertFalse(p.canSplit104)
        assertEquals(first,p.current)
        val stopped=plan(first)
        assertFalse(stopped.split104(extra){stopped.stop();true})
        assertEquals(Outcome61.STOPPED,stopped.outcome)
        assertNull(stopped.current)
        assertEquals(0,stopped.remaining)
    }

    @Test fun originalProfileTotalDependenciesAndDeferralBoundTheExpansion() {
        val legacy=plan(first,profile=null)
        assertFalse(legacy.split104(extra){throw AssertionError("no negotiated control")})
        val full=plan(*(1..4).map { first.copy(id="g$it") }.toTypedArray(),profile=ControlProfile101.SIMPLE)
        assertTrue(full.prove(view))
        assertFalse(full.canSplit104)
        val previous=(1..5).map { first.copy(id="g$it") }
        val blocked=plan(*previous.toTypedArray(),second.copy(dependsOn=previous.map {it.id}))
        repeat(5){assertTrue(blocked.prove(view))}
        assertFalse(blocked.split104(extra){throw AssertionError("sixth prerequisite")})
        val postponed=plan(first,third.copy(dependsOn=emptyList()))
        assertTrue(postponed.defer{true})
        assertFalse(postponed.canSplit104)
        assertFalse(postponed.split104(extra){throw AssertionError("postponed")})
    }

    @Test fun unsafeOrDuplicateObjectivesNeverReachBudgetCheck() {
        val p=plan(first,second)
        for(value in listOf("", " ", "Lipa\nBuk","Hasło testowe","1 2 3 4","Usuń pozycję",
            "nikt@example.test","Las ".repeat(30)+"A","pierwszy  ODCZYT!","Drugi odczyt")){
            assertFalse(value,p.split104(value){throw AssertionError("invalid objective")})
            assertEquals(first,p.current)
        }
        assertTrue(p.split104("Las ".repeat(29)+"Dąby"){true})
    }

    @Test fun twoParentsReceiveDistinctEvidenceAndConsumeTheOriginalCeiling() {
        val p=plan(first,second,profile=ControlProfile101.SIMPLE)
        assertTrue(p.split104(extra){it==3})
        val id=checkNotNull(p.current).id
        assertTrue(p.prove(view))
        assertTrue(p.prove(screen("Dąb")))
        assertFalse(p.split104(extra.uppercase()+"!"){throw AssertionError("duplicate")})
        assertTrue(p.split104("Odczytaj jednostkę"){it==2})
        assertNotEquals(id,p.current?.id)
        assertEquals(listOf("Odczytaj jednostkę"),p.context())
        assertTrue(p.prove(screen("Klon")))
        assertTrue(p.context().last().endsWith("Klon"))
        assertTrue(p.context().none { "Lipa" in it })
        assertTrue(p.prove(screen("Buk")))
        assertEquals("Odczytałam kolejno. Dąb. Buk",p.report())
        val limited=plan(first,second,second.copy(id="D"),profile=ControlProfile101.SIMPLE)
        assertTrue(limited.split104(extra){it==4})
        assertTrue(limited.prove(view))
        assertTrue(limited.prove(screen("Dąb")))
        assertFalse(limited.canSplit104)
    }

    @Test fun checkBothBoundariesOfPrivateFragmentsAndKeepGraphOnBudgetError() {
        val p=plan(first.copy(objective="Odczytaj 12"))
        assertFalse(p.split104("34 wyniki"){throw AssertionError("joined digits")})
        assertFalse(p.split104(extra){throw IllegalStateException("expired")})
        assertEquals(1,p.remaining)
        assertTrue(p.canSplit104)
        assertTrue(p.split104(extra){true})
    }
}
