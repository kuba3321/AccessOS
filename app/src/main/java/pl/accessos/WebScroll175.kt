package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo as Node

/** Vertical Android actions on a single public document. No DOM node,
 * coordinate or web caption can identify the actuator. */
internal object WebScroll175 {
    private val id=Regex("n[0-9]{2,3}")
    private val passive=setOf("View","TextView","ImageView","FrameLayout","RelativeLayout","LinearLayout","GridView")

    // Structural ceiling only. Keep the original text and do not infer a grant.
    fun passiveDocument(view:View60):Boolean {
        if(!view.localOcrVeto || view.dialog || view.omitted161.isNotEmpty())return false
        val host=view.items.singleOrNull { it.role=="WebView" } ?:return false
        return vertical(host.ops) && view.items.all { i ->
            i==Item60(i.id,i.text,i.role,i.state,i.box,i.ops) &&
                (i===host || i.role in passive && i.ops.isEmpty() && PublicNumbers149.plainState(i.state))
        }
    }
    private val Item60.parent get()=state.substringBefore(' ').takeIf { it.startsWith("parent=") }?.removePrefix("parent=")
    private fun vertical(ops:List<String>)=ops==listOf("down") || ops==listOf("up") || ops==listOf("up","down")

    fun target(v:View60,i:Item60):Boolean {
        if(!v.localOcrVeto || v.dialog || v.omitted161.isNotEmpty() || v.proof173!=null ||
            i!=Item60(i.id,i.text,"WebView","",i.box,i.ops) || !vertical(i.ops) ||
            v.items.singleOrNull { it.role=="WebView" }!=i || !Mask62.whole171(v) ||
            !ImageGate104.public149(v,hybrid149=true))return false
        val seen=mutableMapOf<String,Item60>()
        val web=mutableSetOf(i.id)
        var content=false
        for(item in v.items) {
            if(!id.matches(item.id) || Mask62.privateContent175(item.text) || seen.put(item.id,item)!=null)return false
            if(item==i)continue
            if(item.role !in passive || !PublicNumbers149.plainState(item.state) ||
                item!=Item60(item.id,item.text,item.role,item.state,item.box,emptyList()))return false
            item.parent?.let { parent ->
                val ancestor=seen[parent] ?: return false
                if(parent==item.id || !HandsPolicy60.clear(item.box,ancestor.box,emptyList()))return false
                if(parent in web)web.add(item.id)
            }
            if(item.id in web) {
                if(item.role in setOf("View","TextView") && item.text.any(Char::isLetter))content=true
            } else if(!HandsPolicy60.clear(item.box,item.box,listOf(i.box)))return false
        }
        return content
    }

    fun permits(v:View60,m:Move60):Boolean {
        if(m!=Move60(m.op,m.id) || m.op !in setOf("up","down"))return false
        val host=v.items.singleOrNull { it.id==m.id } ?: return false
        return m.op in host.ops && target(v,host) && Guard60.classify(host,m.op,view=v)!=Decision60.DENY
    }

    @Suppress("DEPRECATION")
    fun action(before:View60,fresh:View60,move:Move60,actual:List<String>):Int? {
        if(before!=fresh || !permits(fresh,move) || !HandsPolicy60.permits(before,fresh,move) ||
            fresh.items.singleOrNull { it.id==move.id }?.ops!=actual)return null
        return if(move.op=="down")Node.ACTION_SCROLL_FORWARD else Node.ACTION_SCROLL_BACKWARD
    }

    // The original traversal supplies both IDs. Only WebRow165.document may
    // establish the direct native shell / Chromium root relationship.
    fun project(v:View60,hostId:String?,ops:List<String>,documentId:String?,dpi:Int,
                links:Set<String> = emptySet()):View60 {
        fun closed()=v.copy(items=v.items.map {
            if(it.role!="WebView" && it.id !in links || it.ops.isEmpty())it else it.copy(ops=emptyList(),
                state=if(it.ops.all { op -> op=="up" || op=="down" })it.state else (it.state+" interactive").trim())
        })
        if(hostId==null || !vertical(ops))return closed()
        val hosts=v.items.filter { it.role=="WebView" }
        val host=hosts.singleOrNull { it.id==hostId } ?: return closed()
        if(host.ops.any { it!="up" && it!="down" } || !host.ops.containsAll(ops))return closed()
        val box=when(hosts.size) {
            1 -> {
                if(documentId!=null || host.state !in setOf("","focused"))return closed()
                host.box
            }
            2 -> {
                val shell=hosts.first()
                val parent="parent="+shell.id
                if(hosts.last()!=host || host.id!=documentId || host.state !in setOf(parent,"$parent focused") ||
                    shell.state !in setOf("","focused") ||
                    shell!=Item60(shell.id,"","WebView",shell.state,shell.box,emptyList()) ||
                    v.items.singleOrNull { it.parent==shell.id }!=host ||
                    v.items.indexOf(host)!=v.items.indexOf(shell)+1)return closed()
                val visible=WebNav165.documentBounds(shell.box,host.box,dpi) ?: return closed()
                visible
            }
            else -> return closed()
        }
        val normalized=host.copy(state="",box=box,ops=ops)
        val branch=mutableSetOf(host.id)
        val remaining=links.toMutableSet()
        val result=v.copy(items=v.items.mapNotNull {
            if(it.parent in branch)branch.add(it.id)
            // Only passive text descendants can share the verified rounding
            // overhang of the Chromium root. Never adjust a target or sibling.
            val shell=hosts.first()
            when {
                it==host -> normalized
                it==shell -> null
                it.id !in branch && !HandsPolicy60.clear(it.box,it.box,listOf(shell.box)) -> return closed()
                it.id in branch && !HandsPolicy60.clear(it.box,box,emptyList()) -> {
                    if(it.role !in setOf("TextView","View") || it.ops.isNotEmpty() || it.id in links ||
                        !HandsPolicy60.clear(it.box,host.box,emptyList()))return closed()
                    val clipped=it.box.copy(right=minOf(it.box.right,box.right),bottom=minOf(it.box.bottom,box.bottom))
                    if(!HandsPolicy60.clear(clipped,box,emptyList()))return closed()
                    it.copy(box=clipped)
                }
                it.role=="WebView" -> null
                remaining.remove(it.id) -> {
                    if(it.id !in branch || Visual61.risky(it.text) || it.role !in setOf("TextView","ImageView","View") ||
                        it.ops!=listOf("click") && it.ops!=listOf("click","long"))return closed()
                    it.copy(ops=emptyList())
                }
                else -> it
            }
        })
        return if(remaining.isEmpty() && target(result,normalized))result else closed()
    }
}
