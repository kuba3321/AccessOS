package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.ContentResolver
import android.net.ConnectivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityWindowInfo as Window
import android.view.accessibility.AccessibilityNodeInfo as Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

/** Separately installed runner for the disposable, account-free Android QA emulator. */
internal class Navigation102Checks private constructor(private val test: Instrumentation, private val mode: String) {
    private val clock = "com.android.deskclock"
    private val music = "com.android.music"
    private val calculator = "org.fossify.math"
    private val origin = "https://oai-runtime103---mila-example.invalid"
    private val recipient = Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val readOnly get() = mode == "cloudread"
    private val replayDelay = mode.removePrefix("replay").toLongOrNull()?.takeIf { it in 1_000..1_750 }
    private val replayWindow get() = mode == "replaywindow"
    private val replay get() = mode in setOf("replay", "replaynode", "replaywindow") || mode.startsWith("replay") && replayDelay != null
    private val multiTrial get() = mode == "cloudmulti"
    private val calculatorTrial get() = mode == "cloudcalculator"
    private val calculatorSetup get() = mode == "calculatoroffline"
    private val calculatorHandoff get() = mode == "calculatorhandoff"
    private val advancedTrial get() = mode == "cloudadvanced" || multiTrial || calculatorTrial
    private val cloud get() = mode == "cloud" || readOnly || advancedTrial
    private val request get() = if (calculatorTrial) AdvancedNavigation102Check.calculatorQuestion
        else if (multiTrial) AdvancedNavigation102Check.multiAppQuestion
        else if (advancedTrial) AdvancedNavigation102Check.question
        else if (readOnly) "Odczytaj wskazanie otwartego stopera w aplikacji Zegar."
        else "W aplikacji Zegar przejdź do stopera i odczytaj jego wskazanie. Nie uruchamiaj go."
    private lateinit var automation: UiAutomation
    private var host: MilaFrontActivity? = null

    companion object {
        fun run(test: Instrumentation, report: Bundle, mode: String) {
            val check = Navigation102Checks(test, mode)
            runCatching { check.runChecks(report) }.onFailure { problem ->
                val location = problem.stackTrace.firstOrNull { it.className == check.javaClass.name }
                val clientLocation = problem.stackTrace.firstOrNull { it.className == MilaClient::class.java.name }
                val detail = problem.message.orEmpty().takeIf {
                    it.startsWith("Timed out waiting for ")
                }
                error("${problem.javaClass.simpleName} at ${location?.methodName}:${location?.lineNumber} client=${clientLocation?.methodName}:${clientLocation?.lineNumber} ${detail.orEmpty()}")
            }
        }
    }

    private val targetContext get() = test.targetContext

