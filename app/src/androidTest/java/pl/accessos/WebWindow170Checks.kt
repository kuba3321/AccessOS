package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Exercise the real Chromium virtual tree in a disposable QA document. */
internal object WebWindow170Checks {
    // The WebView asset origin is fulfilled in memory, never by a server.
    private const val PAGE = "https://appassets.androidplatform.net/assets/web170.html"
    private const val ROLE = "AccessibilityNodeInfo.chromeRole"
    private fun page(nonce:String) = """
        <!doctype html><html lang="pl"><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>body{margin:8px;font:18px sans-serif}div{display:flex}
        button{font:inherit;width:45%;padding:14px 0;text-align:center}button[aria-selected=true]{background:#ddd}</style>
        <div role="tablist" aria-label="Działy">
        <button type="button" role="tab" tabindex="0" aria-selected="true">Opis</button>
        <button type="button" role="tab" tabindex="0" aria-selected="false">Historia</button></div>
        <p id="panel">Stare wydanie</p>
        <script nonce="$nonce">
        window.input170 = [];
        for (const kind of ['click','mousedown','mouseup','pointerdown','pointerup','focus'])
            document.addEventListener(kind, e => window.input170.push(kind + ':' + e.target.tagName), true);
        const tabs = document.querySelectorAll('[role=tab]');
        const panel = document.getElementById('panel');
        for (const tab of tabs) {
            tab.onclick = function () {
                for (const other of tabs) other.setAttribute('aria-selected', String(other === tab));
                panel.textContent = tab === tabs[1] ? 'Dzieje miasta' : 'Stare wydanie';
            };
        }
        </script></html>
    """.trimIndent()

