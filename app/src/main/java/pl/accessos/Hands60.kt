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
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action
import android.view.accessibility.AccessibilityWindowInfo as Window

/** A passive leaf can expose its only spoken content as stateDescription.
 * Keep the original state in the observation so a changed status invalidates
 * the citation. Framework flags and parent references are never captions. */
internal object HandsStatus107 {
    private val flags = Regex("""(?i)\b(?:masked|disabled|interactive|selected|editable|focused|heading)\b""")

    fun label(item: Item60, description: String, webParent: String? = null): Item60 {
        // Only the parent assigned by this traversal can prefix a web status.
        // Never parse a parent reference out of the application's description.
        val expected = if (webParent == null) description else "parent=$webParent $description"
        if (description.length !in 1..64 || item.state != expected || item.text.isNotEmpty() ||
            item.role !in listOf("View", "TextView", "ProgressBar") || item.ops.isNotEmpty() ||
            item.editable || item.slider != null || item.pager105 || item.browse106 != null ||
            flags.containsMatchIn(description) || !LocalFrame106.publicText(description) ||
            PublicLearning94.title106(description) != description)
            return item
        return item.copy(text = description)
    }
}

internal class TabBar61 private constructor(private val rows: Int, private val columns: Int) {
    private val cells = mutableMapOf<Int, Item60>()
    private var selectedCount = 0
    private var invalid = false
    fun addExternal(row: Int, column: Int, item: Item60, selected: Boolean) {
        val flags = item.state.split(' ').filter { it.isNotBlank() && !it.startsWith("parent=") }
        if (selected) selectedCount++
        if (!tab(row, column, 1, 1, item.ops, selected) || item.editable || item.slider != null ||
            flags != (if (selected) listOf("selected") else emptyList()) ||
            item.text.length !in 1..48 || !Ground60.safeLabel(item.text) || Mask62.risk(item.text) ||
            cells.put(row * columns + column, item) != null) invalid = true
    }

    fun externalIds(group: List<Item60>): Set<String> {
        if (invalid || cells.size != rows * columns || selectedCount != 1 ||
            cells.values.distinctBy { it.text.trim().lowercase() }.size != cells.size) return emptySet()
        val boxes = mutableListOf<Box60>()
        for (item in cells.values) {
            if (group.singleOrNull { it.id == item.id } != item ||
                !HandsPolicy60.clear(item.box, item.box, boxes)) return emptySet()
            boxes += item.box
        }
        for (caption in group) {
            if (caption in cells.values) continue
            val owner = cells.values.singleOrNull { caption.state == "parent=" + it.id } ?: return emptySet()
            if (caption.ops.isNotEmpty() || caption.editable || caption.slider != null ||
                caption.role !in listOf("TextView", "ImageView") || caption.text != owner.text ||
                !HandsPolicy60.clear(caption.box, owner.box, emptyList())) return emptySet()
        }
        return cells.values.mapTo(mutableSetOf()) { it.id }
    }

    fun tab(row: Int, column: Int, height: Int, width: Int, actions: List<String>, selected: Boolean = false) =
        row in 0 until rows && column in 0 until columns && width == 1 && height == 1 &&
            (actions == listOf("click") || (selected && actions.isEmpty()))

    companion object {
        private val tabClasses = setOf("android.widget.TabWidget",
            "com.google.android.material.tabs.TabLayout", "android.support.design.widget.TabLayout",
            "androidx.appcompat.widget.ScrollingTabContainerView", "com.android.internal.widget.ScrollingTabContainerView")

        // Inspect the actual Android class before collapsing it to a generic View or Tab.
        fun tabOrigin(name:String,role:String):Boolean {
            if(role !in setOf("LinearLayout","FrameLayout","RelativeLayout","View","TextView"))return false
            return name.substringAfterLast('.') in setOf("LinearLayout","FrameLayout","RelativeLayout",
                "View","TextView","TabView","TabLayout\$TabView","ScrollingTabContainerView\$TabView")
        }

        fun from(name: String, rows: Int, columns: Int): TabBar61? {
            if (name !in tabClasses || !(rows == 1 && columns in 2..256 || columns == 1 && rows in 2..256)) return null
            return TabBar61(rows, columns)
        }
    }
}

// An input variation or a translated caption is never proof of a SearchView.
// Match the exact widget, its own editor resource and a framework text leaf.
private class SearchHost152(val name:String, val source:String, val bounds:Box60) {
    fun owns(node:Node,box:Box60):Boolean {
        val type=node.className?.toString()
        return node.viewIdResourceName==source &&
            (type=="$name\$SearchAutoComplete" || type=="android.widget.AutoCompleteTextView" ||
                type=="android.widget.EditText") &&
            node.childCount==0 && node.isEnabled && node.isVisibleToUser && node.isFocusable &&
            node.isEditable && !node.isCheckable && !node.isTextEntryKey && node.rangeInfo==null &&
            node.actionList.any { it.id==Action.ACTION_SET_TEXT.id } &&
            HandsPolicy60.clear(box,bounds,emptyList())
    }

    companion object {
        fun from(node:Node,name:String,pkg:String):SearchHost152? {
            val resource=when(name) {
                "android.widget.SearchView"->"android:id/search_src_text"
                "androidx.appcompat.widget.SearchView"->"$pkg:id/search_src_text"
                else->return null
            }
            if (!node.isVisibleToUser || !node.isEnabled || node.isEditable) return null
            val rect=Rect().apply { node.getBoundsInScreen(this) }
            return SearchHost152(name,resource,Box60(rect.left,rect.top,rect.right,rect.bottom))
        }
    }
}

