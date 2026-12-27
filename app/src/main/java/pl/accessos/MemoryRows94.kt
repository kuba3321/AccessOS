package pl.accessos

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** The data for each entry and its ordered child rows always fit in the same encrypted page. */
internal object MemoryRows94 {
    const val TOTAL = 1024 * 1024
    const val RECORD = 4096
    const val PAGE = 32 * 1024
    // Minimum row sizes include the type, 32-character owner ID and one UTF value.
    const val ALIAS_SLOTS = RECORD / (1 + 34 + 3)
    const val LINK_SLOTS = RECORD / (1 + 34 + 34)
    // Each full page has room for less than one record. The final page may be shorter.
    const val MAX_PAGES = TOTAL / (PAGE - RECORD) + 1
    private const val ENTRY = 1
    private const val ALIAS = 2
    private const val RELATION = 3

    // Length as written by DataOutputStream.writeUTF, including its unsigned short.
    private fun utf(text: String): Int {
        require(text.length <= RECORD)
        var size = 2
        for (c in text) size += when (c.code) {
            in 1..127 -> 1
            in 0..2047 -> 2
            else -> 3
        }
        return size
    }

    fun size(e: Entry80): Int {
        val owner = utf(e.id)
        var bytes = 29 + owner + utf(e.kind) + utf(e.name) + utf(e.detail)
        for (row in listOf(e.aliases, e.related)) for (value in row) {
            bytes += 1 + owner + utf(value)
            require(bytes <= RECORD)
        }
        require(bytes <= RECORD)
        return bytes
    }

    fun checkBudget(entries: List<Entry80>) {
        var left = TOTAL
        for (e in entries) {
            left -= size(e)
            require(left >= 0)
        }
    }

    fun groups(entries: List<Entry80>): List<List<Entry80>> {
        val pages = ArrayList<List<Entry80>>()
        var start = 0
        var used = 0
        for ((i, entry) in entries.withIndex()) {
            val bytes = size(entry)
            if (used + bytes > PAGE) {
                pages.add(entries.subList(start, i))
                start = i
                used = 0
            }
            used += bytes
        }
        if (start < entries.size) pages.add(entries.subList(start, entries.size))
        return pages
    }

    fun encode(entries: List<Entry80>): ByteArray {
        require(entries.isNotEmpty())
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(94)
            for (e in entries) {
                out.writeByte(ENTRY)
                out.writeUTF(e.id)
                out.writeInt(e.version)
                out.writeUTF(e.kind)
                out.writeUTF(e.name)
                out.writeUTF(e.detail)
                out.writeLong(e.expiresAt)
                out.writeLong(e.changedAt)
                fun rows(kind: Int, values: List<String>) {
                    out.writeInt(values.size)
                    for (value in values) {
                        out.writeByte(kind)
                        out.writeUTF(e.id)
                        out.writeUTF(value)
                    }
                }
                rows(ALIAS, e.aliases)
                rows(RELATION, e.related)
                require(bytes.size() <= PAGE + 4)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): List<Entry80> {
        require(bytes.size in 5..PAGE + 4)
        val entries = mutableListOf<Entry80>()
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            require(input.readInt() == 94)
            while (input.available() > 0) {
                require(input.readUnsignedByte() == ENTRY)
                val id = input.readUTF()
                val version = input.readInt()
                val kind = input.readUTF()
                val name = input.readUTF()
                val detail = input.readUTF()
                val expires = input.readLong()
                val changed = input.readLong()
                fun rows(type: Int): List<String> {
                    val count = input.readInt()
                    require(count in 0..input.available() / 37)
                    return List(count) {
                        require(input.readUnsignedByte() == type && input.readUTF() == id)
                        input.readUTF()
                    }
                }
                entries.add(Entry80(id, version, kind, name, detail, rows(ALIAS), rows(RELATION), expires, changed))
            }
        }
        return entries
    }
}
