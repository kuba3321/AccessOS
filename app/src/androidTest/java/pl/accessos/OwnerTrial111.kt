package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import java.io.File
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyStore
import java.security.MessageDigest
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** One fresh pairing on the disposable QA image. The launcher must check the
 * AVD identity and empty account list before staging these private files. */
internal class OwnerTrial111(private val host:Instrumentation, private val report:Bundle) {
    private val context=host.targetContext
    private var trace170=false
    private val origin=OwnerConsent106.ORIGIN
    private val trace174 get()=trace170 && origin=="https://oai-stageclose---mila-example.invalid"
    private val recipient=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val pin=context.filesDir.resolve("owner111.pin")
    private val input=context.filesDir.resolve("owner111.pcm")
    private val control=context.filesDir.resolve("owner111-nav.pcm")
    private val resumeFile=context.filesDir.resolve("owner111-resume.pcm")
    private var pauseProbe:Pause178?=null
    private val result=context.filesDir.resolve("owner111-result.pcm")
    private val goalFile=context.filesDir.resolve("owner166-goal.txt")
    private val readingFile=context.filesDir.resolve("owner166-result.txt")
    private var verifiedReading:String?=null
    private lateinit var automation:UiAutomation
    private lateinit var service:NavService
    private lateinit var grant:Grant61
    private val pending=AtomicReference<ShortArray?>()
    private val calls=AtomicInteger()
    private val sent=AtomicBoolean()
    private fun stage(id:String)=report.putString("stage111",id)
    private fun emptyVault()=!MilaVault.configured(context) &&
        context.getSharedPreferences("mila42",0).all.isEmpty() &&
        !KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias("pl.accessos.mila42")

    fun run(nav:Boolean,source:String,page:Boolean=false,correction129:Boolean=false,recovery134:Boolean=false,
            text166:Boolean=false,a4166:Boolean=false,voiceImage168:Boolean=false,pause178:Boolean=false) {
        stage("input")
        check(BuildConfig.BUILD_TYPE=="mobileQa" && BuildConfig.MILA_ORIGIN==origin &&
            !MilaEndpoint.provisionable && context.packageName=="pl.accessos.qa" &&
            Build.HARDWARE=="ranchu" && Build.VERSION.SDK_INT==36)
        var samples:ShortArray?=null
        try {
            trace170=source==ExternalApp109.TOUCH.key
            check(!trace170 || text166 && !a4166 && (origin.startsWith("https://oai-stageiv---") || trace174))
            check(!a4166 || text166)
            check(resumeFile.exists()==pause178 && (!pause178 || voiceImage168))
            check(!voiceImage168 || nav && !text166 && !page && !correction129 && !recovery134 &&
                !goalFile.exists() && !readingFile.exists())
            check(!text166 || !nav && !page && !correction129 && !recovery134 &&
                !input.exists() && !readingFile.exists())
            check(!page || !nav && source==ExternalApp109.HOURS.key)
            check(!recovery134 || page && !correction129)
            check(!correction129 || nav && !page && source==ExternalApp109.DEFENCE.key)
            check(context.dailyUnlocked() && !Handoff91.blocked && AccountManager.get(context).accounts.isEmpty())
            check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
            check(emptyVault())
            if(text166 || voiceImage168)check(!Registry61.anyMic(context))
            for(policy in listOf(Recipient70.standard,recipient))
                for(base in listOf("access48","pilot61","integrations50"))
                    for(suffix in listOf("","_unpaired90","_null"))
                        check(context.getSharedPreferences(policy.store(base)+suffix,0).all.isEmpty())
            check(!result.exists() && control.exists()==nav)
            val external=if(trace170)ExternalApp109.TOUCH else if(pause178)ExternalApp109.entries.single { it.key==source &&
                it in setOf(ExternalApp109.PERIOD,ExternalApp109.DEFENCE,ExternalApp109.HOURS) }
            else if(voiceImage168)ExternalApp109.entries.single { it.key==source &&
                it in setOf(ExternalApp109.HOURS,ExternalApp109.DEFENCE) }
            else if(text166)ExternalApp109.entries.single { it.key==source &&
                (it in setOf(ExternalApp109.STOIC,ExternalApp109.PERIOD,ExternalApp109.DEFENCE) ||
                    a4166 && it==ExternalApp109.HOURS) }
            else when(source) {
                "clock" -> null
                ExternalApp109.HOURS.key -> ExternalApp109.HOURS
                ExternalApp109.DEFENCE.key -> ExternalApp109.DEFENCE
                ExternalApp109.PLANETARIO.key -> ExternalApp109.PLANETARIO
                else -> error("Unsupported QA source")
            }
            val goal=if(text166)readGoal() else null
            if(!text166) {
                val pcm=readPcm(input)
                samples=pcm
                OwnerScribe106.prepare(pcm.copyOf(),longTurn=true).fill(0)
            }
            if(nav)pending.set(OwnerScribe106.prepare(readPcm(control),alreadyListening=voiceImage168))
            if(pause178)pauseProbe=Pause178(OwnerScribe106.prepare(readPcm(resumeFile)))
            stage("service")
            bind()
            report.putString("reason111","identity")
            grant=checkNotNull(Grant61.inspect(context,external?.pkg ?: "com.android.deskclock",Access61.READ))
            check(Owner106.eligible(grant) && !grant.network && !grant.assisted95 && !grant.autoTabs)
            if(external==null)check(grant.alias=="clock") else verifyExternal(external)
            if(correction129)check(grant.mode==Access61.READ)
            val inspected=grant
            val browse=page || pause178 || text166 && !trace170
            val tabs=page || (text166 || pause178) && external==ExternalApp109.HOURS
            val scopes=when {
                trace174 -> checkNotNull(Owner106.broad172(inspected)).scopes
                trace170 -> setOf(Owner106.Scope.IMAGE,Owner106.Scope.GESTURE)
                pause178 -> setOf(Owner106.Scope.BROWSE,Owner106.Scope.HYBRID149)
                voiceImage168 -> setOf(Owner106.Scope.HYBRID149)
                browse -> setOf(Owner106.Scope.BROWSE)
                else -> emptySet()
            }
            if(browse || trace170)grant=inspected.copy(mode=Access61.NAV,autoTabs=tabs)
            if(pause178)check(Owner106.broad172(inspected)?.mode==Access61.NAV)
            check(Owner106.compatible(grant,scopes,Owner106.gestureLab()) && Owner106.canStore157(scopes))
            report.remove("reason111")
            report.putString("source111",source)
            stage("pair")
            val ticket=pair()
            try {
                stage("grant")
                check(ticket.owner106 && ticket.access96==Access96.OWNER && ticket.identity90.current &&
                    ticket.origin==origin && !ticket.externalVoice)
                MilaVault.save(context,OwnerConsent106.withAudio(ticket,scribe=!text166))
                val profile=checkNotNull(MilaVault.read(context))
                main {
                    check(OwnerConsent106.current(context,profile) && profile.scribe!=text166 && !profile.externalVoice)
                    Apps60.set(context,true)
                    if(trace174) {
                        check(!profile.scribe && !Registry61.anyMic(context) && grant.pkg==ExternalApp109.TOUCH.pkg)
                        val shown=checkNotNull(Broad172.preview(context,profile))
                        check(!shown.enabled && !shown.future && !shown.gestures && shown.excluded.isEmpty() &&
                            inspected in shown.available && !Broad172.gestures174(context,profile,grant))
                        val omit=shown.available.map { it.pkg }.toSet()-grant.pkg
                        check(Broad172.save(context,profile,shown,false,omit,gestures=true))
                        val active=checkNotNull(Broad172.preview(context,profile))
                        check(active.enabled && !active.future && active.gestures &&
                            active.available.single()==inspected && active.excluded.map { it.pkg }.toSet()==omit &&
                            Broad172.gestures174(context,profile,grant) && Owner106.hybrid(context,profile,grant) &&
                            Owner106.browse(context,profile,grant) && !Owner106.gesture(context,profile,grant))
                    } else check(Owner106.change(context,profile,inspected,grant.mode,autoTabs=tabs,scopes=scopes))
                    check(Owner106.saved(context,grant)?.scopes==scopes)
                    if(trace170 && !trace174) {
                        val extra=scopes+Owner106.Scope.TITLED_GESTURE
                        check(Owner106.change(context,profile,grant,Access61.NAV,scopes=extra))
                        check(Owner106.saved(context,grant)?.scopes==extra && Owner106.titledGesture(context,profile,grant))
                    }
                    if(browse)check(Owner106.browse(context,profile,grant))
                    if(nav)check(Registry61.ownerMic(context,profile,true))
                    check(Registry61.ownerMic(context,profile)==nav && !Registry61.ownerOverlap(context,profile))
                    if(voiceImage168) {
                        check(!Owner106.voiceImage168(context,profile,grant) && !Registry61.microphone(context))
                        val extended=scopes+Owner106.Scope.VOICE_IMAGE168
                        check(Owner106.change(context,profile,grant,grant.mode,autoTabs=tabs,scopes=extended))
                        check(Owner106.saved(context,grant)?.scopes==extended && imageVoiceCurrent(profile))
                    }
                    check(Registry61.grants(context)==mapOf(grant.alias to grant))
                }
                try {
                    trial(profile,samples,nav,page,correction129,recovery134,goal,a4166,voiceImage168)
                } finally {
                    if(trace174)main {
                        check(Broad172.revoke(context,profile) && !Broad172.gestures174(context,profile,grant) &&
                            Registry61.grants(context).isEmpty())
                    }
                }
                stage("cleanup")
            } finally {
                disconnect(ticket)
            }
        } finally {
            samples?.fill(0)
            pending.getAndSet(null)?.fill(0)
            pauseProbe?.close()
            report.putInt("calls111",calls.get())
            if(!nav)report.putString("nav111","OFF")
            else if(sent.get() && !report.containsKey("nav111"))report.putString("nav111","SENT")
            val files=if(text166)listOf(pin,goalFile) else listOf(pin,input,control,resumeFile)
            check(files.map { !it.exists() || it.delete() }.all { it })
        }
        if(trace170) {
            check(report.getString("stroke170")=="OBSERVED")
            stage("complete")
            return
        }
        if(text166) {
            val reading=checkNotNull(verifiedReading)
            check(readingFile.createNewFile())
            try {
                check(inSandbox(readingFile))
                readingFile.writeText(reading,Charsets.UTF_8)
            } catch (problem:Throwable) {
                readingFile.delete()
                throw problem
            }
            report.putString("text166","VERIFIED")
        }
        stage("complete")
        if(page)report.putString("page111","VERIFIED")
        if(correction129)report.putString("correction129","VERIFIED")
        if(recovery134)report.putString("recovery134","VERIFIED")
        if(voiceImage168)report.putString("voiceImage168","VERIFIED")
        if(pause178)report.putString("pause178","VERIFIED")
        report.putString("owner111","PLAYED")
    }

