package pl.accessos

import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Offline output only. Measures completion markers, never acoustic quality. */
internal object LocalVoice101PlaybackCheck {
    fun run(host:Instrumentation,report:Bundle) {
        val c=host.targetContext
        check(BuildConfig.DEBUG && Build.HARDWARE in setOf("goldfish","ranchu") && c.dailyUnlocked())
        val voice=(c.applicationContext as AccessApp).liveVoice
        val phrase="W poniedziałek rano wybiorę się do biblioteki i przeczytam nowy rozdział książki o dalekiej podróży. "
        val longText=phrase.repeat(4).trim()
        check(longText.length<=450)
        val ended=CountDownLatch(1)
        var first=0L
        var last=0L
        var ok=false
        try {
            host.runOnMainSync {
                voice.say(longText,0.84f,{ first=SystemClock.elapsedRealtime() }) {
                    last=SystemClock.elapsedRealtime()
                    ok=it
                    ended.countDown()
                }
            }
            check(ended.await(90,TimeUnit.SECONDS) && ok && first>0L && last-first>20000L) {
                "marker=$ok first=$first duration=${last-first}"
            }
            val heard=CountDownLatch(1)
            val late=CountDownLatch(1)
            host.runOnMainSync {
                voice.say(phrase,1f,{ heard.countDown() }) { late.countDown() }
            }
            check(heard.await(15,TimeUnit.SECONDS))
            host.runOnMainSync { voice.stop() }
            check(!late.await(1,TimeUnit.SECONDS))
            report.putString("localAudio101","PASS long marker ms=${last-first}, STOP without completion within 1 s")
        } finally { host.runOnMainSync { voice.stop() } }
    }
}
