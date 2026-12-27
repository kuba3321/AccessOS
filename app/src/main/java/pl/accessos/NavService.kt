package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.lang.ref.WeakReference

// NavSurface 0.5 remains fixture-only. A short-lived 0.6 grant has a separate surface.
internal class NavService : AccessibilityService(), NavSurface {
    companion object {
        @Volatile private var connected = WeakReference<NavService>(null)
        val current: NavService? get() = connected.get()
        // A rebind changes this identity even if Android retains the service instance.
        val connection106:Any? get() = connected.takeIf { it.get()!=null }
        private const val PREFIX = "$NAV_PACKAGE:id/"
    }

    private var revision = 0L
    @Volatile var revision60=0L
        private set
    var run60:Control60?=null
    var handoff91: Handoff91Navigation? = null
    fun scope60(pkg:String?){
        require(pkg==null || !Handoff91.blocked && run60!=null && Registry61.grants(this).values.any{it.pkg==pkg})
        val info=serviceInfo
        info.packageNames=arrayOf(pkg?:NAV_PACKAGE)
        serviceInfo=info
        ++revision60
    }
    var run50:Control50?=null
    private val lab get()=packageName==NAV_ASSISTANT && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0
    fun signed50()=runCatching {
        packageManager.checkSignatures(packageName,NAV_PACKAGE)==PackageManager.SIGNATURE_MATCH
    }.getOrDefault(false)

    override fun onServiceConnected() {
        super.onServiceConnected()
        disconnect()
        if (Build.VERSION.SDK_INT < 33 || (!lab && BuildConfig.BUILD_TYPE !in setOf("pilot","mobileQa"))) return
        val required = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        try {
            val info = serviceInfo ?: return
            if (info.packageNames?.singleOrNull() == NAV_PACKAGE &&
                info.flags and required == required && setCacheEnabled(false)) {
                connected = WeakReference(this)
            }
        } catch (_: RuntimeException) {
            disconnect()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (Handoff91.blocked) return
        if (run60!=null && event!=null && event.packageName?.toString()==serviceInfo?.packageNames?.singleOrNull() &&
            Guard60.boundary(event.eventType,event.contentChangeTypes)) {
            ++revision60
            if (event.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED)
                run60?.scroll106(event,revision60)
            run60?.settling?.event(event.eventType,event.contentChangeTypes,android.os.SystemClock.elapsedRealtime())
        }
        if ((lab || run50!=null) && event?.packageName?.toString() == NAV_PACKAGE) ++revision
    }

    override fun onInterrupt() { ++revision; handoff91?.cancel(); run60?.stop(); run50?.stop() }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        handoff91?.cancel()
        run60?.stop()
        run50?.stop()
        ++revision
        if (current === this) connected = WeakReference(null)
    }

    private data class Window(val layer: NavLayer, val root: AccessibilityNodeInfo)

