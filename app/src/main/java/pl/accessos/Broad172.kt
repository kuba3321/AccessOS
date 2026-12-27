package pl.accessos

import android.content.Context
import android.content.SharedPreferences

/** A revocable review of the public app catalogue. Records live in the
 * existing device/pair store. Old readers recognise neither half of a pin.
 * The catalogue is local and is never part of a model request. */
internal object Broad172 {
    internal const val PREFIX = "OWNER172/"
    private const val MASTER = "wide.owner.172"
    private const val SEEN = "wide.known.172"
    private const val REVISION = "wide.review.172"
    private val id = Regex("[a-f0-9]{32}")
    // Keep the original format unless the additional terms were reviewed.
    // The same version is required in both saved pins for each app.
    data class Options(val future:Boolean,val gestures:Boolean,val webScroll:Boolean,val search:Boolean)
    internal data class Policy(val pair:String,val epoch:String,val since:Long,val future:Boolean,
                               val gestures:Boolean,val webScroll:Boolean,val search:Boolean) {
        val options get()=Options(future,gestures,webScroll,search)
        private val terms get()=(if(gestures)"/174" else "")+(if(webScroll)"/175" else "")+(if(search)"/176" else "")
        fun encode()="$pair/$epoch/$since/${if(future)1 else 0}$terms"
        fun pin(time:Long)="$PREFIX$epoch/$time$terms|"
    }

    class Preview internal constructor(
        val available:List<Grant61>, val excluded:List<Grant61>, val enabled:Boolean, val future:Boolean, val gestures:Boolean,
        internal val pair:String, internal val revision:String?, internal val seen:Set<String>,
        internal val installed:Map<String,Long>, internal val handle:Any, val webScroll:Boolean=false, val search:Boolean=false
    ) {
        val options=Options(future,gestures,webScroll,search)
        internal fun matches(other:Preview)=handle===other.handle && pair==other.pair &&
            revision==other.revision && installed==other.installed && seen==other.seen &&
            enabled==other.enabled && options==other.options && available==other.available && excluded==other.excluded

        fun expands(next:Options,exceptions:Set<String>) =
            !enabled || next.future && !future || next.gestures && !gestures || next.webScroll && !webScroll ||
                next.search && !search || excluded.any { it.pkg !in exceptions }
    }
    internal fun decode(raw:String?,pair:String?,revision:String?):Policy? {
        val fields=raw?.split('/',limit=8) ?: return null
        if(fields.size !in 4..7 || fields[0]!=pair || !id.matches(fields[0]) ||
            !id.matches(fields[1]) || fields[1]!=revision)return null
        val since=fields[2].toLongOrNull()?.takeIf{it>0}?:return null
        val terms=fields.drop(4)
        return Policy(fields[0],fields[1],since,fields[3]=="1","174" in terms,
            "175" in terms,"176" in terms).takeIf { it.encode()==raw }
    }
    private fun policy(c:Context,p:SharedPreferences):Policy? =
        decode(p.getString(MASTER,null),MilaVault.generation82(c),p.getString(REVISION,null))
    @Suppress("DEPRECATION")
    private fun installed(c:Context,pkg:String)=c.packageManager.getPackageInfo(pkg,0).firstInstallTime

    fun enabled(c:Context,profile:MilaProfile)=runCatching {
        Registry61.boundOwner(c,profile) && Apps60.consented(c) && policy(c,Registry61.prefs(c))!=null
    }.getOrDefault(false)

    internal fun record(c:Context,g:Grant61,p:SharedPreferences,raw:String):String? = runCatching {
        val policy=policy(c,p) ?: return null
        if (!MilaVault.configured(c) || !Apps60.consented(c))return null
        val time=installed(c,g.pkg)
        val header=policy.pin(time)
        if(time<=0 || !raw.startsWith(header) || p.getString("pkg:"+g.pkg,null)!=header+g.record171())return null
        val ns=p.getString("access82:"+g.pkg,null)?:return null
        val choice=Owner106.broad172(g.copy(mode=Access61.READ)) ?: return null
        if(g.mode!=choice.mode || g.autoTabs!=choice.autoTabs) return null
        Owner106.Permit(g,ns,choice.scopes).record(policy.pair).takeIf { raw==header+it }
    }.getOrNull()

    internal fun member(c:Context,g:Grant61):Boolean = runCatching {
        val p=Registry61.prefs(c)
        val raw=p.getString("owner106:"+g.pkg,null) ?: return false
        record(c,g,p,raw)!=null && Owner106.saved(c,g)!=null
    }.getOrDefault(false)

    fun active(c:Context,profile:MilaProfile,g:Grant61)=runCatching {
        OwnerConsent106.current(c,profile) && member(c,g) && Registry61.current(c,g) &&
            OwnerConsent106.current(c,profile)
    }.getOrDefault(false)

