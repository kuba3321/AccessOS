package pl.accessos

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.view.View
import org.junit.runner.JUnitCore

// Installed only on the QA emulator. No debug intents or test commands in the app.
class PilotChecks : Instrumentation() {
    private lateinit var suites: List<String>

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        suites = arguments?.getString("suites").orEmpty().split(',')
        start()
    }

    override fun onStart() {
        val report = Bundle()
        val ok = runCatching {
            val tests = suites.map { name ->
                require(name.matches(Regex("[A-Za-z0-9]+Test")))
                Class.forName("pl.accessos.$name")
            }
            val result = JUnitCore.runClasses(*tests.toTypedArray())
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
