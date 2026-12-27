package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Planner61Test {
    @Test fun anUncitedReadCannotTurnARejectedParentIntoCompletedEvidence() {
        val v=screen.copy(items=listOf(item.copy(state="parent=n99")))
        assertNull(ScreenReading60.capture(v,item.id))
        val p=create(source,other.copy(dependsOn=listOf("A")))!!
        assertFalse(p.verify("one",v,v,read))
        assertEquals("A",p.current!!.id)
    }

    @Test fun clockShapedLabelMightBeAnAlarmOrAnotherCity() {
        val p=create(source,other.copy(dependsOn=listOf("A")))!!
        val first=screen.copy(items=listOf(item.copy(text="9:35 PM",role="Label")))
        assertTrue(p.verify("one",first,first,read,cited=true))
        assertTrue(p.context().last().contains("na ekranie widniała godzina"))
        assertTrue(p.verify("one",screen,screen,read))
        assertFalse(p.report().contains("była godzina"))
    }

    @Test fun changingTimeIsBoundToTheReadingEvenWithAPixelWitness() {
        for (visual in listOf(false,true)) {
            val p=create(source,other.copy(dependsOn=listOf("A")))!!
            val clock=item.copy(text="9:35 PM",role="TextClock")
            val v=screen.copy(items=listOf(clock))
            val move=if(visual)image.copy(value=clock.text) else read
            assertTrue(p.verify("one",v,v,move,pixelsVerified=visual))
            assertTrue(p.context().last().contains("W chwili odczytu"))
        }
    }

    @Test fun identityMarkersCannotEnterTheScreenProjection() {
        for(s in listOf("Klucz API test","API_KEY","api-key","Klucz\u200b_API", "API   key")) {
            val node=item.copy(text=s)
            val v=screen.copy(items=listOf(node))
            assertTrue(s,Guard60.privateText(s))
            assertTrue(s,Disclosure62.exposed(v).isEmpty())
            assertNull(ScreenReading60.capture(v,node.id))
        }
    }

    @Test fun aMatchingImageLabelWithAmbiguousIdCannotBeVerified() {
        val v=screen.copy(items=listOf(item,item.copy(text="Inny",box=Box60(3,55,65,88))))
        assertNull(Visual61.read(v,image))
    }

    @Test fun sentenceSeparatorDoesNotBecomeASeparateSpokenDot() {
        val p=create(source,other)!!
        val first=screen.copy(items=listOf(item.copy(text="Odczyt.")))
        assertTrue(p.verify("one",first,first,read))
        assertTrue(p.verify("one",screen,screen,read))
        assertEquals("Odczytałam kolejno. Odczyt. Lipa",p.report())
    }

    private val source = Subgoal61("A", "one", "Pierwszy odczyt")
    private val other = Subgoal61("B", "one", "Niezależny odczyt")
    private val final = Subgoal61("C", "two", "Ostatni odczyt", listOf("A", "B"))
    private val packages = mutableMapOf("one" to "test.a", "two" to "test.b")
    private val item = Item60("n01", "Lipa", "Label", "", Box60(3, 5, 65, 28), emptyList())
    private val screen = View60("test.a", 7, 42, 100, 100, listOf(item))
    private val read = Move60("done", item.id)
    private val image = Move60("read_image", value = "Lipa", box = item.box)
    private fun create(vararg goals: Subgoal61) =
        Planner61.create(goals.toList(), "one", packages.keys, packages)

    @Test fun citedClockInEarlierStepCarriesTimeOfObservationInsteadOfAClaimAboutNow() {
        val p=create(source,other.copy(dependsOn=listOf("A")))!!
        val first=screen.copy(items=listOf(item.copy(text="9:35 PM",role="TextClock")))
        assertTrue(p.verify("one",first,first,read,cited=true))
        assertTrue(p.context().last().contains("W chwili odczytu"))
        assertTrue(p.verify("one",screen,screen,read))
        assertTrue(p.report().contains("W chwili odczytu na ekranie widniała godzina dwudziesta pierwsza trzydzieści pięć"))
    }

    @Test fun invalidGraphOrGrantRejectsTheEntireProposalBeforeAnyAction() {
        assertNull(create())
        assertNull(create(source, source))
        assertNull(create(source, final))
        assertNull(create(source.copy(dependsOn = listOf("A"))))
        assertNull(create(source, other.copy(dependsOn = listOf("C")), final))
        assertNull(create(source, other.copy(dependsOn = listOf("A", "A"))))
        assertNull(create(source.copy(app = "two")))
        assertNull(create(source.copy(objective = " ")))
        assertNull(create(source.copy(objective = "x".repeat(161))))
        assertNull(create(source.copy(objective = "x\ny")))
        assertNull(create(source.copy(id = "x=y")))
        assertNull(create(source.copy(objective = "PIN 1234")))
        assertNull(create(*(1..7).map { source.copy(id = "a$it") }.toTypedArray()))
        assertNull(Planner61.create(listOf(source, other, final), "one", setOf("one"), packages))
        assertNull(Planner61.create(listOf(source), "one", setOf("one"), emptyMap()))
        assertNotNull(create(source, final, other))
    }

    @Test fun stableGraphOrderOnlyReleasesSubgoalsWithConfirmedPrerequisites() {
        val deps = mutableListOf("A", "B")
        val p = create(source, final.copy(dependsOn = deps), other)!!
        deps.clear()
        packages["two"] = "wrong"
        assertEquals(source, p.current)
        assertTrue(p.verify("one", screen, screen, read))
        assertEquals(other, p.current)
        assertTrue(p.context().none { "Lipa" in it })
        val another = screen.copy(items = listOf(item.copy(text = "Dąb")))
        assertTrue(p.verify("one", another, another, read))
        assertEquals(final, p.current)
        assertTrue(p.context().any { "Lipa" in it })
        assertTrue(p.context().any { "Dąb" in it })
        assertTrue(p.context().all { it.length <= 160 && "test." !in it && "n01" !in it })
        assertFalse(p.verify("two", screen, screen, read))
        val last = screen.copy(pkg = "test.b", items = listOf(item.copy(text = "Sosna")))
        assertTrue(p.verify("two", last, last, read))
        assertNull(p.current)
        assertEquals(Outcome61.COMPLETED, p.outcome)
        assertFalse(p.verify("two", last, last, read))
        assertTrue(p.context().isEmpty())
        assertTrue(listOf("Lipa", "Dąb", "Sosna").all { it in p.report() })
    }

    @Test fun staleAmbiguousOrSecretDataAndActionAcceptanceNeverReleaseACheckpoint() {
        val p = create(source)!!
        assertFalse(p.verify("one", screen, null, read))
        assertFalse(p.verify("two", screen, screen, read))
        assertFalse(p.verify("one", screen, screen.copy(window = 9), read))
        assertFalse(p.verify("one", screen, screen, read.copy(op = "click")))
        assertFalse(p.verify("one", screen, screen, read.copy(value = "potwierdzam")))
        for (items in listOf(listOf(item, item), listOf(item.copy(text = "")),
            listOf(item.copy(text = "PIN 5678")), listOf(item.copy(role = "ocr")))) {
            val v = screen.copy(items = items)
            assertFalse(p.verify("one", v, v, read))
        }
        assertEquals(Outcome61.BLOCKED, p.outcome)
        assertEquals(source, p.current)
        assertFalse("5678" in p.report())
    }

    @Test fun partialIsExplicitAndAStoppedSessionCannotResumeOrRevealEvidence() {
        val p = create(source, other)!!
        assertTrue(p.verify("one", screen, screen, read))
        assertTrue(p.pause())
        assertFalse(p.resume("two"))
        assertFalse(p.verify("one", screen, screen, read))
        assertTrue(p.context().isEmpty())
        assertTrue(p.resume("one"))
        assertEquals(other, p.current)
        assertEquals(Outcome61.PARTIAL, p.outcome)
        assertTrue("Lipa" in p.report() && "1 z 2" in p.report())
        p.stop()
        assertFalse(p.resume("one"))
        assertFalse(p.verify("one", screen, screen, read))
        assertTrue(p.context().isEmpty())
        assertNull(p.current)
        assertTrue(p.report().isEmpty())
    }

    @Test fun pixelsAloneDoNotConfirmModelTextOrDisambiguateTwoMatchingLabels() {
        val p = create(source)!!
        assertFalse(p.verify("one", screen, screen, image))
        assertFalse(p.verify("one", screen, screen, image.copy(box = Box60(0,0,100,100)), true))
        assertFalse(p.verify("one", screen, screen, image.copy(value = "Buk"), true))
        assertFalse(p.verify("one", screen, screen, image.copy(box = Box60(10,55,50,80)), true))
        val twice = screen.copy(items = listOf(item, item.copy(id = "n02")))
        assertFalse(p.verify("one", twice, twice, image, true))
        assertTrue(p.report().contains("obraz"))
        assertFalse("Buk" in p.report())
        assertTrue(p.verify("one", screen, screen, image, true))
        assertTrue("Lipa" in p.report())
        assertEquals(Outcome61.COMPLETED, p.outcome)
    }
}