    // packageNames filters events only. Inspect root metadata, never text or children,
    // until the package, signing identity, foreground and single-window checks pass.
    private fun foreground(): Window? {
        if (Handoff91.blocked || Build.VERSION.SDK_INT < 33 || current !== this || isCacheEnabled ||
            (!lab && run50?.enabled()!=true) ||
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            getSystemService(PowerManager::class.java)?.isInteractive != true ||
            packageManager.checkSignatures(packageName, NAV_PACKAGE) != PackageManager.SIGNATURE_MATCH) return null
        val candidates = mutableListOf<Window>()
        for (window in windows.sortedByDescending { it.layer }) {
            if (window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                window.type == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER ||
                window.isInPictureInPictureMode) return null
            val app = window.type == AccessibilityWindowInfo.TYPE_APPLICATION
            val front = window.isFocused || window.isActive
            // VoiceInteractionSession can appear as type -1. Ignore passive system bars,
            // but never exempt a foreign accessibility overlay on size or focus alone.
            val accessibility = window.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY
            if (!app && !accessibility && !front && window.type != -1) continue
            if (!app && !accessibility && window.type != -1 &&
                window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return null
            val root = window.getRoot(0) ?: return null
            if (root.windowId != window.id) return null
            val pkg=root.packageName?.toString()
            val owner=when(pkg){
                NAV_PACKAGE->NavOwner.FIXTURE
                packageName->NavOwner.ASSISTANT
                else->NavOwner.OTHER
            }
            candidates.add(Window(NavLayer(window.id, owner, front, overlay = !app), root))
        }
        val target = NavPolicy.target(candidates.map { it.layer }) ?: return null
        return candidates.single { it.layer == target }
    }

    // Only the coordinator can request this fixed launcher. No model-supplied Intent,
    // component, URI, extras, permission grant or automatic relaunch.
    fun launchFixture(expected: NavSnapshot): Boolean = try {
        val intent = packageManager.getLaunchIntentForPackage(NAV_PACKAGE)
        if (intent?.component?.packageName != NAV_PACKAGE ||
            !NavPolicy.permits(expected.frame, NavStep("launch")) || !stillCurrent(expected)) false else {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            true
        }
    } catch (_: RuntimeException) {
        false
    }

    override fun recheck(expected: NavSnapshot):Boolean {
        val fresh = snapshot()
        val cause = when {
            fresh == null -> "unavailable"
            fresh.window != expected.window -> "window"
            fresh.revision != expected.revision -> "revision"
            fresh.frame != expected.frame -> "content"
            fresh.bounds != expected.bounds -> "layout"
            else -> return true
        }
        android.util.Log.i("MilaControl","refused=$cause")
        return false
    }

    override fun stillCurrent(expected: NavSnapshot): Boolean = try {
        NavPolicy.current(expected, foreground()?.layer, revision)
    } catch (_: RuntimeException) {
        false
    }

    override fun snapshot(): NavSnapshot? = try {
        inspect(null)?.view
    } catch (_: RuntimeException) {
        null
    }

    private data class Capture(val view: NavSnapshot, val control: AccessibilityNodeInfo? = null)

    private fun inspect(step: NavStep?): Capture? {
        if (Build.VERSION.SDK_INT < 33) return null
        val window = foreground() ?: return null
        val id = window.layer.id
        if (window.layer.owner != NavOwner.FIXTURE) {
            return Capture(NavSnapshot(NavFrame(emptyList(), scroll = false, opened = false), id, revision))
        }

        val labels = mutableListOf<NavItem>()
        val bounds = mutableListOf<Int>()
        var control: AccessibilityNodeInfo? = null
        var sawScroll = false
        var forward = false
        var visited = 0

        fun visit(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (++visited > 128 || depth > 16 || node.packageName?.toString() != NAV_PACKAGE ||
                node.windowId != id || node.isEditable || node.isPassword || node.isCheckable ||
                node.isLongClickable || (Build.VERSION.SDK_INT >= 34 && node.isAccessibilityDataSensitive)) return false
            if (!node.isVisibleToUser) return true
            val resource = node.viewIdResourceName
            if (resource?.startsWith(PREFIX) == true) {
                val name = resource.removePrefix(PREFIX)
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!node.isEnabled || rect.isEmpty) return false
                bounds.addAll(listOf(rect.left, rect.top, rect.right, rect.bottom))
                if (name == "scroll") {
                    if (sawScroll || node.className?.toString() != "android.widget.ScrollView") return false
                    sawScroll = true
                    forward = node.isScrollable && node.supports(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    if (forward && step?.op == "scroll") control = node
                } else {
                    if (node.childCount != 0 || labels.size >= 40) return false
                    val button = when (node.className?.toString()) {
                        "android.widget.TextView" -> false
                        "android.widget.Button" -> true
                        else -> return false
                    }
                    if (node.isClickable != button || button != node.supports(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return false
                    }
                    val label = node.text ?: return false
                    if (label.length !in 1..600) return false
                    labels.add(NavItem(name, label.toString(), button))
                    if (button && step?.op == "click" && step.id == name) control = node
                }
            } else if (node.isClickable || node.isScrollable) {
                return false
            }
            // Unlabelled layout containers and static decorations never enter the frame.
            if (node.childCount !in 0..128) return false
            for (index in 0 until node.childCount) {
                val child = node.getChild(index, 0) ?: return false
                if (!visit(child, depth + 1)) return false
            }
            return true
        }

        if (!visit(window.root, 0)) return null
        val view = NavSnapshot(NavFrame(labels.toList(), forward, opened = true), id, revision, bounds.toList())
        if (!NavPolicy.valid(view.frame) || !stillCurrent(view)) return null
        return Capture(view, control)
    }

    private fun AccessibilityNodeInfo.supports(action: Int) = actionList.any { it.id == action }

    override fun perform(expected: NavSnapshot, step: NavStep): Boolean {
        val action = when (step.op) {
            "click" -> AccessibilityNodeInfo.ACTION_CLICK
            "scroll" -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            else -> return false
        }
        if (!NavPolicy.permits(expected.frame, step)) return false
        return try {
            // Reacquire the target from an uncached tree. A stale Android handle or a
            // different view with a reused resource ID is never an authority to click.
            val fresh = inspect(step) ?: return false
            val control = fresh.control ?: return false
            if (fresh.view != expected) return false
            control.performAction(action)
        } catch (_: RuntimeException) {
            false
        }
    }
}
