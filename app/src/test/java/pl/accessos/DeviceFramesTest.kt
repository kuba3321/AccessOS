package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class DeviceFramesTest {
    @Test fun stageIsBoundToACompletedQuestionBeforeAudio() {
        opened(DialogueSource.DEVICE).reject("stage")
        opened(DialogueSource.DEVICE, "speech", "processing", "stage", "stage", "audio").reject("stage")
        opened(DialogueSource.DEVICE, "speech", "processing", "speech").reject("stage")
        opened(DialogueSource.LIVE, "speech", "processing").reject("stage")
    }
    private val devices = listOf(DialogueSource.DEVICE, DialogueSource.DEVICE_TEST)

    private fun opened(source: DialogueSource, vararg frames: String): LiveFrameOrder {
        val order = LiveFrameOrder(source)
        order.accept("listening", captured = false)
        for (frame in frames) order.accept(frame, captured = true)
        return order
    }

    private fun LiveFrameOrder.reject(type: String, captured: Boolean = true) {
        assertThrows(IllegalArgumentException::class.java) { accept(type, captured) }
    }

    @Test fun noDeviceReadBeforeCaptureAndACompletedQuestion() {
        for (mode in devices) {
            for (type in listOf("speech", "processing", "tool", "audio", "drain")) {
                LiveFrameOrder(mode).reject(type)
                opened(mode).reject(type, captured = false)
            }
            for (type in listOf("listening", "processing", "tool", "audio", "drain", "unknown")) {
                opened(mode).reject(type)
            }
            for (type in listOf("tool", "audio", "drain")) opened(mode, "speech").reject(type)
            opened(mode, "speech", "processing").reject("processing")
        }
    }

    @Test fun aQuestionCanReadSeveralValuesButTheFirstAnswerChunkClosesTheWindow() {
        for (mode in devices) {
            val beforeAudio = opened(mode, "speech", "processing", "tool", "tool")
            assertFalse(beforeAudio.playing)
            beforeAudio.accept("audio", true)
            assertTrue(beforeAudio.playing)
            beforeAudio.reject("tool")
            for (type in listOf("audio", "drain", "tool", "processing")) {
                val afterAnswer = opened(mode, "speech", "processing", "audio", "audio", "drain")
                assertFalse(afterAnswer.playing)
                afterAnswer.reject(type)
            }
            opened(mode, "speech", "processing", "audio", "drain", "speech", "processing", "tool",
                "audio", "drain", "end")
        }
    }

    @Test fun interruptionInvalidatesThePreviousQuestionAndItsPlayback() {
        for (mode in devices) {
            opened(mode, "speech", "processing", "tool", "speech").reject("tool")
            opened(mode, "speech", "processing", "audio", "speech").reject("drain")
            val next = opened(mode, "speech", "processing", "audio", "speech")
            assertFalse(next.playing)
            next.accept("processing", true)
            next.accept("tool", true)
            next.accept("audio", true)
            assertTrue(next.playing)
        }
    }

    @Test fun onlyHybridSourcesMayReportBackgroundJobs() {
        for (source in DialogueSource.entries) {
            when (source) {
                DialogueSource.LIVE, DialogueSource.PRACTICE ->
                    opened(source, "job", "processing", "job", "audio", "drain", "job")
                DialogueSource.QWEN, DialogueSource.QWEN_PRACTICE,
                DialogueSource.DEVICE, DialogueSource.DEVICE_TEST ->
                    opened(source, "speech", "processing").reject("job")
                else -> assertThrows(IllegalArgumentException::class.java) { LiveFrameOrder(source) }
            }
        }
    }

    @Test fun planningEndsTheReadWindowAndIsScopedToOneQuestion() {
        for (mode in devices) {
            opened(mode).reject("planning")
            opened(mode, "speech").reject("planning")
            val order = opened(mode, "speech", "processing", "planning")
            order.reject("planning")
            order.reject("tool")
            order.accept("speech", true)
            order.accept("processing", true)
            order.accept("planning", true)
            order.accept("audio", true)
            order.reject("planning")
            order.accept("drain", true)
            order.reject("planning")
        }
        for (mode in DialogueSource.entries.filter { it.realtime && !it.deviceMode }) {
            opened(mode, "speech", "processing").reject("planning")
        }
    }

    @Test fun legacyStreamingAllowsToolCallsAfterPreambleAudio() {
        for (source in DialogueSource.entries.filter { it.realtime && !it.deviceMode }) {
            opened(source, "speech", "processing", "audio", "tool", "audio", "drain", "end")
            opened(source).reject("drain")
        }
    }

    @Test fun endIsAllowedEvenBeforeCaptureAndPermanentlyClosesTheConnection() {
        for (source in DialogueSource.entries.filter { it.realtime }) {
            val early = LiveFrameOrder(source)
            early.accept("end", false)
            early.reject("listening")
            opened(source).accept("end", false)
            opened(source, "speech", "processing", "end").reject("tool")
        }
    }
}
