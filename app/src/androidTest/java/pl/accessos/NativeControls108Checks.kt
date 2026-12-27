package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Native Android actions on disposable controls in the existing QA activity.
 * No navigation grant, provider, microphone, system settings or saved values. */
internal object NativeControls108Checks {
    private const val LIGHT = "Oświetlenie"
    private const val LEVEL = "Natężenie"
    private data class Sample(val view: View60, val light: Node, val level: Node, val stop: Node)

    fun run(host: Instrumentation, report: Bundle) {
        val context = host.targetContext
        check(BuildConfig.BUILD_TYPE == "mobileQa" && context.packageName == "pl.accessos.qa" &&
            Build.VERSION.SDK_INT == 36 && Build.HARDWARE == "ranchu")
        fun isolated() = context.dailyUnlocked() && !Handoff91.blocked && !MilaVault.configured(context) &&
            AccountManager.get(context).accounts.isEmpty() &&
            Settings.Global.getInt(context.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0) == 1 &&
            checkNotNull(context.getSystemService(ConnectivityManager::class.java)).activeNetwork == null &&
            Settings.Secure.getString(context.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).isNullOrEmpty() &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED
        check(isolated())
        val activity = host.startActivitySync(Intent(context,DailyActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val automation = host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            lateinit var light: Switch
            lateinit var level: SeekBar
            lateinit var screen: Rect
            var clicks = 0
            host.runOnMainSync {
                val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as LinearLayout
                val scroll = (0 until root.childCount).map(root::getChildAt).filterIsInstance<ScrollView>().single()
                val body = scroll.getChildAt(0) as LinearLayout
                body.removeAllViews()
                light = Switch(activity).apply {
                    text = LIGHT
                    isSaveEnabled = false
                    minimumHeight = activity.ice(56)
                    setOnCheckedChangeListener { _, _ -> clicks++ }
                }
                level = SeekBar(activity).apply {
                    contentDescription = LEVEL
                    isSaveEnabled = false
                    minimumHeight = activity.ice(56)
                    max = 100
                    progress = 17
                }
                body.addView(light,-1,-2)
                body.addView(level,-1,-2)
                screen = activity.windowManager.maximumWindowMetrics.bounds
            }
            fun current(): Boolean {
                var open = false
                host.runOnMainSync {
                    open = !activity.isFinishing && !activity.isDestroyed && activity.hasWindowFocus() &&
                        light.isShown && level.isShown
                }
                return open && isolated()
            }
            fun observe(revision: Long): Sample {
                host.waitForIdleSync()
                automation.waitForIdle(150,3_000)
                check(current())
                val root = checkNotNull(automation.rootInActiveWindow)
                check(root.packageName?.toString() == context.packageName && root.windowId >= 0)
                val nodes = root.tree(context.packageName,root.windowId).toList()
                val toggle = nodes.single { it.className?.toString() == "android.widget.Switch" }
                val bar = nodes.single { it.className?.toString() == "android.widget.SeekBar" }
                val stop = nodes.single { it.text?.toString() == "Stop i powrót" && it.isClickable }
                check(listOf(toggle,bar,stop).all { it.refresh() && it.isEnabled && it.isVisibleToUser &&
                    it.windowId == root.windowId && it.packageName?.toString() == context.packageName })
                val items = listOf(checkNotNull(toggle.control108("n01")),checkNotNull(bar.control108("n02")))
                check(items[0].text == LIGHT && items[1].text == LEVEL)
                return Sample(View60(context.packageName,root.windowId,revision,screen.width(),screen.height(),items),
                    toggle,bar,stop)
            }
            fun exercise(move: Move60, revision: Long, initial: String, changed: String) {
                val before = observe(revision)
                val fresh = observe(revision)
                val proof = checkNotNull(ScreenReading60.capture(before.view,move.id))
                val label = if (move.op == "toggle") LIGHT else LEVEL
                val announcement = checkNotNull(proof.read(fresh.view))
                check(label in announcement && initial in announcement)
                val node = if (move.op == "toggle") fresh.light else fresh.level
                check(dispatchControl108(before.view,fresh.view,node,move,::current) == Dispatch60.ACCEPTED)
                val after = observe(revision+1)
                check(Guard60.applied(before.view,after.view,move) && proof.read(after.view) == null)
                val result = checkNotNull(ScreenReading60.capture(after.view,move.id))
                val updated = checkNotNull(result.read(observe(revision+1).view))
                check(label in updated && changed in updated && initial !in updated)
            }
            host.runOnMainSync { check(!light.isChecked && level.progress == 17) }
            exercise(Move60("toggle","n01"),1,"Wyłączone","Włączone")
            host.runOnMainSync { check(light.isChecked && clicks == 1 && level.progress == 17) }
            report.putString("switch108","VERIFIED")
            exercise(Move60("progress","n02","42"),2,"Wartość 17","Wartość 42")
            host.runOnMainSync { check(light.isChecked && clicks == 1 && level.progress == 42) }
            report.putString("slider108","VERIFIED")

            linkedSlider138(host,automation,level,screen,::current)
            report.putString("linkedSlider138","VERIFIED")

            // Press the activity's actual STOP at the final gate. A stale
            // authorization must never dispatch the pending second adjustment.
            val before = observe(3)
            val fresh = observe(3)
            var checks = 0
            val result = dispatchControl108(before.view,fresh.view,fresh.level,Move60("progress","n02","63")) {
                if (++checks == 2) {
                    check(fresh.stop.performAction(Node.ACTION_CLICK))
                    host.waitForIdleSync()
                }
                current()
            }
            check(checks == 2 && result == Dispatch60.STALE)
            host.runOnMainSync {
                check(activity.isFinishing && light.isChecked && clicks == 1 && level.progress == 42)
            }
            report.putString("stop108","REFUSED_AFTER_STOP")
        } finally {
            host.runOnMainSync { if (!activity.isFinishing && !activity.isDestroyed) activity.finish() }
        }
    }

    @android.annotation.TargetApi(36)
    private fun linkedSlider138(host: Instrumentation, automation: UiAutomation, level: SeekBar,
                                screen: Rect, current: () -> Boolean) {
        val pkg = host.targetContext.packageName
        val move = Move60("progress","n04","64")
        lateinit var body: LinearLayout
        lateinit var label: TextView
        lateinit var slider: SeekBar
        host.runOnMainSync {
            body = level.parent as LinearLayout
            slider = SeekBar(level.context).apply {
                id = View.generateViewId()
                isSaveEnabled = false
                minimumHeight = level.minimumHeight
                max = 100
                progress = 23
            }
            label = TextView(level.context).apply {
                text = "Kontrast"
                isSaveEnabled = false
                labelFor = slider.id
            }
            body.addView(label,-1,-2)
            body.addView(slider,-1,-2)
        }
        fun authorized(): Boolean {
            var visible = false
            host.runOnMainSync { visible = label.isShown && slider.isShown && slider.isEnabled }
            return visible && current()
        }
        fun settle() {
            host.waitForIdleSync()
            automation.waitForIdle(150,3_000)
            automation.clearCache()
            check(authorized())
        }
        fun observe(revision: Long, expected: String): Pair<View60,Node> {
            settle()
            val root = checkNotNull(automation.rootInActiveWindow)
            check(root.windowId >= 0)
            val nodes = root.tree(pkg,root.windowId).toList()
            val toggle = nodes.single { it.className?.toString() == "android.widget.Switch" }
            val bars = nodes.filter { it.className?.toString() == "android.widget.SeekBar" }
            val original = bars.single { it.contentDescription?.toString() == LEVEL }
            val bar = bars.single { it.contentDescription.isNullOrEmpty() }
            val caption = nodes.single { it.className?.toString() == "android.widget.TextView" &&
                it.text?.toString() == expected }
            check(listOf(toggle,original,caption,bar).all { it.refresh() && it.isEnabled &&
                it.isVisibleToUser && it.windowId == root.windowId && it.packageName?.toString() == pkg })
            check(bar.contentDescription.isNullOrEmpty() && bar.labeledByList.single() == caption)
            check(!caption.isClickable && !caption.isLongClickable && !caption.isEditable &&
                !caption.isScrollable && !caption.isFocused && !caption.isSelected && !caption.isHeading)
            val bounds = Rect().also { caption.getBoundsInScreen(it) }
            check(!bounds.isEmpty)
            val box = Box60(bounds.left,bounds.top,bounds.right,bounds.bottom)
            val passive = Item60("n03",checkNotNull(caption.text).toString(),"TextView","",box,emptyList())
            val control = checkNotNull(bar.control108(move.id))
            check(control.text == passive.text && control.text == expected && control.linkedLabel138 == box)
            val items = listOf(checkNotNull(toggle.control108("n01")),checkNotNull(original.control108("n02")),
                passive,control)
            val expectedView = View60(pkg,root.windowId,revision,screen.width(),screen.height(),items)
            val raw = expectedView.copy(items=items.dropLast(1)+control.copy(text="",linkedLabel138=null))
            val leaves = mapOf(passive.id to Leaf138(caption,1),move.id to Leaf138(bar,1))
            check(projectControlLabels138(raw,leaves+(move.id to Leaf138(bar,2))) == raw)
            val projected = projectControlLabels138(raw,leaves)
            check(projected == expectedView)
            return projected to bar
        }
        try {
            val (old,_) = observe(4,"Kontrast")
            val (confirmed,handle) = observe(4,"Kontrast")
            val prior = checkNotNull(ScreenReading60.capture(old,move.id))
            val announcement = checkNotNull(prior.read(confirmed))
            check("Kontrast" in announcement && "Wartość 23" in announcement)
            check(HandsPolicy60.nativeControl108(old,confirmed,move,checkNotNull(handle.control108(move.id))))

            // Both snapshots still agree. Only the live node can invalidate the old link.
            host.runOnMainSync { label.labelFor = View.NO_ID }
            settle()
            check(handle.refresh() && handle.labeledByList.isEmpty())
            check(dispatchControl108(old,confirmed,handle,move,::authorized) == Dispatch60.STALE)
            host.runOnMainSync {
                check(slider.progress == 23)
                label.text = "Nasycenie"
                label.labelFor = slider.id
            }
            val (before,_) = observe(6,"Nasycenie")
            val (fresh,bar) = observe(6,"Nasycenie")
            check(prior.read(fresh) == null)
            val proof = checkNotNull(ScreenReading60.capture(before,move.id))
            val spoken = checkNotNull(proof.read(fresh))
            check("Nasycenie" in spoken && "Wartość 23" in spoken)
            check(dispatchControl108(before,fresh,bar,move,::authorized) == Dispatch60.ACCEPTED)
            val (after,_) = observe(7,"Nasycenie")
            check(Guard60.applied(before,after,move) && proof.read(after) == null)
            val result = checkNotNull(ScreenReading60.capture(after,move.id))
            val updated = checkNotNull(result.read(observe(7,"Nasycenie").first))
            check("Nasycenie" in updated && "Wartość 64" in updated && "Wartość 23" !in updated)
            host.runOnMainSync { check(slider.progress == 64) }
        } finally {
            host.runOnMainSync { body.removeView(slider); body.removeView(label) }
        }
    }

    private fun Node.tree(pkg: String, window: Int): Sequence<Node> = sequence {
        check(packageName?.toString() == pkg && windowId == window)
        yield(this@tree)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.tree(pkg,window)) }
    }
}
