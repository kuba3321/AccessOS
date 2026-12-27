package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.widget.EditText
import org.json.JSONArray
import org.json.JSONObject

/** Probes the native editor with the instrumentation connection on a disposable offline AVD. */
internal object Editor101Checks {
    private const val HINT = "Wpisz pytanie"
    private const val CHANGED_HINT = "Inne pole tekstowe"
    private const val FIELD = "n01"
    private val payload = "Zwykły opis. ".repeat(200).take(1999) + "ą"

    private const val REQUEST = "W który dzień najlepiej wybrać się na spokojny spacer po parku, żeby zobaczyć kwitnące drzewa i odpocząć w cieniu?"
    private const val GOAL = "W aplikacji Próba wpisz do pola pytania „$REQUEST” i pozostaw bez wysyłania."

    fun run(host: Instrumentation, report: Bundle, wire:String?=null) {
        val context = host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
        check(context.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null)
        check(Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).isNullOrEmpty())
        for (permission in listOf(Manifest.permission.INTERNET, Manifest.permission.RECORD_AUDIO)) {
            check(context.checkSelfPermission(permission) == PackageManager.PERMISSION_DENIED)
        }

        val activity = host.startActivitySync(Intent(context, DailyActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val automation = host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            lateinit var editor: EditText
            lateinit var screen: Rect
            var submitted = false
            host.runOnMainSync {
                // Mount the production field without pairing the bridge or connecting a model.
                val home = HomeView(activity, source = DialogueSource.LOCAL,
                    onCommand = { submitted = true })
                activity.setContentView(home)
                editor = home.editors().single { it.hint?.toString() == HINT }
                editor.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                    override fun onGlobalLayout() {
                        if (editor.width == 0 || editor.height == 0) return
                        editor.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        editor.requestRectangleOnScreen(Rect(0, 0, editor.width, editor.height), true)
                    }
                })
                screen = activity.windowManager.maximumWindowMetrics.bounds
            }
            check(screen.left == 0 && screen.top == 0)
            val before = observed(automation, context.packageName, screen, HINT, null).view

            // The optional response is untrusted. Only the exact prepared
            // harmless synthetic text may reach the isolated test editor.
            val remote=wire?.let {
                val bytes=java.util.Base64.getUrlDecoder().decode(it)
                check(bytes.size in 1..900)
                val frames=mutableListOf<MilaFrame>()
                MilaWire.stream(bytes.inputStream()){ frame -> frames.add(frame) }
                check(frames.map{f->f.type}==listOf("step","done"))
                frames.first().value
            }
            val expected=if(remote==null)payload else REQUEST
            val staleMove = propose(before,remote)

            host.runOnMainSync { editor.hint = CHANGED_HINT }
            val changed = observed(automation, before.pkg, screen, CHANGED_HINT, null)
            check(changed.view.window == before.window)
            check(dispatchEditor60(before, changed.view, changed.node, staleMove, true) { true } == Dispatch60.STALE)
            host.runOnMainSync { check(editor.text.isEmpty()) { "Zapis mimo zmienionego pola" } }

