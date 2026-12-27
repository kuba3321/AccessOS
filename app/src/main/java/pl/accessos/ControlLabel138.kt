package pl.accessos

/** Local evidence. A label must be in the same complete observation as its control.
 * Never infer the relationship from distances, ids supplied by a model, or OCR. */
internal object ControlLabel138 {
    private val nativeId = Regex("n[0-9]{2,3}")

    fun project(view: View60, links: Map<String,String>): View60 {
        if (links.isEmpty() || links.values.toSet().size != links.size ||
            view.items.any { it.linkedLabel138 != null }) return view
        val nodes = view.items.associateBy { it.id }
        if (nodes.size != view.items.size || links.keys.any { it !in nodes }) return view
        val named = view.items.map { item ->
            val id = links[item.id] ?: return@map item
            val caption = nodes[id] ?: return view
            if (item.text.isNotEmpty()) return view
            item.copy(text = caption.text, linkedLabel138 = caption.box)
        }
        val fresh = view.copy(items = named)
        return if (named.all { it.linkedLabel138 == null || valid(fresh,it) }) fresh else view
    }

    fun valid(view: View60, item: Item60): Boolean {
        val box = item.linkedLabel138 ?: return false
        if (view.dialog || view.revision < 0 || !Guard60.safe(view) || !Mask62.allowed(view) ||
            view.items.distinctBy { it.id }.size != view.items.size || item !in view.items ||
            !nativeId.matches(item.id) || item.text.length !in 1..64 || item.text != item.text.trim() ||
            !Ground60.safeLabel(item.text) || !LocalFrame106.publicText(item.text) ||
            Visual61.risky(item.text) || Explore83.riskyTitle(item.text)) return false
        val op = item.ops.singleOrNull() ?: return false
        if (op !in setOf("progress","toggle") || !Controller106.state(item,op) ||
            item != Item60(item.id,item.text,item.role,item.state,item.box,item.ops,
                slider=item.slider,linkedLabel138=box)) return false
        val caption = view.items.singleOrNull { it.box == box } ?: return false
        val container = item.state.substringBefore(' ').takeIf { it.startsWith("parent=") }.orEmpty()
        if (!nativeId.matches(caption.id) || caption != Item60(caption.id,item.text,"TextView",container,box,emptyList()))
            return false
        val parent = if (container.isEmpty()) null else {
            val id = container.removePrefix("parent=")
            view.items.takeWhile { it != item && it != caption }.singleOrNull {
                it.id == id && nativeId.matches(id) && it.role in setOf("LinearLayout","FrameLayout","RelativeLayout") &&
                    it == Item60(id,"",it.role,"",it.box,emptyList())
            } ?: return false
        }
        val key = ScreenIndex105.labelKey(item.text)
        if (key.isBlank() || view.items.count { ScreenIndex105.labelKey(it.text) == key } != 2) return false
        val area = Box60(0,0,view.width,view.height)
        return listOf(item,caption).all { node ->
            HandsPolicy60.clear(node.box,area,view.items.filter { it != parent && it != node }.map { it.box },
                parent?.box ?: area) && Mask62.clear(view,node.box)
        }
    }
}
