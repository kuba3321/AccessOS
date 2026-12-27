package pl.accessos

import java.io.File
import java.io.IOException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryPages94Test {
    @get:Rule val folder = TemporaryFolder()
    private var unlocked = true
    private var key: SecretKey? = null
    private val keys = object : MemoryKeys80 {
        override fun find() = key
        override fun create() = KeyGenerator.getInstance("AES").apply { init(256) }
            .generateKey().also { key = it }
        override fun delete() { key = null }
    }

    private val root get() = File(folder.root, "memory80.bin")
    private val pages get() = folder.root.listFiles()!!.filter { it != root }
    private fun old() = MemoryFile80({ folder.root }, keys, { unlocked }) {}
    private val scope = "e".repeat(64)
    private val place = Entry80("a".repeat(32), 1, "place", "Warsztat", aliases = listOf("Pracownia"), changedAt = 100)
    private val lamp = Entry80("b".repeat(32), 3, "device", "Latarka", related = listOf(place.id), changedAt = 200)
    private val book = Snapshot80("c".repeat(32), true, false, 1.15f, listOf(place, lamp))
    private val full = book.copy(personal = false, paths = mapOf(scope to byteArrayOf(8)), cases = byteArrayOf(3),
        routines = byteArrayOf(4))
    private fun store(sync: (File) -> Unit = {}) =
        MemoryPages94({ folder.root }, keys, { unlocked }, sync)
    private fun load() = store().read()

    @Test fun firstUnlockedReadConvertsBothLegacyVersionsAfterVerifyingEveryField() {
        for (original in listOf(book, full)) {
            old().write(Core80.encode(original))
            val initial = root.readBytes()
            unlocked = false
            assertThrows(IOException::class.java) { load() }
            assertArrayEquals(initial, root.readBytes())
            unlocked = true
            assertEquals(original, load())
            assertFalse(initial.contentEquals(root.readBytes()))
            val records = pages.single()
            assertFalse(records.readText().contains("Pracownia"))
            assertFalse(records.readText().contains(place.id))
            val committed = root.readBytes()
            assertEquals(original, load())
            assertArrayEquals(committed, root.readBytes())
            store().wipe {}
            assertTrue(folder.root.listFiles()!!.isEmpty())
        }
    }

    @Test fun noSpaceLockAndCancelledMigrationLeaveOriginalAuthoritative() {
        old().write(Core80.encode(full))
        val prior = root.readBytes()
        for (fail in listOf<() -> Unit>({ error("synthetic filesystem fault") }, { unlocked = false })) {
            val stopped = store { fail() }
            val failure = assertThrows(IOException::class.java) { stopped.read() }
            assertNull(failure.message)
            assertNull(failure.cause)
            unlocked = true
            assertArrayEquals(prior, root.readBytes())
            assertEquals(full, Core80.decode(old().read()!!))
        }
        assertEquals(full, load())
        assertEquals(1, pages.size)
    }

    @Test fun corruptStagedPageNeverReplacesTheLegacyCommit() {
        old().write(Core80.encode(book))
        val prior = root.readBytes()
        val damaged = store { pages.first { it.name.endsWith(".page") }.writeBytes(byteArrayOf(1)) }
        assertThrows(IOException::class.java) { damaged.read() }
        assertArrayEquals(prior, root.readBytes())
        assertEquals(book, load())
    }

    @Test fun interruptedWriteDoesNotReviveRevokedPermissionsEvenAfterFailureFollowingRename() {
        old().write(Core80.encode(full))
        val state = load()!!
        val revoked = Core80.apply(state, Edit80.Allow(scope, false), 300)
        val rootBefore = root.readBytes()
        val cancelled = store()
        cancelled.read()
        assertThrows(IOException::class.java) { cancelled.write(revoked) { error("STOP") } }
        assertArrayEquals(rootBefore, root.readBytes())
        assertEquals(full, load())
        val afterRename = store {
            if (!rootBefore.contentEquals(root.readBytes())) throw IOException("synthetic fsync failure")
        }
        afterRename.read()
        assertThrows(IOException::class.java) { afterRename.write(revoked) {} }
        assertEquals(revoked, load())
        assertTrue(load()!!.paths.isEmpty())
        assertTrue(load()!!.routines.isEmpty())
        assertFalse(load()!!.learning)
        assertFalse(load()!!.personal)
    }

    @Test fun updatesReuseUntouchedPagesAndForgedReferencesCannotReplaceContents() {
        val records = List(750) { i -> place.copy(id = i.toString(16).padStart(32, '0')) }
        val state = book.copy(entries = records + lamp.copy(related = records.takeLast(9).map { it.id },
            aliases = listOf("Biała", "Mała", "Kuchenna", "Słaba", "Jasna", "Okrągła")))
        val first = store()
        assertNull(first.read())
        first.write(state) {}
        val initial = pages.toSet()
        assertTrue(initial.size > 1)
        val second = store()
        assertEquals(state, second.read())
        val changed = Core80.apply(state, Edit80.Put(state.entries.last().copy(detail = "Biała")), 400)
        second.write(changed) {}
        assertEquals(1, (pages.toSet() - initial).size)
        assertEquals(1, (initial - pages.toSet()).size)
        assertEquals(changed, load())
        val left = pages[0]
        val right = pages[1]
        val firstCopy = left.readBytes()
        left.writeBytes(right.readBytes())
        assertThrows(IOException::class.java) { load() }
        left.writeBytes(firstCopy)
        assertEquals(changed, load())
        assertTrue(left.delete())
        assertThrows(IOException::class.java) { load() }
        store().wipe {}
        assertNull(key)
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test fun staleWriterCannotUndoChangesOrCollectAnotherCommitsPages() {
        old().write(Core80.encode(book))
        val stale = store()
        stale.read()
        val transaction = store()
        val removed = Core80.apply(transaction.read()!!, Edit80.Remove(place.id), 300)
        transaction.write(removed) {}
        assertThrows(IOException::class.java) { stale.write(book) {} }
        assertEquals(removed, load())
        assertTrue(load()!!.entries.single().related.isEmpty())
    }

    @Test fun changeToStagedRootDuringPageSyncIsNeverPublished() {
        old().write(Core80.encode(full))
        val prior = root.readBytes()
        val damaged = store { File(folder.root, "memory80.bin.new").writeBytes(byteArrayOf(1)) }
        assertThrows(IOException::class.java) { damaged.read() }
        assertArrayEquals(prior, root.readBytes())
        assertEquals(full, load())
    }
}
