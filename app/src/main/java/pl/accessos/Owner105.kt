package pl.accessos

/** Local ceiling. A durable pairing is never a grant to an installed application. */
internal object Owner105 {
    const val VERSION = "105"
    fun exchange(asked:Boolean,identity:Boolean,role:String?,header:String?):Boolean =
        if (asked) identity && role==Access96.OWNER.wire && header==VERSION
        else role!=Access96.OWNER.wire && header==null

    fun frame(f:MilaFrame):Boolean=when(f.type) {
        "navigate" -> '|' !in f.value
        "plan" -> MilaMemory.valid(f.value) && f.value.split(',').all { it.startsWith("now.") }
        "say","done","refuse","end" -> true
        else -> false
    }

    fun complete(offered:List<String>,captured:Set<String>) =
        offered.size==captured.size && offered.toSet()==captured.map { "app_"+it }.toSet()

    fun current(c:android.content.Context, profile:MilaProfile, task:Task50):Boolean {
        if(profile.owner106 || profile.access96!=Access96.OWNER || !profile.identity90.current || Handoff91.blocked ||
            !c.dailyUnlocked() || !complete(task.offered,task.applications95.keys))return false
        if(task.offered.isEmpty())return true
        if(!Apps60.consented(c) || NavService.current==null)return false
        val current=Registry61.grants(c)
        return task.applications95.all { (alias,offer) ->
            val g=current[alias]
            g!=null && eligible(g) && Registry61.record106(c,g)==null && offer.matches(g,Registry61.namespace82(c,g))
        } && profile.identity90.current && !Handoff91.blocked && c.dailyUnlocked()
    }

    fun eligible(g:Grant61):Boolean = !g.network && !g.assisted95 && g.signer.isNotBlank() && g.version>=0 &&
        g.mode in setOf(Access61.READ,Access61.NAV) && g.pkg !in Apps60.packages.values &&
        Grant61.eligible(g.pkg,g.label,emptySet()) && g.allows("done")

    fun permits(g:Grant61,v:View60,m:Move60):Boolean {
        if (!eligible(g) || v.pkg!=g.pkg || v.dialog || !Guard60.safe(v) || !g.allows(m.op)) return false
        if(m.op=="wait" || m.op=="abort")return m==Move60(m.op)
        val node=v.items.singleOrNull { it.id==m.id } ?:return false
        if (m!=Move60(m.op,node.id) || node.editable || node !in Disclosure62.exposed(v)) return false
        return when(m.op) {
            "done" -> ScreenReading60.capture(v,node.id)!=null
            "click" -> g.autoTabs && node.role=="Tab" && (node.verifiedTab || node.externalTab) &&
                Guard60.distinct(v,node) && Guard60.classify(node,"click",g,v)==Decision60.AUTO
            "up","down" -> node.slider==null && !node.pager105 &&
                node.role in setOf("ListView","RecyclerView","GridView","ScrollView") &&
                Guard60.classify(node,m.op,g,v)==Decision60.AUTO
            else -> false
        }
    }

    /** Local progress signal, never proof of a result. Only the previous public
     * container's captions survive in this task, never sent or persisted. */
    class Scroll {
        private var previous: Move60?=null
        private var window=-1
        private var role=""
        private var captions=emptySet<String>()

        private fun labels(v: View60, list: Item60):Set<String> {
            val area=list.box
            return Disclosure62.exposed(v).asSequence().filter {
                it!=list && !it.editable && it.role !in setOf("TextClock","Chronometer","Tab") &&
                    it.text.isNotBlank() && (it.box.left+it.box.right)/2 in area.left until area.right &&
                    (it.box.top+it.box.bottom)/2 in area.top until area.bottom
            }.map { it.text.trim() }.toSet()
        }

        fun accepted(v:View60,m:Move60) {
            if(m.op=="wait")return
            previous=m.takeIf { it.op in setOf("down","up") }
            val item=previous?.let { step -> v.items.singleOrNull { it.id==step.id } }
            captions=item?.let { labels(v,it) }.orEmpty()
            window=v.window
            role=item?.role.orEmpty()
        }

        fun allows(v:View60,m:Move60):Boolean {
            if(previous?.op!=m.op)return true
            val list=v.items.singleOrNull { it.id==m.id } ?:return false
            return v.window==window && list.role==role && captions.isNotEmpty() &&
                labels(v,list).any { it !in captions }
        }

        fun history(v:View60,available:View60,history:List<String>):List<String> {
            val op=previous?.op ?:return history
            if(available.items.none { op in it.ops && allows(v,Move60(op,it.id)) })return history
            return (history+"Nowe etykiety po przewinięciu ($op). Sprawdź bieżący widok.").takeLast(8)
        }
    }

    fun offer(g:Grant61,v:View60,available:View60,scroll:Scroll):View60 {
        require(eligible(g) && g.pkg==v.pkg && !v.dialog && Guard60.safe(v))
        return available.copy(items=available.items.filter { !it.editable && "masked" !in it.state.split(' ') }.map { item ->
            item.copy(ops=item.ops.filter { op -> permits(g,v,Move60(op,item.id)) && scroll.allows(v,Move60(op,item.id)) })
        })
    }
}
