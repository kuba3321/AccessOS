package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeReplacement166Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV)
    private val down = Move60("down", "n02")
    private val names = listOf("Lipa", "Klon", "Buk", "Wierzba", "Sosna", "Świerk", "Grab", "Modrzew")
    private fun page(start: Int, revision: Long = 3L + start): View60 {
        val heading = Item60("n01", "Atlas", "TextView", "heading", Box60(0, 0, 350, 55), emptyList())
        val root = Item60("n02", "", "ScrollView", "", Box60(0, 150, 360, 550),
            if (start == 0) listOf("down") else listOf("up", "down"))
        val rows = List(4) { i ->
            Item60("n1$i", names[start + i], "View", "parent=n02", Box60(0, 150 + 100*i, 360, 250 + 100*i),
                listOf("click"), browse106 = BrowseNode106(BrowseNode106.Kind.CELL, 7, start + i, names.size))
        }
        return View60(grant.pkg, 8, revision, 360, 760, listOf(heading, root) + rows)
    }

    private val browse = Browse106(grant, true, hybrid149 = true)
    private val run = Runtime60(35, control101 = ControlProfile101.STANDARD) { 0L }
    private fun attach(index: Int, pixels: Int = index, runtime: Runtime60 = run) {
        val view = page(index)
        val jpeg = byteArrayOf(1, 2, pixels.toByte())
        val frame = Photo60(view, jpeg, Ground60.stamp(jpeg), 1, "a".repeat(44))
        assertTrue(browse.observe(view))
        assertTrue(runtime.observe(view, grant))
        assertTrue(runtime.attachFrame149(view, grant, frame) { true })
    }

    private fun replace(index: Int) {
        assertTrue(run.withdrawFrame154(page(index), page(index + 1), down, 1, browse))
        attach(index + 1)
        assertFalse(run.allows(page(index + 1), down))
        assertTrue(run.reobserved(page(index + 1), browse))
    }

    @Test fun onlyTwoConsecutiveUnissuedReplacementsSignalNoProgress() {
        attach(0)
        replace(0)
        assertEquals("2.1.0.0.1.0", run.progress70(1, 0))
        assertFalse(run.history(false).any { "Brak postępu" in it })
        replace(1)
        assertEquals("2.1.0.1.2.0", run.progress70(1, 0))
        val history = run.history(false)
        assertEquals(2, history.count { "nie wykonano down" in it })
        assertTrue("Brak postępu" in history.last())
        assertTrue(history.all { it.length <= 160 && names.none { name -> name in it } })
        assertEquals(0, browse.verifiedMoves)
        assertFalse(run.withdrawFrame154(page(2), page(3), down, 1, browse))
        assertTrue(run.advance(page(2), Move60("done", "n01")))
        assertTrue(run.observe(page(3), grant))
        assertEquals("2.1.1.0.2.0", run.progress70(1, 1))
    }

    @Test fun confirmedIntermediateReadBreaksTheStreak() {
        attach(0)
        replace(0)
        assertTrue(run.advance(page(1), Move60("done", "n01")))
        attach(1)
        replace(1)
        assertEquals("2.1.1.0.2.0", run.progress70(1, 1))
        assertFalse(run.history(false).any { "Brak postępu" in it })
    }

    @Test fun secondObservationCannotReuseFirstImage() {
        attach(0)
        replace(0)
        assertTrue(run.withdrawFrame154(page(1), page(2), down, 1, browse))
        attach(2, pixels = 0)
        assertFalse(run.reobserved(page(2), browse))
        assertFalse(run.allows(page(2), down))
    }

    @Test fun missingReceiptAndInsufficientStepBudgetCannotBeReclassified() {
        attach(0)
        run.sent(page(0), down)
        assertFalse(run.withdrawFrame154(page(0), page(1), down, 1, browse))
        attach(0)
        assertFalse(run.withdrawFrame154(page(0), page(1), down, 1, browse))
        val short = Runtime60(2, control101 = ControlProfile101.STANDARD) { 0L }
        attach(0, runtime = short)
        assertTrue(short.withdrawFrame154(page(0), page(1), down, 1, browse))
        attach(1, runtime = short)
        assertTrue(short.reobserved(page(1), browse))
        assertFalse(short.withdrawFrame154(page(1), page(2), down, 1, browse))
    }

    private val first = page(0, 1)
    private val second = page(1, 2)
    private val restored = page(0, 3)
    private val again = page(1, 4)

    private fun returned(run: Runtime60, reserved: Boolean = false, acknowledged: Boolean = true): Browse106 {
        val browse = Browse106(grant, true)
        assertTrue(run.observe(first, grant))
        assertTrue(browse.observe(first))
        run.sent(first, down)
        if (acknowledged) run.accepted(first, down)
        assertTrue(browse.accepted(first, down, 100))
        assertTrue(browse.observe(second))
        assertTrue(run.observe(second, grant))
        if (reserved) run.sent(second, down)
        assertTrue(run.stale104(second, restored, down, 1, if (reserved) Dispatch60.STALE else null))
        assertTrue(browse.withdrawUnissued(second, restored, down))
        assertTrue(run.observe(restored, grant))
        assertFalse(run.allows(restored, down))
        assertFalse(run.reobserved(restored, browse))
        assertTrue(browse.observe(restored))
        return browse
    }

    @Test fun restoredTopGetsOneFreshDecisionAndCanReachTheNextUnseenPage() {
        for (reserved in listOf(false, true)) {
            val run = Runtime60(10, control101 = ControlProfile101.STANDARD) { 0L }
            val browse = returned(run, reserved)
            assertTrue(run.reobserved(restored, browse))
            assertFalse(run.reobserved(restored, browse))
            assertEquals(1, browse.verifiedMoves)
            assertEquals("2.1.0.0.1.0", run.progress70(1, 0))
            assertTrue(run.history().last().contains("nie wykonano down"))
            assertTrue(run.allows(restored, down))
            assertFalse(run.allows(restored, down.copy(percent = 1)))
            assertEquals(listOf("down"), browse.offer(restored, run.available(restored)).items.single { it.id == down.id }.ops)
            run.sent(restored, down)
            assertFalse(run.allows(restored, down))
            run.accepted(restored, down)
            assertTrue(browse.accepted(restored, down, 300))
            assertTrue(browse.observe(again))
            assertTrue(run.observe(again, grant))
            assertFalse("inną drogę" in run.history().last())
            assertTrue(run.allows(again, down))
            assertTrue(browse.allows(again, down))
            val third = page(2, 5)
            run.sent(again, down)
            run.accepted(again, down)
            assertTrue(browse.accepted(again, down, 400))
            assertTrue(browse.observe(third))
            assertTrue(run.observe(third, grant))
            assertEquals(3, browse.verifiedMoves)
            run.sent(third, down)
            assertTrue(run.observe(page(0, 6), grant))
            assertFalse(run.allows(page(0, 6), down))
        }
    }

    @Test fun noExceptionForAnUnacknowledgedFirstActionStopOrTheFinalReadSlot() {
        val missing = Runtime60(10, control101 = ControlProfile101.STANDARD) { 0L }
        val partial = returned(missing, acknowledged = false)
        assertFalse(missing.reobserved(restored, partial))
        assertFalse(missing.allows(restored, down))
        val stopped = Runtime60(10, control101 = ControlProfile101.STANDARD) { 0L }
        val browse = returned(stopped)
        assertTrue(stopped.reobserved(restored, browse))
        stopped.stop()
        assertFalse(stopped.allows(restored, down))
        val short = Runtime60(3, control101 = ControlProfile101.STANDARD) { 0L }
        val limited = returned(short)
        assertTrue(short.reobserved(restored, limited))
        assertFalse(short.allows(restored, down))
        assertTrue(short.available(restored).items.single { it.id == down.id }.ops.isEmpty())
    }

    private val navigation = grant.copy(autoTabs = true)
    private fun card(first: Boolean, direction: String): View60 {
        val labels = if (first) listOf("Lipa", "Żółte kwiaty") else listOf("Brzoza", "Biała kora")
        val pager = Item60("n02", "", "ViewPager", "", Box60(0, 150, 360, 550),
            if (first) listOf(direction) else listOf("left", "right"), pager105 = true,
            browse106 = BrowseNode106(BrowseNode106.Kind.PAGER, 5))
        return page(0, if (first) 1 else 2).let { v ->
            v.copy(items = listOf(v.items.first(), pager) + labels.mapIndexed { i, label ->
                Item60("n0${i + 3}", label, "TextView", "parent=n02",
                    Box60(0, 165 + i * 75, 350, 220 + i * 75), emptyList(), pager105 = true)
            })
        }
    }

    private fun tabPage(selected: Int): View60 {
        val v = page(selected * 2, selected + 1L)
        return v.copy(items = v.items + listOf("Park", "Las", "Ogród", "Łąka").mapIndexed { i, name ->
            Item60("n2$i", name, "Tab", if (i == selected) "selected" else "",
                Box60(i * 90, 70, i * 90 + 88, 130), if (i == selected) emptyList() else listOf("click"),
                externalTab = true)
        })
    }

    private fun reconsider(start: View60, next: View60, move: Move60, proposal: Move60,
                           reserved: Boolean, receipt: Boolean = true, withdrawn: Move60 = proposal) {
        val runtime = Runtime60(10, control101 = ControlProfile101.STANDARD) { 0L }
        val browse = Browse106(navigation, true)
        fun see(view: View60) {
            assertTrue(browse.observe(view))
            assertTrue(runtime.observe(view, navigation))
        }
        see(start)
        runtime.sent(start, move)
        if (receipt) runtime.accepted(start, move)
        assertTrue(browse.accepted(start, move, 100))
        see(next)
        val restored = start.copy(revision = 3)
        if (reserved) runtime.sent(next, proposal)
        assertTrue(runtime.stale104(next, restored, proposal, 1, if (reserved) Dispatch60.STALE else null))
        assertTrue(browse.withdrawUnissued(next, restored, withdrawn))
        see(restored)
        assertFalse(runtime.allows(restored, move))
        if (!receipt || withdrawn != proposal) {
            assertFalse(runtime.reobserved(restored, browse))
            assertFalse(runtime.allows(restored, move))
            return
        }
        assertTrue(runtime.reobserved(restored, browse))
        assertFalse(runtime.reobserved(restored, browse))
        assertEquals(1, browse.verifiedMoves)
        assertEquals("2.1.0.0.1.0", runtime.progress70(1, 0))
        assertTrue(runtime.allows(restored, move))
        assertFalse(runtime.allows(restored, move.copy(percent = 1)))
        val offer = browse.offer(restored, runtime.available(restored))
        assertTrue(move.op in offer.items.single { it.id == move.id }.ops)
        runtime.sent(restored, move)
        assertFalse(runtime.allows(restored, move))
        runtime.accepted(restored, move)
        assertTrue(browse.accepted(restored, move, 300))
        val again = next.copy(revision = 4)
        see(again)
        assertFalse("inną drogę" in runtime.history(false).last())
        assertTrue(runtime.allows(again, proposal))
        assertTrue(browse.allows(again, proposal))
        assertEquals(2, browse.verifiedMoves)
    }

    @Test fun anExternalReturnToAPagerEdgeRequiresAnAcknowledgedFirstTurn() {
        for (dir in listOf("left", "right")) {
            val move = Move60(dir, "n02")
            for (reserved in listOf(false, true)) {
                reconsider(card(true, dir), card(false, dir), move, move, reserved)
                reconsider(card(true, dir), card(false, dir), move, move, reserved, receipt = false)
            }
        }
    }

    @Test fun restoredTabsBindBothTheFirstAndTheWithdrawnChoice() {
        val toB = Move60("click", "n21")
        val toC = Move60("click", "n22")
        for (reserved in listOf(false, true)) {
            reconsider(tabPage(0), tabPage(1), toB, toC, reserved)
            reconsider(tabPage(0), tabPage(1), toB, toC, reserved, receipt = false)
            reconsider(tabPage(0), tabPage(1), toB, toC, reserved, withdrawn = Move60("click", "n23"))
        }
    }
}
