package pl.accessos

/** Legacy system tab strips sometimes expose only a horizontal collection of
 * labelled layouts. A resource name or a model's description alone never authorizes a tap. */
internal object Navigation61 {
    fun selected(view:View60)=Disclosure62.exposed(view).singleOrNull { (it.verifiedTab || it.externalTab) && it.role=="Tab" && it.ops.isEmpty() &&
        "selected" in it.state.split(' ') && it.text.isNotBlank() }
    // Read the active page only. Bound the titles and remove captions of sibling tabs.
    fun describe(view:View60):String{
        val selected=selected(view)?:return ""
        val tabs=view.items.filter{it.role=="Tab"}
        val labels=tabs.map{it.text.lowercase()}.toSet()
        val visible=Disclosure62.exposed(view).filter { item ->
            item.role!="Tab" && item.text.isNotBlank() && item.text.lowercase() !in labels &&
                tabs.none{item.state.startsWith("parent="+it.id+" " )||item.state=="parent="+it.id} &&
                !Guard60.privateText(item.text)&&!Guard60.blockedLabel(item.text)
        }
        val digits=visible.filter{it.ops==listOf("click") && it.text.length==1 && it.text[0] in '0'..'9'}
        val fullSet=digits.size==10 && digits.map{it.text}.toSet().size==10
        val contents=visible.sortedWith(compareBy<Item60>({it.ops.isNotEmpty()},{it.box.top}))
            .map{if(fullSet && it in digits && Guard60.spoken(it)==it.text)"przyciski od 0 do 9" else Guard60.spoken(it)}
            .distinct().take(7)
        val suffix=if(contents.isEmpty())"" else ". Widzę "+contents.joinToString(", ")
        return ("Aktywna zakładka "+selected.text+suffix).take(240).dropLastWhile{it.isHighSurrogate()}
    }
    fun semanticTabs(group:List<Item60>,system:Boolean,resource:String):Set<String>{
        if(!system||resource !in setOf("tabs","tab_layout","tab_strip","tab_bar") ||
            group.size !in 4..20 || group.size%2!=0)return emptySet()
        val tabs=group.chunked(2)
        var selected=0
        var last=-1
        val row=tabs.first()[0].box
        val names=mutableSetOf<String>()
        val allowed=mutableSetOf<String>()
        for((cell,title) in tabs){
            val name=cell.text.trim().lowercase()
            val b=cell.box
            if(cell.role!="LinearLayout"||title.role!="TextView"||name.length !in 1..48 ||
                title.text.trim().lowercase()!=name||title.ops.isNotEmpty()||!names.add(name)||
                Guard60.privateText(name)||Guard60.blockedLabel(name)||b.left<last||b.left>=b.right||
                b.top!=row.top||b.bottom!=row.bottom||title.box.left<b.left||title.box.right>b.right||
                title.box.top<b.top||title.box.bottom>b.bottom)return emptySet()
            val flags=cell.state.split(' ').filter{it.isNotBlank()&&!it.startsWith("parent=")}
            if(flags==listOf("selected") && cell.ops.isEmpty())selected++
            else if(flags.isEmpty()&&cell.ops==listOf("click"))allowed+=cell.id
            else return emptySet()
            last=b.right
        }
        return if(selected==1)allowed else emptySet()
    }
}