    fun run(host:Instrumentation, report:Bundle,service:NavService) {
        check(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper())
        val context=host.targetContext
        val pkg=context.packageName
        report.putString("web170","ISOLATION")
        check(BuildConfig.BUILD_TYPE=="mobileQa" && pkg=="pl.accessos.qa" &&
            Build.VERSION.SDK_INT==36 && Build.HARDWARE=="ranchu")
        fun isolated()=context.dailyUnlocked() && !Handoff91.blocked && !MilaVault.configured(context) &&
            AccountManager.get(context).accounts.isEmpty() &&
            Settings.Global.getInt(context.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0)==1 &&
            checkNotNull(context.getSystemService(ConnectivityManager::class.java)).activeNetwork==null &&
            service===NavService.current && service.run60==null && service.handoff91==null &&
            Settings.Secure.getString(context.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)==
                android.content.ComponentName(context,NavService::class.java).flattenToString() &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED
        check(isolated())
        val activity=host.startActivitySync(Intent(context,DailyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        var mounted:WebView?=null
        val nonce=java.util.UUID.randomUUID().toString().replace("-","")
        val overrides=AtomicInteger()
        val served=AtomicBoolean(false)
        val webFocus=AtomicBoolean(false)
        val clickEvents=AtomicInteger()
        val changedEvents=AtomicInteger()
        val blockedMain=AtomicInteger()
        val blocked=AtomicInteger()
        val error=AtomicInteger()
        val visits=AtomicInteger()
        try {
            val automation=host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            automation.serviceInfo=automation.serviceInfo.apply {
                flags=flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            }
            val rendered=CountDownLatch(1)
            lateinit var screen:Rect
            report.putString("web170","RENDER")
            host.runOnMainSync {
                val root=activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as LinearLayout
                val scroll=(0 until root.childCount).map(root::getChildAt).filterIsInstance<ScrollView>().single()
                val body=scroll.getChildAt(0) as LinearLayout
                body.removeAllViews()
                screen=activity.windowManager.maximumWindowMetrics.bounds
                val web=WebView(activity)
                mounted=web
                web.isSaveEnabled=false
                web.settings.apply {
                    javaScriptCanOpenWindowsAutomatically=false
                    allowFileAccess=false
                    allowContentAccess=false
                    blockNetworkLoads=true
                    domStorageEnabled=false
                }
                web.webViewClient=object:WebViewClient() {
                    override fun shouldInterceptRequest(view:WebView, request:WebResourceRequest):WebResourceResponse {
                        // Only the initial embedded document is available.
                        val allowed=request.isForMainFrame && request.method=="GET" && !request.isRedirect &&
                            request.url.toString()==PAGE && served.compareAndSet(false,true)
                        if(allowed)
                            return WebResourceResponse("text/html","UTF-8",200,"OK",
                                mapOf("Cache-Control" to "no-store",
                                    "Content-Security-Policy" to "default-src 'none'; script-src 'nonce-$nonce'; " +
                                        "style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-src 'none'"),
                                page(nonce).byteInputStream(Charsets.UTF_8))
                        if(request.isForMainFrame)blockedMain.incrementAndGet()
                        blocked.incrementAndGet()
                        return WebResourceResponse("text/plain","UTF-8",403,"Blocked",emptyMap(),
                            java.io.ByteArrayInputStream(byteArrayOf()))
                    }
                    override fun shouldOverrideUrlLoading(view:WebView, request:WebResourceRequest):Boolean {
                        overrides.incrementAndGet()
                        return true
                    }
                    override fun onReceivedError(view:WebView, request:WebResourceRequest, failure:WebResourceError) {
                        if(request.isForMainFrame)error.set(failure.errorCode)
                    }
                    override fun onPageFinished(view:WebView, url:String?) {
                        if(view!==mounted || url!=PAGE)return
                        webFocus.set(view.requestFocus())
                        view.postVisualStateCallback(0L,object:WebView.VisualStateCallback() {
                            override fun onComplete(requestId:Long) { rendered.countDown() }
                        })
                    }
                    override fun doUpdateVisitedHistory(view:WebView, url:String?, isReload:Boolean) {
                        visits.incrementAndGet()
                    }
                }
                body.addView(web,-1,activity.ice(240))
                // Disposable local document only. No Java bridge, evaluated
                // commands, external scripts or subsequent navigations.
                web.settings.javaScriptEnabled=true
                web.loadUrl(PAGE)
            }
            fun current() {
                host.runOnMainSync {
                    val web=checkNotNull(mounted)
                    check(!activity.isFinishing && !activity.isDestroyed && web.isShown && web.hasWindowFocus() &&
                        web.settings.blockNetworkLoads && !web.settings.allowFileAccess && !web.settings.allowContentAccess &&
                        web.settings.javaScriptEnabled && error.get()==0 && served.get() &&
                        blockedMain.get()==0 && overrides.get()==0 && visits.get()==1 && web.url==PAGE)
                }
                check(isolated())
            }
            // Read only the state of this test's single offline document. This
            // distinguishes a stale accessibility cache from a lost activation.
            fun snapshot(stage:Int) {
                val ready=CountDownLatch(1)
                val result=java.util.concurrent.atomic.AtomicReference<String>()
                current()
                host.runOnMainSync {
                    checkNotNull(mounted).evaluateJavascript(
                        """(() => {const t=document.querySelectorAll('[role=tab]')[1];
                           return [typeof t.onclick==='function',t.getAttribute('aria-selected')==='true',
                                document.getElementById('panel').textContent==='Dzieje miasta'];})()""") {
                        result.set(it)
                        ready.countDown()
                    }
                }
                check(ready.await(2,TimeUnit.SECONDS))
                val observed = CountDownLatch(1)
                host.runOnMainSync {
                    checkNotNull(mounted).evaluateJavascript("window.input170.join(',')") {
                        if(it.length<=200 && it.all { c -> c.isLetter() || c in listOf('"',',',':','0','1','2','3') })
                            report.putString("webInputs170_$stage",it)
                        observed.countDown()
                    }
                }
                check(observed.await(2,TimeUnit.SECONDS))
                val state=result.get()
                check(state in setOf("[true,false,false]","[true,true,true]","[false,false,false]"))
                report.putString("webDom170_$stage",state)
                check(state==if(stage==0)"[true,false,false]" else "[true,true,true]")
            }
            fun observe(stage:Int):Pair<View60,Map<String,Node>> {
                // A DOM change never finishes a new page. Poll the real tree,
                // off the main thread, after the one native accessibility action.
                if(stage==0)check(rendered.await(8,TimeUnit.SECONDS))
                report.putString("web170","TREE_$stage")
                val end=SystemClock.uptimeMillis()+4_000
                // Chromium can attach its accessibility provider after the first query.
                while(true) {
                    host.waitForIdleSync()
                    automation.waitForIdle(150,3_000)
                    automation.clearCache()
                    current()
                    val root=checkNotNull(service.windows.single { it.isActive && it.isFocused }.getRoot(0))
                    check(root.windowId>=0)
                    val nodes=mutableListOf<Node>()
                    fun visit(node:Node) {
                        check(nodes.size<128 && node.windowId==root.windowId && node.packageName?.toString()==pkg)
                        nodes+=node
                        repeat(node.childCount) { visit(checkNotNull(node.getChild(it))) }
                    }
                    visit(root)
                    val hosts=nodes.filter { it.className?.toString()=="android.webkit.WebView" }
                    val lists=nodes.filter { it.role()=="tabList" }
                    val tabs=nodes.filter { it.role()=="tab" }
                    nodes.filter { it in hosts || it.role()!=null }.take(12).forEachIndexed { index,node ->
                        report.putString("webShape170_$index",node.structure())
                    }
                    report.putInt("webHosts170",hosts.size)
                    report.putInt("webLists170",lists.size)
                    report.putInt("webTabs170",tabs.size)
                    report.putInt("webNodes170",nodes.size)
                    report.putInt("webRoles170",nodes.count { it.role()!=null })
                    report.putInt("webCollections170",nodes.count { it.collectionInfo!=null })
                    report.putInt("webCells170",tabs.count { it.collectionItemInfo!=null })
                    report.putInt("webSelected170",tabs.count { it.isSelected || it.collectionItemInfo?.isSelected==true })
                    report.putInt("webClicks170",tabs.count { it.isClickable })
                    report.putInt("webLong170",tabs.count { it.isLongClickable })
                    report.putInt("webLeaf170",tabs.count { it.childCount==0 })
                    val content=if(stage==0)"Stare wydanie" else "Dzieje miasta"
                    val panel=nodes.any { it.text?.toString()==content || it.contentDescription?.toString()==content }
                    val selected=tabs.indexOfFirst { it.isSelected || it.collectionItemInfo?.isSelected==true }
                    report.putInt("webActive170_$stage",selected)
                    report.putBoolean("webPanel170_$stage",panel)
                    if(panel && selected==stage && lists.size==1 && tabs.size==2) {
                        host.runOnMainSync {
                            val body=activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as LinearLayout
                            check((0 until body.childCount).map(body::getChildAt).filterIsInstance<android.widget.TextView>()
                                .single { it.text.toString()=="Stop i powrót" }.run { isShown && isEnabled && isClickable })
                        }
                        report.putString("web170","REGION")
                        check(hosts.size in 1..2)
                        val host=hosts.first()
                        val dpi=activity.resources.displayMetrics.densityDpi
                        report.putInt("webDpi170",dpi)
                        if(hosts.size==2) {
                            val doc=hosts.last()
                            fun dimensions(n:Node)=n.box().run {
                                "$left,$top,$right,$bottom (${right-left}x${bottom-top})"
                            }
                            report.putString("webShellBounds170",dimensions(host))
                            report.putString("webDocBounds170",dimensions(doc))
                            report.putBoolean("webNested170",host.childCount==1 && host.getChild(0)==doc)
                            report.putBoolean("webRegion170",WebNav165.documentBounds(host.box(),doc.box(),dpi)!=null)
                            report.putBoolean("webDocument170",doc.role()=="rootWebArea")
                            report.putBoolean("webShellRole170",host.role()!=null)
                            report.putBoolean("webShellClick170",host.isClickable)
                            report.putBoolean("webShellLong170",host.isLongClickable)
                            report.putBoolean("webShellScroll170",host.isScrollable)
                            check(host.childCount==1 && host.getChild(0)==doc && WebRow165.document(host,doc,dpi))
                        }
                        return project(host,nodes,pkg,screen,stage+1L,report,dpi)
                    }
                    check(SystemClock.uptimeMillis()<end)
                }
            }
            val (before,initial)=observe(0)
            snapshot(0)
            val item=before.items.single { it.text=="Historia" }
            report.putString("web170","TARGET")
            check(WebNav165.target(before,item))
            report.putString("web170","FOCUS")
            current()
            val candidate=initial.getValue(item.id)
            check(webFocus.get() && candidate.refresh() && WebRow165.clickable(candidate) &&
                candidate.label()==item.text && candidate.box()==item.box && candidate.windowId==before.window &&
                candidate.packageName?.toString()==pkg)
            val focused=candidate.isFocused
            report.putBoolean("webFocusAction170",focused)
            val (fresh,handles)=observe(0)
            report.putString("web170","CLICK")
            val target=handles.getValue(item.id)
            report.putBoolean("webAccessibilityFocus170",target.isAccessibilityFocused)
            report.putBoolean("webInputFocus170",target.isFocused)
            val move=Move60("click",item.id)
            val type=target.className?.toString()
            val cell=target.collectionItemInfo
            check(fresh==before && WebNav165.target(fresh,item) && HandsPolicy60.permits(before,fresh,move) &&
                target.refresh() && WebRow165.clickable(target) && target.className?.toString()==type &&
                target.label()==item.text && target.box()==item.box &&
                target.collectionItemInfo?.rowIndex==cell?.rowIndex &&
                target.collectionItemInfo?.columnIndex==cell?.columnIndex &&
                target.windowId==fresh.window && target.packageName?.toString()==pkg)
            current()
            automation.setOnAccessibilityEventListener { event ->
                if(event.windowId==fresh.window && event.packageName?.toString()==pkg)when(event.eventType) {
                    android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED -> clickEvents.incrementAndGet()
                    android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> changedEvents.incrementAndGet()
                }
            }
            val after=try {
                check(target.performAction(Node.ACTION_CLICK))
                observe(1).first
            } finally {
                automation.setOnAccessibilityEventListener(null)
                snapshot(1)
            }
            report.putString("web170","EFFECT")
            current()
            check(WebNav165.switched(before,move,after))
            report.putString("web170","VERIFIED")
        } finally {
            report.putBoolean("webFocus170",webFocus.get())
            report.putInt("webClickEvents170",clickEvents.get())
            report.putInt("webChangedEvents170",changedEvents.get())
            host.runOnMainSync {
                val web=mounted
                report.putInt("webLinks170",overrides.get())
                report.putInt("webOverrides170",overrides.get())
                report.putBoolean("webServed170",served.get())
                report.putInt("webMainBlocked170",blockedMain.get())
                report.putInt("webBlocked170",blocked.get())
                report.putInt("webError170",error.get())
                report.putInt("webVisits170",visits.get())
                report.putString("webLocation170",when(web?.url) {
                    PAGE -> "INITIAL"
                    else -> "OTHER"
                })
                mounted=null
                web?.let {
                    it.settings.javaScriptEnabled=false
                    (it.parent as? ViewGroup)?.removeView(it)
                    it.destroy()
                }
                if(!activity.isFinishing && !activity.isDestroyed)activity.finish()
            }
        }
    }

    private fun Node.role()=extras.getCharSequence(ROLE)?.toString()
    private fun Node.label()=listOfNotNull(text,contentDescription,hintText).map { it.toString().trim() }
        .filter(String::isNotEmpty).distinct().joinToString(" · ")
    private fun Node.box()=Rect().also { getBoundsInScreen(it) }.let { Box60(it.left,it.top,it.right,it.bottom) }

    // Enumerated structure only. Never report arbitrary class names, roles, labels or URLs.
    private fun Node.structure():String {
        val kind=role()?.takeIf { it in setOf("rootWebArea","tabList","tab","staticText","paragraph","link") } ?: "other"
        val type=className?.toString()?.substringAfterLast('.')?.takeIf {
            it in setOf("WebView","View","ViewGroup","TabWidget","TextView","Button","RadioButton")
        } ?: "other"
        val flags=buildList {
            if(!isVisibleToUser)add("hidden")
            if(!isEnabled)add("disabled")
            if(isClickable)add("click")
            if(isLongClickable)add("long")
            if(isScrollable)add("scroll")
            if(isFocused)add("focused")
            if(isSelected)add("selected")
            if(isCheckable)add("check")
            if(isEditable || inputType!=0 || isTextEntryKey)add("input")
            if(isHeading)add("heading")
            if(isContextClickable || isDismissable || canOpenPopup())add("popup")
            if(extras.getBoolean("AccessibilityNodeInfo.offscreen"))add("offscreen")
            if(!stateDescription.isNullOrEmpty())add("state")
            if(!text.isNullOrEmpty())add("text")
            if(!contentDescription.isNullOrEmpty())add("description")
            if(actionList.any { !it.label.isNullOrEmpty() })add("namedAction")
        }
        val bounds=box().run { "$left,$top,$right,$bottom" }
        val actions=actionList.map { it.id }.sorted().take(24).joinToString(",")
        return "$kind $type $bounds children=$childCount flags=${flags.joinToString(",")} ops=$actions"
    }

    // Project the whole web subtree, leaving the native QA controls outside the fixture.
    // Only production WebRow165 may identify and assign tab cells.
    private fun project(host:Node,nodes:List<Node>,pkg:String,screen:Rect,revision:Long,report:Bundle,dpi:Int):
        Pair<View60,Map<String,Node>> {
        val items=mutableListOf<Item60>()
        val handles=mutableMapOf<String,Node>()
        var focused:String?=null
        var document:String?=null
        var rows=0
        fun read(n:Node,parent:String) {
            val stage=when {
                n==host -> "HOST"
                n.role()=="tabList" -> "LIST"
                n.role()=="tab" -> "TAB"
                else -> "BODY"
            }
            report.putString("web170",stage)
            report.putString("webActions170",n.actionList.map { it.id }.sorted().take(24).joinToString(","))
            report.putBoolean("webLongClick170",n.isLongClickable)
            report.putBoolean("webScroll170",n.isScrollable)
            check(n.isVisibleToUser && n.isEnabled && !n.isEditable && !n.isPassword && !n.isCheckable &&
                !n.isLongClickable && !n.isScrollable && n.inputType==0 && n.rangeInfo==null &&
                n.stateDescription.isNullOrEmpty() && n in nodes)
            val text=n.label()
            val click=n.actionList.any { it.id==Node.ACTION_CLICK }
            check(click==n.isClickable && n.actionList.none { it.id==Node.ACTION_LONG_CLICK || it.id==Node.ACTION_SET_TEXT })
            val flags=listOfNotNull("selected".takeIf { n.isSelected },"focused".takeIf { n.isFocused },
                "heading".takeIf { n.isHeading })
            var context=parent
            val webHost=n.className?.toString()=="android.webkit.WebView"
            if(webHost || text.isNotEmpty() || click || flags.isNotEmpty()) {
                context="n"+(items.size+1).toString().padStart(2,'0')
                val state=(listOfNotNull("parent=$parent".takeIf { parent.isNotEmpty() })+flags).joinToString(" ")
                val role=Perception62.role(n.className.toString(),pkg,n.viewIdResourceName)
                items+=Item60(context,text,role,state,n.box(),if(click)listOf("click") else emptyList())
                handles[context]=n
                if(webHost && n.isFocused)focused=context
                if(webHost && n!=host)document=context
            }
            val row=if(n.role()=="tabList") {
                report.putString("web170","ROW")
                val info=n.collectionInfo
                report.putInt("webRows170",info?.rowCount ?: -1)
                report.putInt("webColumns170",info?.columnCount ?: -1)
                report.putInt("webSelection170",info?.selectionMode ?: -1)
                rows++
                checkNotNull(WebRow165.from(n,nodes.indexOf(n)+1,context,n.box()))
            } else null
            repeat(n.childCount) {
                val child=checkNotNull(n.getChild(it))
                val start=items.size
                read(child,context)
                if(row!=null) {
                    report.putString("web170","CELL_$it")
                    report.putInt("webRowIndex170",child.collectionItemInfo?.rowIndex ?: -1)
                    report.putInt("webColIndex170",child.collectionItemInfo?.columnIndex ?: -1)
                    check(items.size==start+1 && row.add(child,items[start]))
                }
            }
            row?.project(items)
        }
        read(host,"")
        check(rows==1 && items.count { it.webTab165!=null }==2)
        report.putString("web170","NORMALIZE")
        WebNav165.normalizeHost(items,focused,document,dpi)
        check(items.count { it.role=="WebView" }==1)
        val view=View60(pkg,host.windowId,revision,screen.width(),screen.height(),items,localOcrVeto=true)
        report.putBoolean("webPublic170",ImageGate104.public149(view,hybrid149=true))
        report.putInt("webTargets170",items.count { WebNav165.target(view,it) })
        return view to handles
    }
}
