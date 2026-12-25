package pl.accessos

/** A separate opt-in for public interfaces on the isolated device. Neither an
 * INTERNET permission nor a clean permission list proves an app is safe. */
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
    fun admit(pkg:String,label:String,permissions:Set<String>)=
        INTERNET in permissions && permissions.none{it.substringAfterLast('.') in restricted} &&
            Grant61.eligible(pkg,label,permissions-INTERNET)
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