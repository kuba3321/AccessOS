package pl.accessos

/** Legacy system tab strips sometimes expose only a horizontal collection of
 * labelled layouts. A resource name or a model's description alone never authorizes a tap. */
internal object Navigation61 {
    fun selected(view:View60)=Disclosure62.exposed(view).singleOrNull { (it.verifiedTab || it.externalTab) && it.role=="Tab" && it.ops.isEmpty() &&
        "selected" in it.state.split(' ') && it.text.isNotBlank() }
    // Read the active page only. Bound the titles and remove captions of sibling tabs.
    fun describe(view: View60): String = description(view)?.text.orEmpty()

    internal data class Description(val text: String, val cited: List<Item60>)

    // Accessibility frequently exposes a single quantity in two adjacent fields.
    // Cite every contributor and never infer global app state from a tab name.
    // A blank switch alone does not identify what it changes. Read only a unique
    // adjacent sibling on the same row. The switch is never activated here.
    private fun row104(visible:List<Item60>,target:Item60,tab:Item60):Description? {
        val group=target.parent104 ?: return null
        val siblings=visible.filter { it.parent104==group }
        fun aligned(left:Item60,right:Item60):Boolean {
            val a=left.box
            val b=right.box
            val overlap=minOf(a.bottom,b.bottom)-maxOf(a.top,b.top)
            return overlap>0 && overlap*2>=minOf(a.bottom-a.top,b.bottom-b.top) &&
                (a.right<=b.left || a.left>=b.right)
        }
        // Some list containers flatten several rows under a common accessibility parent.
        // Match in both directions. Never select one of several plausible labels or controls.
        val controls=siblings.filter{it.role in setOf("CheckBox","Switch","ToggleButton")}
        val state=if(target in controls)target else controls.singleOrNull{aligned(it,target)} ?: return null
        if(state.text.isNotBlank() || state.editable || state.state.split(' ').count{
            it=="checked=true" || it=="checked=false"}!=1)return null
        val label=siblings.singleOrNull { it.role=="TextView" && !it.editable && it.text.isNotBlank() &&
            aligned(it,state) } ?: return null
        if(controls.singleOrNull{aligned(it,label)}!=state)return null
        if (target!=label && target!=state || Guard60.blockedLabel(label.text) ||
            Guard60.privateText(label.text) || label.text.length>100) return null
        return Description(tab.text+". "+Guard60.spoken(label)+". "+Guard60.spoken(state),listOf(tab,label,state))
    }

    private fun anonymousSwitch104(item: Item60) =
        item.text.isBlank() && item.role in setOf("Switch","CheckBox","ToggleButton")

