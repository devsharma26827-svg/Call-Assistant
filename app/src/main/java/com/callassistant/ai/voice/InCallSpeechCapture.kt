package com.callassistant.ai.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.core.content.ContextCompat
import com.callassistant.voicecore.DeepgramSttClient
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Half-duplex in-app 16kHz PCM recorder + energy VAD + Deepgram Nova-3 STT.
 * Runs directly inside com.callassistant.ai (ROLE_DIALER + FGS_MICROPHONE) to hear the caller
 * over speakerphone when external Google SpeechRecognizer is blocked during MODE_IN_CALL.
 */
class InCallSpeechCapture(
    private val context: Context,
    private val scope: CoroutineScope,
    private val deepgramClient: DeepgramSttClient = DeepgramSttClient(),
) {
    private var activeJob: Job? = null

    fun isCapturing(): Boolean = activeJob?.isActive == true

    fun stop() {
        activeJob?.cancel()
        activeJob = null
    }

    fun startSingleTurn(
        deepgramApiKey: String,
        onTranscript: (String) -> Unit,
        onNoSpeech: () -> Unit,
        onUnavailable: (reason: String) -> Unit,
    ) {
        stop()
        if (deepgramApiKey.isBlank()) {
            onUnavailable("Deepgram API key blank")
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            onUnavailable("RECORD_AUDIO permission missing")
            return
        }

        activeJob = scope.launch(Dispatchers.IO) {
            val minBufBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(CHUNK_BYTES * 4)

            val (recorder, sourceName) = openBestAudioRecord(minBufBytes)
            if (recorder == null) {
                onUnavailable("AudioRecord failed to initialize on all audio sources")
                return@launch
            }

            val shortBuf = ShortArray(CHUNK_SHORTS)
            val preRoll = ArrayDeque<ByteArray>(PRE_ROLL_CHUNKS)
            val capturedPcm = ByteArrayOutputStream(64 * 1024)
            var speechStarted = false
            var speechStartedAt = 0L
            var lastVoiceAt = 0L
            var peakRms = 0.0
            val startedAt = System.currentTimeMillis()

            try {
                recorder.startRecording()
                Log.i(TAG, "[DG_STT_REC_START] source=$sourceName")

                while (isActive) {
                    val readShorts = recorder.read(shortBuf, 0, shortBuf.size)
                    if (readShorts < 0) {
                        onUnavailable("AudioRecord read error=$readShorts")
                        return@launch
                    }
                    if (readShorts == 0) continue

                    val rms = computeRms(shortBuf, readShorts)
                    if (rms > peakRms) peakRms = rms
                    val pcmChunk = shortsToLittleEndianBytes(shortBuf, readShorts)
                    val now = System.currentTimeMillis()

                    if (!speechStarted) {
                        if (rms >= VOICE_RMS_THRESHOLD) {
                            speechStarted = true
                            speechStartedAt = now
                            lastVoiceAt = now
                            while (preRoll.isNotEmpty()) {
                                capturedPcm.write(preRoll.removeFirst())
                            }
                            capturedPcm.write(pcmChunk)
                            Log.d(TAG, "[DG_STT_SPEECH_DETECTED] rms=${rms.toInt()} source=$sourceName")
                        } else {
                            if (preRoll.size >= PRE_ROLL_CHUNKS) preRoll.removeFirst()
                            preRoll.addLast(pcmChunk)

                            if (now - startedAt > 2000L && peakRms < 1.0) {
                                Log.w(TAG, "[DG_STT_ZERO_PCM] source=$sourceName returned silence/zeros")
                                onUnavailable("Mic PCM stream is silent on $sourceName")
                                return@launch
                            }
                            if (now - startedAt > IDLE_TIMEOUT_MS) {
                                onNoSpeech()
                                return@launch
                            }
                        }
                    } else {
                        capturedPcm.write(pcmChunk)
                        if (rms >= VOICE_CONTINUE_THRESHOLD) {
                            lastVoiceAt = now
                        }
                        val silenceElapsed = now - lastVoiceAt
                        val speechElapsed = now - speechStartedAt
                        if (silenceElapsed >= SILENCE_HANGOVER_MS || speechElapsed >= MAX_SPEECH_MS) {
                            break
                        }
                    }
                }
            } catch (t: Throwable) {
                if (isActive) {
                    Log.w(TAG, "Capture failed: ${t.message}")
                    onUnavailable(t.message ?: "Capture exception")
                }
                return@launch
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }

            if (!isActive) return@launch
            val pcmBytes = capturedPcm.toByteArray()
            if (pcmBytes.size < MIN_SPEECH_BYTES) {
                onNoSpeech()
                return@launch
            }

            val transcript = deepgramClient.transcribePcm16kMono(deepgramApiKey, pcmBytes)
            if (!isActive) return@launch
            if (!transcript.isNullOrBlank()) {
                Log.i(TAG, "[DG_STT_OK] text=$transcript")
                onTranscript(transcript)
            } else {
                Log.d(TAG, "[DG_STT_EMPTY] peakRms=${peakRms.toInt()} bytes=${pcmBytes.size}")
                onNoSpeech()
            }
        }
    }

    private fun openBestAudioRecord(bufferSizeBytes: Int): Pair<AudioRecord?, String> {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            MediaRecorder.AudioSource.MIC to "MIC",
            MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
        )
        for ((source, label) in sources) {
            val rec = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes,
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec to label
            }
            runCatching { rec?.release() }
        }
        return null to "NONE"
    }

    private fun computeRms(buf: ShortArray, count: Int): Double {
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = buf[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }

    private fun shortsToLittleEndianBytes(buf: ShortArray, count: Int): ByteArray {
        val out = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = buf[i].toInt()
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        return out
    }

    companion object {
        private const val TAG = "CallAssistantVoice"
        private const val SAMPLE_RATE = 16000
        private const val CHUNK_SHORTS = 640 // 40ms @ 16kHz
        private const val CHUNK_BYTES = CHUNK_SHORTS * 2
        private const val PRE_ROLL_CHUNKS = 6
        private const val VOICE_RMS_THRESHOLD = 280.0
        private const val VOICE_CONTINUE_THRESHOLD = 190.0
        private const val SILENCE_HANGOVER_MS = 900L
        private const val IDLE_TIMEOUT_MS = 8500L
        private const val MAX_SPEECH_MS = 9500L
        private const val MIN_SPEECH_BYTES = 8000 // ~250ms minimum speech
    }
}
