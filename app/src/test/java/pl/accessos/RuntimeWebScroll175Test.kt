package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeWebScroll175Test {
    private val grant = Grant61("org.example.guide", "signed", 2, "Atlas", Access61.NAV, network = true)
    private val host = Item60("n01", "", "WebView", "", Box60(0,0,400,700), listOf("down"))
    private val down = Move60("down", host.id)
    private val a = Item60("n02","Pogoda","TextView","parent=n01",Box60(10,140,200,200),emptyList())
    private val b = Item60("n03","Dzisiejsza prognoza","TextView","parent=n01",Box60(10,320,380,380),emptyList())
    private val before = View60(grant.pkg,3,7,400,700,listOf(host,a,b),localOcrVeto=true)
    private val after = before.copy(revision=8,items=listOf(host.copy(ops=listOf("up","down")),
        a.copy(box=Box60(10,60,200,120)), b.copy(box=Box60(10,240,380,300))))
    private fun owner(steps: Int = 6) = Runtime60(steps, control101=ControlProfile101.STANDARD, owner106=true) { 0L }
    private fun browse(live: () -> Boolean = { true }) =
        Browse106(grant, true, hybrid149=true, webScroll175=live).also { assertTrue(it.observe(before)) }
    private fun attach(run: Runtime60, v: View60 = before, live: () -> Boolean = { true }): Photo60 {
        val jpeg = byteArrayOf(1,2,v.revision.toByte())
        val photo = Photo60(v,jpeg,Ground60.stamp(jpeg),v.revision,"a".repeat(44))
        assertTrue(run.attachFrame149(v,grant,photo,live))
        return photo
    }

    @Test fun ownerNeedsTheCurrentHostAnObservedBrowseAndAnExplicitHybridOffer() {
        val run = owner()
        val route = browse()
        assertTrue(run.observe(before, grant))
        assertTrue(run.available(before).items.first().ops.isEmpty())
        assertFalse(run.allows(before,down))
        assertFalse(run.offerWebScroll175(before,route) { true })
        val photo = attach(run)
        assertFalse(run.allows(before,down))
        assertTrue(run.offerWebScroll175(before,route) { true })
        assertEquals(listOf("down"),run.available(before).items.first().ops)
        for (m in listOf(down.copy(op="up"),down.copy(op="left"),down.copy(op="click"),
            down.copy(id=a.id),down.copy(percent=10))) assertFalse(run.allows(before,m))
        assertTrue(run.allows(before,down))
        assertFalse(run.reserve175(before.copy(revision=9),down))
        assertTrue(run.reserve175(before,down))
        assertFalse(run.reserve175(before,down))
        assertTrue(photo.intact())
    }

    @Test fun noTransferAcrossFramesAndVerifiedVerticalProgressKeepsTheNextReadAndStep() {
        val run = owner()
        val route = browse()
        assertTrue(run.observe(before,grant))
        val photo = attach(run)
        assertTrue(run.offerWebScroll175(before,route) { true })
        assertTrue(run.reserve175(before,down))
        run.accepted(before,down)
        assertTrue(route.accepted(before,down,100))
        photo.jpeg.fill(0)
        assertTrue(run.observe(after,grant))
        val fresh = attach(run,after)
        assertTrue(route.observe(after))
        assertEquals(1,route.verifiedMoves)
        assertFalse(run.allows(after,down))
        assertTrue(run.offerWebScroll175(after,route) { true })
        assertTrue(run.allows(after,Move60("done",a.id)))
        assertTrue(run.allows(after,down))
        assertTrue(run.allows(after,Move60("read_image",value=a.text,box=after.items[1].box)))
        assertTrue(fresh.intact())
    }

    @Test fun retiringEitherPermissionOrTheFrameCancelsTheOutstandingProposal() {
        for (loss in listOf("scope","browse","frame","bytes")) {
            var live = true
            val run = owner()
            val route = browse { live || loss!="browse" }
            assertTrue(run.observe(before,grant))
            val photo = attach(run) { live || loss!="frame" }
            assertTrue(run.offerWebScroll175(before,route) { live || loss!="scope" })
            assertTrue(run.allows(before,down))
            live = false
            if (loss=="bytes") photo.jpeg.fill(0)
            assertFalse(run.reserve175(before,down))
            live = true
            assertFalse(run.offerWebScroll175(before,route) { true })
            assertTrue(run.available(before).items.first().ops.isEmpty())
            assertFalse(run.allows(before,down))
        }
    }

    @Test fun noReplayOrPostDispatchRecoveryWhileTheOutcomeIsUnknown() {
        val run = owner()
        val route = browse()
        assertTrue(run.observe(before,grant))
        val photo = attach(run)
        assertTrue(run.offerWebScroll175(before,route) { true })
        assertTrue(run.reserve175(before,down))
        assertFalse(run.pause(unissued=true))
        assertFalse(run.observe(after,grant))
        assertTrue(photo.intact())
    }

    @Test fun anUnchangedPageCannotRepeatEvenIfAnotherRouteOffersIt() {
        val run = owner()
        val route = browse()
        assertTrue(run.observe(before,grant))
        val photo = attach(run)
        assertTrue(run.offerWebScroll175(before,route) { true })
        assertTrue(run.reserve175(before,down))
        run.accepted(before,down)
        assertTrue(route.accepted(before,down,100))
        photo.jpeg.fill(0)
        val same = before.copy(revision=8)
        assertTrue(run.observe(same,grant))
        val fresh = attach(run,same)
        assertFalse(route.observe(same))
        val replacement = Browse106(grant,true,hybrid149=true,webScroll175={true})
        assertTrue(replacement.observe(same))
        assertFalse(run.offerWebScroll175(same,replacement) { true })
        assertTrue(run.available(same).items.first().ops.isEmpty())
        assertFalse(run.reserve175(same,down))
        assertTrue(fresh.intact())
    }

    @Test fun aVirtualScrollContainerCannotBorrowTheAuthorityOfItsHost() {
        val child = a.copy(role="ScrollView",ops=listOf("down"))
        val nested = before.copy(items=listOf(host,child,b))
        val run = owner()
        assertTrue(run.observe(nested,grant))
        assertTrue(run.available(nested).items.all { it.ops.isEmpty() })
        assertFalse(run.allows(nested,down.copy(id=child.id)))
    }

    @Test fun noPermissionFromAProfileAnUnrelatedRouteOrTheLastStep() {
        for (run in listOf(owner(1), Runtime60(control101=ControlProfile101.STANDARD) { 0L },
            Runtime60(owner106=true) { 0L })) {
            assertTrue(run.observe(before,grant))
            val photo = attach(run)
            assertFalse(run.offerWebScroll175(before,browse()) { true })
            assertTrue(photo.intact())
        }
        for (route in listOf(Browse106(grant,true), Browse106(grant,true,hybrid149=true,webScroll175={true}),
            Browse106(grant.copy(version=3),true,hybrid149=true,webScroll175={true}))) {
            val run = owner()
            assertTrue(run.observe(before,grant))
            val photo = attach(run)
            assertFalse(run.offerWebScroll175(before,route) { true })
            assertFalse(run.allows(before,down))
            assertTrue(photo.intact())
        }
        val legacy = Runtime60 { 0L }
        assertTrue(legacy.observe(before,grant))
        assertTrue(legacy.allows(before,down))
    }
}
