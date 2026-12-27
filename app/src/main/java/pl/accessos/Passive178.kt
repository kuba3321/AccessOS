package pl.accessos

/** Hands60 supplies the full offline OWNER traversal after its privacy checks.
 * The marker preserves the obstacle locally. It grants no action or OCR right.
 * Full-window pixel inspection and live consent remain mandatory. */
internal object Passive178 {
    private val nativeId = Regex("n(?:0[1-9]|[1-9][0-9]|1[0-5][0-9]|160)")
    private val editorOps = setOf("click","long","set_text")

    fun observe(view:View60, refused:(String)->Unit={}):View60 {
        fun deny(check:String):View60 { refused(check); return view }
        val field=view.items.singleOrNull { it.vacant166 } ?: return deny("count")
        if (view.dialog || view.revision<0 || view.omitted161.isNotEmpty() || view.proof173!=null ||
            !Window162.valid(view) || !Mask62.allowed(view) ||
            view.items.distinctBy { it.id }.size!=view.items.size ||
            field.ops.distinct().size!=field.ops.size || !editorOps.containsAll(field.ops)) return deny("shape")

        // vacant166 is assigned only after checking the actual Android value,
        // focus, input type and every other editor, including hidden siblings.
        // TYPE_NULL keeps a verified hint in text alone. No null inference.
        val bare=Item60(field.id,field.text,"EditText","editable",field.box,field.ops,
            editable=true,vacant166=true)
        if (field!=bare && (field.text.isEmpty() ||
                field!=bare.copy(emptyEditor=true,editorHint=field.text))) return deny("metadata")
        val hint=field.text
        if (hint.isNotEmpty() && (hint.length>64 || !Ground60.safeLabel(hint) ||
                !Guard71.safe(hint,answer=true) || HandsPolicy60.authorization171(hint,editable=true) ||
                PublicNumbers149.sensitiveContext(field) || Visual61.risky(hint) ||
                Visual61.restrictedCaption(hint))) return deny("hint")

        // A projection must not disclose a mirror, an overlapping target or a
        // second field that was restricted in the original observation.
        if (Disclosure62.restricted(view)!=listOf(field) || view.items.any { item ->
                !nativeId.matches(item.id) || item.pager105 || item.role=="ViewPager" ||
                    item.role.endsWith("WebView",true) || item.webTab165!=null ||
                    Controller106.visualControl149(item) || item.state.substringBefore(' ')=="parent="+field.id ||
                    item!=field && !HandsPolicy60.clear(field.box,field.box,listOf(item.box))
            }) return deny("other")

        // Keep the complete hint through the public form and content checks.
        // Only then remove the native type, actions and label together.
        if (!PrivacyText157.safe(view.items.joinToString("\n") { it.text })) return deny("content")
        val region=Item60(field.id,hint,"FrameLayout","",field.box,emptyList())
        val checked=view.copy(localOcrVeto=true,items=view.items.map { if(it==field) region else it })
        if (!ImageGate104.public149(checked,hybrid149=true) || !Mask62.whole171(checked)) return deny("frame")
        return checked.copy(items=checked.items.map { if(it==region) region.copy(text="") else it })
    }
}
