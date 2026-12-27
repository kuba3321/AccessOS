package pl.accessos

import org.json.JSONArray
import org.json.JSONObject
import pl.accessos.BrowseNode106.Kind

/** A visual selector can only narrow an existing native offer. The live
 * Browse106 decision (including ASK), grant and frame still bind dispatch. */
internal object HybridTarget151 {
    private val rows = setOf("TextView","View","LinearLayout","FrameLayout","RelativeLayout")
    private val lists = setOf("ListView","RecyclerView","ScrollView")
    private val nativeId = Regex("n[0-9]{2,3}")

    // Unlike a visual pointer, this can only request a native vertical action
    // on the exact public host that Android exposed. Check the original tree
    // even when a sibling was removed from the model's offer.
    fun webAction175(view:View60,item:Item60,op:String,grant:Grant61,live:(()->Boolean)?):Boolean {
        if(item.role!="WebView" || op !in item.ops || op!="up" && op!="down" ||
            grant.mode!=Access61.NAV || grant.pkg!=view.pkg || view.items.singleOrNull { it.id==item.id }!=item ||
            view.items.any { it.role=="Tab" || it.webTab165!=null } || !OwnerProtocol106.active(live))return false
        return ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true) &&
            Guard60.classify(item,op,grant,view)==Decision60.AUTO &&
            WebScroll175.permits(view,Move60(op,item.id))
    }

    fun supports(view:View60) = !view.localOcrVeto && ImageGate104.public149(view,hybrid149=true) &&
        !Guard60.pager106(view) && view.items.none {
            !nativeId.matches(it.id) || it.webTab165!=null || it.pager105 || it.role=="ViewPager" || it.role.endsWith("WebView",true) ||
                Controller106.visualControl149(it)
        }

    // The picture can help choose an ID. A web tab is never a tap candidate.
    // Keep the entire tab group and its ancestry together under the wire budget.
    fun webGroup165(view:View60):List<Item60> {
        val tabs=view.items.filter { it.webTab165!=null }
        val first=tabs.firstOrNull() ?: return emptyList()
        val parent=first.state.substringBefore(' ')
        if(tabs.size!=first.webTab165?.size || tabs.any { it.role!="Tab" || it.state.substringBefore(' ')!=parent })
            return emptyList()
        val group=tabs.toMutableList()
        var link=parent
        while(link.startsWith("parent=")) {
            val node=view.items.singleOrNull { it.id==link.removePrefix("parent=") } ?: return emptyList()
            if(node in group)return emptyList()
            group.add(node)
            if(node.role=="WebView")return if(node.state.isEmpty())group else emptyList()
            link=node.state.substringBefore(' ')
        }
        return emptyList()
    }

    fun completeWeb165(view:View60,group:List<Item60>,nodes:JSONArray):Boolean {
        if(group.isEmpty())return false
        val sent=(0 until nodes.length()).map(nodes::getJSONObject).associateBy { it.getString("id") }
        return group.all { i ->
            val n=sent[i.id] ?: return@all false
            val box=n.getJSONArray("box")
            val expected=Wire60.box(view,i.box)
            val ops=n.getJSONArray("ops")
            n.get("role")==i.role && n.get("text")==i.text && n.get("state")==i.state &&
                box.length()==4 && (0..3).all { box.get(it)==expected.get(it) } &&
                (ops.length()==0 || ops.length()==1 && ops.get(0)=="click" &&
                    i.webTab165!=null && WebNav165.target(view,i))
        }
    }

    fun candidate(view:View60,offered:Item60):Boolean {
        if (offered.webTab165!=null || offered.ops!=listOf("click")) return false
        val original=view.items.singleOrNull { it.id==offered.id } ?:return false
        return offered==original && navigation(view,original) && isolated(view,original)
    }

    fun resolve(view:View60, screen:JSONObject, move:Move60):Move60? {
        val box = move.box ?: return null
        if (move != Move60("tap",value=move.value,box=box) || move.value.length !in 1..96 ||
            !Ground60.safeLabel(move.value) || !LocalFrame106.publicText(move.value) ||
            Visual61.risky(move.value) || Visual61.restrictedCaption(move.value)) return null
        if (!supports(view)) return null

        // Ground60 checks Mask62 and collisions on the full observation,
        // including controls that the wire projection did not advertise.
        val item = Ground60.match(view,box) ?: return null
        if (!HandsPolicy60.clear(box,item.box,emptyList()) || !navigation(view,item) ||
            !isolated(view,item) || !offered(view,screen,item)) return null
        return Move60("click",item.id)
    }

    private fun navigation(view:View60, item:Item60):Boolean {
        val facts = item.browse106 ?: return false
        if (facts.group<=0 || item!=Item60(item.id,item.text,item.role,item.state,item.box,
                listOf("click"),browse106=facts) || !Guard60.distinct(view,item) ||
            Guard60.classify(item,"click",view=view)==Decision60.DENY ||
            !Ground60.safeLabel(item.text) || PublicLearning94.title106(item.text)!=item.text) return false
        return when (facts.kind) {
            Kind.CELL -> item.role in rows && facts.size>1 && facts.index in 0 until facts.size
            Kind.ROW,Kind.NAVIGATION -> item.role in rows && facts==BrowseNode106(facts.kind,facts.group)
            Kind.POPUP -> item.role in setOf("Button","ImageButton") && facts==BrowseNode106(Kind.POPUP,facts.group)
            else -> false
        }
    }

    private fun isolated(view:View60, item:Item60):Boolean {
        val container = if (item.state.isEmpty()) null else {
            view.items.singleOrNull {
                item.state=="parent="+it.id && it.role in lists && it.ops.all { op -> op=="up" || op=="down" } &&
                    it==Item60(it.id,"",it.role,"",it.box,it.ops) && HandsPolicy60.clear(item.box,it.box,emptyList())
            } ?: return false
        }
        if (container==null && item.browse106?.kind in setOf(Kind.ROW,Kind.CELL)) return false
        val caption = view.items.singleOrNull { it.state.substringBefore(' ')=="parent="+item.id }
            ?.takeIf { child -> BrowseNode106.repeatsCaption(item,child) &&
                view.items.none { it.state.substringBefore(' ')=="parent="+child.id } }
        val others = view.items.filter { it!==item && it!==container && it!==caption }
        return HandsPolicy60.clear(item.box,item.box,others.map { it.box })
    }

    private fun offered(view:View60, screen:JSONObject, item:Item60):Boolean = runCatching {
        val ops = screen.getJSONArray("ops")
        val nodes = screen.getJSONArray("nodes")
        require(screen.get("dialog")==false && (screen.get("image") as String).isNotBlank() &&
            (0 until ops.length()).count { ops.get(it)=="tap" }==1 && nodes.length()<=view.items.size)
        val node = (0 until nodes.length()).map(nodes::getJSONObject).single { it.get("id")==item.id }
        val actions = node.getJSONArray("ops")
        val actual = node.getJSONArray("box")
        val expected = Wire60.box(view,item.box)
        actions.length()==1 && actions.get(0)=="click" && node.get("role")==item.role &&
            node.get("text")==item.text && node.get("state")==item.state &&
            actual.length()==4 && (0..3).all { actual.get(it)==expected.get(it) }
    }.getOrDefault(false)
}
