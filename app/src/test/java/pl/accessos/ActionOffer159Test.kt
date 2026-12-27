package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ActionOffer159Test {
    private val grant = Grant61("test.catalog", "signer", 1, "Katalog", Access61.NAV)
    private val page = View60(grant.pkg, 7, 1, 320, 720,
        listOf("Lipa", "Buk", "Klon", "Dąb", "Grab", "Sosna").mapIndexed { i, label ->
            Item60("n0${i+1}", label, "Button", "", Box60(10, i*100+10, 300, i*100+80), listOf("click"))
        })
    private val first = Move60("click", "n01")

    @Test fun threeHintsDoNotRemoveTheFourthLegalChoiceFromTheOffer() {
        var seen = emptyList<Way63>()
        val run = Runtime60(learning = Learning63 {
            seen = it.choices
            // Ranking can neither restore the first edge nor veto the others.
            listOf(Way63(Motion63.CLICK, 0), Way63(Motion63.CLICK, 2))
        }) { 0L }
        assertTrue(run.observe(page, grant))
        run.sent(page, first)
        run.accepted(page, first)
        val fresh = page.copy(revision = 2)
        assertTrue(run.observe(fresh, grant))
        val available = run.available(fresh)
        assertTrue(available.items.first().ops.isEmpty())
        // Simulate the controller withholding n02 and reordering its projection.
        val offer = available.copy(items = available.items.drop(2).reversed())
        run.availableOps(fresh, setOf("wait"), offer)
        assertEquals((2..5).map { Way63(Motion63.CLICK, it) }, seen)
        val hint = run.history().last()
        assertEquals(listOf("n03", "n04", "n05"), Regex("n[0-9]{2}").findAll(hint).map { it.value }.toList())
        assertEquals(available, run.available(fresh))
        assertTrue(offer.items.all { it.ops == listOf("click") && run.allows(fresh, Move60("click", it.id)) })
        assertFalse(run.allows(fresh, first))
    }

    @Test fun unacknowledgedActionFollowsItsTargetAndNotAReusedId() {
        val run = Runtime60(maxSteps = 3) { 0L }
        assertTrue(run.observe(page, grant))
        run.sent(page, first)
        // No receipt. The original target remains on screen under another ID.
        val fresh = page.copy(revision = 2, items = listOf(
            page.items[1].copy(id = "n01"), page.items[0].copy(id = "n02"), page.items[2]))
        assertTrue(run.observe(fresh, grant))
        assertEquals(listOf("n01", "n03"), run.available(fresh).items.filter { "click" in it.ops }.map { it.id })
        assertFalse(run.allows(fresh, Move60("click", "n02")))
        assertFalse(run.allows(page, first))
        assertTrue(run.allows(fresh, first))
        run.sent(fresh, first)
        val last = fresh.copy(revision = 3)
        assertTrue(run.observe(last, grant))
        assertTrue(run.available(last).items.all { it.ops.isEmpty() })
        assertFalse(run.allows(last, Move60("click", "n03")))
        val read = Move60("done", "n03")
        assertTrue(run.allows(last, read))
        run.stop()
        assertFalse(run.allows(last, read))
        assertFalse(run.observe(last, grant))
    }
}
