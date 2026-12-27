package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ActionIsolation159Test {
    @Test fun onlyUnrelatedControlCanCoexistWithNativeNavigation() {
        val link=Item60("n01","Archiwum","View","",Box60(0,0,180,60),listOf("click"),
            browse106=BrowseNode106(BrowseNode106.Kind.NAVIGATION,1))
        val control=Item60("n02","Opcja","Switch","checked=true",Box60(0,150,180,210),listOf("toggle"))
        fun safe(vararg items:Item60)=Controller106.isolatedTarget159(
            View60("org.example.reference",1,1,300,600,items.toList()),items.single { it.id==link.id })
        assertTrue(safe(link,control))
        assertFalse(safe(link,control.copy(box=link.box)))
        assertFalse(safe(control,link.copy(state="parent=n02")))
        assertFalse(safe(link,control.copy(state="parent=n01")))
        assertFalse(safe(link,control.copy(state="parent=n03")))
        assertFalse(safe(link,control,control))
    }
}
