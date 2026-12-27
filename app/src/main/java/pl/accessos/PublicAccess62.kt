package pl.accessos

import android.content.Intent
import android.net.Uri
import android.content.pm.PackageInfo
import android.content.pm.PackageManager

/** A separate opt-in for public interfaces. Neither an INTERNET permission
 * nor a clean permission list proves an app is safe. */
internal object PublicAccess62 {
    const val INTERNET="android.permission.INTERNET"
    private val restricted=setOf("GET_ACCOUNTS","READ_PHONE_NUMBERS","USE_CREDENTIALS","MANAGE_ACCOUNTS",
        "ACCESS_BACKGROUND_LOCATION","READ_MEDIA_VISUAL_USER_SELECTED","READ_MEDIA_VIDEO","READ_MEDIA_IMAGES",
        "READ_MEDIA_AUDIO","READ_CALL_LOG","WRITE_CALL_LOG","CALL_PHONE","WRITE_CALENDAR","RECEIVE_SMS",
        "RECEIVE_MMS","READ_VOICEMAIL","READ_BASIC_PHONE_STATE","ACCESS_NOTIFICATION_POLICY",
        "BIND_NOTIFICATION_LISTENER_SERVICE","BIND_ACCESSIBILITY_SERVICE","QUERY_ALL_PACKAGES",
        "WRITE_EXTERNAL_STORAGE","REQUEST_DELETE_PACKAGES","MANAGE_EXTERNAL_STORAGE","MANAGE_MEDIA",
        "BIND_INPUT_METHOD","READ_HEALTH_DATA_IN_BACKGROUND","USE_BIOMETRIC","USE_FINGERPRINT",
        "PACKAGE_USAGE_STATS","WRITE_SETTINGS","BODY_SENSORS","BLUETOOTH_CONNECT","PROCESS_OUTGOING_CALLS")
    fun admit(pkg:String,label:String,permissions:Set<String>,reviewedWeb157:Boolean=false)=
        INTERNET in permissions && permissions.none{it.substringAfterLast('.') in restricted} &&
            Grant61.eligible(pkg,label,permissions-INTERNET,reviewedWeb157)

    // Only the separately reviewed OWNER image path can admit an app
    // declaring these runtime permissions. A service requirement is never
    // a denied runtime permission. Keep the original service checks intact.
    private val sensors157=setOf("android.permission.CAMERA","android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_COARSE_LOCATION","android.permission.ACCESS_FINE_LOCATION")
    private val denied157=sensors157+"android.permission.ACCESS_BACKGROUND_LOCATION"
    // Check ordinary and individually reviewed public apps alike, including
    // packages with neutral labels. No CATEGORY_BROWSABLE constraint: handlers
    // registered with DEFAULT alone can open arbitrary links too. Only query
    // Android's resolver, never launch an intent or connect to a site.
    @Suppress("DEPRECATION")
    fun publicHost157(pm:PackageManager,pkg:String):Boolean {
        if(pm.getApplicationInfo(pkg,PackageManager.GET_META_DATA).metaData
                ?.containsKey("com.android.webview.WebViewLibrary")==true)return false
        return listOf("https","http").none { scheme ->
            val view=Intent(Intent.ACTION_VIEW,Uri.parse("$scheme://example.invalid/")).setPackage(pkg)
            pm.queryIntentActivities(view,0).isNotEmpty()
        }
    }

    @Suppress("DEPRECATION")
    fun reviewedWindow157(pm:PackageManager,data:PackageInfo,pkg:String,label:String):Boolean {
        val info=data.applicationInfo ?:return false
        val names=data.requestedPermissions ?:return false
        val flags=data.requestedPermissionsFlags ?:return false
        val declared=names.toSet()
        // A host name is not a WebView provider. Only a separately granted
        // read-only host may qualify. Exclude providers and generic browsers.
        val namedWebView="$pkg $label".contains("webview",ignoreCase=true)
        if(data.packageName!=pkg || info.packageName!=pkg || data.sharedUserId!=null || names.size!=flags.size ||
            declared.size!=names.size || INTERNET !in declared ||
            !namedWebView && declared.none { it in sensors157 })return false
        val services=data.services.orEmpty().mapNotNull { it.permission }
        if(!admit(pkg,label,(declared-sensors157)+services,reviewedWeb157=namedWebView))return false
        for(i in names.indices) {
            val granted=(flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED)!=0
            if(names[i] in sensors157 && granted || names[i]==INTERNET && !granted)return false
        }
        // Check the whole set, including location variants the manifest
        // did not list. Exceptions are rejected by Grant61.inspect.
        return denied157.all { pm.checkPermission(it,pkg)==PackageManager.PERMISSION_DENIED } &&
            pm.checkPermission(INTERNET,pkg)==PackageManager.PERMISSION_GRANTED &&
            pm.getPackagesForUid(info.uid)?.singleOrNull()==pkg
    }

    fun validMode(mode:Access61,network:Boolean,tabs:Boolean)=
        !(network && mode==Access61.VISUAL) && !(tabs && mode==Access61.READ)
    fun safeOperation(op:String)=op in setOf("click","back","up","down","left","right","done","wait","abort","progress")

    // A name supplied by an app never establishes a tab. The collection, selected
    // sibling, distinct bounds and the user's grant must all be present.
    fun canSwitch(view:View60,target:Item60,g:Grant61):Boolean{
        if(!g.autoTabs||!g.allows("click")||view.dialog||view.pkg!=g.pkg||
            !target.externalTab||target.role!="Tab"||target.text.isBlank()||target.ops!=listOf("click")||
            target.slider!=null || target.editable || target.state.split(' ').any{it.isNotBlank()&&!it.startsWith("parent=")})return false
        val tabs=view.items.filter{it.externalTab}
        if(!Disclosure62.exposed(view).containsAll(tabs))return false
        if(tabs.size !in 2..16 || tabs.count{it==target}!=1 ||
            tabs.map{it.text.lowercase().trim()}.distinct().size!=tabs.size ||
            tabs.any{it.role!="Tab"||it.text.length !in 1..48||Guard60.privateText(it.text)||Visual61.risky(it.text+" "+it.state)})return false
        val from=tabs.singleOrNull{"selected" in it.state.split(' ')}?:return false
        if(from.ops.isNotEmpty()||from==target || !Guard60.distinct(view,target))return false
        val boxes=tabs.map{it.box}
        if(boxes.any{it.left<0||it.top<0||it.right>view.width||it.bottom>view.height||it.left>=it.right||it.top>=it.bottom})return false
        return boxes.sortedBy{it.left}.zipWithNext().all{(a,b)->a.right<=b.left && a.top==b.top&&a.bottom==b.bottom} ||
            boxes.sortedBy{it.top}.zipWithNext().all{(a,b)->a.bottom<=b.top&&a.left==b.left&&a.right==b.right}
    }
}
