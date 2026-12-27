package pl.accessos

import android.Manifest
import android.accounts.AccountManager
import android.app.Instrumentation
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import java.security.KeyStore

/** Shared preflight for synthetic QA pairings. Never clear a pre-existing store. */
internal class OfflineOwnerFixture(private val c:Context) {
    private val recipient = Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    fun isolated() = BuildConfig.BUILD_TYPE=="mobileQa" && c.packageName=="pl.accessos.qa" &&
        Build.VERSION.SDK_INT==36 && Build.HARDWARE=="ranchu" && !MilaEndpoint.provisionable &&
        BuildConfig.MILA_ORIGIN==OwnerConsent106.ORIGIN && c.dailyUnlocked() && !Handoff91.blocked &&
        !VoicePrivacy96.local(c) && NavService.current==null && AccountManager.get(c).accounts.isEmpty() &&
        Settings.Secure.getString(c.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).isNullOrEmpty() &&
        Settings.Global.getInt(c.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0)==1 &&
        checkNotNull(c.getSystemService(ConnectivityManager::class.java)).activeNetwork==null &&
        c.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED
    fun emptyVault() = !MilaVault.configured(c) && c.getSharedPreferences("mila42",0).all.isEmpty() &&
        !KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias("pl.accessos.mila42")
    fun requireEmpty() {
        check(isolated())
        checkUnpaired()
    }
    fun checkUnpaired() {
        check(emptyVault())
        // A new pairing removes legacy grants too. Never touch an occupied store.
        for (policy in listOf(Recipient70.standard,recipient)) for (base in listOf("access48","pilot61","integrations50"))
            for (suffix in listOf("","_unpaired90","_null"))
                check(c.getSharedPreferences(policy.store(base)+suffix,0).all.isEmpty())
    }
    fun profile(owner:Boolean,scribe:Boolean) = MilaProfile(OwnerConsent106.ORIGIN,
        if (owner) "A".repeat(43) else "D".repeat(42)+"A",false,scribe=scribe,processor=recipient,
        orchestration71=true,identityServer90=true,access96=if (owner) Access96.OWNER else Access96.DEV,
        owner106=owner)
}

/** Exercise durable navigation consents on an empty offline QA installation.
 * The vault receives only synthetic credentials. Never open an audio stream. */
internal object OwnerMic110Checks {
    fun run(host: Instrumentation, report: Bundle) {
        val c = host.targetContext
        fun stage(name: String) = report.putString("micStage110",name)
        stage("ISOLATION")
        val qa=OfflineOwnerFixture(c)
        qa.requireEmpty()
        fun saved() = checkNotNull(MilaVault.read(c))
        fun profile(owner:Boolean) = qa.profile(owner,scribe=true)
        fun off(p:MilaProfile) {
            check(!Registry61.ownerMic(c,p) && !Registry61.ownerOverlap(c,p) &&
                !Registry61.microphone(c) && !Registry61.overlap(c) && !Registry61.anyMic(c))
        }
        fun grant(p:MilaProfile) {
            check(qa.isolated() && OwnerConsent106.current(c,p) && p.scribe)
            check(Registry61.ownerMic(c,p,true) && Registry61.ownerMic(c,p) && !Registry61.ownerOverlap(c,p))
            check(Registry61.ownerOverlap(c,p,true) && Registry61.ownerOverlap(c,saved()))
            check(Registry61.anyMic(c) && !Registry61.microphone(c) && !Registry61.overlap(c))
        }
        fun scribe(p:MilaProfile,on:Boolean):MilaProfile {
            val pair = checkNotNull(MilaVault.generation82(c))
            val next = OwnerConsent106.withAudio(p,scribe=on)
            host.runOnMainSync { Identity90.invalidate() }
            MilaVault.save(c,next)
            check(pair==MilaVault.generation82(c) && !MilaVault.currentOwner106(c,p))
            return saved().also { check(it.scribe==on && OwnerConsent106.current(c,it)) }
        }
        try {
            stage("DEV")
            MilaVault.save(c,profile(false))
            val dev = saved()
            check(dev.access96==Access96.DEV)
            Apps60.set(c,true)
            Registry61.voice(c,true)
            Registry61.overlap(c,true)
            check(Registry61.microphone(c) && Registry61.overlap(c) && Registry61.anyMic(c))
            check(!Registry61.ownerMic(c,dev,true) && !Registry61.ownerMic(c,dev))

            stage("OWNER")
            val unbound = profile(true)
            MilaVault.save(c,unbound)
            val owner = saved()
            Apps60.set(c,true)
            off(owner)
            check(!Registry61.ownerMic(c,unbound,true) && !Registry61.ownerOverlap(c,owner,true))
            grant(owner)
            check(!Registry61.ownerMic(c,dev) && !Registry61.ownerOverlap(c,dev))
            check(Registry61.ownerOverlap(c,owner,false) && Registry61.ownerMic(c,owner) &&
                !Registry61.ownerOverlap(c,owner))
            check(Registry61.ownerOverlap(c,owner,true) && Registry61.ownerMic(c,owner,false))
            off(saved())

            stage("SCRIBE")
            grant(owner)
            val local = scribe(owner,false)
            off(local)
            check(!Registry61.ownerMic(c,local,true) && !Registry61.ownerMic(c,owner,true))
            val renewed = scribe(local,true)
            off(renewed)

            stage("REGISTRY")
            grant(renewed)
            Apps60.set(c,false)
            off(renewed)
            check(!Registry61.ownerMic(c,renewed,true))
            Apps60.set(c,true)
            check(Registry61.enabled(c))
            off(saved())
        } finally {
            MilaVault.clear(c)
            check(qa.emptyVault() && !Registry61.anyMic(c))
            report.putString("micVault110","CLEARED")
        }
        check(qa.isolated())
        report.putString("ownerMic110","VERIFIED")
    }
}
