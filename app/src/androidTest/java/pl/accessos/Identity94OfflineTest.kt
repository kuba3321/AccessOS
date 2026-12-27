package pl.accessos

import android.app.Instrumentation
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator

/** Explicit suite for a newly-created disposable offline AVD. No microphone permission. */
internal object Identity94OfflineTest {
    fun run(i:Instrumentation,out:Bundle) {
        val app = i.targetContext.applicationContext
        check(BuildConfig.DEBUG && BuildConfig.MILA_ORIGIN.isEmpty() && app.dailyUnlocked())
        check(app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_DENIED)
        check(android.os.Build.FINGERPRINT.startsWith("Android/sdk_phone64_x86_64/emu64x:16/"))
        val alias="pl.accessos.memory80"
        val file=File(app.noBackupFilesDir,"memory80.bin")
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        check(!file.exists() && !store.containsAlias(alias))
        val key=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256).setUnlockedDeviceRequired(true)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        check(key.encoded==null)
        val example=Core80.apply(Snapshot80(Core80.fresh(),personal=true,learning=true),
            Edit80.Put(Entry80(name="Fikcyjna nazwa",kind="place")),System.currentTimeMillis())
            .copy(paths=mapOf("a".repeat(64) to byteArrayOf()))
        val legacy=Core80.encode(example)
        check(java.nio.ByteBuffer.wrap(legacy).int==83)
        file.writeBytes(MemoryCipher80.seal(key,legacy))
        var allowed=true
        val disk=MemoryDisk80(app){allowed}
        check(disk.read { Core80.checked(it) }==example)
        check(MemoryDisk80(app){true}.read { Core80.checked(it) }==example)
        check(app.noBackupFilesDir.listFiles()!!.any{it.name.endsWith(".page")})
        allowed=false
        check(runCatching { disk.read {} }.isFailure)
        check(runCatching { disk.write(example){} }.isFailure)
        out.putString("keystore","PASS 83-94 reopen and revoked read/write")
        val before=Identity90.lease()
        val old=Handoff91.audio.permit()
        val ready=CountDownLatch(1)
        var guarded=false
        i.runOnMainSync {
            Identity90.invalidate()
            Handoff91.begin(app){ ticket->
                guarded=ticket!=null && Handoff91.ready(ticket) && Handoff91.blocked &&
                    !Handoff91.audio.valid(old) && Handoff91.audio.permit()==null
                Handoff91.end(ticket)
                ready.countDown()
            }
        }
        check(ready.await(5,TimeUnit.SECONDS) && guarded && !before.current &&
            !Handoff91.audio.valid(old) && Handoff91.audio.permit()!=null)
        out.putString("barrier","PASS session invalidation, no capture, no reused permit")
    }
}