@TargetApi(34)
private fun Node.currentSearch152(view:View60,field:Item60,
                                  key:HandsSearch176.Field?=null,service:AccessibilityService?=null):Boolean {
    if (!refresh() || windowId!=view.window || packageName?.toString()!=view.pkg ||
        !HandsPolicy60.safeInput(inputType,isPassword,isAccessibilityDataSensitive) ||
        (inputType and android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT ||
        (inputType and android.text.InputType.TYPE_MASK_VARIATION) !in setOf(
            android.text.InputType.TYPE_TEXT_VARIATION_NORMAL,android.text.InputType.TYPE_TEXT_VARIATION_FILTER) ||
        Perception62.role(className?.toString().orEmpty(),view.pkg,viewIdResourceName)!=field.role) return false
    val rect=Rect().also { getBoundsInScreen(it) }
    if (Box60(rect.left,rect.top,rect.right,rect.bottom)!=field.box) return false
    if (key==null) {
        if (Fields63.editorLabel(text?.toString(),hintText?.toString(),contentDescription?.toString(),
                isShowingHintText)!=field.editorHint) return false
    } else {
        val metadata=listOfNotNull(className?.toString()?.substringAfterLast('.'),
            viewIdResourceName?.substringAfterLast('/'),paneTitle,containerTitle,tooltipText,error).joinToString(" ")
        if (key.widget!=className?.toString() || key.source!=viewIdResourceName ||
            HandsPolicy60.authorization171(metadata,true) || !LocalFrame106.publicText(metadata) ||
            hint176(!key.ime)!=key.hint || !value176(key.hint,field.editorText) ||
            !plain176() || isFocused!=field.state.endsWith(" focused")) return false
        if (key.ime) return service!=null && ime176(service,key.grant.pkg)
    }
    var ancestor=parent
    repeat(32) {
        val owner=ancestor ?: return false
        val type=owner.className?.toString() ?: return false
        if (owner.windowId!=view.window || owner.packageName?.toString()!=view.pkg ||
            !owner.isVisibleToUser || !owner.isEnabled || owner.isEditable ||
            !HandsPolicy60.safeInput(owner.inputType,owner.isPassword,owner.isAccessibilityDataSensitive) ||
            type.endsWith("WebView",true)) return false
        val host=SearchHost152.from(owner,type,view.pkg)
        if (host!=null) return host.owns(this,field.box)
        ancestor=owner.parent
    }
    return false
}

private fun Node.plain176() = isEnabled && isEditable && isVisibleToUser && isFocusable &&
    childCount==0 && !isContentInvalid && error.isNullOrEmpty() && !isCheckable && !isTextEntryKey &&
    !isSelected && rangeInfo==null && stateDescription.isNullOrEmpty() &&
    (inputType and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE)==0 &&
    actionList.any { it.id==Action.ACTION_SET_TEXT.id } &&
    actionList.none { it.id==Action.ACTION_SET_PROGRESS.id || HandsPolicy60.authorization171(it.label,true) }

// ACTION_IME_ENTER says nothing about the keyboard action. Only a current
// EditorInfo for this focused, named native editor can prove IME_ACTION_SEARCH.
@TargetApi(34)
private fun Node.ime176(service:AccessibilityService,pkg:String):Boolean {
    if (!isFocused || className?.toString()!="android.widget.EditText") return false
    val source=viewIdResourceName ?: return false
    val input=service.inputMethod ?: return false
    if (!input.currentInputStarted) return false
    val info=input.currentInputEditorInfo ?: return false
    if (info.fieldId<=0 || info.actionId!=0 || !info.actionLabel.isNullOrEmpty() ||
        HandsPolicy60.authorization171(info.hintText,true)) return false
    val resource=try {
        service.packageManager.getResourcesForApplication(pkg).getResourceName(info.fieldId)
    } catch (_:android.content.pm.PackageManager.NameNotFoundException) { return false }
      catch (_:android.content.res.Resources.NotFoundException) { return false }
    return HandsSearch176.ime(pkg,source,inputType,info.packageName,resource,info.inputType,info.imeOptions)
}

private fun Node.hint176(nativeHost:Boolean)=HandsSearch176.hint(nativeHost,hintText?.toString(),
    contentDescription?.toString(),isShowingHintText)

private fun Node.value176(hint:String,expected:String?):Boolean {
    val actual=text?.toString()
    if (expected!=null) return !isShowingHintText && actual==expected
    return textSelectionStart<=0 && textSelectionEnd<=0 &&
        (actual.isNullOrEmpty() || isShowingHintText && actual==hint && hintText?.toString()==hint)
}

/** Local write boundary after the caller has resolved the foreground and current grant. */
internal fun dispatchEditor60(before: View60, fresh: View60, node: Node, move: Move60,
                              extendedEditor: Boolean, current: () -> Boolean): Dispatch60 {
    val field = fresh.items.singleOrNull { it.id == move.id } ?: return Dispatch60.STALE
    val long = move.value.length > Fields63.LEGACY_LIMIT
    if (move.op != "set_text" || (long && (!extendedEditor || field.searchField || field.editorHint == null ||
            node.inputType and android.text.InputType.TYPE_MASK_VARIATION != android.text.InputType.TYPE_TEXT_VARIATION_NORMAL)) ||
        !Fields63.offer(fresh, field) || !Fields63.safeValue(move.value, long) ||
        !HandsPolicy60.permits(before, fresh, move, long) || !current()) return Dispatch60.STALE
    if (field.nativeSearch152 && (before!=fresh || move!=Move60("set_text",field.id,move.value) ||
            !node.currentSearch152(fresh,field))) return Dispatch60.STALE
    val action = Action.ACTION_SET_TEXT.id
    if (!node.isEnabled || !node.isEditable || node.rangeInfo != null ||
        node.actionList.any { it.id == Action.ACTION_SET_PROGRESS.id } || node.actionList.none { it.id == action } ||
        (node.maxTextLength >= 0 && move.value.length > node.maxTextLength)) return Dispatch60.UNKNOWN
    val args = Bundle().apply { putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, move.value) }
    return if (current() && node.performAction(action, args)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
}

/** Main-thread callback for one dispatch. Consume it before notifying the controller. */
internal class GestureResult115<T : Any>(private val expected: T, private var observed: ((Boolean) -> Unit)?) {
    fun report(gesture: T, completed: Boolean) {
        if (gesture !== expected) return
        val notify = observed ?: return
        observed = null
        notify(completed)
    }
}

/** Called by the authorised coordinator. Android node handles never live beyond a single call. */
internal class Hands60(
    private val service: AccessibilityService, private val permitted: () -> Boolean = {true},
    private val verifyOnly: (() -> Boolean)? = null, private val extendedEditor: () -> Boolean = {false},
    private val browse106:Boolean = false,
    private val linkedControls138: () -> Boolean = {false},
    private val localCaption: ((View60) -> Boolean)? = null,
    private val publicNetwork157: () -> Boolean = {false},
    private val partial161: () -> Boolean = {false},
    private val window162: () -> Boolean = {false},
    private val webTabs165: () -> Boolean = {false},
    private val visual174: () -> Grant61? = {null},
    private val webScroll175: () -> Boolean = {false},
    private val search176: () -> Grant61? = {null},
    private val replace176: (View60, Move60) -> Boolean = {_,_ -> false},
    private val revision: () -> Long
) : Observation60, Actuator60 {
    val form=Form63()
    private data class WrittenField(val pkg:String,val window:Int,val id:String,val box:Box60,val hint:String,val role:String)
    private var longWrite: WrittenField?=null

    private val queries176=HandsSearch176()
    private var observed176:HandsSearch176.Field?=null

    fun clearLongWrite(){
        longWrite=null
        observed176=null
        queries176.clear()
    }
    internal enum class ObservationFailure {
        FOREGROUND, WINDOW_ROOT, WINDOW_OWNER, WINDOW_LAYERS, CHILD_UNAVAILABLE,
        TREE_REJECTED, CHANGED_SURFACE, CHANGED_REVISION, PROTECTED, ANDROID_FAILURE
    }

    var observationFailure: ObservationFailure? = null
        private set

    private fun rejected(reason: ObservationFailure): Boolean {
        if (BuildConfig.BUILD_TYPE == "mobileQa") observationFailure = reason
        return false
    }

    var handoffRequired = false
        private set
    private fun protectedWindow(): Boolean {
        handoffRequired = true
        return rejected(ObservationFailure.PROTECTED)
    }
    override val capabilities = setOf("home","back","click","long","toggle","set_text","progress","up","down","left","right")
    var transientStatusVisible = false
        private set

    override fun observe(pkg: String): View60? {
        val capture = try {
            if (Build.VERSION.SDK_INT < 34) null else inspect(pkg, null, observation = true)
        } catch (_: RuntimeException) { null }
        transientStatusVisible = capture?.transientStatusVisible == true
        observed176=capture?.field176
        if(!queries176.continues(observed176)) {
            observed176=null
            return null
        }
        return capture?.view
    }

    override fun dispatch(before: View60, move: Move60, onChanged:((View60)->Unit)?): Dispatch60 {
        if (Handoff91.blocked || verifyOnly != null || before.omitted161.isNotEmpty() || before.proof173!=null)
            return Dispatch60.STALE
        if (Build.VERSION.SDK_INT < 34 || move.op !in capabilities) return Dispatch60.UNSUPPORTED
        val fresh = inspect(before.pkg, move.id) ?: return Dispatch60.STALE
        if (fresh.field176?.id==move.id && move.op!="set_text") return Dispatch60.STALE
        if (before.window162 != fresh.view.window162 || before.window162 != null &&
            move.op !in setOf("click","up","down","left","right","back")) return Dispatch60.STALE
        if (move.op!="back" && fresh.view.items.any { it.id==move.id && it.role=="WebView" }) {
            val node=fresh.node ?: return Dispatch60.STALE
            if (!browse106 || !publicNetwork157() || fresh.transientStatusVisible) return Dispatch60.STALE
            val action=WebScroll175.action(before,fresh.view,move,node.directions175()) ?: return Dispatch60.STALE
            if (!webScroll175() || Handoff91.blocked || revision()!=before.revision || !permitted())
                return Dispatch60.STALE
            return if (node.performAction(action)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
        }
        if (browse106 && move.op!="back" && fresh.view.items.any { it.role.endsWith("WebView",true) }) {
            val target=fresh.view.items.singleOrNull { it.id==move.id } ?: return Dispatch60.STALE
            if (target.webTab165 != null) {
                val node = fresh.node ?: return Dispatch60.STALE
                if (before != fresh.view || move != Move60("click", target.id) ||
                    !HandsPolicy60.permits(before, fresh.view, move) || !WebNav165.target(fresh.view, target) ||
                    !WebRow165.clickable(node) || node.actions60().keys.singleOrNull() != "click" || !webTabs165() ||
                    Handoff91.blocked || revision() != before.revision || !permitted()) return Dispatch60.STALE
                return if (node.performAction(Action.ACTION_CLICK.id)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
            }
            if (!Controller106.nativeTarget158(fresh.view,target)) return Dispatch60.STALE
        }
        if (onChanged!=null && fresh.view!=before && !HandsPolicy60.permits(before,fresh.view,move)) {
            if (browse106 && Guard60.sameObservationWindow(before,fresh.view) &&
                !fresh.view.dialog && permitted()) onChanged(fresh.view)
            return Dispatch60.STALE
        }
        if (browse106 && move.op!="back" && fresh.view.items.any { it.pager105 }) {
            val node = fresh.node ?: return Dispatch60.STALE
            val action = PagerNode111.action(before,fresh.view,move,node) ?: return Dispatch60.STALE
            if (Handoff91.blocked || revision()!=before.revision || !permitted()) return Dispatch60.STALE
            return if (node.performAction(action)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
        }
        if (move.op == "set_text") {
            val node = fresh.node ?: return Dispatch60.STALE
            if (publicNetwork157() || observed176!=null || fresh.field176!=null || search176()!=null)
                return dispatchSearch176(before,fresh,node,move)
            val long = move.value.length > Fields63.LEGACY_LIMIT
            val result = dispatchEditor60(before, fresh.view, node, move, long && extendedEditor()) {
                !Handoff91.blocked && revision() == before.revision && permitted()
            }
            if (result == Dispatch60.ACCEPTED && long) {
                val field = fresh.view.items.single { it.id == move.id }
                longWrite = WrittenField(before.pkg, before.window, field.id, field.box, requireNotNull(field.editorHint), field.role)
            }
            return result
        }
        if (move.op == "toggle" || move.op == "progress") {
            return dispatchControl108(before, fresh.view, fresh.node ?: return Dispatch60.STALE, move) {
                !Handoff91.blocked && revision() == before.revision && permitted()
            }
        }
        if (!HandsPolicy60.permits(before, fresh.view, move) || revision() != before.revision || !permitted()) return Dispatch60.STALE
        val accepted = when (move.op) {
            "home" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            "back" -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            else -> act(fresh.node ?: return Dispatch60.STALE, move)
        }
        return if (accepted) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
    }

    @TargetApi(34)
    private fun dispatchSearch176(before:View60,fresh:Capture,node:Node,move:Move60):Dispatch60 {
        val key=fresh.field176 ?: return Dispatch60.STALE
        val field=before.items.singleOrNull { it.id==move.id } ?: return Dispatch60.STALE
        if (key!=observed176 || key.id!=move.id || before!=fresh.view || fresh.transientStatusVisible ||
            move!=Move60("set_text",field.id,move.value) || !field.nativeSearch152 || !field.searchField ||
            !HandsPolicy60.permits(before,fresh.view,move) || !field.editable || field.verifiedWrite ||
            field.emptyEditor!=(field.editorText==null) || field.emptyEditor && !Fields63.offer(before,field))
            return Dispatch60.STALE
        val args=Bundle().apply { putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,move.value) }
        return queries176.send(key,field.editorText,move.value,current={
            !Handoff91.blocked && revision()==before.revision && permitted() &&
                search176()==key.grant && publicNetwork157()==key.grant.network &&
                !Handoff91.blocked && revision()==before.revision
        },authorize={ replace176(before,move) },refresh={
            node.currentSearch152(before,field,key,service) &&
                (node.maxTextLength<0 || node.maxTextLength>=move.value.length)
        }) {
            node.performAction(Action.ACTION_SET_TEXT.id,args)
        }
    }

    private data class Surface(val target: Layer60, val display: Box60, val inner: Box60,
        val blocked: List<Box60>, val dialog: Boolean, val local162: Boolean)
    private data class Capture(val view: View60, val surface: Surface, val node: Node?,
                               val transientStatusVisible: Boolean, val field176:HandsSearch176.Field?=null)
    // Android identity stays within one synchronous inspection, never in the proof.
    private data class Missing173(val parent:Node,val pass:Partial161.Pass)
    private fun Rect.box() = Box60(left, top, right, bottom)

    // The screenshot is of one window. A scaled or magnified root would
    // invalidate a translation of screen rectangles into that buffer.
    @TargetApi(34)
    private fun alignedRoot162(root: Node, box: Box60): Boolean {
        val name = root.className?.toString() ?: return false
        if (name.isBlank() || name.substringAfterLast('.').contains("Dialog", true) ||
            name.contains("PopupWindow", true) || !root.isVisibleToUser || root.isDismissable ||
            root.actionList.any { it.id == Action.ACTION_DISMISS.id }) return false
        val screen = Rect().also { root.getBoundsInScreen(it) }
        val local = Rect().also { root.getBoundsInWindow(it) }
        return screen.box() == box && local == Rect(0, 0, screen.width(), screen.height())
    }

    @TargetApi(34)
    private fun displayWindows(): WindowManager? {
        val display = service.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val context = service.createWindowContext(display, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        return context.getSystemService(WindowManager::class.java)
    }

    private val manager by lazy { if (Build.VERSION.SDK_INT >= 34) displayWindows() else null }

    private fun passiveBar(window: Window, rect: Rect, inner: Box60) =
        window.type == Window.TYPE_SYSTEM && !window.isActive && !window.isFocused &&
            (rect.bottom <= inner.top || rect.top >= inner.bottom ||
                rect.right <= inner.left || rect.left >= inner.right)

    // No labels or descendants are read while leaving our own activity. Only the
    // initial transfer may pin the old surface. Expiry is enforced by Settling60.
    private var departure:HandsPolicy60.Departure?=null
    private var launchStopId:Int?=null
    @TargetApi(34)
    private fun launchLayers():List<Window> {
        val metrics = checkNotNull(manager).maximumWindowMetrics
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val inner = Box60(bars.left,bars.top,metrics.bounds.right-bars.right,metrics.bounds.bottom-bars.bottom)
        return service.windows.filterNot { window ->
            window.displayId == Display.DEFAULT_DISPLAY && !window.isInPictureInPictureMode &&
                passiveBar(window, Rect().apply { window.getBoundsInScreen(this) }, inner)
        }.sortedByDescending { it.layer }
    }
    @TargetApi(34)
    private fun departing(layers:List<Window>,pinning:Boolean):HandsPolicy60.Departure? {
        if(layers.size!=2 || layers[0].type!=Window.TYPE_ACCESSIBILITY_OVERLAY ||
            layers[1].type!=Window.TYPE_APPLICATION ||
            pinning && (!layers[1].isActive || !layers[1].isFocused))return null
        val stamps=layers.map { w ->
            if(w.displayId!=Display.DEFAULT_DISPLAY || w.isInPictureInPictureMode || w.parent!=null)return null
            val rect=Rect().apply { w.getBoundsInScreen(this) }
            if(rect.isEmpty)return null
            val root=w.getRoot(0) ?: return null
            if(root.windowId!=w.id || root.packageName?.toString()!=service.packageName)return null
            Layer60(w.id,service.packageName,rect.box(),w.isActive,w.isFocused,w.type==Window.TYPE_ACCESSIBILITY_OVERLAY)
        }
        return HandsPolicy60.departing(stamps,service.packageName)
    }
    fun pinDeparture(initial:Boolean) {
        departure=if(initial && !handoffRequired && !Handoff91.blocked)
            runCatching { departing(launchLayers(),true) }.getOrNull() else null
        launchStopId=departure?.stopId
    }
    @TargetApi(34)
    fun stillDeparting(arriving174:String?=null):Boolean {
        if(handoffRequired || Handoff91.blocked)return false
        return try {
            val visible=launchLayers()
            val old=departure
            val stop=visible.singleOrNull()
            if(stop!=null) {
                departure=null
                val same=stop.id>=0 && (launchStopId==null || stop.id==launchStopId) &&
                    stop.displayId==Display.DEFAULT_DISPLAY && !stop.isInPictureInPictureMode &&
                    stop.type==Window.TYPE_ACCESSIBILITY_OVERLAY && !stop.isActive && !stop.isFocused &&
                    stop.getRoot(0)?.let { it.windowId==stop.id && it.packageName?.toString()==service.packageName }==true
                if(same)launchStopId=stop.id
                same
            } else {
                val waiting=old!=null && visible.size==2 && visible[0].id==old.stopId &&
                    visible[1].id==old.frontId && departing(visible,false)==old
                if(waiting && BuildConfig.BUILD_TYPE=="mobileQa")android.util.Log.i("MilaAndroid","stage=departing")
                if(waiting || arriving174==null || visible.size!=2)return waiting
                if(visible[0].type!=Window.TYPE_ACCESSIBILITY_OVERLAY || visible[1].type!=Window.TYPE_APPLICATION ||
                    service.isCacheEnabled || service.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked!=false ||
                    service.getSystemService(PowerManager::class.java)?.isInteractive!=true)return false
                val layers=visible.map { w ->
                    if(w.isActive || w.isFocused || w.displayId!=Display.DEFAULT_DISPLAY || w.isInPictureInPictureMode ||
                        w.childCount!=0 || w.parent!=null)return false
                    val root=w.getRoot(0) ?: return false
                    if(root.windowId!=w.id)return false
                    Layer60(w.id,root.packageName?.toString() ?: return false,Rect().also(w::getBoundsInScreen).box(),
                        overlay=w.type==Window.TYPE_ACCESSIBILITY_OVERLAY)
                }
                HandsPolicy60.waitingFocus174(layers,arriving174,service.packageName,launchStopId).also {
                    if(it) { launchStopId=layers.first().id; departure=null }
                }
            }
        } catch (_:RuntimeException) { false }
    }

    /** During a muted transition, check ownership and STOP before reading recycled descendants.
     * A bad window is terminal. This is never sufficient evidence for a read or a gesture. */
    @TargetApi(34)
    fun sameSurface104(pkg:String, window:Int?, mutedLaunch170:Boolean=false):Boolean {
        if (handoffRequired || Handoff91.blocked) return false
        val surface=runCatching { foreground(pkg,launchOnly170=mutedLaunch170 && window==null)?.first }.getOrNull()
        // During launch, insets can still move within an authorised window.
        // No contents leave the device and no handles can be acted on until inspect().
        if (surface==null || window!=null && (surface.target.id!=window || surface.dialog)) {
            handoffRequired=true
            if(observationFailure==null)rejected(if(surface==null)ObservationFailure.FOREGROUND else ObservationFailure.CHANGED_SURFACE)
            return false
        }
        return true
    }

    @TargetApi(34)
    private fun foreground(pkg: String, probe: Boolean = false, skipTitle: Boolean = probe,
                           launchOnly170:Boolean=false): Pair<Surface, Node>? {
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
        var riskyTitle = false
        var hasChildWindows = false
        for (window in service.windows.sortedByDescending { it.layer }) {
            if (window.displayId != Display.DEFAULT_DISPLAY || window.isInPictureInPictureMode) return null
            val rect = Rect().apply { window.getBoundsInScreen(this) }
            if (passiveBar(window, rect, inner)) {
                blocked += rect.box()
                continue
            }
            // Never inspect the keyboard or another system window. Read only root metadata
            // until the package, window stack and active foreground have been checked.
            val overlay = window.type == Window.TYPE_ACCESSIBILITY_OVERLAY
            if ((!overlay && window.type != Window.TYPE_APPLICATION) || rect.isEmpty) return null
            if (window.childCount != 0) hasChildWindows = true
            val node = window.getRoot(0) ?: run { rejected(ObservationFailure.WINDOW_ROOT); return null }
            if (node.windowId != window.id) return null
            val owner = node.packageName?.toString() ?: return null
            if (owner != (if (overlay) service.packageName else pkg)) {
                rejected(ObservationFailure.WINDOW_OWNER)
                return null
            }
            if (!skipTitle && !overlay) {
                val title = window.title?.toString().orEmpty()
                if (Mask62.forbidden(title) || HandsPolicy60.authorization171(title)) {
                    protectedWindow()
                    return null
                }
                if (rect.box() != screen && Mask62.risk(title)) riskyTitle = true
            }
            if (window.isActive) root = node
            layers += Layer60(window.id, owner, rect.box(), window.isActive, window.isFocused, overlay, window.parent?.id)
        }
        // During the private handoff even our STOP overlay has been removed.
        val target = if (probe) {
            layers.singleOrNull()?.takeIf {
                it.id >= 0 && !it.overlay && it.parent == null && it.active && it.focused &&
                    pkg.isNotBlank() && pkg != service.packageName && it.owner == pkg
            } ?: return null
        } else HandsPolicy60.target(layers, pkg, service.packageName) ?: run {
            if (BuildConfig.BUILD_TYPE=="mobileQa") {
                val summary=layers.take(4).joinToString(",") { layer ->
                    val relation=when(layer.owner) { service.packageName->"self"; pkg->"target"; else->"other" }
                    relation+(if(layer.overlay)"O" else "")+(if(layer.active)"A" else "")+
                        (if(layer.focused)"F" else "")+(if(layer.parent!=null)"P" else "")
                }
                android.util.Log.i("MilaAndroid","qaLayers="+layers.size+":"+summary)
            }
            rejected(ObservationFailure.WINDOW_LAYERS)
            return null
        }
        val front = root ?: return null
        if (front.windowId != target.id) return null
        blocked += layers.takeWhile { it != target }.map { it.box }
        val local = target.box != screen && !probe && !skipTitle && verifyOnly == null &&
            browse106 && pkg !in Apps60.packages.values && !Handoff91.blocked && window162()
        if (local) {
            if (riskyTitle) {
                protectedWindow()
                return null
            }
            // target() has already verified the STOP owner, Z order, focus and app identity.
            if (layers.size != 2 || layers.last() != target || hasChildWindows || layers.any { it.parent != null } ||
                (!launchOnly170 && (!HandsPolicy60.clear(target.box, screen, emptyList()) ||
                    !alignedRoot162(front, target.box)))) {
                rejected(ObservationFailure.WINDOW_LAYERS)
                return null
            }
            return Surface(target, screen, inner, blocked, dialog = false, local162 = true) to front
        }
        val dialog = layers.last() != target || target.box.left > inner.left || target.box.right < inner.right ||
            target.box.top > inner.top || target.box.bottom < inner.bottom ||
            front.className?.toString()?.endsWith("Dialog") == true
        return Surface(target, screen, inner, blocked, dialog, local162 = false) to front
    }

    @TargetApi(34)
    private fun Node.part95(surface: Surface): Part95 {
        val bounds = Rect().apply { getBoundsInScreen(this) }.box()
        val sensitive = isAccessibilityDataSensitive || isTextEntryKey
        val password = isPassword
        val ordinary = !password && !sensitive
        return Part95(className?.toString().orEmpty(), viewIdResourceName, bounds, isVisibleToUser,
            sensitive, password, isEditable, inputType,
            ordinary && actionList.any { it.id == Action.ACTION_SET_TEXT.id }, !sensitive && isShowingHintText,
            ordinary && isEnabled && isFocusable && !isFocused && actionList.any { it.id == Action.ACTION_FOCUS.id } &&
                HandsPolicy60.clear(bounds, surface.target.box, surface.blocked, surface.inner), childCount, isFocused)
    }

    @TargetApi(34)
    private fun structure95(surface: Surface, root: Node, form: Boolean = false,
                            candidate: ((Int, Node) -> Unit)? = null): List<Part95> {
        val parts = mutableListOf<Part95>()
        fun visit(node: Node, depth: Int): Boolean {
            if (depth > 32 || parts.size >= 256 || node.windowId != surface.target.id ||
                node.packageName?.toString() != surface.target.owner) return false
            if (node.isAccessibilityDataSensitive || node.isTextEntryKey || (!form && node.isPassword)) return false
            val part = node.part95(surface)
            if (part.children !in 0..128 || part.sensitive || (part.password && part.children != 0)) return false
            if (form && (part.editable || part.password) && (!node.isEnabled || !node.isFocusable ||
                    !HandsPolicy60.clear(part.box, surface.target.box, surface.blocked, surface.inner))) return false
            if (candidate != null && Probe95.candidate96(surface.target.owner, part)) candidate(parts.size, node)
            parts += part
            for (i in 0 until part.children) if (!visit(node.getChild(i, 0) ?: return false, depth + 1)) return false
            return true
        }
        return if (!surface.dialog && visit(root, 0)) parts else emptyList()
    }

    @TargetApi(34)
    private inner class ProbeWindow96(val pkg: String, val form: Boolean) {
        private val rev = revision()
        private var last: Surface? = null
        private var field: Pair<Int, Node>? = null

        fun allowed() = !handoffRequired && Handoff91.blocked && verifyOnly?.invoke() == true && revision() == rev

        fun scan(retainLogin: Boolean): Frame95? {
            field = null
            val (surface, root) = foreground(pkg, probe = true) ?: return null
            val parts = structure95(surface, root, form,
                if (retainLogin) { index, node -> field = index to node } else null)
            if (last != null && last != surface || foreground(pkg, probe = true)?.first != surface) return null
            last = surface
            return Frame95(surface.target.id, parts)
        }

        fun focus(index: Int): Boolean {
            val target = field?.takeIf { it.first == index }?.second ?: return false
            val surface = last ?: return false
            val expected = target.part95(surface)
            return expected.canFocus && Probe95.candidate96(pkg, expected) &&
                target.refresh() && target.windowId == surface.target.id && target.packageName?.toString() == pkg &&
                target.part95(surface) == expected && foreground(pkg, probe = true)?.first == surface &&
                allowed() && target.performAction(Action.ACTION_FOCUS.id) &&
                allowed() && target.refresh() && target.isFocused &&
                target.windowId == surface.target.id && target.packageName?.toString() == pkg &&
                target.part95(surface) == expected.copy(canFocus = false, focused = true)
        }
    }

    fun gate96(pkg: String): Gate96 {
        if (Build.VERSION.SDK_INT < 34) return Gate96.UNKNOWN
        return try {
            val window = ProbeWindow96(pkg, form = true)
            Probe95.gate96(pkg, window::allowed) { window.scan(retainLogin = false) }
        } catch (_: RuntimeException) { Gate96.UNKNOWN }
    }

    fun probe95(pkg: String, focus: Boolean): Window95 {
        if (Build.VERSION.SDK_INT < 34) return Window95.UNAVAILABLE
        return try {
            val window = ProbeWindow96(pkg, form = focus)
            Probe95.run(pkg, focus, window::allowed, { window.scan(retainLogin = focus) }, window::focus)
        } catch (_: RuntimeException) { Window95.UNAVAILABLE }
    }

    @TargetApi(34)
    private fun inspect(pkg: String, requested: String?, observation: Boolean = false,gesture174:Boolean=false): Capture? {
        // All failed foreground inspections, including the final one inside
        // dispatch, retire this driver. Missing metadata is never public.
        if (handoffRequired || !(verifyOnly?.invoke() ?: !Handoff91.blocked)) return null
        handoffRequired = true
        observationFailure = null
        // A virtual child can disappear while Android constructs the tree.
        // Only a public observation may start over once, on the same surface
        // and revision. Never borrow a node or action from the previous pass.
        var missing: Surface? = null
        var first:Missing173? = null
        val initialRevision = revision()
        val retry = observation && browse106 && requested == null && verifyOnly == null
        val result = inspectOnce(pkg, requested, gesture174=gesture174,onMissing = if (!retry) null else { surface, candidate ->
            missing = surface
            first = candidate
        }) ?: run {
            val same = missing ?: return null
            if (Handoff91.blocked || revision() != initialRevision || !permitted()) return null
            observationFailure = null
            val second = inspectOnce(pkg, null, expected = same,previous = first) ?: return null
            if (Handoff91.blocked || revision() != initialRevision || !permitted() ||
                second.view.omitted161.isNotEmpty() && (!partial161() || !Partial161.verified173(second.view))) return null
            second
        }
        if (!Privacy91.windowAllowed(pkg, result.view)) {
            rejected(ObservationFailure.PROTECTED)
            return null
        }
        handoffRequired = false
        return result
    }

    @TargetApi(34)
    private fun inspectOnce(pkg: String, requested: String?, expected: Surface? = null,
                            previous:Missing173? = null,gesture174:Boolean=false,
                            onMissing: ((Surface, Missing173?) -> Unit)? = null): Capture? {
        val rev = revision()
        val (surface, root) = foreground(pkg, skipTitle = verifyOnly != null) ?: run {
            if (observationFailure == null) rejected(ObservationFailure.FOREGROUND)
            return null
        }
        if (expected != null && surface != expected) {
            rejected(ObservationFailure.CHANGED_SURFACE)
            return null
        }
        if (verifyOnly != null && (!Probe95.public(structure95(surface, root)) ||
                !verifyOnly.invoke() || revision() != rev || foreground(pkg)?.first != surface)) return null
        val window = surface.target.id
        val items = mutableListOf<Item60>()
        val system = pkg in Apps60.packages.values
        var selected: Node? = null
        var visited = 0
        var transientStatusVisible = false

        val index106 = browse106 && !system && verifyOnly==null && !surface.dialog
        val webRows = mutableListOf<WebRow165>()
        val webEnabled by lazy(LazyThreadSafetyMode.NONE) { webTabs165() }
        var webForm = false
        var focusedWebHost: String? = null
        var webDocument165: String? = null
        val webDpi165 by lazy(LazyThreadSafetyMode.NONE) { service.resources.displayMetrics.densityDpi }
        var gapParent:Node?=null
        var gapBox:Box60?=null
        var gapOrdinal=0
        var gapIndex=0
        var partialCandidate = index106 && requested == null && (onMissing != null || previous != null)
        val network = verifyOnly == null && publicNetwork157()
        val scope176 by lazy(LazyThreadSafetyMode.NONE) {
            if (index106 && !gesture174 && !surface.local162) search176()?.takeIf {
                it.pkg==pkg && it.network==network && !it.publicOnly157 && !it.assisted95 && !it.autoTabs &&
                    it.mode==Access61.NAV && Owner106.eligible(it)
            } else null
        }
        var field176:HandsSearch176.Field?=null
        val scrollEnabled by lazy(LazyThreadSafetyMode.NONE) { index106 && network && webScroll175() }
        var scrollHost175:String?=null
        var scrollOps175=emptyList<String>()
        val links175=mutableSetOf<String>()
        var scrollVeto175=false
        var webHosts175=0
        var pagerCount=0
        var webContent=false
        var editorCount152=0
        var hosts152=0
        var searchIndex152:Int?=null
        var vacantIndex166:Int?=null
        // Normally a decorative, unlabelled leaf is omitted. Keep its bounds
        // only for a separately authorised, passive caption beside native text.
        var illustration:Box60?=null
        var pictures=0
        val nativeLeaves = mutableMapOf<String,Leaf138>()
        fun visit(node: Node, depth: Int, parent: String, tabs: TabBar61? = null, search: Boolean = false,
                  group104:Int?=null, pager105:Boolean=false, group106:BrowseNode106.Group?=null,
                  host152:SearchHost152?=null, insideWeb:Boolean=false): Boolean {
            if (++visited > 512 || depth > 32 || node.windowId != window || node.packageName?.toString() != pkg) return false
            if (verifyOnly != null && !Probe95.plain(node.part95(surface))) return protectedWindow()
            if (!HandsPolicy60.safeInput(node.inputType, node.isPassword, node.isAccessibilityDataSensitive))
                return protectedWindow()
            var context = parent
            val name = node.className?.toString() ?: "View"
            if (surface.local162 && name.endsWith("Dialog", ignoreCase = true)) return false
            val plainText = node.inputType and android.text.InputType.TYPE_MASK_CLASS == android.text.InputType.TYPE_CLASS_TEXT &&
                when (node.inputType and android.text.InputType.TYPE_MASK_VARIATION) {
                    android.text.InputType.TYPE_TEXT_VARIATION_NORMAL,android.text.InputType.TYPE_TEXT_VARIATION_FILTER -> true
                    else -> false
                }
            val webHost = name.endsWith("WebView",ignoreCase=true)
            if (webHost) webContent=true
            val web = insideWeb || webHost
            // A virtual page action inside a WebView is not a native pager.
            // Preserve a real surrounding pager's inherited veto.
            val pageHost=name.substringAfterLast('.').contains("ViewPager",ignoreCase=true) || !(index106 && web) &&
                node.actionList.any { it.id==Action.ACTION_PAGE_DOWN.id || it.id==Action.ACTION_PAGE_UP.id ||
                    it.id==Action.ACTION_PAGE_LEFT.id || it.id==Action.ACTION_PAGE_RIGHT.id }
            if (pageHost) pagerCount++
            val paged=pager105 || pageHost
            val inSearch = search || name in setOf("android.widget.SearchView","androidx.appcompat.widget.SearchView",
                "android.widget.SearchView\$SearchAutoComplete","androidx.appcompat.widget.SearchView\$SearchAutoComplete")
            val resource = node.viewIdResourceName
            val editable = node.isEditable || node.inputType != 0 || name.endsWith("EditText") ||
                node.actionList.any { it.id == Action.ACTION_SET_TEXT.id }
            if (index106 && (editable || inSearch || node.isCheckable || node.rangeInfo != null ||
                    node.isTextEntryKey)) webForm = true
            if (webHost)webHosts175++
            val link=insideWeb && !webHost && scrollEnabled && node.inertLink175()
            if (index106 && network && !scrollVeto175 && (node.formInput157(name) ||
                    !webHost && !link && (node.isClickable || node.isLongClickable || node.isScrollable ||
                        node.isContextClickable || node.canOpenPopup()) ||
                    web && node.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString() in
                        setOf("form","textField","searchBox","comboBox","listBox","radioGroup","tabList","tab")))
                scrollVeto175=true
            // A virtual child may be missing from the visible projection even
            // though its bounds intersect the image. Never read a hidden value.
            val visible = node.isVisibleToUser
            val area = surface.target.box
            val rect = Rect().apply { if (visible || network || web) node.getBoundsInScreen(this) }
            val onScreen = rect.intersect(area.left, area.top, area.right, area.bottom) &&
                rect.intersect(0, 0, surface.display.right, surface.display.bottom) && !rect.isEmpty
            val publicSurface = (network || web) && onScreen
            if (editable && observed176?.let { it.grant!=scope176 }==true) return protectedWindow()
            val candidate176=editable && scope176!=null && plainText && onScreen && !paged && !web &&
                node.plain176() && HandsPolicy60.clear(rect.box(),area,surface.blocked,surface.inner)
            val ime176=candidate176 && !inSearch && host152==null && node.ime176(service,pkg)
            val native176=candidate176 && (ime176 || inSearch && host152?.owns(node,rect.box())==true)
            if (editable && scope176!=null && !native176) return protectedWindow()
            if (publicSurface && !native176 && (editable || node.formInput157(name) || !visible && (webHost || node.isCheckable)))
                return protectedWindow()
            val metadata = listOfNotNull(name.substringAfterLast('.'), resource?.substringAfterLast('/'),
                node.paneTitle, node.containerTitle, node.tooltipText, node.error).joinToString(" ")
            if (Mask62.forbidden(metadata)) return protectedWindow()
            // Android can report a challenge only in metadata of an invisible
            // descendant. Veto before projection, without reading its value.
            if (verifyOnly == null && (HandsPolicy60.authorization171(metadata, editable) ||
                    HandsPolicy60.authorization171(node.hintText, editable) ||
                    HandsPolicy60.authorization171(node.contentDescription, editable) ||
                    HandsPolicy60.authorization171(node.stateDescription, editable) ||
                    node.actionList.any { HandsPolicy60.authorization171(it.label, editable) }))
                return protectedWindow()
            // A hidden editor, unlabelled native control or custom action can
            // disappear from items. None may become a coordinate target.
            if (gesture174 && (web || paged || editable || inSearch || node.formInput157(name) ||
                    node.isCheckable || node.isClickable || node.isLongClickable || node.isScrollable ||
                    node.isDismissable || node.isContextClickable || node.canOpenPopup() || node.rangeInfo!=null ||
                    !OwnerSurface133.passiveRole174(Perception62.role(name,pkg,resource)) ||
                    Mask62.risk(metadata) || Visual61.risky(metadata) || !node.passiveActions174())) return false
            val masked = (visible || publicSurface || partialCandidate) && Mask62.risk(metadata)
            if (publicSurface && !visible && masked || native176 && (masked || !LocalFrame106.publicText(metadata)))
                return protectedWindow()
            // Even a later, hidden form or virtual subtree vetoes the gap.
            if (partialCandidate && (web || paged || editable || inSearch || masked || node.isCheckable ||
                    node.isClickable || node.isLongClickable || node.isScrollable || node.isDismissable ||
                    node.isContextClickable || node.canOpenPopup() || node.rangeInfo != null ||
                    !publicSurface && node.formInput157(name)))
                partialCandidate = false
            // Count even editors omitted from the visible projection. A hidden
            // sibling must not turn a form into a unique search field.
            if (editable) editorCount152++
            val ownHost=if (index106) SearchHost152.from(node,name,pkg) else null
            if (ownHost!=null) hosts152++
            val nextHost=if (editable || paged || !node.isEnabled || !node.isVisibleToUser ||
                (ownHost!=null || host152!=null) && !LocalFrame106.publicText(metadata)) null else ownHost ?: host152
            val cell = node.collectionItemInfo
            // Transparent wrappers may separate a tab from its bar. A nested collection
            // or another actionable item ends that relationship.
            val collection = node.collectionInfo
            val childTabs = when {
                !node.isEnabled || !node.isVisibleToUser -> null
                collection != null -> TabBar61.from(name, collection.rowCount, collection.columnCount)
                cell != null || node.isClickable || node.isLongClickable || editable || node.isScrollable -> null
                else -> tabs
            }
            if (visible) {
                if (node.isDismissable && node.liveRegion == View.ACCESSIBILITY_LIVE_REGION_POLITE)
                    transientStatusVisible = true
                // Custom WebView subclasses must also retain a real parent ID.
                // Otherwise a blank host becomes an omitted generic View and
                // descendants appear to belong to the native screen.
                val role = if (webHost) "WebView" else Perception62.role(name, pkg, resource)
                val slider = node.slider62()
                val value=node.text?.toString()
                val hint=if (native176) node.hint176(!ime176) ?: return protectedWindow()
                else if(editable && plainText) Fields63.editorLabel(null,node.hintText?.toString(),
                    node.contentDescription?.toString(),false) else null
                val rawText = node.label60(value, role, slider)
                val pager = if (index106 && pageHost && !pager105 && !inSearch && !masked && !editable &&
                    tabs==null && group106==null) PagerNode111.actions(node) else null
                val actions = if (masked) emptyList() else (pager ?: node.actions60()).keys.toList()
                val description = node.stateDescription?.toString()
                if (!HandsPolicy60.description108(description)) return false
                val state = node.state60(actions.isEmpty(), editable, slider, masked, description)
                if (onScreen) {
                    val id = "n" + (items.size + 1).toString().padStart(2, '0')
                    val actual176=if (native176 && !node.isShowingHintText) value?.takeIf { it.isNotEmpty() } else null
                    if (native176) {
                        val key=HandsSearch176.Field(requireNotNull(scope176),window,id,rect.box(),requireNotNull(hint),
                            role,name,resource ?: return protectedWindow(),ime176)
                        if (field176!=null || !node.value176(key.hint,actual176) ||
                            !queries176.accepts(key,actual176)) return protectedWindow()
                        field176=key
                    }
                    // A long value is local evidence only for the precise field dispatched in this window.
                    val verifyLong = hint!=null && editable && plainText && node.isEditable && node.isEnabled &&
                        !masked && !node.isShowingHintText && !inSearch && !surface.dialog && extendedEditor() &&
                        longWrite==WrittenField(pkg,window,id,rect.box(),hint,role)
                    val text = if(verifyLong || native176 && actual176==null) requireNotNull(hint) else rawText
                    if ((if (editable) Mask62.forbidden("$text $state") else Mask62.forbiddenObservation(text,state)) || verifyLong && !Fields63.safeValue(value.orEmpty(),true))
                        return protectedWindow()
                    if(role=="ImageView") {
                        pictures++
                        if (name=="android.widget.ImageView" && rawText.isEmpty() && description.isNullOrEmpty() &&
                            state in setOf("","focused","heading","focused heading") &&
                            actions.isEmpty() && parent.isEmpty() && !system && !surface.dialog && !paged &&
                            !inSearch && verifyOnly==null && !masked && !editable && slider==null &&
                            tabs==null && cell==null && collection==null && group106==null &&
                            node.childCount==0 && !node.isDismissable && !node.isContextClickable &&
                            !node.canOpenPopup() && node.liveRegion==View.ACCESSIBILITY_LIVE_REGION_NONE)
                            illustration=rect.box()
                    }
                    // A non-scrolling results list may have no caption or
                    // actions. Keep its actual native parent so an individual
                    // row can be distinguished from a changing app title.
                    // Android may omit collectionInfo or visit the list before
                    // its editor. The parent itself grants no action.
                    val searchList=index106 && !inSearch && !web && !paged && !masked && !editable &&
                        role in setOf("ListView","RecyclerView","GridView") &&
                        node.childCount>0 && cell==null && node.isEnabled &&
                        !node.isClickable && !node.isLongClickable && !node.isCheckable &&
                        (field176!=null || searchIndex152!=null || scope176!=null)
                    if (role=="WebView" || searchList || rawText.isNotEmpty() || actions.isNotEmpty() || state.isNotEmpty()) {
                        if (items.size >= 160 || text.length > 512) return false
                        val candidate = !(index106 && web) && !surface.dialog && tabs != null && TabBar61.tabOrigin(name,role) && !Explore83.riskyTitle(text) && cell != null && collection == null &&
                            !editable && !node.isCheckable && !node.isLongClickable && !node.isScrollable &&
                            node.rangeInfo == null && text.isNotBlank() &&
                            tabs.tab(cell.rowIndex, cell.columnIndex, cell.rowSpan, cell.columnSpan, actions, node.isSelected)
                        val inferredTab = system && candidate
                        val tags = if (parent.isEmpty()) state else "parent=$parent $state".trim()
                        if (tags.length > 160 || role.length > 64) return false
                        val offeredActions = if (inferredTab && node.isSelected) emptyList() else actions
                        if (host152!=null && inSearch && !paged && !masked && plainText && hint!=null &&
                            description.isNullOrEmpty() && LocalFrame106.publicText(metadata) &&
                            host152.owns(node,rect.box()) &&
                            HandsPolicy60.clear(rect.box(),area,surface.blocked,surface.inner))
                            searchIndex152=items.size
                        val local = if (pager!=null) BrowseNode106(BrowseNode106.Kind.PAGER,visited)
                        else if (index106 && !web && !paged && !editable && !masked && !inSearch &&
                            collection==null && slider==null && rawText.isNotBlank() && node.simple106())
                            BrowseNode106.identify(name,group104,node.canOpenPopup(),group106,cell?.let {
                                BrowseNode106.Cell(it.rowIndex,it.columnIndex,it.rowSpan,it.columnSpan)
                            }) else null
                        val item = Item60(id, text, if (inferredTab) "Tab" else role, tags, rect.box(), offeredActions,
                            browse106 = local,
                            verifiedTab = inferredTab, slider = slider, editable = editable, pager105 = paged,
                            parent104 = if(system && role in setOf("TextView","Switch","CheckBox","ToggleButton")) group104 else null,
                            display104 = if (system && !editable && !masked && !surface.dialog)
                                Perception62.display104(pkg,resource) else null,
                            emptyEditor = if (native176) actual176==null else editable && plainText && node.isEditable && node.isEnabled &&
                                Fields63.editorLabel(node.text?.toString(),node.hintText?.toString(),
                                    node.contentDescription?.toString(),node.isShowingHintText)==text,
                            searchField = editable && (native176 || inSearch || extendedEditor() && (node.inputType and
                                android.text.InputType.TYPE_MASK_VARIATION) != android.text.InputType.TYPE_TEXT_VARIATION_NORMAL),
                            editorHint = hint,
                            editorText = if (editable && node.isEditable && plainText && !node.isShowingHintText)
                                value?.takeIf{it.isNotEmpty() && it.length<=(if(verifyLong)Fields63.LONG_LIMIT else Fields63.LEGACY_LIMIT)}
                                else null)
                        // Only reuse a description already present in this exact public snapshot.
                        // Do not infer labels for groups, tab cells, input surfaces or controls.
                        items += if (!description.isNullOrEmpty() && rawText.isEmpty() && !system &&
                            verifyOnly == null && !surface.dialog && !inSearch && tabs == null && cell == null &&
                            collection == null && node.childCount == 0 && !node.isDismissable &&
                            !node.isContextClickable && !node.canOpenPopup() && !node.isTextEntryKey)
                            HandsStatus107.label(item, description, parent.takeIf { insideWeb && it.isNotEmpty() }) else item
                        if (index106 && group104!=null && !masked && !inSearch && !paged && !editable &&
                            node.childCount==0 && node.isEnabled && !node.isDismissable && !node.isContextClickable &&
                            !node.canOpenPopup() && tabs==null && cell==null && collection==null && group106==null &&
                            (role=="TextView" && actions.isEmpty() || text.isEmpty() &&
                                actions.singleOrNull() in setOf("progress","toggle")))
                            nativeLeaves[id]=Leaf138(node,group104)
                        if (!system && candidate && node.isEnabled)
                            tabs.addExternal(cell.rowIndex, cell.columnIndex, item, node.isSelected)
                        if (index106 && !network && !web && !inSearch && !native176 && !paged && !masked &&
                            (plainText || node.inputType==android.text.InputType.TYPE_NULL) &&
                            name == "android.widget.EditText" && node.vacant166(item, value, metadata) &&
                            // The masked field is never a target. System gesture insets
                            // apply to the actual scroll target, not this passive marker.
                            HandsPolicy60.clear(item.box, area, emptyList()))
                            vacantIndex166 = items.lastIndex
                        if (index106 && webHost && node.isFocused && description.isNullOrEmpty() &&
                            (item.state == "focused" || insideWeb && item.state == "parent=$parent focused"))
                            focusedWebHost = id
                        if (link)links175.add(id)
                        if (webHost && scrollEnabled && !scrollVeto175 && !masked && !webForm) {
                            val directions=node.directions175()
                            if (directions.isNotEmpty()) {
                                if (scrollHost175!=null)scrollVeto175=true
                                scrollHost175=id
                                scrollOps175=directions
                            }
                        }
                        if (id == requested) selected = node
                        context = id
                    }
                } else {
                    if(Mask62.forbidden("$rawText $state"))return protectedWindow()
                    if (editable || "masked" in state || Mask62.risk("$rawText $state")) return false
                }
            }
            val descendants=items.size
            val family104=visited
            val childGroup = if (index106 && !paged && collection!=null)
                BrowseNode106.Group(name,collection.rowCount,collection.columnCount,
                    collection.selectionMode,collection.isHierarchical) else null
            val count = node.childCount
            if (count !in 0..256) return false
            var row = if (index106 && insideWeb && !webHost && !paged && !webForm && !masked &&
                visible && onScreen && count in 2..12 && webEnabled)
                WebRow165.from(node, family104, context, rect.box()) else null
            for (index in 0 until count) {
                val child = node.getChild(index, 0)
                if (child == null) {
                    if (gapParent!=null || Handoff91.blocked || revision()!=rev || ++visited>512)
                        return rejected(ObservationFailure.CHILD_UNAVAILABLE)
                    if (!partialCandidate || !visible || !onScreen || depth==0 || !partial161() ||
                        !alignedRoot162(root,area) || !node.passiveParent173(rect.box(),area)) {
                        // A transient failure may still be replaced by a complete read.
                        onMissing?.invoke(surface,null)
                        return rejected(ObservationFailure.CHILD_UNAVAILABLE)
                    }
                    gapParent=node
                    gapBox=rect.box()
                    gapOrdinal=family104
                    gapIndex=index
                    continue
                }
                val start = items.size
                if (!visit(child, depth + 1, context, childTabs, inSearch, family104, paged,childGroup,nextHost,web)) return false
                if (index106 && webHost && !insideWeb && count == 1 && (webEnabled || scrollEnabled) &&
                    items.getOrNull(start)?.role == "WebView" && WebRow165.document(node,child,webDpi165))
                    webDocument165 = items[start].id
                if (row != null && (items.size != start + 1 || !row.add(child, items[start]))) row = null
            }
            if (row != null) webRows += row
            val group = items.subList(descendants, items.size)
            if (webHost && context == parent && group.isNotEmpty()) return protectedWindow()
            if (context != parent && group.size in 1..3)
                items[descendants - 1] = Perception62.caption(items[descendants - 1], group)
            if (!system && collection != null && childTabs != null) {
                val external = childTabs.externalIds(group)
                for (j in descendants until items.size) if (items[j].id in external) {
                    val item = items[j]
                    val selectedTab = "selected" in item.state.split(' ')
                    items[j] = item.copy(role = "Tab", externalTab = true, ops = if (selectedTab) emptyList() else item.ops)
                }
            }
            if(name=="android.widget.HorizontalScrollView"&&node.isEnabled&&node.isVisibleToUser&&
                node.viewIdResourceName?.startsWith("$pkg:id/")==true && !surface.dialog){
                val ids=Navigation61.semanticTabs(items.subList(descendants,items.size),
                    pkg in Apps60.packages.values,node.viewIdResourceName.substringAfterLast('/'))
                for(j in descendants until items.size)if(ids.isNotEmpty()&&(items[j].id in ids ||
                    (items[j].role=="LinearLayout" && "selected" in items[j].state.split(' '))))items[j]=items[j].copy(role="Tab", verifiedTab=true)
            }
            return true
        }

        if (!visit(root, 0, "")) {
            if (observationFailure == null) rejected(ObservationFailure.TREE_REJECTED)
            return null
        }
        // A later sibling, hidden web container or nested pager invalidates
        // the candidate. Keep the inherited veto on the complete subtree.
        if (index106 && (webContent || pagerCount>1)) {
            for (i in items.indices) if (items[i].browse106?.kind==BrowseNode106.Kind.PAGER)
                items[i]=items[i].copy(browse106=null,ops=emptyList())
        }
        val key176=field176
        if (key176!=null) {
            if (editorCount152!=1 || hosts152!=(if(key176.ime) 0 else 1) || webContent || pagerCount!=0 ||
                transientStatusVisible || search176()!=key176.grant || publicNetwork157()!=network) {
                protectedWindow()
                return null
            }
            val index=items.indexOfFirst { it.id==key176.id }
            if (index<0 || !key176.ime && searchIndex152!=index) return null
            items[index]=items[index].copy(nativeSearch152=true)
        } else if (index106 && hosts152==1 && editorCount152==1 && !webContent && pagerCount==0)
            searchIndex152?.let { index -> items[index]=items[index].copy(nativeSearch152=true) }
        // A later hidden editor also invalidates the single-field observation.
        // SearchView and multi-field forms keep their existing exact item shapes.
        if (hosts152 == 0 && editorCount152 == 1 && !webContent && pagerCount == 0)
            vacantIndex166?.let { index -> items[index] = items[index].copy(vacant166 = true) }
        if (!webForm && pagerCount == 0 && webRows.size == 1 && webTabs165()) {
            webRows.single().project(items)
            WebNav165.normalizeHost(items, focusedWebHost, webDocument165,webDpi165)
        }
        val raw = View60(pkg, window, rev, surface.display.right, surface.display.bottom, items.toList(), surface.dialog)
        val view = if (index106 && !webContent && pagerCount==0 &&
            items.any { it.text.isEmpty() && it.ops.singleOrNull() in setOf("progress","toggle") } &&
            linkedControls138()) projectControlLabels138(raw,nativeLeaves) else raw
        if (foreground(pkg)?.first != surface) {
            if (observationFailure == null) rejected(ObservationFailure.CHANGED_SURFACE)
            return null
        }
        if (revision() != rev || verifyOnly?.invoke() == false) {
            rejected(ObservationFailure.CHANGED_REVISION)
            return null
        }
        // All Android checks above, including the native label and omission
        // checks, use screen coordinates. Translate exactly once at the exit.
        fun capture(result: View60, node: Node?, transient: Boolean): Capture? {
            if (!surface.local162) return Capture(result, surface, node, transient,key176)
            val local = Window162.local(result, surface.target.box) ?: return null
            if (local.window162 != surface.target.box || Handoff91.blocked) return null
            return Capture(local, surface, node, transient)
        }
        val parent=gapParent
        if (parent!=null) {
            if (!partialCandidate || transientStatusVisible || Handoff91.blocked || !partial161()) return null
            val local=capture(view,null,false) ?: return null
            val box=Window162.box(local.view,gapBox ?: return null) ?: return null
            val pass=Partial161.Pass(local.view,box,gapOrdinal,gapIndex,visited)
            if (onMissing!=null) {
                if (Partial161.project(pass.view,listOf(box))==null) return null
                onMissing(surface,Missing173(parent,pass))
                rejected(ObservationFailure.CHILD_UNAVAILABLE)
                return null
            }
            if (previous==null || expected==null || parent!=previous.parent) return null
            return local.copy(view=Partial161.confirm173(previous.pass,pass) ?: return null)
        }
        val observed=LocalVision104.observed(view,pictures,illustration,webContent || pagerCount!=0 || items.any { it.nativeSearch152 }) {
            requested==null && localCaption?.invoke(it)==true
        }
        val checked=form.observe(observed)
        // The entire native tree has been traversed. Only the single verified
        // empty editor can become an inert obstacle in a public offline window.
        // An actual request for that node is always rejected at the actuator.
        if (index106 && !webContent && !network && !surface.dialog && pagerCount==0 &&
            editorCount152==1 && hosts152==0 && !transientStatusVisible && !gesture174 &&
            verifyOnly==null && key176==null && vacantIndex166!=null && window162()) {
            val empty=checked.items.singleOrNull { it.vacant166 }
            if(empty!=null && requested==empty.id)return null
            return capture(Passive178.observe(checked),selected,false)
        }
        if (!index106 || !webContent)return capture(checked, selected, transientStatusVisible)
        val host=scrollHost175?.takeIf {
            !scrollVeto175 && !webForm && pagerCount==0 && !transientStatusVisible &&
                webHosts175==(if(webDocument165==null)1 else 2) && webScroll175()
        }
        val projected=WebScroll175.project(checked,host,scrollOps175,webDocument165,webDpi165,links175)
        return capture(projected,selected,transientStatusVisible)
    }

    // A semantic link may contribute text but never an executable operation.
    // Treating an arbitrary clickable descendant as a link would conceal controls.
    @TargetApi(34)
    private fun Node.inertLink175()=extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString()=="link" &&
        isEnabled && isClickable && !isScrollable && !isEditable && inputType==0 && !isTextEntryKey &&
        !isCheckable && !isSelected && rangeInfo==null && !canOpenPopup() && !isDismissable &&
        stateDescription.isNullOrEmpty() && actionList.any { it.id==Action.ACTION_CLICK.id } &&
        actionList.all { it.label.isNullOrEmpty() && when(it.id) {
            Action.ACTION_CLICK.id, Action.ACTION_LONG_CLICK.id, Action.ACTION_CONTEXT_CLICK.id,
            Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id,
            Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id, Action.ACTION_SHOW_ON_SCREEN.id,
            Action.ACTION_NEXT_HTML_ELEMENT.id, Action.ACTION_PREVIOUS_HTML_ELEMENT.id,
            Action.ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id, Action.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id -> true
            else -> false
        } }

    @TargetApi(34)
    private fun Node.directions175():List<String> {
        if (className?.toString()!="android.webkit.WebView" || !isVisibleToUser || !isEnabled ||
            !isScrollable || isClickable || isLongClickable || isContextClickable || isDismissable ||
            isEditable || isTextEntryKey || inputType!=0 || isPassword || isAccessibilityDataSensitive ||
            isCheckable || isSelected || rangeInfo!=null || canOpenPopup() || !stateDescription.isNullOrEmpty() ||
            extras.getBoolean("AccessibilityNodeInfo.offscreen"))return emptyList()
        val role=extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString()
        if (role!=null && role!="rootWebArea")return emptyList()
        if (actionList.any { !it.label.isNullOrEmpty() || it.id in setOf(Action.ACTION_CLICK.id,
                Action.ACTION_LONG_CLICK.id,Action.ACTION_SET_TEXT.id,Action.ACTION_SCROLL_LEFT.id,
                Action.ACTION_SCROLL_RIGHT.id,Action.ACTION_PAGE_LEFT.id,Action.ACTION_PAGE_RIGHT.id) })
            return emptyList()
        return buildList {
            if (actionList.any { it.id==Action.ACTION_SCROLL_BACKWARD.id })add("up")
            if (actionList.any { it.id==Action.ACTION_SCROLL_FORWARD.id })add("down")
        }
    }

    @TargetApi(34)
    private fun Node.passiveActions174()=actionList.all { action ->
        action.label.isNullOrEmpty() && when(action.id) {
            Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id, Action.ACTION_SELECT.id,
            Action.ACTION_CLEAR_SELECTION.id, Action.ACTION_SHOW_ON_SCREEN.id, Action.ACTION_SET_SELECTION.id,
            Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id,
            Action.ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id, Action.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id -> true
            else -> false
        }
    }

    @TargetApi(34)
    private fun Node.passiveParent173(box:Box60,area:Box60):Boolean {
        if (!isEnabled || isFocused || isSelected || collectionInfo!=null || collectionItemInfo!=null ||
            liveRegion!=View.ACCESSIBILITY_LIVE_REGION_NONE || !stateDescription.isNullOrEmpty() ||
            className?.toString() !in setOf("android.view.ViewGroup","android.widget.FrameLayout",
                "android.widget.LinearLayout","android.widget.RelativeLayout",
                "androidx.constraintlayout.widget.ConstraintLayout")) return false
        val screen=Rect().also { getBoundsInScreen(it) }.box()
        val local=Rect().also { getBoundsInWindow(it) }.box()
        return screen==box && HandsPolicy60.clear(screen,area,emptyList()) &&
            local==Box60(box.left-area.left,box.top-area.top,box.right-area.left,box.bottom-area.top) &&
            actionList.all { it.label.isNullOrEmpty() && when(it.id) {
                Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id, Action.ACTION_SELECT.id,
                Action.ACTION_CLEAR_SELECTION.id, Action.ACTION_SHOW_ON_SCREEN.id,
                Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id -> true
                else -> false
            } }
    }

    @TargetApi(34)
    @Suppress("DEPRECATION")
    // Unlabelled platform focus and selection affordances are normal on a row.
    // An override, custom command or compound widget is never a plain destination.
    private fun Node.simple106():Boolean = isEnabled && (isClickable || isSelected) &&
        !isCheckable && !isLongClickable && !isContextClickable && !isDismissable &&
        !isScrollable && !isFocused && !isHeading && stateDescription.isNullOrEmpty() &&
        actionList.all { action ->
            action.label.isNullOrEmpty() && when(action.id) {
                Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id, Action.ACTION_SELECT.id,
                Action.ACTION_CLEAR_SELECTION.id, Action.ACTION_CLICK.id, Action.ACTION_SHOW_ON_SCREEN.id,
                Action.ACTION_ACCESSIBILITY_FOCUS.id, Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id,
                Action.ACTION_NEXT_AT_MOVEMENT_GRANULARITY.id, Action.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY.id -> true
                else -> false
            }
        }

    private fun act(node: Node, move: Move60): Boolean {
        val action = node.actions60()[move.op] ?: return false
        return permitted() && node.performAction(action, null)
    }

    override fun performVisual(before: Photo60, latest: Photo60, move: Move60, observed: ((Boolean) -> Unit)?,
                               authorized: () -> Boolean): Dispatch60 {
        if (Handoff91.blocked || verifyOnly != null || before.view.omitted161.isNotEmpty() ||
            latest.view.omitted161.isNotEmpty() || before.view.proof173!=null || latest.view.proof173!=null)
            return Dispatch60.STALE
        if (Build.VERSION.SDK_INT < 34) return Dispatch60.UNSUPPORTED
        return try {
            if (!authorized()) return Dispatch60.STALE
            val grant=visual174()
            if (grant==null) {
                if (before.view.window162!=null || latest.view.window162!=null ||
                    move.op=="tap_image" || move.op=="hold_image") return Dispatch60.STALE
            } else if (!browse106 || publicNetwork157() || observed==null || before.blocked63.isNotEmpty() ||
                latest.blocked63.isNotEmpty() || !OwnerSurface133.permits174(grant,before.view,move)) return Dispatch60.STALE
            val fresh = inspect(before.view.pkg, null,gesture174=grant!=null) ?: return Dispatch60.STALE
            val surface = fresh.surface
            val box = move.box ?: return Dispatch60.STALE
            if (!Pixel63.clear(before,box) || !Pixel63.clear(latest,box)) return Dispatch60.STALE
            val stroke = if (grant==null) {
                if (fresh.view.window162!=null) return Dispatch60.STALE
                Visual61.plan(before, latest, fresh.view, move, surface.target.box, surface.blocked,
                    surface.inner, SystemClock.uptimeMillis(), authorized())
            } else {
                if (fresh.view!=before.view || fresh.view!=latest.view || fresh.transientStatusVisible ||
                    !OwnerSurface133.permits174(grant,fresh.view,move)) return Dispatch60.STALE
                val local=GestureWindow174.local(fresh.view,surface.target.box,surface.display,surface.inner,
                    surface.blocked) ?: return Dispatch60.STALE
                val planned=Visual61.plan174(before,latest,fresh.view,move,local.area,local.blocked,
                    local.inner,SystemClock.uptimeMillis(),authorized()) ?: return Dispatch60.STALE
                local.screen(planned,box)
            } ?: return Dispatch60.STALE
            val swipe = stroke.x != stroke.endX || stroke.y != stroke.endY
            val duration=when {
                move.op=="hold_image" -> GestureWindow174.holdMillis(android.view.ViewConfiguration.getLongPressTimeout())
                    ?: return Dispatch60.STALE
                swipe -> 320L
                else -> 60L
            }
            val path = Path().apply {
                moveTo(stroke.x.toFloat(), stroke.y.toFloat())
                if (swipe) lineTo(stroke.endX.toFloat(), stroke.endY.toFloat())
            }
            val gesture = GestureDescription.Builder().setDisplayId(Display.DEFAULT_DISPLAY)
                .addStroke(GestureDescription.StrokeDescription(path, 0, duration)).build()
            val receipt = GestureResult115(gesture, observed)
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription) = receipt.report(gestureDescription, true)
                override fun onCancelled(gestureDescription: GestureDescription) = receipt.report(gestureDescription, false)
            }
            val main = Handler(Looper.getMainLooper())
            if (!authorized()) return Dispatch60.STALE
            if (foreground(before.view.pkg)?.first != surface) {
                handoffRequired = true
                return Dispatch60.STALE
            }
            if (visual174()!=grant || grant!=null && (!authorized() || Handoff91.blocked) ||
                revision() != fresh.view.revision ||
                SystemClock.uptimeMillis() - latest.capturedAt !in 0L..2500L || !permitted()) return Dispatch60.STALE
            if (service.dispatchGesture(gesture, callback, main)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
        } catch (_: RuntimeException) { Dispatch60.UNKNOWN }
    }
}

@Suppress("DEPRECATION")
private fun Node.binaryChecked108(): Boolean? =
    if (Build.VERSION.SDK_INT >= 36) HandsPolicy60.binary108(getChecked()) else isChecked

// Some virtual inputs have no inputType, SET_TEXT action or visible label.
// Check the Android semantics before dropping an otherwise empty node.
@TargetApi(34)
private fun Node.formInput157(name: String): Boolean = when (name.substringAfterLast('.')) {
    "Spinner", "NumberPicker", "RadioButton", "AutoCompleteTextView", "MultiAutoCompleteTextView" -> true
    else -> isTextEntryKey || isShowingHintText || isContentInvalid || !error.isNullOrEmpty() ||
        actionList.any { it.id == Action.ACTION_PASTE.id || it.id == Action.ACTION_IME_ENTER.id }
}

@TargetApi(34)
private fun Node.vacant166(item: Item60, value: String?, metadata: String): Boolean {
    if (!isEditable || !isEnabled || isPassword || isFocused || isAccessibilityFocused || isSelected ||
        isCheckable || isTextEntryKey || isContentInvalid || !error.isNullOrEmpty() ||
        childCount != 0 || rangeInfo != null || !stateDescription.isNullOrEmpty() ||
        textSelectionStart > 0 || textSelectionEnd > 0 || item.state != "editable" || item.searchField ||
        inputType and android.text.InputType.TYPE_MASK_VARIATION != android.text.InputType.TYPE_TEXT_VARIATION_NORMAL)
        return false
    // editorText can be absent even for a long nonempty value. Only Android's
    // explicit hint flag permits nonempty text, and it must be the exact hint.
    val hint = hintText?.toString()
    if (isShowingHintText && hint.isNullOrBlank() ||
        !value.isNullOrEmpty() && (!isShowingHintText || value != hint)) return false
    if (inputType==android.text.InputType.TYPE_NULL) {
        // A virtual native field can omit its input class. No text, no focus and
        // a separately verifiable public hint are required. No writing privilege.
        if (!value.isNullOrEmpty() || hint.isNullOrBlank() || !contentDescription.isNullOrEmpty() ||
            item.text!=Fields63.editorLabel(null,hint,null,false) || item.editorText!=null ||
            item.editorHint!=null || item.emptyEditor) return false
    } else if (item.text.isEmpty()) {
        if (!hint.isNullOrEmpty() || !contentDescription.isNullOrEmpty()) return false
    } else if (!item.emptyEditor || item.text != item.editorHint) return false
    val label = "$metadata ${item.text}"
    return LocalFrame106.publicText(label) && Guard71.safe(label, answer = true) &&
        !PublicNumbers149.identifying157(label) && !Visual61.risky(label)
}

private fun Node.label60(value: String?, role: String, slider: Slider62?) =
    listOfNotNull(value, contentDescription, hintText)
        .map { it.toString().trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")
        .ifBlank {
            if (role == "ImageView" || role == "ImageButton" || slider != null)
                tooltipText?.toString()?.trim().orEmpty() else ""
        }

private fun Node.state60(noAction: Boolean, editable: Boolean, slider: Slider62?, mask: Boolean,
                         description: String?) = buildList {
    if (mask) add("masked")
    if (!isEnabled) add("disabled")
    if (noAction && (isClickable || isLongClickable || isScrollable)) add("interactive")
    if (isCheckable) add("checked=${binaryChecked108() ?: "unknown"}")
    if (isSelected) add("selected")
    if (editable) add("editable")
    if (isFocused) add("focused")
    if (isHeading) add("heading")
    if (slider != null) add(if (slider.valid) slider.description() else "range=unknown")
    description?.let { add(HandsPolicy60.describe139(it)) }
}.joinToString(" ")

private fun Node.slider62() = rangeInfo?.let { Slider62(it.min, it.max, it.current, it.type) }

private fun Node.actions60(): Map<String, Int> {
    if (!isEnabled || isCheckable && binaryChecked108() == null) return emptyMap()
    val supported = actionList.map { it.id }.toSet()
    val ops = linkedMapOf<String, Int>()
    fun offer(op: String, action: Action) {
        if (action.id in supported) ops[op] = action.id
    }
    // A scroll on a slider is a mutation. Never expose it as automatic navigation.
    if (rangeInfo != null || Action.ACTION_SET_PROGRESS.id in supported) {
        if (!isCheckable && !isEditable && slider62()?.valid == true) offer("progress", Action.ACTION_SET_PROGRESS)
        return ops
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
    return ops
}

/** Re-read an isolated control in an already authorised window. A disabled
 * control may still report its measurement after Android accepted a change. */
internal fun Node.control108(id: String): Item60? {
    if (Build.VERSION.SDK_INT < 34 || !isVisibleToUser || isEditable || inputType != 0 ||
        isPassword || isTextEntryKey || isAccessibilityDataSensitive ||
        actionList.any { it.id == Action.ACTION_SET_TEXT.id }) return null
    val pkg = packageName?.toString() ?: return null
    val name = className?.toString() ?: return null
    val resource = viewIdResourceName
    val metadata = listOfNotNull(name.substringAfterLast('.'), resource?.substringAfterLast('/'),
        paneTitle, containerTitle, tooltipText, error).joinToString(" ")
    if (Mask62.forbidden(metadata) || Mask62.risk(metadata)) return null
    val role = Perception62.role(name, pkg, resource)
    val slider = slider62()
    if (isCheckable == (slider != null)) return null
    val description = stateDescription?.toString()
    if (!HandsPolicy60.description108(description)) return null
    val actions = actions60().keys.toList()
    val original = label60(text?.toString(), role, slider)
    val linked = if (original.isEmpty() && actions.singleOrNull() in setOf("progress","toggle"))
        nativeLabel138() else null
    val label = linked?.text?.toString() ?: original
    val state = state60(actions.isEmpty(), false, slider, false, description)
    if (state.length > 160 || label.length > 512 || Mask62.forbidden("$label $state") ||
        Mask62.risk("$role $label $state")) return null
    val r = Rect().also { getBoundsInScreen(it) }
    if (r.isEmpty) return null
    return Item60(id, label, role, state, Box60(r.left, r.top, r.right, r.bottom), actions, slider = slider,
        linkedLabel138 = linked?.bounds138())
}

/** Recheck the live handle just before a single native action. The caller
 * still needs a separate stable observation and Guard60.applied afterwards. */
internal fun dispatchControl108(before: View60, fresh: View60, node: Node, move: Move60,
                                current: () -> Boolean): Dispatch60 {
    fun sameWindow() = node.windowId == fresh.window && node.packageName?.toString() == fresh.pkg
    if (move.op !in setOf("toggle", "progress") || !current() || !sameWindow() ||
        !node.refresh() || !sameWindow()) return Dispatch60.STALE
    val reported = node.control108(move.id) ?: return Dispatch60.STALE
    if (!HandsPolicy60.nativeControl108(before, fresh, move, reported)) return Dispatch60.STALE
    val action = node.actions60()[move.op] ?: return Dispatch60.STALE
    val args = if (move.op == "progress") Bundle().apply {
        putFloat(Node.ACTION_ARGUMENT_PROGRESS_VALUE, move.value.toFloat())
    } else null
    if (!current()) return Dispatch60.STALE
    return if (node.performAction(action, args)) Dispatch60.ACCEPTED else Dispatch60.UNKNOWN
}

internal data class Leaf138(val node:Node,val parent:Int)

private fun Node.bounds138() = Rect().also { getBoundsInScreen(it) }.let {
    Box60(it.left,it.top,it.right,it.bottom)
}

// Resolve only native siblings encountered by the complete traversal. Never retain node handles.
internal fun projectControlLabels138(view:View60, leaves:Map<String,Leaf138>):View60 {
    val links = mutableMapOf<String,String>()
    for (item in view.items) {
        if (item.text.isNotEmpty() || item.ops.singleOrNull() !in setOf("progress","toggle")) continue
        val control = leaves[item.id] ?: continue
        val caption = control.node.nativeLabel138() ?: continue
        val match = leaves.entries.singleOrNull { it.value.node == caption } ?: return view
        val label = view.items.singleOrNull { it.id == match.key } ?: return view
        if (match.value.parent != control.parent || control.node.bounds138() != item.box ||
            caption.windowId != view.window || caption.packageName?.toString() != view.pkg ||
            label.box != caption.bounds138() || label.text != caption.text?.toString()) return view
        links[item.id] = label.id
    }
    return ControlLabel138.project(view,links)
}
