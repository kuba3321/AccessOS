package pl.accessos

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Test

class Memory82Test {
    private val a="a".repeat(64)
    private val b="b".repeat(64)
    private val off=Snapshot80("0".repeat(32))
    private fun change(s:Snapshot80,op:Edit80)=Core80.apply(s,op,10000L)
    private fun frame(version:Int,vararg scopes:String):ByteArray {
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(version)
            out.writeUTF(off.revision)
            out.writeBoolean(true)
            out.writeBoolean(true)
            out.writeFloat(0.9f)
            out.writeByte(0)
            if(version==83) {
                out.writeByte(scopes.size)
                for(scope in scopes) {
                    out.writeUTF(scope)
                    out.writeShort(1)
                    out.writeByte(7)
                }
                out.writeShort(1)
                out.writeByte(8)
                out.writeShort(1)
                out.writeByte(9)
            }
        }
        return bytes.toByteArray()
    }

    @Test fun extendedSnapshotKeepsPreferences() {
        val s=Core80.decode(frame(83,a))
        assertTrue(s.personal && s.learning)
        assertEquals(0.9f,s.rate)
    }

    @Test fun oldDataHasNoImplicitAppScope() {
        val old=Core80.decode(frame(80))
        assertEquals(off.copy(personal=true,learning=true,rate=0.9f),old)
        assertThrows(IllegalArgumentException::class.java) { change(old,Edit80.Paths(a,byteArrayOf(1))) }
        assertThrows(IllegalArgumentException::class.java) { change(old,Edit80.Routines(byteArrayOf(1))) }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(80)+0.toByte()) }
    }

    @Test fun legacyEntrySurvivesUpgradeAndDowngradeWithoutLosingAliases() {
        val old=frame(80)
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.write(old,0,old.size-1)
            out.writeByte(1)
            out.writeUTF("c".repeat(32))
            out.writeInt(1)
            out.writeUTF("place")
            out.writeUTF("Ogród")
            out.writeUTF("")
            out.writeByte(1)
            out.writeUTF("Sad")
            out.writeByte(0)
            out.writeLong(0)
            out.writeLong(100)
        }
        val s=Core80.decode(bytes.toByteArray())
        assertEquals(listOf("Sad"),s.entries.single().aliases)
        assertArrayEquals(bytes.toByteArray(),Core80.encode(s))
        val upgraded=change(s,Edit80.Allow(a,true))
        val downgraded=change(Core80.decode(Core80.encode(upgraded)),Edit80.ClearPaths)
        assertArrayEquals(bytes.toByteArray(),Core80.encode(downgraded.copy(revision=s.revision)))
    }

    @Test fun requireExplicitGrantsAndProtectArrays() {
        assertThrows(IllegalArgumentException::class.java) { change(off,Edit80.Allow(a,true)) }
        val s=change(change(off,Edit80.Learning(true)),Edit80.Allow(a,true))
        assertTrue(s.paths.getValue(a).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { change(s,Edit80.Paths(b,byteArrayOf(1))) }
        assertThrows(IllegalArgumentException::class.java) { change(s,Edit80.Cases(byteArrayOf(2))) }
        val bytes=byteArrayOf(1)
        val t=change(change(s,Edit80.Paths(a,bytes)),Edit80.Routines(bytes))
        bytes.fill(0)
        val view=Core80.visible(t,10000L)
        view.clearBuffers()
        assertArrayEquals(byteArrayOf(0),view.paths.getValue(a))
        assertArrayEquals(byteArrayOf(0),view.routines)
        assertArrayEquals(byteArrayOf(1),t.paths.getValue(a))
        assertArrayEquals(byteArrayOf(1),t.routines)
        assertNotEquals(view,t)
        assertFalse(Edit80.Paths(a,bytes).toString().contains(a))
        assertFalse(Edit80.Allow(a,true).toString().contains(a))
    }

    @Test fun switchesAreIndependentAndHideWithoutPurging() {
        val s=Core80.decode(frame(83,a))
        val disabled=change(s,Edit80.Learning(false))
        val noApps=Core80.visible(disabled,10000L)
        assertTrue(noApps.paths.isEmpty() && noApps.routines.isEmpty())
        assertArrayEquals(byteArrayOf(8),noApps.cases)
        assertThrows(IllegalArgumentException::class.java) { change(disabled,Edit80.Paths(a,byteArrayOf(1))) }
        assertThrows(IllegalArgumentException::class.java) { change(disabled,Edit80.Routines(byteArrayOf(1))) }
        val noCases=Core80.visible(change(s,Edit80.Personal(false)),10000L)
        assertTrue(noCases.cases.isEmpty())
        assertArrayEquals(byteArrayOf(7),noCases.paths.getValue(a))
        assertArrayEquals(byteArrayOf(9),noCases.routines)
        val restored=change(Core80.decode(Core80.encode(disabled)),Edit80.Learning(true))
        assertEquals(s.copy(revision=restored.revision),restored)
        assertEquals(s.copy(revision=restored.revision).hashCode(),restored.hashCode())
    }

    @Test fun eraseWhileBothSwitchesOff() {
        val s=change(change(Core80.decode(frame(83,a,b)),Edit80.Personal(false)),Edit80.Learning(false))
        val revoked=change(s,Edit80.Allow(a,false))
        assertEquals(setOf(b),revoked.paths.keys)
        assertTrue(revoked.routines.isEmpty())
        assertNotEquals(s.revision,revoked.revision)
        val noApps=change(s,Edit80.ClearPaths)
        assertTrue(noApps.paths.isEmpty() && noApps.routines.isEmpty())
        assertArrayEquals(byteArrayOf(8),noApps.cases)
        val noCases=change(s,Edit80.ClearCases)
        assertTrue(noCases.cases.isEmpty())
        assertEquals(2,noCases.paths.size)
        assertArrayEquals(byteArrayOf(9),noCases.routines)
        val wiped=change(s,Edit80.Wipe)
        assertEquals(off.copy(revision=wiped.revision),wiped)
    }

    @Test fun rejectMalformedScopeAndTail() {
        val s=Core80.decode(frame(83,a))
        for(scope in listOf("A".repeat(64),"a".repeat(63),"g".repeat(64),"")) {
            assertThrows(IllegalArgumentException::class.java) { change(s,Edit80.Allow(scope,true)) }
            assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(83,scope)) }
        }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(83,a,a)) }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(83)) }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(83,a)+0.toByte()) }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(frame(83,a).dropLast(1).toByteArray()) }
    }

    @Test fun experienceRequiresEveryScopeAndCommitsTogether() {
        val s=Core80.decode(frame(83,a,b))
        val data=byteArrayOf(4)
        val updates=mutableMapOf(a to data,b to byteArrayOf(5))
        val op=Edit80.Experience(updates,data)
        updates.clear()
        data.fill(0)
        val t=change(s,op)
        assertArrayEquals(byteArrayOf(4),t.paths.getValue(a))
        assertArrayEquals(byteArrayOf(5),t.paths.getValue(b))
        assertArrayEquals(byteArrayOf(4),t.routines)
        assertArrayEquals(s.cases,t.cases)
        assertArrayEquals(t.routines,change(t,Edit80.Experience(mapOf(a to byteArrayOf(7)))).routines)
        assertThrows(IllegalArgumentException::class.java) { change(change(s,Edit80.Allow(b,false)),op) }
        assertThrows(IllegalArgumentException::class.java) { change(change(s,Edit80.Learning(false)),op) }
        assertThrows(IllegalArgumentException::class.java) { change(s,Edit80.Experience(mapOf(a to ByteArray(8193)))) }
        assertThrows(IllegalArgumentException::class.java) { change(s,Edit80.Experience(mapOf(a to byteArrayOf()),ByteArray(8193))) }
        assertFalse(op.toString().contains(a))
    }

    @Test fun limitsApplyBothBeforeAndAfterPersistence() {
        val s=Core80.decode(frame(83,a))
        val grants=(0 until 12).associate { it.toString(16).repeat(64) to ByteArray(8192) }
        val full=s.copy(paths=grants,cases=ByteArray(16384),routines=ByteArray(8192))
        val encoded=Core80.encode(full)
        assertTrue(encoded.size<=262144)
        assertEquals(full,Core80.decode(encoded))
        assertThrows(IllegalArgumentException::class.java) { change(full,Edit80.Allow("c".repeat(64),true)) }
        assertThrows(IllegalArgumentException::class.java) { change(full,Edit80.Paths(a,ByteArray(8193))) }
        assertThrows(IllegalArgumentException::class.java) { change(full,Edit80.Cases(ByteArray(16385))) }
        assertThrows(IllegalArgumentException::class.java) { change(full,Edit80.Routines(ByteArray(8193))) }
        assertThrows(IllegalArgumentException::class.java) { Core80.decode(ByteArray(262145)) }
    }
}
