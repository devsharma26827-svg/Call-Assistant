package com.callassistant.ai.voice

import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.repository.CallSummaryRepository
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRecordingAndHistoryMatcherTest {
    @Test
    fun `CallAudioRecorder writes valid RIFF WAV header and boosts quiet caller audio`() {
        val tempDir = createTempDir("call_rec_test")
        val wavFile = File(tempDir, "session_1.wav")
        val recorder = CallAudioRecorder()
        recorder.startIfNeeded(wavFile)

        // Quiet caller speech (16kHz mono, amplitude ~3000) + AI TTS speech (48kHz stereo, 1200 frames -> 400 mono frames)
        val callerPcm = ByteArray(3200)
        val callerBb = ByteBuffer.wrap(callerPcm).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 1600) {
            callerBb.putShort((if (i % 2 == 0) 3000 else -3000).toShort())
        }
        val aiPcm48kStereo = ByteArray(1200 * 4)
        recorder.writeAiPcm48kStereo(aiPcm48kStereo)
        recorder.writeCallerPcm16kMono(callerPcm)

        val savedPath = recorder.finish()
        assertNotNull(savedPath)
        val bytes = wavFile.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals(44 + 400 * 2 + 3200, bytes.size)

        // Verify caller amplitude was boosted for clarity (> 3000)
        val sampleAfterAi = ByteBuffer.wrap(bytes, 44 + 400 * 2, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
        assertTrue("Expected boosted caller sample > 8000, got $sampleAfterAi", sampleAfterAi > 8000)
        tempDir.deleteRecursively()
    }

    @Test
    fun `findMatchingNote matches normalized phone digits and call timestamp window`() {
        val callStart = 1_797_173_869_000L
        val note = CallSummaryNote(
            id = "n1",
            callerName = "Papa",
            phoneNumber = "+919784147771",
            dateText = "13 Dec 2026",
            timeText = "08:28:57 PM",
            durationSeconds = 68L,
            timestampMillis = callStart + 68_000L,
            conciseSummary = "Notes inquiry",
            recordingFilePath = "/tmp/n1.wav",
        )
        val found = CallSummaryRepository.findMatchingNote(
            phoneNumber = "09784147771",
            callStartMillis = callStart,
            durationSeconds = 68L,
            notes = listOf(note),
        )
        assertNotNull(found)
        assertEquals("n1", found?.id)
    }
}
