package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ControlProfile101Test {
    @Test fun audioGuardWaitsForPlaybackAndCountsTerminalFrameSeparately() {
        assertTrue(localPlaybackDeadline101(24000*31,24000) > 31_000L)
        assertTrue(localPlaybackDeadline101(24000*31,24000) < 60_000L)
        assertTrue(MilaWire.room101("done",24,true))
        assertFalse(MilaWire.room101("say",24,true))
        assertFalse(MilaWire.room101("say",4,false))
        assertTrue(MilaWire.room101("done",4,false))
    }

    @Test fun negotiatedTaskKeepsItsFirstStartAndOriginalAppCeiling() {
        val tools = mutableListOf("control61", "app_clock")
        val task = Task50("Odczytaj próbę", tools)
        assertNull(task.controlCeiling101)
        tools += "app_calendar"
        task.acceptControl101(1_000L)
        task.acceptControl101(64_000L)
        assertEquals(1_000L, task.controlStarted101)
        assertEquals(ControlProfile101.STANDARD, task.controlCeiling101)
        assertEquals(ControlProfile101.SIMPLE, task.controlCeiling101!!.forGoals(1))
        assertEquals(ControlProfile101.STANDARD, task.controlCeiling101!!.forGoals(4))
        assertEquals(ControlProfile101.STANDARD, task.controlCeiling101!!.forGoals(10))
        assertThrows(IllegalArgumentException::class.java) { task.controlCeiling101!!.forGoals(11) }

        val multi = Task50("Odczytaj próbę", listOf("control61", "app_clock", "app_calendar"))
        multi.acceptControl101(2_000L)
        assertEquals(ControlProfile101.COMPLEX, multi.controlCeiling101!!.forGoals(20))
    }

    @Test fun activeProfileUsesOnlyTheAppsInTheValidatedPlan() {
        val grants = mapOf(
            "clock" to Grant61("test.clock", "a", 1, "Zegar", Access61.READ),
            "calendar" to Grant61("test.calendar", "b", 1, "Kalendarz", Access61.READ)
        )
        val task = Task50("Odczytaj próbę", listOf("control61", "app_clock", "app_calendar"))
        task.acceptControl101(1_000L)
        val plan = listOf(Subgoal61("a", "clock", "Pierwszy odczyt"), Subgoal61("b", "clock", "Drugi odczyt"))
        val multi = plan.take(1) + plan.last().copy(app = "calendar")
        val read = Task50("Odczytaj próbę", listOf("app_clock"))
        read.acceptControl101(1_000L)
        val single = Scope61.parse("clock", read, grants)
        assertEquals(ControlProfile101.SIMPLE, single.control101)
        val control = Scope61.parse("clock", task, grants)
        assertEquals(ControlProfile101.STANDARD, control.control101)
        assertEquals(Access61.READ, control.grants.getValue("clock").mode)
        val standard = Scope61.fromPlan(plan, "clock", grants, task.controlCeiling101)
        assertEquals(listOf(35, 3), listOf(standard.steps, standard.control101!!.replans))
        assertEquals(setOf("clock"), standard.grants.keys)
        val complex = Scope61.fromPlan(multi, "clock", grants, task.controlCeiling101)
        assertEquals(listOf(80, 5), listOf(complex.steps, complex.control101!!.replans))
        assertThrows(IllegalArgumentException::class.java) {
            Scope61.fromPlan(multi, "clock", grants, ControlProfile101.STANDARD)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Scope61.fromPlan(multi, "clock", grants - "calendar", task.controlCeiling101)
        }
        assertEquals(18, Scope61.fromPlan(multi, "clock", grants).steps)
        assertEquals(1_000L, task.controlStarted101)
    }

    @Test fun budgetsNeverStartAgainAfterPlanningOrPausing() {
        val simple = ControlProfile101.SIMPLE
        assertEquals(119_000L, simple.remainingTime(1_000L, 2_000L))
        assertEquals(0L, simple.remainingTime(1_000L, 121_000L))
        assertEquals(0L, simple.remainingTime(1_000L, 999L))
        assertEquals(listOf(12, 35, 80), ControlProfile101.entries.map { it.steps })
        assertEquals(listOf(4, 10, 20), ControlProfile101.entries.map { it.goals })
        assertEquals(listOf(2, 3, 5), ControlProfile101.entries.map { it.replans })
        assertEquals(listOf(120_000L, 300_000L, 900_000L), ControlProfile101.entries.map { it.ms })
    }

    @Test fun onlyAnExtendedProgressPacketMayDescribeMoreThanSixGoalsAndTwoReplans() {
        assertEquals("2.12.8.1.4.0", Progress70.encode101(12, 8, true, 4, false, ControlProfile101.COMPLEX))
        assertThrows(IllegalArgumentException::class.java) {
            Progress70.encode101(12, 9, true, 4, false, ControlProfile101.COMPLEX)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Progress70.encode101(5, 5, true, 4, false, ControlProfile101.STANDARD)
        }
        assertThrows(IllegalArgumentException::class.java) { Progress70.encode(12, 8, true, 4, false) }
    }

    @Test fun longerPlansStillRequireOriginalApplicationGrantsAndBoundProofDisclosure() {
        val plan = (1..11).map { Subgoal61("g$it", "clock", "Wybierz pozycję $it") }
        assertNull(Planner61.create(plan, "clock", setOf("clock")))
        assertNotNull(Planner61.create(plan, "clock", setOf("clock"), control101 = ControlProfile101.COMPLEX))
        val foreign = plan.dropLast(1) + plan.last().copy(app = "calendar")
        val tooManyProofs = plan.dropLast(1) + plan.last().copy(dependsOn = plan.take(6).map { it.id })
        assertNull(Planner61.create(foreign, "clock", setOf("clock"), control101 = ControlProfile101.COMPLEX))
        assertNull(Planner61.create(tooManyProofs, "clock", setOf("clock"), control101 = ControlProfile101.COMPLEX))
    }

    @Test fun extraReplansDiscardTheSameActionAndTheNextOfferStillHonorsStop() {
        val profile = ControlProfile101.STANDARD
        val runtime = Runtime60(profile.steps, profile.ms, control101 = profile) { 0L }
        val item = Item60("n01", "Fikcyjny przycisk", "button", "", Box60(3, 10, 98, 50), listOf("click"))
        val screen = View60("test.one", 7, 42, 100, 100, listOf(item))
        val click = Move60("click", "n01")
        assertTrue(runtime.observe(screen))
        runtime.sent(screen, click)
        repeat(profile.replans) {
            assertTrue(runtime.observe(screen))
            assertFalse(runtime.allows(screen, click))
            assertTrue(runtime.replan(screen, click))
        }
        assertTrue(runtime.observe(screen))
        assertFalse(runtime.replan(screen, click))
        assertEquals("2.7.3.1.3.0", runtime.progress70(7, 3))
        runtime.stop()
        assertFalse(runtime.allows(screen, Move60("done", "n01")))
        assertFalse(runtime.observe(screen))
    }

    @Test fun largeNavigationFrameRequiresTheExtendedSession() {
        val route = "clock|" + "x".repeat(2200)
        val legacy = MilaSession(online = true)
        val extended = MilaSession(online = true, extended101 = true)
        val oldTask = legacy.begin("Odczytaj próbę")
        val newTask = extended.begin("Odczytaj próbę")
        assertThrows(IllegalArgumentException::class.java) {
            legacy.event(oldTask, MilaFrame("navigate", route), listOf("local"))
        }
        extended.event(newTask, MilaFrame("navigate", route), listOf("local"))
        extended.event(newTask, MilaFrame("done"), listOf("local"))
        assertEquals(route, extended.command(newTask)?.value)
        val next = extended.begin("Odczytaj próbę ponownie")
        val tooLong = "clock|" + "x".repeat(ControlProfile101.MAX_ROUTE_LENGTH)
        assertThrows(IllegalArgumentException::class.java) {
            extended.event(next, MilaFrame("navigate", tooLong), listOf("local"))
        }
    }
}
