package pl.accessos

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

internal enum class Access61 {
    READ, NAV, VISUAL;
    fun allows(op:String)=when(op){
        "done","wait","abort"->true
        "vision","tap","drag_slider","read_chart","read_image","swipe_up","swipe_down","swipe_left","swipe_right"->this==VISUAL
        "up","down","left","right","click","back","toggle","set_text","progress","long"->this!=READ
        else->false
    }
}

internal data class Grant61(val pkg:String,val signer:String,val version:Long,val label:String,val mode:Access61,
    val network:Boolean=false,val autoTabs:Boolean=false,val assisted95:Boolean=false,val publicOnly157:Boolean=false){
    private val identity get()="$pkg/$signer/$version"
    // Copies derive their own alias. A fresh package inspection may need only equality.
    val alias:String by lazy {
        Apps60.packages.entries.singleOrNull{it.value==pkg}?.key ?:
            ("x"+hash(identity.toByteArray(),prefixBytes=4)+"_"+label.replace(separator,"_").take(36))
    }
    val pin get()=(if(publicOnly157)"public157/" else if(assisted95)"assisted95/" else if(network)"public/" else "")+
        (if(autoTabs)"tabs/" else "")+"$identity/$label"
    // A grant reviewed for redacted images must not opt in to whole-window export.
    fun record171() = (if(mode==Access61.VISUAL) "VISUAL171" else mode.name)+"|"+pin
    fun allows(op:String)=(!publicOnly157 || network && !autoTabs && !assisted95 && mode==Access61.READ) &&
        (!assisted95 || (network && mode==Access61.NAV && !autoTabs && Access61.READ.allows(op))) && PublicAccess62.validMode(mode,network,autoTabs) && mode.allows(op) &&
        (!network || PublicAccess62.safeOperation(op))
    fun permits(now:Grant61)=this==now
    fun publicLabel157()=eligible(pkg,label,emptySet(),reviewedWeb157=publicOnly157 &&
        network && mode==Access61.READ && !autoTabs && !assisted95)
    companion object {
        private val separator=Regex("""[^\p{L}\p{N}]+""")
        private const val HEX="0123456789abcdef"
        private fun hash(bytes:ByteArray,prefixBytes:Int=32):String {
            val digest=MessageDigest.getInstance("SHA-256").digest(bytes)
            return buildString(prefixBytes*2) {
                for(i in 0 until prefixBytes) {
                    val b=digest[i].toInt() and 255
                    append(HEX[b ushr 4])
                    append(HEX[b and 15])
                }
            }
        }
        private val deny=Regex("""(?i)bank|payment|portfel|wallet|financ|crypto|password|authentic|otp|passkey|settings|ustawienia|login|mail|contact|dialer|sms|whatsapp|signal|messag|health|camera|gallery|browser|document|launcher|accessos|installer|permission|systemui|keyboard|quicksearch|\.stk\b""")
        fun eligible(pkg:String,label:String,permissions:Set<String>,reviewedWeb157:Boolean=false)=
            (reviewedWeb157 || !"$pkg $label".contains("webview",ignoreCase=true)) &&
            !deny.containsMatchIn("$pkg $label") && label.length in 1..36 && label.any{it.isLetterOrDigit()} &&
            !Guard60.privateText(label) && !label.any{it.isISOControl()||it.category==CharCategory.FORMAT} &&
            permissions.none{it.substringAfterLast('.') in setOf("INTERNET","READ_CONTACTS","WRITE_CONTACTS","READ_CALL_LOG","READ_SMS","SEND_SMS",
                "READ_PHONE_STATE","ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","RECORD_AUDIO","CAMERA","READ_CALENDAR","READ_EXTERNAL_STORAGE",
                "MANAGE_EXTERNAL_STORAGE","READ_MEDIA_AUDIO","READ_MEDIA_IMAGES","READ_MEDIA_VIDEO","SYSTEM_ALERT_WINDOW","REQUEST_INSTALL_PACKAGES")}
        @Suppress("DEPRECATION")
        fun inspect(c:Context,pkg:String,mode:Access61,autoTabs:Boolean=false,assisted95:Boolean=false,
                    allowPublic157:Boolean=false):Grant61? = runCatching {
            if(Build.VERSION.SDK_INT<34 || pkg==c.packageName)return null
            val pm=c.packageManager
            val data=pm.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES)
            val info=data.applicationInfo?:return null
            val pinned=pkg in Apps60.packages.values
            val label=pm.getApplicationLabel(info).toString().trim()
            val permissions=data.requestedPermissions.orEmpty().toSet()
            val network= PublicAccess62.INTERNET in permissions
            if(assisted95 && (!network || autoTabs || mode!=Access61.NAV || pinned))return null
            if(!info.enabled || (pinned && info.flags and ApplicationInfo.FLAG_SYSTEM==0) ||
                !PublicAccess62.validMode(mode,network,autoTabs) || (pinned && autoTabs))return null
            var publicOnly=false
            if(network){
                val servicePermissions=data.services.orEmpty().mapNotNull{it.permission}
                if(assisted95){
                    if(!Login95.admit(pkg,label,permissions+servicePermissions))return null
                }else if(!PublicAccess62.publicHost157(pm,pkg))return null
                else if(!PublicAccess62.admit(pkg,label,permissions+servicePermissions)){
                    if(!allowPublic157 || pinned || mode!=Access61.READ || autoTabs ||
                        !PublicAccess62.reviewedWindow157(pm,data,pkg,label))return null
                    publicOnly=true
                }
            }else if(!pinned && !eligible(pkg,label,permissions))return null
            val target=Apps60.launch(pm,pkg)?.component?:return null
            val activity=pm.getActivityInfo(target,0)
            if(!activity.enabled||!activity.exported||activity.packageName!=pkg)return null
            val signer=data.signingInfo?.apkContentsSigners?.singleOrNull()?:return null
            Grant61(pkg,hash(signer.toByteArray()),data.longVersionCode,label,mode,network,autoTabs,assisted95,publicOnly)
        }.getOrNull()
    }
}

