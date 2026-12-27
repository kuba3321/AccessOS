package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import android.text.Spanned
import android.text.style.URLSpan
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityWindowInfo as Window
import java.util.concurrent.atomic.AtomicBoolean

/** Counts only, on a preloaded public HTTPS manual in the isolated QA image.
 * The operator verifies the source externally when Chromium omits the document URL.
 * No navigation, grant writes, account queries, page loads or screenshots. */
internal object PublicWeb175Check {
    private const val PKG="org.chromium.webview_shell"
    private const val ROLE="AccessibilityNodeInfo.chromeRole"
    private const val OFFSCREEN="AccessibilityNodeInfo.offscreen"
    private val urlKeys=listOf("targetUrl","url","documentUrl","rootUrl")

    @Suppress("DEPRECATION")
    fun run(host:Instrumentation,report:Bundle,manual:Boolean,search176:Boolean=false) {
        val c=host.targetContext
        val resolver=c.contentResolver
        val key=Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        fun stage(name:String)=report.putString("public175",name)
        stage("ISOLATION")
        val services=checkNotNull(Settings.Secure.getString(resolver,key))
        check(BuildConfig.BUILD_TYPE=="mobileQa" && c.packageName=="pl.accessos.qa" &&
            Build.VERSION.SDK_INT==36 && Build.HARDWARE=="ranchu" &&
            c.getSystemService(UserManager::class.java)?.isSystemUser==true &&
            ':' !in services && ComponentName.unflattenFromString(services)==ComponentName(c,NavService::class.java))
        if(!manual) {
            val app=c.packageManager.getApplicationInfo(PKG,0)
            check(app.enabled && app.packageName==PKG &&
                app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)!=0)
        }
        fun isolated()=c.dailyUnlocked() && !Handoff91.blocked && !VoicePrivacy96.local(c) &&
            !MilaVault.configured(c) && c.getSharedPreferences("mila42",0).all.isEmpty() &&
            !Registry61.anyMic(c) && c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED &&
            Settings.Global.getInt(resolver,Settings.Global.AIRPLANE_MODE_ON,0)==1 &&
            checkNotNull(c.getSystemService(ConnectivityManager::class.java)).activeNetwork==null &&
            Settings.Secure.getString(resolver,key)==services &&
            Settings.Secure.getInt(resolver,Settings.Secure.ACCESSIBILITY_ENABLED,0)==1
        // Observe the service state only after the instrumentation bridge has
        // attached without suppressing existing accessibility services.
        val automation=host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        stage("DEVICE")
        check(c.dailyUnlocked() && !Handoff91.blocked && !VoicePrivacy96.local(c))
        stage("EMPTY")
        check(!MilaVault.configured(c) && c.getSharedPreferences("mila42",0).all.isEmpty())
        stage("MIC")
        check(!Registry61.anyMic(c) && c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
        stage("SERVICE")
        check(isolated())
        // Instrumentation restarts the QA process. Rebind only the previously
        // enabled service and drop the shell identity before inspecting any window.
        if(NavService.current==null) {
            automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
            try {
                check(isolated() && Settings.Secure.putString(resolver,key,null))
                try { SystemClock.sleep(300) } finally {
                    check(Settings.Secure.getString(resolver,key)==null)
                    check(Settings.Secure.putString(resolver,key,services))
                    check(Settings.Secure.putInt(resolver,Settings.Secure.ACCESSIBILITY_ENABLED,1))
                }
            } finally { automation.dropShellPermissionIdentity() }
        }
        val deadline=SystemClock.elapsedRealtime()+12_000
        while(NavService.current==null && SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(60)
        val service=checkNotNull(NavService.current)
        val connection=checkNotNull(NavService.connection106)
        val stopped=AtomicBoolean()
        val lease=Identity90.lease()
        fun <T> main(action:()->T):T {
            var result:Result<T>?=null
            host.runOnMainSync { result=runCatching(action) }
            return checkNotNull(result).getOrThrow()
        }
        fun live()=isolated() && lease.current && !stopped.get() && NavService.current===service &&
            NavService.connection106===connection && !service.isCacheEnabled &&
            service.run50==null && service.run60==null && service.handoff91==null
        val panel=main { check(live()); ControlPanel50(service) { stopped.set(true) } }
        try {
            stage("STOP")
            check(main { panel.show() })
            val until=SystemClock.elapsedRealtime()+3_000
            while(!main { check(live()); panel.ready }) {
                check(SystemClock.elapsedRealtime()<until)
                SystemClock.sleep(60)
            }
            if(manual) {
                Manual175Check.run(host,report,service,automation,stopped,search176=search176) { live() && panel.ready }
                return
            }
            automation.waitForIdle(150,3_000)
            stage("WINDOW")
            val hands=Hands60(service,permitted={false},browse106=true,publicNetwork157={true},
                window162={true}) { service.revision60 }
            fun root():Node {
                val w=service.windows.single { it.type==Window.TYPE_APPLICATION }
                check(w.isActive && w.isFocused && w.parent==null && !w.isInPictureInPictureMode)
                return checkNotNull(w.getRoot(0)).also { check(it.packageName?.toString()==PKG && it.windowId==w.id) }
            }
            val id=root().windowId
            fun current()=main { live() && panel.ready && hands.sameSurface104(PKG,id) }
            check(current())
            report.putBoolean("grantCandidate175",Grant61.inspect(c,PKG,Access61.READ,allowPublic157=true)!=null)
            stage("TREE")
            // A first query can attach the Chromium accessibility provider.
            val end=SystemClock.elapsedRealtime()+5_000
            var counts:Bundle
            do {
                check(current())
                counts=measure(root().also { check(it.windowId==id) },stopped,PKG)
                if(counts.getInt("documents175")>0 || SystemClock.elapsedRealtime()>=end)break
                SystemClock.sleep(250)
            } while(true)
            check(current())
            report.putAll(counts)
            report.putString("source175",when {
                counts.getInt("otherDocument175")>0 -> "REJECTED"
                counts.getInt("manualDocument175")>0 -> "DOCUMENT_METADATA"
                else -> "EXTERNAL_CHECK_REQUIRED"
            })
            check(counts.getInt("documents175")==1 && counts.getInt("otherDocument175")==0)
            stage("HANDS")
            val view=main { check(live() && panel.ready); hands.observe(PKG) }
            report.putString("hands175",if(view!=null)"OBSERVED" else hands.observationFailure?.name ?: "REFUSED")
            report.putBoolean("handoff175",hands.handoffRequired)
            report.putInt("items175",view?.items?.size ?: 0)
            report.putBoolean("publicTree175",view!=null && view.window==id &&
                Window162.valid(view) && ImageGate104.public149(view,hybrid149=true))
            check(main { live() && panel.ready } && root().windowId==id)
            stage("MEASURED")
        } finally { main { panel.close() } }
    }

    @Suppress("DEPRECATION")
    fun measure(root:Node,stopped:AtomicBoolean,pkg:String):Bundle {
        val counts=Bundle()
        for(name in listOf("links","visibleLinks","focusableLinks","focusedLinks","a11yFocusedLinks",
            "clickableLinks","clickActions","documents","webViews","webFocus","nativeFocus","accessibilityFocus",
            "nativeEditors","webEditors","protected","missing","scrollableHosts","scrollDown","scrollForward",
            "docScrollDown","docScrollForward","webRoles","linkUrlSpan","docUrlSpan","childUrlSpan",
            "linkHttps","docHttps","childHttps","manualDocument","otherDocument"))counts.putInt(name+"175",0)
        for(kind in listOf("doc","link","child"))for(key in urlKeys)counts.putInt(kind+"_"+key+"175",0)
        counts.putBoolean("truncated175",false)
        fun add(name:String) { counts.putInt(name,counts.getInt(name)+1) }
        fun spans(value:CharSequence?)=value is Spanned && value.getSpans(0,value.length,URLSpan::class.java).isNotEmpty()
        fun urls(node:Node,kind:String) {
            for(key in urlKeys) {
                val name="AccessibilityNodeInfo."+key
                if(!node.extras.containsKey(name))continue
                add(kind+"_"+key+"175")
                val value=node.extras.get(name) as? CharSequence ?: continue
                if(value.isBlank() || value.length>4096)continue
                val uri=Uri.parse(value.toString())
                if(uri.scheme=="https" && !uri.host.isNullOrEmpty())add(kind+"Https175")
                if(kind=="doc" && uri.isAbsolute) {
                    val path=uri.encodedPath.orEmpty()
                    val expected=uri.scheme=="https" && uri.encodedQuery==null &&
                        '%' !in path && '\\' !in path && ".." !in path &&
                        (uri.encodedAuthority=="docs.gimp.org" && path.startsWith("/3.0/en/") ||
                            uri.encodedAuthority=="www.debian.org" && path.startsWith("/releases/trixie/amd64/"))
                    add(if(expected)"manualDocument175" else "otherDocument175")
                }
            }
            if(spans(node.text) || spans(node.contentDescription))add(kind+"UrlSpan175")
        }
        var visited=0
        val end=SystemClock.elapsedRealtime()+10_000
        fun visit(node:Node,depth:Int,inWeb:Boolean,underLink:Boolean) {
            check(!stopped.get() && !Handoff91.blocked && node.windowId==root.windowId && node.packageName?.toString()==pkg)
            if(visited>=1024 || depth>40 || SystemClock.elapsedRealtime()>=end) {
                counts.putBoolean("truncated175",true)
                return
            }
            visited++
            val name=node.className?.toString().orEmpty()
            val host=name.endsWith("WebView")
            val web=inWeb || host
            val editor=node.isEditable || name.endsWith("EditText") || node.inputType!=0 ||
                node.actionList.any { it.id==Node.AccessibilityAction.ACTION_SET_TEXT.id }
            fun action(id:Int)=node.actionList.any { it.id==id }
            if(host) {
                add("webViews175")
                if(node.isScrollable)add("scrollableHosts175")
                if(action(Node.AccessibilityAction.ACTION_SCROLL_DOWN.id))add("scrollDown175")
                if(action(Node.AccessibilityAction.ACTION_SCROLL_FORWARD.id))add("scrollForward175")
            }
            if(node.isFocused)add(if(web)"webFocus175" else "nativeFocus175")
            if(node.isAccessibilityFocused)add("accessibilityFocus175")
            if(editor)add(if(web)"webEditors175" else "nativeEditors175")
            if(!HandsPolicy60.safeInput(node.inputType,node.isPassword,node.isAccessibilityDataSensitive)) {
                add("protected175")
                return
            }
            if(editor)return
            val role=if(web)node.extras.getCharSequence(ROLE)?.toString() else null
            if(role!=null)add("webRoles175")
            val link=role=="link" || role=="Link"
            val shape=when {
                role=="rootWebArea" -> "document"
                host -> "host"
                link -> "link"
                else -> null
            }
            if(shape!=null && !counts.containsKey(shape+"Shape175")) {
                counts.putString(shape+"Shape175","visible="+node.isVisibleToUser+
                    " clickable="+node.isClickable+" long="+node.isLongClickable+
                    " focusable="+node.isFocusable+" focused="+node.isFocused+" scrollable="+node.isScrollable+
                    " offscreen="+node.extras.getBoolean(OFFSCREEN)+" chromeRole="+(role!=null)+
                    " namedActions="+node.actionList.count { !it.label.isNullOrEmpty() }+
                    " actions="+node.actionList.take(32).joinToString(","){ it.id.toString() })
            }
            if(role=="rootWebArea") {
                add("documents175")
                if(action(Node.AccessibilityAction.ACTION_SCROLL_DOWN.id))add("docScrollDown175")
                if(action(Node.AccessibilityAction.ACTION_SCROLL_FORWARD.id))add("docScrollForward175")
                urls(node,"doc")
            }
            if(link) {
                add("links175")
                if(node.isVisibleToUser && !node.extras.getBoolean(OFFSCREEN))add("visibleLinks175")
                if(node.isFocusable)add("focusableLinks175")
                if(node.isFocused)add("focusedLinks175")
                if(node.isAccessibilityFocused)add("a11yFocusedLinks175")
                if(node.isClickable)add("clickableLinks175")
                if(action(Node.AccessibilityAction.ACTION_CLICK.id))add("clickActions175")
                urls(node,"link")
            } else if(underLink)urls(node,"child")
            for(i in 0 until node.childCount) {
                if(counts.getBoolean("truncated175"))break
                val child=node.getChild(i)
                if(child==null)add("missing175") else visit(child,depth+1,web,underLink || link)
            }
        }
        visit(root,0,false,false)
        counts.putInt("nodes175",visited)
        return counts
    }
}
