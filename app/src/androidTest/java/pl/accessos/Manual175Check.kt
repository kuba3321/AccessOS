package pl.accessos

import android.app.Instrumentation
import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import android.app.UiAutomation
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.text.Html
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo as Window
import java.text.Normalizer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** One native scroll or, only when selected separately, one SearchView write.
 * The isolated activity reports its own state independently of the service. */
internal object Manual175Check {
    private const val REQUEST=175

    private val spaces=Regex("""[\p{Z}\s]+""")
    private fun plain(text:String)=Normalizer.normalize(text,Normalizer.Form.NFC)
        .lowercase().replace(spaces," ").trim()

    // Independent source check against the pinned HTML. No image getter,
    // requests, screenshot, model answer or text in the instrumentation report.
    private fun newQuote(grant:Grant61,before:View60,after:View60,offer:View60,
                         manual:String,report:Bundle):Item60? {
        val old=before.items.map { plain(it.text) }
        val unseen=offer.items.filter { item ->
            val phrase=plain(item.text)
            item.ops.isEmpty() && item.role in setOf("TextView","View") &&
                phrase.count(Char::isLetter)>=8 && ' ' in phrase && old.none { phrase in it }
        }
        report.putInt("unseenLabels176",unseen.size)
        report.putInt("overLimit176",unseen.count { it.text.length>300 })
        val candidates=unseen.filter { item ->
            val phrase=plain(item.text)
            item.text.length<=300 && phrase in manual && manual.indexOf(phrase)==manual.lastIndexOf(phrase)
        }.sortedByDescending { it.text.length }
        report.putInt("newLabels176",candidates.size)
        candidates.firstOrNull()?.let { item ->
            val hits=WebFind176.matches(grant,after,offer,item.text)
            report.putInt("hits176",hits?.size ?: -1)
            report.putBoolean("text176",LocalFrame106.publicText(item.text,true))
            report.putBoolean("citation176",ScreenReading60.capture(after,item.id)!=null)
            report.putBoolean("readable176",BrowsePage106.read(grant,after,hybrid149=true)?.readable(item.id)==true)
            report.putBoolean("bounds176",HandsPolicy60.clear(item.box,item.box,emptyList()))
        }
        val quote=candidates.firstOrNull { item ->
            WebFind176.corroborate(grant,after,offer,item.text,item.box)==item
        } ?:return null
        // A stale viewport or omission from the actual local offer must
        // invalidate the citation, even when Android recycles traversal IDs.
        check(WebFind176.matches(grant,before,before,quote.text)?.isEmpty()==true)
        val without=offer.copy(items=offer.items-quote)
        check(WebFind176.corroborate(grant,after,without,quote.text,quote.box)==null)
        report.putBoolean("uniqueQuote176",true)
        return quote
    }

    // Real Chromium tree, artificial neutral JPEG, no request. Verify the
    // selected ID actually survives the same projection used on a device.
    private fun wire180(g:Grant61,view:View60,offer:View60,quote:Item60,report:Bundle) {
        // An ambiguous private-document request stays outside the OWNER pilot.
        check(!LocalFrame106.publicText("Odczytaj fragment dokumentu."))
        val task=Task50("Przeczytaj nowy akapit publicznej instrukcji.",listOf("app_"+g.alias,"control61")).apply {
            supports63=true
            supports70=true
            supports71=true
            acceptControl101(0)
        }
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        val buffer=ByteArrayOutputStream()
        try { check(bitmap.compress(Bitmap.CompressFormat.JPEG,80,buffer)) } finally { bitmap.recycle() }
        val jpeg=buffer.toByteArray()
        try {
            val stamp=Ground60.stamp(jpeg)
            val photo=Photo60(view,jpeg,stamp,SystemClock.uptimeMillis(),stamp,emptyList())
            val phase=JSONObject().put("next","").put("context",JSONArray())
            val screen=Wire60.packet(task,2,g.alias,view,emptyList(),photo,g,phase,offer,emptySet(),
                ownerImage106={true},hybrid149=true,webScroll175={true}).getJSONObject("screen")
            val nodes=screen.getJSONArray("nodes")
            val ids=(0 until nodes.length()).map { nodes.getJSONObject(it).getString("id") }.toSet()
            report.putInt("wireNodes180",ids.size)
            check(quote.id in ids)
            val sent=offer.copy(items=offer.items.filter { it.id in ids })
            check(WebFind176.corroborate(g,view,sent,quote.text,quote.box)==quote)
            fun accept(op:String)=Wire60.authorized(JSONObject().put("op",op).put("id",quote.id).toString(),
                view,screen,ownerImage106=true,canvasGrant133=g,hybrid149=true,webScroll175={true})
            check(accept("done")==Move60("done",quote.id))
            check(runCatching { accept("click") }.isFailure)
            report.putBoolean("wireQuote180",true)
        } finally { jpeg.fill(0); task.stopResults() }
    }