/** One record makes revoking the microphone and its dependent permission atomic. */
internal enum class OwnerAudio110 {
    OFF, MIC, OVERLAP;

    fun record(pair:String):String? = if (this==OFF) null else "110|$pair|$name"
    fun change(overlap:Boolean,on:Boolean):OwnerAudio110? = when {
        !overlap && !on -> OFF
        !overlap -> if (this==OFF) MIC else this
        this==OFF -> if (on) null else OFF
        on -> OVERLAP
        else -> MIC
    }

    companion object {
        private val id=Regex("[0-9a-f]{32}")
        fun read(pair:String?,record:String?):OwnerAudio110 {
            if (pair==null || !id.matches(pair) || record==null) return OFF
            return when (record) {
                MIC.record(pair) -> MIC
                OVERLAP.record(pair) -> OVERLAP
                else -> OFF
            }
        }
    }
}

/** Local, explicit approval. The list returned by PackageManager is never sent. */
internal object Registry61 {
    internal fun prefs(c:Context)=MilaVault.permissions(c,"pilot61")
    private const val OWNER_AUDIO = "ownerAudio110"
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",false)
    fun microphone(c:Context)=enabled(c)&&prefs(c).getBoolean("voice",false)

    internal fun boundOwner(c:Context,p:MilaProfile)=p.owner106 && p.access96==Access96.OWNER &&
        p.identity90.current && c.dailyUnlocked() && MilaVault.currentOwner106(c,p)

    // The UI can revoke a dormant grant in private mode. These two display
    // queries alone never permit a recorder or transmission to Scribe.
    private fun savedOwner(c:Context,profile:MilaProfile)=runCatching {
        if (!Apps60.consented(c) || !boundOwner(c,profile)) return@runCatching OwnerAudio110.OFF
        OwnerAudio110.read(MilaVault.generation82(c),prefs(c).getString(OWNER_AUDIO,null))
    }.getOrDefault(OwnerAudio110.OFF)
    fun ownerMicGranted(c:Context,profile:MilaProfile)=savedOwner(c,profile)!=OwnerAudio110.OFF
    fun ownerOverlapGranted(c:Context,profile:MilaProfile)=savedOwner(c,profile)==OwnerAudio110.OVERLAP

