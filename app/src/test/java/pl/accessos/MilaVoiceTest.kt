package pl.accessos

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class MilaVoiceTest {
    @Test fun liveCuesAreRestrictedToActiveProfiles() {
        for (name in listOf("elara","lira","hekate","luna")) {
            val r = MilaVoices.read(name,"listen") { path ->
                assertEquals("mila46/$name/listen.pcm", path)
                java.io.ByteArrayInputStream(ByteArray(4800) { 4 })
            }
            assertEquals(name != "luna", r != null)
        }
    }

    @Test fun failedPreviewSignalsOnlyInForeground() {
        assertNull(previewFailureFeedback(36, false))
        assertEquals(android.view.HapticFeedbackConstants.REJECT, previewFailureFeedback(30, true))
        assertEquals(android.view.HapticFeedbackConstants.LONG_PRESS, previewFailureFeedback(28, true))
    }
    @Test fun allFifteenNamesIdentifyTheirOriginalRecordingButAreNotServiceIds() {
        val auditions = MilaAuditions({ listOf("1.pcm", "2.pcm", "3.pcm") }, { null }, { _, _ -> error("Bez zapisu") })
        val ids = listOf("ada", "ewa", "iga", "ola", "zosia")
        val expected = "Luna Selena Elara Diana Kalisto Hekate Lira Wega Astra Leda Miranda Rea Talasa Dione Asteria".split(" ")
        val actual = ids.flatMap { id -> auditions.variants(id).map { auditions.name(id, it) } }
        assertEquals(expected, actual)
        assertEquals(15, actual.toSet().size)
        assertEquals(expected.map { it.lowercase() }, ids.flatMap { id ->
            (1..3).map { MilaVoices.variantId(id, it) }
        })
        assertEquals(listOf("local"), MilaVoiceCatalog(actual.toSet(), actual.toSet()).available)
        assertEquals("Justyna", MilaVoices.name("local"))
        assertEquals("Ada", MilaVoices.name("ada"))
        assertTrue(expected.all { it in auditions.summary() })
    }

    @Test fun everyNamedVoiceCanBeRestoredAndRequiresItsOwnServerConfirmation() {
        val ids = "luna selena elara diana kalisto hekate lira wega astra leda miranda rea talasa dione asteria".split(" ")
        val map = MilaVoiceMap()
        val previews = ids.toSet()
        map.update(ids.reversed() + listOf("luna", "Luna", "unknown"))
        assertEquals(listOf("local") + ids, map.catalog(previews).available)
        ids.forEach { id ->
            assertEquals(id, MilaVoices.saved(id))
            assertEquals(id.replaceFirstChar { it.uppercaseChar() }, MilaVoices.name(id))
        }
        map.update(listOf("ada", "selena"))
        assertEquals(listOf("local", "selena"), map.catalog(previews).available)
        assertEquals(listOf("local"), map.catalog(previews - "selena").available)
        map.update(null)
        assertEquals(listOf("local"), map.catalog(previews).available)
        assertEquals("local", MilaVoices.saved("Luna"))
    }

    @Test fun onlyOriginalNumberedFilesEnableEachVariantIndependentlyOfLegacyVoices() {
        val previews = MilaVoices.previews { path ->
            when (path) {
                "mila42/ada" -> listOf("preview.pcm")
                "mila45/ada" -> listOf("2.pcm", "01.pcm", "4.pcm")
                "mila45/iga" -> listOf("1.pcm", "3.pcm", "preview.pcm")
                else -> throw java.io.IOException()
            }
        }
        assertEquals(setOf("ada", "selena", "lira", "astra"), previews)
        assertEquals(listOf("local", "lira"), MilaVoiceCatalog(previews, setOf("luna", "iga", "lira")).available)
    }

    @Test fun selectedVariantUsesItsExactRecordingAndNeverBorrowsALegacyCue() {
        val opened = mutableListOf<String>()
        val pcm = ByteArray(24000) { 42 }
        val assets = { path: String -> opened.add(path); pcm.inputStream() }
        assertNull(MilaVoices.read("selena", "listen", assets))
        assertNull(MilaVoices.read("selena", "../preview", assets))
        assertArrayEquals(pcm, MilaVoices.read("selena", "preview", assets))
        assertArrayEquals(pcm, MilaVoices.read("asteria", "preview", assets))
        assertEquals(listOf("mila45/ada/2.pcm", "mila45/zosia/3.pcm"), opened)
    }

    @Test fun restoredNumbersAreSpokenByNameAndTheNextSampleHasItsOwnSaveAction() {
        val prefs = mutableMapOf("ada" to 1, "zosia" to 3)
        val auditions = MilaAuditions({ listOf("1.pcm", "2.pcm", "3.pcm") },
            { prefs[it] }, { id, n -> if (n == null) prefs.remove(id) else prefs[id] = n })
        assertEquals("Cofnij wybór głosu Luna", auditions.action("ada", null))
        assertEquals("Zapamiętaj głos Selena", auditions.action("ada", 2))
        assertTrue(auditions.summary().contains("Luna"))
        assertTrue(auditions.summary().contains("Asteria"))
        assertTrue(auditions.toggle("ada", 2))
        assertEquals(mapOf("ada" to 2, "zosia" to 3), prefs)
        assertFalse(auditions.summary().contains("Luna"))
        assertTrue(auditions.summary().contains("Selena"))
        assertEquals("Cofnij wybór głosu Selena", auditions.action("ada", null))
    }

    @Test fun offlineFavoritesSurviveRestartAndDoNotEnableAnExternalConversation() {
        val saved = mutableMapOf<String, Int>()
        fun open() = MilaAuditions({ listOf("1.pcm", "2.pcm", "3.pcm") },
            { saved[it] }, { id, number -> if (number == null) saved.remove(id) else saved[id] = number })
        val first = open()
        for (profile in listOf("ada", "ewa", "iga", "ola", "zosia")) {
            assertEquals(listOf(1, 2, 3), first.variants(profile))
            assertNull(first.favorite(profile))
            assertTrue(first.toggle(profile, 2))
        }
        val again = open()
        assertEquals(2, again.favorite("ewa"))
        assertTrue(again.toggle("ewa", 3))
        assertEquals(3, open().favorite("ewa"))
        assertTrue(again.toggle("ewa", 3))
        assertNull(open().favorite("ewa"))
        assertEquals(2, open().favorite("iga"))
        assertEquals(listOf("local"), MilaVoiceCatalog(emptySet(), saved.keys).available)
    }

    @Test fun noFavoriteIsSubstitutedWhenTheOriginalSampleDisappears() {
        val stored = mutableMapOf("ada" to 3, "iga" to 30)
        val auditions = MilaAuditions({ listOf("1.pcm", "03.pcm", "4.pcm", "preview.pcm") },
            { stored[it] }, { _, _ -> error("Nie zmieniaj wyboru") })
        assertEquals(listOf(1), auditions.variants("ada"))
        assertTrue(auditions.variants("../ola").isEmpty())
        assertEquals(3, auditions.favorite("ada"))
        assertNull(auditions.favorite("iga"))
        assertFalse(auditions.toggle("local", 1))
        assertFalse(auditions.toggle("ada", 2))
        assertFalse(auditions.toggle("ada", 5))
    }

    @Test fun comparisonReadsOnlyNumberedSamplesAndCannotLoadCuesOrEmptyFiles() {
        val pcm = ByteArray(640000) { 35 }
        val opened = mutableListOf<String>()
        val assets = { path: String -> opened.add(path); pcm.inputStream() }
        assertNull(MilaVoices.readVariant("ada", 0, assets))
        assertNull(MilaVoices.readVariant("../ada", 1, assets))
        assertNull(MilaVoices.readVariant("local", 2, assets))
        assertNull(MilaVoices.read("ada", "3", assets))
        assertArrayEquals(pcm, MilaVoices.readVariant("ada", 3, assets))
        assertEquals(listOf("mila45/ada/3.pcm"), opened)
        assertNull(MilaVoices.readVariant("ewa", 2) { ByteArray(48000).inputStream() })
        assertNull(MilaVoices.readVariant("iga", 3) { throw java.io.IOException() })
    }

    @Test fun anExistingPreferenceCanStillBeRemovedWithoutTheAssets() {
        var stored: Int? = 2
        val auditions = MilaAuditions({ emptyList() }, { stored }, { _, number -> stored = number })
        assertTrue(auditions.toggle("ewa", 2))
        assertNull(stored)
        assertFalse(auditions.toggle("ewa", 2))
    }

    @Test fun stoppingTheNextIntroductionKeepsUndoForTheSavedSample() {
        var stored: Int? = 1
        val auditions = MilaAuditions({ listOf("1.pcm", "2.pcm") }, { stored }, { _, n -> stored = n })
        assertEquals(2, auditions.candidate("ada", heard = 2))
        // A new announcement starts. STOP drops the callback that would mark Ada 2 as heard.
        val undo = auditions.candidate("ada", heard = null)
        assertEquals(1, undo)
        assertTrue(auditions.toggle("ada", requireNotNull(undo)))
        assertNull(stored)
        assertNull(auditions.candidate("ada", heard = null))
    }

    @Test fun pendingRecheckImmediatelyDisablesPreviouslyConfirmedVoices() {
        val map = MilaVoiceMap()
        map.update(listOf("ada"))
        map.update(null)
        assertTrue(map.catalog(setOf("ada")).unconfirmed)
        assertEquals(listOf("local"), map.catalog(setOf("ada")).available)
    }

    @Test fun afterRestartKeepTheChoiceAndUpdateOnlyWhenTheServerConfirmsTheVoice() {
        val saved = MilaVoices.saved("ada")
        val map = MilaVoiceMap()
        val snapshots = mutableListOf<List<String>>()
        val previews = setOf("ada")
        map.observe { snapshots.add(map.catalog(previews).available) }
        assertTrue(map.catalog(previews).unconfirmed)
        assertEquals(listOf("local"), map.catalog(previews).available)
        map.update(listOf("local", "ada", "ewa"))
        assertFalse(map.catalog(previews).unconfirmed)
        assertTrue(saved in map.catalog(previews).available)
        map.update(emptyList())
        assertFalse(saved in map.catalog(previews).available)
        assertFalse(map.catalog(previews).unconfirmed)
        map.observe(null)
        map.update(listOf("ada"))
        assertEquals(listOf(listOf("local", "ada"), listOf("local")), snapshots)
    }

    @Test fun onlyOriginalPreviewsMappedByTheServerCanBeChosen() {
        val catalog = MilaVoiceCatalog(setOf("ola", "ewa", "unknown"), setOf("ada", "ewa", "unknown"))
        assertEquals(listOf("local", "ewa"), catalog.available)
        assertTrue(catalog.canPreview("ola"))
        assertFalse(catalog.canPreview("ada"))
        assertFalse(catalog.canPreview("unknown"))
        assertEquals(listOf("local"), MilaVoiceCatalog(emptySet(), emptySet()).available)
    }

    @Test fun anUnavailableSavedChoiceIsNeverSilentlyReplaced() {
        assertEquals("local", MilaVoices.saved(null))
        assertEquals("local", MilaVoices.saved("../ola"))
        assertEquals("iga", MilaVoices.saved("iga"))
        assertEquals("Iga", MilaVoices.name("iga"))
    }

    @Test fun clipsAreBoundedAndOnlyReadFromKnownVoiceAndCuePaths() {
        val opened = mutableListOf<String>()
        val pcm = ByteArray(24000) { 42 }
        val assets = { path: String -> opened.add(path); pcm.inputStream() }
        assertNull(MilaVoices.read("ada", "../preview", assets))
        assertNull(MilaVoices.read("../ada", "listen", assets))
        assertNull(MilaVoices.read("local", "listen", assets))
        assertTrue(opened.isEmpty())
        assertArrayEquals(pcm, MilaVoices.read("ada", "listen", assets))
        assertEquals(listOf("mila42/ada/listen.pcm"), opened)
        for (invalid in listOf(ByteArray(24000), ByteArray(24001) { 9 }, ByteArray(480001) { 10 })) {
            assertNull(MilaVoices.read("zosia", "cancel") { invalid.inputStream() })
        }
        assertNull(MilaVoices.read("iga", "offline") { throw java.io.IOException() })
    }

    private val callbacks = LinkedBlockingQueue<() -> Unit>()
    private val events = mutableListOf<String>()
    private val writes = LinkedBlockingQueue<Short>()
    private val closed = CountDownLatch(1)
    private val writeAttempted = CountDownLatch(1)
    @Volatile private var head = 0L
    @Volatile private var writable = true
    @Volatile private var routeLost = false

    @Volatile private var outputIds = setOf(7)
    private val route = TurnRoute()
    private val stream = player()

    private fun player() = MilaVoiceStream({
        object : MilaVoiceOutput {
            override fun outputs() = outputIds
            override fun start() = Unit
            override fun write(samples: ShortArray, offset: Int, count: Int): Int {
                writeAttempted.countDown()
                if (!writable) return 0
                writes.add(samples[offset])
                return 1
            }
            override fun endInput() = Unit
            override fun playedFrames(): Long {
                check(!routeLost)
                return head
            }
            override fun close() = closed.countDown()
        }
    }, { callbacks.add(it) }, { events.add("started") }, { events.add("done=$it") }, route)

    private fun <T> LinkedBlockingQueue<T>.next(): T = checkNotNull(poll(3, TimeUnit.SECONDS))
    @After fun close() { stream.stop() }

    @Test fun changingOutputsBetweenSentencesBlocksTheSecondBeforeAnySpeech() {
        stream.write(byteArrayOf(9, 2))
        stream.finish()
        assertEquals(521, writes.next().toInt())
        head = 1
        callbacks.next()()
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
        val second = player()
        try {
            outputIds = setOf(8)
            second.write(byteArrayOf(10, 2))
            second.finish()
            callbacks.next()()
            assertTrue(writes.isEmpty())
            assertEquals(listOf("started", "done=true", "done=false"), events)
        } finally { second.stop() }
    }

    @Test fun whenTheRouteIsInitiallyUnknownOnlyPaddingCanBeQueued() {
        outputIds = emptySet()
        stream.write(byteArrayOf(9, 2))
        stream.finish()
        assertEquals(0, writes.next().toInt())
        outputIds = setOf(7)
        var frames = 1
        while (writes.next().toInt() == 0) frames++
        head = frames.toLong()
        assertNull(callbacks.poll(30, TimeUnit.MILLISECONDS))
        head++
        callbacks.next()()
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
    }

    @Test fun unplugDuringInitialSilenceCannotExposeSpeechOrReportSuccess() {
        route.changed(setOf(7))
        outputIds = emptySet()
        stream.write(byteArrayOf(9, 2))
        assertEquals(0, writes.next().toInt())
        outputIds = setOf(7, 8)
        callbacks.next()()
        assertTrue(writes.all { it.toInt() == 0 })
        assertEquals(listOf("done=false"), events)
    }

    @Test fun firstSignalAndLastSampleAreBasedOnPresentationAndCanSpanNetworkReads() {
        stream.write(byteArrayOf(0, 0, 3))
        stream.write(byteArrayOf(1, -1, -1))
        assertEquals(listOf(0, 259, -1), List(3) { writes.next().toInt() })
        assertTrue(callbacks.isEmpty())
        head = 2
        callbacks.next()()
        assertEquals(listOf("started"), events)
        stream.finish()
        assertFalse(closed.await(30, TimeUnit.MILLISECONDS))
        head = 3
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        callbacks.next()()
        assertEquals(listOf("started", "done=true"), events)
    }

    @Test fun stopDuringBackpressureDoesNotDependOnAnotherPacket() {
        writable = false
        stream.write(byteArrayOf(1, 7))
        assertTrue(writeAttempted.await(3, TimeUnit.SECONDS))
        stream.stop()
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        stream.write(byteArrayOf(1, 7))
        stream.finish()
        assertTrue(callbacks.isEmpty() && writes.isEmpty())
    }

    @Test fun stopDropsAlreadyPostedStartAndDone() {
        stream.write(byteArrayOf(4, 6))
        stream.finish()
        writes.next()
        head = 1
        val start = callbacks.next()
        val end = callbacks.next()
        stream.stop()
        start()
        end()
        assertTrue(events.isEmpty())
    }

    @Test fun lostRouteDuringNetworkGapIsAFailure() {
        stream.write(byteArrayOf(3, 5))
        writes.next()
        routeLost = true
        callbacks.next()()
        assertTrue(closed.await(3, TimeUnit.SECONDS))
        assertEquals(listOf("done=false"), events)
    }

    @Test fun truncatedSampleCannotBeAcknowledged() {
        stream.write(byteArrayOf(7))
        stream.finish()
        callbacks.next()()
        assertEquals(listOf("done=false"), events)
    }

    @Test fun silenceCannotBeAcknowledged() {
        stream.write(byteArrayOf(0, 0))
        writes.next()
        head = 1
        stream.finish()
        callbacks.next()()
        assertEquals(listOf("done=false"), events)
    }
}