    // Permission to propose only. The controller checks the current task,
    // passive surface and one-shot user confirmation independently.
    fun gestures174(c:Context,profile:MilaProfile,g:Grant61):Boolean = runCatching {
        val store=Registry61.prefs(c)
        val reviewed=policy(c,store)?.takeIf { it.gestures } ?: return false
        Owner106.broadGesture174(g) && active(c,profile,g) && policy(c,store)==reviewed
    }.getOrDefault(false)

    // The active grant proves the exact app, pair, revision and reviewed
    // scopes. The controller must also verify the task and public document.
    fun webScroll175(c:Context,profile:MilaProfile,grant:Grant61):Boolean = runCatching {
        val store=Registry61.prefs(c)
        val reviewed=policy(c,store)?.takeIf { it.webScroll } ?: return false
        Owner106.broadWebScroll175(grant) && active(c,profile,grant) &&
            Owner106.hybrid(c,profile,grant) && policy(c,store)==reviewed
    }.getOrDefault(false)

    // Permission for a native search only. The controller must also prove a
    // current, empty search field and a literal public query from this task.
    fun search176(c:Context,profile:MilaProfile,grant:Grant61):Boolean = runCatching {
        val store=Registry61.prefs(c)
        val reviewed=policy(c,store)?.takeIf { it.search } ?: return false
        Owner106.broadSearch176(grant) && active(c,profile,grant) &&
            Owner106.browse(c,profile,grant) && policy(c,store)==reviewed
    }.getOrDefault(false)

    private inline fun <T> locked(block:()->T):T =
        synchronized(MilaVault) { synchronized(Registry61) { block() } }

    private fun wide(p:SharedPreferences) = p.all.mapNotNull { (key,value) ->
        if(key.startsWith("pkg:") && value is String && value.startsWith(PREFIX))key.substringAfter(':') else null
    }.toSet()

    private fun snapshot(c:Context,profile:MilaProfile):Preview? {
        if(!Registry61.boundOwner(c,profile) || !Apps60.consented(c))return null
        val pair=MilaVault.generation82(c) ?: return null
        val p=Registry61.prefs(c)
        val policy=policy(c,p)
        val group=wide(p)
        val visible=Registry61.visible172(c).toSet()
        val entries=Registry61.ownerCandidates157(c).filter {
            (it.pkg in group || !Registry61.hasEntry158(c,it)) && Owner106.broad172(it)!=null
        }.sortedBy { it.pkg }
        val times=entries.associate { it.pkg to installed(c,it.pkg) }
        val (on,off)=entries.partition { entry ->
            policy==null || member(c,entry.copy(mode=requireNotNull(Owner106.broad172(entry)).mode))
        }
        return Preview(on,off,policy!=null,policy?.future==true,policy?.gestures==true,pair,p.getString(REVISION,null),
            visible,times,profile.ownerHandle106 ?: return null,webScroll=policy?.webScroll==true,
            search=policy?.search==true)
    }

    fun preview(c:Context,profile:MilaProfile):Preview? = runCatching {
        locked { snapshot(c,profile) }
    }.getOrNull()

    // A grant can be issued and revoked between two discovery passes.
    // The same disk edit must also prevent it reappearing as a new app.
    internal fun forgetting(p:SharedPreferences,pkg:String):SharedPreferences.Editor {
        val edit=p.edit()
        if(p.contains(MASTER)) {
            val seen=p.getStringSet(SEEN,null)
            if(!seen.isNullOrEmpty())edit.putStringSet(SEEN,seen+fingerprint(pkg))
        }
        return edit
    }

    private fun clear(p:SharedPreferences):SharedPreferences.Editor {
        val editor=p.edit().remove(MASTER).remove(SEEN).putString(REVISION,Core80.fresh())
        wide(p).forEach { pkg ->
            editor.remove("pkg:"+pkg).remove("owner106:"+pkg).remove("access82:"+pkg)
        }
        return editor
    }

    fun revoke(c:Context,profile:MilaProfile):Boolean = runCatching {
        locked {
            if(!Registry61.boundOwner(c,profile))return false
            val store=Registry61.prefs(c)
            Registry61.stopNavigationVoice()
            Registry61.boundOwner(c,profile) && clear(store).commit() && wide(store).isEmpty() && !store.contains(MASTER)
        }
    }.getOrDefault(false)

    fun save(c:Context,profile:MilaProfile,shown:Preview,future:Boolean,excluded:Set<String>,
             gestures:Boolean=false,webScroll:Boolean=false,search:Boolean=false):Boolean =
        save(c,profile,shown,Options(future,gestures,webScroll,search),excluded)

