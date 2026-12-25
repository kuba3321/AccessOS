package pl.accessos

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.TargetApi
import android.app.KeyguardManager
import android.graphics.Path
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action
import android.view.accessibility.AccessibilityWindowInfo as Window

/** Called by the authorised coordinator. Android handles never live beyond a single call. */
internal class Hands60(private val service: AccessibilityService, private val revision: () -> Long) : Observation60, Actuator60 {
    override val capabilities = setOf("home","back","click","long","toggle","set_text","progress","up","down","left","right","tap")
    override fun observe(pkg: String): View60? = try {
        if (Build.VERSION.SDK_INT < 34) null else inspect(pkg, null)?.view
    } catch (_: RuntimeException) { null }

    override fun dispatch(before: View60, move: Move60): Dispatch60 {
        if (Build.VERSION.SDK_INT < 34 || move.op !in capabilities) return Dispatch60.UNSUPPORTED
        val fresh = inspect(before.pkg, move.id) ?: return Dispatch60.STALE
        if (!HandsPolicy60.permits(before, fresh.view, move) || revision() != before.revision) return Dispatch60.STALE
        val accepted = when (move.op) {
            "home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            "tap" -> tap(move.box ?: return Dispatch60.STALE, fresh.surface)
            else -> act(fresh.node ?: return Dispatch60.STALE, move)
        }
        return if (accepted) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
    }

    private data class Surface(val target: Layer60, val display: Box60, val inner: Box60,
        val blocked: List<Box60>, val dialog: Boolean)
    private data class Capture(val view: View60, val surface: Surface, val node: Node?)
    private fun Rect.box() = Box60(left, top, right, bottom)