    private fun isolatedSurface()=BuildConfig.BUILD_TYPE=="mobileQa" && Build.VERSION.SDK_INT>=34 &&
            Build.HARDWARE=="ranchu" && context.packageName=="pl.accessos.qa" &&
            context.dailyUnlocked() && AccountManager.get(context).accounts.isEmpty() && emptyVault() &&
            !Handoff91.blocked && !Registry61.anyMic(context) &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED &&
            Settings.Global.getInt(context.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0)==1 &&
            context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork==null

    // Synthetic bitmaps only. No app launch, pairing, recorder, network or file output.
    fun whole171() {
        check(isolatedSurface())
        val view=View60("org.example.poster",1,1L,1000,420,listOf(
            Item60("n01","","ImageView","",Box60(0,0,1000,420),emptyList())))
        val privateView=view.copy(items=listOf(view.items.single().copy(text="Kod weryfikacyjny")))
        check(Pixel63.whole171(privateView,read={ _,row -> row.fill(Color.WHITE) })==null)
        val verifier=WindowPrivacy157(context)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.BLACK
            textSize=64f
        }
        fun inspect(title:String,line:String,expected:Boolean) {
            check(isolatedSurface() && PrivacyText157.safe(title+"\n"+line)==expected)
            // The accessibility tree is identical. Only the pixels contain the words.
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            try {
                Canvas(bitmap).apply {
                    drawColor(Color.WHITE)
                    drawText(title,72f,154f,paint)
                    drawText(line,72f,292f,paint)
                }
                val original=raw171(bitmap)
                val frame=checkNotNull(Gesture115Checks.encode(view,bitmap,SystemClock.uptimeMillis(),
                    { !Handoff91.blocked }) { error("Unexpected frame refusal: ${it.name}") })
                try {
                    check(frame.rawStamp==original && raw171(bitmap)==original && frame.blocked63.isEmpty())
                    check(frame.intact() && Pixel63.valid(frame))
                    val result=CompletableFuture<Boolean>()
                    // A missing binding or timeout must not count as a secret rejection.
                    val checks=AtomicInteger()
                    val start=SystemClock.elapsedRealtime()
                    main {
                        verifier.inspect(frame,{
                            isolatedSurface().also { if(it)checks.incrementAndGet() }
                        }) { result.complete(it) }
                    }
                    val safe=result.get(Ocr105.TIMEOUT+1000L,TimeUnit.MILLISECONDS)
                    check(checks.get()>=2 && SystemClock.elapsedRealtime()-start<Ocr105.TIMEOUT && isolatedSurface())
                    check(safe==expected)
                } finally {
                    try { main { verifier.cancel() } } finally { frame.jpeg.fill(0) }
                }
            } finally { bitmap.eraseColor(0); bitmap.recycle() }
        }
        inspect("Szlak turystyczny","Zielona Góra",true)
        inspect("Kod weryfikacyjny","731952",false)
        // A persistent OCR failure must not pass as successful protection.
        inspect("Szlak turystyczny","Zielona Góra",true)
        report.putString("whole171","VERIFIED")
    }

    private fun raw171(bitmap:Bitmap)=Ground60.rawStamp(bitmap.width,bitmap.height) { y,row ->
        bitmap.getPixels(row,0,row.size,0,y,row.size,1)
    }

    // Same pinned, single-APK fixtures as Acceptance104. No trust in the
    // launcher label or an APK with a matching package name alone.
    /** An offline window check. No pairing, photos, microphone or UI actions in the target. */
    fun surface170(source:String,projection:Boolean,read173:Boolean=false,protected181:Boolean=false,recheck185:Boolean=false) {
        if(recheck185) {
            check(read173 && !projection && !protected181 && source==ExternalApp109.HOURS.key && isolatedSurface())
            OfflineOwnerFixture(context).checkUnpaired()
        }
        check(!protected181 || read173 && source==ExternalApp109.STOIC.key)
        check(isolatedSurface())
        check(!read173 || !projection && source in setOf(ExternalApp109.HOURS.key,ExternalApp109.STOIC.key))
        bind()
        val app=ExternalApp109.entries.single { it.key==source &&
            (it in setOf(ExternalApp109.STOIC,ExternalApp109.HOURS,ExternalApp109.DEFENCE) ||
                !projection && !read173 && it==ExternalApp109.PERIOD) }
        grant=checkNotNull(Grant61.inspect(context,app.pkg,Access61.READ))
        check(!grant.network)
        verifyExternal(app)
        val front=host.startActivitySync(Intent(context,MilaFrontActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("localOnly",true).putExtra("noMemory80",true))
        waitUntil(4000) { main { front.hasWindowFocus() } }
        val canceled=java.util.concurrent.atomic.AtomicBoolean()
        val panel=main { ControlPanel50(service) { canceled.set(true) } }
        try {
            main { check(panel.show()) }
            waitUntil(2400) {main { panel.ready }}
            main {
                check(isolatedSurface() && !canceled.get())
                val intent=checkNotNull(Apps60.launch(context.packageManager,app.pkg))
                check(intent.component?.packageName==app.pkg)
                service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                front.finish()
            }
            val start=SystemClock.elapsedRealtime()
            val guard=Hands60(service,permitted={false},browse106=true,window162={true}){service.revision60}
            var fresh=false
            for(at in listOf(365L,475L,670L,950L,1600L,3000L,4200L)) {
                SystemClock.sleep((start+at-SystemClock.elapsedRealtime()).coerceAtLeast(0))
                main {
                    check(isolatedSurface() && !canceled.get() && panel.ready)
                    val w=service.windows.singleOrNull { it.type==android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
                    val n=w?.getRoot(0)?.takeIf { it.packageName?.toString()==app.pkg }
                    fun rect(get:(android.graphics.Rect)->Unit)=android.graphics.Rect().also(get).toShortString()
                    if (w!=null && n!=null) {
                        report.putString("sizes$at",rect(w::getBoundsInScreen)+rect(n::getBoundsInScreen)+rect(n::getBoundsInWindow))
                        if(at<750)check(guard.sameSurface104(app.pkg,null,true))
                        val driver=Hands60(service,permitted={false},browse106=true,window162={true}){service.revision60}
                        val v=driver.observe(app.pkg)
                        if(at>=950 && (if(projection || read173)v else guard.observe(app.pkg))?.let{ImageGate104.public149(it,hybrid149=true)}==true)fresh=true
                        if(!read173 && at>=950 && v!=null) {
                            if(app==ExternalApp109.PERIOD && at==4200L) {
                                Passive178.observe(v) { decision -> report.putString("refusal178",decision) }
                                v.items.singleOrNull { it.vacant166 }?.let { field ->
                                    report.putString("barrier178","ops="+field.ops+" protected="+Disclosure62.restricted(v).size+
                                        " overlap="+v.items.filter { it!=field && !HandsPolicy60.clear(field.box,field.box,listOf(it.box)) }.map{it.role}+
                                        " group="+v.items.count { Controller106.visualControl149(it) }+
                                        " text="+PrivacyText157.safe(v.items.joinToString("\n"){it.text}))
                                }
                            }
                            report.putString("fields$at","vacant="+v.items.count { it.vacant166 }+
                                " editable="+v.items.count { it.editable }+" search="+v.items.count { it.nativeSearch152 }+
                                " label="+v.items.count{it.editorHint!=null}+" partial="+v.omitted161.size+
                                " full="+Mask62.whole171(v))
                            if(app!=ExternalApp109.PERIOD)report.putString("shape$at",v.items.take(18).joinToString("|"){
                                it.id+" "+it.role+" "+it.ops+" "+it.state.take(42)+" "+it.box
                            })
                            val nav=grant.copy(mode=Access61.NAV)
                            val page=BrowsePage106.read(nav,v)
                            report.putBoolean("scroll$at",page?.list?.let{page.scrollable(Move60("down",it.id))}==true)
                        }
                        report.putString("scope$at","view="+(v!=null)+" local="+(v?.window162!=null)+
                            " public="+(v?.let{ ImageGate104.public149(it,hybrid149=true) })+" denied="+driver.observationFailure)
                    }
                }
            }
            check(fresh)
            if(projection || read173) {
                // Isolated, pinned offline app. Never emit pixels, page text
                // or untrusted screenshot metadata.
                check(app==ExternalApp109.HOURS || read173 && app==ExternalApp109.STOIC)
                fun observed():View60 {
                    check(isolatedSurface() && panel.ready && !canceled.get())
                    return checkNotNull(Hands60(service,permitted={false},browse106=true,window162={true}){service.revision60}.observe(app.pkg)).also {
                        check(ImageGate104.public149(it,hybrid149=true) && Window162.valid(it))
                    }
                }
                val v=main { observed() }
                if(read173 && v.items.any { it.pager105 }) {
                    val viewer=grant.copy(mode=Access61.NAV,autoTabs=false)
                    val page=Browse106(viewer,true,hybrid149=true)
                    check(Controller106.observe(viewer,v,page,false,true))
                    check(page.offer(v,v).items.all { it.ops.isEmpty() })
                    check(v.items.any { page.allows(v,Move60("done",it.id)) })
                    val navigator=viewer.copy(autoTabs=true)
                    val allowed=Browse106(navigator,true,hybrid149=true)
                    check(Controller106.observe(navigator,v,allowed,false,true))
                    val target=allowed.offer(v,v).items.single { it.ops.isNotEmpty() }
                    check(target.role=="ViewPager" && target.ops.all { Wire60.nativeAction149(target,it,navigator,v) })
                    report.putString("pager178","READ_AND_OPT_IN")
                }
                val probe=WindowRead173(host,service,report,v,canceled::get) { observed()==v }
                if(recheck185) {
                    check(isolatedSurface() && !canceled.get() && panel.ready)
                    Recheck185(host,service,report).run(v,grant) { panel.ready && !canceled.get() }
                } else if(protected181)probe.verifyProtected181(grant)
                else if(read173)probe.verify(grant) else probe.capture { bitmap,_ ->
                    val original=raw171(bitmap)
                    val prepared=checkNotNull(Pixel63.whole171(v,read={y,row->
                        check(!canceled.get())
                        bitmap.getPixels(row,0,row.size,0,y,row.size,1)
                    }))
                    check(prepared.zones.isEmpty() && prepared.raw==original && raw171(bitmap)==original)
                    check(main { observed()==v })
                    val photo=Photo60(v,byteArrayOf(),"",SystemClock.uptimeMillis(),prepared.raw,prepared.zones)
                    check(Pixel63.valid(photo))
                    val visible=Pixel63.exposed(photo)
                    report.putInt("zones170",prepared.zones.size)
                    report.putString("projection170",v.items.filter { it.text.length>=8 }.joinToString("|"){
                        it.role+" "+it.text.length+" native="+(it in Disclosure62.exposed(v))+
                            " pixels="+Pixel63.clear(photo,it.box)+" available="+(it in visible)+" local="+Wire60.localLine170(grant,v,it)
                    })
                }
            }
            report.putString("surface170","VERIFIED")
        }finally { main { panel.close(); if(!front.isFinishing)front.finish() } }
    }

    private fun verifyExternal(source:ExternalApp109) {
        val pm=context.packageManager
        val info=pm.getPackageInfo(source.pkg,PackageManager.GET_PERMISSIONS)
        val app=checkNotNull(info.applicationInfo)
        check(grant.pkg==source.pkg && grant.version==source.version && grant.signer==source.signer &&
            info.longVersionCode==source.version && app.splitSourceDirs.isNullOrEmpty() &&
            app.targetSdkVersion==source.targetSdk)
        report.putString("reason111","digest")
        val sha=MessageDigest.getInstance("SHA-256")
        File(app.sourceDir).inputStream().buffered().use { file ->
            val buffer=ByteArray(16384)
            while(true) {
                val count=file.read(buffer)
                if(count<0)break
                sha.update(buffer,0,count)
            }
        }
        check(sha.digest().joinToString("") { "%02x".format(it) }==source.digest)
        report.putString("reason111","permissions")
        val permissions=info.requestedPermissions.orEmpty().toList()
        if(permissions!=source.permissions) {
            // Android can implicitly add notification permission for target < 33.
            check(source.targetSdk<33 && source.permissions.isEmpty() &&
                permissions==listOf(Manifest.permission.POST_NOTIFICATIONS))
            val flags=checkNotNull(info.requestedPermissionsFlags?.singleOrNull())
            check(flags and PackageInfo.REQUESTED_PERMISSION_IMPLICIT!=0 &&
                flags and PackageInfo.REQUESTED_PERMISSION_GRANTED==0)
        }
        check(pm.checkPermission(Manifest.permission.POST_NOTIFICATIONS,source.pkg)==PackageManager.PERMISSION_DENIED)
    }

    // Android may alias /data/user/0 and /data/data. Resolve the sandbox
    // itself once, while still disallowing a symlink for any input file.
    private fun inSandbox(file:File):Boolean {
        val root=context.dataDir.canonicalFile.resolve("files")
        return file.isFile && file.canonicalFile==root.resolve(file.name) &&
            android.system.OsConstants.S_ISREG(android.system.Os.lstat(file.path).st_mode)
    }

    private fun readGoal():String {
        check(inSandbox(goalFile) && goalFile.length() in 1L..2000L)
        val bytes=goalFile.readBytes()
        try {
            check(goalFile.delete() && bytes.size in 1..2000)
            val goal=bytes.decodeToString(throwOnInvalidSequence=true)
            // This is an operator-supplied synthetic utterance, not OCR text or an
            // inferred subtitle. Never apply the screen identifier detector to a request.
            check(goal.length in 1..500 && Values96.safeGoal(goal) && goal.any(Char::isLetter))
            check(OwnerProtocol106.public129(goal) && !VoicePrivacy96.secret(goal) && !Visual61.risky(goal))
            return goal
        } finally { bytes.fill(0) }
    }

    private fun readPcm(file:File):ShortArray {
        check(inSandbox(file) &&
            file.length() in 16_000L..480_000L && file.length()%2==0L)
        val bytes=file.readBytes()
        try {
            check(file.delete() && bytes.size in 16_000..480_000 && bytes.size%2==0)
            return ShortArray(bytes.size/2).also {
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it)
            }
        } finally { bytes.fill(0) }
    }

    private fun pair():MilaProfile {
        check(inSandbox(pin) && pin.length()==8L)
        val bytes=pin.readBytes()
        try {
            check(pin.delete() && bytes.size==8 && bytes.all { it.toInt() in 48..57 })
            return MilaClient(null) { check(it=="/v1/pair"); open(it) }
                .exchange(String(bytes,Charsets.US_ASCII),false,recipient,owner=true,owner106=true)
        } finally { bytes.fill(0) }
    }

    fun web170() {
        check(BuildConfig.BUILD_TYPE=="mobileQa" && Build.HARDWARE=="ranchu" &&
            context.packageName=="pl.accessos.qa" && !MilaVault.configured(context) &&
            AccountManager.get(context).accounts.isEmpty() && !Registry61.anyMic(context) &&
            Settings.Global.getInt(context.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0)==1)
        bind()
        WebWindow170Checks.run(host,report,service)
    }

    private fun bind() {
        automation=host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val resolver=context.contentResolver
        val key=Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val services=Settings.Secure.getString(resolver,key)
        check(Settings.Secure.getInt(resolver,Settings.Secure.ACCESSIBILITY_ENABLED,0)==1 &&
            services!=null && ':' !in services &&
            ComponentName.unflattenFromString(services)==ComponentName(context,NavService::class.java))
        // Instrumentation restarts the QA process. Rebind only the previously
        // enabled component, dropping the shell identity before any network I/O.
        if(main { NavService.current==null }) {
            automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
            try {
                check(Settings.Secure.getString(resolver,key)==services)
                check(Settings.Secure.putString(resolver,key,null))
                try { SystemClock.sleep(300) } finally {
                    check(Settings.Secure.getString(resolver,key)==null)
                    check(Settings.Secure.putString(resolver,key,services))
                    check(Settings.Secure.putInt(resolver,Settings.Secure.ACCESSIBILITY_ENABLED,1))
                }
            } finally { automation.dropShellPermissionIdentity() }
        }
        waitUntil(12_000) { main { NavService.current!=null } }
        service=main { checkNotNull(NavService.current).also { check(it.run60==null && it.handoff91==null) } }
    }

    private fun trial(profile:MilaProfile,pcm:ShortArray?,nav:Boolean,page:Boolean,correction129:Boolean,
                      recovery134:Boolean,goal:String?,a4166:Boolean,voiceImage168:Boolean) {
        stage(if(goal==null)"scribe" else "text")
        val front=host.startActivitySync(Intent(context,MilaFrontActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("localOnly",true).putExtra("noMemory80",true)) as MilaFrontActivity
        try {
            waitUntil(8_000) { main { front.hasWindowFocus() && Handoff91.audio.permit()!=null } }
            fun ready()=NavService.current===service && !front.isFinishing && !front.isDestroyed
            val question=goal ?: OwnerScribe106.transcribe(host,profile,checkNotNull(pcm)) {
                ready() && Registry61.current(context,grant)
            }
            stage("plan")
            report.putString("reason111","offer")
            val task=checkNotNull(Owner106.task(context,profile,question))
            try {
                check(task.offered==listOf("app_"+grant.alias,"control61"))
                val turn=OwnerVoice106(task,listOf("local")) { ready() && Owner106.current(context,profile,task) }
                try {
                    val frames=mutableListOf<MilaFrame>()
                    report.putString("reason111","route")
                    MilaClient(profile) { path ->
                        check(path=="/v2/agent" && calls.compareAndSet(0,1))
                        open(path)
                    }.apply { ownerValid105=turn::current }.plan(question,emptyList(),turn.voices,
                        task=task,turn71=turn.turn) { frames+=it }
                    if (voiceImage168) {
                        val kind=when (frames.firstOrNull()?.type) {
                            "navigate" -> "navigate"
                            "clarify" -> "clarify"
                            "text" -> "text"
                            null -> "empty"
                            else -> "other"
                        }
                        android.util.Log.i("MilaAndroid","qaRoute=$kind count="+frames.size+" current="+frames.all(turn::accepts))
                    }
                    check(frames.map { it.type }==listOf("navigate","done") && frames.all(turn::accepts))
                    val route=frames.first().value
                    check(route.substringBefore('|')==grant.alias)
                    val scope=Scope61.parse(route,task,mapOf(grant.alias to grant))
                    check((scope.planner?.remaining ?: 1)==1)
                    if(pauseProbe!=null)check(scope.planner==null && scope.control101!=null && scope.steps>=3)
                    check(turn.launch(grant.alias,scope,SystemClock.elapsedRealtime()))
                    if(correction129)check(task.readAvailable129 && scope.planner==null)
                    report.remove("reason111")
                    if(a4166 || trace170)check(scope.planner==null)
                    navigate(front,profile,task,scope,nav,page,correction129,recovery134,goal!=null,a4166,voiceImage168)
                } finally { turn.stop() }
            } finally { Owner106.finish(task); task.stopResults() }
        } finally { main { if(!front.isFinishing)front.finish() } }
    }

    private fun imageVoiceCurrent(profile:MilaProfile)=
        (if(pauseProbe==null)grant.mode==Access61.READ else grant.mode==Access61.NAV &&
            Owner106.browse(context,profile,grant) && !Broad172.active(context,profile,grant)) &&
        Registry61.ownerMic(context,profile) && !Registry61.ownerOverlap(context,profile) &&
        !Registry61.microphone(context) && Owner106.voiceImage168(context,profile,grant) &&
        Owner106.hybrid(context,profile,grant) && !Owner106.repeatImage155(context,profile,grant) &&
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED

    private enum class Phase178 {
        INPUT, FRAME1, PAUSE_PCM, PAUSE_SENT, PAUSE_AUDIO_STARTED,
        RESUME_PCM, RESUME_SENT, RESUME_AUDIO_STARTED, FRAME2, FRAME3, TRACE
    }

    // The playback probe only sees AudioTrack.play(). Control60 continues
    // after each successful acknowledgement, first by reopening the paused
    // recorder, then by acquiring a fresh frame after resume.
    private inner class Pause178(resume:ShortArray):QaResume178 {
        private val remaining=AtomicReference<ShortArray?>(resume)
        private val phase=AtomicReference(Phase178.INPUT)
        private var session:OwnerProtocol106.HybridSession?=null

        override fun invoke():ShortArray? {
            if(!phase.compareAndSet(Phase178.FRAME1,Phase178.PAUSE_PCM))return null
            return checkNotNull(pending.getAndSet(null)).also { sent.set(true) }
        }

        override fun resume178():ShortArray? {
            if(!phase.compareAndSet(Phase178.PAUSE_AUDIO_STARTED,Phase178.RESUME_PCM))return null
            return checkNotNull(remaining.getAndSet(null))
        }

        fun playbackStarted(text:String,pcm:ShortArray) {
            if(text=="Wstrzymałam zadanie." && pcm.any { it.toInt()!=0 })
                phase.compareAndSet(Phase178.PAUSE_SENT,Phase178.PAUSE_AUDIO_STARTED)
            if(text=="Wznawiam." && pcm.any { it.toInt()!=0 })
                phase.compareAndSet(Phase178.RESUME_SENT,Phase178.RESUME_AUDIO_STARTED)
        }

        // The real client already claimed the exact JPEG and sequence before
        // opening a connection. No payload, identifier or transcript is copied.
        @Synchronized fun connect(request:MilaClient,path:String):HttpsURLConnection {
            val n=calls.get()+1
            check(n in 2..6 && !request.read129 && !request.broad172)
            val before=phase.get()
            val next=if(n==3 || n==4) {
                check(!request.hybrid149 && request.hybridSession149==null)
                if(n==3) {
                    check(before==Phase178.PAUSE_PCM)
                    Phase178.PAUSE_SENT
                } else {
                    check(before==Phase178.RESUME_PCM)
                    Phase178.RESUME_SENT
                }
            } else {
                check(request.hybrid149)
                val current=checkNotNull(request.hybridSession149)
                val seq=if(n==2)1 else n-3
                if(seq==1)session=current
                check(session===current && current.current(seq))
                when(seq) {
                    1 -> Phase178.FRAME1.also { check(before==Phase178.INPUT) }
                    2 -> Phase178.FRAME2.also { check(before==Phase178.RESUME_AUDIO_STARTED) }
                    else -> Phase178.FRAME3.also { check(before==Phase178.FRAME2) }
                }
            }
            check(calls.compareAndSet(n-1,n))
            return open(path).also { check(phase.compareAndSet(before,next)) }
        }

        private val moves=listOf("down","up","click","left","right")
        private val first=(moves+"wait").map { "seq=1 image=true op=$it" }
        private val second=moves.map { "seq=2 image=true op=$it" }
        private val read2="seq=2 image=true op=done"
        private val read3="seq=3 image=true op=done"
        private val frame="qaFrame=true"
        private val claim="navAudio=claimed"
        private val dispatch="dispatch=accepted"
        private val end=listOf("read=stable","evidence=true","played=true return=true",
            "stopReason=RESULT_PLAYED","stopped")
        val markers=first+second+listOf(read2,read3,"question=ready",frame,claim,dispatch,
            "voice=pause","voice=resume","voice=status","voice=unclear","voice=correct",
            "voice=stop","voice=cancel","voice=reject","stopReason=OTHER",
            "evidence=false","played=false return=false","played=true return=false")+end

        fun verify(flow:List<String>) {
            val n=calls.get()
            check(n in 5..6 && phase.get()==(if(n==5)Phase178.FRAME2 else Phase178.FRAME3))
            // The first non-terminal reply can race the Scribe claim. Neither
            // ordering permits any dispatch before the explicit spoken resume.
            check(flow.take(2)==listOf("question=ready",frame))
            val race=flow.drop(2).take(2)
            check(claim in race && race.count { it in first }==1)
            check(flow.drop(4).take(4)==listOf("voice=pause",claim,"voice=resume",frame))
            val fresh=flow.drop(8)
            if(n==5)check(fresh==listOf(read2)+end)
            else check(fresh.isNotEmpty() && fresh.first() in second && fresh.drop(1)==listOf(dispatch,frame,read3)+end)
            phase.set(Phase178.TRACE)
        }

        fun close() {
            remaining.getAndSet(null)?.fill(0)
            report.putString("phase178",phase.get().name)
        }
    }

    private fun imageClient168(profile:MilaProfile,task:Task50,started:AtomicBoolean):MilaClient {
        lateinit var request:MilaClient
        request=MilaClient(profile) { path ->
            check(path=="/v2/agent" && Owner106.current(context,profile,task) && imageVoiceCurrent(profile))
            val pause=pauseProbe
            if(pause!=null)pause.connect(request,path)
            else if(request.hybrid149) {
                // The operator must accept the live panel first. Never delay the fresh JPEG for Scribe.
                if(calls.compareAndSet(1,2))open(path).also { check(started.compareAndSet(false,true)) }
                else {
                    // One fresh image after the first response was a passive wait.
                    check(started.get() && sent.get() && calls.compareAndSet(3,4))
                    open(path)
                }
            } else {
                check(started.get() && sent.get() && calls.compareAndSet(2,3))
                open(path)
            }
        }
        return request
    }

    private fun navigate(front:MilaFrontActivity,profile:MilaProfile,task:Task50,scope:Scope61,
                         nav:Boolean,page:Boolean,correction129:Boolean,recovery134:Boolean,text166:Boolean,a4166:Boolean,
                         voiceImage168:Boolean) {
        stage("navigate")
        report.putString("reason111","decision")
        val voice=(service.application as AccessApp).liveVoice
        val samples=ArrayDeque<Triple<String,ShortArray,Int>>()
        val maxSamples=1_500_000
        var buffered=0
        var spoken:String?=null
        var readings=0
        val correction=if(correction129)Correction129() else null
        val expectedCalls=when {
            recovery134 -> 5
            correction129 -> 4
            nav || page -> 3
            else -> 2
        }
        val proof=AtomicBoolean()
        val imageStarted=AtomicBoolean()
        val pause=pauseProbe
        val feed:(()->ShortArray?)?=if(!nav)null else pause ?: ({
            if(voiceImage168 && !imageStarted.get())null else pending.getAndSet(null)?.also { sent.set(true) }
        })
        val before=when {
            correction129 -> eventCount("voice=correct_played")
            nav -> eventCount("voice=status_played")
            page || text166 -> eventCount("dispatch=accepted")
            else -> 0
        }
        val consumed=if(correction129)eventCount("read129=consumed") else 0
        val dispatched=if(correction129)eventCount("dispatch=accepted") else 0
        val imageOrder=listOf("question=ready","voice=status_played","read=stable","evidence=true","played=true return=true")
        val imageDone="seq=1 image=true op=done"
        val imageWait="seq=1 image=true op=wait"
        val imageSecond="seq=2 image=true op=done"
        val imageEvents=pause?.markers ?: (imageOrder+imageDone+imageWait+imageSecond+"dispatch=accepted")
        val imageBefore=if(voiceImage168)events(imageEvents) else emptyList()
        val discarded=if(recovery134 || a4166)eventCount("repair=discarded_before_dispatch") else 0
        val observed=if(recovery134 || a4166)eventCount("repair=observed_new_root") else 0
        val proposed=AtomicReference<Pair<BrowsePage106,Move60>?>()
        val firstDecision=AtomicBoolean(true)
        val commandOpened=java.util.concurrent.CountDownLatch(1)
        var controller:Control60?=null
        val stroke=if(trace170)Stroke170(service,grant,profile,task,::events,trace174) {
            controller!=null && service.run60===controller
        } else null
        val text=if(!text166 || trace170)null else Text166(a4166,scope.planner!=null) {
            service.run60===controller && controller!=null && NavService.current===service &&
                Owner106.current(context,profile,task) && Owner106.browse(context,profile,grant) &&
                !profile.scribe && !profile.externalVoice && !Registry61.anyMic(context) && !Handoff91.blocked &&
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED
        }
        val checkedProposals=AtomicInteger()
        val recovery=if(!recovery134)null else Recovery134(automation,grant) {
            Owner106.current(context,profile,task) && Owner106.browse(context,profile,grant) &&
                service.run60===controller && controller!=null && !Handoff91.blocked
        }
        var observing=false
        try {
            main {
                check(!front.isFinishing && !front.isDestroyed && service.run60==null &&
                    voice.playbackProbe104==null && Owner106.current(context,profile,task))
                voice.playbackProbe104={ text,pcm,rate ->
                    pause?.playbackStarted(text,pcm)
                    // This trial needs the entire playback history to exclude the superseded citation.
                    if(correction129)check(pcm.size<=maxSamples-buffered)
                    // Bound retained audio, not the number of sentences in a label.
                    while(samples.isNotEmpty() && pcm.size>maxSamples-buffered) {
                        val old=samples.removeFirst().second
                        buffered-=old.size
                        old.fill(0)
                    }
                    if(pcm.size<=maxSamples) {
                        samples.addLast(Triple(text,pcm.copyOf(),rate))
                        buffered+=pcm.size
                    }
                }
                observing=true
                val run=Control60(service,task,profile,grant.alias,scope,false,null,null,
                    client={ active -> if(voiceImage168)imageClient168(active,task,imageStarted) else MilaClient(active) { path ->
                        // Only the explicit correction trial permits both a command and a second read.
                        check(path=="/v2/agent" && Owner106.current(context,profile,task))
                        val screen=firstDecision.compareAndSet(true,false)
                        if(correction!=null) {
                            val n=calls.incrementAndGet()
                            check(when(n) {
                                2 -> screen
                                3 -> !screen && sent.get()
                                4 -> !screen && correction.original.get()!=null
                                else -> false
                            })
                        }
                        if (nav && screen) {
                            // Controlled slow-source trial only. Do not let a fast read
                            // finish the task before the test utterance can be heard.
                            // Both the voice decision and the screen read stay live.
                            val started=SystemClock.elapsedRealtime()
                            // Wait for the second network call, not logs or a particular
                            // model response. No shell probes while reading the tree.
                            check(commandOpened.await(16,java.util.concurrent.TimeUnit.SECONDS) &&
                                Owner106.current(context,profile,task))
                            report.putLong("delay111",SystemClock.elapsedRealtime()-started)
                        } else if (nav) commandOpened.countDown()
                        if(stroke!=null) {
                            check(stroke.valid())
                            if(trace174)check(screen && calls.compareAndSet(1,2))
                            else check(calls.incrementAndGet() in 2..3)
                        } else if(text!=null) {
                            text.reserve()
                        } else if(recovery!=null) {
                            // Allow one screen request per checked proposal, including the discarded one.
                            val n=checkedProposals.get()
                            check(Owner106.browse(context,profile,grant) && n in 0..3 &&
                                calls.compareAndSet(n+1,n+2))
                        } else if(page) {
                            check(Owner106.browse(context,profile,grant) && (screen || proposed.get()!=null))
                            check(if(screen)calls.compareAndSet(1,2) else calls.compareAndSet(2,3))
                        } else if(!correction129)check(calls.incrementAndGet()<=expectedCalls)
                        open(path)
                    } }, playedReading={ readings++; spoken=it },
                    qaDecision104={ seq,view,move ->
                        check(!voiceImage168 && view.pkg==grant.pkg && !view.dialog && Guard60.safe(view))
                        if(stroke!=null) {
                            if(trace174)check(calls.get()==2)
                            stroke.proposal(seq,view,move)
                            return@Control60
                        }
                        if(text!=null) {
                            try { text.proposal(seq,view,move) } catch (problem:Exception) {
                                val line=problem.stackTrace.firstOrNull { it.fileName=="OwnerTrial111.kt" }?.lineNumber
                                android.util.Log.i("MilaAndroid","qa166=proposal_${line ?: 0}")
                                throw problem
                            }
                        } else if(correction!=null) {
                            check(Owner106.current(context,profile,task) && calls.get()==seq+2 &&
                                service.revision60==view.revision && Privacy91.windowAllowed(grant.pkg,view))
                            correction.record(seq,view,move)
                        } else if(page) {
                            check(Owner106.current(context,profile,task) && Owner106.browse(context,profile,grant) &&
                                service.revision60==view.revision && calls.get()==seq+1)
                            if(recovery!=null) {
                                check(seq in 1..4 && checkedProposals.get()==seq-1)
                                recovery.checkProposal(seq,view,move)
                                check(checkedProposals.compareAndSet(seq-1,seq))
                            } else checkPage(seq,view,move,proposed)
                        } else check(move.op in setOf("abort","done"))
                        if(move.op=="done") {
                            check(move==Move60("done",move.id) && ScreenReading60.capture(view,move.id)!=null)
                            proof.set(true)
                        }
                    }, qaPcm106=feed) { front.finish() }
                controller=run
                if(stroke!=null)run.qaStroke170=stroke::watch
                if (text!=null) run.qaScroll106={ event,revision ->
                    Scroll106.sample(event,revision)?.let { text.scroll.set(it) }
                }
                run.start(false,front)
            }
            waitUntil(minOf(scope.timeout+5_000L,85_000L)) { main { service.run60!==controller } }
            stage("proof")
            if(stroke!=null) {
                check(calls.get()==(if(trace174)2 else 3) && stroke.verified())
                report.putString("stroke170","OBSERVED")
                return
            }
            if(pause!=null) {
                report.putString("reason111","pause")
                val trace=events(imageEvents)
                check(sent.get() && readings==1 && main { service.run60==null } && imageVoiceCurrent(profile) &&
                    trace.take(imageBefore.size)==imageBefore)
                pause.verify(trace.drop(imageBefore.size))
                proof.set(true)
            } else if(nav) {
                if(correction129) {
                    report.putString("reason111","correction")
                    check(sent.get() && eventCount("voice=correct_played")==before+1 &&
                        eventCount("read129=consumed")==consumed+1 && eventCount("dispatch=accepted")==dispatched)
                } else {
                    report.putString("reason111","status")
                    check(sent.get() && eventCount("voice=status_played")==before+1)
                }
                report.putString("nav111","ANSWERED")
            }
            report.putString("reason111","decision")
            if(voiceImage168 && pause==null) {
                // The reply may race the status, but a fresh verified citation must follow its playback.
                val trace=events(imageEvents)
                val flow=trace.drop(imageBefore.size)
                check(imageStarted.get() && readings==1 && imageVoiceCurrent(profile) &&
                    trace.take(imageBefore.size)==imageBefore)
                val decisions=listOf(imageWait,imageDone,imageSecond)
                check(flow.filterNot { it in decisions }==imageOrder)
                check(when(calls.get()) {
                    3 -> flow.filter { it in decisions }==listOf(imageDone) && flow.indexOf(imageDone) in 1..2
                    4 -> flow.filter { it in decisions }==listOf(imageWait,imageSecond) &&
                        flow.indexOf(imageWait) in 1..2 && flow.indexOf(imageSecond)==3
                    else -> false
                })
                proof.set(true)
            }
            check((text!=null || voiceImage168 || calls.get()==expectedCalls) && proof.get())
            if(recovery!=null) {
                report.putString("reason111","recovery")
                check(checkedProposals.get()==4 && readings==1 && eventCount("dispatch=accepted")==before+2 &&
                    eventCount("repair=discarded_before_dispatch")==discarded+1 &&
                    eventCount("repair=observed_new_root")==observed+1)
            } else if(page)check(proposed.get()==null && eventCount("dispatch=accepted")==before+1)
            report.putString("reason111","reading")
            check(OwnerConsent106.current(context,profile))
            val speech=checkNotNull(spoken)
            val chunks=privateChunks(speech)
            if(correction!=null) {
                check(readings==1)
                correction.verify(chunks,main { samples.map { it.first } })
            }
            report.putString("reason111","playback")
            val heard=main { samples.toList().takeLast(chunks.size) }
            check(heard.isNotEmpty() && heard.map { it.first }==chunks)
            val rate=heard.map { it.third }.distinct().single()
            val count=heard.sumOf { it.second.size }
            check(rate in 8000..48000 && count in 1..maxSamples && heard.all { it.second.any { s -> s.toInt()!=0 } })
            if(recovery!=null) {
                report.putString("reason111","recovery")
                recovery.verify(speech)
                report.putString("reason111","playback")
            }
            if(text!=null) {
                report.putString("reason111","citation")
                check(readings==1 && !Registry61.anyMic(context) && Owner106.browse(context,profile,grant))
                if(a4166)check(eventCount("repair=discarded_before_dispatch")==discarded+1 &&
                    eventCount("repair=observed_new_root")==observed+1)
                verifiedReading=text.verify(speech,eventCount("dispatch=accepted")-before)
            }
            check(result.createNewFile())
            result.outputStream().buffered().use { out ->
                for(part in heard)for(sample in part.second) {
                    out.write(sample.toInt() and 255)
                    out.write((sample.toInt() ushr 8) and 255)
                }
            }
            report.putInt("rate111",rate)
            report.putInt("samples111",count)
            if(pause!=null)report.putString("nav111","ANSWERED")
            report.remove("reason111")
        } finally {
            proposed.set(null)
            main {
                if(observing)voice.playbackProbe104=null
                if(service.run60===controller)controller?.stop()
                samples.forEach { it.second.fill(0) }
                samples.clear()
            }
        }
    }

    // Observe real proposals and the subsequent public window. No fixture
    // supplies a route, a click target, an expected answer or a confirmation.
    private inner class Text166(private val a4:Boolean,private val planned:Boolean,
                                private val current:()->Boolean) {
        private var proposals=0
        private var moves=0
        private var first:List<Item60>?=null
        val scroll=AtomicReference<Scroll106.Sample?>()
        private var lastY:Int?=null
        private var bound=eventCount("scroll166=bound")
        private var previous:Pair<BrowsePage106,Move60>?=null
        private var citation:String?=null
        private var changed:View60?=null
        private var replaced=false
        private val path=ArrayDeque<List<Item60>>()

        @Synchronized fun reserve() {
            // Count the original plan as one of the eight allowed requests.
            check(current() && citation==null && proposals<7 && calls.compareAndSet(proposals+1,proposals+2))
        }

        @Synchronized fun proposal(seq:Int,v:View60,m:Move60) {
            check(seq==proposals+1 && seq in 1..7 && calls.get()==seq+1 && current() &&
                // This probe inspects what was proposed against the original offer.
                // Control60 revalidates the live view immediately before dispatch.
                grant.mode==Access61.NAV && !grant.network &&
                !grant.assisted95 && Privacy91.windowAllowed(grant.pkg,v) && m==Move60(m.op,m.id))
            val page=checkNotNull(BrowsePage106.read(grant,v))
            check(page.field==Browse106.Field.NONE || v.items.singleOrNull { it.editable }?.vacant166==true ||
                !a4 && page.field==Browse106.Field.SEARCH &&
                v.items.single { it.editable }.let { it.emptyEditor && it.editorText==null })
            if (seq==1)first=v.items
            changed?.takeUnless { replaced }?.let {
                check(Guard60.sameObservationWindow(it,v) && it.items==v.items)
                replaced=true
            }
            previous?.let { (before,move) ->
                check(Guard60.sameObservationWindow(before.view,v))
                if(move.op=="wait")check(before.outline==page.outline)
                else {
                    check(v.revision>before.view.revision && before.outline!=page.outline)
                    // Verify the exact before and after outlines independently.
                    // Controller logs only whether Android proved an offset.
                    check(when(move.op) {
                        "left","right" -> before.pageChangeError(move,page)==null
                        "up","down" -> {
                            val count=eventCount("scroll166=bound")
                            check(count in bound..bound+1)
                            val position=before.list?.role=="ScrollView" && count==bound+1
                            bound=count
                            val delta=if(position && before.passiveButtons170) {
                                val event=checkNotNull(scroll.getAndSet(null))
                                val list=checkNotNull(before.list)
                                val origin=if ("up" !in list.ops) 0 else checkNotNull(lastY)
                                check(event.window==v.window && event.pkg==v.pkg &&
                                    event.revision in (before.view.revision+1)..v.revision &&
                                    Window162.box(v,event.box)==list.box &&
                                    (event.y>origin)==(move.op=="down"))
                                lastY=event.y
                                kotlin.math.abs(event.y-origin)
                            } else null
                            before.shifted(move,page,positionKnown=position,distance170=delta)
                        }
                        "click" -> if(before.switches(move))before.switched(move,page)
                            else before.entered(move,page).also { if(it)path.addLast(before.outline) }
                        "back" -> path.removeLastOrNull()==page.outline
                        else -> false
                    })
                    moves++
                }
            }
            previous=null
            proposals=seq
            when(m.op) {
                "done" -> {
                    check(page.readable(m.id) && (!a4 || replaced))
                    val text=checkNotNull(ScreenReading60.capture(v,m.id)?.read(v))
                    val flat=text.replace('\n',' ').replace('\r',' ')
                    // Only local playback on a pinned offline fixture. Apply the label
                    // contract, not the policy for forwarding an image of an app.
                    check(!grant.network && text.isNotBlank() && OwnerProtocol106.readLabel129(flat) &&
                        !VoicePrivacy96.secret(text) && !VoicePrivacy96.secret(flat))
                    citation=text
                    return
                }
                "left","right" -> check(page.canTurn(m))
                "up","down" -> check(page.scrollable(m))
                "click" -> check(page.click(m.id)==Decision60.AUTO)
                "back" -> check(m.id.isEmpty() && path.isNotEmpty())
                "wait" -> check(m.id.isEmpty())
                "abort" -> return // let the controller report its own refusal, without proof
                else -> error("Unsupported QA proposal")
            }
            check(seq<7)
            if(a4 && moves>0 && changed==null && m.op in setOf("left","right","up","down")) {
                changed=disturb(page,v)
            } else previous=page to m
        }

        // A separate QA actor moves back once, only after verified autonomous progress. Its direction
        // and target come only from the public tree, never the model's answer.
        private fun disturb(before:BrowsePage106,v:View60):View60 {
            // The page projection masks hints. Recheck the original capture,
            // including the unused field, before any independent QA action.
            check(before.matches(v))
            check(path.isEmpty() && !planned && !v.dialog && v.omitted161.isEmpty() &&
                v.items.none { it.role.endsWith("WebView",true) || it.editable && !it.vacant166 })
            val forward=before.pager?.let { Move60("left",it.id).also { step -> check(before.canTurn(step)) } }
                ?: Move60("up",checkNotNull(before.list).id).also { check(before.scrollable(it)) }
            val actor=Hands60(service,permitted={ current() && service.revision60==v.revision &&
                Registry61.current(service,grant) },browse106=true) { service.revision60 }
            main {
                check(current() && service.revision60==v.revision && actor.observe(v.pkg)==v && !actor.handoffRequired)
                check(actor.dispatch(v,forward)==Dispatch60.ACCEPTED)
            }
            SystemClock.sleep(950)
            val observer=Hands60(service,permitted=current,browse106=true) { service.revision60 }
            fun observe()=main {
                check(current())
                checkNotNull(observer.observe(v.pkg)).also {
                    check(!observer.handoffRequired && it.revision>v.revision && Guard60.sameObservationWindow(v,it) &&
                        Privacy91.windowAllowed(grant.pkg,it) && Guard60.safe(it))
                }
            }
            val after=observe()
            SystemClock.sleep(210)
            check(observe()==after)
            fun fields(w:View60)=w.items.filter { it.editable }.map { it.copy(id="") }
            check(fields(v)==fields(after))
            val fresh=checkNotNull(BrowsePage106.read(grant,after))
            check(if(before.pager!=null)before.pageChangeError(forward,fresh)==null
                else before.shifted(forward,fresh,positionKnown=false) ||
                    after.items==first && before.list?.id==fresh.list?.id &&
                    fresh.list?.ops==listOf("down") && before.list?.ops?.contains("up")==true)
            return after
        }

        @Synchronized fun verify(speech:String,dispatches:Int):String {
            val result=checkNotNull(citation)
            check(calls.get()==proposals+1 && previous==null && moves==dispatches && replaced==a4)
            check(speech==result || planned && speech.endsWith(" "+result))
            report.putInt("moves166",moves)
            report.putString("read166",when {
                moves>0 -> "AFTER_MOVE"
                replaced -> "AFTER_CHANGE"
                else -> "INITIAL"
            })
            if(a4)report.putString("a4166","VERIFIED")
            return result
        }
    }

    // Independent citations from the actual proposals. No answer, node ID or
    // utterance is supplied to the controller or written to instrumentation.
    private class Correction129 {
        val original=AtomicReference<Pair<View60,Move60>?>()
        private val corrected=AtomicReference<String?>()

        fun record(seq:Int,view:View60,move:Move60) {
            check(move==Move60("done",move.id))
            val text=checkNotNull(ScreenReading60.capture(view,move.id)?.read(view))
            if(seq==1) {
                check(original.compareAndSet(null,view to move))
                return
            }
            val (first,old)=checkNotNull(original.get())
            check(seq==2 && old.id!=move.id && Guard60.sameObservationWindow(first,view) &&
                first.items==view.items)
            check(corrected.compareAndSet(null,text))
        }

        fun verify(chunks:List<String>,played:List<String>) {
            val (view,old)=checkNotNull(original.get())
            val first=privateChunks(checkNotNull(ScreenReading60.capture(view,old.id)?.read(view)))
            val last=privateChunks(checkNotNull(corrected.get()))
            check(first.isNotEmpty() && last.isNotEmpty() && chunks==last)
            check(played.none { clip -> first.any { it in clip } })
        }
    }

    // The QA callback runs before dispatch. Control60 owns the live Browse106
    // session, native event checks and post-action observation. Independently
    // require the new page's structure before accepting a terminal citation.
    private fun checkPage(seq:Int,view:View60,move:Move60,
                          proposed:AtomicReference<Pair<BrowsePage106,Move60>?>) {
        check(grant.pkg==ExternalApp109.HOURS.pkg && !grant.network && !grant.assisted95 &&
            grant.mode==Access61.NAV && grant.autoTabs && Privacy91.windowAllowed(grant.pkg,view))
        val page=checkNotNull(BrowsePage106.read(grant,view))
        val root=checkNotNull(page.pager)
        if(seq==1) {
            check(move.op in setOf("left","right") && move==Move60(move.op,root.id) &&
                root.pager105 && root.role=="ViewPager" && page.canTurn(move))
            check(proposed.compareAndSet(null,page to move))
            return
        }
        check(seq==2 && move==Move60("done",move.id))
        val (before,turn)=checkNotNull(proposed.getAndSet(null))
        check(Guard60.sameObservationWindow(before.view,view) && view.revision>before.view.revision &&
            before.pageChangeError(turn,page)==null)
        val cited=page.visible.single { it.id==move.id }
        check(cited.pager105 && cited!=root && page.readable(cited.id) && "disabled" !in cited.state.split(' ') &&
            Ground60.safeLabel(cited.text) && !VoicePrivacy96.secret(cited.text))
        val key=ScreenIndex105.labelKey(cited.text)
        check(key.isNotBlank() && before.visible.none { ScreenIndex105.labelKey(it.text)==key })
    }

    // Keep only fixed controller events, never the utterance or a proposal.
    private fun eventCount(event:String)=events(listOf(event)).size
    private fun events(allowed:List<String>)=automation.executeShellCommand(
        "logcat -d --pid="+Process.myPid()+" -s -v raw MilaAndroid:I"
    ).let { fd ->
        ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().useLines { lines ->
            val watchStops="stopReason=OTHER" in allowed
            lines.mapNotNull { line ->
                when {
                    line in allowed -> line
                    watchStops && line.startsWith("stopReason=") -> "stopReason=OTHER"
                    else -> null
                }
            }.toList()
        }
    }

    private fun open(path:String)=(URL(origin+path).openConnection() as HttpsURLConnection).apply {
        instanceFollowRedirects=false
        useCaches=false
    }

    private fun disconnect(ticket:MilaProfile) {
        try {
            val revoked=runCatching { status(ticket,true) }.getOrDefault(-1)
            report.putInt("revoked111",revoked)
            val denied=runCatching { status(ticket,false) }.getOrDefault(-1)
            report.putInt("denied111",denied)
            check(revoked==204 && denied==401)
        } finally {
            MilaVault.clear(context)
            check(emptyVault() && Registry61.grants(context).isEmpty())
            report.putBoolean("cleared111",true)
        }
    }

    private fun status(ticket:MilaProfile,revoke:Boolean)=open(if(revoke)"/v1/disconnect" else "/v1/voices").run {
        try {
            connectTimeout=5000
            readTimeout=5000
            setRequestProperty("Authorization","Bearer "+ticket.bearer)
            if(revoke) {
                setRequestProperty("X-Mila-Recipient",recipient.wire)
                requestMethod="POST"
                doOutput=true
                setFixedLengthStreamingMode(0)
                outputStream.close()
            } else OwnerProtocol106.headers(recipient).forEach { (name,value) -> setRequestProperty(name,value) }
            responseCode
        } finally { disconnect() }
    }

    private fun <T> main(action:()->T):T {
        var result:Result<T>?=null
        host.runOnMainSync { result=runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }

    private fun waitUntil(timeout:Long,ready:()->Boolean) {
        val deadline=SystemClock.elapsedRealtime()+timeout
        while(SystemClock.elapsedRealtime()<deadline) {
            if(ready())return
            SystemClock.sleep(60)
        }
        error("Probe deadline")
    }
}
