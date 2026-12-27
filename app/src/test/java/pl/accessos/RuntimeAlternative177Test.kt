package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeAlternative177Test {
    private val grant = Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV)
    private val down = Move60("down","n02")
    private val row = Move60("click","n12")
    private val read = Move60("done",row.id)
    private val bounds = Box60(0,100,360,600)
    private val title = Item60("n01","Katalog","TextView","heading",Box60(0,0,350,60),emptyList())
    private val scroll = Item60("n02","","ScrollView","",bounds,listOf("down"))
    private val rows = listOf("Klon","Lipa","Sosna","Grab","Buk").mapIndexed { i,name ->
        Item60("n1$i",name,"View","parent=n02",Box60(0,100+100*i,360,200+100*i),
            listOf("click"),browse106=BrowseNode106(BrowseNode106.Kind.CELL,7,i,8))
    }
    private val before = View60(grant.pkg,8,1,360,760,listOf(title,scroll)+rows)
    private val fresh = before.copy(revision=2)
    private val zero = Scroll106.Sample(grant.pkg,8,2,110,bounds,0,900,0)
    private fun picture(view: View60, at: Long): Photo60 {
        val jpeg = byteArrayOf(2,5,8)
        return Photo60(view,jpeg,Ground60.stamp(jpeg),at,"a".repeat(44))
    }

    private inner class Attempt(val hybrid: Boolean=false, steps: Int=6, owner: Boolean=true,
                                ack: Boolean=true, move: Move60=down) {
        val run = Runtime60(steps,control101=ControlProfile101.STANDARD,owner106=owner) { 0L }
        val browse = Browse106(grant,true,hybrid149=hybrid)
        init {
            assertTrue(run.observe(before,grant))
            if (hybrid) assertTrue(run.attachFrame149(before,grant,picture(before,100)) { true })
            assertTrue(browse.observe(before))
            assertTrue(run.reserve175(before,move))
            if (ack) {
                run.accepted(before,move)
                assertTrue(browse.accepted(before,move,100))
                if (move == down) browse.scroll(zero)
            }
        }
        fun recover(v: View60=fresh, m: Move60=down, dispatch: Dispatch60=Dispatch60.ACCEPTED, left: Int=1) =
            run.alternative177(before,v,m,dispatch,left,browse)
    }

    @Test fun anAlternativeKeepsTheOriginalAttemptAndChargesOnlyOneReplan() {
        for (hybrid in listOf(false,true)) with(Attempt(hybrid)) {
            assertTrue(recover())
            assertFalse(recover())
            assertTrue(run.observe(fresh,grant))
            if (hybrid) {
                assertFalse(run.allows(fresh,read))
                assertFalse(run.attachFrame149(fresh,grant,picture(fresh,100)) { true })
                assertTrue(run.attachFrame149(fresh,grant,picture(fresh,101)) { true })
            } else assertFalse(run.attachFrame149(fresh,grant,picture(fresh,101)) { true })
            assertTrue(browse.observe(fresh))
            assertEquals(0,browse.verifiedMoves)
            assertEquals(0,browse.verifiedReturns)
            assertEquals("2.1.0.1.1.0",run.progress70(1,0))
            assertTrue(run.history().single().contains("bez postępu"))
            assertFalse(run.allows(fresh,down))
            assertFalse(run.replan(fresh,down))
            assertTrue(run.available(fresh).items.single { it.id==down.id }.ops.isEmpty())
            // The first cell touches the ScrollView boundary. Only an
            // interior cell has a complete-row proof for a proposed click.
            assertEquals(Decision60.DENY,browse.decision(fresh,Move60("click","n10")))
            assertTrue(run.allows(fresh,row))
            assertEquals(Decision60.ASK,browse.decision(fresh,row))
            assertTrue(run.allows(fresh,read))
            assertTrue(browse.allows(fresh,read))
        }
    }

    @Test fun receiptsCannotBeGuessedOrTransferredToOtherMovesOrWindows() {
        for (dispatch in Dispatch60.entries.filterNot { it==Dispatch60.ACCEPTED })
            assertFalse(Attempt().recover(dispatch=dispatch))
        assertFalse(Attempt(ack=false).recover())
        assertFalse(Attempt(owner=false).recover())
        assertFalse(Attempt().recover(m=down.copy(op="up")))
        assertFalse(Attempt().recover(m=down.copy(percent=10)))
        assertFalse(Attempt(move=row).recover(m=row))
        for (v in listOf(fresh.copy(revision=0),fresh.copy(window=7),fresh.copy(dialog=true),
            fresh.copy(items=fresh.items.dropLast(1)),fresh.copy(omitted161=listOf(bounds)))) {
            assertFalse(Attempt().recover(v))
        }
        with(Attempt()) {
            run.stop()
            assertFalse(recover())
        }
    }

    @Test fun theExactReobservationAndTheFinalReadAreMandatory() {
        with(Attempt()) {
            assertTrue(recover())
            assertFalse(run.observe(fresh.copy(revision=3),grant))
            assertFalse(run.observe(fresh,grant))
        }
        assertFalse(Attempt(steps=2).recover(left=2))
        assertFalse(Attempt().recover(left=0))
        with(Attempt(steps=2)) {
            assertTrue(recover())
            assertTrue(run.observe(fresh,grant))
            assertTrue(browse.observe(fresh))
            assertTrue(run.allows(fresh,read))
            assertTrue(browse.allows(fresh,read))
            assertFalse(run.allows(fresh,row))
        }
    }
}
