package pl.accessos

import android.app.Activity
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import kotlin.concurrent.thread

/** One local destructive operation, held by reference. No authenticator result
 * crosses an activity boundary. No biometric callback alone authorizes a write. */
internal class NativeApproval93(private val owner:Activity) {
    // Minted only in a successful native callback, valid for that callback's
    // synchronous handover to the private store. The worker checks it once.
    class Proof internal constructor(private val issuer:NativeApproval93) {
        fun take(op:Edit80,revision:String)=issuer.consume(this,op,revision)
    }
    private var receipt:Proof?=null
    private var issuedOp:Edit80?=null
    private var issuedRevision:String?=null
    private fun consume(proof:Proof,op:Edit80,revision:String):Boolean {
        if(receipt!==proof)return false
        receipt=null
        return issuedOp===op && issuedRevision==revision
    }

    private var pending:Handoff91.Ticket?=null
    private var signal:CancellationSignal?=null
    fun cancel(){
        val old=signal
        signal=null
        Handoff91.end(pending)
        pending=null
        old?.cancel()
    }
    fun authorize(action:Edit80,revision:String,valid:()->Boolean,done:(Proof?)->Unit) {
        require(Policy93.fresh(action))
        if(Build.VERSION.SDK_INT<30 || !valid() || pending!=null)return done(null)
        val stamp=Identity90.lease()
        val binding=Core80.fresh()+"/"+revision+"/"+when(action) {
            is Edit80.Remove -> "remove/"+action.id
            is Edit80.Cases -> "cases/"+java.util.Base64.getEncoder().encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(action.data))
            Edit80.ClearCases->"clearCases"
            Edit80.ClearPaths->"clearPaths"
            Edit80.Wipe->"wipe"
            else->error("Unsupported action")
        }
        val permit=Permit90(stamp,SystemClock.elapsedRealtime(),binding)
        val attempt=CancellationSignal()
        signal=attempt
        fun finish(success:Boolean){
            if(signal!==attempt)return
            val accepted=success && Handoff91.ready(pending) && stamp.current && owner.dailyUnlocked() &&
                valid() && permit.consume(SystemClock.elapsedRealtime(),binding)
            cancel()
            if(!accepted)return done(null)
            issuedOp=action
            issuedRevision=revision
            receipt=Proof(this)
            try { done(receipt) }
            finally { receipt=null;issuedOp=null;issuedRevision=null }
        }
        pending=Handoff91.begin(owner){ ticket->
            if(signal!==attempt)return@begin Handoff91.end(ticket)
            if(ticket==null || !valid() || !stamp.current)return@begin finish(false)
            thread(isDaemon=true){
                val prepared=runCatching { signingKey() }.getOrNull()
                owner.runOnUiThread {
                    if(signal!==attempt)return@runOnUiThread
                    if(prepared==null || !stamp.current || !valid() || !Handoff91.ready(ticket))return@runOnUiThread finish(false)
                    runCatching {
                        val prompt=BiometricPrompt.Builder(owner)
                            .setTitle("Potwierdź usunięcie w pamięci Mili")
                            .setSubtitle("Tylko zatwierdzona zmiana. Mikrofon Mili jest wyłączony.")
                            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                            .build()
                        prompt.authenticate(BiometricPrompt.CryptoObject(prepared),attempt,owner.mainExecutor,
                            object:BiometricPrompt.AuthenticationCallback(){
                                override fun onAuthenticationError(code:Int,text:CharSequence)=finish(false)
                                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
                                    if(signal!==attempt)return
                                    finish(runCatching {
                                        check(result.cryptoObject?.signature===prepared)
                                        prepared.update(binding.toByteArray())
                                        prepared.sign().also { it.fill(0) }.isNotEmpty()
                                    }.getOrDefault(false))
                                }
                            })
                    }.onFailure { finish(false) }
                }
            }
        }
        owner.window.decorView.postDelayed({finish(false)},120000L)
    }

    @android.annotation.TargetApi(30)
    private fun signingKey():Signature {
        val alias="pl.accessos.local.approval93"
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        val key=store.getKey(alias,null) as? PrivateKey ?: KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore").run {
            initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256).setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                .build())
            generateKeyPair().private
        }
        return Signature.getInstance("SHA256withECDSA").apply { initSign(key) }
    }
}
