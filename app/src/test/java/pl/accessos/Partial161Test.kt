package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Partial161Test {
    private val title = Item60("n01","Pogoda","TextView","",Box60(40,40,400,110),emptyList())
    private val label = Item60("n02","Słonecznie","TextView","",Box60(40,140,400,220),emptyList())
    private val view = View60("org.example.weather",7,12,1000,1000,listOf(title,label))
    private val gap = Box60(480,480,500,500)

    @Test fun onlyTwoConsistentPassesQualifyForLocalWholeWindowInspection() {
        val pass=Partial161.Pass(view,gap,2,0,5)
        val another=pass.copy(view=view.copy())
        val projected=requireNotNull(Partial161.confirm173(pass,another))
        assertTrue(projected.items.isEmpty() && projected.localOcrVeto)
        assertTrue(Partial161.verified173(projected))
        assertFalse(HandsPolicy60.permits(projected,projected,Move60("back")))
        val stripped=projected.copy(omitted161=emptyList())
        assertFalse(HandsPolicy60.permits(stripped,stripped,Move60("home")))
        assertEquals(projected,Partial161.confirm173(another,pass))
        assertFalse(Partial161.verified173(requireNotNull(Partial161.project(view,listOf(gap)))))
        assertNull(Partial161.confirm173(pass,pass))
        for(changed in listOf(another.copy(parent=3),another.copy(index=1),another.copy(visited=6),
            another.copy(gap=gap.copy(top=481)),another.copy(view=view.copy(items=listOf(title))),
            another.copy(view=view.copy(revision=13)),another.copy(view=view.copy(window=8))))
            assertNull(Partial161.confirm173(pass,changed))
        for(fake in listOf(projected.copy(omitted161=emptyList()),projected.copy(omitted161=listOf(gap)),
            projected.copy(localOcrVeto=false),projected.copy(revision=14),projected.copy(window=9),
            projected.copy(items=listOf(label)),projected.copy(pkg="another.app"),
            projected.copy(width=1100),projected.copy(window162=Box60(40,50,1040,1050))))
            assertFalse(Partial161.verified173(fake))
    }

    @Test fun emptyKnownTreeCanStillProveItsWindowButNotAnUnknownRootOrMultipleGaps() {
        val local=requireNotNull(Window162.local(view.copy(items=emptyList()),Box60(10,30,980,960)))
        fun confirm(pass:Partial161.Pass)=Partial161.confirm173(pass,pass.copy(view=pass.view.copy()))
        val pass=Partial161.Pass(local,gap,2,0,3)
        val result=requireNotNull(confirm(pass))
        assertEquals(local.window162,result.window162)
        assertTrue(Partial161.verified173(result))
        assertNull(confirm(pass.copy(parent=1)))
        assertNull(confirm(pass.copy(visited=2)))
        assertNull(confirm(pass.copy(gap=Box60(0,0,900,900))))
        assertNull(Partial161.project(local,listOf(gap,gap)))
        assertNull(confirm(pass.copy(view=local.copy(items=listOf(title.copy(text="Autoryzuj"))))))
    }

    @Test fun smallGapKeepsWindowIdentityButWithholdsAllNodesAndLocalOcr() {
        val result = requireNotNull(Partial161.project(view,listOf(gap)))
        assertEquals(view.copy(items=emptyList(),localOcrVeto=true,omitted161=result.omitted161),result)
        assertTrue(result.omitted161.any {
            it.left < gap.left && it.top < gap.top && it.right > gap.right && it.bottom > gap.bottom
        })
        assertFalse(Box60(0,0,view.width,view.height) in result.omitted161)
        assertTrue(result.omitted161.all {
            it.left >= 0 && it.top >= 0 && it.right <= view.width && it.bottom <= view.height
        })
    }

    @Test fun missingContentCannotHideAnUnsafeSiblingOrDialog() {
        assertNull(Partial161.project(view.copy(dialog=true),listOf(gap)))
        val unsafe = listOf(
            label.copy(role="Button",ops=listOf("click")),
            label.copy(role="ScrollView",ops=listOf("down")),
            label.copy(role="EditText",editable=true,ops=listOf("set_text")),
            label.copy(editorText="1234"),
            label.copy(role="WebView"),
            label.copy(state="masked"),
            label.copy(text="Kod SMS")
        )
        for (item in unsafe) {
            assertNull(Partial161.project(view.copy(items=listOf(title,item)),listOf(gap)))
        }
    }

    @Test fun wholeWindowTooManyGapsAndInvalidBoundsFailClosed() {
        assertNull(Partial161.project(view,listOf(Box60(0,0,view.width,view.height))))
        val nine = List(9) { n -> Box60(50+n*100,700,60+n*100,710) }
        assertNull(Partial161.project(view,nine))
        for (bad in listOf(gap.copy(left=-1),gap.copy(top=-1),gap.copy(right=view.width+1),
            gap.copy(bottom=view.height+1),gap.copy(left=gap.right),gap.copy(bottom=gap.top-1))) {
            assertNull(Partial161.project(view,listOf(gap,bad)))
        }
    }
}
