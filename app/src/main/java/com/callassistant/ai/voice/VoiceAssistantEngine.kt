package com.callassistant.ai.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.callassistant.ai.data.model.AiAudioMode
import com.callassistant.ai.data.model.AssistantConfig
import com.callassistant.ai.data.model.CallSummaryNote
import com.callassistant.ai.data.repository.AssistantConfigRepository
import com.callassistant.ai.data.repository.CallSummaryRepository
import com.callassistant.ai.overlay.CallOverlayStateHolder
import com.callassistant.ai.overlay.HandoverMode
import com.callassistant.ai.overlay.TranscriptSpeaker
import com.callassistant.ai.shizuku.ShizukuCallAudioManager
import com.callassistant.ai.telecom.AssistantInCallService
import com.callassistant.voicecore.DeepgramTtsClient
import com.callassistant.voicecore.EdgeNeuralTtsClient
import com.callassistant.voicecore.GeminiTtsClient
import com.callassistant.voicecore.KokoroTtsClient
import com.callassistant.voicecore.TelephonyPcmConverter
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Coordinates Phase 3 live AI voice handling:
 * Greeting TTS -> turn-taking STT capture -> Multi-LLM (Gemini/Groq/Offline) -> TTS reply -> CallSummaryNote.
 */
class VoiceAssistantEngine(
    private val context: Context,
    private val configRepository: AssistantConfigRepository,
    private val summaryRepository: CallSummaryRepository,
    private val llmRouter: LlmRouter = LlmRouter(),
    private val kokoroTtsClient: KokoroTtsClient = KokoroTtsClient(),
    private val shizukuAudioManager: ShizukuCallAudioManager? = null,
    private val edgeNeuralTtsClient: EdgeNeuralTtsClient = EdgeNeuralTtsClient(),
    private val deepgramTtsClient: DeepgramTtsClient = DeepgramTtsClient(),
    private val geminiTtsClient: GeminiTtsClient = GeminiTtsClient(),
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingUtteranceText: String? = null

    private var sessionId: String? = null
    private var activeCallerName: String = "Unknown Caller"
    private var activeCallerNumber: String = ""
    private var activeAutoPickedUp: Boolean = false
    private var sessionStartMillis: Long = 0L
    private var isAiSpeaking: Boolean = false
    private var isAiHandling: Boolean = false
    private var isSessionOpen: Boolean = false
    private var isListening: Boolean = false
    private var sttRetryCount: Int = 0
    private var shizukuRecoveryCount: Int = 0
    private var lastProviderUsed: String = "Offline Assistant"
    private var forceSpeakerFallbackForSession: Boolean = false
    private var useLegacyRecognizerForSession: Boolean = false
    private var previousMusicVolume: Int? = null
    private var ttsSafetyRunnable: Runnable? = null
    @Volatile private var pendingSpeechDoneCallback: (() -> Unit)? = null
    private var useShizukuForSession: Boolean = false
    @Volatile private var cachedGreetingText: String? = null
    @Volatile private var cachedGreetingVoice: String? = null
    @Volatile private var cachedGreetingPcm48k: ByteArray? = null
    private val microPhraseRamCache = ConcurrentHashMap<String, ByteArray>()
    private val activeTurnGen = AtomicInteger(0)
    @Volatile private var prewarmStartedAtMs: Long = 0L
    @Volatile private var notifiedDailyTtsLimit: Boolean = false
    @Volatile private var kokoroHealthy: Boolean = false
    @Volatile private var kokoroSkipUntilMs: Long = 0L
    @Volatile private var localMediaTrack: AudioTrack? = null
    private var localSpeakJob: Job? = null
    private val pendingSynthFiles = ConcurrentHashMap<String, Pair<File, (ByteArray?) -> Unit>>()

    private val speechCapture = InCallSpeechCapture(appContext, ioScope)
    private val callAudioRecorder = CallAudioRecorder()
    private val conversationTurns = mutableListOf<LlmTurn>()
    private val transcriptLines = mutableListOf<String>()
    private val whisperInstructions = mutableListOf<String>()
    private var replyJob: Job? = null

    val bridgeClient: VoipBridgeClient = VoipBridgeClient(
        onRemoteTurn = { speaker, text ->
            synchronized(this) {
                when (speaker) {
                    TranscriptSpeaker.CALLER -> {
                        conversationTurns.add(LlmTurn(speaker = "Caller", text = text))
                        transcriptLines.add("Caller: $text")
                    }

                    TranscriptSpeaker.AI -> {
                        conversationTurns.add(LlmTurn(speaker = "AI", text = text))
                        transcriptLines.add("AI: $text")
                    }

                    TranscriptSpeaker.SYSTEM -> Unit
                }
            }
        },
        onConnectionFailure = { reason ->
            if (isAiHandling && isSessionOpen &&
                configRepository.current().effectiveAudioMode() == AiAudioMode.SILENT_VOIP_BRIDGE
            ) {
                // Stay completely silent on owner's phone (no sudden speakerphone in meetings).
                Log.w(TAG, "[VOICE_BRIDGE_OFFLINE] $reason (phone remains 100% silent)")
                CallOverlayStateHolder.appendTranscript(
                    TranscriptSpeaker.SYSTEM,
                    "Voice Agent bridge offline ($reason). Phone kept silent (0 echo/speaker).",
                )
            }
        },
    )

    fun prewarmForIncomingCall() {
        val now = System.currentTimeMillis()
        if (now - prewarmStartedAtMs < 2500L) {
            prewarmTts()
            return
        }
        prewarmStartedAtMs = now
        val config = configRepository.current()
        mainHandler.post { ensureTtsInitialized() }
        ioScope.launch {
            shizukuAudioManager?.prewarmBridge(config.deepgramApiKey)
            llmRouter.prewarmConnections(config)
            edgeNeuralTtsClient.prewarmConnection()
            if (shouldUseGeminiTts(config)) {
                geminiTtsClient.prewarmConnection(config.activeGeminiKeys())
            } else if (kokoroTtsClient.isConfigured(config.kokoroTtsUrl)) {
                kokoroHealthy = kokoroTtsClient.checkHealth(config.kokoroTtsUrl)
            }
        }
        prewarmNaturalGreetingAsync()
    }

    fun prewarmTts() {
        mainHandler.post { ensureTtsInitialized() }
        prewarmNaturalGreetingAsync()
    }

    fun invalidateGreetingCacheAndPrewarm() {
        cachedGreetingText = null
        cachedGreetingVoice = null
        cachedGreetingPcm48k = null
        microPhraseRamCache.clear()
        geminiTtsClient.resetCooldowns()
        prewarmNaturalGreetingAsync()
    }

    private fun microCacheKey(voice: String, phrase: String): String = "$voice|${phrase.trim()}"

    private fun relevantPhrase(owner: String): String =
        "Ji zaroor, main abhi Boss se aapki call connect karne ki koshish kar rahi hoon."

    private fun irrelevantDeclinePhrase(owner: String): String =
        "Maaf kijiye, abhi Boss call par nahi aa paaye hain — maine aapka sandesh achhe se note kar liya hai, woh aapko jaldi hi call back kar lenge."

    private fun greetingDiskCacheFile(voice: String, greeting: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$voice|$greeting".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(12)
        val dir = File(appContext.filesDir, "tts_greeting_cache")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "gem_${digest}.pcm")
    }

    private fun prewarmTargetPhrase(config: AssistantConfig): String =
        if (config.speakGreetingOnAutoPickup) {
            config.greetingMessage.trim()
        } else {
            REACTIVE_HELLO_PHRASE
        }

    private fun prewarmNaturalGreetingAsync() {
        val config = configRepository.current()
        val greeting = prewarmTargetPhrase(config)
        val owner = config.normalizedOwnerName()
        val voice = config.geminiVoiceName.trim().ifEmpty { "Aoede" }
        val edgeStaticPhrases = listOf(
            REACTIVE_HELLO_PHRASE,
            relevantPhrase(owner),
            irrelevantDeclinePhrase(owner),
        ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        ioScope.launch {
            val geminiGreetingKey = microCacheKey(voice, greeting)
            if (greeting.isNotEmpty() && !microPhraseRamCache.containsKey(geminiGreetingKey)) {
                val diskFile = greetingDiskCacheFile(voice, greeting)
                val diskBytes = if (diskFile.exists() && diskFile.length() > 4096L) {
                    runCatching { diskFile.readBytes() }.getOrNull()
                } else {
                    null
                }
                if (diskBytes != null && diskBytes.isNotEmpty()) {
                    microPhraseRamCache[geminiGreetingKey] = diskBytes
                    cachedGreetingText = greeting
                    cachedGreetingVoice = voice
                    cachedGreetingPcm48k = diskBytes
                } else {
                    val primaryPcm = synthesizePrimaryGeminiOrKokoroPcm48k(greeting, config)
                    if (primaryPcm != null && primaryPcm.isNotEmpty()) {
                        microPhraseRamCache[geminiGreetingKey] = primaryPcm
                        cachedGreetingText = greeting
                        cachedGreetingVoice = voice
                        cachedGreetingPcm48k = primaryPcm
                        runCatching { diskFile.writeBytes(primaryPcm) }
                        CallDiagLogger.log(
                            TAG,
                            "[TTS_PREWARM_OK] phraseLen=${greeting.length} voice=${geminiTtsClient.lastVoiceUsed ?: voice} pcmBytes=${primaryPcm.size}",
                        )
                    }
                }
            }

            for (phrase in edgeStaticPhrases) {
                val ramKey = microCacheKey(voice, phrase)
                if (microPhraseRamCache.containsKey(ramKey)) continue
                val diskFile = greetingDiskCacheFile("edge_$voice", phrase)
                val diskBytes = if (diskFile.exists() && diskFile.length() > 4096L) {
                    runCatching { diskFile.readBytes() }.getOrNull()
                } else {
                    null
                }
                if (diskBytes != null && diskBytes.isNotEmpty()) {
                    microPhraseRamCache[ramKey] = diskBytes
                    continue
                }
                val edgeMp3 = runCatching { edgeNeuralTtsClient.synthesizeMp3(phrase) }.getOrNull()
                val edgePcm = edgeMp3?.let { AndroidAudioDecoder.decodeAudioBytesTo48kStereoPcm(it) }
                if (edgePcm != null && edgePcm.isNotEmpty()) {
                    microPhraseRamCache[ramKey] = edgePcm
                    runCatching { diskFile.writeBytes(edgePcm) }
                }
            }
        }
    }

    fun onCallConnected(
        callerName: String,
        phoneNumber: String,
        wasAutoPickedUp: Boolean,
    ) {
        synchronized(this) {
            if (isSessionOpen) return
            sessionId = UUID.randomUUID().toString()
            activeCallerName = callerName.ifBlank { phoneNumber.ifBlank { "Unknown Caller" } }
            activeCallerNumber = phoneNumber
            activeAutoPickedUp = wasAutoPickedUp
            sessionStartMillis = System.currentTimeMillis()
            isSessionOpen = true
            isAiHandling = false
            isAiSpeaking = false
            sttRetryCount = 0
            shizukuRecoveryCount = 0
            forceSpeakerFallbackForSession = false
            useLegacyRecognizerForSession = false
            useShizukuForSession = false
            notifiedDailyTtsLimit = false
            lastProviderUsed = configRepository.current().preferredProvider.label
            conversationTurns.clear()
            transcriptLines.clear()
            whisperInstructions.clear()
            Log.i(TAG, "[VOICE_SESSION_OPEN] caller=$activeCallerName autoPickedUp=$wasAutoPickedUp")
        }
        prewarmForIncomingCall()
    }

    fun startAiVoiceHandling(speakGreeting: Boolean = true) {
        if (!isSessionOpen) {
            onCallConnected(
                callerName = CallOverlayStateHolder.state.value.callerTitle,
                phoneNumber = CallOverlayStateHolder.state.value.callerNumber,
                wasAutoPickedUp = false,
            )
        }
        isAiHandling = true
        sttRetryCount = 0
        if (!CallOverlayStateHolder.state.value.isPreviewMode && sessionId != null) {
            val recFile = File(File(appContext.filesDir, "call_recordings"), "${sessionId}.wav")
            callAudioRecorder.startIfNeeded(recFile)
        }
        val config = configRepository.current()
        val effectiveAudio = config.effectiveAudioMode()
        if (!CallOverlayStateHolder.state.value.isPreviewMode &&
            effectiveAudio == AiAudioMode.SHIZUKU_TELEPHONY
        ) {
            // Minimal 80ms settle for Telecom audio mode change when bridge/WS was prewarmed during ring
            mainHandler.postDelayed({
                if (!isAiHandling || !isSessionOpen) return@postDelayed
                val manager = shizukuAudioManager
                if (manager == null || !manager.isReadyForCall()) {
                    CallDiagLogger.log(TAG, "[SHIZUKU_NOT_READY] Staying 100% silent — grant Shizuku UID 2000 in Settings.")
                    CallOverlayStateHolder.appendTranscript(
                        TranscriptSpeaker.SYSTEM,
                        "Shizuku UID 2000 not active — open Shizuku & tap Grant Access in Settings (phone stays silent).",
                    )
                    return@postDelayed
                }
                ioScope.launch {
                    val ok = manager.startTelephonySession(config.deepgramApiKey)
                    useShizukuForSession = ok
                    if (!ok) {
                        CallOverlayStateHolder.appendTranscript(
                            TranscriptSpeaker.SYSTEM,
                            "Shizuku Telephony Tx session could not open — keeping phone silent.",
                        )
                        return@launch
                    }
                    CallOverlayStateHolder.appendTranscript(
                        TranscriptSpeaker.SYSTEM,
                        "Shizuku UID 2000 Telephony Tx active (0 phone speaker noise).",
                    )
                    mainHandler.post {
                        ensureTtsInitialized()
                        if (speakGreeting && config.speakGreetingOnAutoPickup) {
                            speakAiLine(config.greetingMessage)
                        } else {
                            CallOverlayStateHolder.appendTranscript(
                                TranscriptSpeaker.SYSTEM,
                                "Waiting quietly for caller ('Hello')...",
                            )
                            CallDiagLogger.log(TAG, "[REACTIVE_WAIT_CALLER] Listening immediately (no pre-greeting)")
                            startListeningSafely()
                        }
                    }
                }
            }, 80L)
            return
        }

        if (effectiveAudio == AiAudioMode.SILENT_VOIP_BRIDGE) {
            mainHandler.post {
                cancelTtsWatchdog()
                stopListeningSafely()
                runCatching { tts?.stop() }
                restoreMusicVolume()
            }
            bridgeClient.connect(
                wsUrl = config.voipBridgeWsUrl,
                callerName = activeCallerName,
                phoneNumber = activeCallerNumber,
                greeting = config.greetingMessage,
                config = config,
            )
            bridgeClient.sendHandoverMode("AI_HANDLING")
            val msg = if (config.aiForwardNumber.isBlank()) {
                "Silent mode active (0 sound). Set +91 CCF number in Settings for live caller AI."
            } else {
                "Silent Cloud Bridge active (0 speaker noise) — LiveKit handles caller voice."
            }
            CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.SYSTEM, msg)
            return
        }

        val settleDelayMs = if (!CallOverlayStateHolder.state.value.isPreviewMode &&
            effectiveAudio == AiAudioMode.SPEAKER_DEMO
        ) {
            550L
        } else {
            0L
        }
        startLocalVoicePipeline(
            config = config,
            speakGreeting = speakGreeting,
            initialDelayMs = settleDelayMs,
        )
    }

    private fun startLocalVoicePipeline(
        config: AssistantConfig,
        speakGreeting: Boolean,
        initialDelayMs: Long,
    ) {
        val runStart = {
            if (isAiHandling && isSessionOpen) {
                if (isSilentLocalMode(config)) {
                    stopListeningSafely()
                    runCatching { tts?.stop() }
                    if (speakGreeting && config.speakGreetingOnAutoPickup) {
                        appendAiTranscriptOnly(config.greetingMessage)
                    }
                    Log.i(TAG, "[VOICE_SILENT_OWNER] Local AI voice & STT muted to prevent cellular echo.")
                } else {
                    boostMusicVolumeForCaller(config)
                    ensureTtsInitialized()
                    if (speakGreeting && config.speakGreetingOnAutoPickup) {
                        speakAiLine(config.greetingMessage)
                    } else {
                        startListeningSafely()
                    }
                }
            }
        }
        if (initialDelayMs > 0L) {
            mainHandler.postDelayed(runStart, initialDelayMs)
        } else {
            mainHandler.post(runStart)
        }
    }

    private fun isSilentLocalMode(config: AssistantConfig): Boolean {
        if (forceSpeakerFallbackForSession || useShizukuForSession) return false
        val effective = config.effectiveAudioMode()
        if (effective == AiAudioMode.SPEAKER_DEMO) return false
        return !CallOverlayStateHolder.state.value.isPreviewMode && config.muteAiOnOwnerPhone
    }

    private fun appendAiTranscriptOnly(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(this) {
            conversationTurns.add(LlmTurn(speaker = "AI", text = clean))
            transcriptLines.add("AI: $clean")
        }
        CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.AI, clean)
    }

    private fun fireAndClearSpeechDone() {
        val cb = pendingSpeechDoneCallback
        pendingSpeechDoneCallback = null
        if (cb != null) {
            mainHandler.post { cb() }
        }
    }

    fun pauseForHumanTakeover() {
        activeTurnGen.incrementAndGet()
        pendingSpeechDoneCallback = null
        isAiHandling = false
        isAiSpeaking = false
        replyJob?.cancel()
        if (bridgeClient.isConnected()) {
            bridgeClient.sendHandoverMode("USER_ACTIVE")
        }
        shizukuAudioManager?.stopTelephonySession()
        useShizukuForSession = false
        mainHandler.post {
            cancelTtsWatchdog()
            runCatching { tts?.stop() }
            stopListeningSafely()
            restoreMusicVolume()
        }
        Log.i(TAG, "[VOICE_PAUSED] Human took control of call")
    }

    fun triggerRelevantConnect(onReadyForHumanTakeover: () -> Unit = {}) {
        if (!isSessionOpen) {
            onCallConnected(
                callerName = CallOverlayStateHolder.state.value.callerTitle,
                phoneNumber = CallOverlayStateHolder.state.value.callerNumber,
                wasAutoPickedUp = false,
            )
        }
        val owner = configRepository.current().normalizedOwnerName()
        val connectPhrase = relevantPhrase(owner)
        replyJob?.cancel()
        CallOverlayStateHolder.appendTranscript(
            TranscriptSpeaker.SYSTEM,
            "Marked Relevant -> Connecting to $owner...",
        )
        CallOverlayStateHolder.ensureAiHandling()
        isAiHandling = true
        Log.i(TAG, "[DECISION_RELEVANT] speaking connect prompt and queuing handover")

        if (bridgeClient.isConnected()) {
            appendAiTranscriptOnly(connectPhrase)
            bridgeClient.sendWhisper(connectPhrase)
            pauseForHumanTakeover()
            CallOverlayStateHolder.takeFromAi()
            mainHandler.post { onReadyForHumanTakeover() }
            return
        }

        speakAiLine(connectPhrase, recordTurn = true) {
            pauseForHumanTakeover()
            CallOverlayStateHolder.takeFromAi()
            onReadyForHumanTakeover()
        }
    }

    fun triggerIrrelevantDecline() {
        if (!isSessionOpen) {
            onCallConnected(
                callerName = CallOverlayStateHolder.state.value.callerTitle,
                phoneNumber = CallOverlayStateHolder.state.value.callerNumber,
                wasAutoPickedUp = false,
            )
        }
        val owner = configRepository.current().normalizedOwnerName()
        val declinePhrase = irrelevantDeclinePhrase(owner)
        replyJob?.cancel()
        CallOverlayStateHolder.appendTranscript(
            TranscriptSpeaker.SYSTEM,
            "Marked Irrelevant -> Polite follow-up active",
        )
        CallOverlayStateHolder.ensureAiHandling()
        isAiHandling = true
        Log.i(TAG, "[DECISION_IRRELEVANT] speaking polite wrap-up")

        if (bridgeClient.isConnected()) {
            appendAiTranscriptOnly(declinePhrase)
            bridgeClient.sendWhisper(declinePhrase)
            return
        }

        speakAiLine(declinePhrase, recordTurn = true)
    }

    fun injectWhisperInstruction(instruction: String) {
        val clean = instruction.trim()
        if (clean.isEmpty()) return
        if (!isSessionOpen) {
            onCallConnected(
                callerName = CallOverlayStateHolder.state.value.callerTitle,
                phoneNumber = CallOverlayStateHolder.state.value.callerNumber,
                wasAutoPickedUp = false,
            )
        }
        synchronized(this) {
            whisperInstructions.add(clean)
            transcriptLines.add("Whisper: $clean")
        }
        CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.SYSTEM, "Whisper -> \"$clean\"")
        Log.i(TAG, "[WHISPER_INJECTED] $clean")

        if (bridgeClient.isConnected()) {
            bridgeClient.sendWhisper(clean)
            return
        }

        isAiHandling = true
        val historySnapshot = synchronized(this) { conversationTurns.toList() }
        val config = configRepository.current()
        replyJob?.cancel()
        if (useShizukuForSession && !CallOverlayStateHolder.state.value.isPreviewMode) {
            streamLlmReplyAndSpeakViaShizuku(
                callerName = activeCallerName,
                callerText = "$WHISPER_PREFIX $clean",
                history = historySnapshot,
                config = config,
                allowCushion = false,
            )
            return
        }
        replyJob = ioScope.launch {
            val reply = llmRouter.generateWhisperPromptReply(
                callerName = activeCallerName,
                whisperInstruction = clean,
                history = historySnapshot,
                config = config,
            )
            lastProviderUsed = reply.providerName
            mainHandler.post {
                if (isAiHandling) speakAiLine(reply.text)
            }
        }
    }

    fun simulateCallerInputForTestOrPreview(callerUtterance: String) {
        val text = callerUtterance.trim()
        if (text.isEmpty()) return
        if (!isSessionOpen) {
            onCallConnected(
                callerName = CallOverlayStateHolder.state.value.callerTitle,
                phoneNumber = CallOverlayStateHolder.state.value.callerNumber,
                wasAutoPickedUp = false,
            )
        }
        isAiHandling = true
        processCallerUtterance(text, speakReply = true)
    }

    fun finishSessionAndSaveNote(explicitDurationSeconds: Long? = null) {
        val snapshotId: String
        val snapshotName: String
        val snapshotNumber: String
        val snapshotAuto: Boolean
        val snapshotTranscript: List<String>
        val snapshotWhispers: List<String>
        val snapshotStart: Long
        val providerSnapshot: String
        val shouldPersist: Boolean

        synchronized(this) {
            if (!isSessionOpen) return
            snapshotId = sessionId ?: UUID.randomUUID().toString()
            snapshotName = activeCallerName
            snapshotNumber = activeCallerNumber
            snapshotAuto = activeAutoPickedUp
            snapshotTranscript = transcriptLines.toList()
            snapshotWhispers = whisperInstructions.toList()
            snapshotStart = sessionStartMillis
            providerSnapshot = lastProviderUsed
            shouldPersist = snapshotAuto || snapshotTranscript.isNotEmpty() || snapshotWhispers.isNotEmpty() ||
                CallOverlayStateHolder.state.value.handoverMode == HandoverMode.AI_HANDLING
            isSessionOpen = false
            isAiHandling = false
            isAiSpeaking = false
        }

        activeTurnGen.incrementAndGet()
        replyJob?.cancel()
        localSpeakJob?.cancel()
        runCatching {
            localMediaTrack?.pause()
            localMediaTrack?.flush()
            localMediaTrack?.stop()
            localMediaTrack?.release()
            localMediaTrack = null
        }
        bridgeClient.disconnect()
        shizukuAudioManager?.stopTelephonySession()
        useShizukuForSession = false
        val savedRecordingPath = callAudioRecorder.finish().orEmpty()
        mainHandler.post {
            cancelTtsWatchdog()
            runCatching { tts?.stop() }
            stopListeningSafely()
            restoreMusicVolume()
        }

        if (!shouldPersist) return

        val computedSeconds = ((System.currentTimeMillis() - snapshotStart) / 1000L).coerceAtLeast(1L)
        val durationSeconds = explicitDurationSeconds?.takeIf { it > 0L } ?: computedSeconds
        val timestampMillis = System.currentTimeMillis()
        val (dateText, timeText) = CallSummaryRepository.formatDateAndTime(timestampMillis)
        val config = configRepository.current()
        val audioTransportLabel = config.effectiveAudioMode().label

        ioScope.launch {
            val draft = llmRouter.summarizeCall(
                callerName = snapshotName,
                durationSeconds = durationSeconds,
                transcript = snapshotTranscript,
                config = config,
            )
            val note = CallSummaryNote(
                id = snapshotId,
                callerName = snapshotName,
                phoneNumber = snapshotNumber,
                dateText = dateText,
                timeText = timeText,
                durationSeconds = durationSeconds,
                timestampMillis = timestampMillis,
                conciseSummary = draft.conciseSummary,
                highlights = draft.highlights,
                transcript = snapshotTranscript,
                llmProviderUsed = draft.providerName.ifBlank { providerSnapshot },
                wasAutoPickedUp = snapshotAuto,
                actionReminders = draft.actionReminders,
                spamRiskLabel = draft.spamRiskLabel,
                audioTransportUsed = audioTransportLabel,
                whisperInstructions = snapshotWhispers,
                recordingFilePath = savedRecordingPath,
            )
            summaryRepository.saveNote(note)
            Log.i(
                TAG,
                "[VOICE_SUMMARY_SAVED] date=$dateText time=$timeText duration=${durationSeconds}s " +
                    "provider=${note.llmProviderUsed} caller=$snapshotName",
            )
        }
    }

    private fun processCallerUtterance(callerText: String, speakReply: Boolean) {
        val clean = callerText.trim()
        if (clean.isEmpty()) return

        val priorTurnsEmpty: Boolean
        synchronized(this) {
            priorTurnsEmpty = conversationTurns.isEmpty()
            conversationTurns.add(LlmTurn(speaker = "Caller", text = clean))
            transcriptLines.add("Caller: $clean")
        }
        CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.CALLER, clean)

        val config = configRepository.current()
        // Ultra-fast 0ms reactive Turn-1 response when caller starts with pure "Hello?" / "Hi"
        if (speakReply && priorTurnsEmpty && !config.speakGreetingOnAutoPickup && isPureInitialHello(clean)) {
            Log.i(TAG, "[AI_REPLY_FAST_HELLO] cached reactive hello")
            mainHandler.post {
                if (isAiHandling) speakAiLine(REACTIVE_HELLO_PHRASE)
            }
            return
        }

        val historySnapshot = synchronized(this) { conversationTurns.toList() }

        replyJob?.cancel()
        if (speakReply && useShizukuForSession && !CallOverlayStateHolder.state.value.isPreviewMode) {
            streamLlmReplyAndSpeakViaShizuku(
                callerName = activeCallerName,
                callerText = clean,
                history = historySnapshot,
                config = config,
                allowCushion = true,
            )
            return
        }
        replyJob = ioScope.launch {
            val reply = llmRouter.generateReply(
                callerName = activeCallerName,
                callerText = clean,
                history = historySnapshot,
                config = config,
            )
            if (!isAiHandling) return@launch
            lastProviderUsed = reply.providerName
            Log.i(TAG, "[AI_REPLY_READY] provider=${reply.providerName}")
            if (speakReply) {
                mainHandler.post {
                    if (isAiHandling) speakAiLine(reply.text)
                }
            } else {
                synchronized(this@VoiceAssistantEngine) {
                    conversationTurns.add(LlmTurn(speaker = "AI", text = reply.text))
                    transcriptLines.add("AI: ${reply.text}")
                }
                CallOverlayStateHolder.appendTranscript(TranscriptSpeaker.AI, reply.text)
            }
        }
    }

    private fun streamLlmReplyAndSpeakViaShizuku(
        callerName: String,
        callerText: String,
        history: List<LlmTurn>,
        config: AssistantConfig,
        allowCushion: Boolean,
    ) {
        val manager = shizukuAudioManager ?: return
        val myTurnGen = activeTurnGen.incrementAndGet()
        stopListeningSafely()
        isAiSpeaking = true

        replyJob = ioScope.launch {
            val turnStartMs = System.currentTimeMillis()
            val selectedVoice = config.geminiVoiceName.trim().ifEmpty { "Aoede" }
            val playbackChannel = Channel<ByteArray>(Channel.UNLIMITED)
            val clauseChannel = Channel<String>(Channel.UNLIMITED)
            val firstRealAudioSent = AtomicBoolean(false)
            val bufferedFallbackClauses = mutableListOf<String>()

            manager.playStreamingPcm48kToTelephony(
                chunkChannel = playbackChannel,
                onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
            ) { playedOk ->
                if (activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) {
                    isAiSpeaking = false
                    return@playStreamingPcm48kToTelephony
                }
                if (playedOk) {
                    isAiSpeaking = false
                    val hadCb = pendingSpeechDoneCallback != null
                    fireAndClearSpeechDone()
                    if (!hadCb) {
                        mainHandler.postDelayed({
                            if (activeTurnGen.get() == myTurnGen) startListeningSafely()
                        }, 40L)
                    }
                } else if (bufferedFallbackClauses.isNotEmpty()) {
                    ioScope.launch {
                        if (activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) return@launch
                        val combined = bufferedFallbackClauses.joinToString(" ").trim()
                        val fallbackPcm = synthesizeFallbackNaturalPcm48k(combined, config)
                        if (fallbackPcm == null || fallbackPcm.isEmpty() || activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) {
                            isAiSpeaking = false
                            val hadCb = pendingSpeechDoneCallback != null
                            fireAndClearSpeechDone()
                            if (!hadCb && activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                                mainHandler.postDelayed({ startListeningSafely() }, 120L)
                            }
                            return@launch
                        }
                        manager.playPcm48kToTelephony(
                            pcm48k = fallbackPcm,
                            onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
                        ) {
                            if (activeTurnGen.get() != myTurnGen) return@playPcm48kToTelephony
                            isAiSpeaking = false
                            val hadCb = pendingSpeechDoneCallback != null
                            fireAndClearSpeechDone()
                            if (!hadCb && isAiHandling && isSessionOpen) {
                                mainHandler.postDelayed({ startListeningSafely() }, 50L)
                            }
                        }
                    }
                } else {
                    isAiSpeaking = false
                    fireAndClearSpeechDone()
                }
            }

            val llmJob = launch {
                val reply = llmRouter.generateReplyStreaming(
                    callerName = callerName,
                    callerText = callerText,
                    history = history,
                    config = config,
                    onClauseReady = { clause ->
                        val trimmed = clause.trim()
                        if (trimmed.isNotEmpty() && activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                            clauseChannel.trySend(trimmed)
                        }
                    },
                )
                clauseChannel.close()
                if (activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                    lastProviderUsed = reply.providerName
                    appendAiTranscriptOnly(reply.text)
                    CallDiagLogger.log(
                        TAG,
                        "[LLM_STREAM_DONE] provider=${reply.providerName} ms=${System.currentTimeMillis() - turnStartMs} chars=${reply.text.length}",
                    )
                }
            }

            try {
                for (clause in clauseChannel) {
                    if (activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) break
                    bufferedFallbackClauses.add(clause)
                    val cached = lookupCachedGreetingPcm48k(clause, selectedVoice)
                    if (cached != null && cached.isNotEmpty()) {
                        firstRealAudioSent.set(true)
                        playbackChannel.trySend(cached)
                        continue
                    }

                    var clauseBytes = 0
                    if (shouldUseGeminiTts(config)) {
                        val streamOk = runCatching {
                            geminiTtsClient.synthesize48kStereoPcmStream(
                                apiKeys = config.activeGeminiKeys(),
                                text = clause,
                                voiceName = selectedVoice,
                                onPcm48kChunk = { chunk ->
                                    if (chunk.isNotEmpty() && activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                                        if (firstRealAudioSent.compareAndSet(false, true)) {
                                            CallDiagLogger.log(
                                                TAG,
                                                "[PIPE_TTFA] ttfaMs=${System.currentTimeMillis() - turnStartMs} clauseChars=${clause.length}",
                                            )
                                        }
                                        clauseBytes += chunk.size
                                        playbackChannel.trySend(chunk)
                                    }
                                },
                            )
                        }.getOrDefault(false)
                        if (streamOk && clauseBytes > 0) continue
                        val err = geminiTtsClient.lastError
                        CallDiagLogger.log(TAG, "[TTS_GEMINI_MISS] voice=$selectedVoice err=$err")
                        if (!notifiedDailyTtsLimit && (err?.startsWith("daily_quota_429") == true || err == "all_tts_model_slots_cooling")) {
                            notifiedDailyTtsLimit = true
                            CallOverlayStateHolder.appendTranscript(
                                TranscriptSpeaker.SYSTEM,
                                "Gemini free TTS daily limit reached — using Edge Neural cloud voice (Gemini LLM active).",
                            )
                        }
                    }

                    // Fallback cleanly when Gemini TTS is unavailable/429 without extra retry stalls
                    val fallbackClausePcm = synthesizeFallbackNaturalPcm48k(clause, config)
                    if (fallbackClausePcm != null && fallbackClausePcm.isNotEmpty() && activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                        if (firstRealAudioSent.compareAndSet(false, true)) {
                            CallDiagLogger.log(TAG, "[PIPE_TTFA_FALLBACK] ttfaMs=${System.currentTimeMillis() - turnStartMs}")
                        }
                        playbackChannel.trySend(fallbackClausePcm)
                    }
                }
            } finally {
                llmJob.join()
                playbackChannel.close()
            }
        }
    }

    private fun speakAiLine(
        text: String,
        recordTurn: Boolean = true,
        onSpeechFinished: (() -> Unit)? = null,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onSpeechFinished?.let { mainHandler.post { it() } }
            return
        }

        pendingSpeechDoneCallback = onSpeechFinished
        if (recordTurn) {
            appendAiTranscriptOnly(clean)
        }

        if (useShizukuForSession && !CallOverlayStateHolder.state.value.isPreviewMode) {
            speakViaShizukuTelephony(clean)
            return
        }

        if (isSilentLocalMode(configRepository.current())) {
            stopListeningSafely()
            isAiSpeaking = false
            fireAndClearSpeechDone()
            return
        }

        val currentConfig = configRepository.current()
        CallDiagLogger.log(TAG, "[AI_SPEAK_START] mode=${currentConfig.effectiveAudioMode().name} chars=${clean.length}")
        stopListeningSafely()
        isAiSpeaking = true
        localSpeakJob?.cancel()
        localSpeakJob = ioScope.launch {
            val pcm48k = synthesizeNaturalPcm48k(clean, currentConfig, preferCache = true)
            if (pcm48k != null && pcm48k.isNotEmpty() && isAiHandling && isSessionOpen) {
                val played = playLocalPcm48kBlocking(pcm48k)
                if (played) {
                    isAiSpeaking = false
                    CallDiagLogger.log(TAG, "[AI_SPEAK_DONE] local_neural")
                    val hadCompletionCallback = pendingSpeechDoneCallback != null
                    fireAndClearSpeechDone()
                    if (!hadCompletionCallback && isAiHandling && isSessionOpen) {
                        mainHandler.postDelayed({ startListeningSafely() }, 250L)
                    }
                    return@launch
                }
            }
            if (isAiHandling && isSessionOpen) {
                mainHandler.post { speakWithAndroidTts(clean) }
            } else {
                isAiSpeaking = false
                fireAndClearSpeechDone()
            }
        }
    }

    private fun playLocalPcm48kBlocking(pcm48k: ByteArray): Boolean = runCatching {
        val minBuf = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(16384)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(48000)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return false
        }
        localMediaTrack = track
        track.play()
        var offset = 0
        while (offset < pcm48k.size && isAiHandling && isSessionOpen) {
            val len = (pcm48k.size - offset).coerceAtMost(16384)
            val w = track.write(pcm48k, offset, len, AudioTrack.WRITE_BLOCKING)
            if (w <= 0) break
            offset += w
        }
        runCatching {
            track.stop()
            track.release()
        }
        if (localMediaTrack === track) localMediaTrack = null
        offset > 0
    }.getOrDefault(false)

    private fun speakWithAndroidTts(clean: String) {
        stopListeningSafely()
        isAiSpeaking = true

        if (!ttsReady) {
            pendingUtteranceText = clean
            ensureTtsInitialized()
            return
        }

        val engine = tts ?: return
        val audioMode = configRepository.current().effectiveAudioMode()
        val useMediaStream = forceSpeakerFallbackForSession ||
            audioMode == AiAudioMode.SPEAKER_DEMO ||
            CallOverlayStateHolder.state.value.isPreviewMode
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(
                    if (useMediaStream) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_VOICE_COMMUNICATION
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        val params = Bundle().apply {
            putInt(
                TextToSpeech.Engine.KEY_PARAM_STREAM,
                if (useMediaStream) AudioManager.STREAM_MUSIC else AudioManager.STREAM_VOICE_CALL,
            )
        }
        val utteranceId = "ai_utterance_${System.currentTimeMillis()}"
        scheduleTtsWatchdog(utteranceId, clean.length)
        val queued = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (queued == TextToSpeech.ERROR) {
            cancelTtsWatchdog()
            Log.w(TAG, "TTS speak failed; resuming STT directly")
            isAiSpeaking = false
            mainHandler.postDelayed({ startListeningSafely() }, 300L)
        }
    }

    private fun scheduleTtsWatchdog(utteranceId: String, textLength: Int) {
        cancelTtsWatchdog()
        val maxWaitMs = (textLength * 110L + 4500L).coerceIn(6000L, 18000L)
        val guard = Runnable {
            if (isAiSpeaking && isAiHandling && isSessionOpen) {
                Log.w(TAG, "[TTS_WATCHDOG] $utteranceId did not signal done within ${maxWaitMs}ms -> unlocking STT")
                isAiSpeaking = false
                val hadCb = pendingSpeechDoneCallback != null
                fireAndClearSpeechDone()
                if (!hadCb) {
                    startListeningSafely()
                }
            }
        }
        ttsSafetyRunnable = guard
        mainHandler.postDelayed(guard, maxWaitMs)
    }

    private fun cancelTtsWatchdog() {
        ttsSafetyRunnable?.let { mainHandler.removeCallbacks(it) }
        ttsSafetyRunnable = null
    }

    private fun ensureTtsInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                val localeResult = engine.setLanguage(Locale.forLanguageTag("en-IN"))
                if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                    localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    engine.language = Locale.US
                }
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                engine.setSpeechRate(0.98f)
                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            isAiSpeaking = true
                            Log.i(TAG, "[TTS_AUDIO_PLAYING] $utteranceId")
                        }

                        override fun onDone(utteranceId: String?) {
                            val synthEntry = utteranceId?.let { pendingSynthFiles.remove(it) }
                            if (synthEntry != null) {
                                val (file, cb) = synthEntry
                                val bytes = runCatching { file.readBytes() }.getOrNull()
                                runCatching { file.delete() }
                                cb(bytes)
                                return
                            }
                            cancelTtsWatchdog()
                            isAiSpeaking = false
                            Log.i(TAG, "[AI_SPEAK_DONE] android_tts ($utteranceId)")
                            val hadCb = pendingSpeechDoneCallback != null
                            fireAndClearSpeechDone()
                            if (!hadCb && isAiHandling && isSessionOpen) {
                                mainHandler.postDelayed({ startListeningSafely() }, 380L)
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            val synthEntry = utteranceId?.let { pendingSynthFiles.remove(it) }
                            if (synthEntry != null) {
                                runCatching { synthEntry.first.delete() }
                                synthEntry.second(null)
                                return
                            }
                            cancelTtsWatchdog()
                            isAiSpeaking = false
                            Log.w(TAG, "[AI_SPEAK_ERR] code=$errorCode ($utteranceId)")
                            val hadCb = pendingSpeechDoneCallback != null
                            fireAndClearSpeechDone()
                            if (!hadCb && isAiHandling && isSessionOpen) {
                                mainHandler.postDelayed({ startListeningSafely() }, 350L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            val synthEntry = utteranceId?.let { pendingSynthFiles.remove(it) }
                            if (synthEntry != null) {
                                runCatching { synthEntry.first.delete() }
                                synthEntry.second(null)
                                return
                            }
                            cancelTtsWatchdog()
                            isAiSpeaking = false
                            val hadCb = pendingSpeechDoneCallback != null
                            fireAndClearSpeechDone()
                            if (!hadCb && isAiHandling && isSessionOpen) {
                                mainHandler.postDelayed({ startListeningSafely() }, 350L)
                            }
                        }
                    },
                )
                ttsReady = true
                val pending = pendingUtteranceText
                pendingUtteranceText = null
                if (!pending.isNullOrBlank() && isAiHandling) {
                    mainHandler.post { speakAiLine(pending, recordTurn = false) }
                }
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
                ttsReady = false
                if (isAiHandling && isSessionOpen) {
                    mainHandler.postDelayed({ startListeningSafely() }, 300L)
                }
            }
        }
    }

    private fun speakViaShizukuTelephony(clean: String) {
        val manager = shizukuAudioManager ?: return
        val myTurnGen = activeTurnGen.incrementAndGet()
        stopListeningSafely()
        isAiSpeaking = true

        ioScope.launch {
            if (activeTurnGen.get() != myTurnGen) return@launch
            val currentConfig = configRepository.current()
            val selectedVoice = currentConfig.geminiVoiceName.trim().ifEmpty { "Aoede" }
            val cachedHit = lookupCachedGreetingPcm48k(clean, selectedVoice)
            if (cachedHit != null) {
                CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=Cached($selectedVoice) ms=0 bytes=${cachedHit.size}")
                manager.playPcm48kToTelephony(
                    pcm48k = cachedHit,
                    onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
                ) {
                    if (activeTurnGen.get() != myTurnGen) return@playPcm48kToTelephony
                    isAiSpeaking = false
                    val hadCb = pendingSpeechDoneCallback != null
                    fireAndClearSpeechDone()
                    if (!hadCb && isAiHandling && isSessionOpen) {
                        mainHandler.postDelayed({
                            if (activeTurnGen.get() == myTurnGen) startListeningSafely()
                        }, 40L)
                    }
                }
                return@launch
            }

            if (shouldUseGeminiTts(currentConfig)) {
                val t0 = System.currentTimeMillis()
                var firstChunkMs = -1L
                var totalBytes = 0
                val chunkChannel = Channel<ByteArray>(Channel.UNLIMITED)
                manager.playStreamingPcm48kToTelephony(
                    chunkChannel = chunkChannel,
                    onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
                ) { playedOk ->
                    if (activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) {
                        isAiSpeaking = false
                        return@playStreamingPcm48kToTelephony
                    }
                    if (playedOk) {
                        isAiSpeaking = false
                        val hadCb = pendingSpeechDoneCallback != null
                        fireAndClearSpeechDone()
                        if (!hadCb) {
                            mainHandler.postDelayed({
                                if (activeTurnGen.get() == myTurnGen) startListeningSafely()
                            }, 40L)
                        }
                    } else {
                        ioScope.launch {
                            if (activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) return@launch
                            val fallbackPcm = synthesizeFallbackNaturalPcm48k(clean, currentConfig)
                            if (fallbackPcm == null || fallbackPcm.isEmpty() || activeTurnGen.get() != myTurnGen || !isAiHandling || !isSessionOpen) {
                                isAiSpeaking = false
                                val hadCb = pendingSpeechDoneCallback != null
                                fireAndClearSpeechDone()
                                if (!hadCb && activeTurnGen.get() == myTurnGen && isAiHandling && isSessionOpen) {
                                    mainHandler.postDelayed({ startListeningSafely() }, 120L)
                                }
                                return@launch
                            }
                            manager.playPcm48kToTelephony(
                                pcm48k = fallbackPcm,
                                onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
                            ) {
                                if (activeTurnGen.get() != myTurnGen) return@playPcm48kToTelephony
                                isAiSpeaking = false
                                val hadCb = pendingSpeechDoneCallback != null
                                fireAndClearSpeechDone()
                                if (!hadCb && isAiHandling && isSessionOpen) {
                                    mainHandler.postDelayed({ startListeningSafely() }, 50L)
                                }
                            }
                        }
                    }
                }

                val streamOk = runCatching {
                    geminiTtsClient.synthesize48kStereoPcmStream(
                        apiKeys = currentConfig.activeGeminiKeys(),
                        text = clean,
                        voiceName = selectedVoice,
                        onPcm48kChunk = { chunk ->
                            if (chunk.isNotEmpty() && isAiHandling && isSessionOpen) {
                                if (firstChunkMs < 0) firstChunkMs = System.currentTimeMillis() - t0
                                totalBytes += chunk.size
                                chunkChannel.trySend(chunk)
                            }
                        },
                    )
                }.getOrDefault(false)
                chunkChannel.close()
                if (streamOk && totalBytes > 0) {
                    val usedVoice = geminiTtsClient.lastVoiceUsed ?: selectedVoice
                    val usedModel = geminiTtsClient.lastModelUsed ?: "gemini"
                    CallDiagLogger.log(
                        TAG,
                        "[TTS_SYNTH_STREAM] provider=GeminiTTS($usedVoice@$usedModel) firstChunkMs=$firstChunkMs totalMs=${System.currentTimeMillis() - t0} bytes=$totalBytes",
                    )
                } else {
                    CallDiagLogger.log(
                        TAG,
                        "[TTS_GEMINI_MISS] voice=$selectedVoice err=${geminiTtsClient.lastError}",
                    )
                }
                return@launch
            }

            val pcm48k = synthesizeNaturalPcm48k(clean, currentConfig, preferCache = true)
            if (pcm48k == null || pcm48k.isEmpty() || !isAiHandling || !isSessionOpen) {
                isAiSpeaking = false
                val hadCb = pendingSpeechDoneCallback != null
                fireAndClearSpeechDone()
                if (!hadCb && isAiHandling && isSessionOpen) {
                    mainHandler.postDelayed({ startListeningSafely() }, 200L)
                }
                return@launch
            }
            manager.playPcm48kToTelephony(
                pcm48k = pcm48k,
                onTxPcmSlice = { slice -> callAudioRecorder.writeAiPcm48kStereo(slice) },
            ) {
                if (activeTurnGen.get() != myTurnGen) return@playPcm48kToTelephony
                isAiSpeaking = false
                val hadCb = pendingSpeechDoneCallback != null
                fireAndClearSpeechDone()
                if (!hadCb && isAiHandling && isSessionOpen) {
                    mainHandler.postDelayed({
                        if (activeTurnGen.get() == myTurnGen) startListeningSafely()
                    }, 50L)
                }
            }
        }
    }

    private fun shouldUseGeminiTts(config: AssistantConfig): Boolean =
        config.hasAnyGeminiKey() &&
            config.preferredProvider != com.callassistant.ai.data.model.LlmProviderPreference.OFFLINE

    private fun lookupCachedGreetingPcm48k(clean: String, selectedVoice: String): ByteArray? {
        val ramKey = microCacheKey(selectedVoice, clean)
        microPhraseRamCache[ramKey]?.takeIf { it.isNotEmpty() }?.let { return it }

        if (cachedGreetingText == clean && cachedGreetingVoice == selectedVoice) {
            cachedGreetingPcm48k?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val config = configRepository.current()
        val owner = config.normalizedOwnerName()
        if (clean == prewarmTargetPhrase(config) ||
            clean == config.greetingMessage.trim() ||
            clean == REACTIVE_HELLO_PHRASE ||
            clean == relevantPhrase(owner) ||
            clean == irrelevantDeclinePhrase(owner)
        ) {
            val diskFile = greetingDiskCacheFile(selectedVoice, clean)
            if (diskFile.exists() && diskFile.length() > 4096L) {
                val bytes = runCatching { diskFile.readBytes() }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    microPhraseRamCache[ramKey] = bytes
                    if (clean == prewarmTargetPhrase(config)) {
                        cachedGreetingText = clean
                        cachedGreetingVoice = selectedVoice
                        cachedGreetingPcm48k = bytes
                    }
                    return bytes
                }
            }
        }
        return null
    }

    private fun synthesizePrimaryGeminiOrKokoroPcm48k(
        clean: String,
        currentConfig: AssistantConfig,
    ): ByteArray? {
        val selectedVoice = currentConfig.geminiVoiceName.trim().ifEmpty { "Aoede" }
        val t0 = System.currentTimeMillis()
        if (shouldUseGeminiTts(currentConfig)) {
            val gemPcm = runCatching {
                geminiTtsClient.synthesize48kStereoPcm(
                    apiKeys = currentConfig.activeGeminiKeys(),
                    text = clean,
                    voiceName = selectedVoice,
                )
            }.getOrNull()
            if (gemPcm != null && gemPcm.isNotEmpty()) {
                val usedVoice = geminiTtsClient.lastVoiceUsed ?: selectedVoice
                val usedModel = geminiTtsClient.lastModelUsed ?: "gemini"
                CallDiagLogger.log(
                    TAG,
                    "[TTS_SYNTH] provider=GeminiTTS($usedVoice@$usedModel) ms=${System.currentTimeMillis() - t0} bytes=${gemPcm.size}",
                )
                return gemPcm
            } else {
                CallDiagLogger.log(TAG, "[TTS_GEMINI_MISS] voice=$selectedVoice err=${geminiTtsClient.lastError}")
            }
        }
        if (kokoroTtsClient.isConfigured(currentConfig.kokoroTtsUrl) && kokoroHealthy && t0 >= kokoroSkipUntilMs) {
            val wav = kokoroTtsClient.synthesizeWav(currentConfig.kokoroTtsUrl, clean)
            val pcm = wav?.let { TelephonyPcmConverter.wavBytesTo48kStereoPcm(it) }
            if (pcm != null && pcm.isNotEmpty()) {
                CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=Kokoro ms=${System.currentTimeMillis() - t0} bytes=${pcm.size}")
                return pcm
            } else {
                kokoroHealthy = false
                kokoroSkipUntilMs = System.currentTimeMillis() + 60_000L
            }
        }
        return null
    }

    private fun synthesizeFallbackNaturalPcm48k(
        clean: String,
        currentConfig: AssistantConfig,
    ): ByteArray? {
        val t0 = System.currentTimeMillis()
        val edgeMp3 = runCatching { edgeNeuralTtsClient.synthesizeMp3(clean) }.getOrNull()
        val edgePcm = edgeMp3?.let { AndroidAudioDecoder.decodeAudioBytesTo48kStereoPcm(it) }
        if (edgePcm != null && edgePcm.isNotEmpty()) {
            CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=EdgeNeural ms=${System.currentTimeMillis() - t0} bytes=${edgePcm.size}")
            return edgePcm
        } else {
            CallDiagLogger.log(TAG, "[TTS_EDGE_MISS] mp3=${edgeMp3?.size ?: -1} err=${edgeNeuralTtsClient.lastError}")
        }
        val dgWav = runCatching { deepgramTtsClient.synthesizeWav(currentConfig.deepgramApiKey, clean) }.getOrNull()
        val dgPcm = dgWav?.let { TelephonyPcmConverter.wavBytesTo48kStereoPcm(it) }
        if (dgPcm != null && dgPcm.isNotEmpty()) {
            CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=DeepgramAura2 ms=${System.currentTimeMillis() - t0} bytes=${dgPcm.size}")
            return dgPcm
        }
        val localWav = synthesizeAndroidTtsToWavBlocking(clean)
        val localPcm = localWav?.let { TelephonyPcmConverter.wavBytesTo48kStereoPcm(it) }
        if (localPcm != null && localPcm.isNotEmpty()) {
            CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=AndroidTtsFallback ms=${System.currentTimeMillis() - t0} bytes=${localPcm.size}")
        }
        return localPcm
    }

    private fun synthesizeNaturalPcm48k(
        clean: String,
        currentConfig: AssistantConfig,
        preferCache: Boolean,
    ): ByteArray? {
        val selectedVoice = currentConfig.geminiVoiceName.trim().ifEmpty { "Aoede" }
        if (preferCache) {
            lookupCachedGreetingPcm48k(clean, selectedVoice)?.let { cached ->
                CallDiagLogger.log(TAG, "[TTS_SYNTH] provider=Cached($selectedVoice) ms=0 bytes=${cached.size}")
                return cached
            }
        }
        return synthesizePrimaryGeminiOrKokoroPcm48k(clean, currentConfig)
            ?: synthesizeFallbackNaturalPcm48k(clean, currentConfig)
    }

    private fun synthesizeAndroidTtsToWavBlocking(text: String): ByteArray? {
        val latch = java.util.concurrent.CountDownLatch(1)
        var resultBytes: ByteArray? = null
        mainHandler.post {
            ensureTtsInitialized()
            val engine = tts
            if (engine == null || !ttsReady) {
                latch.countDown()
                return@post
            }
            val tmp = File.createTempFile("shizuku_tts_", ".wav", appContext.cacheDir)
            val uttId = "shizuku_synth_${System.currentTimeMillis()}"
            pendingSynthFiles[uttId] = tmp to { bytes ->
                resultBytes = bytes
                latch.countDown()
            }
            val res = engine.synthesizeToFile(text, Bundle(), tmp, uttId)
            if (res == TextToSpeech.ERROR) {
                pendingSynthFiles.remove(uttId)
                runCatching { tmp.delete() }
                latch.countDown()
            }
        }
        runCatching { latch.await(8L, java.util.concurrent.TimeUnit.SECONDS) }
        return resultBytes
    }

    private fun boostMusicVolumeForCaller(config: AssistantConfig) {
        if (CallOverlayStateHolder.state.value.isPreviewMode) return
        val mode = if (forceSpeakerFallbackForSession) AiAudioMode.SPEAKER_DEMO else config.effectiveAudioMode()
        if (mode != AiAudioMode.SPEAKER_DEMO) return
        val am = appContext.getSystemService(AudioManager::class.java) ?: return
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val desired = (maxVol * 0.85f).roundToInt().coerceAtLeast(1)
        if (current < desired) {
            if (previousMusicVolume == null) previousMusicVolume = current
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, desired, 0) }
            Log.i(TAG, "[AUDIO_VOL_BOOST] STREAM_MUSIC $current -> $desired/$maxVol")
        }
    }

    private fun restoreMusicVolume() {
        val prev = previousMusicVolume ?: return
        previousMusicVolume = null
        val am = appContext.getSystemService(AudioManager::class.java) ?: return
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, prev, 0) }
    }

    private fun startListeningSafely() {
        val currentConfig = configRepository.current()
        if (!CallOverlayStateHolder.state.value.isPreviewMode &&
            isSilentLocalMode(currentConfig)
        ) {
            return
        }
        if (!isAiHandling || !isSessionOpen || isAiSpeaking || isListening || speechCapture.isCapturing()) return
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            CallOverlayStateHolder.appendTranscript(
                TranscriptSpeaker.SYSTEM,
                "RECORD_AUDIO missing — grant Mic permission in Settings for live STT.",
            )
            return
        }

        if (useShizukuForSession && !CallOverlayStateHolder.state.value.isPreviewMode) {
            val manager = shizukuAudioManager
            val dgKey = currentConfig.deepgramApiKey.trim()
            if (manager != null && dgKey.isNotEmpty()) {
                isListening = true
                manager.startDownlinkCaptureTurn(
                    deepgramApiKey = dgKey,
                    onRxPcmChunk = { chunk -> callAudioRecorder.writeCallerPcm16kMono(chunk) },
                    onTranscript = { heard ->
                        mainHandler.post {
                            isListening = false
                            sttRetryCount = 0
                            shizukuRecoveryCount = 0
                            if (isAiHandling && isSessionOpen) {
                                processCallerUtterance(heard, speakReply = true)
                            }
                        }
                    },
                    onNoSpeech = {
                        mainHandler.post {
                            isListening = false
                            if (isAiHandling && isSessionOpen && !isAiSpeaking && sttRetryCount < 240) {
                                sttRetryCount++
                                mainHandler.postDelayed({ startListeningSafely() }, 120L)
                            }
                        }
                    },
                    onUnavailable = { reason ->
                        mainHandler.post {
                            isListening = false
                            CallDiagLogger.log(TAG, "[SHIZUKU_RX_UNAVAILABLE] $reason (recovery=$shizukuRecoveryCount)")
                            if (isAiHandling && isSessionOpen && !isAiSpeaking &&
                                manager.isReadyForCall() && shizukuRecoveryCount < 16
                            ) {
                                shizukuRecoveryCount++
                                mainHandler.postDelayed({ startListeningSafely() }, 650L)
                            } else {
                                CallOverlayStateHolder.appendTranscript(
                                    TranscriptSpeaker.SYSTEM,
                                    "Caller audio capture notice: $reason",
                                )
                            }
                        }
                    },
                )
            }
            return
        }

        val dgKey = configRepository.current().deepgramApiKey.trim()
        if (dgKey.isNotEmpty() && !useLegacyRecognizerForSession) {
            isListening = true
            speechCapture.startSingleTurn(
                deepgramApiKey = dgKey,
                onTranscript = { heard ->
                    mainHandler.post {
                        isListening = false
                        sttRetryCount = 0
                        if (isAiHandling && isSessionOpen) {
                            processCallerUtterance(heard, speakReply = true)
                        }
                    }
                },
                onNoSpeech = {
                    mainHandler.post {
                        isListening = false
                        if (isAiHandling && isSessionOpen && !isAiSpeaking && sttRetryCount < 16) {
                            sttRetryCount++
                            mainHandler.postDelayed({ startListeningSafely() }, 250L)
                        }
                    }
                },
                onUnavailable = { reason ->
                    mainHandler.post {
                        isListening = false
                        useLegacyRecognizerForSession = true
                        Log.w(TAG, "[DG_STT_FALLBACK] $reason -> switching to Android SpeechRecognizer")
                        if (isAiHandling && isSessionOpen && !isAiSpeaking) {
                            startLegacySpeechRecognizer()
                        }
                    }
                },
            )
            return
        }

        startLegacySpeechRecognizer()
    }

    private fun startLegacySpeechRecognizer() {
        if (!isAiHandling || !isSessionOpen || isAiSpeaking || isListening) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            CallOverlayStateHolder.appendTranscript(
                TranscriptSpeaker.SYSTEM,
                "Device speech recognition unavailable; using greeting & summary mode.",
            )
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(createRecognitionListener())
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching {
            isListening = true
            speechRecognizer?.startListening(intent)
            Log.i(TAG, "[STT_START] Listening for caller speech")
        }.onFailure { err ->
            isListening = false
            Log.w(TAG, "SpeechRecognizer startListening failed: ${err.message}")
        }
    }

    private fun stopListeningSafely() {
        isListening = false
        speechCapture.stop()
        shizukuAudioManager?.stopCapture()
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        }
    }

    private fun createRecognitionListener(): RecognitionListener =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                if (!isAiHandling || !isSessionOpen || isAiSpeaking) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                    -> {
                        if (sttRetryCount < 12) {
                            sttRetryCount++
                            mainHandler.postDelayed({ startListeningSafely() }, 450L)
                        }
                    }

                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        mainHandler.postDelayed({ startListeningSafely() }, 700L)
                    }

                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        CallOverlayStateHolder.appendTranscript(
                            TranscriptSpeaker.SYSTEM,
                            "Mic permission blocked STT listening.",
                        )
                    }

                    else -> {
                        Log.w(TAG, "STT error=$error")
                        if (sttRetryCount < 5) {
                            sttRetryCount++
                            mainHandler.postDelayed({ startListeningSafely() }, 900L)
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                sttRetryCount = 0
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val heard = matches?.firstOrNull()?.trim().orEmpty()
                if (heard.isNotBlank() && isAiHandling && isSessionOpen) {
                    processCallerUtterance(heard, speakReply = true)
                } else if (isAiHandling && isSessionOpen) {
                    mainHandler.postDelayed({ startListeningSafely() }, 350L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }

    fun release() {
        replyJob?.cancel()
        mainHandler.post {
            stopListeningSafely()
            runCatching {
                speechRecognizer?.destroy()
                speechRecognizer = null
                tts?.stop()
                tts?.shutdown()
                tts = null
            }
            ttsReady = false
        }
    }

    private fun isPureInitialHello(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed in setOf("हेलो", "हलो", "हैलो", "هلو", "ہیلو", "हाँ", "हां")) return true
        val norm = trimmed.lowercase()
            .replace(Regex("[^a-z\\s]"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
        return norm in setOf("hello", "hello ji", "hi", "hi ji", "hey", "haan", "haan ji", "hanji", "hlo")
    }

    companion object {
        private const val TAG = "CallAssistantVoice"
        private const val REACTIVE_HELLO_PHRASE = "Hello"
    }
}
