package pl.accessos

import java.io.File
import java.io.IOException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryDisk80Test {
    @get:Rule val folder = TemporaryFolder()
    private var unlocked = true
    private var key: SecretKey? = null
    private val keys = object : MemoryKeys80 {
        override fun find() = key
        override fun create() = KeyGenerator.getInstance("AES").apply { init(256) }
            .generateKey().also { key = it }
        override fun delete() { key = null }
    }
    private fun disk(allowed: () -> Boolean = { unlocked }) =
        MemoryFile80({ folder.root }, keys, allowed) {}

    private val text = "Próbka testowa osiemdziesiąt".toByteArray()
    private fun saved() = folder.root.listFiles()!!.single()
    private fun denied(action: () -> Unit) {
        val error = assertThrows(IOException::class.java, action)
        assertNull(error.cause)
        assertNull(error.message)
    }

    @Test fun stopBeforeAtomicCommitLeavesPriorData() {
        disk().write(text)
        denied { disk().write(byteArrayOf(3)) { error("cancelled") } }
        assertArrayEquals(text,disk().read())
        denied { disk().wipe { error("cancelled") } }
        assertArrayEquals(text,disk().read())
    }

    @Test fun noWritesOnFirstReadAndOnlyCiphertextSurvivesRestart() {
        assertNull(disk().read())
        assertNull(key)
        assertEquals(0, folder.root.listFiles()!!.size)
        disk().write(text)
        val first = saved().readBytes()
        assertFalse(String(first).contains(String(text)))
        assertArrayEquals(text, disk().read())
        disk().write(text)
        assertFalse(first.contentEquals(saved().readBytes()))
        assertArrayEquals(text, disk().read())
    }

    @Test fun limitIsInclusiveAndOversizedInputPreservesLastCommit() {
        val full = ByteArray(256 * 1024) { it.toByte() }
        disk().write(full)
        denied { disk().write(full.copyOf(full.size + 1)) }
        assertArrayEquals(full, disk().read())
        disk().write(byteArrayOf())
        assertArrayEquals(byteArrayOf(), disk().read())
    }

    @Test fun damageIsNeverInterpretedAsEmptyOrReplacedByWriting() {
        disk().write(text)
        val file = saved()
        val frame = file.readBytes()
        val damaged = listOf(byteArrayOf(), frame.copyOf(10), frame + 1.toByte(), ByteArray(300_000)) +
            listOf(0, 5, frame.lastIndex).map { i ->
                frame.copyOf().apply { this[i] = (this[i].toInt() xor 1).toByte() }
            }
        for (broken in damaged) {
            file.writeBytes(broken)
            denied { disk().read() }
            denied { disk().write(text) }
            assertArrayEquals(broken, file.readBytes())
        }
    }

    @Test fun missingOrReplacedKeyDoesNotResetExistingState() {
        disk().write(text)
        val blob = saved().readBytes()
        key = null
        denied { disk().read() }
        denied { disk().write(text) }
        assertNull(key)
        keys.create()
        denied { disk().read() }
        denied { disk().write(text) }
        assertArrayEquals(blob, saved().readBytes())
        disk().wipe()
        assertNull(disk().read())
    }

    @Test fun providerLookupFailureAndDamagedFileStillAllowAnExplicitWipe() {
        disk().write(text)
        val broken = byteArrayOf(1, 2, 3)
        saved().writeBytes(broken)
        val unavailable = object : MemoryKeys80 by keys {
            override fun find(): SecretKey? = throw IllegalStateException("synthetic key diagnostic")
        }
        val blocked = MemoryFile80({ folder.root }, unavailable, { true }) {}
        denied { blocked.read() }
        denied { blocked.write(text) }
        assertArrayEquals(broken, saved().readBytes())
        blocked.wipe()
        assertNull(key)
        assertNull(disk().read())
    }

    @Test fun failedKeyDeletionStillPurgesFilesAndDoesNotClaimSuccess() {
        disk().write(text)
        val file = saved()
        File(file.path + ".new").writeBytes(file.readBytes())
        val unavailable = object : MemoryKeys80 by keys {
            override fun delete(): Unit = throw IllegalStateException("synthetic key diagnostic")
        }
        denied { MemoryFile80({ folder.root }, unavailable, { true }) {}.wipe() }
        assertEquals(0, folder.root.listFiles()!!.size)
        denied { disk().read() }
        disk().wipe()
        assertNull(key)
        assertNull(disk().read())
    }

    @Test fun orphanedKeyDoesNotMakeFileLossLookLikeAnUnusedStore() {
        disk().write(text)
        assertTrue(saved().delete())
        denied { disk().read() }
        denied { disk().write(text) }
        disk().wipe()
        assertNull(disk().read())
    }

    @Test fun lockedAtEntryOrBeforePublicationDeniesAccessAndPreservesPreviousState() {
        disk().write(text)
        unlocked = false
        denied { disk().read() }
        denied { disk().write(byteArrayOf(1)) }
        denied { disk().wipe() }
        var firstCheck = true
        denied { disk { firstCheck.also { firstCheck = false } }.read() }
        denied { disk { folder.root.listFiles()!!.size == 1 }.write(byteArrayOf(1)) }
        unlocked = true
        assertArrayEquals(text, disk().read())
        assertTrue(saved().isFile)
    }

    @Test fun abandonedTemporaryCopyCannotReplaceTheCommitAndWipePurgesBoth() {
        disk().write(text)
        val first = saved()
        val old = first.readBytes()
        disk().write(byteArrayOf(2))
        File(first.path + ".new").writeBytes(old)
        assertArrayEquals(byteArrayOf(2), disk().read())
        disk().wipe()
        disk().wipe()
        assertNull(key)
        assertNull(disk().read())
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test fun interruptedFirstWriteDropsOnlyItsUncommittedKeyAndFile() {
        denied { disk { folder.root.listFiles()!!.isEmpty() }.write(text) }
        assertNull(key)
        assertNull(disk().read())
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test fun failureAfterAtomicMoveIsReportedAndNextReadReturnsTheCommittedVersion() {
        disk().write(text)
        val failedSync = MemoryFile80({ folder.root }, keys, { true }) {
            throw IOException("synthetic filesystem diagnostic")
        }
        denied { failedSync.write(byteArrayOf(8)) }
        assertArrayEquals(byteArrayOf(8), disk().read())
        assertTrue(saved().isFile)
    }
}