    // Voice61 independently checks RECORD_AUDIO for real input at each use.
    fun ownerMic(c:Context,profile:MilaProfile)=profile.scribe && ownerMicGranted(c,profile) &&
        OwnerConsent106.current(c,profile)
    fun ownerOverlap(c:Context,profile:MilaProfile)=profile.scribe && ownerOverlapGranted(c,profile) &&
        OwnerConsent106.current(c,profile)

    // A veto only. Unreadable consent cannot authorise image capture.
    fun anyMic(c:Context)=runCatching {
        microphone(c) || enabled(c) && OwnerAudio110.read(MilaVault.generation82(c),
            prefs(c).getString(OWNER_AUDIO,null))!=OwnerAudio110.OFF
    }.getOrDefault(true)

    internal fun stopNavigationVoice() {
        NavService.current?.handoff91?.cancel()
        NavService.current?.run60?.stop()
        Mic61Service.cut()
    }

    fun clearOwnerVoice(c:Context):Boolean {
        val p=prefs(c)
        if (!p.contains(OWNER_AUDIO)) return true
        stopNavigationVoice()
        return p.edit().remove(OWNER_AUDIO).commit()
    }

    fun ownerMic(c:Context,profile:MilaProfile,on:Boolean)=changeOwnerAudio(c,profile,false,on)
    fun ownerOverlap(c:Context,profile:MilaProfile,on:Boolean)=changeOwnerAudio(c,profile,true,on)

    private fun changeOwnerAudio(c:Context,profile:MilaProfile,overlap:Boolean,on:Boolean):Boolean = runCatching {
        // Serialize with the vault's pairing and Scribe changes. Never save a
        // stale settings page into another pairing's preference namespace.
        synchronized(MilaVault) {
            val pair=MilaVault.generation82(c) ?: return false
            fun current()=MilaVault.generation82(c)==pair && boundOwner(c,profile) &&
                (!on || profile.scribe && Apps60.consented(c) && OwnerConsent106.current(c,profile))
            if (!current()) return false
            val p=prefs(c)
            val saved=OwnerAudio110.read(pair,p.getString(OWNER_AUDIO,null))
            val next=saved.change(overlap,on) ?: return false
            val record=next.record(pair)
            if (OwnerAudio110.read(pair,record)!=next) return false
            stopNavigationVoice()
            if (!current()) return false
            if (!p.edit().putString(OWNER_AUDIO,record).commit() || !current()) {
                p.edit().remove(OWNER_AUDIO).commit()
                return false
            }
            true
        }
    }.getOrDefault(false)

