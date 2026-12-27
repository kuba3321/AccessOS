package pl.accessos

import android.os.Build
import android.os.Bundle

/** Read-only diagnostics after Acceptance104 has checked the test device,
 * pairing, application and grant. No action, view handle or label is returned. */
internal object BrowseWindow106 {
    fun inspect(report:Bundle, grant:Grant61, v:View60) {
        if (BuildConfig.BUILD_TYPE!="mobileQa" || Build.HARDWARE!="ranchu" || Build.VERSION.SDK_INT!=36 ||
            !Owner105.eligible(grant) || grant.mode!=Access61.NAV || v.dialog ||
            !Privacy91.windowAllowed(grant.pkg,v)) return
        val page=BrowsePage106.read(grant,v)
        report.putBoolean("browsePage106",page!=null)
        if (page==null) return
        report.putString("browseField106",page.field.name)
        for (kind in BrowseNode106.Kind.entries) {
            report.putInt("browse106_"+kind.name,page.visible.count { it.browse106?.kind==kind })
        }
        val choices=page.visible.filter { "click" in it.ops }.map { page.click(it.id) }
        report.putInt("browseAuto106",choices.count { it==Decision60.AUTO })
        report.putInt("browseAsk106",choices.count { it==Decision60.ASK })
        report.putInt("browseDeny106",choices.count { it==Decision60.DENY })
        report.putInt("browseScroll106",page.list?.let { list ->
            list.ops.count { it in setOf("up","down") && page.scrollable(Move60(it,list.id)) }
        } ?: 0)
    }

    /** Snapshot counters from the actual controller, never a second test driver. */
    fun metrics(report:Bundle, browse:Browse106) {
        if (BuildConfig.BUILD_TYPE!="mobileQa" || Build.HARDWARE!="ranchu" || Build.VERSION.SDK_INT!=36) return
        report.putInt("browseMoves106",browse.verifiedMoves)
        report.putInt("browseReturns106",browse.verifiedReturns)
        report.putInt("browseDepth106",browse.depth)
    }
}
