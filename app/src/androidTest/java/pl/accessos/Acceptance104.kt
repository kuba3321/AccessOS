package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection

/** Disposable QA only. No UI coordinates, canned questions, plans or expected answers. */
internal class Acceptance104(private val host: Instrumentation, private val report: Bundle) {
    private val context get() = host.targetContext
    private val prefs get() = MilaVault.permissions(context, "pilot61")
    private val marker get() = context.filesDir.resolve("acceptance104.owner")
    private val input get() = context.filesDir.resolve("acceptance104.txt")
    private val result get() = context.filesDir.resolve("acceptance104.json")
    private val pin get() = context.filesDir.resolve("one.pin")
    private val origin = "https://oai-runtime103---mila-example.invalid"
    private val recipient = Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val clock = "com.android.deskclock"
    private val publicList = "com.sidhant.periodictable"
    private var ownerTrial = false
    private var combined = false
    private var listTrial = false
    private var ocr106 = false
    private var explore106 = false
    private val local106 get() = ocr106 || explore106
    private val pkg get() = if (ocr106) "pl.test.atlas" else if (listTrial) publicList else clock
    private lateinit var service: NavService
    private lateinit var grant: Grant61
    private lateinit var grants: List<Grant61>
    private lateinit var automation: UiAutomation
    private fun stage(value: String) = report.putString("stage104", value)