    @Synchronized fun enable(c:Context,on:Boolean){
        stopNavigationVoice()
        val stored=prefs(c).edit().apply{if(!on)clear()}.putBoolean("enabled",on).commit()
        if(!stored)prefs(c).edit().clear().putBoolean("enabled",false).commit()
    }
    fun voice(c:Context,on:Boolean){
        NavService.current?.handoff91?.cancel()
        NavService.current?.run60?.stop()
        if(enabled(c))prefs(c).edit().putBoolean("voice",on).apply{if(!on)remove("overlap63")}.apply()
    }
    fun overlap(c:Context)=microphone(c)&&prefs(c).getBoolean("overlap63",false)
    fun overlap(c:Context,on:Boolean){
        NavService.current?.handoff91?.cancel()
        NavService.current?.run60?.stop()
        prefs(c).edit().putBoolean("overlap63",on && microphone(c)).apply()
    }
    fun candidates(c:Context,assisted95:Boolean=false)=catalog(c,assisted95,false)
    fun ownerCandidates157(c:Context)=catalog(c,false,true)
    @Suppress("DEPRECATION")
    internal fun visible172(c:Context):List<String>{
        val launch=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val visible=c.packageManager.queryIntentActivities(launch,0).map{it.activityInfo.packageName}
        return (visible+Apps60.packages.values).distinct()
    }
    private fun catalog(c:Context,assisted95:Boolean,allowPublic157:Boolean):List<Grant61>{
        return visible172(c).mapNotNull {
            Grant61.inspect(c,it,if(assisted95)Access61.NAV else Access61.READ,
                assisted95=assisted95,allowPublic157=allowPublic157)
        }.sortedBy{it.label}
    }
    fun namespace82(c:Context,g:Grant61)=prefs(c).getString("access82:"+g.pkg,null)
    fun record106(c:Context,g:Grant61):String? {
        val store=prefs(c)
        val raw=store.getString("owner106:"+g.pkg,null) ?: return null
        return if(raw.startsWith(Broad172.PREFIX)) Broad172.record(c,g,store,raw) else raw
    }
    private const val PAUSED_OWNER = "paused158"
    fun pausedOwner158(c:Context,g:Grant61)=record106(c,g)==PAUSED_OWNER
    // Display and revocation only, even when the complete task offer is invalid.
    fun ownerInventory158(c:Context,profile:MilaProfile):List<Grant61> =
        if(boundOwner(c,profile))installedRecords(c,"pkg:") else emptyList()
    fun parkedEntry101(c:Context,g:Grant61)=prefs(c).contains("parked101:"+g.pkg)
    fun hasEntry158(c:Context,g:Grant61):Boolean {
        val p=prefs(c)
        return listOf("pkg:","parked101:","access82:","owner106:").any { p.contains(it+g.pkg) }
    }

    // Drop the permit and its pin. Never put an owner permission in a legacy
    // activation slot. Returning from pause requires a new spoken review.
    @Synchronized fun pauseOwner158(c:Context,profile:MilaProfile,g:Grant61,namespace:String):Boolean {
        val p=prefs(c)
        fun same()=boundOwner(c,profile) && current(c,g) && Owner106.saved(c,g)?.namespace==namespace &&
            !p.contains("parked101:"+g.pkg)
        if(!same())return false
        stopNavigationVoice()
        return same() && p.edit().remove("pkg:"+g.pkg).putString("access82:"+g.pkg,Core80.fresh())
            .putString("owner106:"+g.pkg,PAUSED_OWNER).commit()
    }

    // Access can become ineligible after an Android permission change, update
    // or uninstall. Owner revocation must still be possible without launching
    // the app, enabling the microphone or restoring its old permissions.
    @Synchronized fun missingOwner157(c:Context,profile:MilaProfile,visible:Set<String>):Map<String,String?> {
        if(!boundOwner(c,profile) || !enabled(c))return emptyMap()
        val p=prefs(c)
        return p.all.keys.filter { it.substringBefore(':') in setOf("owner106","pkg","access82","parked101") }.mapNotNull { key ->
            val pkg=key.substringAfter(':',"")
            if(pkg in visible || pkg.isBlank())null
            else pkg to p.getString("access82:"+pkg,null)
        }.toMap()
    }

