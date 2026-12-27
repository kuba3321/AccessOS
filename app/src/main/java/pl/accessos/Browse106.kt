package pl.accessos

import android.view.accessibility.AccessibilityEvent
import android.graphics.Rect
import android.os.SystemClock

/** ARTEMIS-style checker for one explicitly authorised, public task.
 * Runtime60 remains responsible for budget and replay suppression. The controller
 * binds the live grant and the exact view again immediately before dispatch.
 * A branch stores only the visible public outline, never an editor or node handle. */
internal class Browse106(
    private val grant:Grant61, approved:Boolean, val hybrid149:Boolean=false,
    // Includes this decision. Control60 reserves the outstanding terminal reads.
    private val actions159:(()->Int)?=null
) {
    // Keep every old constructor call on the no-web-actions path.
    private var webScroll175:()->Boolean = { false }
    constructor(grant:Grant61, approved:Boolean, webScroll175:()->Boolean, hybrid149:Boolean,
                actions159:(()->Int)?=null) : this(grant,approved,hybrid149,actions159) {
        this.webScroll175=webScroll175
    }
    private fun webLive175() = nativeNavigation && runCatching { webScroll175() }.getOrDefault(false)

    enum class Field { NONE, SEARCH, EDITOR, BLOCKED }
    private var stopped = !approved || grant.mode != Access61.NAV ||
        (if (grant.network) !Controller106.networkGrant(grant) else !Owner105.eligible(grant))
    private val nativeNavigation = hybrid149 && !grant.autoTabs && !grant.assisted95
    private var ready: BrowsePage106? = null
    // This one-use baseline can veto a different observation but cannot authorise a move.
    private var withdrawn: BrowsePage106? = null
    // Evidence for Runtime60, never a dispatch. Only a fresh decision after
    // another stable observation may spend a step on the original edge.
    private class Restoration170(val verified:Move60,val discarded:Move60)
    private var restoration:Restoration170?=null
    private val restored166 get()=restoration?.verified?.op=="down"
    // At most two discarded hybrid sources. Keep only the replay veto, never
    // an executable offer or a receipt. Runtime60 also caps the entire task.
    private val discarded166 = mutableSetOf<Set<Pair<String,String>>>()
    private val observed get() = ready?.takeUnless { it === withdrawn }
    // A standalone range surface has no route into the navigation graph.
    // Do not store an editor or use this as evidence for an outstanding move.
    private var controlsOnly: View60? = null
    internal data class PagerSample(val pkg:String, val window:Int, val revision:Long, val at:Long,
                                    val box:Box60, val index:Int, val count:Int)
    private class Pending(val source:BrowsePage106, val move:Move60, val motion:Scroll106?, val sentAt:Long) {
        var received=false
        var sample:PagerSample?=null
        var invalidPager=false
        var webRevision=0L
        var unmeasuredScroll177=false
        var alternativeRevision177:Long?=null
    }
    // A withdrawn move gives no distance or return receipt. History preceding
    // that gap can only veto an observation or a reversal across it.
    private class Gap(val move:Move60, val past:Map<BrowsePage106.Attempt,List<Item60>>,
                      val minimumBehind:Long) {
        fun revisits(page:BrowsePage106):Boolean {
            val labels=page.attempt(move).labels
            return page.outline in past.values || past.keys.any { it.labels==labels }
        }
    }

    // The same offset can describe different lists on different branches.
    // Restore it only after observing the complete saved outline on back.
    private class Positions(private val gap:Gap?=null) {
        var offset:Int?=null
        private var boundY:Long?=null
        private val known = mutableMapOf<Int,List<Item60>>()
        // A row can move and receive another traversal ID after a verified
        // return. Its public destination can veto a retry, never allow a move.
        val entered = mutableSetOf<String>()
        // A relative position binds the full outline on every return. Native
        // indices, if supplied, must agree with the entire path from its start.
        private var card=0
        private var firstIndex:Long?=null
        private var count:Int?=null
        private val pages=mutableMapOf<Int,List<Item60>>()

        fun afterGap(move:Move60, past:Map<BrowsePage106.Attempt,List<Item60>>, page:BrowsePage106):Positions? {
            val forward=move.op=="right"
            val minimum=if (page.pager==null) 0L else {
                val index=firstIndex?.plus(card)
                if (index!=null) {
                    val size=count ?: return null
                    if (forward) index+1 else size.toLong()-index
                } else {
                    // A non-edge starting page had at least one more predecessor.
                    val first=pages[0]?.singleOrNull { it.browse106?.kind==BrowseNode106.Kind.PAGER } ?: return null
                    val reverse=if (forward) "left" else "right"
                    kotlin.math.abs(card.toLong())+1L+(if (reverse in first.ops) 1L else 0L)
                }
            }
            val fresh=Positions(Gap(move,past,minimum))
            // A second gap may have no absolute sample since the first.
            fresh.boundY=when (move.op) {
                "down" -> (boundY ?: known.keys.maxOrNull()?.toLong())?.plus(1L)
                "up" -> (boundY ?: known.keys.minOrNull()?.toLong())?.minus(1L)
                else -> null
            }
            fresh.count=count
            if (page.pager!=null && !fresh.rememberCard(page)) return null
            return fresh.takeIf { it.remember(page) }
        }

        fun crossesGap(op:String)=when (gap?.move?.op) {
            "right" -> card==0 && op=="left"
            "left" -> card==0 && op=="right"
            // A scroll can cover several rows. There is no reliable inverse step.
            "down" -> op=="up"
            "up" -> op=="down"
            else -> false
        }

        fun turned(sent:Pending, after:BrowsePage106):Boolean {
            val direction=if(sent.move.op=="right") 1 else -1
            card+=direction
            sent.sample?.let { sample ->
                if (sample.revision>after.view.revision || count!=null && count!=sample.count) return false
                val origin=sample.index.toLong()-card
                if (firstIndex!=null && firstIndex!=origin) return false
                firstIndex=origin
                count=sample.count
            }
            return rememberCard(after)
        }

        fun restoreEdge170(before:BrowsePage106,after:BrowsePage106,move:Move60):Boolean {
            if (gap!=null || pages.size!=2 || pages[0]!=after.outline || pages[card]!=before.outline ||
                card!=(if(move.op=="right") 1 else -1) || after.pager?.ops!=listOf(move.op)) return false
            // Rebase the cursor, retaining both outlines and any native index
            // and page count. observe() must confirm this exact edge again.
            card=0
            return rememberCard(after)
        }

        fun rememberCard(page:BrowsePage106):Boolean {
            if (pages.any { (position,outline) -> (position==card)!=(page.outline==outline) }) return false
            pages[card]=page.outline
            val size=count ?: return firstIndex==null
            if (gap!=null && gap.minimumBehind>0L) {
                val direction=gap.move.op
                val extra=if (direction in (page.pager ?: return false).ops) 1L else 0L
                if (gap.minimumBehind+kotlin.math.abs(card.toLong())+extra>=size.toLong()) return false
                firstIndex?.let { base ->
                    val behind=if (direction=="right") base else size-1L-base
                    if (behind<gap.minimumBehind) return false
                }
            }
            val base=firstIndex ?: return true
            return pages.all { (position,outline) ->
                val i=base+position
                val ops=outline.single { it.browse106?.kind==BrowseNode106.Kind.PAGER }.ops
                i in 0L until size.toLong() && ("left" in ops)==(i>0) && ("right" in ops)==(i<size-1)
            }
        }

        fun remember(page:BrowsePage106,scrolled:Boolean=false):Boolean {
            if (gap?.revisits(page)==true) return false
            if (page.list?.role!="ScrollView") return true
            if ("up" !in page.list.ops) offset=0
            // Every strict shift takes at least one pixel. A bound can reject
            // a contradictory sample but never substitutes for an actual offset.
            boundY?.let { previous ->
                val down=gap?.move?.op=="down"
                val bound=if (!scrolled) previous else if (down) previous+1 else previous-1
                val y=offset?.toLong()
                if (down && bound>(y ?: Int.MAX_VALUE.toLong()) ||
                    !down && bound<(y ?: 1L)) return false
                boundY=y ?: bound
            }
            val y=offset ?: return true
            if (known.any { (old,outline) -> (old==y)!=(outline==page.outline) }) return false
            known[y]=page.outline
            return true
        }
    }
    private class Branch(val outline:List<Item60>, val positions:Positions, val webSourceVeto157:Boolean?)
    private var positions=Positions()
    private var pending: Pending? = null
    private val path = ArrayDeque<Branch>()
    private val tried = mutableMapOf<BrowsePage106.Attempt,List<Item60>>()
    // A new decision at a restored list top has the same replay key, but must
    // still count as another dispatch against both budgets.
    private var dispatches=0
    private var actionLimit=if (actions159==null) LEGACY_ATTEMPTS else MAX_ACTIONS159

    private fun hasAction():Boolean {
        actions159?.let { available ->
            // Waiting, replanning and other phases can reduce the live allowance.
            // Rechecking a proposal must neither charge it twice nor refill it.
            val left=available().coerceIn(0,MAX_ACTIONS159)
            actionLimit=minOf(actionLimit,dispatches+left)
        }
        return dispatches<actionLimit
    }

    private companion object {
        const val LEGACY_ATTEMPTS=24
        const val LEGACY_DEPTH=4
        const val MAX_ACTIONS159=80
    }

    private var automaticTabsOnly=true
    val initialObservation get() = !stopped && search176==null && ready==null && pending==null && path.isEmpty() &&
        verifiedMoves==0 && controlsOnly==null
    val field get() = observed?.field ?: Field.BLOCKED
    internal val multipleFields get() = observed?.multipleFields==true
    val depth get() = path.size
    var verifiedMoves = 0
        private set
    var verifiedReturns = 0
        private set
    // Closed reason codes only. No labels or accessibility events leave this check.
    var pagerFailure:String?=null
        private set
    private fun rejectPage(reason:String):Boolean {
        pagerFailure=reason
        return reject()
    }

    private fun reject(): Boolean { stop(); return false }

    // Narrow this route to one empty native field. Keep the public hint
    // locally for equality, never a submitted query or an editor value.
    private class Search176(val source:View60,val live:()->Boolean) { var offered=false }
    private var search176:Search176?=null

    fun observeSearch176(g:Grant61,v:View60,live:()->Boolean):Boolean {
        val previous=observed?.view
        if (!covers(g) || !nativeNavigation || search176!=null || pending!=null || withdrawn!=null ||
            restoration!=null || controlsOnly!=null || !hasAction() ||
            !initialObservation && (previous==null || v.revision<=previous.revision ||
                !Guard60.sameObservationWindow(previous,v)) ||
            !runCatching(live).getOrDefault(false) || BrowsePage106.emptySearch176(g,v)==null) return reject()
        search176=Search176(v.copy(items=v.items.map { it.copy(ops=it.ops.toList()) }),live)
        ready=null
        return true
    }

    fun searchCurrent176(g:Grant61,v:View60?,offer:Boolean):Boolean {
        val bound=search176 ?: return false
        if (!covers(g) || bound.source!=v || !hasAction() || !runCatching(bound.live).getOrDefault(false))
            return reject()
        if (offer) {
            if (bound.offered) return reject()
            bound.offered=true
        }
        return bound.offered
    }

    private fun publicControls(v:View60)=v.copy(items=v.items.map {
        if(it.editable)it.copy(text="",editorHint=null,editorText=null) else it
    })

    fun observeControls(v:View60):Boolean {
        if (grant.network || hybrid149) return reject()
        if (!initialObservation) {
            val sent = pending
            // A standalone range surface cannot prove navigation. A destination
            // needs its own heading and new passive content in entered().
            if (sent == null) {
                if (observed?.view?.items?.any { it.slider!=null } != true) return reject()
            } else if (sent.move.op!="click" || sent.source.visible.singleOrNull { it.id==sent.move.id }
                    ?.browse106?.kind !in setOf(BrowseNode106.Kind.NAVIGATION,BrowseNode106.Kind.ROW,
                        BrowseNode106.Kind.CELL)) return reject()
            if (!Controller106.controlDetail(grant,v)) return reject()
            return observePage(v,true)
        }
        controlsOnly=publicControls(v)
        return true
    }

    // Service-owned phrases only. Neither screen content nor proposed actions
    // are a receipt. Do not retain another copy of a visited page.
    private var lastChange: String? = null
    fun spokenProgress():String? = when {
        stopped -> null
        pending != null -> "Sprawdzam, czy widok się zmienił."
        withdrawn != null && ready === withdrawn -> "Ekran się zmienił. Sprawdzam go ponownie."
        else -> lastChange
    }

    private fun Pending.verifiedChange(): String? = when (move.op) {
        "back" -> "Wróciłam do poprzedniego widoku."
        "left","right" -> "Przeszłam na inną stronę."
        "up","down" -> if (source.webMove175(move)) "Przewinęłam stronę." else "Przewinęłam listę."
        "click" -> when {
            source.switches(move) -> "Zmieniłam widok."
            else -> when (source.visible.singleOrNull { it.id == move.id }?.browse106?.kind) {
                BrowseNode106.Kind.POPUP -> "Otworzyłam menu."
                BrowseNode106.Kind.NAVIGATION -> "Otworzyłam sekcję."
                BrowseNode106.Kind.CELL, BrowseNode106.Kind.ROW -> "Otworzyłam szczegóły."
                else -> null
            }
        }
        else -> null
    }

    fun controlsPage(v:View60)=!stopped && controlsOnly!=null && controlsOnly==publicControls(v)
    fun controlsCurrent(v:View60)=!stopped && (current(v)?.passiveButtons170==false || controlsPage(v))

    fun observe(v:View60)=observePage(v,false)

    private var usedAlternative177=false

    // The operator owns the settled second sample and any fresh frame.
    // Keep the receipt pending until observe() checks that very same sample,
    // including any late scroll events. Never clear tried or refund the step.
    fun alternative177(before:View60,fresh:View60,move:Move60,dispatch:Dispatch60):Boolean {
        val sent=pending ?: return false
        if (stopped || usedAlternative177 || dispatch!=Dispatch60.ACCEPTED || sent.move!=move ||
            sent.source.view!=before || !sent.noProgress177(fresh)) return false
        usedAlternative177=true
        sent.alternativeRevision177=fresh.revision
        return true
    }

    private fun Pending.noProgress177(fresh:View60):Boolean {
        val before=source.view
        if (fresh.revision<before.revision || before.copy(revision=fresh.revision)!=fresh ||
            unmeasuredScroll177 || received && (positions.offset==null || motion?.unchanged(fresh)!=true) ||
            !source.alternativeSurface177(move)) return false
        return !source.webMove175(move) || webLive175()
    }

    private fun observePage(v:View60,controlDetail:Boolean):Boolean {
        if (stopped || search176!=null || controlsOnly!=null || restored166 && !neutral166(v)) return reject()
        val sent = pending
        val page = BrowsePage106.read(grant,v,controlDetail,hybrid149) ?: return if (v.items.any { it.pager105 } ||
            sent?.source?.pager!=null) rejectPage("PAGE") else reject()
        if (sent?.alternativeRevision177!=null) {
            if (sent.alternativeRevision177!=v.revision || !sent.noProgress177(v)) return reject()
            lastChange="Nie potwierdziłam przewinięcia."
            pending=null
            ready=page
            return true
        }
        if (sent!=null && discarded166.isNotEmpty() && page.attempt(sent.move).labels in discarded166) return reject()
        val before = sent?.source ?: ready
        if (before != null) {
            if (sent!=null && before.pager!=null && (!Guard60.sameObservationWindow(before.view,v) ||
                    v.revision<=before.view.revision || before.outline==page.outline)) return rejectPage("STALE")
            // Hands60 marks every WebView as ineligible for local captioning.
            // Account for that change only on a proven entry and its exact
            // return. Keep both original observations intact.
            val clicked=sent?.move?.op=="click"
            val fromWeb=clicked && before.visible.any { it.role.endsWith("WebView",true) }
            val toWeb=clicked && v.items.any { it.role.endsWith("WebView",true) }
            if (fromWeb && toWeb && !hybrid149) return reject()
            // A web tab must stay in the same host. Only switched() can prove
            // the new selection and content, without creating a back receipt.
            val webSwitch=sent!=null && before.webSwitch(sent.move)
            if (webSwitch && (!nativeNavigation || !fromWeb || !toWeb)) return reject()
            val webDetail=hybrid149 && toWeb && !webSwitch
            val leavesWeb=fromWeb && !toWeb && before.view.localOcrVeto && !v.localOcrVeto
            // Never replace missing proof inside the web host with a detached
            // native heading, even when both screens already veto local captions.
            if (webDetail && (!nativeNavigation || sent==null || !page.webDetail157(before,sent.move))) return reject()
            val expectedVeto=when {
                webDetail -> true
                leavesWeb -> false
                sent?.move?.op=="back" -> path.lastOrNull()?.webSourceVeto157
                else -> null
            }
            val source=if (expectedVeto==null) before.view else before.view.copy(localOcrVeto=expectedVeto)
            if (!Guard60.sameObservationWindow(source,v)) return reject()
            if (sent == null) {
                if (before.outline != page.outline) return reject()
            } else {
                if (v.revision <= before.view.revision) return reject()
                if (before.outline == page.outline) {
                    // The controller has settled and re-read the complete window.
                    // An explicit zero shift consumes the attempt without proving
                    // progress. Never infer this for a click, a back or an editor.
                    if (page.field != Field.NONE || positions.offset == null ||
                        sent.motion?.unchanged(v) != true) return reject()
                    lastChange = "Widok się nie zmienił."
                    pending = null
                    ready = page
                    return true
                }
                when {
                    sent.move.op in setOf("left","right") -> {
                        if (sent.invalidPager) return rejectPage("EVENT")
                        before.pageChangeError(sent.move,page)?.let { return rejectPage(it) }
                        if (!positions.turned(sent,page)) return rejectPage("POSITION")
                    }
                    before.webMove175(sent.move) -> {
                        if (!webLive175() || !before.webShift175(sent.move,page,sent.webRevision in (before.view.revision+1)..v.revision)) return reject()
                    }
                    sent.move.op in setOf("up","down") -> {
                        val y=sent.motion?.observedPosition(v)
                        if (sent.received && y==null) return reject()
                        val origin=positions.offset
                        val down=sent.move.op=="down"
                        if (origin!=null && y!=null && (if(down) y<=origin else y>=origin)) return reject()
                        if (y!=null && (y>0)!=("up" in page.list?.ops.orEmpty())) return reject()
                        val distance=if (y!=null && origin!=null) kotlin.math.abs(y-origin) else null
                        if (!before.shifted(sent.move,page,distance!=null,distance)) return reject()
                        if (BuildConfig.BUILD_TYPE=="mobileQa" && origin!=null && y!=null)
                            android.util.Log.i("MilaAndroid","scroll166=bound")
                        positions.offset=y
                    }
                    before.switches(sent.move) -> {
                        if (!before.switched(sent.move,page)) return reject()
                        positions=Positions()
                    }
                    sent.move.op=="click" -> {
                        if (!webDetail && !before.entered(sent.move,page,nativeNavigation) ||
                            path.any { it.outline==page.outline }) return reject()
                        path.addLast(Branch(before.outline,positions,before.view.localOcrVeto.takeIf { webDetail || leavesWeb }))
                        positions=Positions()
                    }
                    sent.move.op=="back" -> {
                        if (path.lastOrNull()?.outline!=page.outline) return reject()
                        positions=path.removeLast().positions
                    }
                    else -> return reject()
                }
            }
        }
        if (page.pager!=null && sent?.source?.pager==null && !positions.rememberCard(page))
            return rejectPage("POSITION")
        if (!positions.remember(page,scrolled=sent?.motion!=null)) return reject()
        if (sent!=null) {
            lastChange = sent.verifiedChange()
            verifiedMoves++
            if (sent.move.op=="back" || (sent.move.op!="click" || sent.source.switches(sent.move)) &&
                page.outline in tried.values) verifiedReturns++
        }
        pending = null
        ready = page
        return true
    }

    private fun current(v:View60)=observed?.takeIf { it.matches(v) && (!restored166 || neutral166(v)) }

    // A withdrawn candidate is provisional until observe() reads the complete
    // replacement again. A receipt, return or later page is not that replacement.
    fun confirmedReplacement(v:View60):Boolean {
        val expected=withdrawn ?: return false
        val confirmed=current(v) ?: return false
        val checked=if (restored166) publicControls(v) else v
        return !stopped && pending==null && confirmed.view==checked && v.revision>=expected.view.revision &&
            Guard60.sameObservationWindow(expected.view,v) && expected.view.items==checked.items
    }

    fun restoredMove170(v:View60,withdrawn:Move60?=null):Move60? {
        val proof=restoration ?: return null
        if (withdrawn!=null && proof.discarded!=withdrawn) return null
        return proof.verified.takeIf { confirmedReplacement(v) }
    }

    fun restoredDown166(v:View60):String? = if (restored166) restoredMove170(v)?.id else null

    // Check actual emptiness before masking. No field value or hint is kept
    // here, and vacant166 never grants focus, search or editing.
    private fun neutral166(v:View60):Boolean {
        val fields=v.items.filter { it.editable }
        if (fields.isEmpty()) return true
        val field=fields.singleOrNull() ?: return false
        val basic=Item60(field.id,field.text,"EditText","editable",field.box,field.ops,
            editable=true,searchField=field.searchField,vacant166=true)
        return (field==basic || field.text.isNotEmpty() &&
            field==basic.copy(emptyEditor=true,editorHint=field.text)) &&
            (field.text.isEmpty() || LocalFrame106.publicText(field.text) && !Visual61.risky(field.text))
    }

    private fun selectedTab(items:List<Item60>)=items.singleOrNull {
        it.role=="Tab" && it.externalTab && it.state.substringAfterLast(' ')=="selected"
    }?.id

    private fun freshTab(past:Collection<List<Item60>>, after:BrowsePage106):Boolean {
        if (!automaticTabsOnly) return false
        fun tabs(items:List<Item60>)=items.filter { it.role=="Tab" }
        fun shape(items:List<Item60>)=tabs(items).map {
            it.copy(state=it.state.removeSuffix("selected").trimEnd(),ops=emptyList())
        }
        val group=shape(after.outline)
        val prior=past.map { selectedTab(it) ?: return false }
        val target=selectedTab(after.outline) ?: return false
        return target !in prior && prior.distinct().size==prior.size && past.all { shape(it)==group }
    }

    private fun restoredCard170(before:BrowsePage106,after:BrowsePage106,move:Move60):Move60? {
        if (!grant.autoTabs || before.field!=Field.NONE || after.field!=Field.NONE) return null
        return when(move.op) {
            "left","right" -> {
                val reverse=Move60(if(move.op=="right") "left" else "right",move.id)
                if (tried[after.attempt(move)]!=after.outline || before.pageChangeError(reverse,after)!=null ||
                    !positions.restoreEdge170(before,after,move)) return null
                move
            }
            "click" -> {
                // A -> B was verified, B -> C was discarded. Only an exact
                // return to A in the same complete native strip is evidence.
                val a=selectedTab(after.outline) ?: return null
                val b=selectedTab(before.outline) ?: return null
                val verified=Move60("click",b)
                if (move.id==a || before.visible.none { it.id==move.id && it.externalTab && it.role=="Tab" } ||
                    !freshTab(listOf(after.outline),before) || tried[after.attempt(verified)]!=after.outline ||
                    after.click(b)!=Decision60.AUTO || before.click(a)!=Decision60.AUTO ||
                    !before.switched(Move60("click",a),after)) return null
                positions=Positions()
                verified
            }
            else -> null
        }
    }

    // A verified change of native tab can precede a run of scrolls. Its
    // earlier screens still veto revisits. Never infer a scroll distance from
    // a different tab, cross a return path or carry a pending click forward.
    private fun compatibleHistory(before:BrowsePage106,move:Move60):Boolean {
        if (tried.keys.all { it.operation==move.op }) return true
        if (move.op!="up" && move.op!="down") return false
        val tabs=tried.entries.takeWhile { it.key.operation=="click" }
        return tabs.isNotEmpty() && tried.keys.drop(tabs.size).all { it.operation==move.op } &&
            freshTab(tabs.map { it.value },before)
    }

    // Provisional baseline only. A changed public frame is not an entry,
    // return or scroll receipt. Preserve every branch and attempted target.
    fun withdrawFrame154(source:View60,fresh:View60,move:Move60):Boolean {
        if (stopped || !hybrid149 || discarded166.size>=2 || pending!=null || controlsOnly!=null ||
            withdrawn!=null && !confirmedReplacement(source) ||
            tried.size!=verifiedMoves || move.op !in setOf("click","up","down","left","right") ||
            fresh.revision<=source.revision || !Guard60.sameObservationWindow(source,fresh)) return false
        val before=current(source) ?: return false
        val item=before.visible.singleOrNull { it.id==move.id } ?: return false
        if (before.view!=source || before.field!=Field.NONE || before.pager!=null || before.webMove175(move) ||
            decision(before,source,move)!=Decision60.AUTO ||
            Guard60.classify(item,move.op,grant,source)==Decision60.DENY ||
            move.op=="click" && !Guard60.distinct(source,item)) return false
        val after=BrowsePage106.read(grant,fresh,hybrid149=true) ?: return false
        val abandoned=before.attempt(move)
        val past=tried+(abandoned to before.outline)
        val labels=after.attempt(move).labels
        if (abandoned.labels in discarded166 || labels in discarded166 ||
            after.field!=Field.NONE || after.pager!=null || after.outline in past.values ||
            path.any { it.outline==after.outline } || past.keys.any { it.labels==labels } ||
            after.visible.any { it.role.endsWith("WebView",true) || Controller106.visualControl149(it) })
            return false
        // A ScrollView offset cannot be transferred across an unobserved shift.
        // Retain prior outlines as vetoes, and require independent directional evidence.
        if (before.list?.role=="ScrollView" || after.list?.role=="ScrollView") {
            if (move.op !in setOf("up","down") || !before.shifted(move,after,positionKnown=false)) return false
            val next=positions.afterGap(move,past,after) ?: return false
            next.entered.addAll(positions.entered)
            positions=next
        }
        discarded166.add(abandoned.labels)
        lastChange=null
        withdrawn=after
        ready=after
        return true
    }

    fun withdrawUnissued(source:View60,fresh:View60,move:Move60):Boolean {
        if (stopped || grant.network || hybrid149 || withdrawn!=null || pending!=null || controlsOnly!=null ||
            path.isNotEmpty() || tried.size!=verifiedMoves || verifiedReturns!=0 ||
            !Owner106.eligible(grant)) return reject()
        val before=current(source) ?: return reject()
        if (!compatibleHistory(before,move)) return reject()
        if (fresh.revision<=source.revision ||
            !Guard60.sameObservationWindow(source,fresh) || decision(before,source,move)!=Decision60.AUTO)
            return reject()
        val after=BrowsePage106.read(grant,fresh) ?: return reject()
        if (after.outline in tried.values) {
            if (verifiedMoves!=1 || dispatches!=1 || (before.visible+after.visible).any {
                    !LocalFrame106.publicText(it.text+" "+it.state) || Visual61.risky(it.text)
                }) return reject()
            val verified=if (move.op=="down") {
                if (grant.autoTabs || before.pager!=null || after.pager!=null || after.list?.ops!=listOf("down") ||
                    tried[after.attempt(move)]!=after.outline || !after.scrollable(move) ||
                    !before.scrollable(Move60("up",move.id)) || !neutral166(source) || !neutral166(fresh) ||
                    // A row can renumber a stationary editor, never its geometry, state or value.
                    source.items.singleOrNull { it.editable }?.copy(id="")!=
                        fresh.items.singleOrNull { it.editable }?.copy(id="")) return reject()
                move
            } else restoredCard170(before,after,move) ?: return reject()
            restoration=Restoration170(verified,move)
            lastChange=null
            withdrawn=after
            ready=after
            return true
        }
        if (before.field!=Field.NONE || before.view!=source) return reject()
        val past=tried+(before.attempt(move) to before.outline)
        val labels=after.attempt(move).labels
        if (after.field!=Field.NONE || after.outline in past.values ||
            past.keys.any { it.labels==labels } ||
            past.keys.map { it.labels }.distinct().size!=past.size ||
            (past.values+listOf(after.outline)).any { outline -> outline.any {
                it.editable || !LocalFrame106.publicText(it.text+" "+it.state) || Visual61.risky(it.text)
            } }) return reject()
        val changed=when (move.op) {
            "left","right" -> before.pageChangeError(move,after)==null
            "up","down" -> before.shifted(move,after,positionKnown=false)
            "click" -> before.switches(move) && before.switched(move,after) &&
                (tried.isEmpty() || freshTab(past.values,after))
            else -> false
        }
        if (!changed) return reject()
        // Start a new root without carrying over the original card or list offset.
        // Only observe() can replace this instance after checking the whole outline.
        positions=if (tried.isEmpty()) Positions() else positions.afterGap(move,past,after) ?: return reject()
        lastChange=null
        withdrawn=after
        ready=after
        return true
    }

    fun decision(v:View60,m:Move60):Decision60 {
        val page = current(v) ?: return Decision60.DENY
        return decision(page,v,m)
    }

    private fun decision(page:BrowsePage106,v:View60,m:Move60):Decision60 {
        if (!grant.allows(m.op) || m != Move60(m.op,m.id)) return Decision60.DENY
        if ((hybrid149 || grant.network) && v.items.any { it.id==m.id && Controller106.visualControl149(it) })
            return Decision60.DENY
        if (m.op == "done") return if (page.readable(m.id) &&
            ScreenReading60.capture(v,m.id) != null) Decision60.AUTO else Decision60.DENY
        if (m.op=="abort" || m.op=="wait") {
            if (m.id.isNotEmpty() || m.op=="wait" && actions159!=null && !hasAction()) return Decision60.DENY
            return Decision60.AUTO
        }
        if (!hasAction()) return Decision60.DENY
        if (restored166) return if (m.op=="down" && m.id==restoredDown166(v) && page.scrollable(m))
            Decision60.AUTO else Decision60.DENY
        if (page.multipleFields && m.op !in setOf("up","down")) return Decision60.DENY
        val attempt = page.attempt(m)
        if (attempt in tried && m!=restoredMove170(v) || positions.crossesGap(m.op)) return Decision60.DENY
        if (m == Move60("back") && path.isNotEmpty()) return Decision60.AUTO
        if (page.pager != null) return if (page.canTurn(m)) Decision60.AUTO else Decision60.DENY
        if (page.webSwitch(m)) return page.click(m.id,nativeNavigation)
        if (page.webMove175(m)) return if (webLive175() && page.webOffer175(m)) Decision60.AUTO else Decision60.DENY
        if (hybrid149 || grant.network) {
            val target=page.visible.singleOrNull { it.id==m.id } ?: return Decision60.DENY
            if (!Controller106.nativeTarget158(v,target) || v.items.any(Controller106::visualControl149) &&
                (!hybrid149 || !Controller106.isolatedTarget159(v,target)))
                return Decision60.DENY
        }
        if (m.op in setOf("up","down") && page.scrollable(m)) return Decision60.AUTO
        if (m.op != "click" || !page.switches(m) &&
            (actions159==null && depth>=LEGACY_DEPTH || attempt.target == null || attempt.target in positions.entered))
            return Decision60.DENY
        val decision=page.click(m.id,nativeNavigation)
        return if (grant.network && !nativeNavigation && decision==Decision60.AUTO) Decision60.ASK else decision
    }

    fun covers(g:Grant61)=g==grant && !stopped

    fun allows(v:View60,m:Move60)=decision(v,m)!=Decision60.DENY

    fun offer(v:View60,available:View60):View60 {
        val page = current(v)
        val empty = v.copy(items=emptyList())
        if (page == null || available.copy(items=v.items)!=v || available.items.size!=v.items.size) return empty
        return v.copy(items=available.items.mapIndexedNotNull { index,item ->
            val original = v.items[index]
            if (item.copy(ops=original.ops)!=original ||
                original.ops.filter { it in item.ops }!=item.ops) return empty
            if (original !in page.visible || (hybrid149 || grant.network) && Controller106.visualControl149(original))
                return@mapIndexedNotNull null
            item.copy(ops=item.ops.filter { decision(page,v,Move60(it,item.id))!=Decision60.DENY })
        })
    }

    fun operations(v:View60,global:Set<String>):Set<String> =
        global.filterTo(linkedSetOf()) { it in setOf("wait","back") && allows(v,Move60(it)) }

    // Only after Android accepted the exact action, including local ASK where required.
    fun accepted(v:View60,m:Move60,sentAt:Long):Boolean {
        val page = current(v) ?: return reject()
        if (sentAt < 0 || decision(page,v,m)==Decision60.DENY ||
            m.op !in setOf("click","back","up","down","left","right"))
            return reject()
        val attempt = page.attempt(m)
        dispatches++
        restoration=null
        tried[attempt]=page.outline
        if (m.op=="click" && page.visible.none { it.id==m.id && it.role=="Tab" && it.externalTab })
            automaticTabsOnly=false
        if (m.op=="click" && !page.switches(m)) positions.entered.add(attempt.target ?: return reject())
        val target=page.list
        val motion=if (m.op in setOf("up","down") && target?.role=="ScrollView")
            Scroll106(page.view,target.box,sentAt,if(m.op=="up") positions.offset ?: Int.MAX_VALUE else null,
                downFrom=positions.offset)
            else null
        pending = Pending(page,m,motion,sentAt)
        if (hybrid149) withdrawn=null
        ready = null
        return true
    }

    fun stop() {
        stopped = true
        search176 = null
        lastChange = null
        withdrawn = null
        restoration=null
        discarded166.clear()
        controlsOnly = null
        positions=Positions()
        pending = null
        ready = null
        tried.clear()
        path.clear()
    }

    internal fun webEvent175(pkg:String,window:Int,revision:Long,at:Long) {
        val sent=pending ?:return
        if (sent.motion==null) sent.unmeasuredScroll177=true
        val source=sent.source.view
        if(sent.source.webMove175(sent.move) && pkg==source.pkg && window==source.window &&
            revision>source.revision && at>=sent.sentAt && at-sent.sentAt<=4_000L)
            sent.webRevision=revision
    }

    fun scroll(event:AccessibilityEvent,revision:Long) {
        if(event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED)
            webEvent175(event.packageName?.toString().orEmpty(),event.windowId,revision,event.eventTime)
        if (pending?.source?.pager!=null) {
            pagerEvent(runCatching {
                require(event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED &&
                    SystemClock.uptimeMillis()-event.eventTime in 0L..4_000L && event.fromIndex==event.toIndex)
                val source=requireNotNull(event.source)
                val pkg=requireNotNull(event.packageName).toString()
                require(source.packageName?.toString()==pkg && source.windowId==event.windowId &&
                    source.className?.toString()=="androidx.viewpager.widget.ViewPager" &&
                    source.isEnabled && source.isVisibleToUser && source.isScrollable)
                val rect=Rect().also { source.getBoundsInScreen(it) }
                PagerSample(pkg,event.windowId,revision,event.eventTime,Box60(rect.left,rect.top,rect.right,rect.bottom),
                    event.toIndex,event.itemCount)
            }.getOrNull())
            return
        }
        if (pending?.motion!=null) scroll(runCatching { Scroll106.sample(event,revision) }.getOrNull())
    }

    internal fun pagerEvent(sample:PagerSample?) {
        val sent=pending ?: return
        val target=sent.source.pager ?: return
        val view=sent.source.view
        val previous=sent.sample
        if (sample==null || sample.pkg!=view.pkg || sample.window!=view.window ||
            Window162.box(view,sample.box)!=target.box ||
            sample.revision<=(previous?.revision ?: view.revision) || sample.at<(previous?.at ?: sent.sentAt) ||
            sample.at-sent.sentAt !in 0L..4_000L || sample.count<2 || sample.index !in 0 until sample.count ||
            previous!=null && (sample.count!=previous.count || sample.index!=previous.index)) sent.invalidPager=true
        sent.sample=sample
    }

    internal fun scroll(sample:Scroll106.Sample?) {
        val sent=pending ?: return
        if (sent.motion==null) {
            sent.unmeasuredScroll177=true
            return
        }
        sent.motion.observe(sample)
        sent.received=true
    }
}
