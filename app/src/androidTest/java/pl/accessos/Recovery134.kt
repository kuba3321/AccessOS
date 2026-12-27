package pl.accessos

import android.app.UiAutomation
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/**
 * One external disturbance during an OWNER visit. The second proposal is
 * already complete. No reply is changed, injected into the model, or used to
 * pick the tester's action. This actor never enters the app's runtime.
 */
internal class Recovery134(
    private val automation: UiAutomation,
    private val grant: Grant61,
    private val authorized: () -> Boolean
) {
    private val visited = mutableListOf<BrowsePage106>()
    private var proposed: Move60? = null
    private var inserted: View60? = null
    private var citation: String? = null

    companion object {
        // UiAutomation does not request the interactive window list. The
        // existing guarded service owns the list. Cross-check the QA root
        // without changing automation flags or inspecting any other tree.
        fun matches(automation:UiAutomation, service:NavService, view:View60):Boolean {
            if(view.pkg!=ExternalApp109.HOURS.pkg || view.dialog || !Guard60.pager106(view))return false
            val active=service.windows.singleOrNull { it.isActive && it.isFocused } ?: return false
            if(active.type!=AccessibilityWindowInfo.TYPE_APPLICATION || active.id!=view.window ||
                active.getRoot(0)?.packageName?.toString()!=view.pkg)return false
            val root=automation.rootInActiveWindow ?: return false
            return root.windowId==view.window && root.packageName?.toString()==view.pkg
        }
    }

    private fun <T> onMain(action: () -> T): T {
        check(Looper.myLooper()!=Looper.getMainLooper())
        val once=FutureTask<T> { check(authorized()); action() }
        check(Handler(Looper.getMainLooper()).post(once))
        try { return once.get(3,TimeUnit.SECONDS) } finally { once.cancel(false) }
    }

    private fun disturb(before: BrowsePage106): View60 {
        val v=before.view
        // Independently scroll forward just once. The test is invalid on
        // anything other than the pinned, already visible, offline pager.
        val next=Move60("right",checkNotNull(before.pager).id)
        check(inserted==null && before.canTurn(next))
        val service=checkNotNull(NavService.current)
        check(matches(automation,service,v))
        val actor=Hands60(service,permitted={
            NavService.current===service && authorized() && !Handoff91.blocked &&
                service.revision60==v.revision && !Registry61.anyMic(service) && Registry61.current(service,grant)
        },browse106=true) { service.revision60 }
        onMain {
            check(service.revision60==v.revision && actor.observe(v.pkg)==v)
            check(actor.dispatch(v,next)==Dispatch60.ACCEPTED)
        }
        // Give Android time to finish the animation while the real controller
        // still watches the foreground, the grant and STOP.
        SystemClock.sleep(950)
        fun observe()=onMain {
            check(NavService.current===service && !Handoff91.blocked && !Registry61.anyMic(service))
            checkNotNull(actor.observe(v.pkg)).also {
                check(it.revision>v.revision && Guard60.sameObservationWindow(v,it) &&
                    Privacy91.windowAllowed(grant.pkg,it) && !it.dialog && !actor.handoffRequired)
            }
        }
        val fresh=observe()
        SystemClock.sleep(210)
        check(observe()==fresh && before.pageChangeError(next,checkNotNull(BrowsePage106.read(grant,fresh)))==null)
        return fresh
    }

    @Synchronized fun checkProposal(seq:Int, view:View60, move:Move60) {
        check(seq in 1..4 && seq==visited.size+1 && grant.pkg==ExternalApp109.HOURS.pkg &&
            !grant.network && !grant.assisted95 && grant.mode==Access61.NAV && grant.autoTabs &&
            view.pkg==grant.pkg && !view.dialog && Privacy91.windowAllowed(grant.pkg,view))
        val page=checkNotNull(BrowsePage106.read(grant,view))
        val root=checkNotNull(page.pager)
        check(visited.none { it.outline==page.outline })
        visited.lastOrNull()?.let { previous ->
            check(Guard60.sameObservationWindow(previous.view,view) && previous.view.revision<view.revision)
            if(seq==3) {
                val changed=checkNotNull(inserted)
                check(Guard60.sameObservationWindow(changed,view) && changed.items==view.items)
            } else check(previous.pageChangeError(checkNotNull(proposed),page)==null)
        }
        if(seq<4) {
            check(move==Move60(move.op,root.id) && page.canTurn(move))
            proposed=move
            if(seq==2)inserted=disturb(page)
        } else {
            check(move==Move60("done",move.id))
            val item=page.visible.single { it.id==move.id }
            check(item.pager105 && item!=root && page.readable(item.id) && Ground60.safeLabel(item.text) &&
                !VoicePrivacy96.secret(item.text) && "disabled" !in item.state.split(' '))
            val key=ScreenIndex105.labelKey(item.text)
            check(key.isNotBlank() && visited.none { prior -> prior.visible.any { ScreenIndex105.labelKey(it.text)==key } })
            citation=checkNotNull(ScreenReading60.capture(view,move.id)?.read(view))
        }
        visited.add(page)
    }

    @Synchronized fun verify(spoken:String) {
        val text=checkNotNull(citation)
        check(visited.size==4 && inserted!=null && text.isNotBlank() && privateChunks(text)==privateChunks(spoken))
    }
}