    @Synchronized fun forgetOwner157(c:Context,profile:MilaProfile,pkg:String,namespace:String?):Boolean {
        val p=prefs(c)
        fun same()=boundOwner(c,profile) && enabled(c) && pkg.isNotBlank() &&
            listOf("pkg:","parked101:","access82:","owner106:").any { p.contains(it+pkg) } &&
            p.getString("access82:"+pkg,null)==namespace
        if(!same())return false
        stopNavigationVoice()
        return same() && Broad172.forgetting(p,pkg).remove("owner106:"+pkg).remove("access82:"+pkg)
            .remove("pkg:"+pkg).remove("parked101:"+pkg).commit()
    }
    // Even an outdated or incomplete entry belongs to the individual review.
    fun unassigned155(c:Context,g:Grant61):Boolean = runCatching {
        !g.publicOnly157 && !hasEntry158(c,g)
    }.getOrDefault(false)
    fun prepare82(c:Context,g:Grant61){
        if(current(c,g) && namespace82(c,g)==null)
            check(prefs(c).edit().putString("access82:"+g.pkg,Core80.fresh()).commit())
    }
    // Pin as many installed tools as needed. Only an explicit active subset
    // uses the old pkg: representation. A downgrade cannot reactivate a parked grant.
    internal fun room101(active:Collection<Grant61>,entry:Grant61)=
        active.none { it.pkg!=entry.pkg && it.alias==entry.alias } && active.count{it.pkg!=entry.pkg}<8
    // Validate the full registry here. Only a single task offer has a wire budget.
    private fun ownerFits158(entries:Collection<Grant61>)=entries.distinctBy { it.pkg }.size==entries.size &&
        OwnerProtocol106.catalog167(entries.map { "app_"+it.alias })
    internal fun ownerRoom158(active:Collection<Grant61>,entry:Grant61):Boolean =
        active.count { it.pkg==entry.pkg }<=1 && ownerFits158(active.filterNot { it.pkg==entry.pkg }+entry)
    fun parked101(c:Context)=stored(c,"parked101:")
    @Synchronized fun move101(c:Context,g:Grant61,activate:Boolean):Boolean {
        if(g.publicOnly157 || !enabled(c) || !c.dailyUnlocked())return false
        val from=if(activate)"parked101:" else "pkg:"
        val to=if(activate)"pkg:" else "parked101:"
        val p=prefs(c)
        if(stored(c,from)[g.alias]!=g || p.contains(to+g.pkg) || p.contains("owner106:"+g.pkg) ||
            activate && !room101(installedRecords(c,"pkg:"),g)) return false
        NavService.current?.handoff91?.cancel()
        NavService.current?.run60?.stop()
        return p.edit().remove(from+g.pkg).remove("access82:"+g.pkg).remove("owner106:"+g.pkg)
            .putString(to+g.pkg,g.record171()).commit()
    }
    @Synchronized fun change(c:Context,entry:Grant61,choice:Access61?,autoTabs:Boolean=false) =
        save(c,entry,choice,autoTabs,null,emptySet())

    internal fun publicScope168(g:Grant61,scopes:Set<Owner106.Scope>) =
        g.publicOnly157 && g.network && g.mode==Access61.READ && !g.assisted95 && !g.autoTabs &&
            scopes-Owner106.Scope.VOICE_IMAGE168==setOf(Owner106.Scope.HYBRID149)

    // Permission to save a dormant base grant is not permission to capture.
    // Removing an existing scope must remain possible even with both mics on.
    internal fun imageChange168(before:Set<Owner106.Scope>,next:Set<Owner106.Scope>,
                                owner:Boolean,dev:Boolean):Boolean {
        if(!Owner106.voiceChange168(before,next,owner && !dev))return false
        if(Owner106.Scope.HYBRID149 !in next || before.size>next.size && before.containsAll(next))return true
        if(dev)return false
        return !owner || Owner106.Scope.REPEAT155 !in next &&
            (Owner106.Scope.WEB_TABS165 !in next || Owner106.Scope.WEB_TABS165 in before)
    }

    @Synchronized fun change106(c:Context,profile:MilaProfile,entry:Grant61,choice:Access61?,
                                autoTabs:Boolean,scopes:Set<Owner106.Scope>):Boolean {
        if (!profile.owner106 || !MilaVault.currentOwner106(c,profile) || !profile.identity90.current ||
            !c.dailyUnlocked()) return false
        if (choice==null) return save(c,entry,null,false,profile,emptySet())
        val requested=scopes.toSet()
        val updated=entry.copy(mode=choice,autoTabs=autoTabs)
        if (!OwnerConsent106.current(c,profile) || !Apps60.consented(c) ||
            !Owner106.canStore157(requested) ||
            entry.publicOnly157 && !publicScope168(updated,requested) ||
            !Owner106.compatible(updated,requested,Owner106.gestureLab())) return false
        return save(c,entry,choice,autoTabs,profile,requested)
    }

