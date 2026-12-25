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
    val network:Boolean=false,val autoTabs:Boolean=false){
    private val identity get()="$pkg/$signer/$version"
    val alias get()=Apps60.packages.entries.singleOrNull{it.value==pkg}?.key ?:
        ("x"+hash(identity.toByteArray()).take(8)+"_"+label.replace(Regex("""[^\p{L}\p{N}]+"""),"_").take(36))
    val pin get()=(if(network)"public/" else "")+(if(autoTabs)"tabs/" else "")+"$identity/$label"
    fun allows(op:String)=PublicAccess62.validMode(mode,network,autoTabs) && mode.allows(op) &&
        (!network || PublicAccess62.safeOperation(op))
    fun permits(now:Grant61)=this==now
    companion object {
        private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
        private val deny=Regex("""(?i)bank|payment|portfel|wallet|financ|crypto|password|authentic|otp|passkey|settings|ustawienia|login|mail|contact|dialer|sms|whatsapp|signal|messag|health|camera|gallery|browser|document|launcher|accessos|installer|permission|systemui|webview|keyboard|quicksearch|\.stk\b""")
        fun eligible(pkg:String,label:String,permissions:Set<String>)=
            !deny.containsMatchIn("$pkg $label") && label.length in 1..36 && label.any{it.isLetterOrDigit()} &&
            !Guard60.privateText(label) && !label.any{it.isISOControl()||it.category==CharCategory.FORMAT} &&
            permissions.none{it.substringAfterLast('.') in setOf("INTERNET","READ_CONTACTS","WRITE_CONTACTS","READ_CALL_LOG","READ_SMS","SEND_SMS",
                "READ_PHONE_STATE","ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","RECORD_AUDIO","CAMERA","READ_CALENDAR","READ_EXTERNAL_STORAGE",
                "MANAGE_EXTERNAL_STORAGE","READ_MEDIA_AUDIO","READ_MEDIA_IMAGES","READ_MEDIA_VIDEO","SYSTEM_ALERT_WINDOW","REQUEST_INSTALL_PACKAGES")}
        @Suppress("DEPRECATION")
        fun inspect(c:Context,pkg:String,mode:Access61,autoTabs:Boolean=false):Grant61? = runCatching {
            if(Build.VERSION.SDK_INT<34 || pkg==c.packageName)return null
            val pm=c.packageManager
            val data=pm.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES)
            val info=data.applicationInfo?:return null
            val pinned=pkg in Apps60.packages.values
            val label=pm.getApplicationLabel(info).toString().trim()
            val permissions=data.requestedPermissions.orEmpty().toSet()
            val network= PublicAccess62.INTERNET in permissions
            if(!info.enabled || (pinned && info.flags and ApplicationInfo.FLAG_SYSTEM==0) ||
                !PublicAccess62.validMode(mode,network,autoTabs) || (pinned && autoTabs))return null
            if(network){
                val servicePermissions=data.services.orEmpty().mapNotNull{it.permission}
                if(!PublicAccess62.admit(pkg,label,permissions+servicePermissions))return null
            }else if(!pinned && !eligible(pkg,label,permissions))return null
            val target=Apps60.launch(pm,pkg)?.component?:return null
            val activity=pm.getActivityInfo(target,0)
            if(!activity.enabled||!activity.exported||activity.packageName!=pkg)return null
            val signer=data.signingInfo?.apkContentsSigners?.singleOrNull()?:return null
            Grant61(pkg,hash(signer.toByteArray()),data.longVersionCode,label,mode,network,autoTabs)
        }.getOrNull()
    }
}

/** Local, explicit approval. The list returned by PackageManager is never sent. */
internal object Registry61 {
    private fun prefs(c:Context)=c.getSharedPreferences("pilot61",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",false)
    fun microphone(c:Context)=enabled(c)&&prefs(c).getBoolean("voice",false)
    fun enable(c:Context,on:Boolean){
        NavService.current?.run60?.stop()
        prefs(c).edit().apply{if(!on)clear()}.putBoolean("enabled",on).apply()
    }
    fun voice(c:Context,on:Boolean){
        NavService.current?.run60?.stop()
        if(enabled(c))prefs(c).edit().putBoolean("voice",on).apply{if(!on)remove("overlap63")}.apply()
    }
    fun overlap(c:Context)=microphone(c)&&prefs(c).getBoolean("overlap63",false)
    fun overlap(c:Context,on:Boolean){
        NavService.current?.run60?.stop()
        prefs(c).edit().putBoolean("overlap63",on && microphone(c)).apply()
    }
    @Suppress("DEPRECATION")
    fun candidates(c:Context):List<Grant61>{
        val launch=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val visible=c.packageManager.queryIntentActivities(launch,0).map{it.activityInfo.packageName}
        return (visible+Apps60.packages.values).distinct().mapNotNull{Grant61.inspect(c,it,Access61.READ)}.sortedBy{it.label}
    }
    fun change(c:Context,entry:Grant61,choice:Access61?,autoTabs:Boolean=false):Boolean{
        NavService.current?.run60?.stop()
        val p=prefs(c)
        val key="pkg:"+entry.pkg
        if(choice==null){p.edit().remove(key).apply();return true}
        if(!enabled(c)||(!p.contains(key)&&grants(c).size>=8)||Grant61.inspect(c,entry.pkg,entry.mode)!=entry)return false
        val updated=Grant61.inspect(c,entry.pkg,choice,autoTabs)?:return false
        if(updated!=entry.copy(mode=choice,autoTabs=autoTabs))return false
        p.edit().putString(key,choice.name+"|"+updated.pin).apply()
        return true
    }
    fun current(c:Context,g:Grant61):Boolean=enabled(c)&&prefs(c).getString("pkg:"+g.pkg,null)==g.mode.name+"|"+g.pin &&
        Grant61.inspect(c,g.pkg,g.mode,g.autoTabs)==g
    fun grants(c:Context):Map<String,Grant61>{
        if(!enabled(c))return emptyMap()
        val list=prefs(c).all.mapNotNull{(key,value)->
            if(!key.startsWith("pkg:")||value !is String)return@mapNotNull null
            val mode=Access61.entries.find{it.name==value.substringBefore('|')}?:return@mapNotNull null
            val saved=value.substringAfter('|')
            val tabs=saved.removePrefix("public/").startsWith("tabs/")
            Grant61.inspect(c,key.removePrefix("pkg:"),mode,tabs)?.takeIf{it.pin==saved}
        }
        if(list.size>8 || list.map{it.alias}.distinct().size!=list.size)return emptyMap()
        return list.associateBy{it.alias}
    }
}