    @Suppress("DEPRECATION")
    fun run(host:Instrumentation,report:Bundle,service:NavService,automation:UiAutomation,
            stopped:AtomicBoolean,search176:Boolean=false,live:()->Boolean) {
        fun stage(name:String)=report.putString(if(search176)"search176" else "manual175",name)
        fun <T> main(action:()->T):T {
            var result:Result<T>?=null
            host.runOnMainSync { result=runCatching(action) }
            return checkNotNull(result).getOrThrow()
        }
        stage("SOURCE")
        val c=host.targetContext
        val pkg=Manual175Activity.PKG
        check(host.context.packageName==pkg && main { live() })
        val content=if(search176)null else {
            val file=c.filesDir.resolve("manual175.html")
            val stat=Os.lstat(file.path)
            check(OsConstants.S_ISREG(stat.st_mode) && stat.st_uid==android.os.Process.myUid() &&
                stat.st_nlink.toLong()==1L && stat.st_size==3601L && file.canonicalFile.parentFile==c.filesDir.canonicalFile)
            val entry="https://www.debian.org/releases/trixie/amd64/ch01s04.en.html"
            check(PublicLink175.document(entry,"https://www.debian.org/releases/trixie/amd64/")==entry)
            file.readBytes().also {
                try { check(Manual175Activity.valid(it) && file.delete()) }
                catch(e:Throwable) { it.fill(0); throw e }
            }
        }
        val replies=LinkedBlockingQueue<Pair<Int,Bundle>>()
        val receiver=object:ResultReceiver(Handler(Looper.getMainLooper())) {
            override fun onReceiveResult(code:Int,data:Bundle?) { replies.offer(code to (data ?: Bundle.EMPTY)) }
        }
        fun reply(code:Int):Bundle {
            val result=checkNotNull(replies.poll(10,TimeUnit.SECONDS))
            report.putInt(if(search176)"reply176" else "reply175",result.first)
            check(result.first==code && main { live() })
            return result.second
        }
        val front=try {
            stage("HOST")
            host.startActivitySync(Intent(c,DailyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch(e:Throwable) { content?.fill(0); throw e }
        try {
            val manual=content?.let {
                plain(Html.fromHtml(it.toString(Charsets.UTF_8),Html.FROM_HTML_MODE_COMPACT).toString())
            }
            val launch=Intent().setClassName(pkg,Manual175Activity::class.java.name)
                .putExtra("result",Manual175Activity.platformReceiver(receiver))
            if(search176)launch.putExtra("search176",true)
            else launch.putExtra("manual",checkNotNull(content))
            main {
                check(live() && !front.isFinishing && !front.isDestroyed)
                front.startActivityForResult(launch,REQUEST)
            }
            content?.fill(0)
            stage("RENDER")
            val sampler=checkNotNull(reply(0).getParcelable("sample",ResultReceiver::class.java))
            fun sample(code:Int):Bundle {
                sampler.send(code,Bundle.EMPTY)
                return reply(code).also { if(!search176)report.putInt("blocked175",it.getInt("blocked")) }
            }
            fun root()=service.windows.single { it.type==Window.TYPE_APPLICATION }.let { w ->
                check(w.isActive && w.isFocused && w.parent==null && !w.isInPictureInPictureMode)
                checkNotNull(w.getRoot(0)).also { check(it.packageName?.toString()==pkg && it.windowId==w.id) }
            }
            stage("TREE")
            automation.waitForIdle(200,3000)
            // The test Activity may have replied while Android was still
            // animating the second application window. Require one clean root.
            val until=SystemClock.uptimeMillis()+3_000
            var foreground=runCatching { root().windowId }.getOrNull()
            while(foreground==null && SystemClock.uptimeMillis()<until) {
                SystemClock.sleep(120)
                check(main { live() })
                foreground=runCatching { root().windowId }.getOrNull()
            }
            val id=checkNotNull(foreground)
            if(search176) {
                // This package is deliberately excluded from production grants.
                // Exercise one native widget write under the isolated QA lease only.
                report.putBoolean("qaOnly176",true)
                val candidate=Grant61.inspect(c,pkg,Access61.NAV)
                report.putBoolean("grantCandidate176",candidate!=null)
                check(candidate==null && id>=0)
                val armed=AtomicBoolean()
                fun allowed()=live() && !stopped.get() && !front.isFinishing && !front.isDestroyed &&
                    root().windowId==id
                // No paired controller in QA. Count the same platform events
                // as NavService instead of manufacturing a receipt revision.
                val updates=AtomicInteger()
                val hands=Hands60(service,permitted={ armed.get() && allowed() },browse106=true) {
                    service.revision60+updates.get()
                }
                fun observe():View60=main {
                    check(allowed())
                    val v=hands.observe(pkg)
                    report.putString("hands176",if(v!=null)"OBSERVED" else hands.observationFailure?.name ?: "REFUSED")
                    checkNotNull(v).also {
                        check(it.window==id && it.pkg==pkg && !it.dialog && it.window162==null &&
                            !hands.transientStatusVisible && Guard60.safe(it))
                    }
                }
                // Wait for entry animation before binding the one-shot actuator.
                SystemClock.sleep(650)
                automation.waitForIdle(300,3000)
                stage("EMPTY")
                check(sample(1).getBoolean("empty"))
                val before=observe()
                val field=before.items.single { it.editable }
                report.putBoolean("native176",field.nativeSearch152)
                report.putBoolean("empty176",field.emptyEditor && field.editorText==null)
                val offered=Fields63.offer(before,field)
                report.putBoolean("offer176",offered)
                check(field.nativeSearch152 && field.searchField && field.emptyEditor && field.editorText==null &&
                    field.editorHint==Manual175Activity.HINT176 && offered)
                val move=Move60("set_text",field.id,Manual175Activity.QUERY176)
                automation.setOnAccessibilityEventListener { event ->
                    if(event.packageName?.toString()==pkg && event.windowId==id &&
                        event.eventType in setOf(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                            AccessibilityEvent.TYPE_VIEW_SCROLLED) &&
                        Guard60.boundary(event.eventType,event.contentChangeTypes))updates.incrementAndGet()
                    if(event.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                        event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)stopped.set(true)
                }
                stage("DISPATCH")
                report.putString("dispatch176","NOT_SENT")
                val receipt=main {
                    check(allowed() && armed.compareAndSet(false,true))
                    report.putString("dispatch176","UNKNOWN")
                    try { hands.dispatch(before,move) } finally { armed.set(false) }
                }
                report.putString("dispatch176",receipt.name)
                check(receipt==Dispatch60.ACCEPTED)
                stage("RECEIPT")
                automation.waitForIdle(250,3000)
                val proof=sample(2)
                report.putBoolean("received176",proof.getBoolean("received"))
                report.putInt("changes176",proof.getInt("changes",-1))
                check(proof.getBoolean("received") && proof.getInt("changes")==1)
                stage("READBACK")
                report.putInt("events182",updates.get())
                report.putInt("nativeRows182",root().findAccessibilityNodeInfosByText("Góry i doliny").size)
                val hit=root().findAccessibilityNodeInfosByText("Góry i doliny").single()
                report.putString("nativeParent182",generateSequence(hit) { it.parent }.take(5).joinToString {
                    "${it.className} rows=${it.collectionInfo?.rowCount} cell=${it.collectionItemInfo?.rowIndex}" +
                        " click=${it.isClickable}/${it.isLongClickable} enabled=${it.isEnabled} visible=${it.isVisibleToUser}"
                })
                val after=observe()
                val read=after.items.single { it.editable }
                // The native clear icon can shrink the editor after a write.
                // Report the production geometry predicate separately from receipt.
                report.putBoolean("applied176",Guard60.applied(before,after,move))
                check(Guard60.applied(before,after,move) &&
                    Guard60.sameObservationWindow(before,after) && read.nativeSearch152 && read.searchField &&
                    !read.emptyEditor && read.editorHint==field.editorHint && read.editorText==move.value &&
                    main { allowed() })
                stage("RESULT_LIST")
                // Replay the two Android snapshots through the client evidence checks.
                // This synthetic grant never enters Hands60 or the QA access policy.
                val offline=Grant61("org.example.guide","qa",2,"Przewodnik",Access61.NAV)
                val first=before.copy(pkg=offline.pkg)
                val next=after.copy(pkg=offline.pkg)
                val result=SearchResult152(first,move)
                report.putBoolean("advanced182",next.revision>first.revision)
                report.putString("roles182",next.items.joinToString { it.role+"."+it.id+"."+it.state.substringBefore(" ").takeIf { tag -> tag.startsWith("parent=") }.orEmpty() })
                report.putBoolean("applied182",result.applied176(offline,first,next,move))
                check(result.current(offline,next))
                check(!result.canCorrect176(offline,next,"Poszukaj w katalogu"))
                val offer=checkNotNull(result.offer(offline,next,next))
                val row=offer.items.single()
                check(row.text=="Góry i doliny" && result.citable(offline,next,row.id))
                check(Wire60.searchNodes176(offline,next,offer,result,::allowed).single().id==row.id)
                val current=observe().copy(pkg=offline.pkg)
                check(result.citable(offline,current,row.id) &&
                    ScreenReading60.capture(next,row.id)?.read(current)==row.text)
                report.putString("receipt182","CITED_SINGLE_ROW")
                stage("VERIFIED")
                return
            }
            val deadline=SystemClock.elapsedRealtime()+5000
            while(true) {
                check(main { live() })
                val counts=PublicWeb175Check.measure(root().also { check(it.windowId==id) },stopped,pkg)
                report.putAll(counts)
                if(counts.getInt("documents175")==1)break
                check(SystemClock.elapsedRealtime()<deadline)
                SystemClock.sleep(250)
            }
            check(!report.getBoolean("truncated175") && report.getInt("protected175")==0 &&
                report.getInt("webEditors175")==0 && report.getInt("nativeEditors175")==0)
            val events=AtomicInteger()
            val eventAt=java.util.concurrent.atomic.AtomicLong()
            val armed=AtomicBoolean()
            fun allowed()=live() && !stopped.get()
            val hands=Hands60(service,permitted={armed.get() && allowed()},browse106=true,
                publicNetwork157={true},webScroll175={true},window162={true}) { service.revision60+events.get() }
            fun observe():View60=main {
                check(allowed())
                val v=hands.observe(pkg)
                report.putString("hands175",if(v!=null)"OBSERVED" else hands.observationFailure?.name ?: "REFUSED")
                checkNotNull(v).also {
                    check(it.window==id && it.pkg==pkg && Window162.valid(it) && Guard60.safe(it))
                    report.putInt("items175",it.items.size)
                    report.putInt("scrollTargets175",it.items.count { item -> WebScroll175.target(it,item) })
                }
            }
            stage("BEFORE")
            val initial=sample(1)
            val y=initial.getInt("y",-1)
            val height=initial.getInt("height")
            report.putInt("beforeY175",y)
            report.putInt("height175",height)
            check(y==0 && height>0 && initial.getBoolean("down"))
            val before=observe()
            val area=before.items.single { WebScroll175.target(before,it) && "down" in it.ops }
            val move=Move60("down",area.id)
            check(WebScroll175.permits(before,move))
            automation.setOnAccessibilityEventListener { e ->
                if(e.windowId==id && e.packageName?.toString()==pkg &&
                    e.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED) {
                    eventAt.set(e.eventTime)
                    events.incrementAndGet()
                }
                if(e.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
                    e.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)stopped.set(true)
            }
            stage("DISPATCH")
            report.putString("dispatch175","NOT_SENT")
            val sentAt=SystemClock.uptimeMillis()
            val receipt=main {
                check(allowed() && armed.compareAndSet(false,true))
                report.putString("dispatch175","UNKNOWN")
                try { hands.dispatch(before,move) } finally { armed.set(false) }
            }
            report.putString("dispatch175",receipt.name)
            check(receipt==Dispatch60.ACCEPTED)
            stage("AFTER")
            SystemClock.sleep(600)
            automation.waitForIdle(250,3000)
            val measured=sample(2)
            val distance=measured.getInt("y",-1)-y
            report.putInt("deltaY175",distance)
            report.putInt("scrollEvents175",events.get())
            val after=observe()
            check(Guard60.sameObservationWindow(before,after) && before.items!=after.items &&
                measured.getInt("height")==height && distance>0 && root().windowId==id && main { allowed() })
            // The instrumentation package cannot itself be a production grant.
            // Apply the checker to both real snapshots under a synthetic grant.
            val grant=Grant61("org.example.guide","qa",2,"Atlas",Access61.NAV,network=true)
            val run=Browse106(grant,true,hybrid149=true,webScroll175={true})
            val seen=before.copy(pkg=grant.pkg)
            val fresh=after.copy(pkg=grant.pkg)
            report.putBoolean("start175",run.observe(seen))
            report.putBoolean("can175",Controller106.webHost175(grant,seen,move))
            report.putBoolean("page175",BrowsePage106.read(grant,seen,false,true)?.webOffer175(move)==true)
            report.putBoolean("admit175",run.accepted(seen,move,sentAt))
            if(events.get()>0)run.webEvent175(grant.pkg,id,fresh.revision,eventAt.get())
            report.putBoolean("checked175",run.observe(fresh))
            report.putBoolean("offer175",run.allows(fresh,move))
            report.putBoolean("eligible175",Controller106.networkPage(grant,seen,true))
            report.putBoolean("read175",BrowsePage106.read(grant,seen,false,true)!=null)
            report.putBoolean("reverse175",fresh.items.any { "up" in it.ops })
            report.putBoolean("advanced175",fresh.revision>seen.revision)
            report.putInt("verified175",run.verifiedMoves)
            check(after.items.any { WebScroll175.target(after,it) } && run.verifiedMoves==1 && run.allows(fresh,move))
            stage("CITATION")
            check(main { allowed() } && root().windowId==id)
            val quote=checkNotNull(newQuote(grant,seen,fresh,run.offer(fresh,fresh),checkNotNull(manual),report))
            check(Controller106.decision(grant,fresh,Move60("done",quote.id),run,edit=false)==Decision60.AUTO)
            val proof=checkNotNull(ScreenReading60.capture(fresh,quote.id))
            stage("WIRE")
            wire180(grant,fresh,run.offer(fresh,fresh),quote,report)
            stage("READBACK")
            val reread=observe()
            check(Guard60.sameObservationWindow(after,reread) && reread.items==after.items &&
                proof.read(reread.copy(pkg=grant.pkg))==quote.text &&
                root().windowId==id && main { allowed() })
            report.putBoolean("verifiedQuote176",true)
            stage("VERIFIED")
        } finally {
            content?.fill(0)
            try { automation.setOnAccessibilityEventListener(null) }
            finally { main { front.finishActivity(REQUEST); front.finish() } }
        }
    }
}