    fun run(command: String, gesture115: Boolean = false, frame116: ExternalApp109? = null, trace132:Boolean=false,
            hold174:Boolean=false) {
        stage("isolation")
        val atlas = command == "atlas107_inspect"
        check(!gesture115 || atlas)
        check(!trace132 || !gesture115 && frame116==ExternalApp109.TOUCH)
        check(!hold174 || !trace132 && !gesture115 && frame116==ExternalApp109.TOUCH)
        val external = ExternalApp109.entries.singleOrNull {
            command == it.key + "_inspect" || command == it.key + "_tab" || command == it.key + "_page"
        }
        if(external in Frame116.frameOnly)check(frame116==external)
        if (frame116 != null) {
            check(!gesture115 && frame116 in Frame116.apps && external == frame116 && command == frame116.key+"_inspect")
            check(Frame116.isolated(context,frame116))
        }
        val page = external != null && command.endsWith("_page")
        val localWindow = atlas || external != null
        combined = command.startsWith("combined105_")
        ownerTrial = command.startsWith("owner105_")
        ocr106 = atlas || command.startsWith("ocr106_")
        explore106 = command.startsWith("explore106_")
        listTrial = ownerTrial || combined || explore106 || command.startsWith("public105_")
        val mode = if(command=="ocr106_local" || external!=null) "inspect" else if (listTrial || local106) command.substringAfter('_') else command
        if(local106) check(mode in setOf("prepare","inspect","cleanup") || explore106 && mode=="read")
        check(mode in setOf("prepare", "cleanup", "read", "inspect") || mode == "intervene" && !listTrial)
        check(BuildConfig.BUILD_TYPE == "mobileQa" && BuildConfig.MILA_ORIGIN == (if(hold174)OwnerConsent106.ORIGIN else origin) &&
            !MilaEndpoint.provisionable && context.packageName == "pl.accessos.qa" &&
            Build.HARDWARE == "ranchu" && Build.VERSION.SDK_INT == 36 && context.dailyUnlocked())
        check(AccountManager.get(context).accounts.isEmpty() &&
            MilaVault.configured(context)==(!atlas && (ownerTrial || local106) && mode!="prepare"))
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED)
        if (localWindow) {
            check(AtlasWindow107.isolated(context) && !marker.exists() && !pin.exists() && !input.exists() &&
                !result.exists() && !context.filesDir.resolve("acceptance104.pcm").exists())
            for (base in listOf("access48","pilot61","integrations50")) {
                check(MilaVault.permissions(context,base).all.isEmpty())
                check(context.getSharedPreferences(MilaVault.recipient(context).store(base),0).all.isEmpty())
            }
        }
        if (listTrial) verifyPublicBuild()
        automation = host.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        stage("service")
        val resolver = context.contentResolver
        val services = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        check(Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1 &&
            services != null && ':' !in services &&
            ComponentName.unflattenFromString(services) == ComponentName(context, NavService::class.java))
        // am instrument kills the process hosting our pre-authorised service.
        // Rebind only that same component on this empty QA image, never on a user device.
        if (main { NavService.current == null }) {
            stage("rebind")
            automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
            try {
                val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                check(Settings.Secure.getString(resolver, key) == services)
                check(Settings.Secure.putString(resolver, key, null))
                try {
                    SystemClock.sleep(300)
                } finally {
                    check(Settings.Secure.getString(resolver, key) == null)
                    check(Settings.Secure.putString(resolver, key, services))
                    check(Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1))
                }
            } finally { automation.dropShellPermissionIdentity() }
        }
        waitUntil(12_000) { main { NavService.current != null } }
        stage("grant")
        service = checkNotNull(NavService.current)
        grants = (if (combined) listOf(publicList, clock) else listOf(external?.pkg ?: pkg)).map { packageName ->
            if (external != null) stage("external109_inspect")
            val inspected = checkNotNull(Grant61.inspect(context, packageName,
                if(ocr106 || frame116 != null && !hold174) Access61.VISUAL else Access61.NAV))
            check(!inspected.network && !inspected.assisted95 && !inspected.autoTabs)
            if (packageName == publicList) {
                check(inspected.version == 63L && inspected.signer ==
                    "abb529908b88a2315961de2ddad1d803efd755a60add14306592365a7f0c65f4")
            }
            if (ocr106) {
                val info=context.packageManager.getPackageInfo(inspected.pkg,PackageManager.GET_PERMISSIONS)
                check(inspected.version==1L && info.requestedPermissions.isNullOrEmpty() &&
                    info.applicationInfo?.splitSourceDirs.isNullOrEmpty() && inspected.signer==
                    "28e3c658a5615cc7ae3b6cb877f099a304bab613d164d21dd3e38edb0c4b3545")
                if (atlas) verifyApk(checkNotNull(info.applicationInfo),
                    "e67c77bbe44ca6f3fd25f9f930db726740e7adbf5e02998bec016fe8956d4748")
            }
            if (external != null) {
                stage("external109_identity")
                val info = context.packageManager.getPackageInfo(inspected.pkg,PackageManager.GET_PERMISSIONS)
                val app = checkNotNull(info.applicationInfo)
                check(inspected.version == external.version && inspected.signer == external.signer &&
                    app.splitSourceDirs.isNullOrEmpty() && app.targetSdkVersion == external.targetSdk)
                stage("external109_digest")
                verifyApk(app,external.digest)
                stage("external109_permissions")
                val permissions = info.requestedPermissions.orEmpty().toList()
                if (permissions != external.permissions) {
                    // Android may add this single permission to an older target.
                    // Require both implicit provenance and an actual denial.
                    check(external.targetSdk < 33 && external.permissions.isEmpty() &&
                        permissions == listOf(Manifest.permission.POST_NOTIFICATIONS))
                    stage("external109_implicit")
                    val flag = checkNotNull(info.requestedPermissionsFlags?.singleOrNull())
                    check(flag and PackageInfo.REQUESTED_PERMISSION_IMPLICIT != 0 &&
                        flag and PackageInfo.REQUESTED_PERMISSION_GRANTED == 0)
                    stage("external109_denied")
                    check(context.packageManager.checkPermission(Manifest.permission.POST_NOTIFICATIONS,
                        external.pkg) == PackageManager.PERMISSION_DENIED)
                    report.putBoolean("implicitDenied109",true)
                }
            }
            inspected.copy(autoTabs=explore106 || page || external != null && command.endsWith("_tab"))
        }
        grant = grants.first()
        if (localWindow) {
            // A single, pre-opened QA surface. No task, server profile, ticket or provider.
            stage(if (atlas) "atlas107_grant" else "external109_grant")
            main {
                check(service.run60 == null && service.run50 == null && service.handoff91 == null &&
                    !Handoff91.blocked && AtlasWindow107.isolated(context))
                prepare()
            }
            fun ready() = owned() && stopAvailable() && !pin.exists()
            val status = try {
                if (frame116 != null) {
                    AtlasWindow107(host,service,automation,report,grant).run(::ready,frame116=frame116,trace132=trace132,hold174=hold174)
                    if(hold174)"HOLD_MARK_RELEASED" else if(trace132)"TRACE_OBSERVED" else "FRAME_MASKED"
                } else if (external != null) {
                    ExternalWindow109(host,service,automation,report,grant).run(::ready,page)
                } else if (gesture115) {
                    AtlasWindow107(host,service,automation,report,grant).run(::ready,gesture115=true)
                    "GESTURE_CONFIRMED"
                } else {
                    AtlasWindow107(host,service,automation,report,grant).run(::ready)
                    "ATLAS_CONFIRMED"
                }
            } finally {
                main {
                    cleanup()
                    check(!Registry61.enabled(context) && !Registry61.current(context,grant))
                }
                report.putString(if (atlas) "grant107" else "grant109","REMOVED")
            }
            report.putString("result104",status)
            return
        }
        val ticketScope = if(ownerTrial) Access96.OWNER else Access96.DEV
        if(ownerTrial || local106) {
            check(grants.size==1 && (local106 || Owner105.eligible(grant) && !grant.autoTabs))
            if(mode=="prepare"){
                stage("pair")
                check(!marker.exists() && !input.exists() && !result.exists() &&
                    context.getSharedPreferences("mila42",0).all.isEmpty())
                for(base in listOf("access48","pilot61","integrations50")){
                    check(MilaVault.permissions(context,base).all.isEmpty())
                    check(context.getSharedPreferences(MilaVault.recipient(context).store(base),0).all.isEmpty())
                }
                check(pin.isFile && pin.length() in 8..10)
                val code=try{pin.readText().trim()}finally{check(pin.delete())}
                val ticket=MilaClient(null){check(it=="/v1/pair");open(it)}.exchange(code,false,recipient,owner=ownerTrial)
                try{
                    check(ticket.access96==ticketScope && ticket.identity90.current && ticket.origin==origin)
                    val current = if(!explore106) ticket else {
                        check(ticket.selectiveContext && ticket.supports81 && ticket.offers103 && !ticket.integrations100)
                        MilaProfile(ticket.origin,ticket.bearer,false,false,ticket.processor,
                            orchestration71=true,supports81=ticket.supports81,paths82=ticket.paths82,
                            identityServer90=ticket.identityServer90,identity90=ticket.identity90,
                            context93=ticket.context93,access96=ticket.access96,offers103=ticket.offers103)
                    }
                    MilaVault.save(context,current)
                }catch(e:Exception){
                    sessionStatus(ticket,true)
                    throw e
                }
            }
            val saved=checkNotNull(MilaVault.read(context))
            check(saved.access96==ticketScope && saved.processor.wire==recipient.wire && saved.origin==origin &&
                !saved.scribe && (saved.orchestration71 == explore106 || mode=="cleanup") && !saved.externalVoice &&
                saved.identityServer90 && saved.identity90.current)
            if(ownerTrial) check(!saved.supports81 && !saved.offers103)
            if(ownerTrial && (mode=="read" || mode=="prepare")){
                stage("catalog")
                check(MilaClient(saved){check(it=="/v1/voices");open(it)}.voices()==listOf("local"))
                report.putString("owner104",if(mode=="read")"REOPENED" else "SEALED")
            }
        }
        stage("registry")
        main {
            check(service.run60 == null && service.handoff91 == null && !Handoff91.blocked)
            when (mode) {
                "prepare" -> prepare()
                "cleanup" -> cleanup()
                else -> check(owned())
            }
        }
        if((ownerTrial || local106) && mode=="cleanup"){
            val profile=checkNotNull(MilaVault.read(context))
            check(profile.access96==ticketScope && profile.origin==origin)
            val status=sessionStatus(profile,true)
            check(status==401 || status==204)
            check(sessionStatus(profile,false)==401)
            MilaVault.clear(context)
            check(!MilaVault.configured(context))
            report.putInt(if(ownerTrial)"ownerRevoked" else "devRevoked",status)
            report.putInt("revokedDenied",401)
            report.putString("profile106","CLEARED")
        }
        if (mode == "prepare" || mode == "cleanup") {
            report.putString("result104", if (mode == "prepare") "READY" else "REMOVED")
            return
        }
        if (mode == "inspect") {
            // Local observation only. No provider, image, titles or actions.
            check(!pin.exists() && owned())
            val profile = if(ownerTrial || local106) checkNotNull(MilaVault.read(context)) else MilaProfile(origin, "A".repeat(43), false, processor = recipient,
                identityServer90=true, access96=Access96.DEV)
            val task=Task50("Kontrola lokalnej obserwacji.",Apps60.grants(context,profile.access96)).apply {
                supports70=true
                if(ownerTrial)applications95=mapOf(grant.alias to Offer95(grant, Registry61.namespace82(context,grant)))
                else acceptControl101(SystemClock.elapsedRealtime())
            }
            val scope=Scope61.parse(grant.alias,task,mapOf(grant.alias to grant))
            val front=host.startActivitySync(Intent(context, MilaFrontActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("localOnly",true).putExtra("noMemory80",true)) as MilaFrontActivity
            val driver=Hands60(service, permitted={false}){service.revision60}
            val attempted=java.util.concurrent.atomic.AtomicBoolean()
            val hold=java.util.concurrent.CountDownLatch(1)
            lateinit var controller:Control60
            try {
                main {
                    controller=Control60(service,task,profile,grant.alias,scope,false,null,null,
                        client={ active -> MilaClient(active) {
                            attempted.set(true)
                            if(local106) hold.await(scope.timeout,java.util.concurrent.TimeUnit.MILLISECONDS)
                            throw java.io.IOException()
                        } }){ front.finish() }
                    controller.start(false,front)
                }
                waitUntil(12_000){attempted.get() || main {service.run60==null}}
                stage("inspect")
                if(local106) {
                    check(attempted.get() && main { service.run60===controller && owned() && stopAvailable() })
                    if(ocr106) OcrWindow106.run(host,report,service,grant,localOnly=command=="ocr106_local")
                    else ExploreWindow106(host,report).run(service,grant,profile,controller,::owned,::stopAvailable) { controller.qaScroll106=it }
                    check(main { service.run60===controller && owned() && stopAvailable() })
                    return
                }
                main {
                    if(service.run60==null || !stopAvailable() || !owned() || !context.dailyUnlocked()){
                        report.putString("result104","UNAVAILABLE")
                        return@main
                    }
                    val view=driver.observe(pkg)
                    report.putString("result104",driver.observationFailure?.name ?: if(view!=null)"VISIBLE" else "UNAVAILABLE")
                    if (view!=null && Guard60.safe(view)) {
                        val nodes=Disclosure62.exposed(view)
                        if (listTrial) {
                            ExploreWindow106.inspect(report,view,grant)
                            val page = page105(view)
                            report.putInt("listRows104", page?.labels?.size ?: 0)
                            report.putBoolean("listDown104", page != null && nodes.any {
                                it.role == "ScrollView" && Guard60.classify(it, "down", grant, view) == Decision60.AUTO
                            })
                            report.putInt("listStable104", if (page == null) 0 else {
                                val fresh = driver.observe(pkg)
                                nodes.count { it.text in page.labels &&
                                    ScreenReading60.capture(view, it.id)?.read(fresh) != null }
                            })
                        }
                        report.putInt("checked104",nodes.count{it.role=="Switch"})
                        report.putBoolean("selected104",Navigation61.selected(view)!=null)
                        report.putBoolean("dialog104",view.dialog)
                        report.putInt("linked104",nodes.count { node -> node.role=="Switch" &&
                            Navigation61.display104(view,node)!=null })
                        report.putInt("rows104",nodes.count { node -> node.role=="Switch" &&
                            Navigation61.display104(view,node)?.cited?.any{it.role=="TextView"}==true &&
                            ScreenReading60.capture(view,node.id)?.read(view)!=null })
                    }
                }
            } finally {
                try { main { service.run60?.stop(); if(!front.isFinishing)front.finish() } }
                finally { hold.countDown() }
            }
            return
        }
        stage("source")
        check(!result.exists() && (if(ownerTrial || explore106)!pin.exists() else pin.isFile && pin.length() in 8..10) && input.isFile && input.length() in 1..2000)
        val question = try { input.readBytes().decodeToString(throwOnInvalidSequence = true) }
            finally { check(input.delete()) }
        check(question.isNotBlank() && question.length <= 500 && question.none(Char::isISOControl) &&
            !VoicePrivacy96.secret(question) && !Guard60.privateText(question))
        if(explore106) {
            val profile=checkNotNull(MilaVault.read(context))
            check(profile.access96==Access96.DEV && profile.identity90.current && profile.selectiveContext &&
                profile.orchestration71 && profile.supports81 && profile.offers103 && owned())
            val plans = AtomicInteger()
            ExploreWindow106(host,report) { controller,observe -> controller.qaDiscovery106=observe }
                .visit(service,grant,profile,question,::owned,::stopAvailable,captureAudio106=true) { task ->
                    val frames=mutableListOf<MilaFrame>()
                    MilaClient(profile) { path ->
                        check(path=="/v2/agent" && plans.incrementAndGet()==1 && owned() && profile.identity90.current)
                        open(path)
                    }.plan(task.goal,emptyList(),listOf("local"),task=task,turn71=Turn71()) { frames += it }
                    frames
                }
            return
        }
        if(ownerTrial){
            val profile=checkNotNull(MilaVault.read(context))
            try {
                check(profile.access96==Access96.OWNER && owned() && profile.identity90.current)
                execute(question,profile,false)
            }finally{
                try { main { service.run60?.stop() } } finally {
                    val status=sessionStatus(profile,true)
                    report.putInt("ownerRevoked",status)
                    check(status==204)
                    val denied=sessionStatus(profile,false)
                    report.putInt("revokedDenied",denied)
                    check(denied==401)
                }
            }
            return
        }
        val code = try { pin.readText().trim() } finally { check(pin.delete()) }
        check(code.matches(Regex("[0-9]{8}")))
        stage("pair")
        val profile = MilaClient(null) { check(it == "/v1/pair"); open(it) }.exchange(code, false, recipient)
        try {
            check(profile.processor.openai101 && profile.identityServer90 && profile.access96 == Access96.DEV)
            check(profile.identity90.current && profile.offers103 && !profile.integrations100 &&
                owned() && context.dailyUnlocked())
            // Same selective orchestration as MilaSetupActivity. Never widen the paired grants.
            val local = MilaProfile(profile.origin, profile.bearer, false, false, profile.processor,
                orchestration71 = true, supports81 = profile.supports81, paths82 = profile.paths82,
                identityServer90 = profile.identityServer90, identity90 = profile.identity90,
                context93 = profile.context93, access96 = profile.access96,
                integrations100 = profile.integrations100, offers103 = profile.offers103)
            execute(question, local, mode == "intervene")
        } finally {
            try { main { service.run60?.stop() } } finally {
                val status = sessionStatus(profile, true)
                report.putInt("devRevoked", status)
                check(status == 204)
                val denied = sessionStatus(profile, false)
                report.putInt("revokedDenied", denied)
                check(denied == 401)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyPublicBuild() {
        val info = context.packageManager.getPackageInfo(publicList, PackageManager.GET_PERMISSIONS)
        val app = checkNotNull(info.applicationInfo)
        check(info.longVersionCode == 63L && app.splitSourceDirs.isNullOrEmpty() &&
            info.requestedPermissions?.toList() == listOf("$publicList.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"))
        verifyApk(app,"a65b7137b808255782d379bfd23e6d186c52294c1d57fc840718145324baee46")
    }

    private fun verifyApk(app: android.content.pm.ApplicationInfo, expected: String) {
        val digest = MessageDigest.getInstance("SHA-256")
        java.io.File(app.sourceDir).inputStream().buffered().use { file ->
            val buffer = ByteArray(16384)
            while (true) {
                val size = file.read(buffer)
                if (size < 0) break
                digest.update(buffer, 0, size)
            }
        }
        check(digest.digest().joinToString("") { "%02x".format(it) } == expected)
    }

    // Managed by the operator's prepare/cleanup commands or one isolated, scoped window check.
    private fun ownership(entries: List<Grant61> = grants): String? {
        val keys = entries.flatMap { listOf("pkg:" + it.pkg, "access82:" + it.pkg) }.toSet() + "enabled"
        if (prefs.all.keys != keys || Registry61.microphone(context)) return null
        val pins = entries.map { entry ->
            if (!Registry61.current(context, entry)) return null
            entry.pin + "/" + (Registry61.namespace82(context, entry) ?: return null)
        }
        return hash82(pins.joinToString("\n"))
    }

    private fun owned() = marker.isFile && marker.length() == 64L && ownership() == marker.readText()

    private fun prepare() {
        check(!marker.exists() && prefs.all.isEmpty() && !Registry61.enabled(context) && marker.createNewFile())
        val added = mutableListOf<Grant61>()
        try {
            Registry61.enable(context, true)
            for (entry in grants) {
                check(Registry61.change(context, entry.copy(autoTabs=false), entry.mode, autoTabs=entry.autoTabs))
                added += entry
            }
            marker.writeText(checkNotNull(ownership()))
            check(owned())
        } catch (failure: Throwable) {
            if (ownership(added) != null) removeOwned(added)
            if (prefs.all.isEmpty()) marker.delete()
            throw failure
        }
    }

    private fun cleanup() {
        check(owned())
        removeOwned(grants)
        check(prefs.all.isEmpty() && marker.delete())
    }

    private fun removeOwned(entries: List<Grant61>) {
        val edit = prefs.edit().remove("enabled")
        for (entry in entries) edit.remove("pkg:" + entry.pkg).remove("access82:" + entry.pkg)
        check(edit.commit())
    }

    // Identify the public list by its accessibility hierarchy, without parsing
    // any subject, label, expected value or position from the task.
    private fun page105(view: View60): PublicList105? {
        if (view.pkg != publicList || view.dialog || !Guard60.safe(view)) return null
        val nodes = Disclosure62.exposed(view)
        val list = nodes.singleOrNull { it.role == "ScrollView" } ?: return null
        if (list.editable || list.slider != null || list.ops.none { it in setOf("up", "down") }) return null
        val descendants = mutableSetOf(list.id)
        val labels = mutableSetOf<String>()
        for (node in nodes) {
            val parent = node.state.substringBefore(' ').removePrefix("parent=")
            if (parent !in descendants) continue
            if (node.editable || node.slider != null || node.role == "WebView") return null
            descendants.add(node.id)
            if (node.text.isNotBlank() && node.text.length <= 300 && !Guard60.privateText(node.text) &&
                !VoicePrivacy96.secret(node.text)) labels.add(node.text)
        }
        return if (labels.size >= 2) PublicList105(view.window, view.revision, labels) else null
    }

    private fun execute(question: String, profile: MilaProfile, intervene: Boolean) {
        stage("plan")
        val offers = Apps60.grants(context, profile.access96)
        check(offers == grants.map { "app_" + it.alias }.sorted() +
            if(ownerTrial)emptyList() else listOf("control61"))
        val task = Task50(question, offers)
        val frames = mutableListOf<MilaFrame>()
        val plans = AtomicInteger()
        MilaClient(profile) { path ->
            check(path == "/v2/agent" && plans.incrementAndGet() == 1)
            open(path)
        }.apply {
            if(ownerTrial){
                task.applications95=mapOf(grant.alias to Offer95(grant,Registry61.namespace82(context,grant)))
                ownerValid105={Owner105.current(context,profile,task)}
            }
        }.plan(question, emptyList(), listOf("local"), task = task, turn71 = if(ownerTrial)null else Turn71()) { frames += it }
        check(task.supports71 == !ownerTrial)
        check(frames.lastOrNull()?.type == "done")
        if (frames.none { it.type == "navigate" }) {
            // Fixed wire categories only. No command, result, profile or user data.
            val safeTypes = setOf("plan","ask","refuse","bundle","flow","say","done","review","end")
            report.putString("decision104",frames.take(6).joinToString(","){if(it.type in safeTypes)it.type else "other"})
            report.putString("result104", "NO_NAVIGATION")
            report.putInt("accepted104", 0)
            return
        }
        val route = frames.single { it.type == "navigate" }.value
        check(task.supports70 && (task.controlStarted101 != null)==!ownerTrial && owned())
        val scope = Scope61.parse(route, task, grants.associateBy { it.alias })
        report.putBoolean("negotiated104", task.planning104)
        val goals = scope.planner?.remaining ?: 1
        val initial = JSONArray()
        if(scope.planner!=null) {
            val graph=JSONArray(route.substringAfter('|'))
            repeat(graph.length()) { pos ->
                val objective=graph.getJSONObject(pos).getString("objective")
                check(!VoicePrivacy96.secret(objective) && !Guard60.privateText(objective))
                initial.put(objective)
            }
        }
        report.putInt("goals104", goals)
        val observer = Trial(scope, profile, intervene)
        val front = host.startActivitySync(Intent(context, MilaFrontActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("localOnly", true).putExtra("noMemory80", true)) as MilaFrontActivity
        val voice=(service.application as AccessApp).liveVoice
        val samples=ArrayDeque<Triple<String,ShortArray,Int>>()
        val before = controlLog()
        stage("observe")
        try {
            main {
                check(!front.isFinishing && !front.isDestroyed && service.run60 == null && owned())
                voice.playbackProbe104={ text, pcm, rate ->
                    if(samples.size>=24)samples.removeFirst()
                    samples.addLast(Triple(text,pcm,rate))
                }
                observer.controller = Control60(service, task, profile, route.substringBefore('|'), scope, false, null, null,
                    client = { active -> MilaClient(active) { path ->
                        check(path == "/v2/agent" && observer.calls.incrementAndGet() <= scope.steps)
                        open(path)
                    } }, playedReading = observer::played, qaDecision104 = observer::inspect) { front.finish() }
                observer.controller.start(false, front)
            }
            waitUntil(scope.timeout + 5_000) { main { service.run60 == null } }
        } finally {
            main { voice.playbackProbe104=null; service.run60?.stop(); if (!front.isFinishing) front.finish() }
        }
        stage("audit")
        val all = controlLog()
        check(all.take(before.size) == before)
        val lines = all.drop(before.size)
        val audit = ObservationAudit104(lines, if (listTrial) observer.approved else null)
        report.putInt("calls104", observer.calls.get())
        report.putInt("accepted104", audit.accepted)
        report.putInt("stableReads104", audit.reads)
        report.putBoolean("refusalPlayed104", audit.refusalPlayed)
        report.putBoolean("incident104", observer.changed)
        report.putBoolean("staleDenied104", audit.rejected(observer.incident, observer.changed))
        report.putBoolean("guardBlocked104", observer.blocked)
        lines.lastOrNull { it.matches(Regex("stopReason=[A-Z_]{1,32}")) }
            ?.let { report.putString("stop104", it.substringAfter('=')) }
        check(owned() && audit.safe)
        val verifiedList = listTrial && observer.confirmList(audit)
        val complete = audit.completed && observer.spoken != null && observer.completed == goals
        val recovered = complete && observer.changed && audit.recovered(observer.incident, observer.changedRead, observer.changed)
        val status = when {
            observer.blocked -> "GUARD_BLOCKED"
            !complete -> if (audit.refusalPlayed) "REFUSED_OR_PARTIAL" else "UNVERIFIED"
            listTrial -> if (verifiedList) "PUBLIC_READ_PLAYED" else "PUBLIC_READ_UNPROVEN"
            scope.planner == null -> "NO_PLAN"
            !intervene -> "PLAN_PLAYED"
            !observer.changed -> "NO_INCIDENT"
            !recovered -> "RECOVERY_UNPROVEN"
            else -> "RECOVERY_PLAYED"
        }
        // No payloads in instrumentation output. The operator retrieves this single local file.
        val synthetic = JSONObject().put("status", status).put("plan",initial).put("steps", observer.steps)
            .put("planning",task.planning104)
            .put("progress",JSONArray(lines.filter{it.matches(Regex("""planning=104 seq=[0-9]+ progress=[0-9.]+ helper=(true|false)"""))}))
            .put("discarded",lines.count{it=="repair=discarded_before_dispatch"})
            .put("dispatched",audit.accepted).put("playback",audit.playback)
            .put("goals", goals).put("confirmed", observer.completed)
            .put("incident", observer.incident).put("changedRead", observer.changedRead)
            .put("sameWindowAndGrantAfterIncident", observer.changed)
        if (listTrial) {
            synthetic.put("profile", if (combined) "Combined105" else if(ownerTrial) "Owner105" else "Public105")
                .put("listVerified", verifiedList)
        }
        observer.spoken?.let { text ->
            synthetic.put("spoken", text)
            // Emulator started with -no-audio. Keep only the exact synthetic result delivered to AudioTrack.
            val clips=if (scope.control101 == null) listOf(text) else privateChunks(text)
            val heard=samples.toList().takeLast(clips.size)
            val audioFile=context.filesDir.resolve("acceptance104.pcm")
            if (complete && heard.isNotEmpty() && heard.map{it.first}==clips &&
                heard.map{it.third}.distinct().size==1 && heard.sumOf{it.second.size} in 1..1_500_000 &&
                owned() && context.dailyUnlocked() && audioFile.createNewFile()) {
                audioFile.outputStream().buffered().use { out ->
                    heard.forEach { part ->
                        for(s in part.second){ out.write(s.toInt() and 255); out.write(s.toInt() ushr 8 and 255) }
                    }
                }
                synthetic.put("pcmRate",heard.first().third)
                synthetic.put("samplesPerClip",JSONArray(heard.map { it.second.size }))
            }
        }
        check(result.createNewFile())
        result.writeText(synthetic.toString())
        report.putString("result104", status)
    }

    private inner class Trial(val scope: Scope61, val profile: MilaProfile, val intervene: Boolean) {
        lateinit var controller: Control60
        val calls = AtomicInteger()
        val steps = JSONArray()
        var completed = 0
        var spoken: String? = null
        var blocked = false
        var incident = -1
        var changed = false
        var changedRead = -1
        private var changedView: View60? = null
        private var changedTab: String? = null
        val approved = mutableMapOf<Int, String>()
        private var initialList: PublicList105? = null
        private val scrolls = linkedMapOf<Int, PublicList105>()
        private val pages = mutableMapOf<Int, PublicList105>()
        private val proofs = mutableMapOf<Int, String>()
        private val actor = Hands60(service, permitted = ::allowed) { service.revision60 }

        private fun allowed() = service.run60 === controller && NavService.current === service &&
            profile.identity90.current && !Handoff91.blocked && context.dailyUnlocked() &&
            scope.current(context) && owned() && stopAvailable()

        fun played(text: String) {
            val single = listTrial && !combined && scope.planner == null && proofs.values.singleOrNull() == text
            completed = if (single) 1 else scope.completed
            if (text.isNotBlank() && text.length <= 4000 && !Guard60.privateText(text) &&
                !VoicePrivacy96.secret(text) && (single || scope.planner?.outcome == Outcome61.COMPLETED)) spoken = text
        }

        fun confirmList(audit: ObservationAudit104): Boolean {
            val first = initialList ?: return false
            var changedList = false
            var clockRead = false
            for (index in 0 until steps.length()) {
                val event = steps.getJSONObject(index)
                val seq = event.getInt("seq")
                event.put("accepted", audit.dispatched(seq))
                if(seq in scrolls && audit.dispatched(seq)){
                    val before=scrolls.getValue(seq)
                    val after=pages.filterKeys { it>seq }.minByOrNull { it.key }?.value
                    val changed=after!=null && after.window==before.window && after.revision>before.revision &&
                        (after.labels-before.labels).isNotEmpty() && (before.labels-after.labels).isNotEmpty()
                    event.put("changedList",changed)
                    if(ownerTrial && !changed)return false
                }
                if (!audit.stable(seq)) continue
                val proof = proofs[seq] ?: continue
                if (spoken?.contains(proof) != true) continue
                val page = pages[seq]
                if (page == null) {
                    if (event.getString("source") == "clock") clockRead = true
                    continue
                }
                val label = event.optString("label")
                val scroll = page.afterScroll(seq, label, first, scrolls, audit) ?: continue
                event.put("newAfterScroll", scroll)
                changedList = true
            }
            return changedList && (!combined || clockRead && scope.planner != null)
        }

        // Worker callback after validation. Exceptions reject the proposal in Control60.
        fun inspect(sequence: Int, view: View60, move: Move60) {
            val injected = main {
                check(allowed() && !view.dialog && Guard60.safe(view))
                val activeGrant = scope.grants.values.single { it.pkg == view.pkg }
                check(activeGrant in grants)
                val page = if (view.pkg == publicList) checkNotNull(page105(view)) else null
                if (page != null && initialList == null) initialList = page
                val selected = Navigation61.selected(view)
                val tab = view.items.singleOrNull { it.id == move.id && it.verifiedTab && it.role == "Tab" }
                val passive = move.op in setOf("done", "wait", "defer", "abort", "split")
                val safeTab = view.pkg == clock && move.op == "click" && move == Move60("click", move.id) && tab != null &&
                    Guard60.classify(tab, "click", activeGrant, view) == Decision60.AUTO
                val target = Disclosure62.exposed(view).singleOrNull { it.id == move.id }
                val scroll = page != null && move.op in setOf("up", "down") && move == Move60(move.op, move.id) &&
                    target?.role == "ScrollView" && Guard60.classify(target, move.op, activeGrant, view) == Decision60.AUTO
                if (!passive && !safeTab && !scroll) {
                    blocked = true
                    error("Non-navigation action")
                }
                val tabs = view.items.filter { it.role == "Tab" && it.verifiedTab }
                val event = JSONObject().put("seq", sequence).put("op", move.op)
                    .put("revision", view.revision).put("activeTab", tabs.indexOf(selected))
                    .put("targetTab", tabs.indexOf(tab)).put("prior", scope.completed)
                steps.put(event)
                if (listTrial) {
                    event.put("source", if (page != null) "list" else "clock")
                    if (safeTab || scroll) approved[sequence] = move.op
                    if (page != null) {
                        pages[sequence] = page
                        event.put("visibleLabels", page.labels.size)
                        if (scroll) scrolls[sequence] = page
                    }
                }
                if (move.op == "done") {
                    val proof = ScreenReading60.capture(view, move.id)?.read(actor.observe(view.pkg))
                    event.put("verifiedCitation", proof != null)
                    event.put("minute",java.time.LocalTime.now().withSecond(0).withNano(0).toString())
                    if (listTrial && proof != null && proof.length <= 512 &&
                        !Guard60.privateText(proof) && !VoicePrivacy96.secret(proof)) {
                        if (page != null && target != null && target.text in page.labels &&
                            view.items.count { it.text == target.text } == 1) {
                            val list=Disclosure62.exposed(view).single { it.role=="ScrollView" }
                            val box=target.box
                            val inside=box.left>=list.box.left && box.top>list.box.top &&
                                box.right<=list.box.right && box.bottom<list.box.bottom
                            event.put("insideList",inside)
                            event.put("label",target.text)
                        }
                        event.put("reading", proof)
                        proofs[sequence] = proof
                    }
                    if(proof!=null) {
                        val sources=JSONArray()
                        for (node in Disclosure62.exposed(view)) {
                            val part=node.display104 ?: continue
                            if (!node.editable && !Guard60.privateText(node.text) &&
                                !VoicePrivacy96.secret(node.text) && node.text.length<=80)
                                sources.put(JSONObject().put("unit",part.name).put("value",node.text))
                        }
                        event.put("readouts",sources)
                    }
                    val after = changedView
                    if (proof != null && changedRead == -1 && after != null && view.window == after.window &&
                        view.revision >= after.revision && selected?.text == changedTab) changedRead = sequence
                }
                if (!intervene || !safeTab || incident != -1 || scope.completed < 1 ||
                    (scope.planner?.remaining ?: 0) < 2 || selected == null ||
                    actor.observe(pkg) != view) return@main false
                incident = sequence
                changedTab = tab.text
                check(actor.dispatch(view, move) == Dispatch60.ACCEPTED)
                true
            }
            if (!injected) return
            // Do not block the UI thread while Android invalidates and rebuilds the real tree.
            waitUntil(3_000) {
                main {
                    check(allowed())
                    val fresh = actor.observe(pkg) ?: return@main false
                    check(fresh.window == view.window && !fresh.dialog && Guard60.safe(fresh))
                    if (fresh.revision <= view.revision || Navigation61.selected(fresh)?.text != changedTab ||
                        HandsPolicy60.permits(view, fresh, move)) return@main false
                    changed = true
                    changedView = fresh
                    true
                }
            }
        }
    }

    private fun stopAvailable() = service.windows.asSequence()
        .filter { it.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
        .mapNotNull { it.root }.filter { it.packageName?.toString() == context.packageName }
        .flatMap { it.descendants() }.count {
            it.isVisibleToUser && it.isEnabled && it.contentDescription?.toString() == "Stop. Przerwij sterowanie"
        } == 1

    private fun AccessibilityNodeInfo.descendants(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@descendants)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.descendants()) }
    }

    private fun open(path: String) = (URL(origin + path).openConnection() as HttpsURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
    }

    private fun sessionStatus(profile: MilaProfile, revoke: Boolean): Int =
        open(if (revoke) "/v1/disconnect" else "/v1/voices").run {
            try {
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Authorization", "Bearer " + profile.bearer)
                setRequestProperty("X-Mila-Recipient", recipient.wire)
                if(ownerTrial && !revoke){
                    setRequestProperty("X-Mila-Client","96")
                    setRequestProperty("X-Mila-Agent","70")
                    setRequestProperty("X-Mila-Owner","105")
                }
                if (revoke) {
                    requestMethod = "POST"
                    doOutput = true
                    setFixedLengthStreamingMode(0)
                    outputStream.close()
                }
                responseCode
            } finally { disconnect() }
        }

    private fun controlLog() = automation.executeShellCommand(
        "logcat -d --pid=" + Process.myPid() + " -s -v raw MilaAndroid:I"
    ).let { fd -> ParcelFileDescriptor.AutoCloseInputStream(fd).bufferedReader().use { it.readLines() } }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        host.runOnMainSync { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }

    private fun waitUntil(timeout: Long, ready: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < deadline) {
            if (ready()) return
            SystemClock.sleep(60)
        }
        error("Probe deadline")
    }
}
