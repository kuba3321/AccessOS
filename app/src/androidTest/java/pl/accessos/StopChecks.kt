package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// Only in the test APK. Exercise the real panel, session and player, controlled input and HTTP.
internal object StopChecks {
    fun run(test: Instrumentation, report: Bundle) {
        check(Build.HARDWARE in setOf("ranchu", "goldfish") && test.targetContext.packageName == "pl.accessos.qa")
        val host = test.startActivitySync(Intent(test.targetContext,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            test.runOnMainSync { LiveSetup.interruptHome?.invoke() }
            val profile = MilaProfile("https://mila-test.run.app","A".repeat(43),false)
            repeat(10) { index ->
                for (phase in listOf("ear","work","wait","speech")) {
                    val gate = CountDownLatch(if (phase=="speech") 0 else 1)
                    val inFlight = CountDownLatch(1)
                    val ready = CountDownLatch(1)
                    val received = CountDownLatch(1)
                    val stopped = AtomicBoolean()
                    val late = AtomicBoolean()
                    var input: ((String)->Unit)? = null
                    val ear = object : MilaEar {
                        override fun start(onReady:()->Unit,onPartial:(String)->Unit,onSpeech:()->Unit,
                            onFinal:(String)->Unit,onError:()->Unit) {
                            input = onFinal
                            onReady()
                        }
                        override fun speaking(text:String?) {
                            if (text != null && stopped.get()) late.set(true)
                        }
                        override fun stop() { input = null }
                    }
                    val client = MilaClient(profile) {
                        object: HttpURLConnection(URL(profile.origin)) {
                            override fun connect() {}
                            override fun usingProxy() = false
                            override fun disconnect() {} // Even when the transport ignores cancellation.
                            override fun getOutputStream() = java.io.ByteArrayOutputStream()
                            override fun getContentType() = "application/x-ndjson"
                            override fun getResponseCode() = 200
                            override fun getInputStream(): java.io.InputStream {
                                inFlight.countDown()
                                check(gate.await(18,TimeUnit.SECONDS))
                                received.countDown()
                                return ("""{"type":"say","text":"To jest długa odpowiedź, którą zatrzymujemy podczas czytania."}""" +
                                    "\n" + """{"type":"done"}""" + "\n").byteInputStream()
                            }
                        }
                    }
                    lateinit var dialog: MilaConversation
                    lateinit var panel: LivePanel
                    var stamp = 0L
                    var announced = false
                    test.runOnMainSync {
                        panel = LivePanel(host,{
                            stopped.set(true)
                            dialog.close()
                        }, { error("unexpected dismiss") })
                        host.setContentView(panel)
                        dialog = MilaConversation(host,profile,{ state ->
                            if (stopped.get()) late.set(true)
                            panel.render(state,false)
                            if (phase=="ear" && state=="Słucham" || phase=="speech" && state=="Odpowiadam" ||
                                phase=="wait" && state=="Sprawdzam" && announced) ready.countDown()
                            if (state=="Analizuję") announced = true
                        },{ late.set(true) },ear,{client})
                        dialog.start()
                        if (phase!="ear") input!!("Powiedz coś.")
                    }
                    try {
                        if (phase=="work") check(inFlight.await(4,TimeUnit.SECONDS))
                        else check(ready.await(12,TimeUnit.SECONDS)) { "No phase: $phase" }
                        Thread.sleep(if (phase=="wait" || phase=="speech") 450 else 220)
                        val previous = input!!
                        test.runOnMainSync {
                            val now = SystemClock.uptimeMillis()
                            stamp = System.currentTimeMillis()
                            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                                val event = MotionEvent.obtain(now,now,action,panel.width/2f,panel.height/2f,0)
                                try { panel.dispatchTouchEvent(event) } finally { event.recycle() }
                            }
                        }
                        check(stopped.get() && input==null) { "Touch failed $phase" }
                        // A stale final event and a non-cooperating HTTP response arrive after five seconds.
                        Thread.sleep(5000)
                        gate.countDown()
                        test.runOnMainSync { previous("Ile mam baterii?") }
                        if (phase!="ear") check(received.await(1,TimeUnit.SECONDS))
                        Thread.sleep(650)
                        check(!late.get() && dialog.metrics.completed==0 && input==null)
                        report.putLong("stop_${phase}_$index",stamp)
                    } finally {
                        gate.countDown()
                        test.runOnMainSync { dialog.close(); panel.close() }
                    }
                }
            }
        } finally { test.runOnMainSync { host.finish() } }
    }
}
