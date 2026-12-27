package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class WebScroll175Test {
    private val host=Item60("n01","","WebView","",Box60(0,0,400,700),listOf("down"))
    private val label=Item60("n02","Pogoda","TextView","parent=n01",Box60(10,20,110,80),emptyList())
    private val view=View60("org.example.guide",7,12,400,800,listOf(host,label),localOcrVeto=true)
    private val down=Move60("down",host.id)

    @Test fun actionsMentionedInAStaticDocumentAreNotInstructionsOrSecrets() {
        val root=host.copy(text="Installing and removing software")
        val table=label.copy(role="GridView",text="Tools",box=Box60(0,0,350,400))
        val paragraph=label.copy(id="n03",text="Restore the original files",state="parent=n02")
        val page=view.copy(items=listOf(root,table,paragraph))
        assertTrue(WebScroll175.permits(page,down))
        assertTrue(PrivacyText157.safe("Installing and removing software"))
        assertFalse(WebScroll175.permits(page,Move60("click","n03")))
        assertEquals(Decision60.DENY, Guard60.classify(paragraph.copy(ops=listOf("click")),"click"))
        for (secret in listOf("Password", "Kod SMS", "Numer karty", "Login", "E-mail", "OTP")) {
            assertFalse(WebScroll175.permits(page.copy(items=listOf(root,table,paragraph.copy(text=secret))),down))
            assertFalse(PrivacyText157.safe(secret))
        }
    }

    @Test fun verticalDirectionMustBeOfferedByTheSameDocumentOnBothReads() {
        assertTrue(WebScroll175.target(view,host))
        assertTrue(WebScroll175.permits(view,down))
        assertEquals(4096,WebScroll175.action(view,view,down,listOf("down")))
        val both=view.copy(items=listOf(host.copy(ops=listOf("up","down")),label))
        assertEquals(8192,WebScroll175.action(both,both,Move60("up",host.id),listOf("up","down")))
        assertNull(WebScroll175.action(view,both,down,listOf("up","down")))
        assertNull(WebScroll175.action(view,view,down,listOf("up")))
        assertNull(WebScroll175.action(view,view.copy(revision=13),down,listOf("down")))
        for(m in listOf(Move60("click",host.id),Move60("up",host.id),Move60("down",label.id),
            down.copy(value="x"),down.copy(box=label.box),down.copy(percent=1)))
            assertFalse(WebScroll175.permits(view,m))
    }

    @Test fun aSecondHostOrAControlNeverBecomesAPassiveDocument() {
        for(bad in listOf(host.copy(id="n03"),label.copy(text="Kod SMS"),label.copy(ops=listOf("click")),
            label.copy(role="Tab"),label.copy(role="EditText"),label.copy(role="Button"),label.copy(editable=true),
            label.copy(state=""),label.copy(state="parent=n99"),label.copy(box=Box60(10,680,80,725))))
            assertFalse(WebScroll175.target(view.copy(items=listOf(host,bad)),host))
        for(v in listOf(view.copy(dialog=true),view.copy(localOcrVeto=false),view.copy(revision=-1),
            view.copy(omitted161=listOf(label.box)),view.copy(items=listOf(host))))
            assertFalse(WebScroll175.target(v,host))
        for(ops in listOf(listOf("left"),listOf("down","click"),listOf("down","down"),emptyList())) {
            val fake=host.copy(ops=ops)
            assertFalse(WebScroll175.target(view.copy(items=listOf(fake,label)),fake))
        }
    }

    @Test fun onlyAnAttestedSingleChromiumDocumentCanReplaceThePassiveShell() {
        val shell=host.copy(ops=emptyList())
        val doc=host.copy(id="n02",state="parent=n01 focused",box=host.box.copy(right=402))
        val child=label.copy(id="n03",state="parent=n02")
        val raw=view.copy(width=420,items=listOf(shell,doc,child))
        val result=WebScroll175.project(raw,doc.id,listOf("down"),doc.id,420)
        val target=doc.copy(state="",box=host.box)
        assertEquals(listOf(target,child),result.items)
        assertTrue(WebScroll175.target(result,target))
        val edge=child.copy(box=child.box.copy(right=402))
        val cropped=WebScroll175.project(raw.copy(items=listOf(shell,doc,edge)),doc.id,listOf("down"),doc.id,420)
        assertEquals(listOf(target,edge.copy(box=edge.box.copy(right=400))),cropped.items)
        val over=edge.copy(box=edge.box.copy(right=403))
        assertTrue(WebScroll175.project(raw.copy(items=listOf(shell,doc,over)),doc.id,listOf("down"),doc.id,420)
            .items.all { it.ops.isEmpty() })
        assertTrue(WebScroll175.project(raw,doc.id,listOf("down"),null,420).items.all { it.ops.isEmpty() })
        assertTrue(WebScroll175.project(view,null,emptyList(),null,420).items.all { it.ops.isEmpty() })
        assertTrue(WebScroll175.project(raw.copy(items=listOf(shell,doc,child.copy(state="parent=n01"))),
            doc.id,listOf("down"),doc.id,420).items.all { it.ops.isEmpty() })
    }

    @Test fun linkEvidenceOnlyRemovesActionsAndCannotActivateANativeSibling() {
        val link=label.copy(ops=listOf("click","long"))
        val raw=view.copy(items=listOf(host,link))
        fun projected(page:View60)=WebScroll175.project(page,host.id,host.ops,null,420,setOf(link.id))
        val page=projected(raw)
        assertEquals(view,page)
        assertTrue(WebScroll175.permits(page,down))
        for(op in listOf("click","long","down","set_text")) {
            val move=Move60(op,link.id)
            assertFalse(WebScroll175.permits(page,move))
            assertNull(WebScroll175.action(page,page,move,listOf("down")))
            assertFalse(HandsPolicy60.permits(page,page,move))
        }
        assertFalse(WebScroll175.permits(WebScroll175.project(raw,host.id,host.ops,null,420),down))
        for(bad in listOf(link.copy(role="Button"),link.copy(ops=listOf("click","toggle")),
            link.copy(text="Kup teraz"),link.copy(editable=true),link.copy(role="Tab"),
            link.copy(state="",box=Box60(10,720,110,760)))) {
            assertFalse(WebScroll175.permits(projected(raw.copy(items=listOf(host,label.copy(id="n03"),bad))),down))
        }
    }

    @Test fun actionsAreCanonicalEvenWhenAndroidListsForwardFirst() {
        val raw=host.copy(ops=listOf("down","up"))
        val page=WebScroll175.project(view.copy(items=listOf(raw,label)),raw.id,listOf("up","down"),null,420)
        assertEquals(listOf("up","down"),page.items.first().ops)
        assertTrue(WebScroll175.permits(page,down))
    }
}
