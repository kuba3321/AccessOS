package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeOmitted161Test {
    private val grant=Grant61("org.example.canvas","signer",1,"Plansza",Access61.READ)
    private val gap=Box60(10,10,110,60)
    private val hidden=Box60(150,10,300,65)
    private val partial=View60(grant.pkg,2,3,400,300,emptyList(),localOcrVeto=true,omitted161=listOf(gap))
    private val read=Move60("read_image",value="Mapa",box=Box60(25,150,300,200))
    private val jpeg=byteArrayOf(1,2,3)
    private val photo=Photo60(partial,jpeg,Ground60.stamp(jpeg),1,"a".repeat(44),listOf(gap,hidden))
    private val node=Item60("n01","Atlas","View","",gap,listOf("click"))
    private fun runtime()=Runtime60(control101=ControlProfile101.STANDARD) { 1L }

    @Test fun onlyAnUncoveredTerminalReadOnTheLiveHybridFrame() {
        val run=runtime()
        var live=true
        assertTrue(run.observe(partial,grant))
        assertFalse(run.allows(partial,read))
        assertNull(run.offerDefer("other",2))
        assertFalse(run.canSplit104(partial,2))
        assertFalse(run.offerGesture127(partial) { true })
        assertFalse(run.attachFrame149(partial,grant,photo.copy(blocked63=listOf(hidden))) { true })
        assertFalse(run.attachFrame149(partial,grant,photo.copy(view=partial.copy(revision=4))) { true })
        assertFalse(run.attachFrame149(partial,grant,photo) { false })
        assertTrue(run.attachFrame149(partial,grant,photo) { live })
        assertTrue(run.available(partial).items.isEmpty())
        assertTrue(run.availableOps(partial,setOf("wait","back","vision","read_chart","tap","home")).isEmpty())
        assertTrue(run.history().isEmpty())
        for (blocked in listOf(read.copy(box=gap),read.copy(box=hidden),read.copy(op="read_chart"),
            read.copy(percent=10),read.copy(op="tap"),Move60("wait"),Move60("back"),Move60("home"),
            Move60("vision"),Move60("open",value="other"),Move60("done","n01"),Move60("read_local")))
            assertFalse(blocked.op,run.allows(partial,blocked))
        assertTrue(run.allows(partial,read))
        assertFalse(run.advance(partial,read))
        live=false
        assertFalse(run.allows(partial,read))
        assertTrue(run.allows(partial,Move60("abort")))
        run.stop()
        assertFalse(run.observe(partial,grant))
    }

    @Test fun aGapCannotConfirmADispatchOrFollowALegacyCapture() {
        val nav=grant.copy(mode=Access61.NAV)
        val before=partial.copy(revision=2,items=listOf(node),omitted161=emptyList())
        val click=Move60("click",node.id)
        for (accepted in listOf(true,false)) {
            val run=runtime()
            assertTrue(run.observe(before,nav))
            run.sent(before,click)
            if (accepted) run.accepted(before,click)
            assertFalse(run.observe(partial,nav))
            assertTrue(run.history().isEmpty())
        }
        assertFalse(runtime().prepareCapture(partial))
        assertFalse(runtime().observe(partial))
        assertFalse(runtime().observe(partial.copy(localOcrVeto=false),grant))
        assertFalse(runtime().observe(partial.copy(items=listOf(node)),grant))
        val run=runtime()
        assertTrue(run.observe(partial,grant))
        run.pause()
        assertFalse(run.resume())
    }
}
