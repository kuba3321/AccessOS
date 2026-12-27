package pl.accessos

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import org.junit.runner.JUnitCore

// Installed only on the QA emulator. No debug intents or test commands in the app.
class PilotChecks : Instrumentation() {
    private lateinit var suites: List<String>
    private var mobile = false
    private var cloud045 = false
    private var inputDiagnostics = false
    private var stopMatrix = false
    private var calendarWire: String? = null
    private var editorWire: String? = null
    private var screenLab: String? = null
    private var navigation102: String? = null
    private var acceptance104: String? = null
    private var projection170=false
    private var serial111: String? = null
    private var nav111: String? = null
    private var page111: String? = null
    private var correction129: String? = null
    private var recovery134: String? = null
    private var argumentsStroke170=false
    private var hold174:String?=null
    private var public175:String?=null
    private var manual175:String?=null
    private var text166: String? = null
    private var a4166: String? = null
    private var voiceImage168: String? = null
    private var pause178: String? = null
    private var source111 = "clock"

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        cloud045 = arguments?.getString("cloud045") == "yes"
        mobile = arguments?.getString("mobile") == "yes"
        inputDiagnostics = arguments?.getString("inputDiagnostics") == "yes"
        stopMatrix = arguments?.getString("stopMatrix") == "yes"
        screenLab = arguments?.getString("screenLab")
        navigation102 = arguments?.getString("navigation102")
        acceptance104 = arguments?.getString("acceptance104")
        projection170=arguments?.getString("projection170")=="yes"
        serial111 = arguments?.getString("serial111")
        nav111 = arguments?.getString("nav111")
        if (arguments?.containsKey("correction129")==true) correction129=arguments.getString("correction129").orEmpty()
        if (arguments?.containsKey("recovery134")==true) recovery134=arguments.getString("recovery134").orEmpty()
        argumentsStroke170=arguments?.getString("stroke170")=="one-swipe"
        hold174=arguments?.getString("hold174")
        public175=arguments?.getString("public175")
        manual175=arguments?.getString("manual175")
        if (arguments?.containsKey("text166")==true) text166=arguments.getString("text166").orEmpty()
        if (arguments?.containsKey("a4166")==true) a4166=arguments.getString("a4166").orEmpty()
        if (arguments?.containsKey("voiceImage168")==true) voiceImage168=arguments.getString("voiceImage168").orEmpty()
        if (arguments?.containsKey("pause178")==true) pause178=arguments.getString("pause178").orEmpty()
        if (arguments?.containsKey("page111")==true) page111=arguments.getString("page111").orEmpty()
        if (arguments?.containsKey("source111")==true) source111=arguments.getString("source111").orEmpty()
        calendarWire = arguments?.getString("calendar101Wire")
        editorWire = arguments?.getString("editor101Wire")
        suites = arguments?.getString("suites").orEmpty().split(',')
        start()
    }

    override fun onStart() {
        val report = Bundle()
        val ok = runCatching {
            if(pause178!=null)check(pause178=="yes" && voiceImage168=="yes" && !cloud045 &&
                !projection170 && !inputDiagnostics && !stopMatrix && screenLab==null && navigation102==null &&
                calendarWire==null && editorWire==null && public175==null && manual175==null && hold174==null)
            check(!argumentsStroke170 || text166=="yes" && voiceImage168==null)
            if(public175!=null || manual175!=null || suites==listOf("PublicWeb175Test") || suites==listOf("Manual175Test")) {
                val local=suites==listOf("Manual175Test") && manual175 in setOf("one-scroll","one-search") && public175==null
                check(local || suites==listOf("PublicWeb175Test") && public175=="https-only" && manual175==null)
                check(serial111=="emulator-5586" && !cloud045 && hold174==null && !argumentsStroke170 &&
                    !projection170 && acceptance104==null && nav111==null && text166==null &&
                    a4166==null && voiceImage168==null && page111==null && correction129==null && recovery134==null)
                PublicWeb175Check.run(this,report,local,search176=manual175=="one-search")
                return@runCatching
            }
            if (hold174!=null || suites==listOf("Hold174Test")) {
                check(suites==listOf("Hold174Test") && hold174=="once" && serial111=="emulator-5586" &&
                    source111==ExternalApp109.TOUCH.key && !cloud045 && !argumentsStroke170 &&
                    !projection170 && acceptance104==null && nav111==null && text166==null &&
                    a4166==null && voiceImage168==null && page111==null && correction129==null && recovery134==null)
                Acceptance104(this,report).run(source111+"_inspect",frame116=ExternalApp109.TOUCH,hold174=true)
                return@runCatching
            }
            if (voiceImage168!=null) {
                val sources=if(pause178=="yes")setOf(ExternalApp109.PERIOD.key,ExternalApp109.DEFENCE.key,ExternalApp109.HOURS.key)
                    else setOf(ExternalApp109.HOURS.key,ExternalApp109.DEFENCE.key)
                check(voiceImage168=="yes" && suites==listOf("OwnerTrial111Test") &&
                    BuildConfig.BUILD_TYPE=="mobileQa" && serial111=="emulator-5586" && nav111=="yes" &&
                    source111 in sources &&
                    page111==null && correction129==null && recovery134==null && acceptance104==null &&
                    text166==null && a4166==null)
                OwnerTrial111(this,report).run(true,source111,voiceImage168=true,pause178=pause178=="yes")
                return@runCatching
            }
            if (text166!=null || a4166!=null) {
                check(text166=="yes" && (a4166==null || a4166=="yes") && suites==listOf("OwnerTrial111Test") &&
                    BuildConfig.BUILD_TYPE=="mobileQa" && serial111=="emulator-5586" && nav111=="no" &&
                    page111==null && correction129==null && recovery134==null && acceptance104==null)
                check(source111!=ExternalApp109.TOUCH.key || a4166==null && argumentsStroke170)
                check(!argumentsStroke170 || source111==ExternalApp109.TOUCH.key)
                OwnerTrial111(this,report).run(false,source111,text166=true,a4166=a4166=="yes")
                return@runCatching
            }
            if (page111!=null) check(page111=="yes" && suites==listOf("OwnerTrial111Test") &&
                source111==ExternalApp109.HOURS.key && nav111=="no" && acceptance104==null)
            if (recovery134!=null) check(recovery134=="yes" && page111=="yes" && correction129==null)
            if (correction129!=null) check(correction129=="yes" && suites==listOf("OwnerTrial111Test") &&
                source111==ExternalApp109.DEFENCE.key && nav111=="yes" && page111==null && acceptance104==null)
            if (suites==listOf("ReturnFromControlTest")) {
                check(BuildConfig.BUILD_TYPE=="mobileQa" && serial111=="emulator-5576" && acceptance104==null)
                MilaMobileChecks.returnFromControl(this,report)
                return@runCatching
            }
            if (suites==listOf("PixelContract116Test") || suites==listOf("Read129ClientTest")) {
                check(BuildConfig.BUILD_TYPE=="mobileQa" && serial111=="emulator-5576" && acceptance104==null)
                val result=if(suites==listOf("Read129ClientTest"))JUnitCore.runClasses(Read129ClientTest::class.java)
                    else JUnitCore.runClasses(DevImage116Test::class.java, PostGesturePixelsTest::class.java)
                report.putInt("tests",result.runCount)
                report.putInt("failures",result.failureCount)
                result.failures.take(5).forEachIndexed { index,f ->
                    val frame=f.exception.stackTrace.firstOrNull { it.className.startsWith("pl.accessos.") }
                    report.putString("failure$index",f.description.methodName+" "+f.exception.javaClass.simpleName+
                        " "+frame?.fileName+" "+frame?.lineNumber)
                }
                check(result.wasSuccessful() && result.runCount>0 && result.ignoreCount==0)
                return@runCatching
            }
            if (suites==listOf("Trace132Test")) {
                check(serial111=="emulator-5576" && source111==ExternalApp109.TOUCH.key &&
                    acceptance104==null && nav111==null)
                Acceptance104(this,report).run(source111+"_inspect",frame116=ExternalApp109.TOUCH,trace132=true)
                return@runCatching
            }
            if ("Frame116Test" in suites) {
                check(suites.size==1 && serial111=="emulator-5576" && acceptance104==null && nav111==null)
                val app = Frame116.apps.single { it.key == source111 }
                Acceptance104(this,report).run(app.key+"_inspect",frame116=app)
                return@runCatching
            }
            if (suites==listOf("Gesture115Test")) {
                check(serial111=="emulator-5576" && acceptance104==null)
                Acceptance104(this,report).run("atlas107_inspect",gesture115=true)
                return@runCatching
            }
            if (suites==listOf("OwnerTrial111Test")) {
                check(serial111=="emulator-5576" && nav111 in setOf("yes","no"))
                OwnerTrial111(this,report).run(nav111=="yes",source111,page111=="yes",correction129=="yes",
                    recovery134=="yes")
                return@runCatching
            }
            if (suites==listOf("OwnerMic110Test")) {
                OwnerMic110Checks.run(this,report)
                return@runCatching
            }
            if (suites==listOf("Recovery180Test")) {
                check(serial111=="emulator-5586" && BuildConfig.BUILD_TYPE=="mobileQa" && !cloud045 &&
                    !argumentsStroke170 && nav111==null && voiceImage168==null && android.provider.Settings.Global.getInt(
                        targetContext.contentResolver,android.provider.Settings.Global.AIRPLANE_MODE_ON,0)==1)
                Recovery180Test().verify()
                report.putString("recovery180","VERIFIED")
                return@runCatching
            }
            if (suites==listOf("VoicePacket179Test")) {
                check(serial111=="emulator-5586" && BuildConfig.BUILD_TYPE=="mobileQa" && !cloud045 &&
                    !argumentsStroke170 && nav111==null && voiceImage168==null && android.provider.Settings.Global.getInt(
                        targetContext.contentResolver,android.provider.Settings.Global.AIRPLANE_MODE_ON,0)==1)
                VoicePacket179Test().verify()
                report.putString("voiceWire179","VERIFIED")
                return@runCatching
            }
            if (suites==listOf("Fresh177Test")) {
                check(serial111=="emulator-5586" && !cloud045 && !argumentsStroke170 &&
                    nav111==null && voiceImage168==null && android.provider.Settings.Global.getInt(
                        targetContext.contentResolver,android.provider.Settings.Global.AIRPLANE_MODE_ON,0)==1)
                Fresh177Test().replayBarrier()
                report.putString("fresh177","VERIFIED")
                return@runCatching
            }
            if (suites==listOf("SearchPacket176Test")) {
                check(serial111=="emulator-5586" && !cloud045 && !argumentsStroke170 &&
                    nav111==null && voiceImage168==null && android.provider.Settings.Global.getInt(
                        targetContext.contentResolver,android.provider.Settings.Global.AIRPLANE_MODE_ON,0)==1)
                SearchPacket176Test().writeOnlyOffersBindTheReplyAndNeverSerializeTheEditor()
                report.putString("searchWire176","VERIFIED")
                return@runCatching
            }
            if (suites==listOf("Broad172Test")) {
                check(serial111=="emulator-5586" && BuildConfig.BUILD_TYPE=="mobileQa" &&
                    !cloud045 && !projection170 && acceptance104==null && nav111==null)
                Broad172Checks.run(this,report)
                return@runCatching
            }
            if (suites==listOf("LocalWindow109Test")) {
                LocalWindow109Checks.run(this,report)
                return@runCatching
            }
            if (suites==listOf("Whole171Test")) {
                check(serial111=="emulator-5586" && BuildConfig.BUILD_TYPE=="mobileQa" &&
                    !projection170 && acceptance104==null && nav111==null)
                OwnerTrial111(this,report).whole171()
                return@runCatching
            }
            if (suites==listOf("Surface170Test")) {
                check(serial111=="emulator-5586")
                OwnerTrial111(this,report).surface170(source111,projection170)
                return@runCatching
            }
            if (suites==listOf("ProtectedWindow181Test")) {
                check(serial111=="emulator-5586" && source111==ExternalApp109.STOIC.key &&
                    !cloud045 && !projection170 && acceptance104==null && nav111==null)
                OwnerTrial111(this,report).surface170(source111,projection=false,read173=true,protected181=true)
                return@runCatching
            }
            if(suites==listOf("Recheck185Test")) {
                check(serial111=="emulator-5586" && source111==ExternalApp109.HOURS.key &&
                    !cloud045 && !projection170 && acceptance104==null && nav111==null)
                OwnerTrial111(this,report).surface170(source111,projection=false,read173=true,recheck185=true)
                return@runCatching
            }
            if (suites==listOf("WindowRead173Test")) {
                check(serial111=="emulator-5586" && source111 in setOf(ExternalApp109.HOURS.key,ExternalApp109.STOIC.key) &&
                    !cloud045 && !projection170 && acceptance104==null && nav111==null)
                OwnerTrial111(this,report).surface170(source111,projection=false,read173=true)
                return@runCatching
            }
            if (suites==listOf("WebWindow170Test")) {
                check(serial111=="emulator-5586")
                OwnerTrial111(this,report).web170()
                return@runCatching
            }
            if (suites==listOf("NativeControls108Test")) {
                NativeControls108Checks.run(this,report)
                return@runCatching
            }
            // Debug has no endpoint. Run only these intercepted transports on offline QA.
            if (suites==listOf("IsolatedClient158Test")) {
                val ctx = targetContext
                check(BuildConfig.BUILD_TYPE == "mobileQa" && ctx.packageName == "pl.accessos.qa" &&
                    android.os.Build.HARDWARE in setOf("ranchu","goldfish") &&
                    MilaEndpoint.valid(BuildConfig.MILA_ORIGIN) && !MilaVault.configured(ctx) &&
                    android.provider.Settings.Global.getInt(ctx.contentResolver,
                        android.provider.Settings.Global.AIRPLANE_MODE_ON,0) == 1 &&
                    checkNotNull(ctx.getSystemService(android.net.ConnectivityManager::class.java)).activeNetwork == null &&
                    ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED)
                val result = JUnitCore.runClasses(Owner106ClientTest::class.java,
                    OwnerConsent106Test::class.java, MailReadingHttp102Test::class.java)
                report.putInt("tests",result.runCount)
                report.putInt("failures",result.failureCount)
                report.putInt("assumptions",result.assumptionFailureCount)
                result.failures.take(5).forEachIndexed { index,f ->
                    val at=f.exception.stackTrace.firstOrNull { it.className.startsWith("pl.accessos.") }
                    report.putString("failure$index",f.description.methodName+" "+f.exception.javaClass.simpleName+
                        " "+at?.fileName+" "+at?.lineNumber)
                }
                check(result.wasSuccessful() && result.runCount>0 && result.ignoreCount==0 && result.assumptionFailureCount==0)
                return@runCatching
            }
            if (suites==listOf("ScreenOcr105DeviceTest")) {
                ScreenOcr105DeviceChecks.run(this,report)
                return@runCatching
            }
            acceptance104?.let {
                if(it.substringBefore('_') in setOf(ExternalApp109.STOIC.key,ExternalApp109.PERIOD.key))
                    check(serial111=="emulator-5586" && it.endsWith("_inspect"))
                Acceptance104(this, report).run(it)
                return@runCatching
            }
            if (suites==listOf("VoiceProbe103Test")) {
                VoiceProbe103.run(this, report)
                return@runCatching
            }
            navigation102?.let {
                Navigation102Checks.run(this, report, it)
                return@runCatching
            }
            if (suites==listOf("AgendaVoice101Test")) {
                AgendaVoice101Checks.run(this, report)
                return@runCatching
            }
            if (suites==listOf("VoiceTool102Test")) {
                Voice101CloudTest.run(this,report,true)
                return@runCatching
            }
            if (suites==listOf("ContactVoice102CloudTest")) {
                AgendaVoice101Checks.run(this, report, contact = true)
                return@runCatching
            }
            if (suites==listOf("ContactConversation102Test")) {
                ContactConversation102Checks.run(this, report)
                return@runCatching
            }
            if (suites==listOf("Voice101CloudTest")) {
                Voice101CloudTest.run(this,report)
                return@runCatching
            }
            if (cloud045) {
                check(runCatching { CloudChecks045.run(this,report) }.isSuccess) { "Cloud QA failed" }
                return@runCatching
            }
            if (stopMatrix) {
                StopChecks.run(this, report)
                report.putString("matrix","PASS")
                return@runCatching
            }
            if (mobile) {
                check(targetContext.checkSelfPermission(android.Manifest.permission.INTERNET) ==
                    PackageManager.PERMISSION_GRANTED)
                MilaMobileChecks.run(this, report)
                return@runCatching
            }
            check(targetContext.checkSelfPermission(android.Manifest.permission.INTERNET) ==
                PackageManager.PERMISSION_DENIED)
            if (suites == listOf("Reminder101AlarmTest") || suites == listOf("Reminder101NotificationDeniedTest")) {
                Reminder101AlarmChecks.run(this, report, granted = suites == listOf("Reminder101AlarmTest"))
                return@runCatching
            }
            if (suites == listOf("CalendarProposal101ProviderTest") || suites == listOf("CalendarProposal101PermissionDeniedTest")) {
                CalendarProposal101Checks.run(this, report, granted = suites == listOf("CalendarProposal101ProviderTest"),
                    wire = calendarWire)
                return@runCatching
            }
            if (suites == listOf("LocalVoice101PlaybackTest")) {
                LocalVoice101PlaybackCheck.run(this,report)
                return@runCatching
            }
            if (suites == listOf("Contact101ProviderTest") || suites == listOf("Contact101PermissionDeniedTest")) {
                Contact101ProviderChecks.run(this, report, granted = suites == listOf("Contact101ProviderTest"))
                return@runCatching
            }
            if (suites == listOf("ContactVoice102DeviceTest")) {
                ContactVoice102DeviceChecks(this).run(report)
                return@runCatching
            }
            if (suites == listOf("PdfAvailability101Test")) {
                Agenda101ProviderChecks.run(this,report,granted=true,document=true)
                return@runCatching
            }
            if (suites == listOf("PdfScan102DeviceTest") || suites == listOf("PdfScan102VoiceDeviceTest")) {
                PdfScan102DeviceChecks(this, voiceQuestion = suites == listOf("PdfScan102VoiceDeviceTest")).run(report)
                return@runCatching
            }
            if (suites == listOf("Agenda101ProviderTest") || suites == listOf("Agenda101PermissionDeniedTest")) {
                Agenda101ProviderChecks.run(this, report, granted = suites == listOf("Agenda101ProviderTest"), wire = calendarWire)
                return@runCatching
            }
            if (suites==listOf("Editor101Test")) {
                Editor101Checks.run(this, report,editorWire)
                return@runCatching
            }
            if (suites==listOf("Notice101Test")) {
                Notice101Checks.run(this, report)
                return@runCatching
            }
            if (suites==listOf("Reading101OfflineTest")) {
                Reading101OfflineTest.run(this,report)
                return@runCatching
            }
            if (suites==listOf("Contact101DialerTest") || suites==listOf("Contact101SmsTest")) {
                ContactHandoff101DeviceChecks.run(this,report,
                    if(suites==listOf("Contact101DialerTest")) ContactChannel101.PHONE else ContactChannel101.SMS)
                return@runCatching
            }
            if (suites==listOf("Document100OfflineTest")) {
                Document100OfflineTest.run(this, report)
                return@runCatching
            }
            if (suites==listOf("Identity94OfflineTest")) {
                Identity94OfflineTest.run(this, report)
                return@runCatching
            }
            if (inputDiagnostics) {
                InputChecks044.run(this, report)
                return@runCatching
            }
            screenLab?.let {
                require(it == "allowed" || it == "denied")
                ScreenLabChecks.run(this, it == "allowed")
                report.putString("screenLab", "PASS " + it)
                return@runCatching
            }
            val tests = suites.map { name ->
                require(name.matches(Regex("[A-Za-z0-9]+Test")))
                Class.forName("pl.accessos.$name")
            }
            PhoneToolsChecks.target = targetContext
            DeviceToolsChecks.target = targetContext
            DuplexChecks.target = targetContext
            val result = JUnitCore.runClasses(*tests.toTypedArray(), PhoneToolsChecks::class.java, BridgeChecks::class.java,
                DuplexChecks::class.java, DeviceToolsChecks::class.java)
            report.putString("duplex_effects", DuplexChecks.effects())
            report.putString("suite", suites.joinToString())
            report.putInt("tests", result.runCount)
            report.putInt("failures", result.failureCount)
            report.putInt("skipped", result.ignoreCount)
            check(result.runCount > 0 && result.wasSuccessful() && result.ignoreCount == 0) {
                result.failures.take(5).joinToString { it.toString() }
            }
            checkStopButton()
            report.putString("delayed_stop", "PASS")
            report.putString("pilot", "PASS")
        }
        ok.exceptionOrNull()?.let {
            // Fixture parse errors and transport exceptions may contain input data.
            if (suites==listOf("PublicWeb175Test") || public175!=null || manual175!=null || suites==listOf("Manual175Test")) {
                val at=it.stackTrace.firstOrNull { f -> f.className.startsWith("pl.accessos.") }
                report.putString("problem","Public web check stopped at "+at?.fileName+" "+at?.lineNumber)
            } else if (suites==listOf("OwnerTrial111Test")) {
                val line=it.stackTrace.firstOrNull { frame -> frame.fileName=="OwnerTrial111.kt" }?.lineNumber
                report.putString("problem","Owner trial stopped at "+(line ?: "unknown"))
            } else if (suites==listOf("OwnerMic110Test")) {
                val line=it.stackTrace.firstOrNull { frame -> frame.fileName=="OwnerMic110Checks.kt" }?.lineNumber
                report.putString("problem","Owner consent check stopped at "+(line ?: "unknown"))
            } else if (suites==listOf("Broad172Test")) {
                val line=it.stackTrace.firstOrNull { frame -> frame.fileName=="Broad172Checks.kt" }?.lineNumber
                report.putString("problem","Broad consent check stopped at "+(line ?: "unknown"))
            } else if (suites==listOf("Recheck185Test") || suites==listOf("WindowRead173Test") || suites==listOf("ProtectedWindow181Test")) {
                val cause=it.cause ?: it
                report.putString("reason173",cause.javaClass.simpleName)
                val at=cause.stackTrace.firstOrNull { frame -> frame.className.startsWith("pl.accessos.") }
                report.putString("problem","Window read stopped at "+at?.fileName+" "+at?.lineNumber)
            } else if (suites==listOf("Trace132Test") || suites==listOf("Hold174Test")) {
                val at=it.stackTrace.firstOrNull { f -> f.className.startsWith("pl.accessos.") }
                report.putString("problem","Trace stopped at "+at?.fileName+" "+at?.lineNumber)
            } else if ("Frame116Test" in suites) {
                report.putString("problem","Frame check stopped")
            } else if (suites==listOf("Gesture115Test")) {
                report.putString("problem","Gesture check stopped")
            } else if (suites==listOf("LocalWindow109Test")) {
                report.putString("problem","Local window check stopped")
            } else if (suites==listOf("NativeControls108Test")) {
                val line=it.stackTrace.firstOrNull { frame -> frame.fileName=="NativeControls108Checks.kt" }?.lineNumber
                report.putString("problem","Native controls check stopped at "+(line ?: "unknown"))
            } else if (acceptance104 != null) {
                val location = it.stackTrace.firstOrNull { frame -> frame.fileName == "Acceptance104.kt" }
                report.putString("problem", "Acceptance check stopped at " + (location?.lineNumber ?: "unknown"))
            } else if (suites==listOf("VoiceProbe103Test")) {
                val line=it.stackTrace.firstOrNull { frame -> frame.fileName=="VoiceProbe103.kt" }?.lineNumber
                report.putString("problem","VoiceProbe103 failed at "+(line ?: "unknown"))
            } else report.putString("problem", it.stackTraceToString().take(2000))
        }
        finish(if (ok.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, report)
    }

    private fun checkStopButton() {
        val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            var failure: Throwable? = null
            runOnMainSync {
                runCatching {
                    val labels = arrayListOf<View>()
                    HomeView(activity, source = DialogueSource.GEMINI)
                        .findViewsWithText(labels, "Google Gemini", View.FIND_VIEWS_WITH_TEXT)
                    check(labels.size == 1)
                    val root = activity.window.decorView
                    fun node(prefix: String): View {
                        val matches = arrayListOf<View>()
                        root.findViewsWithText(matches, prefix, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                        return matches.single { it.isShown && it.contentDescription.toString().startsWith(prefix) }
                    }
                    val stop = node("Stop. Zatrzymaj")
                    check(stop.performClick())
                    val talk = node("Mów. Uruchom mikrofon")
                    check(stop !== talk && !stop.isShown)
                    check(!stop.performClick()) // delayed accessibility click
                    check(!talk.performClick()) // immediate second tap
                    check(talk.isShown && !stop.isShown)
                }.onFailure { failure = it }
            }
            failure?.let { throw it }
        } finally {
            runOnMainSync { activity.finish() }
        }
    }
}
