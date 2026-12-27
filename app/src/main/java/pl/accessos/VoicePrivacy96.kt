package pl.accessos

import android.content.Context

/** The local preference is device-wide. Re-pairing must not enable an online ear. */
internal object VoicePrivacy96 {
    private fun prefs(c:Context)=c.getSharedPreferences("privateVoice96",Context.MODE_PRIVATE)
    fun local(c:Context)=runCatching { prefs(c).getBoolean("local",false) }.getOrDefault(true)
    fun choose(c:Context,local:Boolean):Boolean {
        if(Handoff91.blocked || !c.dailyUnlocked())return false
        return change(Handoff91.audio,local,{
            Handoff91.stopForPrivacy(c.applicationContext as AccessApp)
            NavService.current?.handoff91?.cancel()
        }) { value -> (value || c.dailyUnlocked()) && prefs(c).edit().putBoolean("local",value).commit() }
    }

    // Main thread. Retire queued work before any cancellation callback can
    // complete it. end() never restores the old permit or starts a listener.
    internal fun change(gate:Privacy91,local:Boolean,stop:()->Unit,save:(Boolean)->Boolean):Boolean {
        val ticket=gate.block() ?: return false
        try {
            runCatching(stop).onFailure { gate.fault() }
            if(gate.healthy(ticket) && runCatching { save(local) }.getOrDefault(false) &&
                gate.healthy(ticket))return true
            // A failed commit may already have changed the in-memory preference.
            if(!runCatching { save(true) }.getOrDefault(false))gate.fault()
            return false
        } finally {
            gate.end(ticket)
        }
    }
    fun online(local:Boolean,paired:Boolean) = !local && paired

    // A second line of defence for text which has already been recognized.
    // The recorder generation, NOT a phrase filter, isolates authentication.
    fun secret(s:String)=Guard60.privateText(s)
    fun external(s:String) = !secret(s)
    inline fun receive(gate:Privacy91,epoch:Any?,text:String,deliver:(String)->Unit):Boolean {
        if(!gate.voiceAllowed(epoch) || secret(text) || !gate.voiceAllowed(epoch))return false
        deliver(text)
        return true
    }
}
