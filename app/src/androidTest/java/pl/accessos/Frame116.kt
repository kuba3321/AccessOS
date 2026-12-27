package pl.accessos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings

/** Counts from a single public window. No image encoding, recipient,
 * gestures or fallback on a refusal. */
internal object Frame116 {
    val frameOnly = setOf(ExternalApp109.COUNTER, ExternalApp109.FLOW, ExternalApp109.TOUCH, ExternalApp109.PIXELS)
    val apps = frameOnly + setOf(ExternalApp109.PLANETARIO,ExternalApp109.DEFENCE,ExternalApp109.HOURS)

    fun isolated(c: Context, app: ExternalApp109) = app in apps &&
        c.getSystemService(UserManager::class.java)?.isSystemUser == true &&
        Settings.Global.getInt(c.contentResolver,Settings.Global.WIFI_ON,-1) == 0 &&
        Resources.getSystem().configuration.locales[0]?.language == "en" && !MilaVault.configured(c) &&
        c.packageManager.checkPermission(Manifest.permission.POST_NOTIFICATIONS,app.pkg) ==
            PackageManager.PERMISSION_DENIED

    // Eligibility is a technical prerequisite only. The NAV comparison does
    // not install a second grant or create an OWNER profile.
    fun eligible(report: Bundle, grant: Grant61, view: View60): Boolean {
        val dev = ImageGate104.eligible(Access96.DEV,grant,view)
        val owner = ImageGate104.eligible(Access96.OWNER,grant.copy(mode=Access61.NAV),view)
        report.putBoolean("devVisual116",dev)
        report.putBoolean("ownerNav116",owner)
        // Geometry only, never issue a permit or construct a transport.
        report.putBoolean("ownerSurface133",OwnerSurface133.eligible(grant.copy(mode=Access61.NAV),view))
        report.putInt("width116",view.width)
        report.putInt("height116",view.height)
        val items = Disclosure62.exposed(view)
        report.putInt("treeItems116",items.size)
        report.putInt("treeOps116",items.sumOf { it.ops.size })
        return dev && (items.isNotEmpty() || view.items.isEmpty() && LocalVision104.area(view)!=null)
    }

    class Counts(val zones: Int, val items: Int, val ops: Int)

    fun mask(view: View60, bitmap: Bitmap, texture: (String) -> Unit, live: () -> Boolean,
             failure: (CaptureFailure106) -> Unit): Counts? {
        check(live() && bitmap.isMutable && bitmap.width == view.width && bitmap.height == view.height)
        // Coarse diagnostics only. A refusal still discards the entire window.
        val seen=mutableSetOf<String>()
        val run=IntArray(view.width)
        val prev=IntArray(view.width)
        val original = bitmap.generationId
        val prepared = try { Pixel63.whole171(view,read={ y,row ->
            check(live())
            bitmap.getPixels(row,0,row.size,0,y,row.size,1)
            val band=when { y<view.height/10->"head";y>=view.height*9/10->"foot";else->"middle" }
            var chain=0
            for(x in row.indices) {
                val c=row[x]
                chain=if(x>0 && c!=row[x-1])chain+1 else 0
                run[x]=if(y>0 && c!=prev[x])run[x]+1 else 0
                if(c ushr 24 !=255)seen.add("alpha_$band")
                if(chain==32)seen.add("row_$band")
                if(run[x]==32)seen.add("column_$band")
                prev[x]=c
            }
        },qaFailure=failure) } finally {
            prev.fill(0)
            run.fill(0)
            texture(seen.sorted().joinToString(","))
        } ?: return null
        check(live() && bitmap.generationId==original && prepared.zones.isEmpty())
        // An empty payload is intentionally unusable for dispatch or transmission.
        val projection = Photo60(view,ByteArray(0),"",rawStamp=prepared.raw,blocked63=prepared.zones)
        check(Pixel63.valid(projection))
        val items = Pixel63.exposed(projection)
        return Counts(prepared.zones.size,items.size,items.sumOf { it.ops.size })
    }
}