    fun save(c:Context,profile:MilaProfile,shown:Preview,next:Options,excluded:Set<String>):Boolean =
        runCatching {
            locked {
                val live=snapshot(c,profile) ?: return false
                if(!live.matches(shown))return false
                val all=live.available+live.excluded
                if(!all.map { it.pkg }.containsAll(excluded))return false
                val selected=all.filterNot { it.pkg in excluded }
                if(selected.isEmpty() && !next.future) return revoke(c,profile)
                store(c,profile,live,selected,next,live.expands(next,excluded),automatic=false)
            }
        }.getOrDefault(false)

    // Called only at the start of a new request. An app that was ever
    // observed or excluded is never auto-enrolled after removal or update.
    fun refresh(c:Context,profile:MilaProfile) {
        run {
            locked {
                if(!OwnerConsent106.current(c,profile) || !Apps60.consented(c))return
                val p=Registry61.prefs(c)
                val policy=policy(c,p)?.takeIf { it.future } ?: return
                val remembered=p.getStringSet(SEEN,null)?.toSet()?.takeIf { it.isNotEmpty() } ?: return
                val current=Registry61.visible172(c).toSet()
                val known=current.filterTo(mutableSetOf()) { fingerprint(it) in remembered }
                if(known.containsAll(current))return
                val all=Registry61.ownerCandidates157(c)
                val occupied=all.filter { Registry61.hasEntry158(c,it) }.map { it.pkg }.toSet()
                val candidates=BroadSelection172.select(known,all,occupied,true)
                    .filter { installed(c,it.pkg)>policy.since && !it.publicOnly157 }
                val live=snapshot(c,profile) ?: return
                if(!live.future || live.seen!=current || candidates.any { it !in live.excluded })return
                if(candidates.isEmpty()) {
                    p.edit().putStringSet(SEEN,remembered+current.map(::fingerprint)).commit()
                } else check(store(c,profile,live,live.available+candidates,live.options,
                    expanding=true,automatic=true))
            }
        }
    }

    private fun fingerprint(pkg:String) = android.util.Base64.encodeToString(
        java.security.MessageDigest.getInstance("SHA-256").digest(pkg.toByteArray()),
        android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE)

    private fun store(c:Context,profile:MilaProfile,shown:Preview,selected:List<Grant61>,
                      next:Options,expanding:Boolean,automatic:Boolean):Boolean {
        val p=Registry61.prefs(c)
        if(shown.seen.isEmpty() || selected.distinctBy { it.pkg }.size!=selected.size)return false
        fun authorized()=Registry61.boundOwner(c,profile) && MilaVault.generation82(c)==shown.pair &&
            Apps60.consented(c) && (!expanding || OwnerConsent106.current(c,profile) && !Registry61.microphone(c))
        if(!authorized())return false
        val old=policy(c,p)
        if(automatic && (!next.future || old?.options!=next))return false
        val since=if(old?.future==true && next.future)old.since else System.currentTimeMillis()
        val policy=Policy(shown.pair,Core80.fresh(),since,next.future,next.gestures,next.webScroll,next.search)
        val seen=p.getStringSet(SEEN,null).orEmpty()+shown.seen.map(::fingerprint)
        val existing=wide(p)
        val manual=Registry61.ownerInventory158(c,profile).filterNot { it.pkg in existing }
        val edit=clear(p).putString(MASTER,policy.encode()).putString(REVISION,policy.epoch)
        edit.putStringSet(SEEN,seen)
        val issued=selected.map { entry ->
            val choice=Owner106.broad172(entry)?:return false
            val pkg=entry.pkg
            val g=entry.copy(mode=choice.mode,autoTabs=choice.autoTabs)
            if(pkg !in existing && Registry61.hasEntry158(c,g))return false
            val time=shown.installed[pkg]?.takeIf{it>0}?:return false
            if(installed(c,pkg)!=time || Grant61.inspect(c,pkg,g.mode,g.autoTabs,false,g.publicOnly157)!=g)return false
            val ns=Core80.fresh()
            val raw=Owner106.Permit(g,ns,choice.scopes).record(policy.pair)
            if(Owner106.decode(g,ns,policy.pair,raw,Owner106.gestureLab())==null)return false
            val header=policy.pin(time)
            edit.putString("owner106:"+pkg,header+raw).putString("access82:"+pkg,ns)
                .putString("pkg:"+pkg,header+g.record171())
            g
        }
        val all=issued+manual
        if(issued.isNotEmpty() && (!OwnerProtocol106.catalog167(all.map { "app_"+it.alias }) ||
            all.size>8 && manual.any { Owner106.saved(c,it)==null }))return false
        Registry61.stopNavigationVoice()
        if(!authorized() || !shown.matches(snapshot(c,profile)?:return false))return false
        var committed=false
        try {
            committed=edit.commit() && authorized() && policy(c,p)==policy &&
                issued.all { Registry61.current(c,it) && member(c,it) }
            return committed
        } finally {
            // SharedPreferences can publish to memory even on a failed disk write.
            if(!committed)clear(p).commit()
        }
    }
}