    fun display104(view: View60,target: Item60): Description? {
        if (view.dialog || target.display104==null && !target.verifiedTab && target.parent104==null) return null
        val tab=selected(view)?.takeIf{it.verifiedTab} ?: return null
        val visible=Disclosure62.exposed(view)
        if (target == tab) {
            // A tab title does not prove a switch state. Cite and recheck all visible
            // rows or refuse the aggregate, never silently omit an ambiguous row.
            val switches = visible.filter(::anonymousSwitch104)
            if (switches.isNotEmpty()) {
                if (switches.size > 4) return null
                val rows = switches.sortedBy { it.box.top }.map { row104(visible,it,tab) ?: return null }
                val cited = listOf(tab) + rows.flatMap { it.cited.drop(1) }
                if (cited.distinctBy { it.id }.size != cited.size ||
                    rows.distinctBy { it.cited[1].text.lowercase() }.size != rows.size) return null
                val prefix = tab.text + ". "
                val text = rows.joinToString(". ", prefix) { it.text.removePrefix(prefix).trimEnd('.') }
                return if (text.length <= 240) Description(text, cited) else null
            }
        }
        row104(visible,target,tab)?.let{return it}
        val readings=visible.filter { it.display104 != null && !it.editable && it.ops.isEmpty() &&
            !Guard60.blockedLabel(it.text) && !Guard60.privateText(it.text) }
        fun reading(part:Display104)=readings.singleOrNull { it.display104==part }
        val input=reading(Display104.DURATION_INPUT)
        if (input!=null && readings.size==1 && (target==input || target==tab) &&
            Guard60.explicitDuration104(input.text)) {
            val pad=visible.filter { !it.editable && it.ops==listOf("click") &&
                it.text.length==1 && it.text[0] in '0'..'9' && it.box.top>=input.box.bottom }
            if (pad.size==10 && pad.distinctBy{it.text}.size==10)
                return Description(tab.text+". Pole ustawiania czasu wskazuje "+Guard60.spoken(input)+
                    ". To wartość do ustawienia.",listOf(tab,input)+pad)
        }
        if(readings.size!=2)return null
        val whole=reading(Display104.TIME) ?: return null
        val fraction=reading(Display104.HUNDREDTHS) ?: return null
        if (whole.parent104==null || whole.parent104!=fraction.parent104 ||
            target !in listOf(tab,whole,fraction) ||
            !whole.text.matches(Regex("""(?:[0-9]{1,3}:){0,2}[0-9]{1,2}""")) ||
            !fraction.text.matches(Regex("[0-9]{2}"))) return null
        val a=whole.box
        val b=fraction.box
        if (b.left<a.right || b.left-a.right>(b.right-b.left)/4 || b.top>=a.bottom ||
            b.bottom<=a.top || b.bottom-b.top>a.bottom-a.top ||
            whole.state.substringBefore(" ").takeIf{it.startsWith("parent=")} !=
                fraction.state.substringBefore(" ").takeIf{it.startsWith("parent=")})return null
        val groups=whole.text.split(':')
        if (groups.last().toInt()>59 || groups.drop(1).any { it.length!=2 || it.toInt()>59 }) return null
        fun count(n:Int,single:String,few:String,many:String):String = "$n " + when {
            n==1 -> single
            n%10 in 2..4 && n%100 !in 12..14 -> few
            else -> many
        }
        val value = buildString {
            if(groups.size==3)append(count(groups.first().toInt(),"godzina","godziny","godzin")+", ")
            if(groups.size>=2)append(count(groups[groups.lastIndex-1].toInt(),"minuta","minuty","minut")+", ")
            append(count(groups.last().toInt(),"sekunda","sekundy","sekund"))
            append(" i "+count(fraction.text.toInt(),"setna","setne","setnych")+" sekundy")
        }
        return Description(tab.text+". Wskazanie "+value,
            listOf(tab,whole,fraction))
    }

    fun requiresGroup104(view:View60,target:Item60):Boolean {
        if (target.verifiedTab && selected(view)==target && Disclosure62.exposed(view).any(::anonymousSwitch104)) return true
        if(target.parent104!=null && anonymousSwitch104(target)) return true
        if(target.parent104!=null && display104(view,target)!=null)return true
        if(target.display104==null && selected(view)!=target)return false
        return view.items.any{it.display104==Display104.HUNDREDTHS || it.display104==Display104.DURATION_INPUT} || display104(view,target)!=null
    }

    fun description(view: View60): Description? {
        val selected = selected(view) ?: return null
        display104(view,selected)?.let{return it}
        if(requiresGroup104(view,selected))return null
        val tabs=view.items.filter{it.role=="Tab"}
        val labels=tabs.map{it.text.lowercase()}.toSet()
        val visible=Disclosure62.exposed(view).filter { item ->
            item.role!="Tab" && item.text.isNotBlank() && item.text.lowercase() !in labels &&
                tabs.none{item.state.startsWith("parent="+it.id+" " )||item.state=="parent="+it.id} &&
                !Guard60.privateText(item.text)&&!Guard60.blockedLabel(item.text)
        }
        val digits=visible.filter{it.ops==listOf("click") && it.text.length==1 && it.text[0] in '0'..'9'}
        val fullSet=digits.size==10 && digits.map{it.text}.toSet().size==10
        val digitGroup = "przyciski od 0 do 9"
        val phrases = visible.sortedWith(compareBy<Item60>({ it.ops.isNotEmpty() }, { it.box.top }))
            .groupBy { item ->
                val spoken = Guard60.spoken(item)
                if (fullSet && item in digits && spoken == item.text) digitGroup else spoken
            }.entries.take(7)
        val suffix = if (phrases.isEmpty()) "" else ". Widzę " + phrases.joinToString(", ") { it.key }
        val text = ("Aktywna zakładka " + selected.text + suffix).take(240).dropLastWhile { it.isHighSurrogate() }
        val cited = phrases.flatMap { it.value }.toSet() + if (phrases.any { it.key == digitGroup }) digits else emptyList()
        return Description(text, listOf(selected) + visible.filter { it in cited })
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