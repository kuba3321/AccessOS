package pl.accessos

import java.text.Normalizer
import pl.accessos.BrowseNode106.Kind

/** A single complete, local ARTEMIS-style screen index. Parent links and
 * collection metadata establish membership. Geometry can only veto it. */
internal class BrowsePage106 private constructor(
    private val grant:Grant61, val view:View60, val visible:List<Item60>, val field:Browse106.Field,
    private val hybrid149:Boolean
) {
    val outline get() = view.items
    val multipleFields = view.items.count { it.editable }>1
    fun matches(v:View60) = view == masked(v) && (field==Browse106.Field.NONE ||
        Mask62.allowed(v) && Disclosure62.exposed(v)==visible &&
            (!multipleFields || v.items.all { !it.editable || emptyField(it) }))
    private val nativeLayout = !grant.network && !hybrid149 && field==Browse106.Field.NONE &&
        !view.localOcrVeto && visible.none { it.role.endsWith("WebView",true) }
    val list = if (visible.any { it.role in scrollers }) visible.singleOrNull { it.role in scrollers }
        else if (nativeLayout) visible.singleOrNull { it.role=="View" && it.ops.any { op -> op=="up" || op=="down" } }
        else null
    val pager = visible.singleOrNull { it.browse106?.kind == Kind.PAGER }
    private val rows = list?.let { root ->
        visible.filter { it.parent == root.id }.sortedBy { it.box.top }
    }.orEmpty()
    private val titles = rows.map { if (list?.role=="View") null else destination(it.text) }
    private val keys = titles.map { it?.let { title -> ScreenIndex105.labelKey(title) } }
    private val menu = visible.filter { it.browse106?.kind == Kind.NAVIGATION }
    private val choices = visible.filter { it.browse106?.kind == Kind.CHOICE }
    private val tabs = visible.filter { it.role == "Tab" }
    private val cells = rows.mapNotNull { it.browse106 }
    private val indexed = BrowseNode106.indexedRun(cells,rows.size)
    // Keep every child in the full observation and the return proof. Only a
    // single duplicate leaf can be part of its owner's geometry.
    private val captions = run {
        val children = visible.groupBy { it.parent }
        (rows + menu).mapNotNull { owner ->
            val child = children[owner.id]?.singleOrNull() ?: return@mapNotNull null
            if (child.id in children || !BrowseNode106.repeatsCaption(owner,child)) null
            else owner.id to child
        }.toMap()
    }
    private val rowCaptions = rows.mapNotNullTo(mutableSetOf()) { captions[it.id] }
    // ARTEMIS-style replay veto. Traversal IDs, positions and clipping can
    // change on recycling. This key is never evidence for a successful return.
    data class Attempt(val labels:Set<Pair<String,String>>,val operation:String,val target:String?,
                       val webTops175:Map<String,Int>?=null)
    private val labels = visible.associate { item ->
        val title = titles.getOrNull(rows.indexOf(item))
        item.id to ScreenIndex105.labelKey(title ?: item.text)
    }
    private val identity = visible.filterNot { it in captions.values }
        .mapTo(mutableSetOf()) { it.flags to labels.getValue(it.id) }
    // The same long captions may survive multiple proven shifts. A return
    // to the same viewport must still veto replay, even with recycled IDs.
    fun attempt(move:Move60) = Attempt(identity,move.op,labels[move.id],
        if (webMove175(move)) document175?.lines?.mapValues { it.value.box.top } else null)

    private val flatRows = list != null && rows.size in 2..40 && (indexed || cells.none { it.kind==Kind.CELL }) &&
        rows.zipWithNext().all { (a,b) -> a.box.bottom <= b.box.top } &&
        rows.all { it.role in rowRoles && it.state == "parent=" + list.id &&
            HandsPolicy60.clear(it.box,list.box,emptyList()) } &&
        visible.none { it != list && it !in rows && it !in rowCaptions &&
            !HandsPolicy60.clear(it.box,it.box,listOf(list.box)) }
    // Only the original title and container proof can authorise row selection.
    private val aligned = flatRows && titles.none { it==null } &&
        keys.distinct().size==rows.size

    // A native column of buttons is useful for reading, never a set of
    // destinations. Keep it separate from flatRows and control offers.
    val passiveButtons170 by lazy {
        val root=list ?: return@lazy false
        val screen=Box60(0,0,view.width,view.height)
        if (!nativeLayout || root.role!="ScrollView" || view.dialog || view.omitted161.isNotEmpty() ||
            grant.mode!=Access61.NAV || !Owner106.eligible(grant) || !Guard60.safe(view) ||
            root!=Item60(root.id,"","ScrollView","",root.box,root.ops) ||
            root.ops.isEmpty() || root.ops.any { it!="up" && it!="down" } ||
            !HandsPolicy60.clear(root.box,screen,emptyList()) ||
            rows.size !in 2..40 || rows.count { it.role=="Button" }<2 || rows.count { it.role=="CheckBox" }>1 ||
            rows.distinctBy { ScreenIndex105.labelKey(it.text) }.size!=rows.size ||
            rows.zipWithNext().any { (a,b) -> a.box.bottom>b.box.top }) return@lazy false
        visible.filter { it!=root }.all { item ->
            val text=item.text
            item==Item60(item.id,text,item.role,item.state,item.box,item.ops) &&
                text.any(Char::isLetter) && Ground60.safeLabel(text) && OwnerProtocol106.readLabel129(text) &&
                LocalFrame106.publicText(text+" "+item.state) && Guard71.safe(text) && !Explore83.riskyTitle(text) &&
                !mutation.containsMatchIn(Normalizer.normalize(text,Normalizer.Form.NFKC)) &&
                if (item in rows) HandsPolicy60.clear(item.box,root.box,emptyList()) && when(item.role) {
                    "Button" -> item.state=="parent="+root.id && item.ops==listOf("click")
                    "CheckBox" -> item.ops==listOf("toggle") && Controller106.state(item,"toggle") &&
                        Guard71.safe(item.state) && !Visual61.risky(item.state)
                    "TextView","View" -> item.ops.isEmpty() && item.flags in setOf("","heading")
                    else -> false
                } else item.role in setOf("TextView","View") && item.ops.isEmpty() &&
                    item.state in setOf("","heading") &&
                    HandsPolicy60.clear(item.box,screen,visible.filter { it!=item }.map { it.box })
        }
    }

    // Some native lists expose a single scrollable View and multiline leaf
    // descriptions. A long-press action is never an instruction to select one.
    private val articles by lazy {
        val root = list ?: return@lazy false
        if (!nativeLayout || !flatRows || grant.mode!=Access61.NAV || !Owner105.eligible(grant) ||
            root!=Item60(root.id,"",root.role,"",root.box,root.ops) ||
            visible.any { it!=root && (it.slider!=null || it.linkedLabel138!=null ||
                it.ops.any { op -> op!="click" && op!="long" }) } ||
            rows.count { '\n' in it.text } < (if(root.role=="View") 2 else 1) ||
            rows.distinctBy { ScreenIndex105.labelKey(it.text) }.size!=rows.size)
            return@lazy false
        rows.all { row ->
            val text=row.text.replace('\n',' ').replace('\r',' ')
            row.text.length in 1..300 && text.any(Char::isLetter) && OwnerProtocol106.readLabel129(text) &&
                Guard71.safe(text) && !Explore83.riskyTitle(text) &&
                !mutation.containsMatchIn(Normalizer.normalize(text,Normalizer.Form.NFKC)) &&
                row==Item60(row.id,row.text,row.role,row.state,row.box,row.ops,browse106=row.browse106) &&
                if (root.role=="View") row.role=="View" && row.browse106==null &&
                    (row.ops.isEmpty() || row.ops==listOf("long"))
                else row.browse106?.kind in setOf(null,Kind.ROW,Kind.CELL)
        }
    }

    fun readable(id:String,terminal:Boolean=true) = visible.any { it.id == id && it.text.isNotBlank() &&
        (pager == null || it.ops.isEmpty() && it.role in pageLabels) &&
        it.text.length <= 300 && (!Explore83.riskyTitle(it.text) || terminal && passiveParagraph180(it)) }

    // Only the terminal reading path uses this exception. A public document
    // may describe an action. Its paragraphs never identify dispatch targets.
    private fun passiveParagraph180(item:Item60):Boolean {
        if (!hybrid149 || field!=Browse106.Field.NONE || !grant.network || item.ops.isNotEmpty() ||
            !LocalFrame106.publicText(item.text,document=true) || !Guard71.safe(item.text))return false
        val doc=document175 ?: return false
        return item in doc.lines.values && doc.lines.size>=2 && WebScroll175.target(view,doc.host) &&
            doc.lines.values.any { it.box.bottom<=item.box.top || it.box.top>=item.box.bottom }
    }

    // The local native marker is mandatory. A role, a caption or geometry
    // alone never converts a child, a nested list or a button into a pager.
    private fun validPager():Boolean {
        val root = pager ?: return false
        val marker = root.browse106 ?: return false
        // Viewing the current page needs no right to change pages.
        // Control is checked separately in canTurn, including at dispatch.
        if ((!grant.autoTabs && !hybrid149) || grant.network || grant.mode != Access61.NAV || field != Browse106.Field.NONE ||
            marker.group <= 0 || marker != BrowseNode106(Kind.PAGER,marker.group) ||
            !root.pager105 || root.role != "ViewPager" || root.flags.isNotEmpty() ||
            root.ops.isEmpty() || root.ops.any { it !in directions }) return false
        val descendants = mutableSetOf(root.id)
        for (item in visible) {
            if (item.externalTab || item.verifiedTab || item.role == "Tab" ||
                !LocalFrame106.publicText(item.text+" "+item.state) || Visual61.risky(item.text)) return false
            if (item == root) continue
            if (item.role == "ViewPager" || item.role in scrollers || item.browse106?.kind == Kind.PAGER ||
                item.ops.any { it !in setOf("click","long") } || item.slider != null ||
                item.flags !in setOf("","heading","focused","focused heading","disabled","selected")) return false
            val belongs = item.parent in descendants
            if (belongs != item.pager105) return false
            if (belongs) {
                if (item.browse106 != null || !HandsPolicy60.clear(item.box,root.box,emptyList())) return false
                descendants.add(item.id)
            }
        }
        return content().size >= 2
    }

    private fun content() = visible.filter { it.pager105 && it.role in pageLabels && it.ops.isEmpty() &&
        it.flags != "disabled" && Ground60.safeLabel(it.text) }
        .mapTo(mutableSetOf()) { ScreenIndex105.labelKey(it.text) }

    fun canTurn(m:Move60):Boolean {
        val root = pager ?: return false
        return grant.autoTabs && m.op in directions && m.id == root.id && m.op in root.ops &&
            Guard60.classify(root,m.op,grant,view) == Decision60.AUTO
    }

    fun pageChangeError(m:Move60,after:BrowsePage106):String? {
        val root = pager ?: return "PAGE"
        val next = after.pager ?: return "PAGE"
        if (!canTurn(m) || root.copy(ops=next.ops)!=next ||
            outline.filterNot { it.pager105 } != after.outline.filterNot { it.pager105 }) return "OUTSIDE"
        val reverse = if (m.op=="right") "left" else "right"
        if (!after.canTurn(Move60(reverse,next.id))) return "REVERSE"
        val old = content()
        val fresh = after.content()
        if ((old-fresh).size<2 || (fresh-old).size<2) return "CONTENT"
        return null
    }

    // At a viewport boundary a recycled row may be clipped. Only accept the
    // end with no further motion, corroborated by a full interior peer and,
    // for a cell, the actual collection index. The caller still requires ASK.
    private fun completeRow(item:Item60,root:Item60):Boolean {
        val b=item.box
        if (b.top>root.box.top && b.bottom<root.box.bottom) return true
        if (!nativeLayout || root.role !in setOf("RecyclerView","ListView") ||
            root!=Item60(root.id,"",root.role,"",root.box,root.ops) ||
            root.ops.any { it!="up" && it!="down" }) return false
        val marker=item.browse106 ?: return false
        if (marker.kind!=Kind.NAVIGATION && !indexed) return false
        if (b.top==root.box.top && ("up" in root.ops || indexed && marker.index!=0) ||
            b.bottom==root.box.bottom && ("down" in root.ops || indexed && marker.index!=marker.size-1)) return false
        return rows.any { peer ->
            peer.role==item.role && peer.box.top>root.box.top && peer.box.bottom<root.box.bottom &&
                peer.box.left==b.left && peer.box.right==b.right && peer.box.bottom-peer.box.top==b.bottom-b.top
        }
    }

    private fun cell(item:Item60):Decision60 {
        val root = list ?: return Decision60.DENY
        if (!aligned || item !in rows || cells.size != rows.size ||
            cells.any { it.group != cells.first().group || it.kind != cells.first().kind } ||
            rows.any { it.ops != listOf("click") } ||
            !completeRow(item,root)) return Decision60.DENY
        if (cells.first().kind == Kind.ROW)
            return if (rows.size >= 3 && rows.all { it.role == item.role }) Decision60.ASK else Decision60.DENY
        if (!indexed) return Decision60.DENY
        // A position in a list identifies a row but does not establish a
        // navigation role. Even a well-formed indexed cell needs one ASK.
        return Decision60.ASK
    }

    private fun isolated(item:Item60,caption:Item60?=null,container:Item60?=null) =
        HandsPolicy60.clear(item.box,item.box,visible.filter {
            it != item && it != caption && it != container
        }.map { it.box })

    // A native popup flag describes the trigger, not its contents. Only
    // open one on a passive titled screen. Inspect the new menu separately.
    private fun passivePage(rest:List<Item60>) = field==Browse106.Field.NONE &&
        rest.count { it.state=="heading" }==1 && rest.all {
            it.state in setOf("","heading") && it==Item60(it.id,it.text,"TextView",it.state,it.box,emptyList()) &&
                isolated(it) && Ground60.safeLabel(it.text) && !Explore83.riskyTitle(it.text)
        }

    private fun popup(item:Item60,facts:BrowseNode106):Boolean = facts==BrowseNode106(Kind.POPUP,facts.group) &&
        item==Item60(item.id,item.text,item.role,"",item.box,listOf("click"),browse106=item.browse106) &&
        Ground60.safeLabel(item.text) && passivePage(visible-item)

    private fun menuItem(item:Item60,nativeNavigation:Boolean):Decision60 {
        val group=item.browse106?.group?.takeIf { it>0 } ?: return Decision60.DENY
        // A collection is normally an overlapping interactive surface.
        // Exempt only the proven parent of an entire native navigation group.
        val container = list?.takeIf { root ->
            (nativeNavigation || nativeLayout && completeRow(item,root)) &&
                aligned && root.role in setOf("RecyclerView","ListView") &&
                root==Item60(root.id,"",root.role,"",root.box,root.ops) && root.ops.all { it=="up" || it=="down" } &&
                rows.size==menu.size && rows.all { it in menu &&
                    (!nativeNavigation || it.box.top>root.box.top && it.box.bottom<root.box.bottom) &&
                    it==Item60(it.id,it.text,it.role,it.state,it.box,listOf("click"),
                        browse106=BrowseNode106(Kind.NAVIGATION,group)) } &&
                passivePage(visible.filterNot { it==root || it in rows || it in rowCaptions })
        }
        if (menu.size !in 2..16 || menu.distinctBy { ScreenIndex105.labelKey(it.text) }.size != menu.size ||
            menu.any { it.parent != item.parent || it.browse106?.group != group ||
                it.role !in rowRoles || it.ops != listOf("click") || it.flags.isNotEmpty() ||
                !Ground60.safeLabel(it.text) || destination(it.text) != it.text ||
                !isolated(it,captions[it.id],container) })
            return Decision60.DENY
        return if (container!=null && !nativeNavigation) Decision60.ASK else Decision60.AUTO
    }

    // TabBar61 retains a duplicate passive caption. It remains evidence in
    // the snapshot, never an additional target or proof of a page change.
    private val tabCaptions = if (!nativeLayout || !grant.autoTabs) emptyList() else tabs.mapNotNull { tab ->
        val child = visible.singleOrNull { it.parent==tab.id } ?: return@mapNotNull null
        child.takeIf { it.role in setOf("TextView","ImageView") &&
            it==Item60(it.id,tab.text,it.role,"parent="+tab.id,it.box,emptyList()) &&
            visible.none { leaf -> leaf.parent==it.id } && HandsPolicy60.clear(it.box,tab.box,emptyList()) }
    }
    private val tabBar = if (!nativeLayout || !grant.autoTabs) null else visible.singleOrNull { bar ->
        bar.id==tabs.firstOrNull()?.parent && bar.role in setOf("TabWidget","TabLayout","HorizontalScrollView") &&
            bar.state in setOf("","interactive") && bar==Item60(bar.id,"",bar.role,bar.state,bar.box,bar.ops) &&
            bar.ops.all { it=="left" || it=="right" } &&
            tabs.all { it.parent==bar.id && HandsPolicy60.clear(it.box,bar.box,emptyList()) } &&
            visible.none { it!=bar && it !in tabs && it !in tabCaptions &&
                (it.parent==bar.id || !HandsPolicy60.clear(it.box,it.box,listOf(bar.box))) }
    }

    // A native single-choice strip is a filter only on a public list.
    // The full group, including the original selection, must be present.
    private fun validStrip(group:List<Item60>):Boolean {
        if (group.size !in 2..16 || group.distinctBy { ScreenIndex105.labelKey(it.text) }.size != group.size ||
            group.count { it.flags=="selected" } != 1 || group.any { item ->
                val clear = if (group===tabs) isolated(item,tabCaptions.singleOrNull { it.parent==item.id },tabBar)
                    else isolated(item)
                item.parent != group.first().parent || !clear || destination(item.text)!=item.text ||
                    if (item.flags=="selected") item.ops.isNotEmpty() && (group!==choices || item.ops!=listOf("click"))
                    else item.flags.isNotEmpty() || item.ops!=listOf("click")
            }) return false
        if (group === tabs) return grant.autoTabs &&
            tabs.all { it.externalTab && !it.verifiedTab && (it.flags=="selected" ||
                PublicAccess62.canSwitch(view,it,grant)) }
        return aligned && group.zipWithNext().all { (a,b) ->
            a.box.top==b.box.top && a.box.bottom==b.box.bottom && a.box.right<=b.box.left
        } && group.withIndex().all { (i,item) ->
            val facts = item.browse106
            item.role in rowRoles && facts != null && facts.group>0 && facts.index==i && facts.size==group.size &&
                facts.group==group.first().browse106?.group
        }
    }

    private fun strip(id:String) = when {
        tabs.any { it.id==id } -> tabs
        choices.any { it.id==id } -> choices
        else -> null
    }
    fun switches(m:Move60) = m.op=="click" && strip(m.id)!=null
    fun webSwitch(m:Move60) = m.op=="click" && tabs.any { it.id==m.id && it.webTab165!=null }
    fun switched(m:Move60,after:BrowsePage106):Boolean {
        if (webSwitch(m)) return hybrid149 && after.hybrid149 && grant==after.grant &&
            grant.mode==Access61.NAV && view.localOcrVeto && after.view.localOcrVeto &&
            WebNav165.switched(view,m,after.view)
        val group = strip(m.id) ?: return false
        val next = if (group === tabs) after.tabs else after.choices
        if (group===tabs && (tabBar!=after.tabBar || tabCaptions!=after.tabCaptions)) return false
        if (!after.validStrip(next) || group.size!=next.size ||
            next.single { it.flags=="selected" }.text != group.single { it.id==m.id }.text ||
            group.indices.any { i ->
                val a = group[i]
                val b = next[i]
                a.text!=b.text || a.role!=b.role || a.box!=b.box || a.parent!=b.parent
            }) return false
        val old = if (group === tabs) visible - group.toSet() else rows
        val fresh = if (group === tabs) after.visible - next.toSet() else after.rows
        val prior = old.mapTo(mutableSetOf()) { labels.getValue(it.id) }
        old.mapTo(prior) { ScreenIndex105.labelKey(it.text) }
        return fresh.any { it.text.isNotBlank() && after.labels.getValue(it.id) !in prior &&
            ScreenIndex105.labelKey(it.text) !in prior }
    }

    fun scrollable(m:Move60):Boolean {
        val target=list ?: return false
        return (aligned || articles || passiveButtons170) && target.id==m.id && target.ops.all { it=="down" || it=="up" } &&
            target.flags.isEmpty() && Guard60.classify(target,m.op,grant,view)==Decision60.AUTO
    }

    fun webMove175(m:Move60) = m.op in setOf("up","down") &&
        visible.any { it.id==m.id && it.role=="WebView" }

    // A masked edit, another scroll target or a control can hide the effect
    // of an action. Only compare an entire public list or one web document.
    fun alternativeSurface177(m:Move60):Boolean {
        if (m.op !in setOf("up","down") || field!=Browse106.Field.NONE || pager!=null ||
            view.dialog || view.omitted161.isNotEmpty() || view.proof173!=null ||
            !Window162.valid(view) || !Privacy91.windowAllowed(grant.pkg,view) ||
            visible.any { it.nativeSearch152 || it.vacant166 || Controller106.visualControl149(it) } ||
            visible.singleOrNull { "up" in it.ops || "down" in it.ops }?.id!=m.id) return false
        if (webMove175(m)) return webOffer175(m)
        return visible.none { it.role.endsWith("WebView",true) } && scrollable(m)
    }

    private class Document175(val host:Item60,val outside:List<Item60>,val lines:Map<String,Item60>)
    private val document175 by lazy {
        val host=visible.singleOrNull { it.role=="WebView" } ?: return@lazy null
        val inside=mutableSetOf(host.id)
        val outside=mutableListOf<Item60>()
        val lines=mutableListOf<Item60>()
        for (item in visible) {
            if (item==host) continue
            if (item.parent !in inside) {
                outside.add(item)
                continue
            }
            inside.add(item.id)
            if (item.role in setOf("View","TextView") && item.ops.isEmpty() && item.text.any(Char::isLetter) &&
                HandsPolicy60.clear(item.box,host.box,emptyList())) lines.add(item)
        }
        // Headings and paragraphs may have identical titles. Keep genuine
        // duplicates ambiguous within a column and semantic role.
        val unique=lines.groupBy { "${it.role}:${it.flags}:${it.box.left}:${it.box.right}:${labels.getValue(it.id)}" }.filterValues { it.size==1 }.mapValues { it.value.single() }
        Document175(host,outside,unique)
    }

    fun webOffer175(m:Move60):Boolean {
        if (!hybrid149 || field!=Browse106.Field.NONE || !Controller106.webHost175(grant,view,m)) return false
        val lines=document175?.lines?.values ?: return false
        return lines.size>=2 && lines.minOf { it.box.bottom }<=lines.maxOf { it.box.top }
    }

    // Compare the actual web subtree, never a native list or a detached
    // heading. Up is the same proof with its two observations exchanged.
    fun webShift175(m:Move60,after:BrowsePage106,scrolled:Boolean=false):Boolean {
        val a=document175 ?: return false
        val b=after.document175 ?: return false
        val down=m.op=="down"
        val reverse=Move60(if (down) "up" else "down",m.id)
        if (grant!=after.grant || after.view.revision<=view.revision ||
            !Guard60.sameObservationWindow(view,after.view) || !webOffer175(m) ||
            !(after.webOffer175(reverse) || scrolled && after.webOffer175(m)) ||
            a.host.copy(ops=b.host.ops)!=b.host || a.outside!=b.outside) return false
        val root=a.host.box
        val old=if (down) a.lines else b.lines
        val fresh=if (down) b.lines else a.lines
        val shared=old.keys.intersect(fresh.keys)
        val moved=mutableListOf<Box60>()
        var distance=0
        for (key in shared) {
            val from=old.getValue(key)
            val to=fresh.getValue(key)
            val x=from.box
            val y=to.box
            if (from.text!=to.text || from.flags!=to.flags || from.role!=to.role ||
                x.left!=y.left || x.right!=y.right) return false
            if (x==y) continue // fixed page furniture supplies no evidence
            val delta=maxOf(x.top-y.top,x.bottom-y.bottom)
            val tolerance=if(scrolled && delta>4)2 else 0
            if (delta<=0 || distance!=0 && kotlin.math.abs(distance-delta)>tolerance ||
                kotlin.math.abs(y.top-maxOf(root.top,x.top-delta))>tolerance ||
                kotlin.math.abs(x.bottom-minOf(root.bottom,y.bottom+delta))>tolerance) return false
            distance=delta
            moved.add(x)
        }
        if (moved.isEmpty()) return false
        val gone=old.filterKeys { it !in shared }.values
        val arrived=fresh.filterKeys { it !in shared }.values
        if (gone.any { it.box.top-distance>=root.top } || arrived.any { it.box.bottom+distance<=root.bottom }) return false
        return moved.minOf { it.bottom }<=moved.maxOf { it.top } || gone.isNotEmpty() && arrived.isNotEmpty()
    }

    private fun fixed(root:Item60) = outline.filter { it !in rows && it !in rowCaptions && it!=root }.map {
        if(it.editable) it.copy(id="") else it
    }

    fun shifted(m:Move60,after:BrowsePage106,positionKnown:Boolean,distance170:Int?=null):Boolean {
        val root = list ?: return false
        val next = after.list ?: return false
        val reverse=if(m.op=="down") "up" else "down"
        if (!scrollable(m) || !after.scrollable(Move60(reverse,next.id)) || root.copy(ops=next.ops)!=next ||
            fixed(root)!=after.fixed(next) || passiveButtons170!=after.passiveButtons170) return false
        val earlier = if(m.op=="down") rows else after.rows
        val later = if(m.op=="down") after.rows else rows
        // Never count two missing titles as a shared row. Both sides use the
        // complete descriptions if either side lacks the native title proof.
        val descriptions = !aligned || !after.aligned
        val old=if (descriptions) earlier.map { ScreenIndex105.labelKey(it.text) }
            else if (m.op=="down") keys else after.keys
        val fresh=if (descriptions) later.map { ScreenIndex105.labelKey(it.text) }
            else if (m.op=="down") after.keys else keys
        val shared=old.count { it in fresh }
        fun sameCaption(a:Item60,b:Item60,delta:Int,clipped:Boolean):Boolean {
            val from = (if (m.op=="down") this else after).captions[a.id]
            val to = (if (m.op=="down") after else this).captions[b.id]
            if (from==null || to==null) return from==to
            val top = from.box.top-delta
            val bottom = to.box.bottom+delta
            return from.role==to.role && from.box.left==to.box.left && from.box.right==to.box.right &&
                to.box.top==(if (clipped) maxOf(top,root.box.top) else top) &&
                from.box.bottom==(if (clipped) minOf(bottom,root.box.bottom) else bottom)
        }
        if (indexed!=after.indexed || indexed && cells.first().size!=after.cells.first().size) return false
        if (indexed && shared==0) {
            val first = later.first().browse106 ?: return false
            val last = earlier.last().browse106 ?: return false
            if (first.group!=last.group || first.index<=last.index) return false
        }
        // Full-page scrolls can clip the edge rows. Require two independently
        // changed rows on both sides, a bound offset and an intact overlap.
        if (positionKnown && !passiveButtons170) {
            if (old.size-shared >= 2 && fresh.size-shared >= 2) {
                return (0 until shared).all { i ->
                    val a=earlier[earlier.size-shared+i]
                    val b=later[i]
                    a.box.top>b.box.top && a.box.left==b.box.left && a.box.right==b.box.right &&
                        a.copy(id=b.id,box=b.box)==b && sameCaption(a,b,a.box.top-b.box.top,false)
                }
            }
        }
        if (shared>=earlier.size || shared>=later.size) return false
        val overlap = earlier.takeLast(shared)
        // A single shared button may be clipped on both pages. In that case
        // only Android's bound offset proves the distance. Check that every
        // missing row really crossed the boundary, in both directions.
        val delta = if (passiveButtons170 && positionKnown) {
            if (shared<2 && (earlier.size-shared<2 || later.size-shared<2)) return false
            distance170 ?: return false
        } else {
            if (shared<2) return false
            // The bottom of the first shared row is internal on both pages.
            overlap.first().box.bottom-later.first().box.bottom
        }
        if (delta<=0) return false
        if (passiveButtons170) {
            val a=earlier.singleOrNull { it.role=="CheckBox" }
            val b=later.singleOrNull { it.role=="CheckBox" }
            if (a!=null && b!=null && a.copy(id=b.id,box=b.box)!=b ||
                earlier.dropLast(shared).any { it.box.bottom-delta>root.box.top } ||
                later.drop(shared).any { it.box.top.toLong()+delta<root.box.bottom }) return false
        }
        val clipped = passiveButtons170 || indexed && root.role in setOf("RecyclerView","ListView")
        return overlap.indices.all { i ->
            val a=overlap[i]
            val b=later[i]
            val top = a.box.top-delta
            val bottom = b.box.bottom.toLong()+delta
            a.copy(id=b.id,box=b.box)==b && a.box.left==b.box.left && a.box.right==b.box.right &&
                b.box.top==(if (clipped) maxOf(top,root.box.top) else top) &&
                a.box.bottom.toLong()==(if (clipped) minOf(bottom,root.box.bottom.toLong()) else bottom) &&
                sameCaption(a,b,delta,clipped)
        }
    }

    fun click(id:String,nativeNavigation:Boolean=false):Decision60 {
        if (multipleFields || passiveButtons170) return Decision60.DENY
        val item = visible.singleOrNull { it.id == id } ?: return Decision60.DENY
        if (item.flags.isNotEmpty() || item.ops != listOf("click") || !Guard60.distinct(view,item) ||
            Guard60.classify(item,"click",grant,view) == Decision60.DENY) return Decision60.DENY
        if (item.webTab165!=null) return if (hybrid149 && nativeNavigation && grant.mode==Access61.NAV &&
            item.role=="Tab" && field==Browse106.Field.NONE && view.localOcrVeto &&
            view.items.none(Controller106::visualControl149) && WebNav165.target(view,item))
            Decision60.AUTO else Decision60.DENY
        strip(id)?.let { return when {
            !validStrip(it) -> Decision60.DENY
            it===tabs -> Decision60.AUTO
            else -> Decision60.ASK
        } }
        val facts = item.browse106 ?: return Decision60.DENY
        if (facts.group <= 0) return Decision60.DENY
        return when(facts.kind) {
            Kind.NAVIGATION -> menuItem(item,nativeNavigation)
            Kind.CELL,Kind.ROW -> cell(item)
            Kind.POPUP -> when {
                item.role !in setOf("Button","ImageButton") || !isolated(item) ||
                    item.text.isEmpty() || destination(item.text)!=item.text -> Decision60.DENY
                nativeNavigation && !grant.network && popup(item,facts) -> Decision60.AUTO
                else -> Decision60.ASK
            }
            else -> Decision60.DENY
        }
    }

    private fun headingFor(item:Item60):Item60? {
        val target = destination(item.text) ?: return null
        val targetKey = ScreenIndex105.labelKey(target)
        return visible.singleOrNull { labels.getValue(it.id)==targetKey }?.takeIf { it.text==target }
    }

    // The host can contain both citations. No other ancestor, overlapping
    // sibling or detached native caption can vouch for a web destination.
    fun webDetail157(before:BrowsePage106,m:Move60):Boolean {
        if (!hybrid149 || !before.hybrid149 || !view.localOcrVeto || grant!=before.grant ||
            m!=Move60("click",m.id)) return false
        val host=view.items.singleOrNull { it.role.endsWith("WebView",true) }?.takeIf { it in visible } ?: return false
        if (host!=Item60(host.id,host.text,"WebView","",host.box,host.ops) ||
            host.ops.any { it!="up" && it!="down" } ||
            visible.count { "heading" in it.flags.split(' ') }!=1) return false
        val source=before.visible.singleOrNull { it.id==m.id } ?: return false
        if (!Controller106.nativeTarget158(before.view,source) ||
            source.browse106?.kind !in setOf(Kind.NAVIGATION,Kind.ROW,Kind.CELL) ||
            before.click(m.id,true)==Decision60.DENY) return false
        val heading=headingFor(source) ?: return false
        if (before.visible.any { it.flags=="heading" && before.labels[it.id]==labels[heading.id] }) return false
        fun leaf(item:Item60,suffix:String) =
            item.role in setOf("TextView","View") &&
            item==Item60(item.id,item.text,item.role,"parent="+host.id+suffix,item.box,emptyList()) &&
            visible.none { it.parent==item.id } &&
            HandsPolicy60.clear(item.box,host.box,emptyList()) && isolated(item,container=host) &&
            !item.text.equals(item.role,true) && !item.text.equals(host.role,true) &&
            readable(item.id,terminal=false) && Ground60.safeLabel(item.text)
        if (!leaf(heading," heading")) return false
        // A separate line from the clicked row is still old evidence.
        val seen=before.labels.values.toMutableSet()
        for (old in before.visible) for (line in old.text.lines()) seen.add(ScreenIndex105.labelKey(line))
        return visible.any { item ->
            item!=heading && item.text.length>=2 && '\n' !in item.text && item.text.any(Char::isLetter) &&
                labels.getValue(item.id) !in seen && leaf(item,"")
        }
    }

    fun entered(m:Move60,after:BrowsePage106,nativeNavigation:Boolean=false):Boolean {
        val item = visible.singleOrNull { it.id == m.id } ?: return false
        if (item.browse106?.kind==Kind.POPUP) return menu.isEmpty() && after.menu.isNotEmpty() &&
            after.menuItem(after.menu.first(),nativeNavigation)==Decision60.AUTO && visible.any { heading ->
                heading.flags=="heading" && heading.text.isNotBlank() && heading in after.visible }
        val heading = after.headingFor(item) ?: return false
        if (heading.role !in setOf("TextView","View") || heading.ops.isNotEmpty() || heading.parent!=null ||
            !after.isolated(heading)) return false
        val beforeLabels = visible.mapTo(mutableSetOf()) { ScreenIndex105.labelKey(it.text) }
        val fresh = after.visible.filter { it!=heading && it.text.isNotBlank() &&
            ScreenIndex105.labelKey(it.text) !in beforeLabels && after.labels.getValue(it.id) !in labels.values &&
            (it.ops.isEmpty() || after.list?.role!="View" && it in after.rows || it in after.menu) }
        if (heading.flags=="heading") {
            val captions = after.visible.mapNotNull { it.linkedLabel138 }
            return fresh.any { it.box !in captions }
        }
        // The unmarked-title fallback is for passive detail pages only.
        if (after.visible.any { it.slider != null }) return false
        // Some list entries merge several labels and detail pages expose
        // them separately. A title alone cannot prove this transition.
        if (heading.flags.isNotEmpty() || item !in rows || after.list!=null ||
            after.visible.any { ScreenIndex105.labelKey(it.text) in beforeLabels ||
                after.labels.getValue(it.id) in keys && it!=heading }) return false
        val lines=item.text.lines().map { it.trim() }.toSet()
        val passive=fresh.filter { it.role in setOf("TextView","View") && it.state.isEmpty() &&
            it.ops.isEmpty() && after.isolated(it) && Ground60.safeLabel(it.text) }
        return passive.any { it.text in lines && it.text.length>=2 && destination(it.text)==it.text } &&
            passive.filter { it.text !in lines }.distinctBy { ScreenIndex105.labelKey(it.text) }.size>=2
    }

    companion object {
        private val directions = setOf("left","right")
        private val pageLabels = setOf("TextView","View","ImageView")
        // Additional vetoes for local commands on an otherwise ordinary row.
        // Only structural facts can make a positive navigation decision.
        private val mutation=Regex("""(?iu)\b(edytuj|przenieś|skasuj|kasuj|oznacz|zastosuj|anuluj|przypnij|polub|move|bookmark|pin|copy|paste|cut|rename|replace|archive|export|import)\b""")
        internal fun destination(text:String):String? = PublicLearning94.title106(text)?.takeUnless {
            mutation.containsMatchIn(Normalizer.normalize(text,Normalizer.Form.NFKC))
        }
        private val scrollers = setOf("ListView","RecyclerView","ScrollView")
        private val rowRoles = setOf("TextView","View","LinearLayout","FrameLayout","RelativeLayout")
        private val node = Regex("n[0-9]{2,3}")
        private val Item60.parent get() = state.substringBefore(' ').takeIf { it.startsWith("parent=") }?.removePrefix("parent=")
        private val Item60.flags get() = if (parent == null) state else state.substringAfter(' ',"")
        private fun masked(v:View60) = if (v.items.none { it.editable }) v else
            v.copy(items=v.items.map { if(it.editable) it.copy(text="",editorText=null,editorHint=null) else it })

        // A multi-field page is for public reading and isolated list motion
        // only. Recheck emptiness before comparing the masked observation.
        private fun emptyField(i:Item60) = i==Item60(i.id,i.text,"EditText","editable",i.box,i.ops,
            editable=true,emptyEditor=true,editorHint=i.text) && Ground60.safeLabel(i.text) &&
            !Mask62.risk(i.text) && !Visual61.risky(i.text)

        // This is a separate text-only observation. An editor never becomes
        // a public hybrid page, including when its hint masks the entire tree.
        fun emptySearch176(g:Grant61,v:View60):Item60? {
            if (g.mode!=Access61.NAV || g.assisted95 || g.autoTabs || g.publicOnly157 ||
                !Owner106.eligible(g) || !Window162.valid(v) || !Privacy91.windowAllowed(g.pkg,v) ||
                v.omitted161.isNotEmpty() || v.dialog || v.revision<0) return null
            val field=v.items.singleOrNull { it.nativeSearch152 || it.editable || it.searchField || it.vacant166 ||
                it.verifiedWrite || it.emptyEditor || it.editorText!=null || it.editorHint!=null || "set_text" in it.ops }
                ?: return null
            return field.takeIf { it.nativeSearch152 && it.emptyEditor && it.editorText==null &&
                it.text==it.editorHint && Search152.offer(g,v,it,network176=g.network) }
        }

        fun read(grant:Grant61,v:View60,controlDetail:Boolean=false,hybrid149:Boolean=false):BrowsePage106? {
            if (grant.network && !Controller106.networkPage(grant,v,hybrid149)) return null
            if (hybrid149 && !ImageGate104.eligible(Access96.OWNER,grant,v,hybrid149=true)) return null
            if (v.pkg != grant.pkg || v.revision < 0 || v.items.isEmpty() || !Mask62.allowed(v) ||
                v.items.distinctBy { it.id }.size != v.items.size || v.items.any {
                    !node.matches(it.id) || it.ops.distinct().size!=it.ops.size ||
                        it.role.endsWith("WebView",true) && !grant.network && !hybrid149 ||
                        it.slider != null && !controlDetail && !hybrid149 ||
                        it.verifiedWrite || it.role == "ocr"
                }) return null
            val visible = Disclosure62.exposed(v)
            val fields = v.items.filter { it.editable }
            if (fields.size + visible.size != v.items.size ||
                Disclosure62.restricted(v) != fields || visible.isEmpty()) return null
            val seen = mutableSetOf<String>()
            for (item in visible) {
                if (item.parent?.let { it !in seen } == true || item.editorText != null ||
                    item.editorHint != null || item.searchField || item.emptyEditor) return null
                seen += item.id
            }
            for (field in fields) {
                if (fields.size>1 && (!emptyField(field) ||
                    !HandsPolicy60.clear(field.box,field.box,fields.filter { it!=field }.map { it.box }))) return null
                // SearchAutoComplete is a generic View after role normalization.
                // The existing search marker can only keep this single field masked.
                val search = field.role=="View" && field.searchField && "set_text" in field.ops
                if ((!search && field.role!="EditText") ||
                    (field.flags!="editable" && !(field.nativeSearch152 && field.searchField &&
                        field.flags=="editable focused" && "set_text" in field.ops)) ||
                    field.ops.any { it !in setOf("click","set_text","long") } ||
                    visible.any { !HandsPolicy60.clear(field.box,field.box,listOf(it.box)) }) return null
            }
            val page = BrowsePage106(grant,masked(v),visible,when {
                fields.isEmpty() -> Browse106.Field.NONE
                fields.singleOrNull()?.searchField==true -> Browse106.Field.SEARCH
                else -> Browse106.Field.EDITOR
            },hybrid149)
            if (v.items.any { it.pager105 || it.role=="ViewPager" || it.browse106?.kind==Kind.PAGER } &&
                !page.validPager()) return null
            return page
        }
    }
}
