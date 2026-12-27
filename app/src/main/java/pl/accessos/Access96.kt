package pl.accessos

import android.content.Context

/** The server can narrow a local grant, never create it. Old profiles have no 96 scope. */
internal enum class Access96(val wire:String) {
    NONE("none"), DEV("dev"), READER("reader"), OWNER("owner");
    fun permits(g:Grant61) = when(this) {
        NONE -> false
        DEV -> true
        OWNER -> Owner105.eligible(g)
        READER -> g.assisted95 && g.network && !g.autoTabs && g.mode==Access61.NAV && g.allows("done")
    }
    fun accepts(header:String?,compatible:Boolean) = this!=NONE && compatible && header==wire
    companion object {
        fun negotiate(raw:String?,identity:Boolean,compatible:Boolean,ownerApproved:Boolean=false) =
            entries.singleOrNull { identity && compatible && it.wire==raw && (it==OWNER)==ownerApproved } ?: NONE
        fun current(c:Context) = runCatching { MilaVault.read(c)?.takeIf{it.identity90.current}?.access96 }.getOrNull() ?: NONE
    }
}

// Account is an opaque local handle from an official integration. A generic app
// cannot supply it. Do not serialize bindings or infer identity from labels.
internal data class Binding96(val grant:Grant61,val owner:String,val namespace:String,val task:String,
    val generation:Any,val account:String?=null)

internal enum class Level96 { V0, V1, V2, V3 }
internal class Evidence96(private val bound:Binding96, private val original:View60) {
    fun level(now:Binding96,view:View60?,selected:Set<String> = emptySet()):Level96 {
        if(now!=bound || now.owner.isBlank() || now.namespace.isBlank() || now.task.isBlank() ||
            view==null || original!=view || view.dialog || !Privacy91.windowAllowed(now.grant.pkg,view) ||
            selected.any { id -> view.items.count { it.id==id }!=1 }) return Level96.V0
        if(selected.isEmpty())return Level96.V1
        // V3 intentionally unavailable to the generic UI reader. No assertion
        // about an account or a login follows from a successful public read.
        return Level96.V2
    }
}

// A provider callback never upgrades a UI observation. This one-shot
// check is local to the already pinned account in the OAuth pilot.
internal data class AccountScope96(val source:String,val account:String,val task:String,
    val device:Epoch90.Lease,val session:Epoch90.Lease)
internal class ProviderCheck96(private val bound:AccountScope96) {
    private var used=false
    @Synchronized fun take(current:AccountScope96,verifiedByProvider:Boolean):Level96{
        if(used)return Level96.V0
        used=true
        return if(verifiedByProvider && bound==current && current.device.current && current.session.current &&
            current.source.isNotBlank() && current.account.isNotBlank() && current.task.isNotBlank())Level96.V3 else Level96.V0
    }
}

/** No automatic migration of consent for 0.9.5 single-turn reads. */
internal object Consent96 {
    private fun prefs(c:Context) = MilaVault.permissions(c,"integrations50")
    fun enabled(c:Context,key:String="turns96") = runCatching {
        MilaVault.configured(c) && !MilaVault.generation82(c).isNullOrBlank() && prefs(c).getBoolean("turns96",false) &&
            prefs(c).getBoolean(key,false)
    }.getOrDefault(false)
    fun read(c:Context,compatible:Boolean) = compatible && enabled(c,"read96")
    fun save(c:Context,pair:String?,enabled:Boolean,local:Boolean,quick:Boolean):Boolean {
        if(!MilaVault.configured(c) || !Assistance95.samePair(pair,MilaVault.generation82(c)))return false
        val p=prefs(c)
        NavService.current?.handoff91?.cancel()
        fun write(on:Boolean) = p.edit().remove("remind95").remove("continue95")
            .putBoolean("turns96",on).putBoolean("read96",on && !local)
            .putBoolean("shortcut96",on && !local && quick).commit()
        if(!write(false))return false
        if(!write(enabled) || !Assistance95.samePair(pair,MilaVault.generation82(c))){
            write(false)
            return false
        }
        return true
    }
}
