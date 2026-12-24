package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityWindowInfo as Win
import java.io.File
import java.lang.ref.WeakReference

private const val DESKTOP = ScreenEvidence.HOME
private const val MAIL = "com.google.android.gm"
private const val CLOCK = "com.google.android.deskclock"
private const val SETTINGS = ScreenEvidence.SETTINGS
private const val TAG = "MilaWalk"

internal class WalkStart : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = WalkService.attached.get() ?: return
        when (intent.action) {
            "pl.accessos.WALK" -> service.start()
            "pl.accessos.CANCEL_WALK" -> service.cancel()
        }
    }
}

/** Special emulator build. All controls are derived from currently visible system views.
 * The only writable field is the Pixel Launcher's application search. */
internal class ExploreService : WalkService()
internal open class WalkService : AccessibilityService() {
    private val explore get() = this is ExploreService
    private val apps by lazy {
        if (explore) linkedMapOf("Calendar" to ScreenEvidence.CALENDAR,
            "Files" to ScreenEvidence.FILES, "Contacts" to ScreenEvidence.CONTACTS,
            "Settings" to SETTINGS)
        else linkedMapOf("Gmail" to MAIL, "Clock" to CLOCK, "Settings" to SETTINGS)
    }
    private val targets get() = apps.values.toSet() + DESKTOP
    companion object {
        internal var attached = WeakReference<WalkService>(null)
            private set
    }
    private val ui = Handler(Looper.getMainLooper())
    private val interrupt: () -> Unit = ::cancel
    private var running = false
    private var session = 0L
    private var planner: LivePlanner? = null
    private var turn: LocalTurn? = null
    private var declining = false
    private var panel: WalkPanel? = null
    private var questions = emptyList<String>()
    private var question = 0
    private var step = 0
    private val repeated = mutableSetOf<Pair<Evidence, String>>()
    private val voice get() = (applicationContext as AccessApp).liveVoice
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setOnAudioFocusChangeListener { if (it < 0 && running) cancel() }.build()
    }

    private fun safe() = Build.VERSION.SDK_INT == 36 && Build.HARDWARE == "ranchu" &&
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
        Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 &&
        Settings.Global.getInt(contentResolver, Settings.Global.WIFI_ON, 1) == 0 &&
        getSystemService(ConnectivityManager::class.java).activeNetwork == null &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
        getSystemService(PowerManager::class.java).isInteractive

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (Build.VERSION.SDK_INT < 33 || !safe() || !setCacheEnabled(false)) return
        if (serviceInfo.packageNames?.toSet() != targets ||
            targets.any { packageManager.getApplicationInfo(it,0).flags and ApplicationInfo.FLAG_SYSTEM == 0 }) return
        attached = WeakReference(this)
        Log.i(TAG, "available")
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() = cancel()
    override fun onUnbind(intent: Intent?): Boolean { disconnect(); return super.onUnbind(intent) }
    override fun onDestroy() { disconnect(); super.onDestroy() }
    private fun disconnect() { cancel(); if (attached.get() === this) attached.clear() }
    fun cancel() = end("cancel")
    private fun end(reason: String) {
        if (!running) return
        running = false
        if (LiveSetup.closeWalk === interrupt) LiveSetup.closeWalk = null
        session++
        turn?.cancel()
        turn = null
        ui.removeCallbacksAndMessages(null)
        voice.onRouteLost = null
        voice.stop()
        planner?.stop()
        planner = null
        audio.abandonAudioFocusRequest(focus)
        panel?.close()
        panel = null
        repeated.clear()
        questions = emptyList()
        Log.i(TAG,"end=$reason")
    }

    fun start() {
        if (LiveSetup.closeLive != null || LiveSetup.closeWalk != null) return
        if (running || !safe() || attached.get() !== this || !explore && LivePlanner.pairing(this) == null) return
        val f = File(filesDir, "walk.once")
        if (!f.isFile || f.length() !in 3..1800 || System.currentTimeMillis() - f.lastModified() !in 0..25000L) return
        val tasks = f.readLines().filter(String::isNotBlank)
        if (!f.delete() || tasks.size !in 1..5 || tasks.any { it.length > 240 || '@' in it }) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        LiveSetup.closeWalk = interrupt
        running = true
        declining = false
        session++
        question = 0
        questions = tasks
        Log.i(TAG,"begin tasks=" + questions.size)
        val overlay = WalkPanel(this, ::cancel)
        panel = overlay
        if (!overlay.show("Sprawdzam pulpit") || !running) return end("panel")
        voice.onRouteLost = ::cancel
        val run = session
        // Leave time for the spoken refusal before the QA recorder stops.
        later(if (explore) 112000 else 125000) {
            if (session == run) {
                turn?.cancel()
                turn = null
                decline("timeout", ScreenProblem.TIMEOUT)
            }
        }
        later(550) { beginQuestion() }
    }
    private fun later(ms: Long, work: () -> Unit) {
        val run = session
        ui.postDelayed({
            if (running && run == session) try {
                if (safe()) work() else end("offline-guard")
            } catch (_: Exception) {
                if (declining) end("error") else decline("error", ScreenProblem.FAILED)
            }
        }, ms)
    }

    private fun beginQuestion() {
        val key = LivePlanner.pairing(this) ?: return decline("unpaired", ScreenProblem.UNPAIRED)
        planner?.stop()
        planner = LivePlanner(key, questions[question])
        step = 0
        repeated.clear()
        Log.i(TAG, "task=" + (question + 1))
        if (explore) {
            val run = session
            turn = LocalTurn { done ->
                if (running && run == session && safe()) {
                    voice.say("Już sprawdzam.", 1f, {
                        if (running && run == session) Log.i(TAG, "waiting")
                    }) { done() }
                } else done()
            }.also { it.start() }
        }
        settle(null, null, 18)
    }

    private fun afterCue(work: () -> Unit) {
        val pending = turn ?: return work()
        val run = session
        pending.finish {
            if (running && run == session && turn === pending) {
                turn = null
                later(0, work)
            }
        }
    }

    // Errors never start a second question. A refusal is audible, but never
    // generates the "played" event used as evidence for a successful answer.
    private fun decline(reason: String, problem: ScreenProblem) {
        if (!running || declining) return
        if (!explore || !safe()) return end(reason)
        declining = true
        val message = problem.speechFor(planner?.scope)
        val run = ++session
        ui.removeCallbacksAndMessages(null)
        planner?.stop()
        planner = null
        panel?.update(if (problem == ScreenProblem.MULTIPLE) "Doprecyzuj" else "Nie udało się")
        if (!running || run != session) return
        later(12000) { end("audio-timeout") }
        afterCue {
            voice.say(message, 1f, {
                if (running && run == session) Log.i(TAG, "refusal=" + problem.name)
            }) { ok ->
                if (running && run == session) {
                    if (ok) Log.i(TAG, "refusal-played")
                    end(if (ok) reason else "audio-failed")
                }
            }
        }
    }

    private data class Option(val label: String, val caption: String, val answer: String? = null,
        val target: String? = null, val act: () -> Boolean = { false })
    private data class Evidence(val pkg: String, val window: Int, val labels: List<String>,
        val bounds: List<Rect>, val answers: List<String?>, val proof: ScreenEvidence?)
    private data class Screen(val evidence: Evidence, val actions: List<Option>) {
        fun frame() = NavFrame(actions.mapIndexed { i, it ->
            NavItem("n" + (i+1).toString().padStart(2,'0'), it.label, it.answer == null)
        }, false, true)
    }

    private fun settle(previous: Evidence?, expect: String?, attempts: Int, candidate: Evidence? = null) {
        val seen = capture()
        if (!running) return
        if (seen != null && seen.evidence.pkg != previous?.pkg && expect != null &&
            seen.evidence.pkg != expect) return decline("unexpected-window", ScreenProblem.SOURCE)
        val current = seen?.takeIf { it.actions.isNotEmpty() && it.evidence != previous &&
            (expect == null || expect == it.evidence.pkg) }
        if (current != null && current.evidence == candidate) return ask(current)
        if (attempts <= 0) return if (seen == null) decline("unavailable", ScreenProblem.UNAVAILABLE)
            else decline("unchanged", ScreenProblem.FIELD)
        later(170) { settle(previous,expect,attempts-1,current?.evidence) }
    }

    private fun ask(page: Screen) {
        if (++step > 8) return decline("limit", ScreenProblem.TIMEOUT)
        val frame = page.frame()
        if (!NavPolicy.valid(frame)) return decline("invalid", ScreenProblem.FIELD)
        val run = session
        val expected = page.evidence
        val client = planner ?: return decline("unpaired", ScreenProblem.UNPAIRED)
        client.decide(frame) { choice ->
            if (!running || run != session || planner !== client) return@decide
            val scope = client.scope
            if (explore && (choice == null || !ScreenEvidence.agrees(questions[question], scope))) {
                return@decide decline("declined", if (choice == null) ScreenProblem.FAILED else ScreenProblem.REQUEST)
            }
            // Ambiguity is a terminal result, even if the planner proposes another click.
            if (explore && choice?.op == "click" &&
                expected.proof?.resolve(questions[question],scope,null)?.problem == ScreenProblem.MULTIPLE) {
                return@decide afterCue {
                    if (capture()?.evidence != expected) decline("stale", ScreenProblem.CHANGED)
                    else decline("declined", ScreenProblem.MULTIPLE)
                }
            }
            if (choice == null || !NavPolicy.permits(frame,choice)) {
                if (!explore || choice?.op != "abort") return@decide decline("declined", ScreenProblem.FIELD)
                // An abort may mean more than one file or a time without
                // a date. Never derive even these explanations from a stale row.
                return@decide afterCue {
                    if (capture()?.evidence != expected) decline("stale", ScreenProblem.CHANGED)
                    else decline("declined", expected.proof?.resolve(questions[question], scope, null)?.problem
                        ?: ScreenProblem.FIELD)
                }
            }
            val index = frame.nodes.indexOfFirst { it.id == choice.id }
            val action = page.actions[index]
            if (explore && action.target != null && action.target != DESKTOP && action.target != ScreenEvidence.source(scope))
                return@decide decline("source", ScreenProblem.SOURCE)
            Log.i(TAG, "selected=" + choice.id + " op=" + choice.op)
            panel?.update(action.caption)
            later(500) {
                val fresh = capture()
                if (fresh == null || expected != fresh.evidence) {
                    if (explore && choice.op == "done" && fresh != null &&
                        fresh.evidence.pkg == expected.pkg && fresh.evidence.window == expected.window) {
                        // Only re-observe. Dropping the stale selection is mandatory.
                        settle(null, expected.pkg, 10)
                    } else if (fresh != null && fresh.evidence.pkg == DESKTOP && expected.pkg == DESKTOP &&
                        fresh.evidence.window == expected.window) {
                        Log.i(TAG,"replan")
                        settle(null,DESKTOP,10)
                    } else decline("stale", ScreenProblem.CHANGED)
                    return@later
                }
                if (!repeated.add(expected to choice.id)) return@later decline("cycle", ScreenProblem.FIELD)
                val next = fresh.actions[index]
                if (next.answer != null) afterCue { read(expected, next.answer, scope) }
                else if (next.act()) later(if (next.label.startsWith("Wyszukaj")) 1380 else 680) { settle(expected,next.target,18) }
                else decline("action-failed", ScreenProblem.FAILED)
            }
        }
    }

    private fun read(expected: Evidence, selected: String, scope: String?) {
        val run = session
        val text = if (explore) {
            if (capture()?.evidence != expected) return decline("stale", ScreenProblem.CHANGED)
            val result = expected.proof?.resolve(questions[question], scope, selected)
                ?: return decline("source", ScreenProblem.SOURCE)
            result.text ?: return decline("declined", result.problem ?: ScreenProblem.FIELD)
        } else selected
        var done = false
        fun verify() {
            if (!running || run != session || done) return
            if (capture()?.evidence != expected) return decline("changed", ScreenProblem.CHANGED)
            later(320) { verify() }
        }
        later(300) { verify() }
        val spoken = when (scope) {
            "file_date" -> PhoneSpeech.fileDay(text)
            "file_name" -> PhoneSpeech.fileName(text)
            else -> text
        }
        voice.say(spoken, 1.0f, { if (running && session == run) Log.i(TAG,"speech") }) { ok ->
            if (!running || session != run) return@say
            done = true
            if (!ok) return@say end("audio-failed")
            if (explore) {
                if (runCatching { capture()?.evidence }.getOrNull() != expected)
                    return@say decline("changed", ScreenProblem.CHANGED)
                if (ScreenEvidence.source(scope) != null) Log.i(TAG, "field=" + scope)
            }
            Log.i(TAG,"played")
            if (++question == questions.size) {
                panel?.update("Gotowe")
                later(800) { end("success") }
            } else {
                panel?.update("Sprawdzam dalej")
                later(560) { beginQuestion() }
            }
        }
    }

    private fun capture(): Screen? {
        if (Build.VERSION.SDK_INT < 33 || !safe() || isCacheEnabled) return null
        var root: Node? = null
        var keyboard = false
        var clockParent: Int? = null
        for (window in windows) {
            if (window.isInPictureInPictureMode || window.type == Win.TYPE_SPLIT_SCREEN_DIVIDER) return null
            if (window.type == Win.TYPE_INPUT_METHOD) { keyboard = true; continue }
            if (window.type == Win.TYPE_ACCESSIBILITY_OVERLAY) {
                if (window.getRoot(0)?.packageName?.toString() != packageName) return null
                continue
            }
            if (window.type != Win.TYPE_APPLICATION) {
                if (window.isFocused || window.isActive) return null
                continue
            }
            // Google Clock shows a passive, anchored tip over its own overflow menu.
            // Never ignore a separate dialog, a focused window or a different app.
            if (!window.isActive && !window.isFocused && window.parent != null &&
                window.getRoot(0)?.packageName?.toString() == CLOCK && clockParent == null) {
                clockParent = window.parent.id
                continue
            }
            if (root != null) return null
            root = window.getRoot(0) ?: return null
            if (root.windowId != window.id) return null
        }
        val tree = root ?: return null
        val pkg = tree.packageName?.toString() ?: return null
        if (clockParent != null && (pkg != CLOCK || tree.windowId != clockParent)) return null
        if (pkg !in targets || (keyboard && pkg != DESKTOP)) return null
        val nodes = mutableListOf<Node>()
        var complete = true
        fun walk(n: Node, depth: Int) {
            if (depth > 30 || nodes.size >= 420 || n.childCount >= 100) {
                complete = false
                return
            }
            if (n.packageName?.toString() != pkg || n.windowId != tree.windowId || n.isPassword || !n.isVisibleToUser) return
            nodes += n
            for (i in 0 until n.childCount) {
                val child = n.getChild(i,0)
                if (child == null) complete = false else walk(child, depth + 1)
            }
        }
        walk(tree,0)
        val options = mutableListOf<Option>()
        val bounds = mutableListOf<Rect>()
        fun offer(node: Node, choice: Option) {
            if (options.any { it.label == choice.label }) return
            val rect = Rect().also { node.getBoundsInScreen(it) }
            if (!rect.isEmpty && node.isEnabled && node.isVisibleToUser) {
                options += choice
                bounds += rect
            }
        }
        fun tap(node: Node, label: String, caption: String, target: String = pkg) {
            if (node.isClickable && node.isEnabled && !node.isEditable && node.actionList.any { it.id == Node.ACTION_CLICK })
                offer(node,Option(label,caption,target=target) { node.performAction(Node.ACTION_CLICK) })
        }
        var proof: ScreenEvidence? = null
        if (explore && pkg != DESKTOP) proof = explorePage(pkg, tree, nodes, complete, ::offer, ::tap)
        else when (pkg) {
            DESKTOP -> {
                launcher(tree, nodes, ::offer, ::tap)
                if (explore) proof = ScreenEvidence(pkg, options.mapNotNull { it.answer?.let(::listOf) }, complete)
            }
            MAIL -> mail(nodes, ::offer, ::tap)
            CLOCK -> clock(nodes, ::offer, ::tap)
            SETTINGS -> settings(nodes, ::offer, ::tap)
        }
        // A window can be active while the app still loads its content. A lone
        // system Home action must not look like a completed app transition.
        if (pkg != DESKTOP && options.isNotEmpty()) offer(tree, Option("Wróć na pulpit, aby znaleźć inną aplikację","Wracam na pulpit",target=DESKTOP) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        })
        return Screen(Evidence(pkg,tree.windowId,options.map { it.label },bounds,options.map { it.answer },proof), options)
    }

    private fun explorePage(pkg: String, root: Node, nodes: List<Node>, complete: Boolean,
                            offer: (Node,Option)->Unit, tap: (Node,String,String,String)->Unit): ScreenEvidence {
        val source = apps.entries.single { it.value == pkg }.key
        val sensitive = Regex("(?i)IMEI|serial number|phone number|MAC address|IP address|SIM status|EID|@|[0-9]{9}|^\\+|^EMULATOR[0-9]")
        var intact = complete
        val spaces = Regex("""[\s\p{Zs}]+""")
        val labels = nodes.mapNotNull { n ->
            val label = n.value().ifBlank { n.desc() }.replace(spaces," ")
            when {
                n.isEditable || label.isBlank() -> null
                label.length > 88 || sensitive.containsMatchIn(label) || "•" in label -> {
                    if (pkg == ScreenEvidence.FILES) intact = false
                    null
                }
                else -> n to label
            }
        }
        val blocked = nodes.filter { it.isCheckable || it.isEditable }.mapNotNull { it.parent }.toSet()
        val safeLinks = setOf("About phone","About emulated device","About tablet","System","Storage","Battery","Display & touch","Android version",
            "Sound & vibration","Languages","Date & time","Connected devices","Network & internet","Notifications","Apps",
            "Model","Model & hardware","Next","Skip","Not now","Got it","Close","Dismiss","Show roots",
            "Show navigation drawer","Open navigation drawer","Show navigation menu","Recent","Downloads",
            "Documents","Images","Audio","Videos","Today","Month","Schedule","Week","Day","Organize","Contacts")
        for ((n,label) in labels) {
            if (label !in safeLinks) continue
            var link = n
            for (i in 0..3) {
                if (link in blocked || link.isCheckable || link.isEditable || link.packageName.toString()!=pkg) break
                if (link.isClickable) {
                    tap(link,"$source • $label","$source • $label",pkg)
                    break
                }
                link = link.parent ?: break
            }
        }
        val list = nodes.firstOrNull { it.isScrollable && !it.isEditable }
        if (list != null) for ((action,label) in listOf(Node.ACTION_SCROLL_FORWARD to "Przewiń dalej",
            Node.ACTION_SCROLL_BACKWARD to "Przewiń wstecz")) {
            if (list.actionList.any { it.id==action })
                offer(list,Option("$source • $label",label,target=pkg) { list.performAction(action) })
        }
        offer(root,Option("$source • Wstecz","Cofam",target=null) { performGlobalAction(GLOBAL_ACTION_BACK) })
        val rows = mutableListOf<List<String>>()
        val seen = mutableSetOf<String>()
        // Retain distinct physical rows even if the bounded menu has already
        // deduplicated equal labels. Never join labels without a shared parent.
        for ((parent, entries) in labels.groupBy { it.first.parent }) {
            val cells = entries.map { it.second }
            val joined = parent != null && cells.size in 2..3 && cells.sumOf { it.length } < 85
            if (joined) rows += cells else rows.addAll(cells.map(::listOf))
            for ((n, label) in entries) {
                val line = if (joined) cells.joinToString(" • ") else label
                if (seen.size < 23 && seen.add(line)) offer(n,Option("$source • $line","Czytam ekran",line))
            }
        }
        return ScreenEvidence(pkg, rows, intact)
    }

    private fun Node.id() = viewIdResourceName.orEmpty().substringAfter(":id/")
    private fun Node.value() = text?.toString()?.trim().orEmpty()
    private fun Node.desc() = contentDescription?.toString()?.trim().orEmpty()
    private fun appName(name: String) = when(name) { "Settings" -> "Ustawienia"; "Clock" -> "Zegar"; else -> name }
    private fun launcher(root: Node, nodes: List<Node>, offer: (Node,Option)->Unit,
                         tap: (Node,String,String,String)->Unit) {
        val editor = nodes.firstOrNull { it.isEditable && it.id()=="input" && !it.isPassword &&
            it.packageName?.toString()==DESKTOP && nodes.any { entry -> entry.id()=="search_container_all_apps" } }
        val workspace = nodes.firstOrNull { it.id() == "workspace" }
        if (editor == null && workspace != null) {
            val rect = Rect().also { workspace.getBoundsInScreen(it) }
            offer(workspace, Option("Otwórz wyszukiwarkę aplikacji na pulpicie","Otwieram listę aplikacji",target=DESKTOP) {
                val path = Path().apply {
                    moveTo(rect.exactCenterX(),rect.height()*.59f)
                    lineTo(rect.exactCenterX(),rect.height()*.14f)
                }
                dispatchGesture(GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path,0,320)).build(),null,null)
            })
            if (explore) {
                nodes.filter { it.className.toString()=="android.widget.TextView" && it.id().isNotEmpty() &&
                    !it.isEditable && it.value().length in 2..75 && '@' !in it.value() }
                    .take(10).forEach { offer(it,Option("Home • "+it.value(),"Czytam pulpit",it.value())) }
            }
        }
        if (editor != null && editor.actionList.any { it.id == Node.ACTION_SET_TEXT }) {
            for ((name, _) in apps) if (!editor.value().equals(name,true)) {
                val title = appName(name)
                offer(editor,Option("Wyszukaj aplikację " + title,"Szukam • " + title,target=DESKTOP) {
                    editor.performAction(Node.ACTION_SET_TEXT, Bundle().apply {
                        putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,name)
                    })
                })
            }
        }
        for (n in nodes) {
            if (n.className?.toString() !in listOf("android.widget.TextView","android.widget.Button")) continue
            val label = n.value()
            val target = apps[label] ?: continue
            if (editor != null && editor.value().let { it in apps && it != label }) continue
            val title = appName(label)
            tap(n,"Otwórz " + title + " z ikony","Otwieram " + title,target)
        }
    }
    private fun mail(nodes: List<Node>,offer: (Node,Option)->Unit,tap: (Node,String,String,String)->Unit) {
        fun parent(node: Node, depth: Int): Node? {
            var n = node
            repeat(depth) {
                if (n.packageName?.toString() != MAIL || n.windowId != node.windowId) return null
                if (n.isClickable) return n
                n = n.parent ?: return null
            }
            return null
        }
        val folder = nodes.firstOrNull { it.id()=="conversation_list_folder_name" }?.value()
        val sent = nodes.firstOrNull { it.id()=="hub_drawer_label_title" && it.value() in setOf("Sent","Wysłane") }
        val drafts = nodes.firstOrNull { it.id()=="hub_drawer_label_title" && it.value() in setOf("Drafts","Szkice","Wersje robocze") }
        if (nodes.any { it.id()=="hub_drawer_label_container" }) {
            if (sent==null || drafts==null) return
            parent(sent,4)?.let { tap(it,"Otwórz folder Wysłane","Otwieram Wysłane",MAIL) }
            parent(drafts,4)?.let { tap(it,"Otwórz folder Szkice","Otwieram szkice",MAIL) }
            return
        }
        val opened = nodes.any { it.id()=="subject_and_folder_view" }
        if (!opened && folder != null && nodes.any { it.id()=="thread_list_view" }) {
            nodes.firstOrNull { it.desc() in setOf("Open navigation drawer","Otwórz panel nawigacji") }?.let {
                tap(it,"Pokaż foldery Gmaila • Wysłane, Szkice","Szukam folderu",MAIL)
            }
            if (folder in setOf("Drafts","Szkice","Wersje robocze")) {
                nodes.firstOrNull { it.id()=="subject" && it.parent?.id()=="viewified_conversation_item_view" &&
                    GmailRows.frame(listOf(it.value()))!=null }?.let {
                    val subject = GmailRows.frame(listOf(it.value()))!!.nodes.single().text
                    offer(it, Option("Odczytaj temat pierwszego szkicu Gmail","Czytam temat szkicu","Temat szkicu. " + subject))
                }
                return
            }
            if (folder !in setOf("Sent","Wysłane")) return
            nodes.filter { it.id() == "subject" && it.parent?.id() == "viewified_conversation_item_view" &&
                it.value().contains("AccessOS",true) && GmailRows.frame(listOf(it.value())) != null }
                .singleOrNull()?.let { subject ->
                    val row = subject.parent ?: return@let
                    if (row.isClickable) tap(row,"Otwórz wysłany mail testowy AccessOS","Otwieram list z Wysłanych",MAIL)
                    offer(subject,Option("Odczytaj tylko temat listu z listy Wysłane","Czytam temat listu",
                        "Temat wiadomości. " + GmailRows.frame(listOf(subject.value()))!!.nodes.single().text))
                }
            return
        }
        val header = nodes.singleOrNull { it.id()=="subject_and_folder_view" &&
            it.value().contains("AccessOS",true) } ?: return
        val back = Option("Wróć do listy, aby zmienić folder Gmaila (Szkice lub Wysłane)","Wracam do listy",target=MAIL) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        val text = nodes.filter { it.className?.toString()=="android.widget.TextView" &&
            it.id().isEmpty() && !it.isClickable && !it.isEditable && it.value().length in 25..300 &&
            it.value().contains("AccessOS",true) }.singleOrNull()
        if (text != null) {
            val body = GmailRows.frame(listOf(text.value()))?.nodes?.singleOrNull()?.text
            if (body != null) offer(text, Option("Przeczytaj treść wysłanego listu AccessOS z folderu Wysłane","Czytam wiadomość",body))
        }
        // A message can have a header before its WebView exposes readable text.
        // Never substitute a list snippet or make leaving the message depend on its body.
        offer(header,back)
    }

    private fun clock(nodes: List<Node>,offer: (Node,Option)->Unit,tap: (Node,String,String,String)->Unit) {
        val time = Regex("""(?:[01]?\d|2[0-3]):[0-5]\d""")
        val mainClock = nodes.any { it.id()=="cities" || (it.id()=="action_bar_title" && it.value()=="Clock") }
        val alarms = nodes.filter { it.id()=="digital_clock" && it.parent?.id()=="alarm_card_layout" &&
            time.containsMatchIn(it.value()) }
        if (!mainClock && alarms.isNotEmpty()) {
            alarms.take(2).forEachIndexed { index, alarm ->
                val match = time.find(alarm.value()) ?: return@forEachIndexed
                val parts = match.value.split(':')
                val h = parts[0].toInt()
                val hour = when {
                    alarm.value().endsWith("PM",true) -> h % 12 + 12
                    alarm.value().endsWith("AM",true) -> h % 12
                    else -> h
                }
                val label = hour.toString()+":"+parts[1]
                val toggle = nodes.singleOrNull { it.id()=="onoff" && it.isCheckable &&
                    it.parent == alarm.parent } ?: return@forEachIndexed
                val state = if (toggle.isChecked) "włączony" else "wyłączony"
                val name = if (index==0) "Pierwszy" else "Drugi"
                offer(alarm,Option(name+" budzik w Zegarze • godzina i stan","Sprawdzam budzik",
                    name+" budzik jest " + state + ". Ustawiona godzina to " + label + "."))
            }
        } else {
            nodes.firstOrNull { it.id()=="tab_menu_alarm" && !it.isSelected && it.isClickable }?.let {
                tap(it,"Pokaż budziki w Zegarze","Otwieram budziki",CLOCK)
            }
        }
    }
    private fun settings(nodes: List<Node>,offer: (Node,Option)->Unit,tap:(Node,String,String,String)->Unit) {
        val amount = Regex("""(\d{1,3})\s*%""")
        val onBatteryPage = nodes.any { it.id()=="title" && it.value() in setOf("Battery usage","Użycie baterii") }
        val level = nodes.firstOrNull { (it.id().contains("battery_percent") ||
            (onBatteryPage && it.id()=="usage_summary")) && amount.matches(it.value()) }
        if (level != null) {
            val n = amount.find(level.value())!!.groupValues[1].toInt()
            if (n in 0..100) offer(level,Option("Odczytaj poziom baterii w procentach","Odczytuję poziom baterii",
                "Poziom baterii to " + n + " procent."))
            val label = nodes.firstOrNull { it.id()=="title" && it.value()=="Battery Saver" }
            val state = nodes.firstOrNull { it.id()=="summary" && it.parent==label?.parent && it.value() in setOf("On","Off") }
            if (state!=null && label!=null) offer(state,Option("Sprawdź, czy włączono oszczędzanie baterii","Sprawdzam oszczędzanie",
                "Oszczędzanie baterii jest " + if (state.value()=="On") "włączone." else "wyłączone."))
            return
        }
        if (nodes.none { it.id()=="main_content_scrollable_container" }) return
        val title = nodes.firstOrNull { it.id()=="title" && it.value() in setOf("Battery","Bateria") &&
            Rect().also { r-> it.getBoundsInScreen(r) }.let { r -> r.top >= 400 && r.bottom < resources.displayMetrics.heightPixels-90 } }
        if (title != null) {
            val parent = title.parent?.parent
            if (parent!=null && parent.packageName?.toString()==SETTINGS && !parent.isCheckable)
                tap(parent,"Otwórz szczegóły baterii","Sprawdzam baterię",SETTINGS)
        }
        val list = nodes.firstOrNull { it.id() in setOf("recycler_view","main_content_scrollable_container") && it.isScrollable &&
            it.actionList.any { a -> a.id == Node.ACTION_SCROLL_FORWARD } }
        if (list != null && list.actionList.any { it.id == Node.ACTION_SCROLL_FORWARD }) {
            offer(list,Option("Przewiń listę Ustawień w dół, szukaj dalszych kategorii","Przewijam Ustawienia",target=SETTINGS) {
                list.performAction(Node.ACTION_SCROLL_FORWARD)
            })
        }
    }
}
