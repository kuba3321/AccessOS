package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ReadInterrupt129Test {
    @Test fun onlyAnEarlyCorrectionMayAdvanceTheFirstReadWithIdenticalView() {
        fun accepts(seq:Int, current:Int, correction:Boolean, live:Long=9L) =
            ReadInterrupt129.currentUpload(seq, 3, current, correction, 9L, live)
        assertTrue(accepts(1,3,false))
        assertTrue(accepts(1,4,true))
        assertFalse(accepts(1,4,false))
        assertFalse(accepts(1,5,true))
        assertFalse(accepts(1,4,true,10))
        assertFalse(accepts(1,3,false,10))
        assertTrue(accepts(2,3,false))
        assertFalse(accepts(2,4,true))
        assertFalse(accepts(2,3,false,10))
    }

    private val label = Item60("n01","Górskie szlaki","TextView","heading",Box60(10,10,290,50),emptyList())
    private val value = Item60("n02","Dolina","TextView","",Box60(10,60,290,90),emptyList())
    private val page = View60("org.example.guide",3,7,300,450,listOf(label,value))
    private val grant = Grant61(page.pkg,"test",12,"Katalog",Access61.READ)
    private val button = label.copy(role="Button",state="",ops=listOf("click"))
    private val list = value.copy(role="View",text="",ops=listOf("down"))
    private val row = Item60("n03","Park Authority\r\nDolina","View","parent=n02",value.box,listOf("long"))
    private fun projected(item:Item60 = row) = ReadingLines.project(grant,page.copy(items=listOf(button,list,item)))
    private fun offer(view:View60) = Controller106.offer(grant,view,view,null,false,Owner105.Scroll())

    private fun readyRead(view:View60) = ReadInterrupt129().apply {
        assertTrue(openRead(view,grant,offer(view)))
        assertTrue(intercept())
        assertTrue(corrected())
        finishRead(true)
        assertTrue(ready())
    }

    @Test fun anAmbiguousNumberNeverLeavesTheDeviceAndItsRowCannotBeCited() {
        val raw=projected(row.copy(text="Przewodnik\nWydanie 1234"))
        val stripped=offer(raw)
        val wire=checkNotNull(ReadInterrupt129.visible(stripped))
        assertEquals(stripped.items.map { it.id },wire.items.map { it.id })
        assertTrue(wire.items.none { it.text.any(Char::isDigit) })
        assertTrue(wire.items.any { it.role=="TextLine" && it.text=="Przewodnik" })
        assertFalse(ReadInterrupt129.citable(wire,"n03"))
        assertTrue(readyRead(raw).consumeRead(raw,grant,stripped))
        val changed=projected(row.copy(text="Przewodnik\nWydanie 5678"))
        assertFalse(readyRead(raw).consumeRead(changed,grant,offer(changed)))
        assertNull(ReadInterrupt129.visible(stripped.copy(items=listOf(
            label.copy(text="To"),value.copy(text="ken 1234")))))
        val numberOnly=page.copy(items=listOf(label.copy(text="1234")))
        assertNull(ReadInterrupt129.visible(numberOnly))
        assertFalse(ReadInterrupt129().openRead(numberOnly,grant,numberOnly))
        assertNull(ReadInterrupt129.visible(stripped.copy(items=listOf(
            label.copy(text="1234"),value.copy(text="56")))))
    }

    @Test fun onlyReadMayUseTheFullPassiveProjectionOfAnActionableSource() {
        val view = projected()
        assertEquals(2,view.items.count { it.role=="TextLine" })
        assertTrue(offer(view).items.all { it.ops.isEmpty() })
        assertFalse(ReadInterrupt129().open(view))
        val read = readyRead(view)
        val fresh = projected().copy(revision=8)
        assertTrue(read.consumeRead(fresh,grant.copy(),offer(fresh)))
        assertFalse(read.consumeRead(fresh,grant,offer(fresh)))
        assertFalse(readyRead(page).consume(page))
        val strict = interrupted().apply { corrected(); finishRead(true) }
        assertFalse(strict.consumeRead(page,grant,offer(page)))
    }

    @Test fun missingChangedOrActionableOffersFailAtBothChecks() {
        val view = projected()
        val full = offer(view)
        for (bad in listOf(view,full.copy(revision=8),full.copy(items=full.items.dropLast(1)),
            full.copy(items=full.items.drop(1)),full.copy(items=full.items.reversed()),
            full.copy(items=full.items.dropLast(1)+full.items.last().copy(text="Polana")))) {
            assertFalse(ReadInterrupt129().openRead(view,grant,bad))
            val read = readyRead(view)
            assertFalse(read.consumeRead(view,grant,bad))
            assertFalse(read.consumeRead(view,grant,full))
        }
        for (changed in listOf(view.items.dropLast(1),view.items.dropLast(1)+view.items.last().copy(text="Polana"))) {
            val forged = view.copy(items=changed)
            assertFalse(ReadInterrupt129().openRead(forged,grant,offer(forged)))
        }
    }

    @Test fun anIdenticalOfferCannotHideAChangedGrantOrMutatedSourceOps() {
        val ops = mutableListOf("long")
        val view = projected(row.copy(ops=ops))
        val full = offer(view)
        val read = readyRead(view)
        ops[0]="click"
        assertEquals(full,offer(view))
        assertFalse(read.consumeRead(view,grant,full))
        ops[0]="long"
        assertFalse(read.consumeRead(view,grant,full))
        for (changed in listOf(grant.copy(signer="other"),grant.copy(version=13),grant.copy(label="Park"))) {
            assertFalse(readyRead(view).consumeRead(view,changed,full))
        }
        for (bad in listOf(grant.copy(mode=Access61.NAV),grant.copy(autoTabs=true),grant.copy(network=true),
            grant.copy(assisted95=true),grant.copy(pkg="org.example.other"))) {
            assertFalse(ReadInterrupt129().openRead(view,bad,full))
        }
    }

    @Test fun strippingActionsCannotMakePrivateOrUnsupportedRowsPublic() {
        for (bad in listOf(row.copy(editorText="Dane"),row.copy(editorHint="Dane"),row.copy(editable=true),
            row.copy(emptyEditor=true),row.copy(verifiedWrite=true),row.copy(searchField=true),
            row.copy(ops=listOf("toggle")),row.copy(ops=listOf("set_text")),row.copy(pager105=true),
            row.copy(role="WebView"),row.copy(role="EditText"),row.copy(role="Switch"),
            row.copy(state="masked"),row.copy(state="parent=n02 checked=true"),row.copy(text="Kod dostępu"),
            row.copy(text="A\u200bB"),row.copy(text="A\tB"),row.copy(text="A".repeat(301)))) {
            val view = projected(bad)
            val stripped = view.copy(items=view.items.map { it.copy(ops=emptyList()) })
            assertFalse(ReadInterrupt129().openRead(view,grant,stripped))
        }
    }

    private fun interrupted(view: View60 = page) = ReadInterrupt129().apply {
        assertTrue(open(view))
        assertTrue(intercept())
        assertFalse(ready())
    }

    @Test fun eitherCallbackMayFinishFirstButBothAreRequiredExactlyOnce() {
        for (voiceFirst in listOf(false,true)) {
            val read = interrupted()
            assertFalse(read.intercept())
            if (voiceFirst) assertTrue(read.corrected()) else read.finishRead(true)
            assertFalse(read.ready())
            if (voiceFirst) read.finishRead(true) else assertTrue(read.corrected())
            assertTrue(read.ready())
            assertFalse(read.corrected())
            assertTrue(read.consume(if (voiceFirst) page else page.copy(revision=8)))
            assertFalse(read.ready())
            assertFalse(read.consume(page))
            assertFalse(read.open(page))
        }
    }

    @Test fun noLateUtteranceAndNoRecoveryFromANonReadingOrAnEarlyConsume() {
        val late = ReadInterrupt129()
        assertTrue(late.open(page))
        assertFalse(late.open(page.copy(revision=8)))
        assertFalse(late.corrected())
        late.finishRead(true)
        assertFalse(late.intercept())
        assertFalse(late.corrected())
        assertFalse(late.open(page))
        val rejected = interrupted()
        assertTrue(rejected.corrected())
        rejected.finishRead(false)
        rejected.finishRead(true)
        assertFalse(rejected.consume(page))
        val early = interrupted()
        early.finishRead(true)
        assertFalse(early.consume(page))
        assertFalse(early.corrected())
        assertFalse(early.open(page))
    }

    @Test fun stopRetiresAnUnusedOrPendingReadAndAnyLateCallbacks() {
        for (read in listOf(ReadInterrupt129(),interrupted(),interrupted().apply { corrected() },
            interrupted().apply { finishRead(true) },interrupted().apply { corrected(); finishRead(true) })) {
            read.stop()
            read.finishRead(true)
            assertFalse(read.open(page))
            assertFalse(read.intercept())
            assertFalse(read.corrected())
            assertFalse(read.ready())
            assertFalse(read.consume(page))
        }
    }

    @Test fun treeChangesAtTheSameRevisionOrAnOlderObservationBurnTheOnlyAttempt() {
        for (fresh in listOf(page.copy(revision=6),page.copy(window=4),page.copy(pkg="org.example.other"),
            page.copy(width=301),page.copy(dialog=true),page.copy(localOcrVeto=true),
            page.copy(items=page.items.reversed()),
            page.copy(items=listOf(label,value.copy(text="Polana"))),
            page.copy(items=listOf(label,value.copy(box=value.box.copy(top=62)))))) {
            val read = interrupted()
            read.finishRead(true)
            assertTrue(read.corrected())
            assertFalse(read.consume(fresh))
            assertFalse(read.consume(page))
        }
        val items = page.items.toMutableList()
        val changed = page.copy(items=items)
        val read = interrupted(changed)
        read.finishRead(true)
        assertTrue(read.corrected())
        items[1] = value.copy(state="focused")
        assertFalse(read.consume(changed))
    }

    @Test fun onlyPublicPassiveLabelsCanOpenTheWindow() {
        for (bad in listOf(value.copy(role="WebView"),value.copy(role="Button"),value.copy(role="EditText"),
            value.copy(ops=listOf("click")),value.copy(state="interactive"),value.copy(state="masked"),
            value.copy(text="Kod dostępu"),value.copy(editable=true),value.copy(editorText="Dane"),
            value.copy(id=label.id),value.copy(pager105=true))) {
            assertFalse(ReadInterrupt129().open(page.copy(items=listOf(label,bad))))
        }
        for (bad in listOf(page.copy(dialog=true),page.copy(localOcrVeto=true),page.copy(revision=-1),
            page.copy(items=emptyList()))) assertFalse(ReadInterrupt129().open(bad))
    }
}
