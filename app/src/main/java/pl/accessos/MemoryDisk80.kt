package pl.accessos

import android.app.KeyguardManager
import android.content.Context
import android.os.UserManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import android.system.OsConstants
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Synchronous. The caller serializes read/modify/write off the main thread. */
internal class MemoryDisk80(context: Context, private val current: () -> Boolean) {
    private val app = context.applicationContext
    private val file = MemoryPages94({ app.noBackupFilesDir }, AndroidMemoryKeys80, ::unlocked) { dir ->
        val fd = Os.open(dir.path, OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW, 0)
        try {
            Os.fsync(fd)
        } finally {
            Os.close(fd)
        }
    }

    private fun unlocked(): Boolean {
        val guard = app.getSystemService(KeyguardManager::class.java) ?: return false
        return current() && !app.isDeviceProtectedStorage &&
            app.getSystemService(UserManager::class.java)?.isUserUnlocked == true &&
            !guard.isDeviceLocked && !guard.isKeyguardLocked
    }

    fun read(validateLegacy: (Snapshot80) -> Unit): Snapshot80? = file.read(validateLegacy)
    fun write(data: Snapshot80, authorize:()->Unit) = file.write(data,authorize)
    fun wipe(authorize:()->Unit) = file.wipe(authorize)
}

private object AndroidMemoryKeys80 : MemoryKeys80 {
    private const val ALIAS = "pl.accessos.memory80"
    private const val PROVIDER = "AndroidKeyStore"
    private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    override fun find(): SecretKey? {
        val vault = store()
        if (!vault.containsAlias(ALIAS)) return null
        return vault.getKey(ALIAS, null) as SecretKey
    }

    override fun create(): SecretKey {
        check(!store().containsAlias(ALIAS))
        val purpose = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val params = KeyGenParameterSpec.Builder(ALIAS, purpose)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setUnlockedDeviceRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(params)
            generateKey()
        }
    }

    override fun delete() {
        val vault = store()
        vault.deleteEntry(ALIAS)
        check(!vault.containsAlias(ALIAS))
    }
}
