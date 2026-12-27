package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class GestureHeading128Test {
    private val grant = Grant61("org.example.canvas","signed",1,"Plansza",Access61.NAV)
    private val before = View60(grant.pkg,2,4,500,700,emptyList())
    private val title = Item60("n01","Górskie szlaki","TextView","heading",Box60(20,20,480,70),emptyList())
    private val labels = listOf("Mapa","Las","Łąka","Dolina","Potok","Polana").mapIndexed { i,text ->
        Item60("n0${i+2}",text,"TextView","",Box60(20,100+80*i,480,150+80*i),emptyList())
    }
    private val after = before.copy(revision=5,items=listOf(title))

    @Test fun onlyTheLiveHeadingIsReadFromOneToSixPassiveLeaves() {
        for (size in 1..6) {
            val page = after.copy(items=labels.take(size-1)+title)
            val proof = requireNotNull(LocalVision104.afterGesture(before,page,grant))
            assertEquals(title.text,proof.read(page))
            assertNull(proof.read(page.copy(revision=6,items=page.items.dropLast(1)+title.copy(text="Inny szlak"))))
        }
        assertNull(LocalVision104.afterGesture(before,after.copy(items=labels+title),grant))
    }

    @Test fun ambiguousMissingOrUnsafeHeadingsAndSiblingsVetoTheWholeReading() {
        val label = labels.first()
        for (items in listOf(
            listOf(label),listOf(title.copy(text="Szlak 7")),listOf(title,label.copy(state="heading")),
            listOf(title,label.copy(text="GÓRSKIE  SZLAKI")),listOf(title,label.copy(text="Mapa 2")),
            listOf(title,label.copy(role="Button",ops=listOf("click"))),
            listOf(title,label.copy(state="focused",editable=true)),listOf(title,label.copy(state="masked"))
        )) assertNull(LocalVision104.afterGesture(before,after.copy(items=items),grant))
    }

    @Test fun evidenceRequiresAnEmptyCanvasANewerRevisionAndTheSameOfflineWindow() {
        for (page in listOf(after.copy(window=3),after.copy(pkg="org.example.other"),after.copy(dialog=true),
            after.copy(revision=before.revision),after.copy(revision=3),after.copy(localOcrVeto=true)))
            assertNull(LocalVision104.afterGesture(before,page,grant))
        assertNull(LocalVision104.afterGesture(before.copy(items=labels.take(1)),after,grant))
        assertNull(LocalVision104.afterGesture(before.copy(localOcrVeto=true),after,grant))
        assertNull(LocalVision104.afterGesture(before,after,grant.copy(network=true)))
    }
}
