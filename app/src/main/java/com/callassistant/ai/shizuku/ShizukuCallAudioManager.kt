package com.callassistant.ai.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import android.util.Log
import com.callassistant.ai.voice.CallDiagLogger
import com.callassistant.voicecore.DeepgramSttClient
import com.callassistant.voicecore.TelephonyPcmConverter
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

enum class ShizukuReadyState(val label: String) {
    NOT_INSTALLED("Shizuku Not Installed"),
    NOT_RUNNING("Shizuku Not Running"),
    PERMISSION_REQUIRED("Shizuku Permission Needed"),
    READY_UID_2000("Shizuku UID 2000 Ready"),
}

data class ShizukuBridgeUiState(
    val readyState: ShizukuReadyState = ShizukuReadyState.NOT_INSTALLED,
    val serviceBound: Boolean = false,
    val probeDetail: String = "Install free Shizuku app (Play Store) & start via Wireless Debugging",
)

/**
 * Coordinates lifecycle, permission, UID 2000 `app_process` pipe bridge (via `IShizukuService.newProcess`,
 * avoiding Transsion ROM `LoadedApk.makeApplicationInner` UserService crashes), and Telephony Tx/Rx audio.
 */
class ShizukuCallAudioManager(
    context: Context,
    private val scope: CoroutineScope,
    private val deepgramClient: DeepgramSttClient = DeepgramSttClient(),
) {
    private val appContext = context.applicationContext
    private val pipeLock = Any()

    private var remoteProcess: IRemoteProcess? = null
    private var pipeOut: DataOutputStream? = null
    private var pipeIn: DataInputStream? = null
    private var playbackJob: Job? = null
    private var captureJob: Job? = null
    private var activeRxCandidateIdx: Int = 0
    private var activeRxLabel: String = "VOICE_CALL_MONO_DEFAULT"
    @Volatile
    private var rxSpeechConfirmedForSession: Boolean = false
    @Volatile
    private var sessionDeepgramStream: DeepgramSttClient.LiveStream? = null
    @Volatile
    private var sessionDeepgramKey: String = ""

    private val _uiState = MutableStateFlow(ShizukuBridgeUiState())
    val uiState: StateFlow<ShizukuBridgeUiState> = _uiState.asStateFlow()

    private val binderListener = Shizuku.OnBinderReceivedListener {
        refreshState()
        if (hasPermission()) probeTelephonyAsync()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        closePipeLocked()
        refreshState()
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQ_CODE) {
            refreshState()
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                probeTelephonyAsync()
            }
        }
    }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        }
        refreshState()
    }

    fun isReadyForCall(): Boolean =
        isInstalled() && runCatching { Shizuku.pingBinder() }.getOrDefault(false) && hasPermission()

    fun refreshState(): ShizukuBridgeUiState {
        val alive = synchronized(pipeLock) { pipeOut != null && runCatching { remoteProcess?.alive() == true }.getOrDefault(false) }
        val state = when {
            !isInstalled() -> ShizukuBridgeUiState(
                readyState = ShizukuReadyState.NOT_INSTALLED,
                serviceBound = false,
                probeDetail = "Install free Shizuku (Play Store) & start with Wireless Debugging",
            )

            !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> ShizukuBridgeUiState(
                readyState = ShizukuReadyState.NOT_RUNNING,
                serviceBound = false,
                probeDetail = "Open Shizuku app -> tap Start via Wireless Debugging",
            )

            !hasPermission() -> ShizukuBridgeUiState(
                readyState = ShizukuReadyState.PERMISSION_REQUIRED,
                serviceBound = false,
                probeDetail = "Shizuku running! Tap Grant Shizuku Access below",
            )

            else -> {
                val currentDetail = _uiState.value.probeDetail
                ShizukuBridgeUiState(
                    readyState = ShizukuReadyState.READY_UID_2000,
                    serviceBound = alive,
                    probeDetail = if (currentDetail.startsWith("UID=2000")) {
                        currentDetail
                    } else {
                        "Shizuku UID 2000 granted — tap Re-Probe Telephony Tx to verify"
                    },
                )
            }
        }
        _uiState.value = state
        return state
    }

    fun requestPermissionOrBind() {
        refreshState()
        if (!isInstalled() || !runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return
        if (!hasPermission()) {
            runCatching { Shizuku.requestPermission(SHIZUKU_PERMISSION_REQ_CODE) }
        } else {
            probeTelephonyAsync()
        }
    }

    fun probeTelephonyAsync() {
        scope.launch(Dispatchers.IO) {
            if (!isReadyForCall()) {
                refreshState()
                return@launch
            }
            val resp = sendCommand(ShizukuCallAudioDaemon.CMD_PROBE, ByteArray(0))
            val info = if (resp != null && resp.first == 1.toByte()) {
                resp.second.toString(Charsets.UTF_8)
            } else {
                "UID 2000 process spawn failed — check Shizuku authorization"
            }
            Log.i(TAG, "[SHIZUKU_PROBE] $info")
            CallDiagLogger.log(TAG, "[SHIZUKU_PROBE] $info")
            _uiState.value = _uiState.value.copy(
                readyState = ShizukuReadyState.READY_UID_2000,
                serviceBound = info.startsWith("UID=2000"),
                probeDetail = info,
            )
        }
    }

    fun prewarmBridge(deepgramApiKey: String = "") {
        scope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val cleanKey = deepgramApiKey.trim()
            if (cleanKey.isNotEmpty()) {
                ensurePersistentDeepgram(cleanKey)?.sendKeepAlive()
            }
            if (!isReadyForCall()) return@launch
            val ready = synchronized(pipeLock) { ensurePipeLocked() }
            CallDiagLogger.log(
                TAG,
                "[SHIZUKU_PREWARM] pipeReady=$ready dgWarm=${sessionDeepgramStream != null} ms=${System.currentTimeMillis() - t0}",
            )
        }
    }

    fun startTelephonySession(deepgramApiKey: String = ""): Boolean {
        activeRxCandidateIdx = 0
        rxSpeechConfirmedForSession = false
        val cleanKey = deepgramApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                ensurePersistentDeepgram(cleanKey)?.sendKeepAlive()
            }
        }
        val resp = sendCommand(ShizukuCallAudioDaemon.CMD_START_SESSION, ByteArray(0))
        val ok = resp != null && resp.first == 1.toByte()
        CallDiagLogger.log(TAG, "[SHIZUKU_SESSION_START] ok=$ok")
        return ok
    }

    fun playWavToTelephony(
        wavBytes: ByteArray,
        onDone: (Boolean) -> Unit,
    ) {
        val pcm48k = TelephonyPcmConverter.wavBytesTo48kStereoPcm(wavBytes)
        if (pcm48k == null) {
            onDone(false)
            return
        }
        playPcm48kToTelephony(pcm48k = pcm48k, onDone = onDone)
    }

    fun playPcm48kToTelephony(
        pcm48k: ByteArray,
        onTxPcmSlice: ((ByteArray) -> Unit)? = null,
        onDone: (Boolean) -> Unit,
    ) {
        playbackJob?.cancel()
        playbackJob = scope.launch(Dispatchers.IO) {
            if (pcm48k.isEmpty() || !isReadyForCall()) {
                onDone(false)
                return@launch
            }
            sendCommand(ShizukuCallAudioDaemon.CMD_PAUSE_RX, ByteArray(0))
            sessionDeepgramStream?.sendKeepAlive()
            CallDiagLogger.log(TAG, "[SHIZUKU_TX_SPEAK_START] pcmBytes=${pcm48k.size}")
            var offset = 0
            var totalWritten = 0
            while (isActive && offset < pcm48k.size) {
                val len = (pcm48k.size - offset).coerceAtMost(PIPE_SLICE_BYTES)
                val slice = pcm48k.copyOfRange(offset, offset + len)
                val resp = sendCommand(ShizukuCallAudioDaemon.CMD_WRITE_PCM, slice)
                val ok = resp != null && resp.first == 1.toByte()
                if (!ok) {
                    Log.w(TAG, "[SHIZUKU_TX_WRITE_ERR] at offset=$offset")
                    onDone(false)
                    return@launch
                }
                val written = if (resp!!.second.size >= 4) bytesToInt(resp.second) else len
                if (written < 0) {
                    onDone(false)
                    return@launch
                }
                onTxPcmSlice?.invoke(slice)
                totalWritten += written
                offset += len
            }
            CallDiagLogger.log(TAG, "[SHIZUKU_TX_SPEAK_DONE] written=$totalWritten")
            onDone(isActive)
        }
    }

    /**
     * Streams live 48kHz Stereo PCM16 chunks onto Shizuku Telephony Tx as they arrive from SSE TTS,
     * cutting wait time to first word to under ~1 second.
     */
    fun playStreamingPcm48kToTelephony(
        chunkChannel: Channel<ByteArray>,
        onTxPcmSlice: ((ByteArray) -> Unit)? = null,
        onDone: (Boolean) -> Unit,
    ) {
        playbackJob?.cancel()
        playbackJob = scope.launch(Dispatchers.IO) {
            if (!isReadyForCall()) {
                chunkChannel.close()
                onDone(false)
                return@launch
            }
            var rxStopped = false
            var totalWritten = 0
            try {
                for (pcm48k in chunkChannel) {
                    if (!isActive) break
                    if (pcm48k.isEmpty()) continue
                    if (!rxStopped) {
                        sendCommand(ShizukuCallAudioDaemon.CMD_PAUSE_RX, ByteArray(0))
                        sessionDeepgramStream?.sendKeepAlive()
                        rxStopped = true
                        CallDiagLogger.log(TAG, "[SHIZUKU_TX_STREAM_START]")
                    }
                    var offset = 0
                    while (isActive && offset < pcm48k.size) {
                        val len = (pcm48k.size - offset).coerceAtMost(PIPE_SLICE_BYTES)
                        val slice = pcm48k.copyOfRange(offset, offset + len)
                        val resp = sendCommand(ShizukuCallAudioDaemon.CMD_WRITE_PCM, slice)
                        val ok = resp != null && resp.first == 1.toByte()
                        if (!ok) {
                            Log.w(TAG, "[SHIZUKU_TX_WRITE_ERR] stream at offset=$offset")
                            onDone(false)
                            return@launch
                        }
                        val written = if (resp!!.second.size >= 4) bytesToInt(resp.second) else len
                        if (written < 0) {
                            onDone(false)
                            return@launch
                        }
                        onTxPcmSlice?.invoke(slice)
                        totalWritten += written
                        offset += len
                    }
                }
            } finally {
                runCatching { chunkChannel.close() }
            }
            if (totalWritten > 0) {
                CallDiagLogger.log(TAG, "[SHIZUKU_TX_STREAM_DONE] written=$totalWritten")
            }
            onDone(isActive && totalWritten > 0)
        }
    }

    fun stopPlayback(flushHardware: Boolean = false) {
        playbackJob?.cancel()
        playbackJob = null
        if (flushHardware) {
            scope.launch(Dispatchers.IO) {
                sendCommand(ShizukuCallAudioDaemon.CMD_FLUSH_TX, ByteArray(0))
            }
        }
    }

    fun startContinuousDownlinkForLive(
        onPcm16kChunk: (ByteArray) -> Unit,
        onUnavailable: (String) -> Unit,
    ) {
        captureJob?.cancel()
        captureJob = scope.launch(Dispatchers.IO) {
            if (!openRxWithLogging(activeRxCandidateIdx)) {
                onUnavailable("No RX AudioRecord source opened")
                return@launch
            }
            var candidateStartedAt = System.currentTimeMillis()
            var emptyCount = 0
            var peakRms = 0.0
            CallDiagLogger.log(TAG, "[SHIZUKU_LIVE_RX_START] src=$activeRxLabel idx=$activeRxCandidateIdx")
            try {
                while (isActive) {
                    val resp = sendCommand(ShizukuCallAudioDaemon.CMD_READ_PCM, intToBytes(640))
                    val chunk = resp?.second ?: ByteArray(0)
                    val now = System.currentTimeMillis()
                    if (chunk.isEmpty()) {
                        emptyCount++
                        if (emptyCount > 100 && now - candidateStartedAt > 1200L) {
                            if (tryNextRxCandidate()) {
                                candidateStartedAt = now
                                emptyCount = 0
                                peakRms = 0.0
                                continue
                            }
                            onUnavailable("RX returned no frames ($activeRxLabel)")
                            return@launch
                        }
                        delay(10L)
                        continue
                    }
                    emptyCount = 0
                    val rms = computePcm16Rms(chunk)
                    if (rms > peakRms) peakRms = rms
                    if (rms >= 35.0) rxSpeechConfirmedForSession = true
                    if (!rxSpeechConfirmedForSession && now - candidateStartedAt > 3500L && peakRms < 1.5) {
                        if (tryNextRxCandidate()) {
                            candidateStartedAt = now
                            peakRms = 0.0
                            continue
                        }
                    }
                    onPcm16kChunk(applyFixedStreamGain(chunk, 2.2))
                }
            } finally {
                sendCommand(ShizukuCallAudioDaemon.CMD_PAUSE_RX, ByteArray(0))
            }
        }
    }

    fun startDownlinkCaptureTurn(
        deepgramApiKey: String,
        onRxPcmChunk: ((ByteArray) -> Unit)? = null,
        onPartialTranscript: ((String) -> Unit)? = null,
        onTranscript: (String) -> Unit,
        onNoSpeech: () -> Unit,
        onUnavailable: (String) -> Unit,
    ) {
        captureJob?.cancel()
        if (deepgramApiKey.isBlank()) {
            onUnavailable("Deepgram API key blank")
            return
        }
        captureJob = scope.launch(Dispatchers.IO) {
            // Keep persistent Deepgram WS open/prewarmed across turns!
            val persistentDg = ensurePersistentDeepgram(deepgramApiKey)
            persistentDg?.setOnPartialTranscript(onPartialTranscript)
            if (!openRxWithLogging(activeRxCandidateIdx)) {
                onUnavailable("No RX AudioRecord source opened")
                return@launch
            }

            val captured = ByteArrayOutputStream(64 * 1024)
            val preRoll = ArrayDeque<ByteArray>(5)
            var liveSttStream: DeepgramSttClient.LiveStream? = persistentDg
            var speechStarted = false
            var speechStartedAt = 0L
            var lastVoiceAt = 0L
            var peakRms = 0.0
            var noiseFloorSum = 0.0
            var noiseFloorSamples = 0
            var noiseFloor = 25.0
            var chunkCount = 0
            var consecutiveVoiceChunks = 0
            val startedAt = System.currentTimeMillis()
            var candidateStartedAt = startedAt
            var emptyCount = 0

            CallDiagLogger.log(
                TAG,
                "[SHIZUKU_RX_LISTEN_START] src=$activeRxLabel idx=$activeRxCandidateIdx confirmed=$rxSpeechConfirmedForSession dgPrewarmed=${liveSttStream?.isHealthy() == true}",
            )
            try {
                while (isActive) {
                    val resp = sendCommand(ShizukuCallAudioDaemon.CMD_READ_PCM, intToBytes(640))
                    val chunk = resp?.second ?: ByteArray(0)
                    val now = System.currentTimeMillis()
                    if (chunk.isEmpty()) {
                        emptyCount++
                        if (emptyCount > 100 && now - candidateStartedAt > 1200L) {
                            if (tryNextRxCandidate()) {
                                candidateStartedAt = now
                                emptyCount = 0
                                peakRms = 0.0
                                noiseFloorSum = 0.0
                                noiseFloorSamples = 0
                                continue
                            }
                            onUnavailable("RX returned no frames ($activeRxLabel)")
                            return@launch
                        }
                        delay(10L)
                        continue
                    }
                    emptyCount = 0
                    chunkCount++
                    onRxPcmChunk?.invoke(chunk)
                    val rms = computePcm16Rms(chunk)
                    if (rms > peakRms) peakRms = rms
                    if (rms >= 35.0) rxSpeechConfirmedForSession = true

                    if (!speechStarted) {
                        if (noiseFloorSamples < 6) {
                            noiseFloorSum += rms
                            noiseFloorSamples++
                            noiseFloor = noiseFloorSum / noiseFloorSamples
                        } else {
                            noiseFloor = noiseFloor * 0.9 + rms * 0.1
                        }
                        val startThreshold = maxOf(90.0, noiseFloor * 2.2).coerceAtMost(240.0)
                        consecutiveVoiceChunks = if (rms >= startThreshold) consecutiveVoiceChunks + 1 else 0
                        if ((consecutiveVoiceChunks >= 2 || rms >= 260.0) && chunkCount >= 2) {
                            speechStarted = true
                            rxSpeechConfirmedForSession = true
                            speechStartedAt = now
                            lastVoiceAt = now
                            if (liveSttStream == null || liveSttStream?.isHealthy() != true) {
                                liveSttStream = ensurePersistentDeepgram(deepgramApiKey)
                                liveSttStream?.setOnPartialTranscript(onPartialTranscript)
                            }
                            while (preRoll.isNotEmpty()) {
                                val pre = preRoll.removeFirst()
                                captured.write(pre)
                                liveSttStream?.sendPcmChunk(applyFixedStreamGain(pre, 2.2))
                            }
                            captured.write(chunk)
                            liveSttStream?.sendPcmChunk(applyFixedStreamGain(chunk, 2.2))
                            CallDiagLogger.log(
                                TAG,
                                "[SHIZUKU_RX_SPEECH] rms=${rms.toInt()} thr=${startThreshold.toInt()} floor=${noiseFloor.toInt()} src=$activeRxLabel",
                            )
                        } else {
                            if (preRoll.size >= 5) preRoll.removeFirst()
                            preRoll.addLast(chunk)
                            if (!rxSpeechConfirmedForSession && now - candidateStartedAt > 3500L && peakRms < 1.5) {
                                if (tryNextRxCandidate()) {
                                    candidateStartedAt = now
                                    peakRms = 0.0
                                    noiseFloorSum = 0.0
                                    noiseFloorSamples = 0
                                    preRoll.clear()
                                    continue
                                }
                                CallDiagLogger.log(
                                    TAG,
                                    "[SHIZUKU_RX_IDLE_RESET] silent across initial probe, resetting idx=0",
                                )
                                activeRxCandidateIdx = 0
                                onNoSpeech()
                                return@launch
                            }
                            if (now - startedAt > 8500L) {
                                CallDiagLogger.log(
                                    TAG,
                                    "[SHIZUKU_RX_STATS] noSpeech=true src=$activeRxLabel peakRms=${peakRms.toInt()} floor=${noiseFloor.toInt()} chunks=$chunkCount",
                                )
                                onNoSpeech()
                                return@launch
                            }
                        }
                    } else {
                        captured.write(chunk)
                        liveSttStream?.sendPcmChunk(applyFixedStreamGain(chunk, 2.2))
                        val keepThreshold = maxOf(40.0, noiseFloor * 1.5).coerceAtMost(150.0)
                        if (rms >= keepThreshold) lastVoiceAt = now
                        val dynamicHangoverMs = if (liveSttStream?.hasSpeechFinal() == true) 150L else 240L
                        if (now - lastVoiceAt >= dynamicHangoverMs || now - speechStartedAt >= 8500L) {
                            break
                        }
                    }
                }
            } finally {
                sendCommand(ShizukuCallAudioDaemon.CMD_PAUSE_RX, ByteArray(0))
                liveSttStream?.setOnPartialTranscript(null)
            }

            if (!isActive) {
                return@launch
            }
            val rawPcm = captured.toByteArray()
            if (rawPcm.size < 6400) {
                CallDiagLogger.log(TAG, "[SHIZUKU_RX_STATS] shortPcm=${rawPcm.size} src=$activeRxLabel peakRms=${peakRms.toInt()}")
                onNoSpeech()
                return@launch
            }
            val sttStart = System.currentTimeMillis()
            val wsTranscript = liveSttStream?.finalizeTurnAndGetTranscript(timeoutMs = 1250L)
            if (!isActive) return@launch
            if (!wsTranscript.isNullOrBlank()) {
                val sttMs = System.currentTimeMillis() - sttStart
                CallDiagLogger.log(TAG, "[SHIZUKU_RX_DG_WS_OK] ms=$sttMs text=$wsTranscript")
                onTranscript(wsTranscript)
                return@launch
            }

            // Skip slow 2-4s blocking REST WAV upload on tiny low-energy breath/noise blips when WS heard nothing
            if (rawPcm.size < 19200 && peakRms < 220.0) {
                CallDiagLogger.log(TAG, "[SHIZUKU_RX_SKIP_BLIP] bytes=${rawPcm.size} peakRms=${peakRms.toInt()}")
                onNoSpeech()
                return@launch
            }

            // Re-open healthy persistent stream in case socket timed out cleanly before falling back to WAV REST
            sessionDeepgramStream?.close()
            sessionDeepgramStream = null

            val (boostedPcm, rawPeak, gain) = normalizePcm16Gain(rawPcm)
            CallDiagLogger.log(
                TAG,
                "[SHIZUKU_RX_STT_REQ] bytes=${boostedPcm.size} rawPeak=$rawPeak gain=${"%.2f".format(gain)}x src=$activeRxLabel",
            )
            val transcript = deepgramClient.transcribePcm16kMono(deepgramApiKey, boostedPcm)
            if (!isActive) return@launch
            if (!transcript.isNullOrBlank()) {
                val sttMs = System.currentTimeMillis() - sttStart
                CallDiagLogger.log(TAG, "[SHIZUKU_RX_DG_OK] ms=$sttMs text=$transcript")
                onTranscript(transcript)
            } else {
                CallDiagLogger.log(TAG, "[SHIZUKU_RX_DG_EMPTY] rawPeak=$rawPeak bytes=${boostedPcm.size} src=$activeRxLabel")
                onNoSpeech()
            }
        }
    }

    private fun ensurePersistentDeepgram(apiKey: String): DeepgramSttClient.LiveStream? {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return null
        val existing = sessionDeepgramStream
        if (existing != null && existing.isHealthy() && sessionDeepgramKey == cleanKey) {
            return existing
        }
        existing?.close()
        val created = deepgramClient.openLiveStream(cleanKey)
        sessionDeepgramStream = created
        sessionDeepgramKey = cleanKey
        return created
    }

    private fun openRxWithLogging(startIdx: Int): Boolean {
        val resp = sendCommand(ShizukuCallAudioDaemon.CMD_START_RX, intToBytes(startIdx)) ?: return false
        if (resp.first != 1.toByte() || resp.second.size < 4) return false
        activeRxCandidateIdx = bytesToInt(resp.second)
        activeRxLabel = String(resp.second, 4, resp.second.size - 4, Charsets.UTF_8)
        CallDiagLogger.log(TAG, "[SHIZUKU_RX_SOURCE] idx=$activeRxCandidateIdx src=$activeRxLabel")
        return true
    }

    private fun tryNextRxCandidate(): Boolean {
        val prevIdx = activeRxCandidateIdx
        val nextIdx = prevIdx + 1
        if (nextIdx > 7) return false
        CallDiagLogger.log(TAG, "[SHIZUKU_RX_SWITCH] from=$prevIdx ($activeRxLabel) -> trying=$nextIdx")
        return openRxWithLogging(nextIdx)
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
    }

    fun stopTelephonySession() {
        activeRxCandidateIdx = 0
        rxSpeechConfirmedForSession = false
        stopPlayback(flushHardware = true)
        stopCapture()
        sessionDeepgramStream?.close()
        sessionDeepgramStream = null
        sessionDeepgramKey = ""
        scope.launch(Dispatchers.IO) {
            sendCommand(ShizukuCallAudioDaemon.CMD_STOP_SESSION, ByteArray(0))
        }
    }

    fun release() {
        stopTelephonySession()
        synchronized(pipeLock) {
            runCatching {
                pipeOut?.writeByte(ShizukuCallAudioDaemon.CMD_EXIT.toInt())
                pipeOut?.writeInt(0)
                pipeOut?.flush()
            }
            closePipeLocked()
        }
        runCatching {
            Shizuku.removeBinderReceivedListener(binderListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        }
    }

    private fun sendCommand(cmd: Byte, payload: ByteArray): Pair<Byte, ByteArray>? {
        synchronized(pipeLock) {
            if (!ensurePipeLocked()) return null
            return runCatching {
                val out = pipeOut!!
                val inp = pipeIn!!
                out.writeByte(cmd.toInt())
                out.writeInt(payload.size)
                if (payload.isNotEmpty()) out.write(payload)
                out.flush()

                val status = inp.readByte()
                val respLen = inp.readInt()
                val body = if (respLen > 0 && respLen <= 1024 * 1024) {
                    ByteArray(respLen).also { inp.readFully(it) }
                } else {
                    ByteArray(0)
                }
                status to body
            }.onFailure { err ->
                Log.w(TAG, "[SHIZUKU_PIPE_ERR] cmd=$cmd ${err.message}")
                closePipeLocked()
            }.getOrNull()
        }
    }

    private fun ensurePipeLocked(): Boolean {
        val currentOut = pipeOut
        val currentProc = remoteProcess
        if (currentOut != null && currentProc != null && runCatching { currentProc.alive() }.getOrDefault(false)) {
            return true
        }
        closePipeLocked()
        if (!isReadyForCall()) return false

        val binder = Shizuku.getBinder() ?: return false
        val shizukuService = IShizukuService.Stub.asInterface(binder) ?: return false
        val apkPath = appContext.applicationInfo.sourceDir
        val shellCmd = "CLASSPATH=$apkPath /system/bin/app_process /system/bin com.callassistant.ai.shizuku.ShizukuCallAudioDaemon"

        val proc = runCatching {
            shizukuService.newProcess(
                arrayOf("/system/bin/sh", "-c", shellCmd),
                null,
                "/data/local/tmp",
            )
        }.onFailure { err ->
            Log.w(TAG, "IShizukuService.newProcess failed: ${err.message}")
        }.getOrNull() ?: return false

        remoteProcess = proc
        pipeOut = DataOutputStream(BufferedOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(proc.outputStream), 32768))
        pipeIn = DataInputStream(BufferedInputStream(ParcelFileDescriptor.AutoCloseInputStream(proc.inputStream), 32768))
        Log.i(TAG, "[SHIZUKU_DAEMON_SPAWNED] apk=$apkPath")
        return true
    }

    private fun closePipeLocked() {
        runCatching { pipeOut?.close() }
        runCatching { pipeIn?.close() }
        runCatching { remoteProcess?.destroy() }
        pipeOut = null
        pipeIn = null
        remoteProcess = null
    }

    private fun isInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    private fun hasPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun intToBytes(v: Int): ByteArray = byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte(),
    )

    private fun bytesToInt(b: ByteArray): Int =
        ((b[0].toInt() and 0xFF) shl 24) or
            ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or
            (b[3].toInt() and 0xFF)

    private fun computePcm16Rms(pcmBytes: ByteArray): Double {
        val samples = pcmBytes.size / 2
        if (samples <= 0) return 0.0
        var sumSq = 0.0
        for (i in 0 until samples) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sumSq += sample * sample
        }
        return sqrt(sumSq / samples)
    }

    private fun applyFixedStreamGain(pcmBytes: ByteArray, gain: Double): ByteArray {
        val samples = pcmBytes.size / 2
        if (samples <= 0) return pcmBytes
        val out = ByteArray(pcmBytes.size)
        for (i in 0 until samples) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val raw = ((hi shl 8) or lo).toShort().toInt()
            val scaled = (raw * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out[i * 2] = (scaled.toInt() and 0xFF).toByte()
            out[i * 2 + 1] = ((scaled.toInt() ushr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun normalizePcm16Gain(pcmBytes: ByteArray): Triple<ByteArray, Int, Double> {
        val samples = pcmBytes.size / 2
        var peak = 0
        for (i in 0 until samples) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val v = kotlin.math.abs(((hi shl 8) or lo).toShort().toInt())
            if (v > peak) peak = v
        }
        if (peak !in 40..12000) {
            return Triple(pcmBytes, peak, 1.0)
        }
        val gain = (18000.0 / peak).coerceIn(1.0, 12.0)
        val out = ByteArray(pcmBytes.size)
        for (i in 0 until samples) {
            val lo = pcmBytes[i * 2].toInt() and 0xFF
            val hi = pcmBytes[i * 2 + 1].toInt()
            val raw = ((hi shl 8) or lo).toShort().toInt()
            val scaled = (raw * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out[i * 2] = (scaled.toInt() and 0xFF).toByte()
            out[i * 2 + 1] = ((scaled.toInt() ushr 8) and 0xFF).toByte()
        }
        return Triple(out, peak, gain)
    }

    companion object {
        private const val TAG = "CallAssistantShizuku"
        private const val SHIZUKU_PERMISSION_REQ_CODE = 4200
        private const val PIPE_SLICE_BYTES = 3840 // 20ms @ 48kHz stereo PCM16 for FastMixer responsiveness
    }
}
