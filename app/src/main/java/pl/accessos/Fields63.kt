package pl.accessos

/** Writes only to unambiguous empty fields in the offline test scope.
 * The label is metadata, not the contents of the editor. No IME submission. */
internal object Fields63 {
    private val phrase=Regex("""[\p{L}\p{M}0-9 ,'-]{1,100}""")
    fun safeValue(value:String)=value==value.trim() && phrase.matches(value) && value.any{it.isLetter()} &&
        !Regex("""\d(?:[ ,'-]*\d){3}""").containsMatchIn(value) &&
        !Mask62.forbidden(value) && !Mask62.risk(value) && !Visual61.risky(value)
    fun fromGoal(value:String,goal:String)=safeValue(value) &&
        Regex("""(?<![\p{L}\p{M}\p{N}])"""+Regex.escape(value)+"""(?![\p{L}\p{M}\p{N}])""",RegexOption.IGNORE_CASE)
            .containsMatchIn(goal)
    fun offer(v:View60,i:Item60):Boolean {
        if(i.text.length !in 1..64 || v.dialog || v.items.singleOrNull{it.id==i.id}!=i || !i.editable || !i.emptyEditor || i.verifiedWrite || !Guard60.distinct(v,i))return false
        val editors=v.items.filter{it.editable || "set_text" in it.ops || it.role.endsWith("EditText")}
        val obstacles=Disclosure62.restricted(v).toSet()+v.items.filter{it.ops.isNotEmpty()}
        val screen=Box60(0,0,v.width,v.height)
        return editors.size in 1..8 && editors.all { e ->
            e.editable && (e.emptyEditor || e.verifiedWrite && !e.editorText.isNullOrEmpty()) &&
                "set_text" in e.ops && e.text.length in 1..170 &&
                Ground60.safeLabel(e.text) && !Mask62.risk(e.text+" "+e.state) && !Visual61.risky(e.text) &&
                "masked" !in e.state.split(' ') && HandsPolicy60.clear(e.box,screen,obstacles.filter{it!=e}.map{it.box})
        }
    }

    fun editorLabel(text:String?,hint:String?,description:String?,showingHint:Boolean):String? {
        val label=hint?.trim()?.takeIf{it.isNotBlank()}?:description?.trim()?.takeIf{it.isNotBlank()}?:return null
        if(!text.isNullOrEmpty() && (!showingHint || label!=text.trim()))return null
        if(!description.isNullOrBlank() && description.trim()!=label)return null
        return label.takeIf{it.length<=64 && Ground60.safeLabel(it) && !Mask62.risk(it)}
    }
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
        if(m.op!="set_text" || !Fields63.offer(before,target) ||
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
