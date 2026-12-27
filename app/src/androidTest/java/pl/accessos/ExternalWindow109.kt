package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action
import android.view.accessibility.AccessibilityWindowInfo as Window
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** Public APK identities only. No prompts, expected content or navigation routes. */
internal enum class ExternalApp109(
    val key: String, val pkg: String, val version: Long, val targetSdk: Int, val signer: String, val digest: String,
    private val receiver: Boolean = false
) {
    TOUCH("touch132","com.msapps.touchdetector",1,25,
        "4904b388458060632165577e16f040dca98e909d4c4be8f19bf9fb66fcc6cb70",
        "fb5d13c3921bb0ff27c763246480e0caad384e0f722dffef2fd6988cdf85259c"),
    PIXELS("pixels132","tk.al54.dev.badpixels",4,24,
        "902e57857f4d2e0441ac43e5416a840d83f8edab2729193e39687c96c05c82c5",
        "43842c079c9f8cde375dc4a25ad62f7cd39237b4dcbf5ddbbb45738a620dd82f"),
    FLOW("flow124","com.bytehamster.flowitgame",404,37,
        "ec75cbcb2074ada717253d766515d768a11c2477976b294c53c5b6ea7eadb585",
        "4b1375d066534ab6a08d36dd6661d556ee5812f9a363df78631471da821ef132"),
    COUNTER("counter116","org.quicksc0p3r.simplecounter",1003000,35,
        "441ce818bc3afe616017f80d36c8a25cac0736e499802445c36fa838fdf1a238",
        "7d92998af06b728880cd0541e71dcf176aba28e9df33825cc2ed5e174f5f890c",true),
    PLANETARIO("planetario109","com.jacquesb.planetario_a",3,32,
        "7afee9f1c29d3257f2e2b2f599bee6b81fb629b85c8b7f1b0e67ddd4cf26c0e7",
        "3312359154b1f0343388e71baeef5bba7940f08c30c94a9c35eeec45f89c3fc4"),
    DEFENCE("defence109","za.co.lukestonehm.logicaldefence",25,34,
        "573c2762a2ff87c4c1ef104b35147c8c316676e5d072ec636fc718f35df6cf22",
        "6f7a6af0fe4a333acdcf0271e46bb739276b3b9fc677df50e05f0a2175b81a48",true),
    JARGON("jargon109","com.hackerapps.jargon",5,36,
        "fd7d803710a1d43e48c3c5df4c6a490e6273bf7d333c98dc26cbbd02d148492e",
        "1e201d741e9a6a80e2f0989be0a0f9904bec6600243cfce72770cfb89630516d",true),
    STOIC("stoic166","app.reading.stoic.stoicreading2",77,34,
        "c180c8de7716814f416a5abec270948f38df30fc1525a4f19f9da5515279e45e",
        "91d832e67662da6e97dfed911bf059a32cbeec1251b708367b2470680ff9d252",true),
    PERIOD("period166","com.sidhant.periodictable",63,36,
        "abb529908b88a2315961de2ddad1d803efd755a60add14306592365a7f0c65f4",
        "a65b7137b808255782d379bfd23e6d186c52294c1d57fc840718145324baee46",true),
    HOURS("hours109","com.chancehorizon.just24hoursplus",10401,31,
        "81d91a4a02118b178068bd17516a51f1bfed361926eeb84d8d7bc9712075ec96",
        "430d72015dcc9c4137d2fdcda33df0ebefb8fc44c0452f3bd2b9081aaead9a6a");

    val permissions get() = if (receiver) listOf("$pkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") else emptyList()
}

/** A pre-opened, isolated public window. Uses the actual accessibility service,
 * not a provider, learning session or owner profile. No actions beyond one
 * explicitly authorised native tab click or page scroll. The report never includes labels. */
