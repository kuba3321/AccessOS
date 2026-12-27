package pl.accessos

/** Local ceiling. The owner controller still checks the separate, live
 * search scope and single-use action. No query or result is stored here. */
internal object Search152 {
    private val id = Regex("n[0-9]{2,3}")
    private val fieldState = Regex("""(?:parent=n[0-9]{2,3} )?editable(?: focused)?""")
    private val editorOps = setOf("click","long","set_text")
    private val identifier = Regex("""(?iu)\b(?:code|sms|nip|regon|iban|id|identyfikator|security|weryfikacja)\b""")

    // Shared by the offer and the final full traversal before ACTION_SET_TEXT.
    // Guard60.classify calls Fields63.offer, so do not call either from here.
    fun structure(v:View60,i:Item60):Boolean = layout(v,i,null)

    // Observation only. A matching string alone cannot authorize a replacement.
    internal fun written176(v:View60,i:Item60,expected:String):Boolean =
        query176(expected) && layout(v,i,expected)

    private fun layout(v:View60,i:Item60,expected:String?):Boolean {
        val hint=i.editorHint ?:return false
        if (v.dialog || v.revision<0 || v.window162!=null || v.omitted161.isNotEmpty() ||
            v.proof173!=null || !Mask62.allowed(v) ||
            v.items.distinctBy { it.id }.size!=v.items.size || v.items.singleOrNull { it.id==i.id }!=i ||
            i.role !in setOf("View","EditText") || !fieldState.matches(i.state) ||
            i.ops.distinct().size!=i.ops.size || "set_text" !in i.ops || !editorOps.containsAll(i.ops) ||
            hint.length !in 1..64 || !Ground60.safeLabel(hint) || !LocalFrame106.publicText(hint) ||
            HandsPolicy60.authorization171(hint,true) || Visual61.risky(hint) ||
            i!=Item60(i.id,i.text,i.role,i.state,i.box,i.ops,editable=true,emptyEditor=expected==null,
                searchField=true,editorText=expected,editorHint=hint,nativeSearch152=true)) return false
        if (expected==null && i.text!=hint ||
            expected!=null && i.text!=expected && i.text!=expected+" · "+hint) return false
        // The full observation remains masked, including copies of the hint
        // and query. Only verified ancestors can cover the field.
        if (!ImageGate104.public149(v.copy(items=v.items-i))) return false
        val masked=Disclosure62.restricted(v).toSet()
        val parents=Fields63.searchParents176(v,i) ?:return false
        if (!HandsPolicy60.clear(i.box,Box60(0,0,v.width,v.height),v.items.filter {
                it!=i && it !in parents && (it in masked || it.ops.isNotEmpty())
            }.map { it.box })) return false
        return v.items.all { node ->
            val label = node.role+" "+node.text+" "+node.state
            id.matches(node.id) && !node.pager105 && node.role!="ViewPager" &&
                !node.role.endsWith("WebView",true) && node.role!="ocr" &&
                LocalFrame106.publicText(label) && Guard71.safe(label) && !Visual61.risky(label) &&
                !PublicNumbers149.sensitiveContext(node) && !Controller106.visualControl149(node) &&
                (node==i || node !in masked || (node in parents || node.role in setOf("TextView","View")) &&
                    node.ops.isEmpty() && PublicNumbers149.plainState(node.state) &&
                    (node.text.contains(hint,ignoreCase=true) ||
                        expected!=null && node.text.contains(expected,ignoreCase=true)))
        }
    }

    internal fun eligible176(g:Grant61,v:View60,network176:Boolean):Boolean =
        g.network==network176 && !g.publicOnly157 && !g.assisted95 && !g.autoTabs && g.mode==Access61.NAV &&
            g.pkg==v.pkg && g.pkg !in Apps60.packages.values && Owner106.eligible(g)

    fun offer(g:Grant61,v:View60,i:Item60,network176:Boolean=false,prior:SearchResult152?=null):Boolean {
        if (!i.nativeSearch152 || !eligible176(g,v,network176)) return false
        if (prior!=null) return prior.replaces176(g,v,i,network176)
        return if (network176) Fields63.offer(v,i) else Guard60.classify(i,"set_text",g,v)==Decision60.ASK
    }

    internal fun goal176(goal:String):Boolean =
        goal.length in 1..500 && !identifier.containsMatchIn(goal) && !HandsPolicy60.authorization171(goal,true) &&
            Values96.safeGoal(goal.replace('„','"').replace('“','"').replace('”','"')) &&
            !PublicNumbers149.identifying157(goal) && LocalFrame106.publicText(goal)

    private fun query176(value:String):Boolean =
        Fields63.safeValue(value) && Values96.safeResult(value) && !HandsPolicy60.authorization171(value,true) &&
            !identifier.containsMatchIn(value) && !PublicNumbers149.identifying157(value) &&
            LocalFrame106.publicText(value)

    fun permits(g:Grant61,v:View60,m:Move60,goal:String,network176:Boolean=false,
                prior:SearchResult152?=null):Boolean {
        if (m!=Move60("set_text",m.id,m.value) || !goal176(goal) || !query176(m.value) ||
            !Fields63.fromGoal(m.value,goal)) return false
        val target = v.items.singleOrNull { it.id==m.id } ?: return false
        return offer(g,v,target,network176,prior) &&
            (prior==null || prior.replaces176(g,v,target,network176,m.value))
    }
}
