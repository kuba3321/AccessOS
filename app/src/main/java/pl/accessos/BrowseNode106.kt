package pl.accessos

/** Local accessibility facts. They never enter Wire60 or constitute a grant. */
internal data class BrowseNode106(val kind:Kind, val group:Int, val index:Int = -1, val size:Int = -1) {
    enum class Kind { NAVIGATION, POPUP, CHOICE, CELL, ROW, PAGER }
    data class Group(val name:String,val rows:Int,val columns:Int,val selection:Int,val hierarchical:Boolean)
    data class Cell(val row:Int,val column:Int,val height:Int,val width:Int)
    companion object {
        private val menu = setOf("com.google.android.material.internal.NavigationMenuItemView",
            "com.google.android.material.navigation.NavigationBarItemView",
            "com.google.android.material.bottomnavigation.BottomNavigationItemView",
            "com.google.android.material.navigationrail.NavigationRailItemView")
        private val nativeRows = setOf("android.view.View","android.widget.TextView","android.widget.LinearLayout",
            "android.widget.FrameLayout","android.widget.RelativeLayout")
        private val lists = setOf("androidx.recyclerview.widget.RecyclerView","android.widget.ListView")
        private val triggers = setOf("android.widget.ImageButton","android.widget.Button",
            "androidx.appcompat.widget.AppCompatImageButton")

        // The entire visible run must refer to one ordered, flat collection.
        // Never silently fall back to unindexed rows on partial metadata.
        fun indexedRun(cells:List<BrowseNode106>, count:Int):Boolean {
            val first = cells.firstOrNull() ?: return false
            return cells.size==count && first.group>0 && first.index>=0 && first.size>=count &&
                first.index<=first.size-count && cells.withIndex().all { (i,cell) ->
                    cell.kind==Kind.CELL && cell.group==first.group && cell.size==first.size &&
                        cell.index==first.index+i
                }
        }

        // A public row can expose the same caption again as a passive child.
        // Require an explicit parent link and an otherwise empty leaf. A label
        // never supplies a missing role, title or action for the parent.
        fun repeatsCaption(owner:Item60, child:Item60):Boolean {
            if (owner.browse106?.kind !in setOf(Kind.NAVIGATION, Kind.ROW, Kind.CELL) ||
                owner.ops != listOf("click") || owner.text.isBlank() ||
                child.role !in setOf("TextView","ImageView")) return false
            return child == Item60(child.id,owner.text,child.role,"parent="+owner.id,child.box,emptyList()) &&
                HandsPolicy60.clear(child.box,owner.box,emptyList())
        }

        // Never infer a role from a caption, a resource id, screen coordinates or a class suffix.
        fun identify(name:String,parent:Int?,popup:Boolean,group:Group?,cell:Cell?):BrowseNode106? {
            if (parent==null || parent<=0) return null
            if (popup) return if (name in triggers && group==null && cell==null)
                BrowseNode106(Kind.POPUP,parent) else null
            if (name in menu) return BrowseNode106(Kind.NAVIGATION,parent)
            if (name !in nativeRows) return null
            if (group==null && cell==null) return BrowseNode106(Kind.ROW,parent)
            if (cell==null || group==null || group.name !in lists || group.hierarchical ||
                cell.height!=1 || cell.width!=1 || cell.row !in 0 until group.rows ||
                cell.column !in 0 until group.columns) return null
            return when {
                group.selection==0 && group.columns==1 && group.rows>1 ->
                    BrowseNode106(Kind.CELL,parent,cell.row,group.rows)
                group.selection==1 && group.rows==1 && group.columns in 2..16 ->
                    BrowseNode106(Kind.CHOICE,parent,cell.column,group.columns)
                else -> null
            }
        }
    }
}
