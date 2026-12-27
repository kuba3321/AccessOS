package pl.accessos

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import javax.crypto.SecretKey

/**
 * One transaction handle per worker operation. The original memory80.bin stays the only
 * commit point. Never infer the active generation from timestamps or orphaned page files.
 */
internal class MemoryPages94(
    private val directory: () -> File,
    private val keys: MemoryKeys80,
    private val unlocked: () -> Boolean,
    private val sync: (File) -> Unit
) {
    private companion object {
        val lock = Any()
        val id = Regex("[0-9a-f]{32}")
        val pageFile = Regex("memory94-[0-9a-f]{32}\\.page")
    }

    private val root = MemoryFile80(directory, keys, unlocked, sync)
    private class Page(val token: String, val entries: List<Entry80>)
    private class Read(val snapshot: Snapshot80, val pages: List<Page>)
    private var ready = false
    private var expected: ByteArray? = null
    private var prior = emptyList<Page>()

    private fun <T> guarded(op: () -> T): T = synchronized(lock) {
        try {
            check(unlocked())
            op()
        } catch (_: Exception) {
            ready = false
            throw IOException()
        }
    }

    private fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun page(token: String) = File(directory(), "memory94-$token.page")
    private fun pages() = checkNotNull(directory().listFiles { _, name -> pageFile.matches(name) }).toList()

    private fun manifest(s: Snapshot80, layout: List<Page>): ByteArray {
        val header = Core80.encode(s.copy(entries = emptyList()))
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(94)
            out.writeInt(header.size)
            try { out.write(header) } finally { header.fill(0) }
            out.writeInt(layout.size)
            layout.forEach { out.writeUTF(it.token) }
        }
        return bytes.toByteArray()
    }

    private fun open(key: SecretKey, bytes: ByteArray): Read = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
        require(input.readInt() == 94)
        val size = input.readInt()
        require(size in 1..input.available())
        val header = ByteArray(size)
        input.readFully(header)
        val settings = try { Core80.decode(header) } finally { header.fill(0) }
        try {
            require(settings.entries.isEmpty())
            val count = input.readInt()
            require(count in 0..MemoryRows94.MAX_PAGES)
            val tokens = List(count) { input.readUTF().also { require(id.matches(it)) } }
            require(input.available() == 0 && tokens.toSet().size == count)
            val layout = tokens.map { token ->
                check(unlocked())
                val path = page(token).toPath()
                check(Files.isRegularFile(path, NOFOLLOW_LINKS))
                val plain = MemoryCipher80.open(key, path, token)
                try { Page(token, MemoryRows94.decode(plain)) } finally { plain.fill(0) }
            }
            val snapshot = Core80.checked(settings.copy(entries = layout.flatMap { it.entries }))
            Read(snapshot, layout)
        } catch (error: Exception) {
            settings.clearBuffers()
            throw error
        }
    }

    // Only the authenticated, complete root can select which files to keep. Persist that
    // selection before unlinking anything, including after a failed post-rename sync.
    private fun collect(live: List<Page>) {
        val keep = live.map { page(it.token) }.toSet()
        val old = pages().filterNot { it in keep } + File(directory(), "memory80.bin.new")
        val stale = old.filterNot { Files.notExists(it.toPath(), NOFOLLOW_LINKS) }
        if (stale.isEmpty()) return
        sync(directory())
        for (file in stale) Files.deleteIfExists(file.toPath())
        sync(directory())
    }

    fun read(validateLegacy: (Snapshot80) -> Unit = {}): Snapshot80? = guarded {
        val bytes = root.read()
        if (bytes == null) {
            check(pages().isEmpty())
            expected = null
            prior = emptyList()
            ready = true
            return@guarded null
        }
        try {
            expected = digest(bytes)
            val legacy = ByteBuffer.wrap(bytes).int != 94
            val result = if (legacy) Read(Core80.decode(bytes), emptyList())
                else open(checkNotNull(keys.find()), bytes)
            try {
                check(unlocked())
                prior = result.pages
                ready = true
                if (legacy) {
                    validateLegacy(result.snapshot)
                    write(result.snapshot) {}
                } else collect(prior)
                check(unlocked())
                result.snapshot
            } catch (error: Exception) {
                result.snapshot.clearBuffers()
                throw error
            }
        } finally { bytes.fill(0) }
    }

    private fun writePage(key: SecretKey, item: Page, created: MutableList<File>) {
        check(unlocked())
        val bytes = MemoryRows94.encode(item.entries)
        val frame = try { MemoryCipher80.seal(key, bytes, item.token) } finally { bytes.fill(0) }
        val file = page(item.token)
        FileChannel.open(file.toPath(), CREATE_NEW, WRITE).use { output ->
            created.add(file)
            val buffer = ByteBuffer.wrap(frame)
            while (buffer.hasRemaining()) check(output.write(buffer) > 0)
            output.force(true)
        }
    }

    fun write(snapshot: Snapshot80, authorize: () -> Unit) = guarded {
        check(ready)
        ready = false
        Core80.checked(snapshot)
        val layout = MemoryRows94.groups(snapshot.entries).mapIndexed { index, entries ->
            prior.getOrNull(index)?.takeIf { it.entries == entries } ?: Page(Core80.fresh(), entries)
        }
        val bytes = manifest(snapshot, layout)
        val created = mutableListOf<File>()
        var canPublish = false
        try {
            root.commit(bytes, {
                authorize()
                canPublish = true
            }, { current ->
                check(expected.contentEquals(current?.let(::digest)))
            }) { key, staged ->
                for ((i, item) in layout.withIndex()) {
                    if (item !== prior.getOrNull(i)) writePage(key, item, created)
                }
                sync(directory())
                check(unlocked())
                val verified = open(key, staged).snapshot
                try { check(verified == snapshot) } finally { verified.clearBuffers() }
            }
            expected = digest(bytes)
            prior = layout
            collect(layout)
            ready = true
        } finally {
            bytes.fill(0)
            // Once publication was possible, wait for the next verified read before cleanup.
            if (!canPublish) created.forEach { Files.deleteIfExists(it.toPath()) }
        }
    }

    fun wipe(authorize: () -> Unit) = guarded {
        ready = false
        root.wipeAll(authorize) {
            var failed = false
            for (file in pages()) {
                try { Files.deleteIfExists(file.toPath()) } catch (_: Exception) { failed = true }
            }
            check(!failed)
        }
    }
}
