package pl.accessos

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Main-thread, one-use bindings. Do not retain frames, including the temporary
 * pre-dispatch refresh, after their owner has released them. */
internal class PostGestureCapture(
    private val ownerGesture127: (Grant61, View60) -> Boolean = { _,_ -> false }
) {
    class Session(val access: Access96, val grant: Grant61, private val canvas: View60?,
                  val gesture174: Boolean = false,
                  private val live: () -> Boolean) {
        private var source: WeakReference<Photo60>? = null
        private var revoked = false
        private var claimed: Move60? = null
        private var sampled: Target? = null
        private var checkingEffect = false
        fun attach(photo: Photo60): Boolean {
            if (source != null || access == Access96.OWNER && (canvas != photo.view || !current())) return false
            source = WeakReference(photo)
            return true
        }
        fun owns(photo: Photo60) = source?.get() === photo
        fun current(): Boolean {
            if (!revoked && !runCatching { live() }.getOrDefault(false)) revoked = true
            return !revoked
        }
        fun claim(move: Move60): Boolean {
            if (claimed != null || sampled != null) return false
            claimed = move
            return true
        }
        fun eligible(before: Photo60, move: Move60, view: View60, now: Long) =
            owns(before) && claimed == move && current() &&
                (access != Access96.OWNER || canvas == before.view && (checkingEffect || canvas == view)) &&
                validEffect(access,grant,before,move,view,now,gesture174)

        fun bind(target: Target): Boolean {
            if (sampled != null || (access == Access96.OWNER || claimed != null) && claimed != target.move)
                return false
            if (access == Access96.OWNER && (canvas == null ||
                    !target.onSurface(source?.get(),grant,canvas,gesture174))) return false
            sampled = target
            return true
        }
        // Only a consumed refresh can be used to measure a changed destination.
        fun beginEffect() { checkingEffect = sampled != null }
        fun baseline(move: Move60) = sampled?.takeIf { it.move == move }
    }

    // Sample one masked source row at a time, before any resizing or JPEG.
    // The fingerprint is local to this one dispatch and never part of Photo60.
    class Target internal constructor(before: Photo60, val move: Move60, private val box: Box60) {
        private val source = WeakReference(before)
        private var stamp: String? = null
        private var capturedAt = 0L
        private var sameView = false

        fun sample(view: View60, zones: List<Box60>, at: Long, read: (Int,Int,IntArray) -> Unit): Boolean {
            val before = source.get() ?: return false
            if (stamp != null || at <= before.capturedAt || !Guard60.sameObservationWindow(before.view,view) ||
                Mask62.plan(view)?.withPixels(zones)?.clear(box) != true) return false
            stamp = Ground60.rawStamp(box.right - box.left,box.bottom - box.top) { y,row ->
                read(box.left,box.top+y,row)
            }
            capturedAt = at
            sameView = before.view == view
            return true
        }

        fun onSurface(before: Photo60?, grant: Grant61, canvas: View60, gesture174:Boolean=false) =
            sameView && before != null && source.get() === before && before.view == canvas &&
                if (gesture174) OwnerSurface133.permits174(grant,canvas,move) &&
                    OwnerSurface133.permits174(grant,canvas,move.copy(box=box))
                else OwnerSurface133.permits(grant,canvas,move) &&
                    OwnerSurface133.permits(grant,canvas,move.copy(box=box))

        fun matches(before: Photo60, frame: Photo60) =
            source.get() === before && stamp != null && capturedAt == frame.capturedAt &&
                box == Visual61.effectTarget(before,frame,move) && Pixel63.clear(frame,box)

        fun changed(before: Photo60, after: Photo60, next: Target) =
            source.get() === before && stamp != null && next.move == move && next.box == box &&
                next.capturedAt > capturedAt && next.matches(before,after) && next.stamp != stamp
    }

    private val frames = WeakHashMap<ByteArray, Session>()

    // Missing gesture consent must not prevent an independently authorised read.
    // Keep the full original public outline, never a bitmap or the export closure.
    fun approval(view: View60, access: Access96, grant: Grant61, current: () -> Boolean): Session? {
        if (access == Access96.DEV && grant.mode == Access61.VISUAL) return Session(access,grant,null,live=current)
        if (access != Access96.OWNER || !OwnerSurface133.eligible(grant,view)) return null
        val source = view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
        return Session(access,grant,source) { current() && ownerGesture127(grant,source) }
    }

    fun approval174(view:View60, access:Access96, grant:Grant61, current:()->Boolean):Session? {
        if (access!=Access96.OWNER || !OwnerSurface133.eligible174(grant,view)) return null
        val source=view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
        return Session(access,grant,source,gesture174=true,live=current).takeIf { it.current() }
    }

    fun approved(photo: Photo60, access: Access96, grant: Grant61, current: () -> Boolean) =
        approved(photo,approval(photo.view,access,grant,current))

    fun approved(photo: Photo60, session: Session?) {
        if (session != null && session.attach(photo)) frames[photo.jpeg] = session
    }

    fun begin(before: Photo60, access: Access96, grant: Grant61, move: Move60, now: Long): Session? {
        val session = frames[before.jpeg] ?: return null
        if (!session.owns(before) || session.access != access || session.grant != grant ||
            !session.claim(move) || !session.eligible(before,move,before.view,now)) return null
        return session
    }

    fun bind(before: Photo60, grant: Grant61, latest: Photo60, target: Target): Boolean {
        val session = frames[before.jpeg] ?: return false
        return session.owns(before) && session.grant == grant && session.current() &&
            target.matches(before,latest) && Visual61.validThrough(before,latest) != null && session.bind(target)
    }

    fun take(photo: Photo60): Session? {
        val session = frames[photo.jpeg] ?: return null
        if (!session.owns(photo)) return null
        frames.remove(photo.jpeg)
        session.beginEffect()
        return session
    }

    fun clear() = frames.clear()

    companion object {
        fun target(before: Photo60, move: Move60): Target? {
            val box = Visual61.effectTarget(before,before,move) ?: return null
            return if (Pixel63.clear(before,box)) Target(before,move,box) else null
        }

        fun eligible(grant: Grant61, before: Photo60, move: Move60, view: View60, now: Long) =
            validEffect(Access96.DEV,grant,before,move,view,now)

        private fun ownerMove(move: Move60) = when (move.op) {
            "tap", "swipe_up", "swipe_down", "swipe_left", "swipe_right" ->
                move == Move60(move.op,value=move.value,box=move.box)
            "drag_slider" -> move.id.isEmpty() && move.chart == null && move.track?.profile != null
            else -> false
        }

        private fun validEffect(access: Access96, grant: Grant61, before: Photo60, move: Move60,
                                view: View60, now: Long, gesture174:Boolean=false): Boolean {
            val box = move.box ?: return false
            if (gesture174) return access==Access96.OWNER && before.intact() && before.blocked63.isEmpty() &&
                now-before.capturedAt in 0L..60_000L && Guard60.sameObservationWindow(before.view,view) &&
                OwnerSurface133.permits174(grant,before.view,move) && OwnerSurface133.eligible174(grant,view) &&
                Visual61.question174(before.view,move)!=null && Pixel63.clear(before,box) &&
                Mask62.sameZones(before.view,view) && Mask62.whole171(view)
            val allowed = when (access) {
                Access96.DEV -> grant.mode == Access61.VISUAL && grant.allows(move.op) &&
                    ImageGate104.eligible(access,grant,before.view)
                Access96.OWNER -> ownerMove(move) && OwnerSurface133.permits(grant,before.view,move)
                else -> false
            }
            return allowed && Guard60.sameObservationWindow(before.view,view) && before.intact() &&
                now - before.capturedAt in 0L..60_000L && ImageGate104.eligible(access,grant,view) &&
                Mask62.sameZones(before.view,view) && Pixel63.clear(before,box) &&
                (Visual61.question(before.view,move) != null || Visual61.iconQuestion(before.view,move) != null ||
                    Shape63.question(before.view,move) != null)
        }

        fun compare(before: Photo60, move: Move60, after: Photo60): Boolean = try {
            Visual61.effect(before,after,move) == VisualEffect61.REGION_CHANGED &&
                (move.op != "drag_slider" || Shape63.measure(move,after).track?.let {
                    move.track?.moved(it,move.percent ?: 0)
                } == true)
        } catch (_: RuntimeException) {
            false
        } finally {
            after.jpeg.fill(0)
        }
    }
}
