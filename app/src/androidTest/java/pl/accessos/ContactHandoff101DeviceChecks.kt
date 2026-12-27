package pl.accessos

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo

/** Run by name on an account-free, disposable AOSP AVD. Only opens the dial pad or SMS composer. */
internal object ContactHandoff101DeviceChecks {
    private const val NUMBER = "+12025550129"
    private const val BODY = "Fikcyjna wiadomość próbna AccessOS."

    fun run(host: Instrumentation, report: Bundle, channel: ContactChannel101) {
        val context = host.targetContext
        val expected = when (channel) {
            ContactChannel101.PHONE -> "com.android.dialer"
            ContactChannel101.SMS -> "com.android.messaging"
            ContactChannel101.WHATSAPP -> error("The offline AOSP test only supports Phone and SMS")
        }
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
        check(context.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null)
        for (permission in listOf(Manifest.permission.INTERNET, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS)) {
            check(context.checkSelfPermission(permission) == PackageManager.PERMISSION_DENIED)
        }

        val phone = ContactPhone101(ContactPerson101(1L, "Fikcyjna Wrzos"), 1L, NUMBER, "komórkowy")
        val body = if (channel == ContactChannel101.SMS) BODY else ""
        val route = checkNotNull(Contact101.route(context, channel)) { "No available AOSP handoff app" }
        check(route.component.packageName == expected) { "Use the default AOSP handoff app for this check" }
        val handoff = checkNotNull(ContactHandoff101.create(phone, channel, body, SystemClock.elapsedRealtime(), route.label))
        val blocked = checkNotNull(ContactHandoff101.create(phone, channel, body, SystemClock.elapsedRealtime(), route.label))
        check(blocked.consume(phone, SystemClock.elapsedRealtime()) == null)
        // The JVM tests exercise interrupted and stale versions. This probe grants a synthetic
        // readback completion and verifies the genuine Android destination without audio capture.
        check(handoff.played(true, SystemClock.elapsedRealtime()))
        val draft = checkNotNull(handoff.consume(phone, SystemClock.elapsedRealtime()))
        check(handoff.consume(phone, SystemClock.elapsedRealtime()) == null)
        check(Contact101.intent(context, draft, route.copy(label = "Inna fikcyjna aplikacja")) == null)
        val panel = host.startActivitySync(Intent(context, ContactActivity101::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val automation = host.uiAutomation
        val info = automation.serviceInfo
        val previousFlags = info.flags
        try {
            info.flags = previousFlags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
            host.waitForIdleSync()
            checkNotNull(Contact101.intent(panel, draft, route)).let { intent ->
                check(intent.component == route.component)
                check(intent.action == if (channel == ContactChannel101.PHONE) Intent.ACTION_DIAL else Intent.ACTION_SENDTO)
                check(intent.data?.schemeSpecificPart == NUMBER)
                check(intent.getStringExtra("sms_body").orEmpty() == body)
                host.runOnMainSync { panel.startActivity(intent) }
            }
            val deadline = SystemClock.elapsedRealtime() + 12_000
            val digits = NUMBER.filter(Char::isDigit)
            var observed = false
            while (!observed && SystemClock.elapsedRealtime() < deadline) {
                observed = automation.windows.asSequence().mapNotNull { it.root }
                    .filter { it.packageName?.toString() == expected && it.isVisibleToUser }
                    .any { root ->
                        val text = visibleLabels(root)
                        val numberShown = text.any {
                            val actual = it.filter(Char::isDigit)
                            actual == digits || actual == digits.drop(1)
                        }
                        numberShown && (body.isEmpty() || text.any { it == body })
                    }
                if (!observed) SystemClock.sleep(120)
            }
            check(observed) { "AOSP app did not show the expected fictional number and draft" }
            report.putString("contact101Handoff", "PASS ${channel.name} AOSP foreground view, synthetic readback, no final action")
        } finally {
            val restored = automation.serviceInfo
            restored.flags = previousFlags
            automation.serviceInfo = restored
            host.runOnMainSync { panel.finishAndRemoveTask() }
        }
    }

    private fun visibleLabels(root: AccessibilityNodeInfo): List<String> {
        val remaining = ArrayDeque<AccessibilityNodeInfo>()
        val result = mutableListOf<String>()
        remaining.add(root)
        var scanned = 0
        while (remaining.isNotEmpty() && scanned++ < 600) {
            val node = remaining.removeFirst()
            if (!node.isVisibleToUser) continue
            node.text?.toString()?.let(result::add)
            node.contentDescription?.toString()?.let(result::add)
            for (index in 0 until node.childCount) node.getChild(index)?.let(remaining::addLast)
        }
        return result
    }
}