    // Bind one reviewed set of launcher candidates to one pairing. Keep both
    // pairing changes and individual grant writes outside the whole commit.
    fun grantGroup155(c:Context,profile:MilaProfile,entries:List<Grant61>,navigation:Boolean):Boolean = runCatching {
        val selected=entries.toList()
        if(selected.size !in 1..8 || !ownerFits158(selected) ||
            selected.any { it.mode!=Access61.READ || it.publicOnly157 || it.autoTabs || it.assisted95 || it.pkg in Apps60.packages.values })return false
        synchronized(MilaVault) {
            synchronized(Registry61) {
                val pair=MilaVault.generation82(c) ?: return false
                fun current()=MilaVault.generation82(c)==pair && OwnerConsent106.current(c,profile) && Apps60.consented(c)
                if(!current())return false
                val p=prefs(c)
                // Check the installed records before stored() can collapse an
                // ambiguous registry into an empty map.
                val active=installedRecords(c,"pkg:")
                if(!ownerFits158(active+selected) ||
                    active.size+selected.size>8 && active.any { Owner106.saved(c,it)==null })return false
                val combined=active+installedRecords(c,"parked101:")+selected
                if(combined.distinctBy { it.alias }.size!=combined.size ||
                    combined.distinctBy { it.pkg }.size!=combined.size)return false
                val mode=if(navigation)Access61.NAV else Access61.READ
                val scopes=if(navigation)setOf(Owner106.Scope.BROWSE) else emptySet()
                val additions=selected.map { it.copy(mode=mode) }
                val writes=mutableMapOf<String,String>()
                for(g in additions) {
                    val ns=Core80.fresh()
                    val record=Owner106.Permit(g,ns,scopes).record(pair)
                    if(Owner106.decode(g,ns,pair,record,Owner106.gestureLab())==null)return false
                    writes["pkg:"+g.pkg]=g.record171()
                    writes["access82:"+g.pkg]=ns
                    writes["owner106:"+g.pkg]=record
                }
                stopNavigationVoice()
                if(additions.any { Grant61.inspect(c,it.pkg,mode)!=it || !unassigned155(c,it) } || !current())return false
                val edit=p.edit()
                writes.forEach { (key,value)->edit.putString(key,value) }
                var accepted=false
                try {
                    accepted=edit.commit() && grants(c).let { live -> additions.all { live[it.alias]==it } } &&
                        writes.all { (key,value)->p.getString(key,null)==value } && current()
                    accepted
                } finally {
                    // A failed commit can already have changed the in-memory map.
                    if(!accepted) {
                        val undo=p.edit()
                        writes.keys.forEach { undo.remove(it) }
                        undo.commit()
                    }
                }
            }
        }
    }.getOrDefault(false)