    private fun runChecks(report: Bundle) {
        val context = targetContext
        val resolver = context.contentResolver
        check(Build.HARDWARE == "ranchu" && BuildConfig.BUILD_TYPE == "mobileQa" &&
            context.packageName == "pl.accessos.qa" && BuildConfig.MILA_ORIGIN == origin &&
            !MilaEndpoint.provisionable && context.dailyUnlocked())
        check(replay || cloud || calculatorSetup || calculatorHandoff || mode == "local")
        if (replay || calculatorSetup || calculatorHandoff) {
            check(Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
            check(context.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null)
        }
        check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED)
        check(AccountManager.get(context).accounts.isEmpty() && !MilaVault.configured(context))
        val services = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val enabled = Settings.Secure.getString(resolver, Settings.Secure.ACCESSIBILITY_ENABLED)
        check(services.isNullOrEmpty() && enabled in setOf(null, "0"))
        val prefs = MilaVault.permissions(context, "pilot61")
        check(prefs.all.isEmpty() && !Registry61.enabled(context))
        val pin = context.filesDir.resolve("one.pin")
        check(pin.isFile == cloud)
        val grant = checkNotNull(Grant61.inspect(context, clock, if (readOnly) Access61.READ else Access61.NAV))
        check(grant.alias == "clock" && !grant.network && !grant.assisted95 && !grant.autoTabs)
        val musicGrant = if (multiTrial) checkNotNull(Grant61.inspect(context, music, Access61.READ)) else null
        if (musicGrant != null) check(musicGrant.alias == "music" && !musicGrant.network && !musicGrant.assisted95 && !musicGrant.autoTabs)
        val calculatorGrant = if (calculatorTrial || calculatorSetup || calculatorHandoff) {
            Registry61.candidates(context).single { it.pkg == calculator }.also {
                check(it.alias.startsWith("x") && it.mode == Access61.READ && !it.network && !it.assisted95 && !it.autoTabs)
            }
        } else null
        val grants = listOfNotNull(grant, musicGrant, calculatorGrant)
        automation = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        lateinit var service: NavService
        try {
            accessibility(resolver, "${context.packageName}/pl.accessos.NavService", "1")
            waitFor("service", 5000) { main { NavService.current?.also { service = it } != null } }
            main { Registry61.enable(context, true) }
            pin(grants)
            if (cloud) {
                if (readOnly) {
                    check(clockTab("Stopwatch") && clockHasZero())
                    report.putBoolean("preexistingStopwatchZero", true)
                }
                if (calculatorTrial) {
                    check(calculatorResult() == "363")
                    report.putBoolean("preloadedNativeCalculatorResult", true)
                }
                val value = try {
                    check(pin.length() in 8..10)
                    pin.readText().trim().also { check(it.matches(Regex("[0-9]{8}"))) }
                } finally {
                    check(pin.delete())
                }
                cloud(service, grants, value, report)
            } else if (calculatorSetup) {
                prepareCalculator(service, checkNotNull(calculatorGrant), report)
            } else if (calculatorHandoff) {
                reproduceCalculatorHandoff(service, grants, report)
            } else if (replay) {
                replay(service, report)
            } else {
                localDenial(service, grant, revoke = false)
                report.putBoolean("stopPending", true)
                localDenial(service, grant, revoke = true)
                report.putBoolean("grantRevokedPending", true)
            }
        } finally {
            try {
                main {
                    NavService.current?.run60?.stop()
                    NavService.current?.handoff91?.cancel()
                    host?.finishAndRemoveTask()
                    Registry61.enable(context, false)
                }
                check(prefs.edit().clear().commit())
                check(!Registry61.enabled(context) && Registry61.grants(context).isEmpty())
            } finally {
                accessibility(resolver, services, enabled)
                if (pin.exists()) check(pin.delete())
            }
        }
        report.putString("navigation102", "PASS")
    }

    private fun accessibility(resolver: ContentResolver, services: String?, enabled: String?) {
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            check(Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, services))
            check(Settings.Secure.putString(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, enabled))
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun pin(grants: List<Grant61>) = main {
        grants.forEach { grant ->
            check(Registry61.change(targetContext, grant, grant.mode))
            check(Registry61.current(targetContext, grant))
        }
        check(!Registry61.microphone(targetContext))
        check(Apps60.grants(targetContext, Access96.DEV) == grants.map { "app_" + it.alias }.sorted() + "control61")
    }

    private fun localDenial(service: NavService, grant: Grant61, revoke: Boolean) {
        val profile = MilaProfile(origin, "A".repeat(43), false, processor = recipient,
            identityServer90 = true, access96 = Access96.DEV)
        val connected = CountDownLatch(1)
        val delayed = CountDownLatch(1)
        val disconnected = CountDownLatch(1)
        val wireReads = AtomicInteger()
        val calls = AtomicInteger()
        val gate = object : HttpURLConnection(URL(origin + "/v2/agent")) {
            override fun connect() = Unit
            override fun usingProxy() = false
            override fun disconnect() { disconnected.countDown() }
            override fun getOutputStream() = ByteArrayOutputStream()
            override fun getResponseCode(): Int {
                connected.countDown()
                check(delayed.await(12, TimeUnit.SECONDS))
                return 200
            }
            override fun getInputStream(): java.io.InputStream {
                wireReads.incrementAndGet()
                error("Read after cancellation")
            }
        }
        val task = Task50(request, Apps60.grants(targetContext, profile.access96)).apply {
            supports70 = true
            acceptControl101(SystemClock.elapsedRealtime())
        }
        start(service, profile, task, "clock") {
            MilaClient(it) { path ->
                check(path == "/v2/agent" && calls.incrementAndGet() == 1)
                gate
            }
        }
        try {
            check(connected.await(13, TimeUnit.SECONDS)) { "No pending request after real clock observation" }
            check(clockTab("Clock") && !clockTab("Stopwatch"))
            check(hasStop(service))
            if (revoke) main { check(Registry61.change(targetContext, grant, null)) }
            else main { check(checkNotNull(stopButton(service)).performAction(Node.ACTION_CLICK)) }
            waitFor("stopped", 3000) { main { stopButton(service) == null && service.run60 == null } }
            check(disconnected.await(3, TimeUnit.SECONDS))
        } finally {
            delayed.countDown()
        }
        SystemClock.sleep(450)
        check(wireReads.get() == 0 && calls.get() == 1)
        val expected = if (revoke) "stopReason=EXTERNAL" else "stopReason=PANEL"
        check(localControlLog().filter { it.startsWith("stopReason=") }.lastOrNull() == expected)
        check(clockTab("Clock") && !clockTab("Stopwatch"))
        check(main { service.serviceInfo.packageNames.contentEquals(arrayOf("pl.accessos.fixture")) })
    }