    @TargetApi(34)
    private fun displayWindows(): WindowManager? {
        val display = service.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val context = service.createWindowContext(display, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        return context.getSystemService(WindowManager::class.java)
    }

    private val manager by lazy { if (Build.VERSION.SDK_INT >= 34) displayWindows() else null }

    @TargetApi(34)
    private fun foreground(pkg: String): Pair<Surface, Node>? {
        if (service.isCacheEnabled ||
            service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
            service.getSystemService(PowerManager::class.java)?.isInteractive != true) return null
        val metrics = manager?.maximumWindowMetrics ?: return null
        val screen = metrics.bounds.box()
        if (screen.left != 0 || screen.top != 0 || screen.right <= 0 || screen.bottom <= 0) return null
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val inner = Box60(bars.left, bars.top, screen.right - bars.right, screen.bottom - bars.bottom)
        val layers = mutableListOf<Layer60>()
        val blocked = mutableListOf<Box60>()
        var root: Node? = null
        for (window in service.windows.sortedByDescending { it.layer }) {
            if (window.displayId != Display.DEFAULT_DISPLAY || window.isInPictureInPictureMode) return null
            val rect = Rect().apply { window.getBoundsInScreen(this) }
            if (window.type == Window.TYPE_SYSTEM && !window.isActive && !window.isFocused &&
                (rect.bottom <= inner.top || rect.top >= inner.bottom ||
                    rect.right <= inner.left || rect.left >= inner.right)) {
                blocked += rect.box()
                continue
            }
            // Never inspect the keyboard or another system window. Read only root metadata
            // until the package, window stack and active foreground have been checked.
            val overlay = window.type == Window.TYPE_ACCESSIBILITY_OVERLAY
            if ((!overlay && window.type != Window.TYPE_APPLICATION) || rect.isEmpty) return null
            val node = window.getRoot(0) ?: return null
            if (node.windowId != window.id) return null
            val owner = node.packageName?.toString() ?: return null
            if (owner != (if (overlay) service.packageName else pkg)) return null
            if (window.isActive) root = node
            layers += Layer60(window.id, owner, rect.box(), window.isActive, window.isFocused, overlay, window.parent?.id)
        }
        val target = HandsPolicy60.target(layers, pkg, service.packageName) ?: return null
        val front = root ?: return null
        if (front.windowId != target.id) return null
        blocked += layers.takeWhile { it != target }.map { it.box }
        val dialog = layers.last() != target || target.box.left > inner.left || target.box.right < inner.right ||
            target.box.top > inner.top || target.box.bottom < inner.bottom ||
            front.className?.toString()?.endsWith("Dialog") == true
        return Surface(target, screen, inner, blocked, dialog) to front
    }

    @TargetApi(34)
    private fun inspect(pkg: String, requested: String?): Capture? {
        val rev = revision()
        val (surface, root) = foreground(pkg) ?: return null
        val window = surface.target.id
        val items = mutableListOf<Item60>()
        var selected: Node? = null
        var visited = 0

        fun visit(node: Node, depth: Int, parent: String): Boolean {
            if (++visited > 512 || depth > 32 || node.windowId != window || node.packageName?.toString() != pkg ||
                !HandsPolicy60.safeInput(node.inputType, node.isPassword, node.isAccessibilityDataSensitive)) return false
            var context = parent
            if (node.isVisibleToUser) {
                val rect = Rect().apply { node.getBoundsInScreen(this) }
                val area = surface.target.box
                if (rect.intersect(area.left, area.top, area.right, area.bottom) &&
                    rect.intersect(0, 0, surface.display.right, surface.display.bottom) && !rect.isEmpty) {
                    val text = listOfNotNull(node.text, node.contentDescription, node.hintText)
                        .map { it.toString().trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")
                    val actions = node.actions60().keys.toList()
                    val state = node.state60()
                    if (text.isNotEmpty() || actions.isNotEmpty() || state.isNotEmpty()) {
                        if (items.size >= 160 || text.length > 512) return false
                        val id = "n" + (items.size + 1).toString().padStart(2, '0')
                        val role = node.className?.toString()?.substringAfterLast('.') ?: "View"
                        val tags = if (parent.isEmpty()) state else "parent=$parent $state".trim()
                        if (tags.length > 160 || role.length > 64) return false
                        items += Item60(id, text, role, tags, rect.box(), actions)
                        if (id == requested) selected = node
                        context = id
                    }
                }
            }
            val count = node.childCount
            if (count !in 0..256) return false
            for (index in 0 until count) {
                if (!visit(node.getChild(index, 0) ?: return false, depth + 1, context)) return false
            }
            return true
        }

        if (!visit(root, 0, "") || foreground(pkg)?.first != surface || revision() != rev) return null
        val view = View60(pkg, window, rev, surface.display.right, surface.display.bottom, items.toList(), surface.dialog)
        return Capture(view, surface, selected)
    }

    @TargetApi(34)
    @Suppress("DEPRECATION")
    private fun Node.state60() = buildList {
        if (!isEnabled) add("disabled")
        if (isCheckable) add("checked=$isChecked")
        if (isSelected) add("selected")
        if (isEditable) add("editable")
        if (isFocused) add("focused")
        if (isHeading) add("heading")
        rangeInfo?.let { add("range=${it.min}..${it.max} current=${it.current}") }
        stateDescription?.let { add(it.toString()) }
    }.joinToString(" ")

    private fun Node.actions60(): Map<String, Int> {
        if (!isEnabled) return emptyMap()
        val supported = actionList.map { it.id }.toSet()
        val ops = linkedMapOf<String, Int>()
        fun offer(op: String, action: Action) {
            if (action.id in supported) ops[op] = action.id
        }
        offer(if (isCheckable) "toggle" else "click", Action.ACTION_CLICK)
        offer("long", Action.ACTION_LONG_CLICK)
        offer("up", Action.ACTION_SCROLL_UP)
        offer("down", Action.ACTION_SCROLL_DOWN)
        offer("left", Action.ACTION_SCROLL_LEFT)
        offer("right", Action.ACTION_SCROLL_RIGHT)
        // Android's logical forward/backward actions need a known axis.
        val horizontal = className?.toString()?.endsWith("HorizontalScrollView") == true
        val next = if (horizontal) "right" else "down"
        val prev = if (horizontal) "left" else "up"
        if (isScrollable && ops.keys.none { it in listOf("up", "down", "left", "right") }) {
            offer(next, Action.ACTION_SCROLL_FORWARD)
            offer(prev, Action.ACTION_SCROLL_BACKWARD)
        }
        if (isEditable) offer("set_text", Action.ACTION_SET_TEXT)
        if (rangeInfo != null) offer("progress", Action.ACTION_SET_PROGRESS)
        return ops
    }

    private fun act(node: Node, move: Move60): Boolean {
        val action = node.actions60()[move.op] ?: return false
        val args = when (move.op) {
            "set_text" -> {
                if (node.maxTextLength >= 0 && move.value.length > node.maxTextLength) return false
                Bundle().apply { putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, move.value) }
            }
            "progress" -> {
                val info = node.rangeInfo ?: return false
                if (!HandsPolicy60.progress(move.value, info.min, info.max,
                    info.type == Node.RangeInfo.RANGE_TYPE_INT)) return false
                Bundle().apply { putFloat(Node.ACTION_ARGUMENT_PROGRESS_VALUE, move.value.toFloat()) }
            }
            else -> null
        }
        return node.performAction(action, args)
    }

    @TargetApi(34)
    private fun tap(box: Box60, surface: Surface): Boolean {
        if (!HandsPolicy60.clear(box, surface.target.box, surface.blocked, surface.inner)) return false
        val path = Path().apply {
            moveTo((box.left + (box.right - box.left) / 2).toFloat(),
                (box.top + (box.bottom - box.top) / 2).toFloat())
        }
        val gesture = GestureDescription.Builder().setDisplayId(Display.DEFAULT_DISPLAY)
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build()
        return service.dispatchGesture(gesture, null, null)
    }
}
