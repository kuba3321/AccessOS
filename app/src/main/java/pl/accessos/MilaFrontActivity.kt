package pl.accessos

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout

/** Private entry from a fresh tap. A restored activity cannot start listening. */
class MilaFrontActivity : Activity() {
    internal val localOnly get() = intent.getBooleanExtra("localOnly",false)
    private var live: LiveCoordinator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null || getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        val root = FrameLayout(this).apply { setBackgroundColor(Ice.night) }
        root.addView(type(getString(R.string.mila_close), 18, Ice.quiet).apply {
            setPadding(ice(22),0,ice(22),0)
            gravity = Gravity.CENTER
        },FrameLayout.LayoutParams(-1,-2,Gravity.CENTER).apply { bottomMargin = ice(100) })
        root.addView(VoiceAction(this,true).apply {
            setOnClickListener { close() }
        },FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
        val owner = LiveCoordinator(this,::close)
        live = owner
        root.addView(owner.show(true),FrameLayout.LayoutParams(-1,-1))
        setContentView(root)
    }

    private fun close() {
        val owner = live
        live = null
        owner?.stop()
        if (!isFinishing) finish()
    }

    override fun onPause() {
        close()
        super.onPause()
    }
    override fun onDestroy() {
        live?.destroy()
        super.onDestroy()
    }
}
