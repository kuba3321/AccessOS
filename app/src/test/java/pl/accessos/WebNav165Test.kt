package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class WebNav165Test {
    private val host = Item60("n01", "", "WebView", "", Box60(0, 0, 400, 500), listOf("down"))
    private val bar = Item60("n02", "Działy", "View", "parent=n01", Box60(0, 0, 400, 60), emptyList())
    private val click = Move60("click", "n04")

    private fun page(selected: Int = 0, text: String = "Stare wydanie", revision: Long = 1): View60 {
        val tabs = listOf("Opis", "Historia").mapIndexed { index, label ->
            val active = index == selected
            Item60("n0${index + 3}", label, "Tab", if (active) "parent=n02 selected" else "parent=n02",
                Box60(index * 200, 0, (index + 1) * 200, 60), if (active) emptyList() else listOf("click"),
                webTab165 = WebTab165(7, index, 2, active))
        }
        val content = Item60("n05", text, "TextView", "parent=n01", Box60(10, 90, 365, 140), emptyList())
        return View60("test.reader", 4, revision, 400, 620, listOf(host, bar) + tabs + content, localOcrVeto = true)
    }

    private fun View60.replace(i: Int, change: (Item60) -> Item60) =
        copy(items = items.mapIndexed { index, item -> if (index == i) change(item) else item })
    private fun valid(v: View60) = WebNav165.target(v, v.items.single { it.id == click.id })

    @Test fun onlyClassifiedInactiveTabInACompletePublicMenu() {
        val v = page()
        assertTrue(valid(v))
        assertFalse(WebNav165.target(v, v.items[2]))
        assertFalse(WebNav165.target(v, v.items[3].copy(text = "Inna nazwa")))
        for (invalid in listOf(
            v.copy(localOcrVeto = false), v.copy(dialog = true), v.copy(items = v.items - host),
            v.copy(items = v.items + host.copy(id = "n06")),
            v.replace(0) { it.copy(text = "Historia") },
            v.replace(3) { it.copy(webTab165 = null) },
            v.replace(3) { it.copy(webTab165 = WebTab165(8, 1, 2, false)) },
            v.replace(3) { it.copy(webTab165 = WebTab165(7, 0, 2, false)) },
            v.replace(3) { it.copy(webTab165 = WebTab165(7, 1, 3, false)) },
            v.replace(3) { it.copy(webTab165 = WebTab165(7, 1, 2, true)) },
            v.replace(3) { it.copy(text = "OPIS") }, v.replace(3) { it.copy(text = "Zapisz") },
            v.replace(3) { it.copy(state = "parent=n01") }, v.replace(1) { it.copy(state = "") },
            v.replace(3) { it.copy(ops = listOf("click", "long")) },
            v.replace(2) { it.copy(box = it.box.copy(right = 201)) },
            v.replace(0) { it.copy(box = it.box.copy(right = 399)) },
            v.replace(4) { it.copy(box = it.box.copy(top = 59)) },
            v.replace(4) { it.copy(text = "Hasło") }, v.replace(4) { it.copy(role = "EditText", editable = true) },
            v.replace(4) { it.copy(role = "CheckBox") }, v.replace(4) { it.copy(ops = listOf("toggle")) }
        )) assertFalse(valid(invalid))
    }

    @Test fun switchNeedsTheSameMenuAndIndependentFreshContentInTheHost() {
        val before = page()
        val after = page(1, "Dzieje miasta", 2)
        assertTrue(WebNav165.switched(before, click, after))
        assertFalse(WebNav165.switched(before, click.copy(value = "x"), after))
        assertFalse(WebNav165.switched(before, Move60("click", "n03"), after))
        for (invalid in listOf(
            after.copy(pkg = "test.other"), after.copy(window = 9), after.copy(revision = 1),
            after.copy(window162 = Box60(30, 0, 430, 620)),
            page(0, "Dzieje miasta", 2), page(1, revision = 2), page(1, "Historia", 2),
            page(1, "STARE   WYDANIE", 2),
            after.replace(3) { it.copy(text = "Zbiory") },
            after.replace(4) { it.copy(state = "", box = Box60(30, 540, 300, 600)) },
            after.replace(4) { it.copy(state = "parent=n04", box = Box60(210, 10, 390, 40)) },
            after.replace(4) { it.copy(ops = listOf("click")) }
        )) assertFalse(WebNav165.switched(before, click, invalid))
    }

    @Test fun chromiumRoundingIsLocalToAdjacentEqualTabWidgetCells() {
        fun rounded(v:View60) = v.copy(width=1100,height=1200,items=v.items.mapIndexed { i,item ->
            when(i) {
                0 -> item.copy(box=Box60(53,363,1027,993))
                1 -> item.copy(role="TabWidget",box=Box60(74,384,1011,515))
                2 -> item.copy(box=Box60(74,384,496,515))
                3 -> item.copy(box=Box60(494,384,916,515))
                else -> item.copy(box=Box60(74,559,1011,617))
            }
        })
        val before=rounded(page())
        val after=rounded(page(1,"Dzieje miasta",2))
        assertTrue(valid(before))
        assertTrue(WebNav165.switched(before,click,after))
        assertFalse(WebNav165.switched(before,click,rounded(page(1,revision=2))))
        assertFalse(valid(before.replace(1) { it.copy(role="View") }))
        assertFalse(valid(before.replace(3) { it.copy(box=Box60(493,384,915,515)) }))
        assertFalse(valid(before.replace(3) { it.copy(box=Box60(494,385,916,515)) }))
        assertFalse(valid(before.replace(4) { it.copy(box=Box60(495,514,600,617)) }))
    }

    @Test fun tallerPanelMayEnableScrollingButScrollIsNeverProofByItself() {
        val short = page().replace(0) { it.copy(ops = emptyList()) }
        val tall = page(1, "Dzieje miasta", 2)
        assertTrue(WebNav165.switched(short, click, tall))
        assertFalse(WebNav165.switched(short, click, page(1, revision = 2)))
        assertFalse(WebNav165.switched(short, click, tall.replace(0) { it.copy(ops = listOf("click")) }))
        assertFalse(WebNav165.switched(short, click, tall.replace(0) { it.copy(text = "Inna strona") }))
        assertFalse(WebNav165.switched(short, click, tall.replace(0) { it.copy(box = it.box.copy(bottom = 450)) }))
        assertFalse(WebNav165.switched(short, click, tall.replace(1) { it.copy(ops = listOf("down")) }))
    }

    @Test fun onlyKnownHostFocusMayBeRemovedFromACompleteNonEditableWebMenu() {
        val focused = page().replace(0) { it.copy(state = "focused") }
        fun normalize(view:View60, id:String?) = view.items.toMutableList().let {
            WebNav165.normalizeHost(it, id)
            view.copy(items = it)
        }
        assertEquals(page(), normalize(focused, host.id))
        assertEquals(focused, normalize(focused, null))
        assertEquals(focused, normalize(focused, "n02"))
        for (invalid in listOf(
            focused.replace(0) { it.copy(state = "focused disabled") },
            focused.replace(0) { it.copy(ops = listOf("click")) },
            focused.replace(4) { it.copy(editable = true) },
            focused.copy(items = listOf(focused.items.first()))
        )) assertEquals(invalid, normalize(invalid, host.id))
    }

    @Test fun invisibleContainerDoesNotRemoveTheNeedForEvidenceBeyondTheTabs() {
        fun direct(v: View60) = v.copy(items = v.items.filterNot { it == bar }.map {
            it.copy(state = it.state.replace("parent=n02", "parent=n01"))
        })
        val before = direct(page())
        val after = direct(page(1, "Dzieje miasta", 2))
        assertTrue(valid(before))
        assertTrue(WebNav165.switched(before, click, after))
        val unrelated = after.items.last().copy(id = "n06", state = "", box = Box60(30, 550, 380, 610))
        val unchanged = direct(page(1, revision = 2))
        assertFalse(WebNav165.switched(before, click, unchanged.copy(items = unchanged.items + unrelated)))
        assertFalse(WebNav165.switched(before, click, after.copy(items = after.items.map {
            it.copy(webTab165 = it.webTab165?.copy(group = 8))
        })))
    }

    @Test fun onlyAnAttestedSoleDocumentMayShareTheNativeWebViewBounds() {
        val shell=host.copy(id="n07",ops=emptyList())
        val doc=host.copy(state="parent=n07")
        fun normalized(outer:Item60=shell, inner:Item60=doc, attested:String?=inner.id,
                       extra:List<Item60> = emptyList(), dpi:Int=0):View60 {
            val items=(listOf(outer,inner)+page().items.drop(1)+extra).toMutableList()
            WebNav165.normalizeHost(items,null,attested,dpi)
            return page().copy(items=items)
        }
        assertEquals(page(),normalized())
        assertTrue(valid(normalized()))
        val tall=shell.copy(box=shell.box.copy(bottom=580))
        assertEquals(page(),normalized(outer=tall))
        assertTrue(valid(normalized(outer=tall)))
        assertFalse(valid(normalized(outer=shell.copy(box=shell.box.copy(bottom=499)))))
        val overlay=bar.copy(id="n08",state="",box=Box60(10,520,380,550))
        assertFalse(valid(normalized(outer=tall,extra=listOf(overlay))))
        val rounded=doc.copy(box=doc.box.copy(right=404))
        assertEquals(page(),normalized(inner=rounded,dpi=420))
        assertFalse(valid(normalized(inner=rounded,dpi=160)))
        assertFalse(valid(normalized(inner=doc.copy(box=doc.box.copy(right=405)),dpi=420)))
        assertFalse(valid(normalized(inner=doc.copy(box=doc.box.copy(left=-1)),dpi=420)))
        assertFalse(valid(normalized(outer=shell.copy(box=shell.box.copy(right=399)),dpi=420)))
        assertFalse(valid(normalized(attested=null)))
        assertFalse(valid(normalized(inner=doc.copy(state=""))))
        assertFalse(valid(normalized(inner=doc.copy(box=doc.box.copy(left=2)))))
        assertFalse(valid(normalized(outer=shell.copy(ops=listOf("click")))))
        assertFalse(valid(normalized(extra=listOf(bar.copy(id="n08",state="parent=n07")))))
        assertFalse(valid(normalized(extra=listOf(host.copy(id="n08")))))
    }
}
