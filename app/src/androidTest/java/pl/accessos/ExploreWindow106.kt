package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Only for the isolated, pinned QA app. Acceptance104 owns pairing, grant,
 * the approved text and its initial plan. No window data goes to a provider. */
internal class ExploreWindow106(
    private val host: Instrumentation, private val report: Bundle,
    private val audit: ((Control60,(View60,Move60?,Boolean) -> Unit) -> Unit)? = null
) {
    companion object {
        /** Anonymous shape counts for diagnosing an unsupported accessibility tree. */
        fun inspect(report: Bundle, view: View60, grant: Grant61) {
            if (BuildConfig.BUILD_TYPE != "mobileQa" || grant.network || view.dialog ||
                !Privacy91.windowAllowed(grant.pkg,view)) return
            val exposed = Disclosure62.exposed(view)
            report.putInt("fields106",view.items.count { it.editable })
            report.putInt("empty106",view.items.count { it.editable && it.emptyEditor })
            report.putInt("editMetadata106",view.items.count { it.editable && it.editorText == null &&
                it.role == "EditText" && it.state == "editable" })
            report.putInt("masked106",Disclosure62.restricted(view).size)
            val known = setOf("ScrollView","ListView","RecyclerView","TextView","ImageView","Button","Tab",
                "View","LinearLayout","RelativeLayout","FrameLayout","ImageButton","ViewPager")
            val nodes = exposed.associateBy { it.id }
            val shapes = exposed.groupingBy { item ->
                val parent = nodes[item.state.substringBefore(' ').removePrefix("parent=")]
                val role = item.role.takeIf { it in known } ?: "other"
                val actions = when {
                    item.ops.isEmpty() -> "passive"
                    item.ops == listOf("click") -> "click"
                    item.ops.all { it == "up" || it == "down" } -> "scroll"
                    else -> "other"
                }
                val text = when {
                    item.text.isEmpty() -> "empty"
                    item.text.any(Char::isDigit) -> "numeric"
                    else -> "label"
                }
                val container = parent?.role?.takeIf { it in known } ?: if (parent == null) "root" else "other"
                "$container/$role/$actions/$text"
            }.eachCount()
            report.putString("shape106",shapes.entries.take(24).joinToString(","))
            report.putBoolean("structure106",Paths82.structure(grant,view) != null)
            report.putBoolean("index106",Paths82.index105(grant,view) != null)
            report.putInt("pagers106",exposed.count { it.pager105 })
            report.putInt("multi106",exposed.count { '\n' in it.text })
            report.putInt("long106",exposed.count { it.text.length > 64 })
            report.putInt("inside106",exposed.count { item ->
                val parent = nodes[item.state.substringBefore(' ').removePrefix("parent=")]
                parent?.role == "ScrollView" && HandsPolicy60.clear(item.box,parent.box,emptyList())
            })
            val list = exposed.singleOrNull { it.role == "ScrollView" } ?: return
            val rows = exposed.filter { it.state == "parent=" + list.id }
            val titles = rows.mapNotNull { PublicLearning94.title106(it.text) }
            report.putBoolean("up106","up" in list.ops)
            report.putInt("rows106",rows.size)
            report.putInt("titles106",titles.size)
            report.putInt("unique106",titles.distinct().size)
            report.putInt("unparsed106",exposed.count { it !in rows && it.text.isNotEmpty() &&
                PublicLearning94.title106(it.text) == null })
        }
    }

    // Test operator supplies one fresh text in place of speech. The real
    // launch notice, one-shot handoff, experience and controller must run.
    fun visit(service: NavService, grant: Grant61, profile: MilaProfile, question: String,
              owned: () -> Boolean, stopAvailable: () -> Boolean, captureAudio106: Boolean = false,
              plan: (Task50) -> List<MilaFrame>) {
        val attach = checkNotNull(audit)
        val context = host.targetContext
        check(BuildConfig.BUILD_TYPE == "mobileQa" && profile.access96 == Access96.DEV &&
            profile.identityServer90 && profile.supports81 && profile.orchestration71 &&
            profile.selectiveContext && !profile.externalVoice && !profile.scribe &&
            PublicLearning94.extendedTabs(grant) && !VoicePrivacy96.local(context))
        check(question.isNotBlank() && question.length <= 500 && !question.any(Char::isISOControl) &&
            !VoicePrivacy96.secret(question))
        val permit = Handoff91.audio.permit()
        val key = main { checkNotNull(key82(context,grant)) }
        fun current() = profile.identity90.current && NavService.current === service &&
            !Handoff91.blocked && Handoff91.audio.valid(permit) && context.dailyUnlocked() &&
            !Registry61.microphone(context) && owned() && key82(context,grant) == key
        check(main { current() && service.run60 == null && service.run50 == null && service.handoff91 == null })
        val audio = if (captureAudio106) {
            check(Build.HARDWARE == "ranchu" && Build.VERSION.SDK_INT == 36 &&
                context.packageName == "pl.accessos.qa")
            VisitAudio(context.filesDir.resolve("acceptance104.pcm").also { check(!it.exists()) })
        } else null
        report.putString("result104","VISIT_UNPROVEN")
        report.putString("stage104","learning")
        temporaryLearning(key,::current) { state ->
            val approved = Visit82(grant,key,Memory80.epoch,state.revision,
                explore = true,extended = true,discover105 = true)
            val intent = main {
                check(current() && approved.valid(context) && key in state.paths)
                Visit82.route(context,approved).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val token = checkNotNull(intent.getStringExtra("visit82"))
            report.putString("stage104","notice")
            val front = host.startActivitySync(intent) as MilaFrontActivity
            var controller: Control60? = null
            val voice = (service.application as AccessApp).liveVoice
            val probe: (String,ShortArray,Int) -> Unit = { text,pcm,rate ->
                if (controller != null && service.run60 === controller && current() && stopAvailable())
                    audio?.collect(text,pcm,rate)
            }
            try {
                val visit = main {
                    check(front.visit82 === approved && !front.noMemory80 && !front.localOnly &&
                        Visit82.take(context,token) == null)
                    checkNotNull(front.visit82)
                }
                report.putBoolean("oneVisit106",true)
                fun allowed() = !front.isFinishing && !front.isDestroyed && current() && visit.valid(context) &&
                    service.run60 == null && service.run50 == null && service.handoff91 == null
                // The accessible talk button is revealed only by the successful
                // local disclosure callback. Never press it or open a recorder.
                await(60_000) {
                    check(allowed())
                    front.hasWindowFocus() && talkReady(front.window.decorView)
                }
                report.putBoolean("notice106",true)
                val task = main {
                    val offer = Apps60.grants(context,profile.access96)
                    check(allowed() && offer == listOf("app_" + grant.alias,"control61"))
                    Task50(question,offer).apply {
                        applications95 = mapOf(grant.alias to Offer95(grant,Registry61.namespace82(context,grant)))
                    }
                }
                report.putString("stage104","plan")
                val frames = plan(task)
                if (frames.map { it.type } != listOf("navigate","done") || frames[0].value != grant.alias ||
                    !task.supports70 || !task.supports71 || task.controlStarted101 == null) {
                    report.putString("result104","VISIT_PLAN_REFUSED")
                    return@temporaryLearning
                }
                val route = frames[0].value
                val scope = Scope61.parse(route,task,mapOf(grant.alias to grant))
                val external = AtomicBoolean()
                val evidence = Evidence(report,grant)
                report.putString("stage104","visit")
                main {
                    check(allowed() && front.hasWindowFocus() && talkReady(front.window.decorView) &&
                        scope.planner == null && scope.current(context) &&
                        task.applications95[route]?.matches(grant,Registry61.namespace82(context,grant)) == true)
                    val active = Control60(service,task,profile,route,scope,true,visit,null,
                        client = { active -> MilaClient(active) {
                            external.set(true)
                            throw java.io.IOException()
                        } },
                        playedReading = { text ->
                            if (service.run60 === controller && current() && stopAvailable() &&
                                !external.get() && evidence.played(text))
                                audio?.confirm(if (scope.control101 == null) listOf(text) else privateChunks(text))
                        }) { front.finish() }
                    controller = active
                    attach(active) { view,move,verified ->
                        if (service.run60 !== active || !current() || !stopAvailable() ||
                            !evidence.observe(view,move,verified)) active.stop()
                        else if (audio != null && verified && !external.get()) {
                            // Arm only at the terminal observation. No launch or progress audio.
                            if (voice.playbackProbe104 != null) active.stop()
                            else voice.playbackProbe104 = probe
                        }
                    }
                    active.start(false,front)
                }
                await(scope.timeout + 5_000) { service.run60 !== controller }
                report.putBoolean("localOnly106",!external.get())
                if (!external.get() && main { current() }) evidence.report()
            } finally {
                main {
                    if (voice.playbackProbe104 === probe) voice.playbackProbe104 = null
                    if (service.run60 === controller) controller?.stop()
                    if (!front.isFinishing) front.finish()
                }
            }
        }
        if (audio != null && report.getBoolean("learningOff106") && report.getBoolean("localOnly106") &&
            report.getBoolean("played106"))
            audio.save(report) { main { current() && service.run60 == null } }
    }

    // AudioTrack output from this visit only. The arrays belong to the voice
    // engine. Never mutate them or write an incomplete or mismatched recording.
    private class VisitAudio(private val file: File) {
        private val clips = mutableListOf<Triple<String,ShortArray,Int>>()
        private var invalid = false
        private var confirmed = false
        fun collect(text: String, pcm: ShortArray, rate: Int) {
            if (invalid) return
            if (confirmed || clips.size >= 24 || pcm.isEmpty() || rate <= 0 ||
                clips.sumOf { it.second.size.toLong() } + pcm.size > 1_500_000 ||
                clips.firstOrNull()?.third?.let { it != rate } == true) invalid = true
            else clips += Triple(text,pcm,rate)
        }
        fun confirm(expected: List<String>) {
            if (confirmed || clips.isEmpty() || clips.map { it.first } != expected) invalid = true
            confirmed = true
        }
        fun save(output: Bundle, current: () -> Boolean) {
            if (!confirmed || invalid || !current() || !file.createNewFile()) return
            var complete = false
            try {
                file.outputStream().buffered().use { out ->
                    for ((_,pcm,_) in clips) for (value in pcm) {
                        out.write(value.toInt() and 255)
                        out.write(value.toInt() ushr 8 and 255)
                    }
                }
                if (!current()) return
                output.putInt("pcmRate106",clips.first().third)
                output.putInt("pcmSamples106",clips.sumOf { it.second.size })
                output.putInt("pcmClips106",clips.size)
                complete = true
            } finally { if (!complete) check(file.delete()) }
        }
    }

    // No blanket reset or restoration of prior permissions. Refuse existing
    // learning, personal state and foreign keys. Revoke just this visit's key.
    private fun temporaryLearning(key: String, current: () -> Boolean, run: (Snapshot80) -> Unit) {
        val context = host.targetContext
        fun transaction(from: Snapshot80? = null, edit: Edit80? = null): Snapshot80 {
            val ready = CountDownLatch(1)
            var outcome: Result<Snapshot80>? = null
            val receive: (Result<Snapshot80>) -> Unit = {
                outcome = it
                ready.countDown()
            }
            if (edit == null) Memory80.load(context,receive)
            else Memory80.edit(context,checkNotNull(from).revision,edit,current,callback = receive)
            check(ready.await(15,TimeUnit.SECONDS))
            return checkNotNull(outcome).getOrThrow()
        }
        val initial = transaction()
        check(!initial.learning && !initial.personal && initial.paths.isEmpty())
        val enabled = transaction(initial,Edit80.Learning(true))
        try {
            check(enabled.learning && enabled.paths.isEmpty() && enabled.routines.isEmpty())
            val granted = transaction(enabled,Edit80.Allow(key,true))
            try {
                check(granted.paths.keys == setOf(key) && granted.paths.getValue(key).isEmpty())
                run(granted)
            } finally {
                granted.clearBuffers()
                val latest = transaction()
                try {
                    check(!latest.personal && latest.learning && latest.paths.keys == setOf(key))
                    report.putInt("paths106",Paths82.count(latest.paths.getValue(key)))
                    val revoked = transaction(latest,Edit80.Allow(key,false))
                    check(revoked.paths.isEmpty() && revoked.routines.isEmpty())
                } finally { latest.clearBuffers() }
            }
        } finally {
            enabled.clearBuffers()
            val latest = transaction()
            try {
                check(!latest.personal && latest.learning)
                val closed = transaction(latest,Edit80.Learning(false))
                check(!closed.learning && !transaction().learning)
                report.putBoolean("learningOff106",true)
            } finally { latest.clearBuffers() }
        }
    }

    private class Evidence(private val output: Bundle, private val grant: Grant61) {
        private var first: ScreenIndex105? = null
        private var previous: ScreenIndex105? = null
        private var pending: Move60? = null
        private var switches = 0
        private var scrolls = 0
        private var restored = false
        private var verified = false
        private var heard = false

        fun observe(view: View60, move: Move60?, complete: Boolean): Boolean {
            if (verified || complete && move != null) return false
            val screen = Paths82.index105(grant,view) ?: return false
            val old = previous
            if (old == null) {
                inspect(output,view,grant)
                first = screen
            } else {
                val prior = pending ?: return false
                if (!Guard60.sameObservationWindow(old.view,view) || view.revision <= old.view.revision ||
                    !old.sameSections(screen)) return false
                when (prior.op) {
                    "down" -> {
                        if (prior != old.down || old.selected != screen.selected ||
                            !(if (old.vertical106 != null) old.pageDown106(screen) else old.shiftedTo(screen)))
                            return false
                        scrolls++
                    }
                    "up" -> {
                        if (prior != old.up106 || switches != 0 || scrolls != 1 || move != null ||
                            !complete || first?.topCheck106()?.invoke(screen) != true) return false
                        scrolls++
                        restored = true
                    }
                    "click" -> {
                        if (old.tabs.indexOfFirst { it.id == prior.id } != screen.selected) return false
                        switches++
                    }
                    else -> return false
                }
            }
            previous = screen
            pending = move
            verified = complete
            if (move == null) return complete
            val target = view.items.singleOrNull { it.id == move.id } ?: return false
            return move == Move60(move.op,target.id) && !target.pager105 &&
                Guard60.classify(target,move.op,grant,view) == Decision60.AUTO &&
                (move == screen.down || move == screen.up106 && switches == 0 && scrolls == 1 ||
                    move.op == "click" && target in screen.tabs && target.externalTab)
        }

        fun played(text: String): Boolean {
            val last = previous ?: return false
            heard = verified && pending == null && text.isNotBlank() && !VoicePrivacy96.secret(text) &&
                (last.example?.let { it in text } ?: true)
            return heard
        }

        fun report() {
            val start = first ?: return
            val last = previous ?: return
            val returned = restored || switches >= 2 && start.selected >= 0 && start.selected == last.selected &&
                start.sameSections(last)
            output.putBoolean("verified106",verified)
            output.putBoolean("played106",heard)
            output.putInt("switches106",switches)
            output.putInt("scrolls106",scrolls)
            output.putBoolean("returned106",returned)
            if (heard) output.putString("result104",when {
                returned -> "VISIT_RETURN_PLAYED"
                scrolls > 0 -> "VISIT_LIST_PARTIAL_PLAYED"
                else -> "VISIT_PARTIAL_PLAYED"
            })
        }
    }

    private fun talkReady(view: View): Boolean =
        if (view is ViewGroup) (0 until view.childCount).any { talkReady(view.getChildAt(it)) }
        else view is VoiceAction && view.isShown && view.isEnabled && view.text.toString() == "Mów"

    private fun await(timeout: Long, ready: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < until) {
            if (main(ready)) return
            SystemClock.sleep(120)
        }
        error("Visit deadline")
    }

    fun run(service: NavService, grant: Grant61, profile: MilaProfile, controller: Control60,
            owned: () -> Boolean, stopAvailable: () -> Boolean,
            listen: (((AccessibilityEvent,Long) -> Unit)?) -> Unit) {
        check(BuildConfig.BUILD_TYPE == "mobileQa" && profile.access96 == Access96.DEV &&
            PublicLearning94.extendedTabs(grant) && !profile.externalVoice && !profile.scribe)
        val now = SystemClock::elapsedRealtime
        val deadline = now() + 60_000
        val runtime = Runtime60(12,60_000,now = now)
        val visit = Explore83(grant,extended = true,steps = 12,discover105 = true)
        val permit = Handoff91.audio.permit()
        fun active() = service.run60 === controller && NavService.current === service &&
            !Handoff91.blocked && Handoff91.audio.valid(permit) && profile.identity90.current &&
            service.dailyUnlocked() && owned() && Registry61.current(service,grant) &&
            stopAvailable() && now() < deadline
        val actor = Hands60(service,permitted = ::active) { service.revision60 }
        fun observe(): View60? {
            if (!active() || actor.handoffRequired) return null
            val view = actor.observe(grant.pkg) ?: return null
            return view.takeIf { !it.dialog && !actor.transientStatusVisible &&
                Privacy91.windowAllowed(grant.pkg,it) && active() }
        }
        report.putString("result104","DISCOVERY_UNPROVEN")
        try {
            var pulse: Scroll106? = null
            val sent = main {
                val before = observe() ?: return@main null
                inspect(report,before,grant)
                if (!runtime.observe(before,grant)) return@main null
                val live = visit.options(before).filter { runtime.allows(before,it) }
                val move = visit.next(before,live,remainingMs = deadline - now()) ?: return@main null
                val target = before.items.singleOrNull { it.id == move.id } ?: return@main null
                if (move != Move60("down",target.id) || target.pager105 || move !in live ||
                    Guard60.classify(target,"down",grant,before) != Decision60.AUTO ||
                    move !in visit.options(before) || observe() != before) return@main null
                listen { event,revision ->
                    report.putInt("events106",report.getInt("events106") + 1)
                    if (service.run60 === controller && !Handoff91.blocked) {
                        val sample = runCatching { Scroll106.sample(event,revision) }.getOrNull()
                        if (sample != null && sample.box == target.box && sample.y in 1..sample.max)
                            report.putInt("bound106",report.getInt("bound106") + 1)
                        pulse?.observe(sample)
                        if (sample != null) {
                            report.putBoolean("direction106",sample.delta >= -1)
                            report.putBoolean("revision106",sample.revision > before.revision)
                        }
                        visit.scroll106(sample)
                    } else visit.stop()
                }
                runtime.sent(before,move)
                val sentAt = SystemClock.uptimeMillis()
                val dispatch = actor.perform(before,move)
                report.putString("dispatch106",dispatch.name)
                if (dispatch != Dispatch60.ACCEPTED) return@main null
                runtime.accepted(before,move)
                pulse = Scroll106(before,target.box,sentAt)
                visit.accepted106(before,move,sentAt)
                before to move
            } ?: return
            val (before,move) = sent
            // Wait for two matching, complete observations. No second dispatch on failure.
            SystemClock.sleep(650)
            val after = main { observe() } ?: return
            SystemClock.sleep(185)
            main {
                if (observe() != after || !runtime.observe(after,grant) || after.revision <= before.revision ||
                    !Guard60.sameObservationWindow(before,after)) return@main
                report.putBoolean("stable106",true)
                val old = Disclosure62.exposed(before).map { it.text }.toSet()
                val fresh = Disclosure62.exposed(after).map { it.text }.toSet()
                val source = Paths82.index105(grant,before)
                val destination = Paths82.index105(grant,after)
                report.putBoolean("afterIndex106",destination != null)
                report.putBoolean("eventProof106",pulse?.confirmed(after) == true)
                if (source != null && destination != null) {
                    report.putBoolean("pageProof106",source.pageDown106(destination))
                    report.putBoolean("reverse106",destination.vertical106?.ops?.contains("up") == true)
                    fun outer(v: View60, list: Item60?) = Disclosure62.exposed(v).filter {
                        it != list && it.state != "parent=" + list?.id
                    }
                    val a = outer(before,source.vertical106)
                    val b = outer(after,destination.vertical106)
                    report.putBoolean("fixed106",a == b)
                    report.putBoolean("fixedDetached106",a.map { it.copy(id = "") } == b.map { it.copy(id = "") })
                    report.putBoolean("listFixed106",source.vertical106?.copy(ops = emptyList()) ==
                        destination.vertical106?.copy(ops = emptyList()))
                    report.putBoolean("fieldFixed106",before.items.filter { it.editable }.map { it.id to it.box } ==
                        after.items.filter { it.editable }.map { it.id to it.box })
                }
                report.putInt("newLabels106",(fresh - old).count { it.isNotBlank() })
                report.putInt("sharedLabels106",(fresh intersect old).count { it.isNotBlank() })
                if (!visit.confirmed(before,after,move)) return@main
                report.putBoolean("confirmed106",true)
                val live = visit.options(after).filter { runtime.allows(after,it) }
                // Inspection is one approved down action. Only visit() can issue a return.
                report.putBoolean("returnOffered106",live.singleOrNull()?.op == "up")
                if (live.any { it.op != "up" } || visit.next(after,emptyList(),remainingMs = deadline - now()) != null ||
                    !visit.verified() || observe() != after) return@main
                val example = Paths82.index105(grant,after)?.example ?: return@main
                if (example.isNotBlank() && example in visit.summary() && active())
                    report.putString("result104","DISCOVERY_CONFIRMED")
            }
        } finally {
            main {
                listen(null)
                visit.stop()
                runtime.stop()
            }
        }
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        host.runOnMainSync { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
}
