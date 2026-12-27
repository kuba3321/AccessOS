// Copyright 2026 Google LLC (original ARTEMIS algorithms), Apache-2.0.
// AccessOS changes: Kotlin, one action per snapshot, transient structural history,
// positive evidence only, no generic tool execution. See assets/licenses/ARTEMIS060-NOTICE.txt.
// AccessOS 0.6.1 adds checkpoints, pause and alternate attempts. See ARTEMIS061-NOTICE.txt.
// AccessOS 0.6.2 keeps retry protection across branches and limits context to the live goal.
// AccessOS 0.6.3 adds task-local navigation hints and binds a resumed plan to a new observation.
package pl.accessos

import java.lang.ref.WeakReference

/** One bounded task on the control looper. The caller verifies consent and re-reads
 * the actual window (and pixels for a tap) immediately before dispatch or speech. */
internal class Runtime60(
    private val maxSteps: Int = 18,
    private val maxMs: Long = 150_000,
    private val learning: Learning63 = Learning63.local,
    private val control101: ControlProfile101? = null,
    private val owner106: Boolean = false,
    private val now: () -> Long
) {
    private val maxReplans = control101?.replans ?: 2
    // Fingerprints can veto a retry but can never establish freshness or prove success.
    private data class Page(val pkg: String, val dialog: Boolean, val width: Int, val height: Int, val nodes: List<Int>)
    private data class Anchor(val role: String, val label: Int, val box: Box60)
    private data class Edge(val op: String, val target: String = "", val box: Box60? = null,
                            val anchor: Anchor? = null, val nativeBox: Box60? = null)
    // Keep the screen origin out of Page equality: relocating the window
    // cannot make a previously tried local action eligible for replay.
    private data class RootMove170(val grant: Grant61, val window: Int, val revision: Long, val move: Move60)
    private data class Step(val page: Page, val edge: Edge, val action: String, val window162: Box60?,
                            val rootMove: RootMove170? = null, val fromRestoredRoot: Boolean = false,
                            val acceptedNavigation: Boolean = false, val replacedBeforeDispatch: Boolean = false,
                            val receivedNavigation: Boolean = false, val imageNavigation169: Boolean = false,
                            val noProgress177: Boolean = false)
    private data class Proposal(val window: Int, val revision: Long, val move: Move60)

    private var proposal: Proposal? = null
    private var via: Way63? = null
    private var route = Route63()
    private var postponedRoute: Route63? = null
    private var routeHint: String? = null
    private var offeredGrant: Grant61? = null
    private var localOffer: ((Move60)->Boolean)? = null

    // Text-only OWNER search. Keep the exact write only until Hands60 takes
    // the reservation. A receipt can never authorise another initial write.
    private sealed interface Search176
    private class Query176(val source: View60, val grant: Grant61, val id: String, val goal: String,
                           val prior: SearchResult152?, val live: () -> Boolean) : Search176
    private class Reserved176(val query: Query176, val move: Move60) : Search176
    private class Sent176(val grant: Grant61, val window: View60, val result: SearchResult152,
                          val corrected: Boolean, val goal:String) : Search176
    private class Rows176(val sent: Sent176, val live: () -> Boolean) : Search176
    private object Retired176 : Search176
    private var search176: Search176? = null

    private fun searchLive176(live: () -> Boolean): Boolean {
        if (active() && runCatching(live).getOrDefault(false) && active()) return true
        search176 = Retired176
        return false
    }

    fun offerSearch176(view: View60, goal: String, prior: SearchResult152? = null, live: () -> Boolean): Boolean {
        val grant = offeredGrant ?: return false
        if (!owner106 || control101 == null || !active() || offered != view || visual || frame154 != null ||
            goal.isBlank() || goal.length > 500 || !LocalFrame106.publicText(goal) ||
            localOffer != null || gesture127 != null || replacement154 != null || restoredChoice170 != null ||
            offeredAlternatives.isNotEmpty() || independent || resumedOffer || proposal != null ||
            view.dialog || view.omitted161.isNotEmpty() || view.proof173 != null || attempts.size + 1 >= maxSteps)
            return false
        if (prior == null) {
            if (search176 != null || attempts.any { !it.receivedNavigation &&
                    !it.replacedBeforeDispatch && it.edge.op != "wait" }) return false
        } else {
            val rows = search176 as? Rows176 ?: return false
            if (rows.sent.corrected || rows.sent.goal != goal || rows.sent.result !== prior ||
                !searchLive176(rows.live) ||
                !prior.current(grant,view)) return false
        }
        val field = view.items.singleOrNull { it.nativeSearch152 } ?: return false
        if (!searchLive176(live) || !Search152.offer(grant,view,field,grant.network,prior)) return false
        val source = view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
        search176 = Query176(source,grant,field.id,goal,prior,live)
        return true
    }

    // Invoked exactly once by the actuator's final native search check.
    fun dispatchSearch176(view: View60, move: Move60, result: SearchResult152): Boolean {
        val reservation = search176 as? Reserved176 ?: return false
        val query = reservation.query
        search176 = Retired176
        if (view != query.source || move != reservation.move || proposal != Proposal(view.window,view.revision,move.copy(value="")) ||
            !result.matches176(view,move) || !searchLive176(query.live) ||
            query.prior != null && !result.dispatch176(query.grant,view,move)) return false
        search176 = Sent176(query.grant,view.copy(items=emptyList()),result,query.prior != null,query.goal)
        return true
    }

    fun resultSearch176(view: View60, result: SearchResult152, live: () -> Boolean): Boolean {
        val sent = search176 as? Sent176 ?: return false
        if (offered != view || offeredGrant != sent.grant || sent.result !== result ||
            !searchLive176(live) || !result.current(sent.grant,view)) {
            search176=Retired176
            return false
        }
        search176 = Rows176(sent,live)
        return true
    }

    private fun searchEdge176(view: View60, move: Move60): Edge? {
        if (move == Move60("abort")) return Edge("abort")
        val state = search176
        val permitted = when (state) {
            is Query176 -> move.id == state.id && view == state.source && searchLive176(state.live) &&
                Search152.permits(state.grant,view,move,state.goal,state.grant.network,state.prior)
            is Rows176 -> move == Move60("done",move.id) && searchLive176(state.live) &&
                state.sent.result.citable(state.sent.grant,view,move.id)
            else -> false
        }
        return if (permitted) Edge(move.op,move.id) else null
    }

    // Bound to the complete first public surface and its sole requested image.
    // NAV itself never gains a visual capability. The local controller still
    // has to approve the exact gesture after seeing a fresh frame.
    private var gesture127: (() -> Boolean)? = null

    fun offerGesture127(view: View60, live: () -> Boolean): Boolean {
        val grant = offeredGrant ?: return false
        if (!active() || view.omitted161.isNotEmpty() || control101 == null || maxSteps < 3 || attempts.isNotEmpty() ||
            visual || offered != view || gesture127 != null || !OwnerSurface133.eligible(grant,view) ||
            !allows(view, Move60("vision")) || !live()) return false
        val source = view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
        gesture127 = {
            offeredGrant == grant && offered == source && attempts.size == 1 &&
                attempts.single().action == "vision" && live()
        }
        return true
    }

    private var visualGrant127: Grant61? = null
    private fun gesturePermitted(op: String, move: Move60? = null): Boolean {
        if (offeredGrant != visualGrant127) return false
        val grant = offeredGrant ?: return true
        if (grant.allows(op)) return true
        if (!visual || gesture127?.invoke() != true) {
            gesture127 = null
            return false
        }
        return move == null || OwnerSurface133.permits(grant,offered ?: return false,move)
    }

    fun offerLocal106(access:Access96,view:View60,goal:String,
                      ownerImageRequest:(()->Boolean)?=null,allowed:()->Boolean):Boolean {
        val grant=offeredGrant ?:return false
        if(!active() || search176!=null || view.omitted161.isNotEmpty() || visual || offered!=view || localOffer!=null ||
            !LocalVision104.offer(access,view,grant,goal,allowed)) return false
        val askImage=view.items.size<=1 && control101!=null && ImageGate104.eligible(access,grant,view) &&
            (access==Access96.DEV && grant.mode==Access61.VISUAL ||
                access==Access96.OWNER && OwnerProtocol106.active(ownerImageRequest))
        localOffer={move-> allowed() && (LocalVision104.accepts(view,goal,move) ||
            LocalVision104.passiveLabel(view,move) ||
            askImage && move==Move60("vision") &&
                (access==Access96.DEV || OwnerProtocol106.active(ownerImageRequest)))}
        return true
    }

    private val start = now()
    private var stopped = false
    private var paused = false
    private var resuming = false
    private var resumedOffer = false
    private var checkpointHint: String? = null
    private var replans = 0
    private val attempts = mutableListOf<Step>()
    private val trail = ArrayDeque<String>()
    private var offered: View60? = null
    private var offeredAlternatives: Set<String> = emptySet()
    private var independent = false
    private var requested: View60? = null
    private var visual = false
    // Keep no pixels or editor values. A legacy vision request is not a hybrid offer.
    private class Frame154(val stamp:String, val visible:Set<String>, val live:()->Boolean, val mask161:Mask62?,
                           val capturedAt:Long, var pixels174: Pixels174?, var web175: Web175?)
    private class Web175(val source: View60, val host: Item60, photo: Photo60) {
        val image = WeakReference(photo)
        var directions: Set<Move60> = emptySet()
        var permitted: ((Move60) -> Boolean)? = null
    }
    private class Pixels174(val source: View60, photo: Photo60) {
        val image = WeakReference(photo)
        var live: (() -> Boolean)? = null
        var advertised = false
        var proposed: Move60? = null
    }
    private var frame154:Frame154?=null
    // Keep only the window envelope, grant and capture time. No pixels, nodes or
    // previous consent callback can carry over into the resumed decision.
    private class ResumeImage169(val window: View60, val grant: Grant61, val capturedAt: Long) {
        var release: (() -> Unit)? = null
    }
    private var resumeImage169: ResumeImage169? = null
    // A wait spends its decision before the pause can arrive. Keep only the
    // window envelope until the next observation, including the capture time
    // for a hybrid wait or an explicitly bound same-window follow-up read.
    private class OwnerWindow178(val window: View60, val grant: Grant61, val capturedAt: Long?)
    private var ownerWindow178: OwnerWindow178? = null
    private var replacement154:Browse106?=null
    // Retained only from a vertical navigation reservation to its next
    // observation. No pixels, editor state or authority survive the step.
    private class Scroll177(val grant: Grant61, val source: View60, val move: Move60, val capturedAt: Long?) {
        var fresh: View60? = null
    }
    private var scroll177: Scroll177? = null
    private var changedStrategy177 = false
    // At most two unissued hybrid steps per task. Keep only the local stamps
    // until STOP so even a changed tree cannot reintroduce the first frame.
    private val withdrawnFrames154=mutableSetOf<String>()
    private var restoredChoice170: Pair<Browse106,Move60>? = null
    private var liveTab:String?=null
    private var transition:Pair<String,String>?=null
    private var reverseId:String?=null

    private fun withinDeadline() = !stopped && now() - start in 0L until maxMs
    private fun observing() = !paused && withinDeadline()
    private fun active() = observing() && resumeImage169 == null &&
        scroll177?.let { it.fresh != null && it.capturedAt != null } != true
    private fun View60.tree() = copy(items = items.filterNot { it.id.startsWith("o") })
    private fun View60.page() = Page(pkg, dialog, width, height, tree().items.map {
        val clock = it.ops.isEmpty() && (it.role == "TextClock" || it.role == "Chronometer")
        if (clock) it.copy(text = "").hashCode() else it.hashCode()
    })

    fun observe(view: View60, grant: Grant61? = null): Boolean {
        if (!observing() || attempts.size >= maxSteps || offered != null) return false
        ownerWindow178?.let { saved ->
            if (resuming && (grant != saved.grant || view.dialog || !Guard60.sameObservationWindow(saved.window,view) ||
                    !Privacy91.windowAllowed(saved.grant.pkg,view))) {
                stop()
                return false
            }
        }
        ownerWindow178 = null
        val alternative = scroll177?.takeIf { it.fresh != null }
        if (alternative == null) scroll177 = null
        else if (view != alternative.fresh || grant != alternative.grant) {
            stop()
            return false
        }
        search176?.let { state ->
            if (state !is Sent176 || proposal != null || grant != state.grant || view.revision <= state.window.revision ||
                !Guard60.sameObservationWindow(state.window,view) || view.omitted161.isNotEmpty() || view.proof173 != null) {
                stop()
                return false
            }
        }
        resumeImage169?.let { saved ->
            if (!resuming || grant != saved.grant || !Guard60.sameObservationWindow(saved.window, view) ||
                !ImageGate104.eligible(Access96.OWNER, saved.grant, view, hybrid149 = true)) {
                stop()
                return false
            }
        }
        if (grant != null && grant.pkg != view.pkg) return false
        // A partial traversal is never a page in the route. It cannot confirm
        // an earlier action, restore a checkpoint or supply a transition hint.
        if (view.omitted161.isNotEmpty()) {
            if (grant==null || !view.localOcrVeto || view.items.isNotEmpty() ||
                attempts.isNotEmpty() || resuming || requested!=null ||
                !ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true)) return false
            offered=view.copy(omitted161=view.omitted161.toList())
            offeredGrant=grant
            return true
        }
        val prior = attempts.lastOrNull()
        val moved = prior!=null && prior.page.pkg==view.pkg && prior.window162!=view.window162
        if (moved) {
            // A new independent goal may start elsewhere. A moved surface
            // cannot be the receipt or learned destination of a pending action.
            if (prior?.edge?.op !in independentSteps162) {
                stop()
                return false
            }
            route=Route63()
            via=null
        }
        resumedOffer = resuming
        resuming = false
        val page = view.page()
        visual = requested == view.tree()
        requested = null
        offered = view
        offeredGrant = grant
        val first = attempts.indexOfFirst { it.page == page && it.window162==view.window162 }
        val step = attempts.size + 1
        val link = via.takeIf { !resumedOffer && attempts.lastOrNull()?.page?.pkg == view.pkg }
        route.arrive(if (first < 0) step else first + 1, step, link)
        proposal = null
        via = null
        val selected=Navigation61.selected(view)
        liveTab=selected?.let { it.id+" "+it.text.take(48) }
        // One observation before immediately undoing a verified tab change.
        // Match names, not recycled Android indices. A deliberate wait releases the edge.
        reverseId=transition?.let { (from,to) ->
            if(selected?.text==to) view.items.singleOrNull { (it.verifiedTab || it.externalTab) && it.text==from }?.id else null
        }
        transition=null
        // ARTEMIS Operator's recent match and historical-state hint. Compare trees,
        // never claim that a screenshot or the result of an operation was verified.
        if (prior==null || moved) return true
        val match = attempts.indexOfLast { it.page == page && it.window162==view.window162 }
        val effect = when {
            alternative != null -> "bez postępu po przewinięciu. Nie powtarzaj tego ruchu"
            prior.edge.op=="wait" && prior.page==page -> "po oczekiwaniu nadal ten sam widok. Oceń dostępne dane"
            prior.page == page -> "bez zmiany drzewa"
            prior.fromRestoredRoot && prior.receivedNavigation && match==1 &&
                attempts[match].replacedBeforeDispatch ->
                "odzyskano widok sprzed zakłócenia. Poprzedniej decyzji z tego widoku nie wysłano"
            match >= 0 -> "powrót do widoku z kroku ${match + 1}"
            else -> "zmiana widoku"
        }
        // ARTEMIS Flash ScrubEdgeCompressor (context_compressor.py), text depth 1.
        // Freeze each past transition once. Only the live observation has UI indices.
        val source = if (prior.page.pkg == page.pkg) "ta sama aplikacja" else "zmiana aplikacji"
        val operation = when (prior.edge.op) {
            "stale" -> "nie wykonano ${prior.action}, widok zmieniony. Sprawdź bieżący stan przed wyborem innej drogi"
            "split" -> "brakuje informacji. Sprawdź tylko podcel pomocniczy, potem wróć do celu"
            "replan" -> "odrzucono powtórkę ${prior.action}, wybierz inny krok"
            "pause" -> "pauza, odczytaj ponownie"
            "defer" -> "odłożono podcel, teraz niezależny odczyt"
            "done", "read_image" -> "odczyt ${prior.action}"
            else -> "próba ${prior.action}"
        }
        val alternate = when (prior.edge.op) {
            "pause", "done", "read_image", "replan", "vision", "defer", "stale", "split" -> ""
            else -> if (match >= 0 && !(prior.fromRestoredRoot && prior.receivedNavigation && match == 1))
                ". Sprawdź odczyt lub wybierz inną drogę." else ""
        }
        if (trail.size == 8) trail.removeFirst()
        trail.addLast("${attempts.size}. $source, $operation — $effect$alternate".take(160))
        return true
    }

    // A fresh hybrid frame augments the existing observation. It never makes a
    // visual gesture legal or charges a second, fabricated "vision" action.
    fun attachFrame149(view: View60, grant: Grant61, frame: Photo60, live: () -> Boolean): Boolean {
        val saved = resumeImage169
        scroll177?.let { scroll ->
            val previous = scroll.capturedAt ?: return false
            if (scroll.fresh != view || scroll.grant != grant || frame.capturedAt <= previous ||
                frame.blocked63.isNotEmpty()) return false
        }
        if (!observing() || offered != view || offeredGrant != grant || visual || localOffer != null ||
            search176 != null || owner106 && view.items.any {
                it.nativeSearch152 || it.editable || it.editorText != null || "set_text" in it.ops
            } ||
            saved != null && frame.capturedAt <= saved.capturedAt ||
            view.dialog || frame.view != view || !frame.intact() || !Pixel63.valid(frame) || !live() ||
            !observing() || resumeImage169 !== saved || offered != view || visual) return false
        val mask=if (view.omitted161.isEmpty()) null else {
            if (view.proof173 != null && (!Partial161.verified173(view) || frame.blocked63!=view.omitted161)) return false
            if (frame.blocked63.take(view.omitted161.size)!=view.omitted161) return false
            Mask62.plan(view)?.withPixels(frame.blocked63) ?: return false
        }
        val candidate = if (control101 != null && maxSteps >= 2 && attempts.isEmpty() && !resumedOffer &&
            checkpointHint == null && saved == null && gesture127 == null && frame.blocked63.isEmpty() && view.omitted161.isEmpty() &&
            view.proof173 == null && OwnerSurface133.eligible174(grant, view))
            Pixels174(view.copy(items = view.items.map { it.copy(ops = it.ops.toList()) }, omitted161 = emptyList()), frame) else null
        val visible = Pixel63.exposed(frame).mapTo(mutableSetOf()) { it.id }
        val web = if (owner106 && control101 != null && grant.mode == Access61.NAV && attempts.size + 1 < maxSteps &&
            view.omitted161.isEmpty() && view.proof173 == null && frame.blocked63.isEmpty()) {
            view.items.singleOrNull { it.role == "WebView" }?.takeIf {
                it.id in visible && WebScroll175.target(view,it)
            }?.let { host ->
                val source = view.copy(items = view.items.map { it.copy(ops = it.ops.toList()) })
                Web175(source,host.copy(ops = host.ops.toList()),frame)
            }
        } else null
        frame154=Frame154(frame.stamp,visible,live,mask,frame.capturedAt,candidate,web)
        scroll177 = null
        visual = true
        resumeImage169 = null
        saved?.release?.invoke()
        return true
    }

    // A public picture alone grants no scrolling. Freeze the directions on
    // this host and recheck the same route and authority until reservation.
    fun offerWebScroll175(view: View60, browse: Browse106, live: () -> Boolean): Boolean {
        val frame = frame154 ?: return false
        val web = frame.web175 ?: return false
        val grant = offeredGrant ?: return false
        if (web.permitted != null || view != web.source || !browse.hybrid149 || !browse.covers(grant) ||
            !active() || replacement154 != null) return false
        val page = view.page()
        val directions = web.host.ops.map { Move60(it,web.host.id) }.filterTo(mutableSetOf()) { move ->
            (move.op == "up" || move.op == "down") && WebScroll175.permits(view,move) &&
                attempts.none { it.matches(page,web.host.edge(move.op)) } &&
                runCatching { browse.decision(view,move) == Decision60.AUTO }.getOrDefault(false)
        }
        web.directions = directions
        web.permitted = { move ->
            live() && browse.covers(grant) && browse.decision(view,move) == Decision60.AUTO
        }
        return directions.any { permitsWeb175(view,it) }
    }

    private fun webTarget175(view: View60, item: Item60, move: Move60): Boolean {
        if (!owner106 && frame154 == null) return true
        if (!item.role.endsWith("WebView",true)) {
            // A virtual scroll container is not the host. Native lists
            // outside it still use their ordinary, independent policy.
            return move.op != "up" && move.op != "down" || Controller106.nativeTarget158(view,item)
        }
        return permitsWeb175(view,move)
    }

    private fun permitsWeb175(view: View60, move: Move60): Boolean {
        val frame = frame154 ?: return false
        val web = frame.web175 ?: return false
        val permitted = web.permitted ?: return false
        if (move !in web.directions) return false
        val photo = web.image.get()
        if (active() && offered == view && view == web.source && photo != null && photo.view == view &&
            photo.blocked63.isEmpty() && photo.intact() && replacement154 == null &&
            runCatching { frame.live() && permitted(move) }.getOrDefault(false) &&
            active() && frame154 === frame && frame.web175 === web) return true
        frame.web175 = null
        return false
    }

    // The controller supplies the live, unplanned OWNER scope. The frame
    // grants no gesture by itself. A failed check retires this offer.
    fun offerPixels174(view: View60, live: () -> Boolean): Boolean {
        val candidate = frame154?.pixels174 ?: return false
        if (candidate.live != null) return false
        candidate.live = live
        return currentPixels174(view) != null
    }

    private fun currentPixels174(view: View60): Pixels174? {
        val frame = frame154 ?: return null
        val candidate = frame.pixels174 ?: return null
        val live = candidate.live ?: return null
        val photo = candidate.image.get()
        if (active() && offered == view && candidate.source == view && visual && attempts.isEmpty() &&
            offeredAlternatives.isEmpty() && replacement154 == null && proposal == null &&
            runCatching { frame.live() && live() }.getOrDefault(false) && active() &&
            frame154 === frame && frame.pixels174 === candidate && photo != null && photo.view == candidate.source &&
            photo.blocked63.isEmpty() && photo.intact()) return candidate
        frame.pixels174 = null
        return null
    }

    private fun proposal174(view: View60, move: Move60): Boolean {
        val candidate = currentPixels174(view) ?: return false
        val grant = offeredGrant ?: return false
        val box = move.box ?: return false
        if (!candidate.advertised || !Ground60.unmapped(view, box) ||
            !OwnerSurface133.permits174(grant, view, move)) return false
        val previous = candidate.proposed
        if (previous != null && previous != move &&
            !(move.op == "drag_slider" && previous == move.copy(track = null))) return false
        candidate.proposed = move
        return true
    }

    // Only after the controller's question, local confirmation and a fresh
    // pixel match. A slider's measured track is the sole local enrichment.
    fun commitPixels174(view: View60, move: Move60): Boolean {
        val frame = frame154 ?: return false
        val accepted = frame.pixels174?.proposed != null && move.op in OwnerProtocol106.PIXELS174 &&
            (move.op != "drag_slider" || move.track?.profile != null && Shape63.stroke(view, move) != null) &&
            proposal174(view, move)
        frame.pixels174 = null
        if (accepted) stop()
        return accepted
    }

    // Only BEFORE sent(). No receipt, milestone or automatic replay. A different
    // confirmed frame must precede the next model choice on the same route.
    fun withdrawFrame154(v:View60,fresh:View60,m:Move60,remaining:Int,browse:Browse106):Boolean {
        val limits=control101 ?: return false
        val grant=offeredGrant ?: return false
        val frame=frame154 ?: return false
        if (!active() || !visual || offered!=v || proposal!=null || resumedOffer || requested!=null ||
            localOffer!=null || replacement154!=null || withdrawnFrames154.size>=2 ||
            frame.stamp in withdrawnFrames154 || !browse.hybrid149 || !browse.covers(grant) ||
            remaining !in 1..limits.goals || attempts.size+1+remaining>minOf(maxSteps,limits.steps) ||
            replans>=maxReplans || m.op !in nodeMotions || m!=Move60(m.op,m.id) ||
            m.id !in frame.visible || !allows(v,m)) return false
        if (fresh.revision<=v.revision || !Guard60.sameObservationWindow(v,fresh) ||
            !ImageGate104.eligible(Access96.OWNER,grant,fresh,hybrid149=true) ||
            Planning104.settled(v,fresh) ||
            Controller106.decision(grant,v,m,browse,edit=false)!=Decision60.AUTO) return false
        val page=fresh.page()
        if (page==v.page() || attempts.any { it.page==page ||
                !it.receivedNavigation && it.edge.op !in readOnlySteps } ||
            !frame.live() || !active() || !browse.withdrawFrame154(v,fresh,m)) return false
        replacement154=browse
        withdrawnFrames154.add(frame.stamp)
        consume(v,Edge("stale"),m.op)
        replans++
        return true
    }

    fun allows(view: View60, move: Move60): Boolean {
        if (frame154 != null && move.op in OwnerProtocol106.PIXELS174) return proposal174(view, move)
        return allowedEdge(view,move) != null
    }

    private fun allowedEdge(view: View60, move: Move60): Edge? {
        if (!active() || offered != view || replacement154!=null) return null
        val edge = resolve(view, move) ?: return null
        if (edge.op=="click" && edge.target==reverseId) return null
        if (edge.op in terminal) return edge
        // As in the bounded Flash loop, reserve a final turn for the report.
        if (attempts.size + 1 >= maxSteps) return null
        if (edge.op == "vision") return edge.takeIf {
            !visual && attempts.lastOrNull()?.edge?.op != "vision" &&
                (control101==null || attempts.none { it.edge.op=="vision" })
        }
        val page = view.page()
        val count = attempts.count { it.matches(page, edge) }
        if (count == 1 && renewedChoice(view, move, edge)) return edge
        return edge.takeIf { count < if (edge.op == "wait") 2 else 1 }
    }

    // A changed focus or an extra label may renumber a control. Its local signature
    // can block a second dispatch, never authorize one or count as evidence.
    private fun Item60.edge(op: String): Edge {
        val action = if (op == "toggle") "click" else op
        val anchor = if (!verifiedTab && !externalTab && (action == "click" || action == "long"))
            Anchor(role, text.hashCode(), box) else null
        val target = box.takeIf { action == "click" || action == "progress" }
        return Edge(action, id, anchor = anchor, nativeBox = target)
    }

    private fun Step.matches(here: Page, next: Edge): Boolean {
        if (page.pkg != here.pkg) return false
        if (page == here && edge.repeats(next)) return true
        if (edge.op == next.op && next.anchor != null && edge.anchor == next.anchor) return true
        // A gesture can expose a newly indexed native control, or remove its
        // label. Geometry can veto a retry, never prove the gesture's effect.
        val sameAction = when (edge.op) {
            "tap" -> next.op == "tap" || next.op == "click"
            "drag_slider" -> next.op == "drag_slider" || next.op == "progress"
            // The same tree may also contain a different, clickable parent.
            // Only fall back to geometry when the icon has been reindexed.
            "click" -> next.op == "tap" || (action == "tap" && next.op == "click" && page != here)
            "progress" -> next.op == "drag_slider"
            else -> false
        }
        if (!sameAction) return false
        val before = edge.box ?: edge.nativeBox ?: return false
        val after = next.box ?: next.nativeBox ?: return false
        return before.coversCenter(after) || after.coversCenter(before)
    }

    private fun Edge.repeats(other: Edge): Boolean {
        if (box == null || other.box == null) return this == other
        return op == other.op && (box.coversCenter(other.box) || other.box.coversCenter(box))
    }

    private fun Box60.coversCenter(other: Box60): Boolean =
        other.left + (other.right - other.left) / 2 in left until right &&
            other.top + (other.bottom - other.top) / 2 in top until bottom

    /** Marks an attempt even when the device did not acknowledge a change. */
    fun sent(view: View60, move: Move60) {
        reserve175(view, move)
    }

    fun reserve175(view: View60, move: Move60): Boolean {
        // Only commitPixels174 can return authorisation. An attempted send
        // is terminal even when no actuator acknowledgement follows.
        if (frame154 != null && move.op in OwnerProtocol106.PIXELS174) {
            if (proposal174(view,move)) stop()
            return false
        }
        val edge = allowedEdge(view,move) ?: return false
        if (move.op in terminal) {
            stop()
            return true
        }
        (search176 as? Query176)?.let { search176 = Reserved176(it,move) }
        consume(view, edge, move.op, move)
        proposal = Proposal(view.window, view.revision, move.copy(value = ""))
        return true
    }

    /** Receipt for the just-issued proposal. The NEXT observation supplies the destination. */
    fun accepted(view: View60, move: Move60) {
        val ticket = proposal ?: return
        search176?.let { if (it !is Sent176 || !it.result.matches176(view,move)) return }
        if (!active() || view.omitted161.isNotEmpty() || offered != null ||
            ticket.window != view.window || ticket.revision != view.revision) return
        val step = attempts.lastOrNull() ?: return
        // A grounded visual tap can reach the actuator as a native click on just that node.
        val nativeTap = step.action == "tap" && step.edge.op == "click" && move == Move60("click", step.edge.target)
        if (step.window162!=view.window162 || step.page != view.page() ||
            !nativeTap && ticket.move != move.copy(value = "")) return
        proposal = null
        // observe() clears the proposal even without a receipt. Keep the distinction
        // in the bounded history, without treating acceptance as proof of effect.
        if (step.action == move.op && (move.op in nodeMotions || move.op=="back"))
            attempts[attempts.lastIndex] = step.copy(receivedNavigation=true,
                acceptedNavigation=move.op!="click" || view.items.singleOrNull { it.id == move.id }?.verifiedTab == true)
        if (move.op == "toggle") return
        val motion = motions[step.edge.op] ?: return
        via = Way63(motion, view.items.indexOfFirst { it.id == step.edge.target })
    }

    private fun scrollCandidate177(view: View60, move: Move60?): Scroll177? {
        val grant = offeredGrant ?: return null
        if (!owner106 || control101 == null || changedStrategy177 || replans >= maxReplans ||
            move == null || move.op !in setOf("up","down") || move != Move60(move.op,move.id) ||
            grant.mode != Access61.NAV || grant.assisted95 || visual != (frame154 != null) ||
            localOffer != null || search176 != null || restoredChoice170 != null ||
            view.dialog || view.omitted161.isNotEmpty() || view.proof173 != null ||
            view.items.any { it.editable || it.editorText != null || it.editorHint != null ||
                it.searchField || it.emptyEditor || it.nativeSearch152 ||
                "set_text" in it.ops || Controller106.visualControl149(it) } ||
            Disclosure62.restricted(view).isNotEmpty()) return null
        val host = view.items.singleOrNull { it.id == move.id } ?: return null
        if (host.role !in scrollRoles177 || Guard60.classify(host,move.op,grant,view) != Decision60.AUTO ||
            frame154?.let { host.id !in it.visible } == true) return null
        return Scroll177(grant,view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) }),move,frame154?.capturedAt)
    }

    // The controller has settled and read the complete view again. Only
    // Browse106 can rule out conflicting motion evidence. Keep the original
    // edge as a replay veto, never turn this into a wait or a successful link.
    fun alternative177(before: View60, fresh: View60, move: Move60, dispatch: Dispatch60,
                       remaining: Int, browse: Browse106): Boolean {
        val limits = control101 ?: return false
        val scroll = scroll177 ?: return false
        val last = attempts.lastOrNull() ?: return false
        if (!active() || dispatch != Dispatch60.ACCEPTED || proposal != null || offered != null ||
            changedStrategy177 || scroll.fresh != null || replans >= maxReplans ||
            remaining !in 1..limits.goals || attempts.size + remaining > minOf(maxSteps,limits.steps) ||
            before != scroll.source || move != scroll.move || !last.receivedNavigation || !last.acceptedNavigation ||
            last.edge != Edge(move.op,move.id) || last.action != move.op || last.page != before.page() ||
            attempts.any { !it.receivedNavigation && it.edge.op !in readOnlySteps && it.edge.op != "read_image" } ||
            !browse.covers(scroll.grant) || browse.hybrid149 != (scroll.capturedAt != null) ||
            !Guard60.sameObservationWindow(before,fresh) || before.items != fresh.items ||
            !browse.alternative177(before,fresh,move,dispatch)) return false
        scroll.fresh = scroll.source.copy(revision=fresh.revision)
        changedStrategy177 = true
        replans++
        via = null
        attempts[attempts.lastIndex] = last.copy(rootMove=null,acceptedNavigation=false,noProgress177=true)
        return true
    }

    private fun consume(view: View60, edge: Edge, action: String, move: Move60? = null) {
        scroll177 = if (edge.op == move?.op) scrollCandidate177(view,move) else null
        ownerWindow178 = if (owner106 && (edge.op !in independentSteps162 ||
                edge.op == "read_image" && frame154 != null)) offeredGrant?.let {
            OwnerWindow178(view.copy(items=emptyList()),it,frame154?.capturedAt)
        } else null
        if (edge.op=="click") {
            val from=Navigation61.selected(view)
            val to=view.items.singleOrNull { (it.verifiedTab || it.externalTab) && it.id==edge.target }
            if(from!=null && to!=null && from.text!=to.text)transition=from.text to to.text
        }
        visualGrant127 = if (edge.op == "vision") offeredGrant else null
        if (edge.op != "vision") gesture127 = null
        val grant = offeredGrant
        val root = if (attempts.size < 2 && control101 != null && grant != null && !grant.network &&
            !grant.assisted95 && !visual && !resumedOffer && localOffer == null && move != null &&
            rootCandidate(view, grant, move)) RootMove170(grant, view.window, view.revision, move) else null
        attempts.add(Step(view.page(), edge, action,view.window162, root,
            fromRestoredRoot = move != null && restoredChoice170?.second == move && edge.op == move.op,
            imageNavigation169 = frame154 != null && (edge.op in nodeMotions || edge.op == "back")))
        restoredChoice170 = null
        requested = if (edge.op == "vision") view.tree() else null
        offered = null
        offeredGrant = null
        localOffer = null
        frame154=null
        routeHint = null
        resumedOffer = false
        checkpointHint = null
        offeredAlternatives = emptySet()
        liveTab = null
        visual = false
    }

    // Operator.resolve_target_element: disjoint targets by observed ID or visual box.
    private fun resolve(view: View60, move: Move60): Edge? {
        val (op, id, value, box) = move
        if (search176 != null) return searchEdge176(view,move)
        if (owner106 && offeredGrant?.network == true && op == "set_text") return null
        if (view.omitted161.isNotEmpty()) {
            if (move==Move60("abort")) return Edge(op)
            val frame=frame154 ?: return null
            if (op!="read_image" || box==null || move!=Move60(op,value=value,box=box) ||
                (frame.mask161?.clear(box)!=true && !Ground60.citation173(view,box)) || !frame.live()) return null
        }
        if(op=="read_local")return if(localOffer?.invoke(move)==true) Edge(op,id) else null
        if(localOffer!=null && op!="abort" && localOffer?.invoke(move)!=true)return null
        val swipe = op in setOf("swipe_left", "swipe_right", "swipe_up", "swipe_down")
        if (op == "tap" || op == "read_image" || op == "read_chart" || op == "drag_slider" || swipe) {
            if (!visual || view.dialog || box == null || id.isNotEmpty()) return null
            if ((op == "tap" || op == "drag_slider" || swipe) && !gesturePermitted(op,move)) return null
            if (box.left < 0 || box.top < 0 || box.left >= box.right || box.top >= box.bottom ||
                box.right > view.width || box.bottom > view.height) return null
            val hybridRead = frame154!=null && (op=="read_image" || op=="read_chart")
            if (value.length > 180 || value.any { it.isISOControl() } ||
                Guard60.privateText(value) && !(hybridRead && PublicNumbers149.hybridValue158(view,value))) return null
            if (op != "tap") return if (value.isBlank()) null else Edge(op, box = box)
            val hit = view.hit(box) ?: return Edge("tap", box = box)
            return hit.edge("click")
        }
        if (box != null) return null
        if (op == "open") return if (id.isEmpty() && value.isNotBlank()) Edge(op, value) else null
        if (op == "set_text" || op == "progress") {
            if (value.isBlank()) return null
        } else if (value.isNotEmpty()) return null
        if (id.isEmpty()) return when (op) {
            "wait", "back", "home", "abort", "vision" -> Edge(op)
            else -> null
        }
        val item = view.items.singleOrNull { it.id == id } ?: return null
        // Missing or ambiguous evidence remains inconclusive, never success.
        if (op == "done") return if (item.text.isNotBlank() || item.state.isNotBlank()) Edge(op, id) else null
        if (op !in item.ops) return null
        if (!webTarget175(view,item,move)) return null
        if (Guard60.pager106(view) && (offeredGrant==null || move!=Move60(op,id) ||
            Guard60.classify(item,op,offeredGrant,view)!=Decision60.AUTO)) return null
        return when (op) {
            "toggle", "click", "long", "up", "down", "left", "right", "set_text", "progress" -> item.edge(op)
            else -> null
        }
    }

    // Explorer hit test for retry suppression only. Android right/bottom are exclusive.
    private fun View60.hit(box: Box60): Item60? {
        return items.filter { item ->
            item.box.coversCenter(box) &&
                ("click" in item.ops || "toggle" in item.ops)
        }.minByOrNull { item ->
            val b = item.box
            (b.right.toLong() - b.left) * (b.bottom.toLong() - b.top)
        }
    }

    // Count only consecutive, fully reobserved withdrawals. A milestone,
    // pause, dispatched action or any other intervening step breaks the run.
    private fun repeatedReplacement(index: Int = attempts.lastIndex) = index >= 1 &&
        attempts[index].replacedBeforeDispatch && attempts[index-1].replacedBeforeDispatch

    private fun rootCandidate(view: View60, grant: Grant61, move: Move60): Boolean {
        if (move != Move60(move.op, move.id) || !nodeId.matches(move.id)) return false
        if (move.op == "down") return !grant.autoTabs
        if (!grant.autoTabs) return false
        val item = view.items.singleOrNull { it.id == move.id } ?: return false
        return when (move.op) {
            "click" -> item.externalTab && item.role == "Tab"
            "left", "right" -> item.browse106?.kind == BrowseNode106.Kind.PAGER
            else -> false
        } && Guard60.classify(item, move.op, grant, view) == Decision60.AUTO
    }

    // The full outline and the first action's effect must be confirmed by
    // Browse106. Runtime fingerprints can only veto that independent proof.
    private fun restoredRoot(view: View60, browse: Browse106, grant: Grant61, move: Move60): Boolean {
        if (visual || browse.hybrid149 || attempts.size != 2 || replans != 1 ||
            browse.verifiedMoves != 1 || browse.verifiedReturns != 0) return false
        val first = attempts.first()
        val last = attempts.last()
        val start = first.rootMove ?: return false
        val withdrawn = last.rootMove ?: return false
        // External tabs have a receipt but do not grant general acceptedNavigation.
        // The second tab choice can differ, so bind it independently as well.
        if (!first.receivedNavigation || move.op != "click" && !first.acceptedNavigation ||
            start.move != move || first.edge != resolve(view, move) || !rootCandidate(view, grant, move) ||
            last.receivedNavigation || last.action != move.op || withdrawn.move.op != move.op ||
            (if (move.op == "click") withdrawn.move.id == move.id else withdrawn.move != move) ||
            start.grant != grant || start.window != view.window || withdrawn.grant != grant ||
            withdrawn.window != view.window || start.revision >= withdrawn.revision ||
            withdrawn.revision >= view.revision || first.window162 != view.window162 || last.window162 != view.window162 ||
            first.page != view.page() || last.page == first.page || browse.restoredMove170(view, withdrawn.move) != move)
            return false
        restoredChoice170 = browse to move
        return true
    }

    private fun renewedChoice(view: View60, move: Move60, edge: Edge): Boolean {
        val (browse, original) = restoredChoice170 ?: return false
        return !visual && move == original && edge == attempts.first().edge &&
            browse.restoredMove170(view) == move && browse.decision(view, move) == Decision60.AUTO
    }

    // Keep the abandoned attempt and its replan charge. The restored root
    // grants one new choice only for the current offer, never a dispatch.
    fun reobserved(view:View60, browse:Browse106):Boolean {
        val grant=offeredGrant ?: return false
        val last=attempts.lastOrNull() ?: return false
        if (!active() || offered!=view || control101==null || visual!=browse.hybrid149 || resumedOffer ||
            last.edge.op!="stale" || last.action !in nodeMotions || last.replacedBeforeDispatch ||
            last.page.pkg!=view.pkg || !browse.covers(grant) || !browse.confirmedReplacement(view) ||
            trail.isEmpty()) return false
        if (visual || replacement154!=null) {
            val frame=frame154 ?: return false
            if (replacement154!==browse || frame.stamp in withdrawnFrames154 || !frame.live() || !active()) return false
        }
        val page=view.page()
        val restored = browse.restoredMove170(view)
        if (restored != null) {
            if (!restoredRoot(view, browse, grant, restored)) return false
        } else if (attempts.any { it.page==page }) return false
        replacement154=null
        attempts[attempts.lastIndex]=last.copy(replacedBeforeDispatch=true)
        trail.removeLast()
        val state = when {
            restored != null -> "Po potwierdzonym ruchu nastąpił zewnętrzny powrót do pierwszego widoku. Oceń go ponownie."
            repeatedReplacement() -> "Brak postępu. Kolejna zmiana widoku przed wysłaniem ruchu. Potwierdzono nowy widok."
            else -> "Widok zmienił się przed wysłaniem ruchu. Potwierdzono nowy widok."
        }
        trail.addLast("${attempts.size}. nie wykonano ${last.action}. $state Cel nadal otwarty.")
        return true
    }

    // Derive routing from the same observation and edge record used by the local
    // checker. No interpretation of app strings, the user's words or trail prose.
    fun progress70(remaining:Int, completed:Int):String {
        val page = checkNotNull(offered).page()
        val resumed = resumedOffer || checkpointHint != null
        // A discarded decision consumed budget but did not change the page
        // or settle the previous obstacle. Never infer a new one across apps.
        val index = if (owner106 && resumed) attempts.indexOfLast { it.edge.op != "pause" } else attempts.lastIndex
        val last = attempts.getOrNull(index)
        val blocked = when {
            last == null -> false
            index != attempts.lastIndex && attempts.last().page != page -> false
            last.replacedBeforeDispatch -> repeatedReplacement(index)
            last.edge.op in setOf("replan","stale") -> true
            else -> last.edge.op !in setOf("vision","defer","pause","read_image","done","split") && last.page == page
        }
        return if (control101 == null) Progress70.encode(remaining,completed,blocked,replans,resumed)
            else Progress70.encode101(remaining,completed,blocked,replans,resumed,control101)
    }

    fun history(includeTab:Boolean=true): List<String> {
        if (search176 != null) return emptyList()
        val lines = trail.toMutableList()
        checkpointHint?.let { lines += it }
        routeHint?.let { lines += it }
        if(includeTab)liveTab?.let { lines += "Otwarta zakładka $it. done z tym id czyta zawartość strony. ".take(160) }
        return lines.takeLast(8)
    }
    // Narrow the controller's offer only. A visual target is checked again once known.
    fun availableOps(view: View60, ops: Set<String>, offer: View60 = view): Set<String> {
        // read_image and abort are implicit. Never offer a gesture, chart,
        // wait or return, nor ask the route learner about a partial tree.
        if (!active() || search176 != null || offered != view || view.omitted161.isNotEmpty()) return emptySet()
        val available = ops.filterTo(linkedSetOf()) { op ->
            when (op) {
                "wait", "back", "home", "vision" -> allows(view, Move60(op))
                "read_chart" -> visual && !view.dialog
                "tap_image", "hold_image" -> false
                "tap", "drag_slider", "swipe_up", "swipe_down", "swipe_left", "swipe_right" ->
                    visual && !view.dialog && attempts.size + 1 < maxSteps && gesturePermitted(op)
                else -> true
            }
        }
        currentPixels174(view)?.let { candidate ->
            val pixels = OwnerProtocol106.PIXELS174
            candidate.advertised = ops.containsAll(pixels) && ops.all { it in pixels || it in pixelBasics174 } &&
                offer.copy(items = view.items) == view && offer.items.all { it.ops.isEmpty() && it in view.items }
            if (candidate.advertised) available.addAll(pixels)
        }
        offeredGrant?.let { grant ->
            val back = "back" in available && grant.allows("back") && reverseId == null
            routeHint = route.hint(choices(view, grant, offer), back, learning)
        }
        return available
    }

    // Generate hints only from this offer. The packet and the controller check it again.
    private fun choices(view: View60, grant: Grant61, offer: View60): Map<Way63, String> {
        // Screen indices belong to the full live tree. A filtered OWNER offer
        // may remove or reorder rows, and can never add an alternative edge.
        if (grant.mode == Access61.READ || view.dialog || offer.copy(items=view.items)!=view) return emptyMap()
        val advertised=offer.items.associateBy { it.id }
        if(advertised.size!=offer.items.size)return emptyMap()
        val visible = Disclosure62.exposed(view).mapTo(mutableSetOf()) { it.id }
        val result = linkedMapOf<Way63, String>()
        available(view).items.forEachIndexed { index, item ->
            if (item.id !in visible || !nodeId.matches(item.id)) return@forEachIndexed
            val original = view.items[index]
            val allowed=advertised[item.id] ?: return@forEachIndexed
            if (allowed.copy(ops=original.ops)!=original) return@forEachIndexed
            for (op in item.ops) {
                if (op !in allowed.ops || op !in nodeMotions || !grant.allows(op) ||
                    Guard60.classify(original, op, grant, view) == Decision60.DENY ||
                    op == "click" && !Guard60.distinct(view, original)) continue
                result[Way63(motions.getValue(op), index)] = "$op ${item.id}"
            }
        }
        return result
    }

    fun available(view: View60): View60 {
        require(view == offered)
        search176?.let { state ->
            val id = (state as? Query176)?.takeIf { view == it.source && searchLive176(it.live) }?.id
            return view.copy(items=view.items.map { item ->
                item.copy(ops=if (item.id == id && "set_text" in item.ops) listOf("set_text") else emptyList())
            })
        }
        val page = view.page()
        val canAct = active() && attempts.size + 1 < maxSteps
        val pager = Guard60.pager106(view)
        return view.copy(items = view.items.map { item ->
            item.copy(ops = item.ops.filter { op ->
                val edge = item.edge(op)
                canAct && !(owner106 && offeredGrant?.network == true && op == "set_text") &&
                    (!pager || offeredGrant!=null && Guard60.classify(item,op,offeredGrant,view)==Decision60.AUTO) &&
                    webTarget175(view,item,Move60(op,item.id)) &&
                    !(edge.op == "click" && item.id == reverseId) &&
                    (attempts.none { it.matches(page, edge) } || renewedChoice(view, Move60(op, item.id), edge))
            })
        })
    }

    // ARTEMIS-style bounded repair. Abandon only an unissued decision.
    // The next offer must be built from a new observation, with no synthetic wait or receipt.
    fun stale104(view: View60, fresh: View60, move: Move60, remaining: Int,
                 reserved:Dispatch60?=null): Boolean {
        if (control101==null || !active() || replans>=maxReplans || remaining<1 ||
            view==fresh || view.dialog || !Guard60.sameObservationWindow(view,fresh) ||
            !Guard60.safe(fresh)) return false
        if (reserved==null) {
            if (view!=offered || attempts.size+1+remaining>maxSteps ||
                move.op !in setOf("click","up","down","left","right","back","wait") ||
                !allows(view,move)) return false
            consume(view,Edge("stale"),move.op,move)
        } else {
            // sent() reserves one step before Android's last freshness check.
            // Retire that exact reservation in place, never a receipt or a
            // gesture whose dispatch outcome is uncertain.
            val last=attempts.lastOrNull() ?: return false
            if (reserved!=Dispatch60.STALE || offered!=null || remaining>maxSteps-attempts.size ||
                move.op !in nodeMotions || move!=Move60(move.op,move.id) ||
                proposal!=Proposal(view.window,view.revision,move) || last.window162!=view.window162 || via!=null ||
                last.acceptedNavigation || last.action!=move.op || last.edge.op!=move.op ||
                last.edge.target!=move.id || last.page!=view.page() || fresh.dialog ||
                fresh.revision<=view.revision || fresh.items==view.items) return false
            proposal=null
            transition=null
            attempts[attempts.lastIndex]=last.copy(edge=Edge("stale"),imageNavigation169=false)
        }
        replans++
        return true
    }

    // Only the controller can attest that this exact response carried an advance.
    // Discard the stale read without completing a goal or replaying a gesture.
    fun staleRead104(view: View60, fresh: View60, move: Move60, remaining: Int, advance: String): Boolean {
        val limits = control101 ?: return false
        val grant = offeredGrant ?: return false
        if (!active() || view != offered || proposal != null || localOffer != null || visual || requested != null ||
            replans >= maxReplans || remaining !in 2..limits.goals ||
            attempts.size + 1 + remaining > minOf(maxSteps, limits.steps)) return false
        if (grant.network || grant.assisted95 || grant.pkg.isBlank() || grant.pkg != view.pkg ||
            advance != grant.alias || move != Move60("done", move.id) || !nodeId.matches(move.id)) return false
        if (view.dialog || fresh.dialog || view.revision < 0 || fresh.revision <= view.revision ||
            !Guard60.sameObservationWindow(view, fresh) || !Privacy91.windowAllowed(grant.pkg, view) ||
            !Privacy91.windowAllowed(grant.pkg, fresh) || Planning104.settled(view, fresh) ||
            Disclosure62.restricted(view).isNotEmpty() || Disclosure62.restricted(fresh).isNotEmpty()) return false
        if (attempts.any { !it.acceptedNavigation && it.edge.op !in readOnlySteps } ||
            !Planning104.guard(grant, view, move) || !allows(view, move)) return false
        replans++
        consume(view, Edge("stale"), move.op)
        return true
    }

    fun canSplit104(view:View60, newRemaining:Int) =
        control101!=null && view==offered && !visual && !independent &&
            offeredGrant?.network==false && canDefer(newRemaining)

    fun split104(view: View60, newRemaining:Int):Boolean {
        if(!canSplit104(view,newRemaining))return false
        replans++
        consume(view,Edge("split"),"split")
        return true
    }

    // The operator may yield to exactly one alternative offered on this observation.
    // Share the replan budget and reserve at least one read for every open milestone.
    private fun canDefer(remaining: Int) = active() && search176 == null && offered?.dialog == false && offered?.omitted161?.isEmpty()==true &&
        replans < maxReplans && remaining >= 2 && attempts.size + 1 + remaining <= maxSteps

    fun offerDefer(alias: String?, remaining: Int): String? {
        val selected = alias?.takeIf { canDefer(remaining) }
        offeredAlternatives = setOfNotNull(selected)
        return selected
    }

    // Alias membership is only a second barrier. Scope61 binds the exact
    // milestone to a single live observation, even within the same app.
    fun offerChoices163(aliases:List<String>,remaining:Int):Boolean {
        offeredAlternatives=emptySet()
        if (!canDefer(remaining) || aliases.size !in 1..minOf(19,remaining-1) ||
            aliases.any(String::isBlank)) return false
        offeredAlternatives=aliases.toSet()
        return true
    }

    fun defer(view: View60, alias: String, remaining: Int): Boolean {
        if (offered != view || alias !in offeredAlternatives || !canDefer(remaining)) return false
        replans++
        consume(view, Edge("defer"), "defer")
        independent = true
        postponedRoute = route
        route = Route63()
        trail.clear()
        return true
    }

    /** After a checked intermediate read, reserve at least one decision for the next goal. */
    fun advance(view: View60, move: Move60): Boolean {
        if (search176 != null || view.omitted161.isNotEmpty()) return false
        if (move.op != "done" && move.op != "read_image") return false
        if (attempts.size + 1 >= maxSteps || !allows(view, move)) return false
        val action = if (independent) "${move.op}, wróć do odłożonego celu inną drogą" else move.op
        consume(view, Edge(move.op), action)
        if (!independent) changedStrategy177 = false
        route = postponedRoute ?: Route63()
        postponedRoute = null
        independent = false
        trail.clear()
        return true
    }

    /** A well-formed repeated proposal is discarded. Never dispatch it as a retry. */
    fun replan(view: View60, move: Move60): Boolean {
        if (!active() || search176 != null || view != offered || replans >= maxReplans || attempts.size + 1 >= maxSteps) return false
        val edge = resolve(view, move) ?: return false
        val page = view.page()
        if (allows(view, move) || attempts.none { it.matches(page, edge) } ||
            attempts.any { it.noProgress177 && it.matches(page,edge) }) return false
        replans++
        consume(view, Edge("replan"), move.op)
        return true
    }

    // Only an action awaiting confirmation, never a dispatched action, can be withdrawn.
    fun pause(unissued:Boolean=false, remaining:Int=1, sameImageWindow:Boolean=false): Boolean {
        if (!active()) return false
        if (owner106) {
            val last = attempts.lastOrNull()
            val unresolved = offered == null && last != null && last.edge.op !in readOnlySteps &&
                last.edge.op !in setOf("pause","read_image") && !(unissued && proposal != null)
            // The currently offered decision is charged below. A reserved
            // action (including wait) has already spent that step.
            val stepsLeft = maxSteps - attempts.size - (if (offered != null) 1 else 0)
            if (unresolved || remaining !in 1..stepsLeft || sameImageWindow &&
                (offered != null || last?.edge?.op != "read_image" || ownerWindow178?.capturedAt == null)) {
                stop()
                return false
            }
            if (!sameImageWindow && last?.edge?.op == "read_image") ownerWindow178 = null
        }
        // Hybrid confirmation happens before sent(). Even an Android receipt
        // without the next observation cannot prove the effect of this move.
        if (search176 != null || offered?.omitted161?.isNotEmpty()==true || replacement154 != null ||
            attempts.any { it.imageNavigation169 && !it.receivedNavigation } ||
            offered == null && attempts.lastOrNull()?.imageNavigation169 == true) {
            stop()
            return false
        }
        frame154?.let { frame ->
            val view = offered ?: return false
            val grant = offeredGrant ?: return false
            resumeImage169 = ResumeImage169(view.copy(items = emptyList()), grant, frame.capturedAt)
        }
        if (offered == null && (sameImageWindow || attempts.lastOrNull()?.edge?.op == "wait")) {
            ownerWindow178?.let { saved ->
                saved.capturedAt?.let { resumeImage169 = ResumeImage169(saved.window,saved.grant,it) }
            }
        }
        paused = true
        gesture127 = null
        if (unissued && proposal != null && offered == null && attempts.isNotEmpty() &&
            (!owner106 || attempts.last().edge.op != "wait")) {
            val last=attempts.removeAt(attempts.lastIndex)
            attempts.add(Step(last.page,Edge("pause"),"pause",last.window162))
            transition = null
        }
        proposal = null
        via = null
        offered?.let { consume(it, Edge("pause"), "pause") }
        requested = null
        visual = false
        return true
    }

    fun prepareCapture(fresh:View60):Boolean {
        if(!active()||search176!=null||offered!=null||fresh.omitted161.isNotEmpty()||fresh.dialog||!Guard60.safe(fresh))return false
        requested=fresh.tree()
        return true
    }
    fun resume(): Boolean {
        if (!paused || !withinDeadline() || attempts.size >= maxSteps) return false
        paused = false
        resuming = true
        return true
    }

    fun bindResume(pkg: String, point: Resume63, remaining: Int = point.pending.size, ready: () -> Unit = {}): Boolean {
        val view = offered ?: return false
        if (!observing() || !resumedOffer || view.pkg != pkg || !Guard60.safe(view)) return false
        if (owner106 && remaining !in 1..(maxSteps-attempts.size)) {
            stop()
            return false
        }
        checkpointHint = point.hint()
        resumedOffer = false
        val saved = resumeImage169
        if (saved == null) ready() else saved.release = ready
        return true
    }

    fun stop() {
        stopped = true
        ownerWindow178 = null
        scroll177 = null
        search176 = null
        resumeImage169 = null
        frame154=null
        replacement154=null
        withdrawnFrames154.clear()
        restoredChoice170=null
        gesture127 = null
        visualGrant127 = null
        offeredGrant = null
        localOffer = null
        proposal = null
        via = null
        routeHint = null
        route = Route63()
        postponedRoute = null
        checkpointHint = null
        resumedOffer = false
        resuming = false
        offered = null
        offeredAlternatives = emptySet()
        independent = false
        requested = null
        visual = false
        attempts.clear()
        liveTab=null
        transition=null
        reverseId=null
        trail.clear()
    }

    private companion object {
        val scrollRoles177 = setOf("ListView","RecyclerView","GridView","ScrollView","WebView","View")
        val pixelBasics174 = setOf("wait","back","read_chart")
        val independentSteps162 = setOf("done","read_image","defer","split")
        val readOnlySteps = setOf("wait", "done", "stale", "replan", "split", "defer")
        val terminal = setOf("read_local", "done", "read_image", "read_chart", "abort")
        val motions = Motion63.entries.associateBy { it.name.lowercase() }
        val nodeMotions = setOf("click", "up", "down", "left", "right")
        val nodeId = Regex("""n\d{2,3}""")
    }
}