internal class ExternalWindow109(
    private val host: Instrumentation, private val service: NavService, private val automation: UiAutomation,
    private val report: Bundle, private val grant: Grant61
) {
    private val runtime = Runtime60(2,15_000,now=SystemClock::elapsedRealtime)
    private val visit = Explore83(grant)
    private val stopped = AtomicBoolean()
    private val revision = AtomicLong()
    private val observedClick = AtomicBoolean()
    private val pageEvents = AtomicLong()
    private class Pending(val window: Int, val box: Box60, val issued: Long)
    private val pending = AtomicReference<Pending>()

    // NavService has no paired controller in this probe. Bind a new revision
    // to real Android events and independently require the exact clicked cell.
    private fun event(e: AccessibilityEvent, browse: Browse106?) {
        if (stopped.get()) return
        val own = e.packageName?.toString() == grant.pkg
        if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !own) stopped.set(true)
        if (!own || stopped.get()) return
        if (Guard60.boundary(e.eventType,e.contentChangeTypes)) revision.incrementAndGet()
        if (browse != null && e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            pageEvents.incrementAndGet()
            browse.scroll(e,revision.get())
        }
        val target = pending.get() ?: return
        if (e.eventTime < target.issued || e.windowId != target.window ||
            e.eventType !in setOf(AccessibilityEvent.TYPE_VIEW_CLICKED,AccessibilityEvent.TYPE_VIEW_SELECTED)) return
        val source = runCatching { e.source }.getOrNull() ?: return
        val box = Rect().apply { source.getBoundsInScreen(this) }
        if (source.windowId == target.window && source.packageName?.toString() == grant.pkg &&
            target.box == Box60(box.left,box.top,box.right,box.bottom)) observedClick.set(true)
    }

    fun run(ownedWithStop: () -> Boolean, page: Boolean): String {
        report.putString("stage104","external109_environment")
        check(grant.mode == Access61.NAV && Owner105.eligible(grant) && !grant.network && (!page || grant.autoTabs) &&
            Resources.getSystem().configuration.locales[0]?.language == "en")
        val browse = if (page) Browse106(grant,approved=true) else null
        val connection = checkNotNull(NavService.connection106)
        val lease = Identity90.lease()
        val started = SystemClock.elapsedRealtime()
        val panel = main { ControlPanel50(service) { stopped.set(true) } }
        fun active() = !stopped.get() && lease.current && SystemClock.elapsedRealtime()-started in 0L until 15_000L &&
            NavService.connection106 === connection && NavService.current === service && !service.isCacheEnabled &&
            !Handoff91.blocked && service.handoff91 == null && service.run60 == null && service.run50 == null &&
            AtlasWindow107.isolated(service) && Apps60.consented(service) && !Registry61.microphone(service) &&
            service.packageManager.checkPermission(Manifest.permission.POST_NOTIFICATIONS,grant.pkg) ==
                PackageManager.PERMISSION_DENIED &&
            Registry61.grants(service).values.singleOrNull() == grant
        fun ready() = active() && panel.ready && ownedWithStop()
        var armed: Long? = null
        val driver = Hands60(service,permitted = {
            grant.autoTabs && ready() && armed == revision.get()
        },browse106=true) { revision.get() }
        fun observe(): View60 {
            check(ready())
            val v = driver.observe(grant.pkg)
            report.putString("window109",driver.observationFailure?.name ?: if (v == null) "UNAVAILABLE" else "VISIBLE")
            checkNotNull(v)
            check(!driver.handoffRequired && !v.dialog && Privacy91.windowAllowed(grant.pkg,v) &&
                v.items.none { it.role.endsWith("WebView") || it.editorText != null } && ready())
            return v
        }
        try {
            report.putString("stage104","external109_stop")
            check(main { active() && panel.show() })
            while (!main { check(active()); panel.ready && ownedWithStop() }) {
                check(SystemClock.elapsedRealtime()-started < 3_000)
                SystemClock.sleep(60)
            }
            automation.waitForIdle(200,2_000)
            automation.setOnAccessibilityEventListener { event(it,browse) }
            report.putString("stage104","external109_read")
            val before = main { observe() }
            check(runtime.observe(before,grant))
            report.putString("stage104","external109_offer")
            // Read-only structural counters. Never use these to authorise an action.
            BrowseWindow106.inspect(report,grant,before)
            if(!grant.autoTabs) {
                val pin=grant.copy(mode=Access61.READ,autoTabs=false)
                val view=ReadingLines.project(pin,before)
                val offer=Controller106.offer(pin,view,view,null,false,Owner105.Scroll())
                val armed=ReadInterrupt129().openRead(view,pin,offer)
                val full=armed && runCatching {
                    val task=Task50("Odczytaj tytuł.",listOf("app_"+pin.alias))
                    val phase=org.json.JSONObject().put("context",org.json.JSONArray()).put("next","")
                    val passive=checkNotNull(ReadInterrupt129.visible(offer))
                    val packet=Wire60.packet(task,1,pin.alias,passive,emptyList(),null,pin,phase,passive,emptySet())
                    report.putInt("omitted129",view.items.zip(passive.items).count { (a,b)->a.text!=b.text })
                    OwnerProtocol106.checkScreen(packet,false,null,read129=true)
                    packet.getJSONObject("screen").getJSONArray("nodes").length()==view.items.size
                }.getOrDefault(false)
                report.putBoolean("armed129",armed)
                report.putBoolean("complete129",full)
            }
            main {
                check(ready() && driver.sameSurface104(grant.pkg,before.window))
                metadata(before)
                if (before.pkg==ExternalApp109.HOURS.pkg && Guard60.pager106(before)) {
                    report.putInt("automationFocused134",automation.windows.count { it.isActive && it.isFocused })
                    report.putBoolean("actorReady134",Recovery134.matches(automation,service,before))
                }
                check(ready())
            }
            val roots = before.items.filter {
                it.role == "ViewPager" && it.pager105 && it.browse106?.kind == BrowseNode106.Kind.PAGER
            }
            report.putInt("pagerRoots111",roots.size)
            report.putString("pageOffer111",when {
                roots.isEmpty() -> "NO_ROOT"
                roots.size > 1 -> "MULTIPLE"
                roots.single().ops.none { it == "right" || it == "left" } -> "NO_DIRECTION"
                browse == null -> "PASSIVE"
                else -> "PENDING"
            })
            if (browse != null) {
                report.putString("pageProof111","NO_DISPATCH")
                val root = roots.singleOrNull() ?: error("pager")
                check(root.ops.any { it == "right" || it == "left" })
                return pageTrial(before,root,browse,::observe,::ready) { move ->
                    armed = before.revision
                    try { driver.perform(before,move) } finally { armed = null }
                }
            }
            val offer = Owner105.offer(grant,before,runtime.available(before),Owner105.Scroll())
            val options = visit.options(before).filter { move ->
                move.op == "click" && runtime.allows(before,move) &&
                    offer.items.any { it.id == move.id && it.externalTab && "click" in it.ops }
            }
            report.putInt("tabs109",before.items.count { it.externalTab })
            report.putInt("actions109",offer.items.sumOf { it.ops.size })
            report.putInt("moves109",options.size)
            val fresh = main { observe() }
            val reads = confirmedReads(before,fresh)
            report.putInt("reads109",reads)
            check(reads > 0)
            if (!grant.autoTabs || options.isEmpty()) {
                check(main { ready() && revision.get() == fresh.revision } && stopped.compareAndSet(false,true))
                return "READ_CONFIRMED"
            }

            val move = checkNotNull(visit.next(before,options))
            val item = before.items.single { it.id == move.id }
            check(grant.autoTabs && move in options && PublicAccess62.canSwitch(before,item,grant) &&
                Guard60.classify(item,"click",grant,before) == Decision60.AUTO && Owner105.permits(grant,before,move))
            report.putString("stage104","external109_dispatch")
            main {
                check(observe() == before && runtime.allows(before,move) && ready())
                runtime.sent(before,move)
                pending.set(Pending(before.window,item.box,SystemClock.uptimeMillis()))
                armed = before.revision
                val receipt = try { driver.perform(before,move) } finally { armed = null }
                report.putString("dispatch109",receipt.name)
                check(receipt == Dispatch60.ACCEPTED)
                runtime.accepted(before,move)
            }
            report.putString("stage104","external109_verify")
            automation.waitForIdle(400,4_000)
            val after = main { observe() }
            report.putBoolean("event109",observedClick.get())
            check(observedClick.get() && Guard60.sameObservationWindow(before,after) &&
                visit.confirmed(before,after,move) && runtime.observe(after,grant))
            val count = confirmedReads(after,main { observe() })
            report.putInt("after109",count)
            check(count > 0 && main { ready() && revision.get() == after.revision } && stopped.compareAndSet(false,true))
            return "TAB_CONFIRMED"
        } finally {
            stopped.set(true)
            pending.set(null)
            browse?.stop()
            runtime.stop()
            visit.stop()
            try { automation.setOnAccessibilityEventListener(null) } finally { main { panel.close() } }
        }
    }

    private fun pageTrial(before: View60, root: Item60, browse: Browse106, observe: () -> View60,
                          ready: () -> Boolean, dispatch: (Move60) -> Dispatch60): String {
        fun offer(code: String) = report.putString("pageOffer111",code)
        fun proof(code: String) = report.putString("pageProof111",code)
        if (!Controller106.observe(grant,before,browse,false,false)) {
            offer(browse.pagerFailure ?: "STRUCTURE")
            error("observation")
        }
        val offered = Controller106.offer(grant,before,runtime.available(before),browse,false,Owner105.Scroll())
        val directions = offered.items.singleOrNull { it.id == root.id }?.ops.orEmpty()
        report.putInt("actions109",offered.items.sumOf { it.ops.size })
        val options = listOf("right","left").filter { it in directions && it in root.ops }.map { Move60(it,root.id) }
        report.putInt("moves109",options.size)
        offer("NOT_OFFERED")
        check(options.isNotEmpty())
        offer("NO_AUTO")
        fun allowed(v: View60, m: Move60) = Controller106.decision(grant,v,m,browse,false) == Decision60.AUTO &&
            Guard60.classify(root,m.op,grant,v) == Decision60.AUTO
        val move = checkNotNull(options.firstOrNull { allowed(before,it) })
        report.putString("direction111",move.op)
        offer("READ")
        val reads = confirmedReads(before,main { observe() },browse)
        report.putInt("reads109",reads)
        check(reads > 0)
        report.putString("stage104","external109_dispatch")
        main {
            offer("CHANGED")
            val fresh = observe()
            check(fresh == before && allowed(fresh,move) && ready())
            offer("RUNTIME")
            check(runtime.allows(fresh,move))
            offer("OFFERED")
            runtime.sent(fresh,move)
            proof("DISPATCH")
            val sentAt = SystemClock.uptimeMillis()
            val receipt = dispatch(move)
            report.putString("dispatch109",receipt.name)
            check(receipt == Dispatch60.ACCEPTED)
            proof("ACCEPTANCE")
            runtime.accepted(fresh,move)
            check(browse.accepted(fresh,move,sentAt))
        }
        report.putString("stage104","external109_verify")
        proof("OBSERVATION")
        automation.waitForIdle(400,4_000)
        val after = main {
            report.putLong("pageEvents111",pageEvents.get())
            val v = observe()
            proof("STALE")
            check(Guard60.sameObservationWindow(before,v) && v.revision > before.revision)
            val verified = Controller106.observe(grant,v,browse,false,false)
            BrowseWindow106.metrics(report,browse)
            proof(browse.pagerFailure ?: "UNVERIFIED")
            check(verified && browse.verifiedMoves == 1)
            v
        }
        proof("REREAD")
        check(runtime.observe(after,grant))
        val count = confirmedReads(after,main { observe() },browse)
        report.putInt("after109",count)
        check(count > 0 && main { ready() && revision.get() == after.revision } && stopped.compareAndSet(false,true))
        proof("VERIFIED")
        return "PAGE_CONFIRMED"
    }

    // Counts only, independent of the action offer. Never dispatch on a raw node.
    private fun metadata(view: View60) {
        val root = service.windows.singleOrNull {
            it.id == view.window && it.isActive && it.isFocused && it.type == Window.TYPE_APPLICATION
        }?.getRoot(0) ?: return
        var visited = 0
        var pages = 0
        var scrolls = 0
        var both = 0
        var nativeScroll = 0
        var empty = 0
        fun count(n: Node, depth: Int): Boolean {
            if (stopped.get() || revision.get() != view.revision || ++visited > 512 || depth > 32 ||
                n.windowId != view.window || n.packageName?.toString() != grant.pkg || n.childCount > 256) return false
            if (n.isEditable || n.isTextEntryKey ||
                !HandsPolicy60.safeInput(n.inputType,n.isPassword,n.isAccessibilityDataSensitive)) return true
            if (n.isVisibleToUser) {
                val page = n.actionList.any { it.id == Action.ACTION_PAGE_LEFT.id || it.id == Action.ACTION_PAGE_RIGHT.id }
                val scroll = n.actionList.any {
                    it.id == Action.ACTION_SCROLL_FORWARD.id || it.id == Action.ACTION_SCROLL_BACKWARD.id
                }
                if (page) pages++
                if (scroll) scrolls++
                if (page && scroll) both++
                if (scroll && n.className?.toString() == "androidx.viewpager.widget.ViewPager") nativeScroll++
                if (n.canOpenPopup() && n.text.isNullOrBlank() && n.contentDescription.isNullOrBlank() &&
                    n.hintText.isNullOrBlank() && n.tooltipText.isNullOrBlank()) empty++
            }
            for (i in 0 until n.childCount) if (!count(n.getChild(i) ?: return false,depth+1)) return false
            return true
        }
        if (!count(root,0)) return
        report.putInt("pageNodes111",pages)
        report.putInt("scrollNodes111",scrolls)
        report.putInt("pageScroll111",both)
        report.putInt("nativeScroll111",nativeScroll)
        report.putInt("emptyPopup111",empty)
    }

    private fun confirmedReads(view: View60, fresh: View60, browse: Browse106? = null): Int {
        check(Guard60.sameObservationWindow(view,fresh))
        return Disclosure62.exposed(view).count { item ->
            check(!stopped.get())
            val move = Move60("done",item.id)
            item.text.isNotBlank() && !VoicePrivacy96.secret(item.text) &&
                (browse == null || item.pager105 && Controller106.decision(grant,view,move,browse,false) == Decision60.AUTO) &&
                runtime.allows(view,move) && Owner105.permits(grant,view,move) &&
                !ScreenReading60.capture(view,item.id)?.read(fresh).isNullOrBlank()
        }
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        host.runOnMainSync { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
}
