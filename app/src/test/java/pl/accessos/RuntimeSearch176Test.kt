package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class RuntimeSearch176Test {
    private val grant = Grant61("org.example.fieldguide","signed",7,"Przewodnik",Access61.NAV,network=true)
    private val goal = "Wyszukaj drzewa"
    private val field = Item60("n02","Szukaj","View","editable",Box60(10,80,330,136),
        listOf("click","set_text"),editable=true,emptyEditor=true,searchField=true,
        editorHint="Szukaj",nativeSearch152=true)
    private val title = Item60("n01","Szukaj w katalogu","TextView","heading",Box60(0,0,320,55),emptyList())
    private val before = View60(grant.pkg,8,1,360,760,listOf(title,field))
    private val write = Move60("set_text",field.id,"drzewa")
    private val list = Item60("n03","","ListView","",Box60(0,180,360,640),listOf("down"))
    private val row = Item60("n04","Klon","TextView","parent=n03",Box60(5,190,340,245),emptyList())
    private val typed = field.copy(text=write.value,editorText=write.value,emptyEditor=false,state="editable focused")
    private val after = before.copy(revision=2,items=listOf(title,typed,list,row))

    private fun owner(steps: Int = 6) = Runtime60(steps,control101=ControlProfile101.STANDARD,owner106=true) { 0L }
    private fun started(steps: Int = 6, request:String=goal, live: () -> Boolean = { true }) = owner(steps).also {
        assertTrue(it.observe(before,grant))
        assertTrue(it.offerSearch176(before,request,live=live))
    }
    private fun receipt() = SearchResult152(before,write,network176=true)
    private fun sent(run: Runtime60): SearchResult152 {
        val result = receipt()
        assertTrue(run.reserve175(before,write))
        assertTrue(run.dispatchSearch176(before,write,result))
        run.accepted(before,write)
        return result
    }
    private fun picture(view: View60): Photo60 {
        val bytes = byteArrayOf(2,5,8)
        return Photo60(view,bytes,Ground60.stamp(bytes),5,"a".repeat(44))
    }

    @Test fun textOnlyOfferBindsOneLiteralSearchAndCannotOpenAnImageOrAnotherOperation() {
        val run = owner()
        assertTrue(run.observe(before,grant))
        assertFalse(run.allows(before,write))
        assertFalse("set_text" in run.available(before).items.last().ops)
        assertFalse(run.attachFrame149(before,grant,picture(before)) { true })
        assertTrue(run.offerSearch176(before,goal) { true })
        assertFalse(run.offerSearch176(before,"Wyszukaj sosny") { true })
        assertEquals(listOf("set_text"),run.available(before).items.flatMap { it.ops })
        assertTrue(run.availableOps(before,setOf("vision","back","wait","read_chart")).isEmpty())
        assertFalse(run.attachFrame149(before,grant,picture(before)) { true })
        for (move in listOf(write.copy(value="krzewy"), write.copy(id=title.id), write.copy(percent=50),
            Move60("done",title.id), Move60("click",field.id), Move60("vision"), Move60("wait")))
            assertFalse(run.allows(before,move))
        assertTrue(run.allows(before,Move60("abort")))
        assertTrue(run.allows(before,write))
    }

    @Test fun onlyTheSameAcknowledgedWriteCanExposeTheProvenRow() {
        val run = started()
        val result = sent(run)
        assertTrue(result.current(grant,after))
        assertTrue(run.observe(after,grant))
        assertFalse(run.allows(after,Move60("done",row.id)))
        assertTrue(run.resultSearch176(after,result) { true })
        assertFalse(run.attachFrame149(after,grant,picture(after)) { true })
        val available = run.available(after)
        assertTrue(available.items.all { it.ops.isEmpty() })
        assertEquals(listOf(row),result.offer(grant,after,available)?.items)
        assertTrue(run.allows(after,Move60("done",row.id)))
        assertFalse(run.allows(after,Move60("done",field.id)))
        assertFalse(run.allows(after,Move60("done",title.id)))
        assertFalse(run.allows(after,Move60("down",list.id)))
        assertFalse(run.allows(after,write))
        assertTrue(run.history().none { write.value in it || row.text in it })
    }

    @Test fun neitherAFieldNorAnUntrustedGoalSuppliesTheMissingScope() {
        for (run in listOf(owner(1), Runtime60(owner106=true) { 0L },
            Runtime60(control101=ControlProfile101.STANDARD) { 0L })) {
            assertTrue(run.observe(before,grant))
            assertFalse(run.offerSearch176(before,goal) { true })
        }
        for (bad in listOf("", "Wyszukaj hasło", "Wyszukaj 1234567890")) {
            val run = owner()
            assertTrue(run.observe(before,grant))
            assertFalse(run.offerSearch176(before,bad) { true })
        }
        val run = owner()
        assertTrue(run.observe(before,grant))
        assertFalse(run.offerSearch176(before,goal) { false })
        assertFalse(run.offerSearch176(before,goal) { true })
        assertFalse(run.allows(before,write))
    }

    @Test fun aMissingReceiptAnUncertainDispatchOrAChangedWindowCannotContinue() {
        val noAck = started()
        assertTrue(noAck.reserve175(before,write))
        assertTrue(noAck.dispatchSearch176(before,write,receipt()))
        assertFalse(noAck.observe(after,grant))
        val wrong = started()
        assertTrue(wrong.reserve175(before,write))
        assertFalse(wrong.dispatchSearch176(before,write.copy(value="krzewy"),receipt()))
        assertFalse(wrong.dispatchSearch176(before,write,receipt()))
        val duplicate = started()
        val result = sent(duplicate)
        assertFalse(duplicate.dispatchSearch176(before,write,result))
        assertFalse(duplicate.reserve175(before,write))
        assertFalse(duplicate.pause(unissued=true))
        val moved = started()
        sent(moved)
        assertFalse(moved.observe(after.copy(window=9),grant))
        val other = started()
        sent(other)
        assertTrue(other.observe(after,grant))
        assertFalse(other.resultSearch176(after,receipt()) { true })
    }

    @Test fun lostPermissionBeforeDispatchOrReadingRetiresTheOffer() {
        var live=true
        val first = started { live }
        assertTrue(first.reserve175(before,write))
        live=false
        assertFalse(first.dispatchSearch176(before,write,receipt()))
        live=true
        assertFalse(first.dispatchSearch176(before,write,receipt()))
        val run = started()
        val result = sent(run)
        assertTrue(run.observe(after,grant))
        assertTrue(run.resultSearch176(after,result) { live })
        assertNotNull(result.offer(grant,after,run.available(after)))
        live=false
        assertFalse(run.allows(after,Move60("done",row.id)))
        live=true
        assertFalse(run.allows(after,Move60("done",row.id)))
    }

    @Test fun freshRowsPreventReplacementBeforeAndAfterOfferAndRemainReadable() {
        val nextMove = write.copy(value="krzewy")
        val read = Move60("done",row.id)
        for (alreadyOffered in listOf(false,true)) {
            val run = started()
            val result = sent(run)
            assertTrue(run.observe(after,grant))
            assertTrue(run.resultSearch176(after,result) { true })
            fun offerRows() = assertEquals(listOf(row),result.offer(grant,after,run.available(after))?.items)
            if (alreadyOffered) offerRows()
            assertFalse(run.offerSearch176(after,goal,result) { true })
            assertFalse(run.reserve175(after,nextMove))
            if (!alreadyOffered) offerRows()
            assertTrue(run.reserve175(after,read))
        }
    }

    @Test fun filteredRowsDoNotProveAnEmptyListOrAuthorizeRewriting() {
        val echoed=row.copy(text="Polskie drzewa")
        val duplicate=row.copy(id="n05",box=Box60(5,260,340,315))
        val button=row.copy(role="Button",ops=listOf("click"))
        val focused=row.copy(state=row.state+" focused")
        for (candidates in listOf(listOf(echoed),listOf(row,duplicate),listOf(button),listOf(focused))) {
            val result=receipt()
            val found=after.copy(items=after.items-row+candidates)
            assertTrue(result.applied176(grant,before,found,write))
            assertFalse(result.current(grant,found))
            assertTrue(result.ambiguousRows176())
            assertFalse(result.canCorrect176(grant,found,"Wyszukaj krzewy",true))
            assertFalse(result.current(grant,found))
            assertNull(result.offer(grant,found,found))
            assertFalse(result.canCorrect176(grant,after.copy(revision=3,items=after.items-row),
                "Wyszukaj krzewy",true))
        }
    }

    @Test fun aCorrectionCannotSubstituteANewRequestOrRestoreAForeignReceipt() {
        val noRows=after.copy(items=after.items-row)
        for (differentReceipt in listOf(false,true)) {
            val run=started()
            val first=sent(run)
            assertTrue(first.canCorrect176(grant,noRows,goal,true))
            assertTrue(run.observe(noRows,grant))
            if (differentReceipt) {
                assertFalse(run.resultSearch176(noRows,receipt()) { true })
                assertFalse(run.resultSearch176(noRows,first) { true })
            } else {
                assertTrue(run.resultSearch176(noRows,first) { true })
                assertFalse(run.offerSearch176(noRows,"Wyszukaj krzewy",first) { true })
                assertFalse(run.allows(noRows,write.copy(value="krzewy")))
            }
        }
    }

    @Test fun aCorrectedTermNeedsTheCurrentProofAndItsOwnReservedRead() {
        val nextGoal = "Wyszukaj drzewa lub krzewy"
        val nextMove = write.copy(value="krzewy")
        val empty = after.copy(items=after.items-row)
        for (steps in listOf(2,4)) {
            val run = started(steps,nextGoal)
            val first = sent(run)
            assertFalse(first.current(grant,empty))
            assertTrue(first.canCorrect176(grant,empty,nextGoal,true))
            assertTrue(run.observe(empty,grant))
            assertTrue(run.resultSearch176(empty,first) { true })
            assertEquals(steps>2,run.offerSearch176(empty,nextGoal,first) { true })
            if (steps==2) continue
            assertFalse(run.allows(empty,write))
            assertTrue(run.reserve175(empty,nextMove))
            val second = requireNotNull(first.correct176(grant,empty,nextMove,nextGoal,true))
            assertTrue(run.dispatchSearch176(empty,nextMove,second))
            run.accepted(empty,nextMove)
            val next = after.copy(revision=3,items=listOf(title,typed.copy(text="krzewy",editorText="krzewy"),
                list,row.copy(text="Lilak")))
            assertTrue(run.observe(next,grant))
            assertTrue(run.resultSearch176(next,second) { true })
            assertFalse(run.offerSearch176(next,goal,second) { true })
            assertNotNull(second.offer(grant,next,run.available(next)))
            assertTrue(run.allows(next,Move60("done",row.id)))
        }
    }

    @Test fun legacySearchRemainsSeparateAndPendingNavigationCannotBeReplaced() {
        val legacy = owner()
        assertTrue(legacy.observe(before,grant.copy(network=false)))
        assertTrue(legacy.allows(before,write))
        val from = before.copy(revision=0,items=listOf(list))
        for (accepted in listOf(false,true)) {
            val run = owner()
            val move = Move60("down",list.id)
            assertTrue(run.observe(from,grant))
            assertTrue(run.reserve175(from,move))
            if (accepted) run.accepted(from,move)
            assertTrue(run.observe(before,grant))
            assertEquals(accepted,run.offerSearch176(before,goal) { true })
        }
    }
}
