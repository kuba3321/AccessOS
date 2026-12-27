package pl.accessos

import org.junit.Assert.*
import org.junit.Test
import pl.accessos.BrowseNode106.Kind

class BrowseNode106Test {
    @Test fun onlyExplicitLocalAndroidEvidenceCanMarkANavigationCandidate() {
        val name="android.view.View"
        val collection=BrowseNode106.Group("androidx.recyclerview.widget.RecyclerView",12,1,0,false)
        val cell=BrowseNode106.Cell(2,0,1,1)
        val menuItem="com.google.android.material.internal.NavigationMenuItemView"
        val button="android.widget.Button"
        assertEquals(BrowseNode106(Kind.CELL,7,2,12),BrowseNode106.identify(name,7,false,collection,cell))
        val strip=collection.copy(rows=1,columns=3,selection=1)
        assertEquals(BrowseNode106(Kind.CHOICE,7,1,3),
            BrowseNode106.identify(name,7,false,strip,BrowseNode106.Cell(0,1,1,1)))
        assertEquals(BrowseNode106(Kind.ROW,7),BrowseNode106.identify(name,7,false,null,null))
        assertEquals(BrowseNode106(Kind.NAVIGATION,7),BrowseNode106.identify(menuItem,7,false,null,null))
        assertEquals(BrowseNode106(Kind.POPUP,7),BrowseNode106.identify(button,7,true,null,null))
        assertNull(BrowseNode106.identify(button,7,false,null,null))
        assertNull(BrowseNode106.identify(button,7,false,collection,cell))
        assertNull(BrowseNode106.identify("custom.NavigationMenuItemView",7,false,null,null))
        assertNull(BrowseNode106.identify(name,7,true,null,null))
        assertNull(BrowseNode106.identify(name,null,false,collection,cell))
        assertNull(BrowseNode106.identify(name,7,false,collection,null))
        assertNull(BrowseNode106.identify(name,7,false,null,cell))
        for (invalid in listOf(collection.copy(rows=2),collection.copy(selection=1),collection.copy(selection=2),
            collection.copy(hierarchical=true),collection.copy(columns=2),
            collection.copy(name="custom.RecyclerView"))) {
            assertNull(BrowseNode106.identify(name,7,false,invalid,cell))
        }
        for (invalid in listOf(cell.copy(row=-1),cell.copy(row=12),cell.copy(column=1),
            cell.copy(height=2),cell.copy(width=2))) {
            assertNull(BrowseNode106.identify(name,7,false,collection,invalid))
        }
    }
}
