package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Synthetic isolated AOSP lab only. Report frame counts, never audio or transcripts. */
internal object InputChecks044 {
    fun run(test: Instrumentation, report: Bundle) {
        val ctx = test.targetContext
        check(Build.HARDWARE in setOf("ranchu", "goldfish") && ctx.packageName == "pl.accessos")
        val activity = test.startActivitySync(Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val app = ctx.applicationContext as AccessApp
        val ear = MilaListen(ctx)
        try {
            test.runOnMainSync { LiveSetup.interruptHome?.invoke() }
            repeat(6) { index ->
                val ready = CountDownLatch(1)
                val done = CountDownLatch(1)
                var frames = 0
                var signal = 0
                var outcome = "timeout"
                test.runOnMainSync {
                    app.liveMic.onLevel = { rms ->
                        frames++
                        if (rms > 150f / 4800f) signal++
                    }
                    ear.start({ ready.countDown() }, {}, {}, { text ->
                        outcome = when {
                            text.isBlank() -> "empty"
                            MilaLanguage.offline(text) == "wifi" -> "wifi"
                            else -> "other"
                        }
                        done.countDown()
                    }, { outcome = "fault"; done.countDown() })
                }
                check(ready.await(7, TimeUnit.SECONDS))
                test.sendStatus(1, Bundle().apply { putString("input_ready", index.toString()) })
                done.await(6, TimeUnit.SECONDS)
                test.runOnMainSync {
                    ear.stop()
                    app.liveMic.onLevel = null
                    report.putString("trial_$index", "frames=$frames signal=$signal result=$outcome")
                }
                Thread.sleep(800)
            }
        } finally {
            test.runOnMainSync {
                app.liveMic.onLevel = null
                ear.stop()
                activity.finish()
            }
        }
    }
}
