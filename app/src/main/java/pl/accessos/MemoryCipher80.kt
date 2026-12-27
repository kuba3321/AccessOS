package pl.accessos

import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface MemoryKeys80 {
    fun find(): SecretKey?
    fun create(): SecretKey
    fun delete()
}

internal object MemoryCipher80 {
    const val LIMIT = 256 * 1024
    private const val IV = 12
    private const val TAG = 16
    private val format = byteArrayOf(0x4d, 0x38, 0x30, 1)
    private val prefix = format.size + IV

    fun seal(key: SecretKey, data: ByteArray, page: String? = null): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val nonce = cipher.iv
        check(nonce.size == IV)
        cipher.updateAAD(format)
        if (page != null) cipher.updateAAD(page.toByteArray(Charsets.US_ASCII))
        val sealed = cipher.doFinal(data)
        check(sealed.size == data.size + TAG)
        return format + nonce + sealed
    }

    fun open(key: SecretKey, file: Path, page: String? = null): ByteArray {
        val size = Files.size(file)
        check(size in (prefix + TAG).toLong()..(prefix + TAG + LIMIT).toLong())
        val frame = ByteArray(size.toInt())
        DataInputStream(Files.newInputStream(file, NOFOLLOW_LINKS)).use {
            it.readFully(frame)
            check(it.read() == -1)
        }
        check(format.indices.all { frame[it] == format[it] })
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG * 8, frame, format.size, IV))
        cipher.updateAAD(format)
        if (page != null) cipher.updateAAD(page.toByteArray(Charsets.US_ASCII))
        return cipher.doFinal(frame, prefix, frame.size - prefix)
    }
}

/** One owner per process. Never promote a staging file after a crash. */
internal class MemoryFile80(
    private val directory: () -> File,
    private val keys: MemoryKeys80,
    private val unlocked: () -> Boolean,
    private val sync: (File) -> Unit
) {
    private companion object {
        const val FILE = "memory80.bin"
        val lock = Any()
    }

    private fun <T> guarded(action: (Path, Path) -> T): T = synchronized(lock) {
        try {
            check(unlocked())
            val dir = directory()
            check(dir.isDirectory)
            action(File(dir, FILE).toPath(), File(dir, "$FILE.new").toPath())
        } catch (_: Exception) {
            // Do not surface filesystem paths, key aliases or provider diagnostics.
            throw IOException()
        }
    }

    private fun keyFor(file: Path, temp: Path): SecretKey? {
        val key = keys.find()
        if (Files.notExists(file, NOFOLLOW_LINKS)) {
            check(key == null && Files.notExists(temp, NOFOLLOW_LINKS))
            return null
        }
        check(Files.isRegularFile(file, NOFOLLOW_LINKS))
        return checkNotNull(key)
    }

    fun read(): ByteArray? = guarded { file, temp ->
        val key = keyFor(file, temp) ?: return@guarded null
        val plain = MemoryCipher80.open(key, file)
        try {
            check(unlocked())
            plain
        } catch (e: Exception) {
            plain.fill(0)
            throw e
        }
    }

    fun write(data: ByteArray, authorize:()->Unit = {}) =
        commit(data, authorize, {}, { _, _ -> })

    /** Verify the on-disk staging file and its page set before the only publication point. */
    fun commit(
        data: ByteArray, authorize: () -> Unit, validatePrior: (ByteArray?) -> Unit,
        stage: (SecretKey, ByteArray) -> Unit
    ) = guarded { file, temp ->
        require(data.size <= MemoryCipher80.LIMIT)
        val existing = keyFor(file, temp)
        // Never replace a damaged or unreadable commit, even if the caller skipped read().
        val prior = existing?.let { MemoryCipher80.open(it, file) }
        try { validatePrior(prior) } finally { prior?.fill(0) }
        check(unlocked())
        val key = existing ?: keys.create()
        try {
            val frame = ByteBuffer.wrap(MemoryCipher80.seal(key, data))
            Files.deleteIfExists(temp)
            FileChannel.open(temp, CREATE_NEW, WRITE).use { output ->
                while (frame.hasRemaining()) check(output.write(frame) > 0)
                output.force(true)
            }
            check(unlocked())
            stage(key, data)
            check(unlocked())
            val stored = MemoryCipher80.open(key, temp)
            try { check(stored.contentEquals(data)) } finally { stored.fill(0) }
            check(unlocked())
            authorize()
            check(unlocked())
            Files.move(temp, file, ATOMIC_MOVE)
            sync(file.parent.toFile())
        } finally {
            Files.deleteIfExists(temp)
            if (existing == null && Files.notExists(file, NOFOLLOW_LINKS)) keys.delete()
        }
    }

    fun wipe(authorize:()->Unit = {}) = wipeAll(authorize) {}

    fun wipeAll(authorize: () -> Unit, purge: () -> Unit) = guarded { file, temp ->
        // A provider outage must not prevent unlinking the files. Report any partial wipe.
        var failed = false
        fun attempt(action: () -> Unit) {
            try {
                action()
            } catch (_: Exception) {
                failed = true
            }
        }
        authorize()
        check(unlocked())
        attempt { keys.delete() }
        attempt { Files.deleteIfExists(temp) }
        attempt { Files.deleteIfExists(file) }
        attempt(purge)
        attempt { sync(file.parent.toFile()) }
        check(!failed)
    }
}
