package pl.accessos

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager

/** Private entry from a fresh tap. A restored activity cannot start listening. */
class MilaFrontActivity : Activity() {
    internal val localOnly get() = intent.getBooleanExtra("localOnly",false)
    private var live: LiveCoordinator? = null
    private val interrupt = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF ||
                intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) close()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || !unlocked()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::close)
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing || !unlocked()) return close()
        if (live != null) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(interrupt, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(interrupt, filter)
        val owner = LiveCoordinator(this,::close)
        live = owner
        setContentView(owner.show(true))
    }

    private fun close() {
        val owner = live
        live = null
        if (owner != null) {
            owner.stop()
            unregisterReceiver(interrupt)
        }
        if (!isFinishing) finish()
    }

    override fun onPause() {
        close()
        super.onPause()
    }
}
