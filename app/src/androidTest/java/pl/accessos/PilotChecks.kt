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
    private var screenLab: String? = null

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        cloud045 = arguments?.getString("cloud045") == "yes"
        mobile = arguments?.getString("mobile") == "yes"
        inputDiagnostics = arguments?.getString("inputDiagnostics") == "yes"
        stopMatrix = arguments?.getString("stopMatrix") == "yes"
        screenLab = arguments?.getString("screenLab")
        suites = arguments?.getString("suites").orEmpty().split(',')
        start()
    }

    override fun onStart() {
        val report = Bundle()
        val ok = runCatching {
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
        ok.exceptionOrNull()?.let { report.putString("problem", it.stackTraceToString().take(2000)) }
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
