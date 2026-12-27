package pl.accessos

import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action

/** The original AndroidX ViewPager has a horizontal logical axis. A class
 * suffix, a nested list or the inherited pager105 veto is not proof of it. */
internal object PagerNode111 {
    private const val CLASS = "androidx.viewpager.widget.ViewPager"

    fun actions(node:Node):Map<String,Int>? {
        if (node.className?.toString()!=CLASS || !node.isEnabled || !node.isVisibleToUser ||
            !node.isScrollable || node.childCount==0 || node.isCheckable || node.isClickable ||
            node.isLongClickable || node.isContextClickable || node.isDismissable || node.canOpenPopup() ||
            node.isEditable || node.inputType!=0 || node.isTextEntryKey || node.rangeInfo!=null ||
            node.collectionItemInfo!=null || node.collectionInfo!=null) return null
        val actions=node.actionList
        if (actions.any { action -> !action.label.isNullOrEmpty() || when(action.id) {
            Action.ACTION_FOCUS.id, Action.ACTION_CLEAR_FOCUS.id, Action.ACTION_SELECT.id,
            Action.ACTION_CLEAR_SELECTION.id, Action.ACTION_ACCESSIBILITY_FOCUS.id,
            Action.ACTION_CLEAR_ACCESSIBILITY_FOCUS.id, Action.ACTION_SHOW_ON_SCREEN.id,
            Action.ACTION_SCROLL_FORWARD.id, Action.ACTION_SCROLL_BACKWARD.id -> false
            else -> true
        } }) return null
        val ids=actions.map { it.id }.toSet()
        if (ids.size!=actions.size) return null
        return buildMap {
            if (Action.ACTION_SCROLL_FORWARD.id in ids) put("right",Action.ACTION_SCROLL_FORWARD.id)
            if (Action.ACTION_SCROLL_BACKWARD.id in ids) put("left",Action.ACTION_SCROLL_BACKWARD.id)
        }.takeIf { it.isNotEmpty() }
    }

    // The controller owns the app grant and the verified route. This second
    // boundary only narrows the exact observation to the one native handle.
    fun action(before:View60,fresh:View60,move:Move60,node:Node):Int? {
        if (before!=fresh || move!=Move60(move.op,move.id) || !HandsPolicy60.permits(before,fresh,move) ||
            fresh.window!=node.windowId || fresh.pkg!=node.packageName?.toString() || !Mask62.allowed(fresh) ||
            Disclosure62.restricted(fresh).isNotEmpty() || fresh.items.any { it.role.endsWith("WebView") })
            return null
        val pager=fresh.items.singleOrNull { it.browse106?.kind==BrowseNode106.Kind.PAGER } ?: return null
        if (move.id!=pager.id || pager.role!="ViewPager" || !pager.pager105 || pager.editable ||
            pager.slider!=null || Guard60.classify(pager,move.op,view=fresh)!=Decision60.AUTO) return null
        val native=actions(node) ?: return null
        return native[move.op]?.takeIf { native.keys.toList()==pager.ops }
    }
}
