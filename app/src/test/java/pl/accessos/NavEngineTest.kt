package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import java.util.PriorityQueue

class NavEngineTest {
    private val home = NavSnapshot(NavFrame(emptyList(), scroll = false, opened = false), 81, 0)
    private fun screen(title: String, scroll: Boolean = false) = NavSnapshot(
        NavFrame(listOf(NavItem("n01", title, false), NavItem("n02", "Szczegóły", true),
            NavItem("n03", "Wstecz", true)), scroll, true), 7, 1
    )
    private val menu = screen("Menu")
    private val details = screen("Informacja")
    private val click = NavStep("click", "n02")
    private val back = NavStep("click", "n03")
    private val done = NavStep("done", "n01")

    private data class Due(val at: Long, val task: () -> Unit)

    private class Driver(var visible: NavSnapshot?) : NavSurface {
        private var now = 0L
        private val events = PriorityQueue<Due>(compareBy { it.at })
        val frames = mutableListOf<NavFrame>()
        val replies = mutableListOf<(NavStep?) -> Unit>()
        val actions = mutableListOf<NavStep>()
        val result = mutableListOf<Pair<Boolean, String>>()
        val stages = mutableListOf<String>()
        var accepted = true
        var stoppingAt: String? = null
        val engine: NavEngine = NavEngine(
            surface = this,
            plan = { frame, callback -> frames.add(frame); replies.add(callback) },
            launch = { original ->
                assertEquals(visible, original)
                actions.add(NavStep("launch"))
                accepted
            },
            later = { ms, task -> events.add(Due(now + ms, task)) },
            status = ::stage,
            finish = { ok, text -> result.add(ok to text) }
        )

        private fun stage(message: String) {
            stages.add(message)
            if (message == stoppingAt) engine.stop()
        }

        override fun snapshot() = visible

        override fun perform(expected: NavSnapshot, step: NavStep): Boolean {
            assertEquals(visible, expected)
            actions.add(step)
            return accepted
        }

        fun advance(ms: Long = 300) {
            val end = now + ms
            while (events.isNotEmpty() && events.peek()!!.at <= end) {
                val event = events.remove()
                now = event.at
                event.task()
            }
            now = end
        }

        fun reply(step: NavStep?) = replies.last().invoke(step)
        fun start() = apply { engine.start() }
        fun failed() = assertFalse(result.single().first)
    }

    @Test fun completedReadKeepsTheOriginalWindowProofUntilStopped() {
        val s = Driver(details).start()
        s.reply(done)
        s.visible = menu
        assertEquals(details, s.engine.evidence)
        s.engine.stop()
        assertNull(s.engine.evidence)
    }

    @Test fun transientMatchingZoomedLaunchFramesAreNotSentForPlanning() {
        val s=Driver(home).start()
        s.reply(NavStep("launch"))
        s.visible=menu.copy(bounds=listOf(9,9,91,91))
        s.advance(730)
        assertEquals(1,s.frames.size)
        s.visible=menu.copy(bounds=listOf(0,0,100,100))
        s.advance(750)
        assertEquals(2,s.frames.size)
        s.reply(click)
        assertEquals(listOf(NavStep("launch"),click),s.actions)
    }

    @Test fun neverContinueAfterAnUnrelatedWindowDuringLaunch() {
        val s=Driver(home).start()
        s.reply(NavStep("launch"))
        s.visible=home.copy(window=99)
        s.advance(610)
        s.visible=menu
        s.advance()
        assertEquals(1,s.frames.size)
        s.failed()
    }

    @Test fun coldLaunchAndScrollWaitForAStableResultBeforePlanningAgain() {
        val s = Driver(home).start()
        assertEquals(listOf(home.frame), s.frames)
        s.reply(NavStep("launch"))
        s.advance(1800)
        s.visible = null
        s.advance(480)
        assertEquals(1, s.frames.size)
        s.visible = menu
        s.advance(120)
        assertEquals(1, s.frames.size)
        s.advance(120)
        assertEquals(menu.frame, s.frames.last())
        s.reply(click)
        s.visible = screen("Lista", scroll = true)
        s.advance()
        s.reply(NavStep("scroll"))
        s.visible = details
        s.advance()
        s.reply(done)
        assertEquals(listOf(NavStep("launch"), click, NavStep("scroll")), s.actions)
        assertEquals(listOf(true to "Informacja"), s.result)
        assertEquals(4, s.frames.size)
        assertEquals(1, s.stages.count { it == "Przewijam" })
        assertEquals(3, s.stages.count { it == "Sprawdzam wynik" })
    }

