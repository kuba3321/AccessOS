package pl.accessos

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * This QA entry point can only open the native editor. No automatic send.
 * Only shell/system may start it. The model never supplies a recipient or Intent.
 */
internal class GmailCompose : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val ticket = File(filesDir, "compose.once")
        try {
            check(state == null && Build.HARDWARE == "ranchu" && Build.VERSION.SDK_INT == 36)
            check(applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            check(!getSystemService(KeyguardManager::class.java).isKeyguardLocked)
            check(Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
            check(Settings.Global.getInt(contentResolver, Settings.Global.WIFI_ON, 1) == 0)
            check(ticket.length() in 1..1600 && System.currentTimeMillis() - ticket.lastModified() in 0..30_000L)
            val payload = ticket.readText()
            check(ticket.delete())
            val obj = JSONObject(payload)
            check(obj.length() == 4 && obj.getString("action") == "prepare_email")
            val to = obj.getString("to")
            val subject = obj.getString("subject")
            val body = obj.getString("body")
            check(Regex("[A-Za-z0-9._+%-]{1,64}@gmail[.]com").matches(to))
            check(subject.length in 5..64 && body.length in 5..240)
            check(subject.contains("AccessOS", true))
            check((subject + body).all { it.isLetter() || it in " ,.!?–-" })
            val gmail = "com.google.android.gm"
            val app = packageManager.getApplicationInfo(gmail, 0)
            check(app.enabled && app.flags and ApplicationInfo.FLAG_SYSTEM != 0)
            // Gmail on Play API 36 ignores EXTRA_SUBJECT/TEXT for ACTION_SENDTO.
            // Encode the fields separately so no recipient or header can be added.
            val uri = Uri.parse("mailto:" + Uri.encode(to, "@") + "?subject=" +
                Uri.encode(subject) + "&body=" + Uri.encode(body))
            val compose = Intent(Intent.ACTION_SENDTO, uri).setPackage(gmail)
            check(compose.resolveActivity(packageManager)?.packageName == gmail)
            startActivity(compose)
            Log.i("AccessLive", "editor=opened")
        } catch (_: Exception) {
            Log.i("AccessLive", "editor=declined")
        } finally {
            ticket.delete()
            finish()
        }
    }
}