    private fun save(c:Context,entry:Grant61,choice:Access61?,autoTabs:Boolean,
                     profile:MilaProfile?,scopes:Set<Owner106.Scope>):Boolean {
        if(profile!=null)stopNavigationVoice() else {
            NavService.current?.handoff91?.cancel()
            NavService.current?.run60?.stop()
        }
        val p=prefs(c)
        val key="pkg:"+entry.pkg
        val parked="parked101:"+entry.pkg
        val scopeKey="owner106:"+entry.pkg
        fun clear()=Broad172.forgetting(p,entry.pkg).remove("access82:"+entry.pkg).remove(key).remove(parked).remove(scopeKey)
        if(choice==null)return clear().commit()
        if(!enabled(c) || !c.dailyUnlocked() || entry.publicOnly157 && profile==null ||
            Grant61.inspect(c,entry.pkg,entry.mode,profile!=null && entry.autoTabs,entry.assisted95,entry.publicOnly157)!=entry)return false
        val updated=Grant61.inspect(c,entry.pkg,choice,autoTabs,entry.assisted95,entry.publicOnly157)?:return false
        if(updated!=entry.copy(mode=choice,autoTabs=autoTabs))return false
        val active=installedRecords(c,"pkg:")
        if(active.any { it.pkg!=entry.pkg && it.alias==entry.alias })return false
        if(profile==null && p.contains(scopeKey))return false
        if(profile!=null && (p.contains(parked) ||
            active.count { it.pkg!=entry.pkg }>=8 && active.any { it.pkg!=entry.pkg && Owner106.saved(c,it)==null }))
            return false
        val edit=clear()
        val enable=if(profile==null)room101(active,updated) else ownerRoom158(active,updated)
        val ns=Core80.fresh()
        if(enable)edit.putString("access82:"+entry.pkg,ns)
        // Only a live pin for this exact mode, installed version, signature and
        // pairing can supply the prerequisite. Keep it across the commit.
        val hybrid=Owner106.Scope.HYBRID149 in scopes
        val before=if(profile!=null && hybrid && updated in active)
            Owner106.saved(c,updated)?.scopes.orEmpty() else emptySet()
        fun allowed():Boolean {
            if(profile==null)return true
            if(!Apps60.consented(c) || !OwnerConsent106.current(c,profile))return false
            if(!hybrid)return true
            val owner=ownerMic(c,profile)
            return imageChange168(before,scopes,owner,microphone(c) || !owner && anyMic(c))
        }
        if(profile!=null) {
            val pair=MilaVault.generation82(c) ?: return false
            if(!enable || !allowed())return false
            val record=Owner106.Permit(updated,ns,scopes).record(pair)
            edit.putString(scopeKey,record)
        }
        val saved=edit.putString(if(enable)key else parked,updated.record171()).commit()
        if(profile!=null && !runCatching {
            saved && allowed() && (!hybrid || current(c,updated) &&
                Owner106.saved(c,updated)==Owner106.Permit(updated,ns,scopes))
        }.getOrDefault(false)) {
            clear().commit()
            return false
        }
        return saved
    }
    // Never expose an orphaned public157 pin as a legacy grant.
    private fun reviewed157(c:Context,g:Grant61)=!g.publicOnly157 || runCatching {
        Owner106.saved(c,g)?.let { publicScope168(g,it.scopes) }==true
    }.getOrDefault(false)
    fun current(c:Context,g:Grant61):Boolean {
        if(!enabled(c))return false
        val key=prefs(c).getString("pkg:"+g.pkg,null) ?: return false
        val pinned=if(key.startsWith(Broad172.PREFIX)) Broad172.member(c,g) else key==g.record171()
        return pinned && reviewed157(c,g) && Grant61.inspect(c,g.pkg,g.mode,g.autoTabs,g.assisted95,g.publicOnly157)==g
    }
    internal fun recordMode171(value:String): Access61? {
        if(value.substringAfter('|',"").isBlank()) return null
        return when(value.substringBefore('|')) {
            "VISUAL171" -> Access61.VISUAL
            "NAV" -> Access61.NAV
            "READ" -> Access61.READ
            else -> null
        }
    }
    fun grants(c:Context)=stored(c,"pkg:")
    private fun installedRecords(c:Context,prefix:String):List<Grant61>{
        if(!enabled(c))return emptyList()
        return prefs(c).all.mapNotNull{(key,value)->
            if(!key.startsWith(prefix)||value !is String)return@mapNotNull null
            val wide=prefix=="pkg:" && value.startsWith(Broad172.PREFIX)
            val mode=recordMode171(if(wide)value.substringAfter('|',"") else value)?:return@mapNotNull null
            val saved=(if(wide)value.substringAfter('|') else value).substringAfter('|')
            val tabs=saved.removePrefix("public/").startsWith("tabs/")
            Grant61.inspect(c,key.removePrefix(prefix),mode,tabs,saved.startsWith("assisted95/"),
                allowPublic157=prefix=="pkg:" && saved.startsWith("public157/"))?.takeIf { it.pin==saved && (!wide || Broad172.member(c,it)) && reviewed157(c,it) }
        }
    }
    private fun stored(c:Context,prefix:String):Map<String,Grant61>{
        val installed=installedRecords(c,prefix)
        if(installed.distinctBy { it.alias }.size!=installed.size)return emptyMap()
        // Only a fully bound OWNER106 permission may enter an extended
        // catalogue. An incomplete pin remains individually revocable.
        val list=if(prefix=="pkg:" && installed.size>8) {
            val reviewed=installed.filter { Owner106.saved(c,it)!=null }
            if(!ownerFits158(reviewed))return emptyMap()
            reviewed
        } else installed
        return list.associateBy{it.alias}
    }
}
