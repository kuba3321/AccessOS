package pl.accessos

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal fun Context.dailyUnlocked() = getSystemService(KeyguardManager::class.java)?.let {
    !it.isKeyguardLocked && !it.isDeviceLocked
} == true

// Never persist the access token, mailbox rows, or voice activation for the mailbox.
internal object DailyAccess {
    private var until=0L
    private var token:String?=null
    private val expire=android.os.Handler(android.os.Looper.getMainLooper())
    private var reader:Mail48?=null
    fun connected()=token!=null && SystemClock.elapsedRealtime()<until
    fun connect(value:String) {
        disconnect()
        token=value
        until=SystemClock.elapsedRealtime()+15*60_000
        expire.postDelayed({ disconnect() },15*60_000)
    }
    fun disconnect() {
        expire.removeCallbacksAndMessages(null)
        clearReader()
        token=null
        until=0
    }
    fun clearReader() { reader?.cancel();reader=null }
    fun mailbox():Mail48? {
        if(!connected()){ disconnect();return null }
        return reader ?: Mail48(checkNotNull(token)).also { reader=it }
    }
    fun allowsVoice(c:Context)=c.getSharedPreferences("access48",0).getBoolean("daily",false)
    fun setVoice(c:Context,allowed:Boolean)=c.getSharedPreferences("access48",0).edit().putBoolean("daily",allowed).apply()
    fun profile(value:String) = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(8,TimeUnit.SECONDS).build()
        .newCall(Request.Builder().url("https://gmail.googleapis.com/gmail/v1/users/me/profile?fields=emailAddress")
            .header("Authorization","Bearer $value").header("Cache-Control","no-store").build())
    fun verifyProfile(body:String):Boolean {
        val email=JSONObject(body).getString("emailAddress").lowercase()
        val digest=MessageDigest.getInstance("SHA-256").digest(email.toByteArray()).joinToString("") { "%02x".format(it) }
        return digest=="69e56e8d3d490c6a9e65dedde9d8dbed929d8229c31a05fe97a2c0d9542a13ef"
    }
}

internal fun readDaily(c:Context,task:DailyTask,mail:Mail48?): String {
    if(!c.dailyUnlocked())return "Odblokuj telefon."
    return when(task.kind){
        "mail" -> mail?.ask(task.mode,task.value,task.index) ?: "W Moich sprawach połącz testowy Gmail."
        "agenda" -> Day48.agenda(c,task.date(java.time.LocalDate.now()))
        "notice" -> Day48.notifications(c,task.mode)
        else -> "Potrzebuję potwierdzenia na telefonie."
    }
}
