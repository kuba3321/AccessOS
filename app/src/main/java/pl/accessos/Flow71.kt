package pl.accessos

import java.util.Collections

internal data class Node71(val id: String, val op: String, val args: List<String>)
internal data class Plan71(val nodes: List<Node71>, val outputs: List<String>)

internal enum class Status71 { VERIFIED, PARTIAL, FAILED, EXPIRED, CANCELLED }
internal enum class Unit71 { BYTES, PERCENT }
internal class Value71(val amount: Long, val unit: Unit71)
internal class Report71(
    val status: Status71, val outputs: Map<String, Value71> = emptyMap(),
    val failed: Set<String> = emptySet(), val skipped: Set<String> = emptySet()
)

/** A task-local, read-only graph. The owner supplies a monotonic clock and live
 * authorization. No worker may reissue a completed read, even after a revision. */
internal class Flow71 private constructor(
    private var plan: Plan71,
    private val now: () -> Long,
    private val timeoutMs: Long
) {
    companion object {
        private val sources = mapOf(
            "storage.free" to Unit71.BYTES, "storage.total" to Unit71.BYTES,
            "storage.used" to Unit71.BYTES, "battery.level" to Unit71.PERCENT,
            "battery.capacity" to Unit71.PERCENT
        )
        private val alternate = setOf("storage.free", "storage.total", "battery.level")
        private val binary = setOf("add", "subtract", "percent", "min", "max")
        private val commutative = setOf("add", "min", "max")

        fun valid(plan: Plan71, revision: Boolean = false): Boolean {
            if (plan.nodes.size !in 1..6 || plan.outputs.size !in 1..4 ||
                plan.outputs.distinct().size != plan.outputs.size) return false
            val units = mutableMapOf<String, Unit71>()
            val reads = mutableSetOf<String>()
            val required = plan.outputs.toMutableSet()
            for ((id, op, args) in plan.nodes) {
                if (id.length != 1 || id[0] !in 'a'..'f' || id in units) return false
                units[id] = when (op) {
                    "read", "alternate" -> {
                        val source = args.singleOrNull() ?: return false
                        if (op == "alternate" && (!revision || source !in alternate)) return false
                        if (!reads.add(source)) return false
                        sources[source] ?: return false
                    }
                    in binary -> {
                        if (args.size != 2 || args[0] == args[1]) return false
                        val unit = units[args[0]] ?: return false
                        if (unit != units[args[1]]) return false
                        required.addAll(args)
                        if (op == "percent") Unit71.PERCENT else unit
                    }
                    else -> return false
                }
            }
            // In a finite topological order every non-output must feed a later node.
            return required == units.keys
        }

        private fun Plan71.frozen() = Plan71(nodes.map { it.copy(args = it.args.toList()) }, outputs.toList())

        fun create(plan: Plan71, now: () -> Long, timeoutMs: Long = 12_000): Flow71? {
            val frozen = plan.frozen()
            if (timeoutMs <= 0 || !valid(frozen)) return null
            return Flow71(frozen, now, timeoutMs)
        }

        private fun measurement(source: String, raw: Long): Value71? {
            val valid = when (source) {
                "storage.free", "storage.used" -> raw >= 0
                "storage.total" -> raw > 0
                "battery.level" -> raw in 0..100
                "battery.capacity" -> raw == 100L
                else -> false
            }
            return if (valid) Value71(raw, sources.getValue(source)) else null
        }

        private fun usedStorage(op: String, args: List<String>, byId: Map<String, Node71>): Boolean =
            op == "subtract" && args.map { byId.getValue(it).args.singleOrNull() } ==
                listOf("storage.total", "storage.free")

        private fun calculate(op: String, left: Value71, right: Value71): Value71? {
            val a = left.amount
            val b = right.amount
            val value = when (op) {
                "add" -> Math.addExact(a, b)
                "subtract" -> Math.subtractExact(a, b)
                "min" -> minOf(a, b)
                "max" -> maxOf(a, b)
                "percent" -> {
                    if (b == 0L) return null
                    // Bound only the final quotient. 100*a can overflow even for valid inputs.
                    val ratio = a.toBigInteger() * 100L.toBigInteger() / b.toBigInteger()
                    if (ratio.bitLength() > 63) return null
                    return Value71(ratio.toLong(), Unit71.PERCENT)
                }
                else -> return null
            }
            return Value71(value, left.unit)
        }
    }

    private val start = now()
    private var running = false
    private var revised = false
    private var finished = false
    private var proofs: Map<String, Value71> = emptyMap()
    private var failures: Set<String> = emptySet()
    @Volatile private var closed: Status71? = null

    private fun expired() = now() - start !in 0L until timeoutMs

    @Synchronized private fun close(status: Status71): Report71 {
        if (closed == null) closed = status
        proofs = emptyMap()
        failures = emptySet()
        return Report71(checkNotNull(closed))
    }

    fun stop() { close(Status71.CANCELLED) }

    /** One correction after an actual failure. Keep the original output contract,
     * verified nodes, source bindings and operand order for noncommutative operations. */
    @Synchronized fun revise(plan: Plan71): Boolean {
        if (running || revised || !finished || failures.isEmpty() || closed != null) return false
        if (expired()) { close(Status71.EXPIRED); return false }
        val next = plan.frozen()
        if (!valid(next, revision = true) || next.outputs != this.plan.outputs) return false
        val before = this.plan.nodes.associateBy { it.id }
        val after = next.nodes.associateBy { it.id }
        val replacements = mutableSetOf<String>()
        val inserted = mutableSetOf<String>()
        for ((id, node) in before) {
            val update = after[id] ?: return false
            if (node == update) continue
            if (id in proofs) return false
            if (node.op in commutative && update.op == node.op && node.args == update.args.reversed()) continue
            if (id !in failures || node.op != "read") return false
            when {
                update.op == "alternate" && update.args == node.args -> Unit
                node.args.single() == "storage.used" && usedStorage(update.op, update.args, after) -> {
                    inserted.addAll(update.args.filterNot { it in before })
                }
                else -> return false
            }
            replacements.add(id)
        }
        if (replacements.isEmpty() || after.keys - before.keys != inserted ||
            inserted.any { after.getValue(it).op != "read" }) return false
        this.plan = next
        failures = failures - replacements
        revised = true
        finished = false
        return true
    }

    /** Never hold the monitor while waiting for an OS read. STOP closes the flow
     * immediately, and a late callback cannot publish or restore evidence. */
    fun run(active: () -> Boolean, authorized: () -> Boolean,
            read: (String, Boolean) -> Long?): Report71 {
        val values = mutableMapOf<String, Value71>()
        val failed = mutableSetOf<String>()
        val skipped = mutableSetOf<String>()
        synchronized(this) {
            closed?.let { return Report71(it) }
            if (running) return Report71(Status71.CANCELLED)
            running = true
            values.putAll(proofs)
            failed.addAll(failures)
        }
        fun gate(): Report71? {
            closed?.let { return Report71(it) }
            if (expired()) return close(Status71.EXPIRED)
            if (!active() || !authorized() || !active()) return close(Status71.CANCELLED)
            if (expired()) return close(Status71.EXPIRED)
            return closed?.let { Report71(it) }
        }
        try {
            val byId = plan.nodes.associateBy { it.id }
            for ((id, op, args) in plan.nodes) {
                gate()?.let { return it }
                if (id in values || id in failed) continue
                if (op in binary && !values.keys.containsAll(args)) {
                    skipped.add(id)
                    continue
                }
                val result = try {
                    if (op in binary) {
                        calculate(op, values.getValue(args[0]), values.getValue(args[1]))
                            ?.takeUnless { it.amount < 0 && usedStorage(op, args, byId) }
                    } else {
                        val key = args.single()
                        read(key, op == "alternate")?.let { measurement(key, it) }
                    }
                } catch (_: Exception) { null }
                gate()?.let { return it }
                if (result == null) failed.add(id) else values[id] = result
            }
            val outputs = plan.outputs.mapNotNull { id -> values[id]?.let { id to it } }.toMap()
            val status = when (outputs.size) {
                plan.outputs.size -> Status71.VERIFIED
                0 -> Status71.FAILED
                else -> Status71.PARTIAL
            }
            gate()?.let { return it }
            synchronized(this) {
                closed?.let { return Report71(it) }
                proofs = values
                failures = failed
                finished = true
                return Report71(status, Collections.unmodifiableMap(outputs),
                    Collections.unmodifiableSet(failed), Collections.unmodifiableSet(skipped))
            }
        } catch (_: Exception) {
            return close(Status71.CANCELLED)
        } finally {
            synchronized(this) { running = false }
        }
    }
}