    @Test fun callbacksAndVerificationCannotReviveAStoppedTask() {
        for (whenStopped in listOf("before", "planning", "aboutToAct", "verifying")) {
            val s = Driver(menu)
            if (whenStopped == "before") s.engine.stop()
            if (whenStopped == "aboutToAct") s.stoppingAt = "Otwieram szczegóły"
            s.start()
            if (whenStopped == "planning") s.engine.stop()
            s.replies.firstOrNull()?.invoke(click)
            s.engine.stop()
            s.engine.start()
            s.visible = details
            s.replies.firstOrNull()?.invoke(done)
            s.advance(45_000)
            assertEquals(if (whenStopped == "verifying") 1 else 0, s.actions.size)
            assertTrue(s.result.isEmpty())
            assertEquals(if (whenStopped == "before") 0 else 1, s.frames.size)
        }
    }

    @Test fun duplicateModelRepliesCannotClickTwiceOrCompleteTheNextTurn() {
        val s = Driver(menu).start()
        val old = s.replies.single()
        old(click)
        old(click)
        s.visible = details
        s.advance()
        old(done)
        assertTrue(s.result.isEmpty())
        s.reply(done)
        s.reply(click)
        assertEquals(listOf(click), s.actions)
        assertEquals(listOf(true to "Informacja"), s.result)
    }

    @Test fun changesToWindowRevisionLayoutOrContentInvalidateBothClickAndRead() {
        for (changed in listOf(null, home, menu.copy(window = 9), menu.copy(revision = 2),
            menu.copy(bounds = listOf(0, 0, 20, 20)), details)) {
            for (step in listOf(click, done)) {
                val s = Driver(menu).start()
                s.visible = changed
                s.reply(step)
                s.failed()
                assertTrue(s.actions.isEmpty())
            }
        }
    }

    @Test fun launchMayNotProceedAfterForegroundOrRevisionChanges() {
        for (changed in listOf(home.copy(window = 83), home.copy(revision = 2), null, menu)) {
            val s = Driver(home).start()
            s.visible = changed
            s.reply(NavStep("launch"))
            s.failed()
            assertTrue(s.actions.isEmpty())
        }
    }

    @Test fun losingTheFixtureCannotSilentlyRestartItOrAuthorizeAnotherApp() {
        val waiting = Driver(menu).start()
        waiting.visible = home
        waiting.advance(500)
        waiting.reply(click)
        waiting.failed()
        assertTrue(waiting.actions.isEmpty())
        for (foreign in listOf(null, home, details.copy(window = 44))) {
            val s = Driver(menu).start()
            s.reply(click)
            s.visible = foreign
            s.advance()
            s.reply(NavStep("launch"))
            s.failed()
            assertEquals(listOf(click), s.actions)
            assertEquals(1, s.frames.size)
        }
    }

    @Test fun modelMayRecoverViaTheVisibleBackButtonButNotRepeatTheSameLoop() {
        val s = Driver(menu).start()
        s.reply(click)
        s.visible = details
        s.advance()
        s.reply(back)
        s.visible = menu.copy(revision = 3)
        s.advance()
        s.reply(click)
        assertEquals(listOf(click, back), s.actions)
        s.failed()

        val otherRoute = Driver(menu).start()
        otherRoute.reply(click)
        otherRoute.visible = details
        otherRoute.advance()
        otherRoute.reply(back)
        otherRoute.visible = menu
        otherRoute.advance()
        otherRoute.reply(done)
        assertEquals(listOf(true to "Menu"), otherRoute.result)
    }

    @Test fun noEffectAndRejectedActionsAreNeverReportedAsSuccessOrRetried() {
        for (accepted in listOf(false, true)) {
            val s = Driver(menu).start()
            s.accepted = accepted
            s.reply(click)
            s.visible = menu.copy(revision = 2)
            s.advance(10_000)
            s.failed()
            assertEquals(listOf(click), s.actions)
            assertEquals(1, s.frames.size)
        }
        val cold = Driver(home).start()
        cold.reply(NavStep("launch"))
        cold.advance(10_000)
        cold.failed()
        assertEquals(listOf(NavStep("launch")), cold.actions)
    }

    @Test fun boundedWorkEvenIfEachScreenLooksDifferentAndWhenThePlannerNeverReplies() {
        val s = Driver(menu).start()
        repeat(9) { index ->
            s.reply(click)
            s.visible = screen("Widok $index")
            s.advance()
        }
        s.failed()
        assertEquals(8, s.actions.size)
        val idle = Driver(menu).start()
        idle.advance(32_000)
        idle.reply(click)
        idle.failed()
        assertTrue(idle.actions.isEmpty())
    }

    @Test fun noDecisionCanBypassAnInvalidFrameOrPerformAnUnapprovedOperation() {
        for (invalid in listOf(null, menu.copy(window = -1), home.copy(frame = menu.frame.copy(opened = false)))) {
            val s = Driver(invalid).start()
            s.failed()
            assertTrue(s.frames.isEmpty())
        }
        for (step in listOf(null, NavStep("abort"), NavStep("launch"), NavStep("back"), NavStep("scroll"),
            NavStep("send"), NavStep("click", "n01"), NavStep("done", "n03"), NavStep("grant"))) {
            val s = Driver(menu).start()
            s.reply(step)
            s.failed()
            assertTrue(s.actions.isEmpty())
        }
    }
}
