package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PublicLearning94Test {
    private val grant = Grant61("org.example.reader", "a".repeat(64), 8, "Atlas", Access61.NAV,
        network = true, autoTabs = true)
    private val labels = listOf("Las", "Morze", "Rzeka", "Góra", "Wzgórze")
    private val down = Move60("down", "n01")
    private val click = Move60("click", "n02")

    private fun listScreen(offset: Int = 0, names: List<String> = labels): View60 {
        val list = Item60("n01", "", "RecyclerView", "", Box60(0, 0, 320, 400),
            if (offset > 0) listOf("up") else listOf("down"))
        val items = List(4) { i -> Item60("n0${i + 2}", names[i + offset], "TextView", "parent=n01",
            Box60(0, i * 100, 320, i * 100 + 80), emptyList()) }
        return View60(grant.pkg, 1, 7L + offset, 320, 400, listOf(list) + items)
    }

    private fun tabs(selected: Int = 0, names: List<String> = labels): View60 {
        val items = List(2) { i -> Item60("n0${i + 1}", names[i], "Tab",
            if (i == selected) "selected" else "", Box60(i * 160, 0, (i + 1) * 160, 50),
            if (i == selected) emptyList() else listOf("click"), externalTab = true) }
        return View60(grant.pkg, 1, 7L + selected, 320, 400, items)
    }

    private fun View60.replace(index: Int, update: (Item60) -> Item60) =
        copy(items = items.mapIndexed { i, item -> if (i == index) update(item) else item })

    private fun visit(g: Grant61 = grant, list: Boolean = true) =
        Explore83(g, networkApproved = true, listOnly = list)

    @Test fun listProbeRejectsAPagerContainerBeforeAndAfterAMove() {
        for (g in listOf(grant,grant.copy(network = false))) {
            val before = listScreen()
            val pager = before.replace(0) { it.copy(pager105 = true) }
            val after = listScreen(1).replace(0) { it.copy(pager105 = true) }
            assertNull(PublicLearning94.scroll(g,pager))
            assertFalse(PublicLearning94.scrolled(g,before,after,down))
        }
    }

    @Test fun listExplorationNeedsAnExplicitVisitAndOneFreshDirectionalMovement() {
        val first = listScreen()
        val second = listScreen(1)
        assertTrue(Explore83(grant).options(first).isEmpty())
        assertTrue(Explore83(grant, listOnly = true).options(first).isEmpty())
        assertTrue(visit(list = false).options(first).isEmpty())
        assertTrue(visit().options(tabs()).isEmpty())
        val x = visit()
        assertEquals(listOf(down), x.options(first))
        assertEquals(down, x.next(first, listOf(down)))
        assertTrue(down in x.options(first))
        assertFalse(x.verified())
        assertTrue(x.confirmed(first, second, down))
        assertNull(x.next(second, listOf(down)))
        assertTrue(x.verified())
        assertTrue(labels.none { it in x.summary() })
        assertTrue(x.options(first).isEmpty())
        assertNull(x.next(first, listOf(down)))
        assertTrue(visit(grant.copy(network = false)).options(first).contains(down))
    }

    @Test fun staleOrUnrelatedChangesCannotConfirmScrolling() {
        val a = listScreen()
        val b = listScreen(1)
        for (invalid in listOf(
            a.copy(revision = 8), b.copy(revision = 7), b.copy(window = 9), b.copy(pkg = "other"),
            b.copy(dialog = true), b.copy(width = 340), b.replace(1) { it.copy(text = "Inne") },
            b.replace(2) { it.copy(box = it.box.copy(top = 110)) },
            b.replace(0) { it.copy(role = "ListView") }, b.replace(3) { it.copy(state = "masked") }
        )) {
            val x = visit()
            assertEquals(down, x.next(a, x.options(a)))
            assertFalse(x.confirmed(a, invalid, down))
            assertNull(x.next(invalid, listOf(down)))
            assertFalse(x.verified())
        }
        val waiting = visit()
        assertEquals(down, waiting.next(a, listOf(down)))
        assertNull(waiting.next(b, listOf(down)))
        assertFalse(waiting.verified())
    }

    @Test fun networkTabsRequireExistingAutoTabsAndNeverReadTitlesIntoTheSummary() {
        val v = tabs()
        val t = visit(list = false)
        assertTrue(Explore83(grant).options(v).isEmpty())
        assertTrue(visit(grant.copy(autoTabs = false), false).options(v).isEmpty())
        assertEquals(listOf(click), t.options(v))
        assertEquals(click, t.next(v, listOf(click)))
        assertFalse(t.confirmed(v, tabs(1).copy(revision = v.revision), click))
        assertTrue(t.confirmed(v, tabs(1), click))
        assertNull(t.next(tabs(1), t.options(tabs(1))))
        assertTrue(t.verified())
        assertTrue(labels.none { it in t.summary() })
    }

    @Test fun protectedRoomsWebViewsAndUnknownControlsAreRejectedBeforeAnyOffer() {
        val v = listScreen()
        for (mode in listOf(Access61.READ, Access61.VISUAL))
            assertTrue(visit(grant.copy(mode = mode)).options(v).isEmpty())
        for (bad in listOf(
            v.copy(dialog = true), v.replace(0) { it.copy(ops = listOf("down", "click")) },
            v.replace(1) { it.copy(text = "Wyloguj") }, v.replace(1) { it.copy(text = "Profil") },
            v.replace(1) { it.copy(text = "Potwierdź kod") }, v.replace(1) { it.copy(text = "Logowanie") },
            v.replace(1) { it.copy(text = "Konto") }, v.replace(1) { it.copy(text = "E-mail") },
            v.replace(1) { it.copy(ops = listOf("click")) }, v.replace(1) { it.copy(id = "o01") },
            v.replace(1) { it.copy(text = labels[2]) }, v.replace(1) { it.copy(state = "parent=n02") },
            v.replace(1) { it.copy(role = "WebView") }, v.replace(1) { it.copy(role = "ImageView") },
            v.replace(1) { it.copy(editable = true) }, v.replace(1) { it.copy(editorHint = "Opis") },
            v.replace(1) { it.copy(state = "masked") }, v.replace(1) { it.copy(state = "") }
        )) assertTrue(visit().options(bad).isEmpty())
        val tabs = tabs()
        val badItem = v.items[1].copy(id = "n09", state = "", role = "WebView")
        for (bad in listOf(badItem, badItem.copy(role = "Button"), badItem.copy(role = "TextView", text = "Mój profil")))
            assertTrue(visit(list = false).options(tabs.copy(items = tabs.items + bad)).isEmpty())
    }

    @Test fun onlyVerifiedRoleTransitionsArePersistedWithSeparateNetworkConsent() {
        val noData = byteArrayOf()
        val a = listScreen()
        val b = listScreen(1)
        val newNames = listOf("Strumień", "Jezioro", "Staw", "Kwiat", "Drzewo")
        fun learn(before: View60, after: View60, move: Move60 = down, confirmed: Boolean = true) =
            Paths82.learn(noData, grant, before, move, after, confirmed, "1".repeat(32), 100, networkApproved = true)
        val saved = learn(a, b)
        assertEquals(1, Paths82.count(saved))
        assertTrue(Paths82.learn(noData, grant, a, down, b, true, "1".repeat(32), 100).isEmpty())
        assertArrayEquals(saved, learn(listScreen(0, newNames), listScreen(1, newNames)))
        assertTrue(learn(a, a.copy(revision = 8)).isEmpty())
        assertTrue(learn(a, b, confirmed = false).isEmpty())
        assertTrue(learn(a, b.copy(revision = 7)).isEmpty())
        assertTrue(learn(a, b.replace(1) { it.copy(text = "Profil") }).isEmpty())
        assertTrue(learn(a, b, down.copy(value = "tekst")).isEmpty())
        assertTrue(Paths82.known(saved, grant, a, listOf(down), 100).isEmpty())
        assertEquals(setOf("n01"), Paths82.known(saved, grant, a, listOf(down), 100, networkApproved = true))
        assertTrue(Paths82.known(saved, grant.copy(version = 9), a, listOf(down), 100, networkApproved = true).isEmpty())
        val switches = learn(tabs(), tabs(1), click)
        assertEquals(1, Paths82.count(switches))
        assertArrayEquals(switches, learn(tabs(0, newNames), tabs(1, newNames), click))
        assertTrue(learn(tabs(), tabs(1).replace(0) { it.copy(text = "Inne") }, click).isEmpty())
        assertTrue(learn(tabs(), tabs().copy(revision = 8), click).isEmpty())
    }

    @Test fun appConsentAloneCannotStartNetworkLearningUnderAnOrdinaryOrStaleTask() {
        val key = "a".repeat(64)
        val state = Snapshot80("d".repeat(32), learning = true, paths = mapOf(key to byteArrayOf()))
        val visit = Visit82(grant, key, 4L, state.revision, explore = true)
        fun admitted(value: Visit82?, snapshot: Snapshot80 = state, epoch: Long = 4L) =
            PublicLearning94.admitted(grant, snapshot, key, value, epoch)
        assertTrue(admitted(visit))
        assertFalse(admitted(null))
        assertFalse(admitted(Visit82(grant, key, 4L, state.revision)))
        assertFalse(admitted(Visit82(grant, "b".repeat(64), 4L, state.revision, explore = true)))
        assertFalse(admitted(Visit82(grant.copy(version = 3), key, 4L, state.revision, explore = true)))
        assertFalse(admitted(visit, epoch = 5L))
        assertFalse(admitted(visit, state.copy(revision = "e".repeat(32))))
        assertFalse(admitted(visit, state.copy(learning = false)))
        assertFalse(admitted(visit, state.copy(paths = emptyMap())))
        assertFalse(PublicLearning94.allows(grant.copy(autoTabs = false), true, false))
        assertTrue(PublicLearning94.allows(grant.copy(autoTabs = false), true, true))
        assertFalse(PublicLearning94.allows(grant, false, true))
    }

    @Test fun storeOnlyRolesNotTheRestOfTheLiveOffer() {
        val first = listScreen()
        fun record(v: View60) = Paths82.learn(byteArrayOf(), grant, v, down, listScreen(1),
            true, "1".repeat(32), 100, networkApproved = true)
        val ordinary = record(first)
        assertTrue(ordinary.isNotEmpty())
        assertArrayEquals(ordinary, record(first.replace(0) { it.copy(ops = listOf("up", "down")) }))
    }

    @Test fun publicTabConfirmationRejectsNewGeometryEvenWithTheSameLabels() {
        val source = tabs()
        val destination = tabs(1).copy(width = 500)
        val x = visit(list = false)
        assertEquals(click, x.next(source, x.options(source)))
        assertFalse(x.confirmed(source, destination, click))
        val moved = tabs(1).replace(1) { it.copy(box = it.box.copy(left = 170)) }
        assertFalse(x.confirmed(source, moved, click))
    }
}
