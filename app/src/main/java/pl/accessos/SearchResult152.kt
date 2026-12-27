package pl.accessos

import java.text.Normalizer

/** A single local receipt for an already dispatched SearchView write. The
 * controller owns the live permission, original goal and STOP checks. Never
 * pass this object or either full observation to the operator. */
internal class SearchResult152 private constructor(before:View60,private val move:Move60,
    private val network176:Boolean,private val replacing:Grant61?) {
    constructor(before:View60,move:Move60,network176:Boolean=false):this(before,move,network176,null)
    private val source=snapshot(before)
    private class Receipt(val grant:Grant61,val view:View60,val rows:List<Item60>)
    private var receipt:Receipt?=null
    // A row hidden by disclosure or duplicate suppression is not an empty
    // result. Retain only this veto through transient filtering and no text.
    private var sawRows176=false
    private var offered=false
    private var retired=false
    private var started=replacing==null

    private fun snapshot(v:View60)=v.copy(items=v.items.map { it.copy(ops=it.ops.toList()) })

    @Synchronized fun matches176(v:View60,m:Move60)= !retired && source==v && move==m

    // The correction ticket exists only after the previous observation has
    // been consumed. Hands60 spends it immediately before ACTION_SET_TEXT.
    @Synchronized fun dispatch176(g:Grant61,v:View60,m:Move60):Boolean {
        if(started || retired)return false
        if(replacing!=g || !matches176(v,m)) {
            retired=true
            return false
        }
        started=true
        return true
    }

    @Synchronized fun applied176(g:Grant61,before:View60,fresh:View60,m:Move60):Boolean {
        if(!started || !matches176(before,m) || m!=Move60("set_text",m.id,m.value) ||
            !Search152.eligible176(g,source,network176) || fresh.revision<=source.revision ||
            !Guard60.sameObservationWindow(source,fresh))return false
        val old=source.items.singleOrNull { it.id==m.id } ?:return false
        val now=fresh.items.singleOrNull { it.id==m.id } ?:return false
        if((old.box!=now.box && (replacing!=null || !HandsSearch176.afterEntry(old.box,now.box))) || old.role!=now.role || old.editorHint!=now.editorHint ||
            old.state.removeSuffix(" focused")!=now.state.removeSuffix(" focused") ||
            !Search152.written176(fresh,now,m.value))return false
        if(replacing==null) {
            if(!Search152.offer(g,source,old,network176) || !Guard60.applied(source,fresh,m))return false
        } else {
            val prior=old.editorText ?:return false
            if(g!=replacing || key(prior)==key(m.value) || !Search152.written176(source,old,prior))return false
        }
        fun parents(v:View60,i:Item60)=Fields63.searchParents176(v,i)?.map { it.copy(ops=emptyList()) }
        return parents(source,old)==parents(fresh,now)
    }

    @Synchronized fun current(g:Grant61,fresh:View60):Boolean {
        if(retired || !started)return false
        val sent=receipt
        if(sent==null) {
            if(!applied176(g,source,fresh,move))return false
            val rows=results(fresh)
            if(rows.isEmpty())return false
            receipt=Receipt(g,snapshot(fresh),rows.map { it.copy(ops=emptyList()) })
            return true
        }
        if(g!=sent.grant || fresh!=sent.view) {
            receipt=null
            retired=true
            return false
        }
        return true
    }

    // An observed write without a new row may establish a correction, never
    // an answer. Pin the same single observation used for any result rows.
    @Synchronized fun canCorrect176(g:Grant61,v:View60,goal:String,network176:Boolean=false):Boolean {
        if(retired || replacing!=null || network176!=this.network176 || !Search152.goal176(goal))return false
        if(receipt==null) {
            if(!applied176(g,source,v,move))return false
            val rows=results(v)
            if(sawRows176 && rows.isEmpty())return false
            receipt=Receipt(g,snapshot(v),rows.map { it.copy(ops=emptyList()) })
        }
        return current(g,v) && !sawRows176 && receipt?.rows?.isEmpty()==true
    }

    @Synchronized internal fun replaces176(g:Grant61,v:View60,i:Item60,network176:Boolean,
                                           value:String?=null):Boolean =
        replacing==null && this.network176==network176 && !sawRows176 &&
            receipt?.rows?.isEmpty()==true && current(g,v) &&
            i.id==move.id && v.items.singleOrNull { it.id==i.id }==i && i.editorText==move.value &&
            (value==null || key(move.value)!=key(value))

    @Synchronized fun correct176(g:Grant61,v:View60,m:Move60,goal:String,
                                 network176:Boolean=false):SearchResult152? {
        if(!canCorrect176(g,v,goal,network176) || !Search152.permits(g,v,m,goal,network176,this))return null
        retired=true
        receipt=null
        return SearchResult152(v,m,network176,g)
    }

    @Synchronized fun offer(g:Grant61,fresh:View60,available:View60):View60? {
        if(retired || offered || available.copy(items=fresh.items)!=fresh ||
            available.items.size!=fresh.items.size || available.items.indices.any { n ->
                val item=available.items[n]
                val original=fresh.items[n]
                item.copy(ops=original.ops)!=original || original.ops.filter { it in item.ops }!=item.ops
            })return null
        if(!current(g,fresh))return null
        val sent=receipt ?:return null
        if(sent.rows.isEmpty())return null
        offered=true
        return fresh.copy(items=sent.rows.toList())
    }

    @Synchronized fun citable(g:Grant61,fresh:View60,id:String):Boolean {
        val sent=receipt ?: return false
        return offered && current(g,fresh) && sent.rows.any { it.id==id } && ScreenReading60.capture(fresh,id)!=null
    }

    private fun results(fresh:View60):List<Item60> {
        val old=source.items.single { it.id==move.id }
        val query=key(move.value)
        val hint=key(old.editorHint.orEmpty())
        val prior=key(old.editorText.orEmpty())
        val previous=source.items.map { key(it.text) }
        val occurrences=fresh.items.groupingBy { key(it.text) }.eachCount()
        val mask=Mask62.plan(fresh) ?:run { sawRows176=true; return emptyList() }
        val items=fresh.items.associateBy { it.id }
        if(!sawRows176 && replacing==null) {
            val field=items.getValue(move.id)
            val parents=Fields63.searchParents176(fresh,field)
            sawRows176=parents==null || fresh.items.any { row ->
                row!=field && row !in parents && row.text.isNotBlank() && possibleRow176(row,items)
            }
        }
        return Disclosure62.exposed(fresh).filter { row ->
            val label=key(row.text)
            label.isNotEmpty() && occurrences[label]==1 && query !in label && label !in query &&
                (hint.isEmpty() || hint !in label) && (prior.isEmpty() || prior !in label) &&
                previous.none { label in it } &&
                row.text.length<=300 && Ground60.safeLabel(row.text) && !Explore83.riskyTitle(row.text) &&
                mask.clear(row.box) && resultRow(fresh,row,items)
        }
    }

    // Buttons, focused rows and restricted labels can veto another write
    // without qualifying as readable. This predicate grants no capability.
    private fun possibleRow176(row:Item60,items:Map<String,Item60>):Boolean {
        var node=row
        repeat(items.size) {
            if(node.browse106?.kind in rowKinds)return true
            val relation=node.state.substringBefore(' ')
            if(!parent.matches(relation))return false
            node=items[relation.removePrefix("parent=")] ?: return true
            if(node.role in lists)return true
        }
        return true // malformed cycle
    }

    @Synchronized fun ambiguousRows176():Boolean = !retired && sawRows176 && receipt==null

    // IDs and screen positions alone do not identify results. Require an
    // Android collection item or a chain to a visible native list. An app
    // title, progress message or a changing toolbar cannot prove a match.
    private fun resultRow(view:View60,row:Item60,items:Map<String,Item60>):Boolean {
        var item=row
        val seen=mutableSetOf<String>()
        while(seen.add(item.id)) {
            if(item.role !in rowRoles || item.ops.any { it!="click" } || item.display104!=null ||
                item.verifiedTab || item.externalTab || item.state.isNotEmpty() && !parent.matches(item.state))
                return false
            val facts=item.browse106
            if(facts!=null && facts.kind !in rowKinds)return false
            if(item.state.isEmpty())return facts!=null && facts.kind==BrowseNode106.Kind.CELL &&
                facts.group>0 && facts.size>1 && facts.index in 0 until facts.size
            val root=items[item.state.removePrefix("parent=")] ?:return false
            if(view.items.indexOf(root)>=view.items.indexOf(item) ||
                !HandsPolicy60.clear(item.box,root.box,emptyList()))return false
            if(root.role in lists)return root.ops.all { it=="up" || it=="down" } &&
                root.text.isBlank() && (root.state.isEmpty() || parent.matches(root.state) &&
                    Fields63.searchParents176(view,root)!=null)
            item=root
        }
        return false
    }

    companion object {
        private val parent=Regex("parent=n[0-9]{2,3}")
        private val lists=setOf("ListView","RecyclerView","GridView","ScrollView")
        private val rowRoles=setOf("TextView","View","LinearLayout","FrameLayout","RelativeLayout")
        private val rowKinds=setOf(BrowseNode106.Kind.ROW,BrowseNode106.Kind.CELL)
        // Equality under normalization is a veto only. Never speak a
        // transformed label or promote it to a new result.
        private fun key(text:String)=Normalizer.normalize(ScreenIndex105.labelKey(text),Normalizer.Form.NFKD)
            .replace('ł','l').filter { it.isLetterOrDigit() }
    }
}