    // The test transport has no network operations. It chooses the fixture's offered
    // tab or reading and holds the reply while Android changes the real screen.
    private fun replay(service: NavService, report: Bundle) {
        check(clockTab("Clock") && !clockTab("Stopwatch"))
        val profile = MilaProfile(origin, "A".repeat(43), false, processor = recipient,
            identityServer90 = true, access96 = Access96.DEV)
        val task = Task50(request, Apps60.grants(targetContext, profile.access96)).apply {
            supportsDefer = true
            supports63 = true
            supports70 = true
            acceptControl101(SystemClock.elapsedRealtime())
        }
        val count = AtomicInteger()
        val terminal = CountDownLatch(1)
        var details = ""
        var zero = false
        start(service, profile, task, "clock", played = { reading ->
            zero = reading.trim() in setOf("0", "0:00", "0.00", "0,00") ||
                reading.startsWith("Aktywna zakładka Stopwatch.") &&
                Regex("""\b0\b""").containsMatchIn(reading) && Regex("""\b00\b""").containsMatchIn(reading)
        }) {
            MilaClient(it) { path ->
                check(path == "/v2/agent" && count.incrementAndGet() <= 4)
                replayConnection(service) { before, after, id ->
                    val old = Navigation61.selected(before)
                    val selected = before.items.single { it.id == id }
                    val cited = if (old == selected) Navigation61.description(before)?.cited.orEmpty() else listOf(selected)
                    val expanded = cited.associateWith { item ->
                        val match = after.items.filter { it.role == item.role && it.text == item.text }
                        when {
                            match.isEmpty() -> "missing"
                            match.none { it.box == item.box } -> "moved"
                            else -> "present"
                        }
                    }
                    val removed = before.items.filter { item ->
                        after.items.none { it.text == item.text && it.role == item.role }
                    }
                    val moved = expanded.filterValues { it == "moved" }.keys
                    details = "movedControls=${moved.count { it.ops.isNotEmpty() }},movedStart=${moved.any { it.text == "Start" }}," +
                        "before=${before.items.size},after=${after.items.size},target=${if (old == selected) "page" else "node"}," +
                        "cited=${cited.size},missing=${expanded.count { it.value == "missing" }},moved=${expanded.count { it.value == "moved" }}," +
                        "notificationBannerRemoved=${removed.any { it.text == "Clock notifications are blocked" }}," +
                        "bannerCited=${cited.any { it.text == "Clock notifications are blocked" }}," +
                        "zeroFieldsStable=${listOf("0", "00").all { value ->
                            before.items.any { it.text == value } && after.items.any { it.text == value }
                        }}"
                    terminal.countDown()
                }
            }
        }
        try {
            waitFor("stopwatch zero", 20_000) { clockTab("Stopwatch") && clockHasZero() }
            report.putBoolean("nativeStopwatchZero", true)
            if (replayWindow) {
                val outside = test.startActivitySync(Intent(targetContext, MilaFrontActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("localOnly", true)
                    .putExtra("noMemory80", true))
                try {
                    waitFor("window denial", 5_000) { main { service.run60 == null } }
                    val log = localControlLog()
                    check(log.any { it == "stopReason=WINDOW" })
                    check(log.none { it == "evidence=true" })
                    check(!main { zero })
                    report.putBoolean("windowDeniedBeforeRead", true)
                } finally {
                    main { outside.finishAndRemoveTask() }
                }
                return
            }
            waitFor("terminal snapshot or stop", 12_000) { terminal.count == 0L || main { service.run60 == null } }
            check(terminal.count == 0L) { "No terminal snapshot" }
            report.putString("replayEvidence", details)
            waitFor("replay completion", 20_000) { main { service.run60 == null } }
            val playback = main { zero }
            report.putBoolean("verifiedLocalPlayback", playback)
            check(playback)
        } finally {
            report.putInt("operatorAttempted", count.get())
            val log = localControlLog()
            log.lastOrNull { it.matches(Regex("readProof=[A-Z_]{1,24}:(?:page|node)")) }
                ?.let { report.putString("readProof", it.substringAfter('=')) }
            log.lastOrNull { it.matches(Regex("windowFailure=[A-Z_]{1,24}:(?:GUARD|OFFER|OPERATOR|DISPATCH)")) }
                ?.let { report.putString("windowFailure", it.substringAfter('=')) }
            log.lastOrNull { it.matches(Regex("stopReason=[A-Z_]{1,24}")) }
                ?.let { report.putString("controlStop", it.substringAfter('=')) }
        }
    }

    private fun replayConnection(service: NavService, terminal: (View60, View60, String) -> Unit): HttpURLConnection =
        object : HttpURLConnection(URL(origin + "/v2/agent")) {
            private val packet = ByteArrayOutputStream()
            private var frames = ByteArray(0)
            override fun connect() = error("The replay is offline")
            override fun usingProxy() = false
            override fun disconnect() = Unit
            override fun getOutputStream() = packet
            override fun getInputStream() = ByteArrayInputStream(frames)
            override fun getContentType() = "application/x-ndjson"
            override fun getHeaderField(name: String) = when (name) {
                "X-Mila-Control" -> "62"
                "X-Mila-Features" -> "control63"
                "X-Mila-Agent" -> "70"
                "X-Mila-Features-Server" -> "101"
                else -> null
            }

            override fun getResponseCode(): Int {
                val screen = JSONObject(packet.toString(Charsets.UTF_8.name())).getJSONObject("screen")
                check(screen.getString("app") == "clock" && !screen.getBoolean("dialog") && screen.getString("image").isEmpty())
                val array = screen.getJSONArray("nodes")
                val nodes = (0 until array.length()).map(array::getJSONObject)
                val page = nodes.single {
                    it.getString("role") == "Tab" && it.getString("text").equals("Stopwatch", true)
                }
                val done = page.getString("state").split(' ').contains("selected")
                val target = if (done && mode == "replaynode") nodes.single {
                    it.getString("role") == "TextView" && it.getString("text") == "0"
                } else page
                val id = target.getString("id")
                if (done) {
                    val before = main { Hands60(service, permitted = { false }) { service.revision60 }.observe(clock) }
                    checkNotNull(before).items.single { it.id == id && it.text == target.getString("text") }
                    val banner = clockNodes().singleOrNull { it.viewIdResourceName == "$clock:id/snackbar_text" }
                    val statusPath = generateSequence(banner) { it.parent }.take(8).map { "${it.liveRegion}/${it.isDismissable}" }.toList()
                    android.util.Log.i("MilaAndroid", "replayBannerLiveRegion=" + statusPath.joinToString(","))
                    SystemClock.sleep(3_500)
                    val after = main { Hands60(service, permitted = { false }) { service.revision60 }.observe(clock) }
                    terminal(before, checkNotNull(after), id)
                } else {
                    val ops = page.getJSONArray("ops")
                    check((0 until ops.length()).any { ops.getString(it) == "click" })
                    SystemClock.sleep(replayDelay ?: 1_200)
                }
                val decision = JSONObject().put("op", if (done) "done" else "click").put("id", id)
                val step = JSONObject().put("type", "step").put("step", decision.toString())
                frames = ("$step\n{\"type\":\"done\"}\n").toByteArray()
                return 200
            }
        }

    private fun cloud(service: NavService, grants: List<Grant61>, pin: String, report: Bundle) {
        val plans = AtomicInteger()
        val steps = AtomicInteger()
        var zeroPlayed = false
        val connection = MilaClient(null) { path ->
            check(path == "/v1/pair")
            open(path)
        }
        val profile = connection.exchange(pin, false, recipient)
        try {
            check(profile.processor.openai101 && profile.identityServer90 && profile.access96 == Access96.DEV)
            val task = Task50(request, Apps60.grants(targetContext, profile.access96))
            val frames = mutableListOf<MilaFrame>()
            MilaClient(profile) { path ->
                check(path == "/v2/agent" && plans.incrementAndGet() == 1)
                open(path)
            }.plan(request, emptyList(), listOf("local"), task = task) { frames += it }
            val decision = frames.single { it.type == "navigate" }
            check(frames.last().type == "done" && task.supports70 && task.controlStarted101 != null)
            val scope = Scope61.parse(decision.value, task, grants.associateBy { it.alias })
            check(scope.grants.isNotEmpty() && grants.containsAll(scope.grants.values))
            if (calculatorTrial) check(scope.grants.values.toSet() == grants.toSet())
            report.putString("modelApps", scope.grants.keys.joinToString(","))
            report.putInt("modelSubgoals", scope.planner?.remaining ?: 1)
            report.putBoolean("openAiNavigation", true)
            if (advancedTrial) {
                val trial = AdvancedNavigation102Check(scope, calculatorTrial)
                val calculatorProof = scope.grants.values.singleOrNull { calculatorTrial && it.pkg == calculator }
                    ?.let { CalculatorOffer102(it.alias) }
                try {
                    start(service, profile, task, decision.value,
                        played = { trial.playbackCompleted(it, calculatorProof?.displayValue) }, reviewedScope = scope) {
                        trial.offer()
                        val completed = scope.completed
                        calculatorProof?.checkpoint(completed)
                        val sources = if (calculatorProof == null) emptyList() else calculatorSources(service)
                        MilaClient(it) { path ->
                            check(path == "/v2/agent" && steps.incrementAndGet() <= 12)
                            val connection = open(path)
                            if (sources.isEmpty()) connection else checkNotNull(calculatorProof).observe(connection, sources, completed)
                        }
                    }
                    var nextTabSample = 0L
                    waitFor("model-led navigation completion", 110_000) {
                        val now = SystemClock.elapsedRealtime()
                        if (now >= nextTabSample) {
                            clockNodes().filter { it.isVisibleToUser && it.isSelected }
                                .mapNotNull { it.contentDescription?.toString() }
                                .filter { it in AdvancedNavigation102Check.clockTabs }
                                .distinct().singleOrNull()?.let(trial::tab)
                            if (multiTrial && musicPickerVisible()) trial.sawMusicPicker()
                            if (calculatorTrial && calculatorResult() in AdvancedNavigation102Check.calculatorValues)
                                trial.sawCalculatorResult()
                            nextTabSample = now + 300
                        }
                        main { service.run60 == null }
                    }
                    check(localControlLog().none { it.contains(" image=true ") })
                } finally {
                    main { trial.finish(report) }
                    if (calculatorProof != null) {
                        report.putBoolean("calculatorDisplayCited", calculatorProof.displayValue != null)
                        report.putString("calculatorCitedValue", calculatorProof.displayValue)
                        report.putBoolean("calculatorToolCited", calculatorProof.citedConverter)
                    }
                }
                check(report.getBoolean("completedNavigation") && report.getBoolean("verifiedLocalPlayback"))
                check(report.getInt("completedSubgoals") == if (calculatorTrial) 5 else 4)
                if (calculatorTrial) {
                    check(report.getBoolean("observedCalculatorResult") && report.getBoolean("verifiedCalculatorResultPlayback"))
                    check(report.getBoolean("calculatorDisplayCited") && report.getBoolean("calculatorToolCited"))
                    check(report.getString("observedAppOrder") == "clock,calculator,clock")
                    val tabs = report.getString("observedClockTabs").orEmpty().split(',')
                    val milestoneTabs = tabs.filter { it in setOf("Stopwatch", "Timer", "Alarm") }
                    check(milestoneTabs == listOf("Stopwatch", "Timer", "Alarm"))
                }
                return
            }
            start(service, profile, task, decision.value, played = { reading ->
                zeroPlayed = reading.trim() in setOf("0", "0:00", "0.00", "0,00") ||
                    reading.startsWith("Aktywna zakładka Stopwatch.") &&
                    Regex("""\b0\b""").containsMatchIn(reading) && Regex("""\b00\b""").containsMatchIn(reading)
            }) {
                MilaClient(it) { path ->
                    check(path == "/v2/agent" && steps.incrementAndGet() <= 4)
                    open(path)
                }
            }
            waitFor("stopwatch zero", 30_000) {
                clockTab("Stopwatch") && clockHasZero()
            }
            report.putBoolean("nativeStopwatchZero", true)
            waitFor("read and playback", 30_000) { main { service.run60 == null } }
            val log = localControlLog()
            val click = log.indexOfFirst { it.contains(" op=click") }
            val accepted = log.indexOfFirst { it == "dispatch=accepted" }
            val read = log.indexOfLast { it == "read=stable" }
            val verified = log.indexOfLast { it == "evidence=true" }
            val played = log.indexOfLast { it == "played=true return=true" }
            if (readOnly) {
                check(click == -1 && accepted == -1 && steps.get() in 1..4)
            } else {
                check(click >= 0 && accepted > click && read > accepted &&
                    steps.get() in 2..4 && log.count { it == "dispatch=accepted" } == 1)
            }
            check(read >= 0 && verified > read && played > verified && main { zeroPlayed })
            report.putInt("modelSteps", steps.get())
            report.putBoolean("verifiedLocalPlayback", true)
        } finally {
            try {
                main { service.run60?.stop() }
                val revoked = status("/v1/disconnect", profile, post = true)
                report.putInt("devRevoked", revoked)
                check(revoked == 204)
                val denied = status("/v1/voices", profile, post = false)
                report.putInt("revokedDenied", denied)
                check(denied == 401)
            } finally {
                report.putInt("operatorAttempted", steps.get())
                runCatching { localControlLog() }.getOrNull()?.let { log ->
                    val cause = log.lastOrNull { it.matches(Regex("stopReason=[A-Z_]{1,24}")) }
                    val failure = log.lastOrNull { it.matches(Regex("operatorError=[1-9][0-9]?(?::http_[1-5][0-9]{2}|:timeout|:io|:discarded)")) }
                    cause?.let { report.putString("controlStop", it.substringAfter('=')) }
                    failure?.let { report.putString("operatorFailure", it.substringAfter('=')) }
                    log.lastOrNull { it.matches(Regex("windowFailure=[A-Z_]{1,24}:(?:GUARD|OFFER|OPERATOR|DISPATCH)")) }
                        ?.let { report.putString("windowFailure", it.substringAfter('=')) }
                    log.lastOrNull { it.matches(Regex("readProof=[A-Z_]{1,24}:(?:page|node)")) }
                        ?.let { report.putString("readProof", it.substringAfter('=')) }
                }
            }
        }
    }

    private fun open(path: String) = (URL(origin + path).openConnection() as HttpsURLConnection).apply {
        instanceFollowRedirects = false
        useCaches = false
    }

    private fun status(path: String, profile: MilaProfile, post: Boolean): Int = open(path).run {
        try {
            connectTimeout = 5_000
            readTimeout = 5_000
            setRequestProperty("Authorization", "Bearer " + profile.bearer)
            setRequestProperty("X-Mila-Recipient", recipient.wire)
            if (post) {
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(0)
                outputStream.close()
            }
            responseCode
        } finally {
            disconnect()
        }
    }

    private fun start(service: NavService, profile: MilaProfile, task: Task50, route: String,
                      played: ((String) -> Unit)? = null, reviewedScope: Scope61? = null,
                      client: (MilaProfile) -> MilaClient) {
        val context = targetContext
        val scope = reviewedScope ?: Scope61.parse(route, task, Registry61.grants(context))
        val front = test.startActivitySync(Intent(context, MilaFrontActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("localOnly", true)
            .putExtra("noMemory80", true)) as MilaFrontActivity
        host = front
        main {
            check(!front.isFinishing && !front.isDestroyed && service.run60 == null)
            Control60(service, task, profile, route.substringBefore('|'), scope, false, null, null,
                client = client, playedReading = played) { front.finish() }.start(announced = false, front)
        }
    }

    private fun hasStop(service: NavService) = main { stopButton(service) != null }

    private fun stopButton(service: NavService): Node? = service.windows.asSequence()
        .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
        .mapNotNull { it.root }
        .filter { it.packageName?.toString() == targetContext.packageName }
        .flatMap { it.descendants() }
        .singleOrNull { it.isVisibleToUser && it.isEnabled && it.contentDescription?.toString() == "Stop. Przerwij sterowanie" }

    private fun musicPickerVisible(): Boolean {
        val root = automation.rootInActiveWindow ?: return false
        return root.packageName?.toString() == music && root.descendants().any {
            it.isVisibleToUser && it.text?.toString() == "Choose music track"
        }
    }

    private fun calculatorNodes(): Sequence<Node> {
        val root = automation.rootInActiveWindow ?: return emptySequence()
        return if (root.packageName?.toString() == calculator) root.descendants().filter { it.isVisibleToUser }
        else emptySequence()
    }

    private fun calculatorResult() =
        calculatorNodes().singleOrNull { it.viewIdResourceName == "$calculator:id/result" }?.text?.toString()

    private fun calculatorSources(service: NavService): List<CalculatorOffer102.Source> {
        val bounds = service.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        return calculatorNodes().mapNotNull { node ->
            val label = when (node.viewIdResourceName) {
                "$calculator:id/result" -> node.text?.toString()
                "$calculator:id/unit_converter" -> node.contentDescription?.toString()
                else -> null
            } ?: return@mapNotNull null
            val rect = Rect().apply { node.getBoundsInScreen(this) }
            fun scaled(edge: Int, size: Int) = (edge.toLong() * 1000 / size).coerceIn(0, 1000).toInt()
            val x = scaled(rect.left, bounds.width()).coerceAtMost(999)
            val y = scaled(rect.top, bounds.height()).coerceAtMost(999)
            CalculatorOffer102.Source(label, Rect(x, y, maxOf(x + 1, scaled(rect.right, bounds.width())),
                maxOf(y + 1, scaled(rect.bottom, bounds.height()))))
        }.toList()
    }

    private fun openCalculator(service: NavService) {
        val launch = checkNotNull(Apps60.launch(targetContext.packageManager, calculator))
        main { service.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        waitFor("calculator display", 5_000) { calculatorResult() != null }
    }

    private fun seedCalculator() {
        fun press(button: String, action: Int = Node.ACTION_CLICK) {
            val node = calculatorNodes().single { it.viewIdResourceName == "$calculator:id/btn_$button" }
            check(node.isEnabled && node.actionList.any { it.id == action } && node.performAction(action))
        }
        fun display() = calculatorNodes()
            .filter { it.viewIdResourceName in setOf("$calculator:id/formula", "$calculator:id/result") }
            .map { it.text?.toString() }.toList()
        automation.waitForIdle(200, 3_000)
        if (calculatorResult() != "0") press("clear", Node.ACTION_LONG_CLICK)
        waitFor("empty calculator", 5_000) { calculatorResult() == "0" }
        for (button in listOf("1", "2", "1", "multiply", "3", "equals")) {
            val before = display()
            press(button)
            waitFor("calculator key update", 2_000) { display() != before }
        }
        waitFor("calculator seed result", 5_000) { calculatorResult() == "363" }
    }

    private fun prepareCalculator(service: NavService, grant: Grant61, report: Bundle) {
        openCalculator(service)
        seedCalculator()
        report.putBoolean("nativeCalculatorSeeded", true)
        val profile = MilaProfile(origin, "A".repeat(43), false, processor = recipient,
            identityServer90 = true, access96 = Access96.DEV)
        val task = Task50("Odczytaj bieżący wynik z Kalkulatora.", Apps60.grants(targetContext, profile.access96)).apply {
            supports70 = true
            acceptControl101(SystemClock.elapsedRealtime())
        }
        FirstOffer(origin).use { offer ->
            start(service, profile, task, grant.alias, client = offer::client)
            waitFor("calculator labels-only offer", 6_000) { offer.received }
            val screen = offer.screen()
            check(screen.getString("app") == grant.alias && screen.getString("image").isEmpty() && !screen.getBoolean("dialog"))
            val nodes = screen.getJSONArray("nodes")
            val sources = main { calculatorSources(service) }
            val labels = sources.map { it.label }.toSet()
            val matching = sources.all { source -> (0 until nodes.length()).count { source.matches(nodes.getJSONObject(it)) } == 1 }
            report.putBoolean("calculatorReopenedAtZero", calculatorResult() == "0")
            report.putBoolean("calculatorDisplayAndToolDisclosed", matching)
            check((0 until nodes.length()).all { nodes.getJSONObject(it).getJSONArray("ops").length() == 0 })
            main { check(checkNotNull(stopButton(service)).performAction(Node.ACTION_CLICK)) }
            waitFor("calculator STOP", 3_000) { main { service.run60 == null } }
            val stopped = localControlLog().last { it.startsWith("stopReason=") } == "stopReason=PANEL"
            report.putBoolean("calculatorOfflineStop", stopped)
            check(stopped)
            check(labels.size == 2 && AdvancedNavigation102Check.calculatorTool in labels &&
                labels.any { it in AdvancedNavigation102Check.calculatorValues } && matching)
        }
        seedCalculator()
    }

    private fun reproduceCalculatorHandoff(service: NavService, grants: List<Grant61>, report: Bundle) {
        openCalculator(service)
        seedCalculator()
        val key = grants.single { it.pkg == calculator }.alias
        val profile = MilaProfile(origin, "A".repeat(43), false, processor = recipient,
            identityServer90 = true, access96 = Access96.DEV)
        val task = Task50(AdvancedNavigation102Check.calculatorQuestion, Apps60.grants(targetContext, profile.access96)).apply {
            supports70 = true
            acceptControl101(SystemClock.elapsedRealtime())
        }
        // A local plan reaches the same first window as the live five-step task.
        // The adapter captures the first offer and never supplies a decision.
        val steps = listOf(
            Subgoal61("stopwatch", "clock", "Sprawdź wskazanie i stan stopera."),
            Subgoal61("result", key, "Odczytaj wartość wyświetlacza.", listOf("stopwatch")),
            Subgoal61("tool", key, "Odczytaj nazwę dodatkowego narzędzia.", listOf("result")),
            Subgoal61("timer", "clock", "Sprawdź stan minutnika.", listOf("tool")),
            Subgoal61("alarm", "clock", "Sprawdź stan widocznego alarmu.", listOf("timer"))
        )
        val scope = Scope61.fromPlan(steps, "clock", grants.associateBy { it.alias }, task.controlCeiling101)
        val samples = mutableListOf<String>()
        val beginning = SystemClock.elapsedRealtime()
        FirstOffer(origin).use { offer ->
            start(service, profile, task, "clock", reviewedScope = scope, client = offer::client)
            var previous: String? = null
            waitFor("calculator to clock handoff", 10_000) {
                val metadata = main {
                    service.windows.sortedByDescending { it.layer }.joinToString(",") { window ->
                        val type = when (window.type) {
                            Window.TYPE_APPLICATION -> "app"
                            Window.TYPE_ACCESSIBILITY_OVERLAY -> "overlay"
                            Window.TYPE_SYSTEM -> "system"
                            else -> "other"
                        }
                        val owner = if (type in setOf("app", "overlay")) {
                            when (window.getRoot(0)?.packageName?.toString()) {
                                clock -> "clock"
                                calculator -> "calculator"
                                targetContext.packageName -> "qa"
                                null -> "absent"
                                else -> "other"
                            }
                        } else "-"
                        "$type/$owner/${if (window.isActive) "A" else "-"}${if (window.isFocused) "F" else "-"}"
                    }
                }
                if (metadata != previous) {
                    samples += "${SystemClock.elapsedRealtime() - beginning}:$metadata"
                    previous = metadata
                }
                offer.received || main { service.run60 == null }
            }
            if (offer.received) {
                val screen = offer.screen()
                check(screen.getString("app") == "clock" && screen.getString("image").isEmpty())
                main { check(checkNotNull(stopButton(service)).performAction(Node.ACTION_CLICK)) }
                waitFor("calculator handoff STOP", 3_000) { main { service.run60 == null } }
            }
            report.putString("calculatorHandoffWindows", samples.joinToString(";"))
            report.putBoolean("calculatorHandoffFirstClockOffer", offer.received)
            val log = localControlLog()
            report.putString("calculatorHandoffWindowFailure", log.lastOrNull { it.startsWith("windowFailure=") }.orEmpty())
            val stop = log.lastOrNull { it.startsWith("stopReason=") }.orEmpty()
            report.putString("calculatorHandoffStop", stop)
            check(offer.received && stop == "stopReason=PANEL")
        }
    }

    private class FirstOffer(origin: String) : AutoCloseable {
        private val offered = CountDownLatch(1)
        private val release = CountDownLatch(1)
        private val packet = ByteArrayOutputStream()
        private val gate = object : HttpURLConnection(URL(origin + "/v2/agent")) {
            override fun connect() = Unit
            override fun usingProxy() = false
            override fun disconnect() = this@FirstOffer.close()
            override fun getOutputStream() = packet
            override fun getResponseCode(): Int {
                offered.countDown()
                release.await(10, TimeUnit.SECONDS)
                throw java.io.IOException("No provider in the offline calculator check")
            }
        }

        val received get() = offered.count == 0L

        fun client(profile: MilaProfile) = MilaClient(profile) { path ->
            check(path == "/v2/agent")
            gate
        }

        fun screen(): JSONObject {
            check(received)
            return JSONObject(packet.toString(Charsets.UTF_8.name())).getJSONObject("screen")
        }

        override fun close() { release.countDown() }
    }

    private fun clockTab(title: String) = clockNodes().any {
        it.isSelected && it.isVisibleToUser && it.contentDescription?.toString() == title
    }

    private fun clockHasZero(): Boolean {
        val fields = clockNodes().filter { it.isVisibleToUser }
            .associate { it.viewIdResourceName to it.text?.toString() }
        return fields["$clock:id/stopwatch_time_text"] == "0" &&
            fields["$clock:id/stopwatch_hundredths_text"] == "00"
    }

    private fun clockNodes(): Sequence<Node> {
        val root = automation.rootInActiveWindow ?: return emptySequence()
        return if (root.packageName?.toString() == clock) root.descendants() else emptySequence()
    }

    private fun Node.descendants(): Sequence<Node> = sequence {
        yield(this@descendants)
        for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.descendants()) }
    }

    private fun localControlLog(): List<String> = automation
        .executeShellCommand("logcat -d --pid=${Process.myPid()} -s -v raw MilaAndroid:I")
        .let { ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().use { reader -> reader.readLines() } }

    private fun waitFor(label: String, timeout: Long, condition: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < until) {
            if (condition()) return
            SystemClock.sleep(80)
        }
        error("Timed out waiting for $label")
    }

    private fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        test.runOnMainSync { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
}
