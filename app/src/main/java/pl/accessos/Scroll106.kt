package pl.accessos

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/** Metadata for the one pending motion. No node, event, caption or editor is retained. */
internal class Scroll106(before: View60, private val box: Box60, private val sentAt: Long,
                         private val returnFrom: Int? = null, downFrom:Int? = 0) {
    data class Sample(val pkg: String, val window: Int, val revision: Long, val at: Long,
                      val box: Box60, val y: Int, val max: Int, val delta: Int)

    // Android events use screen coordinates. Translate against the original
    // window, without retaining its labels, fields or redacted regions.
    private val source = before.copy(items=emptyList(),omitted161=emptyList())
    private val origin = returnFrom ?: downFrom
    private var last: Sample? = null
    private var invalid = false
    private var stationary = true
    // Android may omit a pixel delta (-1). The absolute position must
    // still be monotone, and returning requires an exact final zero.
    private fun followsDirection(sample: Sample, prior: Sample?): Boolean =
        if (returnFrom == null) sample.y > 0 && sample.delta >= -1 && sample.y >= (prior?.y ?: origin ?: 0)
        else returnFrom > 0 && sample.delta <= 0 && sample.y <= (prior?.y ?: returnFrom)

    fun observe(sample: Sample?) {
        val prior = last
        // A missing delta (-1) is never evidence that Android stayed put.
        stationary = stationary && sample != null && sample.delta == 0 && sample.y == origin
        if (sample == null || sample.pkg != source.pkg || sample.window != source.window ||
            sample.revision <= (prior?.revision ?: source.revision) || Window162.box(source,sample.box) != box ||
            sample.at < (prior?.at ?: sentAt) || sample.at - sentAt !in 0L..4_000L ||
            sample.max <= 0 || sample.y !in 0..sample.max || (prior != null && prior.max != sample.max) ||
            (sample.delta == 0 && sample.y != (prior?.y ?: origin)) ||
            (!stationary && !followsDirection(sample,prior))) invalid = true
        last = sample
    }

    private fun bound(after:View60) = last?.takeIf {
        !invalid && after.pkg == source.pkg && after.window == source.window &&
            after.window162 == source.window162 && it.revision <= after.revision
    }

    fun unchanged(after:View60) = stationary && bound(after)?.revision == after.revision

    // A longer visit can stop at an intermediate offset. That alone never
    // proves a return to the original page for Discovery105.
    fun observedPosition(after:View60) = bound(after)?.takeUnless { stationary }?.y
    fun position(after: View60) = observedPosition(after)?.takeIf { returnFrom == null || it == 0 }
    fun confirmed(after: View60) = position(after) != null

    companion object {
        // A virtual list can supply offsets without pixel deltas. Only accept
        // it in conjunction with the new reverse action and a verified page.
        fun sample(event: AccessibilityEvent, revision: Long): Sample? {
            if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED ||
                event.scrollDeltaX !in -1..0 || event.scrollX !in -1..0 ||
                SystemClock.uptimeMillis() - event.eventTime !in 0L..4_000L) return null
            val source = event.source ?: return null
            val pkg = event.packageName?.toString() ?: return null
            if (source.packageName?.toString() != pkg || source.windowId != event.windowId ||
                source.className?.toString()?.substringAfterLast('.') != "ScrollView" ||
                !source.isEnabled || !source.isVisibleToUser || !source.isScrollable) return null
            val bounds = Rect().also { source.getBoundsInScreen(it) }
            return Sample(pkg,event.windowId,revision,event.eventTime,
                Box60(bounds.left,bounds.top,bounds.right,bounds.bottom),
                event.scrollY,event.maxScrollY,event.scrollDeltaY)
        }
    }
}