            host.runOnMainSync { editor.hint = HINT }
            // Request a new sample after restoring the editor. Dispatch the operation only once.
            val current = observed(automation, before.pkg, screen, HINT, null, revision = 2L)
            val move = propose(current.view,remote)
            val fresh = observed(automation, before.pkg, screen, HINT, null, revision = 2L)
            check(dispatchEditor60(current.view, fresh.view, fresh.node, move, false) { true } == Dispatch60.STALE)
            host.runOnMainSync { check(editor.text.isEmpty()) { "Zapis bez uzgodnienia wersji 101" } }
            // A cancellation arriving between preflight and the last native call
            // must still win. The following acceptance is a separate, live grant.
            var reads=0
            check(dispatchEditor60(current.view,fresh.view,fresh.node,move,true) { ++reads == 1 } != Dispatch60.ACCEPTED)
            check(reads == 2)
            host.runOnMainSync { check(editor.text.isEmpty() && !submitted) }
            report.putBoolean("cancelBeforeDispatch",true)
            val renewed=observed(automation, before.pkg, screen, HINT, null, revision = 4L)
            val accepted=propose(renewed.view,remote)
            val rechecked=observed(automation, before.pkg, screen, HINT, null, revision = 4L)
            check(dispatchEditor60(renewed.view, rechecked.view, rechecked.node, accepted, true) { true } == Dispatch60.ACCEPTED)
            val after = observed(automation, before.pkg, screen, HINT, expected, revision = 5L).view
            check(Guard60.applied(renewed.view, after, accepted, extendedEditor = true))
            host.runOnMainSync { check(editor.text.toString() == expected && !submitted) }
            report.putString("editor101", "PASS / ACTION_SET_TEXT / odczyt "+expected.length+" znaków / STALE po zmianie pola / wire="+(remote!=null))
        } finally {
            host.runOnMainSync { activity.finishAndRemoveTask() }
        }
    }

    private fun propose(before: View60, remote:String?): Move60 {
        val goal=if(remote==null)payload else GOAL
        // This fixture grant belongs only to the wire/local component checks in RAM.
        val grant = Grant61(before.pkg, "synthetic", 1L, "Próba", Access61.NAV)
        val task = Task50(goal, listOf("app_${grant.alias}")).apply { acceptControl101(SystemClock.elapsedRealtime()) }
        val phase = JSONObject().put("context", JSONArray()).put("next", "")
        val packet = Wire60.packet(task, 1, grant.alias, before, emptyList(), null,
            grant, phase, editorRanges101 = true).getJSONObject("screen")
        check(packet.getJSONArray("nodes").getJSONObject(0).getString("state") == Fields63.WRITE_ONLY101)
        val proposal = JSONObject().put("op", "set_text").put("id", FIELD)
            .put("start", 0).put("end", Fields63.LONG_LIMIT)
        return Wire60.authorized(remote ?: proposal.toString(), before, packet, goal).also {
            check(it.value == (if(remote==null)payload else REQUEST) && it.id==FIELD && it.op=="set_text")
        }
    }

    private data class Sample(val node: Node, val view: View60)

    private fun observed(automation: UiAutomation, pkg: String, screen: Rect, hint: String,
                         expectedText: String?, revision: Long = 1L): Sample {
        val deadline = SystemClock.elapsedRealtime() + 8_000L
        do {
            val root = automation.rootInActiveWindow
            if (root?.packageName?.toString() == pkg) {
                val node = root.editors().singleOrNull()
                if (node != null && node.refresh() && node.isVisibleToUser && node.isEnabled &&
                    node.hintText?.toString() == hint && node.packageName?.toString() == pkg &&
                    HandsPolicy60.safeInput(node.inputType, node.isPassword, node.isAccessibilityDataSensitive)) {
                    val content = node.text?.toString()?.takeUnless { node.isShowingHintText || it.isEmpty() }
                    val bounds = Rect().apply(node::getBoundsInScreen)
                    if (content == expectedText && !bounds.isEmpty && screen.contains(bounds) &&
                        node.actionList.any { it.id == Node.AccessibilityAction.ACTION_SET_TEXT.id }) {
                        val field = Item60(FIELD, hint, "EditText", "editable",
                            Box60(bounds.left, bounds.top, bounds.right, bounds.bottom), listOf("set_text"),
                            editable = true, emptyEditor = content == null, editorText = content, editorHint = hint)
                        return Sample(node, View60(pkg, node.windowId, revision, screen.width(), screen.height(), listOf(field)))
                    }
                }
            }
            SystemClock.sleep(60L)
        } while (SystemClock.elapsedRealtime() < deadline)
        error("Brak świeżego odczytu pola z Androida dla etapu $revision")
    }

    private fun Node.editors(): Sequence<Node> = sequence {
        if (isEditable && className?.toString() == "android.widget.EditText") yield(this@editors)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.editors()) }
    }

    private fun View.editors(): Sequence<EditText> = sequence {
        if (this@editors is EditText) yield(this@editors)
        if (this@editors is ViewGroup) {
            for (index in 0 until childCount) yieldAll(getChildAt(index).editors())
        }
    }
}
