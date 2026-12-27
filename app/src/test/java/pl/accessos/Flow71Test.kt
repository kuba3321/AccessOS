package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Flow71Test {
    private fun n(id: String, op: String, vararg args: String) = Node71(id, op, args.toList())
    private val free = n("a", "read", "storage.free")
    private val total = n("b", "read", "storage.total")
    private val used = n("c", "subtract", "b", "a")
    private val percent = n("d", "percent", "c", "b")
    private val plan = Plan71(listOf(free, total, used, percent), listOf("d", "c"))

    @Test fun onlyPriorTypedResultsAndReachableOutputs() {
        assertTrue(Flow71.valid(plan))
        for (invalid in listOf(
            listOf(free, total, used, percent, n("e", "read", "battery.level")),
            listOf(free, total, n("c", "subtract", "b", "100"), percent),
            listOf(free, used, total, percent),
            listOf(free, total, n("c", "add", "d", "b"), percent),
            listOf(free, n("b", "read", "battery.level"), used, percent),
            listOf(free, n("b", "read", "storage.free"), used, percent),
            listOf(free, total, used, n("d", "send", "c", "a")),
            listOf(free, total, used, n("d", "min", "b", "a", "c")),
            listOf(free, total, used, used, percent),
            listOf(n("a", "alternate", "storage.free"), total, used, percent)
        )) assertFalse(Flow71.valid(plan.copy(nodes = invalid)))
        for (invalid in listOf(listOf("d","d"), listOf("x"), emptyList()))
            assertFalse(Flow71.valid(plan.copy(outputs = invalid)))
    }

    private fun Flow71.execute(read: (String, Boolean) -> Long?) = run({ true }, { true }, read)

    @Test fun onlyVerifiedOutputsSurviveAndCannotBeRewritten() {
        val args = mutableListOf("storage.free")
        val results = mutableListOf("d", "c")
        val flow = Flow71.create(Plan71(listOf(free.copy(args = args), total, used, percent), results), { 0 })!!
        args[0] = "storage.used"
        results.clear()
        val r = flow.execute { source, _ -> if (source == "storage.free") 1L else 3L }
        assertEquals(Status71.VERIFIED, r.status)
        assertEquals(listOf("d", "c"), r.outputs.keys.toList())
        assertEquals(66L, r.outputs.getValue("d").amount)
        assertEquals(Unit71.PERCENT, r.outputs.getValue("d").unit)
        assertEquals(2L, r.outputs.getValue("c").amount)
        assertEquals(Unit71.BYTES, r.outputs.getValue("c").unit)
        assertFalse(r.outputs.getValue("d").toString().contains("amount="))
        assertThrows(UnsupportedOperationException::class.java) {
            (r.outputs as MutableMap).clear()
        }
        assertFalse(flow.revise(plan))
        assertEquals(Status71.VERIFIED, flow.execute { _, _ -> throw AssertionError() }.status)
    }

    @Test fun failedReadMaySwitchMethodOnceWithSameIdButCannotChangeSemantics() {
        val initial = plan.copy(outputs = listOf("b", "d"))
        val flow = Flow71.create(initial, { 1 })!!
        val first = flow.execute { name, _ -> if (name == "storage.free") null else 10L }
        assertEquals(Status71.PARTIAL, first.status)
        assertEquals(setOf("a"), first.failed)
        assertEquals(setOf("c", "d"), first.skipped)
        assertEquals(setOf("b"), first.outputs.keys)
        val alternate = n("a", "alternate", "storage.free")
        val revised = initial.copy(nodes = listOf(total, alternate, used, percent))
        assertTrue(Flow71.valid(revised, revision = true))
        assertFalse(flow.revise(revised.copy(outputs = listOf("d", "b"))))
        assertFalse(flow.revise(revised.copy(nodes = listOf(total, alternate,
            n("c", "subtract", "a", "b"), percent))))
        assertFalse(flow.revise(revised.copy(nodes = listOf(total.copy(op = "alternate"), alternate, used, percent))))
        assertFalse(flow.revise(revised.copy(nodes = listOf(total, n("a", "alternate", "storage.used"), used, percent))))
        assertTrue(flow.revise(revised))
        val r = flow.execute { name, alt ->
            assertEquals("storage.free", name)
            assertTrue(alt)
            4L
        }
        assertEquals(Status71.VERIFIED, r.status)
        assertEquals(60L, r.outputs.getValue("d").amount)
        assertTrue(r.skipped.isEmpty() && r.failed.isEmpty())
        assertFalse(flow.revise(initial))
    }

    @Test fun insertsOnlyRequiredSubgoalsForFailedUsedStorageAndReusesVerifiedRead() {
        val initial = Plan71(listOf(n("c", "read", "storage.used"), total, percent), listOf("d"))
        val flow = Flow71.create(initial, { 0 })!!
        val revised = plan.copy(outputs = listOf("d"))
        assertFalse(flow.revise(revised))
        val failed = flow.execute { name, _ -> if (name == "storage.total") 80L else throw IllegalStateException() }
        assertEquals(Status71.FAILED, failed.status)
        assertFalse(flow.revise(revised.copy(nodes = listOf(free, total, used.copy(op = "add"), percent))))
        assertFalse(flow.revise(revised.copy(nodes = listOf(free.copy(op = "alternate"), total, used, percent))))
        assertTrue(flow.revise(revised))
        val r = flow.execute { name, alt ->
            assertEquals("storage.free", name)
            assertFalse(alt)
            20L
        }
        assertEquals(75L, r.outputs.getValue("d").amount)
    }

    @Test fun alternativeNeverLoopsAndCannotChangeFrozenRead() {
        val p = Plan71(listOf(free), listOf("a"))
        val flow = Flow71.create(p, { 0 })!!
        val revised = p.copy(nodes = listOf(free.copy(op = "alternate")))
        assertEquals(Status71.FAILED, flow.execute { _, _ -> null }.status)
        assertFalse(flow.revise(p))
        assertTrue(flow.revise(revised))
        assertEquals(Status71.FAILED, flow.execute { _, _ -> null }.status)
        assertFalse(flow.revise(p))
        assertFalse(flow.revise(revised))
        assertEquals(Status71.FAILED, flow.execute { _, _ -> throw AssertionError() }.status)
    }

    @Test fun arithmeticUsesExactIntermediateAndFailsClosedOnOutOfRange() {
        fun result(op: String, a: Long, b: Long): Long? {
            val p = Plan71(listOf(free, total, n("c", op, "a", "b")), listOf("c"))
            return Flow71.create(p, { 0 })!!.execute { s, _ ->
                if (s == "storage.free") a else b
            }.outputs["c"]?.amount
        }
        assertEquals(99L, result("percent", Long.MAX_VALUE - 1, Long.MAX_VALUE))
        assertNull(result("add", 1, Long.MAX_VALUE))
        assertEquals(-10L, result("subtract", 10, 20))
        assertEquals(10L, result("min", 10, 20))
        assertEquals(20L, result("max", 10, 20))
        val p = Plan71(listOf(free, total, n("c", "percent", "b", "a")), listOf("c"))
        assertEquals(Status71.FAILED, Flow71.create(p, { 0 })!!.execute { s, _ ->
            if (s == "storage.free") 0 else 10
        }.status)
    }

    @Test fun invalidReadingsNeverFeedChildren() {
        for ((key, bad) in mapOf("battery.level" to 101L, "battery.capacity" to 90L, "storage.free" to -1L,
            "storage.used" to -1L, "storage.total" to 0L)) {
            val p = Plan71(listOf(n("a", "read", key)), listOf("a"))
            assertEquals(Status71.FAILED, Flow71.create(p, { 0 })!!.execute { _, _ -> bad }.status)
        }
        assertFalse(Flow71.valid(Plan71(listOf(n("a", "alternate", "battery.capacity")), listOf("a")), true))
    }

    @Test fun stopRevocationOrExpiryDuringReadDiscardsEvenVerifiedOutputs() {
        for (cause in listOf("stop", "revoke", "expire", "cancel")) {
            var now = 0L
            var authorized = true
            var active = true
            val flow = Flow71.create(plan.copy(outputs = listOf("a", "d")), { now }, 10)!!
            val r = flow.run({ active }, { authorized }) { source, _ ->
                if (source == "storage.total") when (cause) {
                    "stop" -> flow.stop()
                    "revoke" -> authorized = false
                    "expire" -> now = 10
                    "cancel" -> active = false
                }
                1L
            }
            assertTrue(r.outputs.isEmpty())
            assertEquals(if (cause == "expire") Status71.EXPIRED else Status71.CANCELLED, r.status)
            assertTrue(flow.execute { _, _ -> throw AssertionError() }.outputs.isEmpty())
        }
    }

    @Test fun correctionDoesNotRenewClockOrRestoreExpiredProof() {
        var t = 0L
        val flow = Flow71.create(plan, { t }, 10)!!
        flow.execute { src, _ -> if (src == "storage.free") null else 100L }
        t = 9
        assertTrue(flow.revise(plan.copy(nodes = listOf(free.copy(op = "alternate"), total, used, percent))))
        t = 10
        val result = flow.execute { _, _ -> throw AssertionError() }
        assertEquals(Status71.EXPIRED, result.status)
        assertTrue(result.outputs.isEmpty())
    }

    @Test fun bothReplacementInputsMayBeNewButTheirOrderAndOriginAreFixed() {
        val p = Plan71(listOf(n("c", "read", "storage.used")), listOf("c"))
        val revised = Plan71(listOf(free, total, used), listOf("c"))
        for (available in listOf(10L, 101L)) {
            val flow = Flow71.create(p, { 0 })!!
            flow.execute { _, _ -> null }
            assertFalse(flow.revise(revised.copy(nodes = listOf(free, total,
                n("c", "subtract", "a", "b")))))
            assertTrue(flow.revise(revised))
            val report = flow.execute { src, _ -> if (src == "storage.total") 100L else available }
            if (available == 10L) assertEquals(90L, report.outputs.getValue("c").amount)
            else assertEquals(Status71.FAILED, report.status)
        }
    }

    @Test fun structuralChecksDoNotAuthorizeForeignSourcesOrMalformedGraphs() {
        for (invalid in listOf(
            Plan71(listOf(n("g", "read", "battery.capacity")), listOf("g")),
            Plan71(listOf(n("a", "read", "storage.secret")), listOf("a")),
            Plan71(listOf(free, n("b", "max", "a", "a")), listOf("b")),
            Plan71(listOf(free), listOf("a", "b")),
            Plan71(listOf(free, total, used, percent, n("e", "read", "battery.level")),
                listOf("a", "b", "c", "d", "e"))
        )) assertNull(Flow71.create(invalid, { 0 }))
    }

    @Test fun noReadWhenAuthorizationCheckFailsOrStopWinsDuringCheck() {
        for (stop in listOf(false, true)) {
            val flow = Flow71.create(plan, { 0 })!!
            val result = flow.run({ true }, {
                if (!stop) throw IllegalStateException()
                flow.stop()
                true
            }) { _, _ -> throw AssertionError() }
            assertEquals(Status71.CANCELLED, result.status)
        }
    }
}
