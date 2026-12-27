package pl.accessos

/** Writes only to unambiguous empty fields. Search152 owns its separate scope.
 * The label is metadata, not the contents of the editor. No IME submission. */
internal object Fields63 {
    const val LEGACY_LIMIT=100
    const val LONG_LIMIT=2000
    const val WRITE_ONLY101="write_only_101"
    private val phrase=Regex("""[\p{L}\p{M}0-9 ,'-]{1,100}""")
    private val regularText=Regex("""[\p{L}\p{M}0-9 ,.'’„”"!?…:;()–—-]+""")
    private val quoted=Regex("""„([^„”]+)”|“([^“”]+)”|"([^"]+)"""")
    private val wordEnd=Regex("""[\p{L}\p{M}\p{N}]$""")
    private val wordStart=Regex("""^[\p{L}\p{M}\p{N}]""")
    private val numbers=Regex("""\d(?:[ ,'-]*\d){3}""")
    private val ordinaryNumbers=Regex("""\d(?:[ ,.\-]*\d){3}""")
    private val accountWords=Regex("""(?i)\b(?:kont(?:o|a|u|em|ach)|rachun(?:ek|ku|kiem|ki))\b""")
    fun safeValue(value:String, extended:Boolean=false)=value==value.trim() && "  " !in value &&
        (if(extended) value.length<=LONG_LIMIT && regularText.matches(value) && !ordinaryNumbers.containsMatchIn(value) &&
            !accountWords.containsMatchIn(value) else phrase.matches(value)) &&
        value.any{it.isLetter()} && !numbers.containsMatchIn(value) && !Mask62.forbidden(value,if(extended)LONG_LIMIT else 1024) &&
        !Mask62.risk(value) && !Visual61.risky(value)

    private fun whole(goal:String,start:Int,end:Int):Boolean {
        if(start<0 || end>goal.length || end<=start ||
            wordEnd.containsMatchIn(goal.substring(0,start)) || wordStart.containsMatchIn(goal.substring(end)))return false
        return quoted.findAll(goal).none { match ->
            val first=match.range.first+1
            val last=match.range.last
            start<last && end>first && (start!=first || end!=last)
        }
    }

    fun fragment101(goal:String,start:Int,end:Int):String? {
        if(Mask62.forbidden(goal,LONG_LIMIT) || !whole(goal,start,end))return null
        return goal.substring(start,end).takeIf{safeValue(it,true)}
    }

    fun fromGoal101(value:String,goal:String):Boolean {
        if(Mask62.forbidden(goal,LONG_LIMIT) || !safeValue(value,true))return false
        var start=goal.indexOf(value)
        while(start>=0){
            if(whole(goal,start,start+value.length))return true
            start=goal.indexOf(value,start+1)
        }
        return false
    }
    fun fromGoal(value:String,goal:String)=safeValue(value) && fromGoal101(value,goal)

    // Hands60 prefixes the native parent before the editor flags. Never
    // infer containment from geometry alone or a trailing state description.
    private val child = Regex("""parent=(n[0-9]{2,3}) editable(?: focused)?""")
    private fun scrollParent(view:View60,field:Item60,screen:Box60):Item60? {
        val id = child.matchEntire(field.state)?.groupValues?.get(1) ?: return null
        val parent = view.items.singleOrNull { it.id==id } ?: return null
        if (field.role !in setOf("EditText","View") || field.editorHint.isNullOrBlank() ||
            field.slider!=null || field.pager105 || field.ops.any { it !in setOf("set_text","click","long") } ||
            view.items.indexOf(parent) >= view.items.indexOf(field) ||
            parent.role !in setOf("ScrollView","ListView","RecyclerView") ||
            parent.ops.isEmpty() || parent.ops.any { it!="up" && it!="down" } ||
            parent!=Item60(id,"",parent.role,"",parent.box,parent.ops) ||
            !HandsPolicy60.clear(parent.box,screen,emptyList()) ||
            !HandsPolicy60.clear(field.box,parent.box,emptyList()) ||
            parent.box.bottom-parent.box.top <= field.box.bottom-field.box.top) return null
        return parent
    }

    // Only follow the native parent references from this traversal. A label
    // covering the field cannot substitute for a missing or active parent.
    internal fun searchParents176(v:View60,i:Item60):List<Item60>? {
        var child=i
        val chain=mutableListOf<Item60>()
        while(child.state.startsWith("parent=")) {
            val id=child.state.substringAfter('=').substringBefore(' ')
            val parent=v.items.takeWhile { it!=child }.singleOrNull { it.id==id } ?:return null
            if(chain.size>=32 || !HandsPolicy60.clear(child.box,parent.box,emptyList()) ||
                !PublicNumbers149.plainState(parent.state) || parent.verifiedTab || parent.externalTab ||
                parent.webTab165!=null || parent.browse106!=null || parent.display104!=null)return null
            when(parent.role) {
                "View","TextView","LinearLayout","RelativeLayout","FrameLayout" ->
                    if(parent.ops.isNotEmpty())return null
                "ScrollView","ListView","RecyclerView","GridView" ->
                    if(parent.text.isNotEmpty() || parent.ops.any { it!="up" && it!="down" })return null
                else -> return null
            }
            chain.add(parent)
            child=parent
        }
        return chain
    }

    fun offer(v:View60,i:Item60):Boolean {
        if(i.text.length !in 1..64 || v.dialog || v.items.singleOrNull{it.id==i.id}!=i || !i.editable ||
            !i.emptyEditor || i.verifiedWrite || !Guard60.distinct(v,i) || !Guard60.safe(v))return false
        if(i.nativeSearch152)return Search152.structure(v,i)
        val editors=v.items.filter{it.editable || "set_text" in it.ops || it.role.endsWith("EditText")}
        val restricted=Disclosure62.restricted(v).toSet()
        val obstacles=restricted+v.items.filter{it.ops.isNotEmpty()}
        val screen=Box60(0,0,v.width,v.height)
        return editors.size in 1..8 && editors.all { e ->
            val parent=scrollParent(v,e,screen)?.takeUnless { it in restricted }
            val empty=e.emptyEditor && !e.verifiedWrite && e.editorText==null &&
                (e.editorHint==null || e.editorHint==e.text)
            e.editable && (empty || !e.emptyEditor && e.verifiedWrite && !e.editorText.isNullOrEmpty()) &&
                "set_text" in e.ops && e.text.length in 1..170 &&
                Ground60.safeLabel(e.text) && !Mask62.risk(e.text+" "+e.state) && !Visual61.risky(e.text) &&
                "masked" !in e.state.split(' ') &&
                HandsPolicy60.clear(e.box,screen,obstacles.filter{it!=e && it!=parent}.map{it.box})
        }
    }

    fun editorLabel(text:String?,hint:String?,description:String?,showingHint:Boolean):String? {
        val label=hint?.trim()?.takeIf{it.isNotBlank()}?:description?.trim()?.takeIf{it.isNotBlank()}?:return null
        if(!text.isNullOrEmpty() && (!showingHint || label!=text.trim()))return null
        if(!description.isNullOrBlank() && description.trim()!=label)return null
        return label.takeIf{it.length<=64 && Ground60.safeLabel(it) && !Mask62.risk(it)}
    }
}

/** Every local clip must pass the actual playback callback before a confirmation is offered. */
internal fun playField101(parts:List<String>, voice:Voice, current:()->Boolean, done:(Boolean)->Unit) {
    fun play(index:Int) {
        if(!current())return
        if(index==parts.size)return done(parts.isNotEmpty())
        var heard=false
        var ended=false
        try {
            voice.say(parts[index],1f,{heard=true}) { ok->
                if(ended || !current())return@say
                ended=true
                if(ok && heard)play(index+1) else done(false)
            }
        } catch (_: RuntimeException) {
            if(!ended && current()){
                ended=true
                done(false)
            }
        }
    }
    play(0)
}

/** Only for the current form after Guard60.applied. A receipt can let a sibling
 * become eligible, never authorise modifying this field, reading or transmitting it. */
internal class Form63 {
    private data class Key(val id:String,val box:Box60,val hint:String?,val role:String,val search:Boolean)
    private data class Form(val pkg:String,val window:Int,val width:Int,val height:Int,val fields:List<Key>)
    private var form:Form?=null
    private val receipts=mutableMapOf<String,String>()
    private fun signature(v:View60)=Form(v.pkg,v.window,v.width,v.height,
        v.items.filter{it.editable}.map{Key(it.id,it.box,it.editorHint,it.role,it.searchField)})
    fun clear(){receipts.clear();form=null}
    fun accepted(before:View60,m:Move60){
        val target=before.items.singleOrNull{it.id==m.id}?:return clear()
        if(m.op!="set_text" || target.nativeSearch152 || !Fields63.offer(before,target) ||
            !Fields63.safeValue(m.value) || target.editorHint!=target.text)return clear()
        val key=signature(before)
        if(key!=form)clear()
        form=key
        receipts[m.id]=m.value
    }
    fun observe(v:View60):View60{
        if(form==null)return v
        if(v.dialog || form!=signature(v) || v.items.any{ i->
                i.editable && if(i.id in receipts)i.emptyEditor || receipts[i.id]!=i.editorText
                    else !i.emptyEditor || i.editorText!=null
            }){
            clear()
            return v
        }
        return v.copy(items=v.items.map{if(it.id in receipts)it.copy(verifiedWrite=true) else it})
    }
}
