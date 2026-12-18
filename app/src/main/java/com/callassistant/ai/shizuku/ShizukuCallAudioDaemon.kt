package com.callassistant.ai.shizuku

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Looper
import android.os.Process
import androidx.annotation.Keep
import com.callassistant.ai.voice.AndroidAudioDecoder
import com.callassistant.voicecore.EdgeNeuralTtsClient
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import kotlin.math.min
import kotlin.system.exitProcess

/**
 * Pure UID 2000 `app_process` helper spawned via Shizuku `IShizukuService.newProcess`.
 * Handles Telephony uplink playback (`AudioTrack` USAGE_CALL_ASSISTANT -> TYPE_TELEPHONY)
 * and isolated multi-source Telephony downlink capture (`AudioRecord` RX).
 */
@Keep
object ShizukuCallAudioDaemon {
    const val CMD_PROBE: Byte = 1
    const val CMD_START_SESSION: Byte = 2
    const val CMD_WRITE_PCM: Byte = 3
    const val CMD_READ_PCM: Byte = 4
    const val CMD_STOP_SESSION: Byte = 5
    const val CMD_EXIT: Byte = 6
    const val CMD_START_RX: Byte = 7
    const val CMD_STOP_RX: Byte = 8
    const val CMD_FLUSH_TX: Byte = 9
    const val CMD_PAUSE_RX: Byte = 10

    private var appContext: Context? = null
    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null
    private var audioRecordStereo: Boolean = false
    private var activeRxCandidateIdxLoaded: Int = -1
    private var activeRxLabel: String = "none"

    private data class RxCandidate(
        val label: String,
        val source: Int,
        val stereo: Boolean,
        val preferTelephonyDevice: Boolean,
        val rateHz: Int = 16000,
    )

    private val rxCandidates = listOf(
        RxCandidate("VOICE_CALL_MONO_16K", MediaRecorder.AudioSource.VOICE_CALL, stereo = false, preferTelephonyDevice = false, rateHz = 16000),
        RxCandidate("VOICE_CALL_STEREO_16K", MediaRecorder.AudioSource.VOICE_CALL, stereo = true, preferTelephonyDevice = false, rateHz = 16000),
        RxCandidate("VOICE_CALL_MONO_48K", MediaRecorder.AudioSource.VOICE_CALL, stereo = false, preferTelephonyDevice = false, rateHz = 48000),
        RxCandidate("VOICE_CALL_MONO_TELDEV", MediaRecorder.AudioSource.VOICE_CALL, stereo = false, preferTelephonyDevice = true, rateHz = 16000),
        RxCandidate("VOICE_CALL_STEREO_TELDEV", MediaRecorder.AudioSource.VOICE_CALL, stereo = true, preferTelephonyDevice = true, rateHz = 16000),
        RxCandidate("VOICE_DOWNLINK_MONO", MediaRecorder.AudioSource.VOICE_DOWNLINK, stereo = false, preferTelephonyDevice = false, rateHz = 16000),
        RxCandidate("VOICE_COMM_MONO", MediaRecorder.AudioSource.VOICE_COMMUNICATION, stereo = false, preferTelephonyDevice = false, rateHz = 16000),
        RxCandidate("VOICE_RECOG_MONO", MediaRecorder.AudioSource.VOICE_RECOGNITION, stereo = false, preferTelephonyDevice = false, rateHz = 16000),
    )

    private var audioRecordRateHz: Int = 16000

    @Keep
    @JvmStatic
    fun main(args: Array<String>) {
        if (args.firstOrNull() == "--diag") {
            runCliDiagnostics()
            exitProcess(0)
        }
        val rawIn = System.`in`
        val rawOut = System.out
        System.setOut(System.err)

        runCatching { Looper.prepareMainLooper() }
        appContext = resolveSystemContext()

        val input = DataInputStream(BufferedInputStream(rawIn, 32768))
        val output = DataOutputStream(BufferedOutputStream(rawOut, 32768))

        while (true) {
            val cmd = try {
                input.readByte()
            } catch (_: EOFException) {
                break
            } catch (_: Throwable) {
                break
            }
            val len = try {
                input.readInt()
            } catch (_: Throwable) {
                break
            }
            val payload = if (len > 0 && len <= 1024 * 1024) {
                ByteArray(len).also { input.readFully(it) }
            } else {
                ByteArray(0)
            }

            when (cmd) {
                CMD_PROBE -> {
                    val info = probeCapabilities().toByteArray(Charsets.UTF_8)
                    output.writeByte(1)
                    output.writeInt(info.size)
                    output.write(info)
                    output.flush()
                }

                CMD_START_SESSION -> {
                    val ok = startSession()
                    output.writeByte(if (ok) 1 else 0)
                    output.writeInt(0)
                    output.flush()
                }

                CMD_WRITE_PCM -> {
                    val written = writeUplinkPcm48kStereo(payload)
                    output.writeByte(if (written >= 0) 1 else 0)
                    output.writeInt(4)
                    output.writeInt(written)
                    output.flush()
                }

                CMD_START_RX -> {
                    val requestedIdx = if (payload.size >= 4) bytesToInt(payload) else 0
                    val (openedIdx, label) = openRxCandidate(requestedIdx)
                    val outBytes = if (openedIdx >= 0) {
                        val lBytes = label.toByteArray(Charsets.UTF_8)
                        ByteArray(4 + lBytes.size).also { arr ->
                            arr[0] = ((openedIdx ushr 24) and 0xFF).toByte()
                            arr[1] = ((openedIdx ushr 16) and 0xFF).toByte()
                            arr[2] = ((openedIdx ushr 8) and 0xFF).toByte()
                            arr[3] = (openedIdx and 0xFF).toByte()
                            System.arraycopy(lBytes, 0, arr, 4, lBytes.size)
                        }
                    } else {
                        ByteArray(0)
                    }
                    output.writeByte(if (openedIdx >= 0) 1 else 0)
                    output.writeInt(outBytes.size)
                    if (outBytes.isNotEmpty()) output.write(outBytes)
                    output.flush()
                }

                CMD_STOP_RX -> {
                    stopRx()
                    output.writeByte(1)
                    output.writeInt(0)
                    output.flush()
                }

                CMD_FLUSH_TX -> {
                    val ok = flushTx()
                    output.writeByte(if (ok) 1 else 0)
                    output.writeInt(0)
                    output.flush()
                }

                CMD_PAUSE_RX -> {
                    pauseAndDrainRx()
                    output.writeByte(1)
                    output.writeInt(0)
                    output.flush()
                }

                CMD_READ_PCM -> {
                    val maxBytes = if (payload.size >= 4) bytesToInt(payload) else 1280
                    val pcm = readDownlinkPcm16kMono(maxBytes)
                    output.writeByte(1)
                    output.writeInt(pcm.size)
                    if (pcm.isNotEmpty()) output.write(pcm)
                    output.flush()
                }

                CMD_STOP_SESSION -> {
                    stopSession()
                    output.writeByte(1)
                    output.writeInt(0)
                    output.flush()
                }

                CMD_EXIT -> {
                    stopSession()
                    output.writeByte(1)
                    output.writeInt(0)
                    output.flush()
                    break
                }
            }
        }
        stopSession()
        exitProcess(0)
    }

    @SuppressLint("PrivateApi")
    private fun resolveSystemContext(): Context? = runCatching {
        val atClass = Class.forName("android.app.ActivityThread")
        val sysMain = atClass.getMethod("systemMain").invoke(null)
        val sysCtx = atClass.getMethod("getSystemContext").invoke(sysMain) as? Context ?: return@runCatching null
        val pkgCtx = runCatching { sysCtx.createPackageContext("com.android.shell", 0) }
            .onFailure { println("CREATE_PKG_CTX_ERR=${it.javaClass.simpleName}:${it.message}") }
            .getOrNull() ?: sysCtx
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ContextWrapper(pkgCtx) {
                override fun getOpPackageName(): String = "com.android.shell"
                override fun getPackageName(): String = "com.android.shell"
                override fun getAttributionSource(): AttributionSource =
                    AttributionSource.Builder(2000)
                        .setPackageName("com.android.shell")
                        .build()
            }
        } else {
            pkgCtx
        }
    }.getOrNull()

    private fun audioManager(): AudioManager? =
        appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @SuppressLint("MissingPermission")
    private fun probeCapabilities(): String {
        val am = audioManager()
        val uid = Process.myUid()
        val outDev = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }
        val inDev = am?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }

        val track = createTelephonyUplinkTrack(outDev)
        val trackState = track?.state ?: -1
        val routedType = runCatching {
            track?.play()
            val t = track?.routedDevice?.type ?: -1
            track?.stop()
            t
        }.getOrDefault(-1)
        runCatching { track?.release() }

        val minIn = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(6400)
        val recState = runCatching {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_CALL,
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minIn,
            )
            val st = rec.state
            rec.release()
            st
        }.getOrDefault(-1)

        return "UID=$uid txId=${outDev?.id ?: -1} rxId=${inDev?.id ?: -1} " +
            "trackState=$trackState routedType=$routedType voiceCallInit=$recState"
    }

    private fun startSession(): Boolean {
        stopSession()
        val am = audioManager()
        val outDev = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }
        val track = createTelephonyUplinkTrack(outDev) ?: return false
        val startedTrack = runCatching {
            track.play()
            track.playState == AudioTrack.PLAYSTATE_PLAYING
        }.getOrDefault(false)
        if (!startedTrack) {
            runCatching { track.release() }
            return false
        }
        audioTrack = track
        return true
    }

    private fun writeUplinkPcm48kStereo(pcmBytes: ByteArray): Int {
        val track = audioTrack ?: return -1
        if (pcmBytes.isEmpty()) return 0
        return runCatching {
            track.write(pcmBytes, 0, pcmBytes.size, AudioTrack.WRITE_BLOCKING)
        }.getOrDefault(-1)
    }

    private fun readDownlinkPcm16kMono(maxBytes: Int): ByteArray {
        val rec = audioRecord ?: return ByteArray(0)
        val mono16kSize = maxBytes.coerceIn(640, 16384) and -2
        if (!audioRecordStereo) {
            if (audioRecordRateHz == 48000) {
                val buf48 = ByteArray(mono16kSize * 3)
                val read = runCatching { rec.read(buf48, 0, buf48.size, AudioRecord.READ_NON_BLOCKING) }.getOrDefault(-1)
                if (read < 0) {
                    stopRx()
                    return ByteArray(0)
                }
                if (read < 6) return ByteArray(0)
                val outFrames = read / 6
                val out = ByteArray(outFrames * 2)
                for (f in 0 until outFrames) {
                    val srcIdx = f * 6
                    out[f * 2] = buf48[srcIdx]
                    out[f * 2 + 1] = buf48[srcIdx + 1]
                }
                return out
            }
            val buf = ByteArray(mono16kSize)
            val read = runCatching { rec.read(buf, 0, buf.size, AudioRecord.READ_NON_BLOCKING) }.getOrDefault(-1)
            if (read < 0) {
                stopRx()
                return ByteArray(0)
            }
            if (read == 0) return ByteArray(0)
            return if (read == buf.size) buf else buf.copyOf(read)
        }

        // Stereo capture: pick the channel (L vs R) with stronger energy so a muted mic channel never zeros out downlink.
        val stereoBuf = ByteArray(mono16kSize * 2)
        val read = runCatching { rec.read(stereoBuf, 0, stereoBuf.size, AudioRecord.READ_NON_BLOCKING) }.getOrDefault(-1)
        if (read < 0) {
            stopRx()
            return ByteArray(0)
        }
        if (read < 4) return ByteArray(0)
        val frames = read / 4
        var energyL = 0L
        var energyR = 0L
        var idx = 0
        while (idx + 3 < frames * 4) {
            val sL = ((stereoBuf[idx + 1].toInt() shl 8) or (stereoBuf[idx].toInt() and 0xFF)).toShort().toLong()
            val sR = ((stereoBuf[idx + 3].toInt() shl 8) or (stereoBuf[idx + 2].toInt() and 0xFF)).toShort().toLong()
            energyL += kotlin.math.abs(sL)
            energyR += kotlin.math.abs(sR)
            idx += 4
        }
        val chOffset = if (energyL >= energyR) 0 else 2
        val out = ByteArray(frames * 2)
        for (f in 0 until frames) {
            val srcIdx = f * 4 + chOffset
            out[f * 2] = stereoBuf[srcIdx]
            out[f * 2 + 1] = stereoBuf[srcIdx + 1]
        }
        return out
    }

    private fun flushTx(): Boolean {
        val track = audioTrack ?: return false
        return runCatching {
            track.pause()
            track.flush()
            track.play()
            true
        }.getOrDefault(false)
    }

    private fun pauseAndDrainRx() {
        val rec = audioRecord ?: return
        runCatching {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
            val drain = ByteArray(4096)
            var rounds = 0
            while (rounds < 16 && rec.read(drain, 0, drain.size, AudioRecord.READ_NON_BLOCKING) > 0) {
                rounds++
            }
        }
    }

    private fun stopRx() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        audioRecordStereo = false
        activeRxCandidateIdxLoaded = -1
        activeRxLabel = "none"
    }

    private fun stopSession() {
        stopRx()
        runCatching { audioTrack?.pause() }
        runCatching { audioTrack?.flush() }
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
    }

    @SuppressLint("MissingPermission", "PrivateApi")
    private fun createTelephonyUplinkTrack(telephonyOut: AudioDeviceInfo?): AudioTrack? {
        val attrs = runCatching {
            val builder = AudioAttributes.Builder()
            val usageCallAssistant = AudioAttributes::class.java.getField("USAGE_CALL_ASSISTANT").getInt(null)
            AudioAttributes.Builder::class.java.getMethod("setSystemUsage", Int::class.javaPrimitiveType)
                .invoke(builder, usageCallAssistant)
            builder.setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        }.getOrElse {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }

        val format = AudioFormat.Builder()
            .setSampleRate(48000)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val minBuf = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(8192)

        val track = runCatching {
            val builder = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            builder.build()
        }.getOrNull() ?: return null

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return null
        }
        if (telephonyOut != null) {
            track.setPreferredDevice(telephonyOut)
        }
        return track
    }

    @SuppressLint("MissingPermission")
    private fun openRxCandidate(startIdx: Int): Pair<Int, String> {
        val safeStart = startIdx.coerceIn(0, rxCandidates.lastIndex)
        val existingRec = audioRecord
        if (existingRec != null && activeRxCandidateIdxLoaded == safeStart && existingRec.state == AudioRecord.STATE_INITIALIZED) {
            val restarted = runCatching {
                if (existingRec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    existingRec.startRecording()
                }
                existingRec.recordingState == AudioRecord.RECORDSTATE_RECORDING
            }.getOrDefault(false)
            if (restarted) {
                val drain = ByteArray(4096)
                var rounds = 0
                while (rounds < 8 && existingRec.read(drain, 0, drain.size, AudioRecord.READ_NON_BLOCKING) > 0) {
                    rounds++
                }
                return safeStart to activeRxLabel
            }
        }
        stopRx()
        val am = audioManager()
        val telephonyIn = am?.getDevices(AudioManager.GET_DEVICES_INPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY }

        for (i in safeStart until rxCandidates.size) {
            val cand = rxCandidates[i]
            val chMask = if (cand.stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
            val minBuf = AudioRecord.getMinBufferSize(cand.rateHz, chMask, AudioFormat.ENCODING_PCM_16BIT)
                .coerceAtLeast(if (cand.stereo || cand.rateHz >= 44100) 16384 else 6400)
            val rec = runCatching {
                val builder = AudioRecord.Builder()
                    .setAudioSource(cand.source)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(cand.rateHz)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(chMask)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    appContext?.let { builder.setContext(it) }
                }
                builder.build()
            }.getOrNull() ?: continue

            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                if (cand.preferTelephonyDevice && telephonyIn != null) {
                    rec.setPreferredDevice(telephonyIn)
                }
                val startErr = runCatching {
                    rec.startRecording()
                    null
                }.exceptionOrNull()
                if (startErr == null && rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val routed = runCatching { rec.routedDevice?.type ?: -1 }.getOrDefault(-1)
                    val mode = runCatching { am?.mode ?: -1 }.getOrDefault(-1)
                    audioRecord = rec
                    audioRecordStereo = cand.stereo
                    audioRecordRateHz = cand.rateHz
                    activeRxCandidateIdxLoaded = i
                    activeRxLabel = "${cand.label}(dev=${min(routed, 99)},mode=$mode)"
                    return i to activeRxLabel
                }
            }
            runCatching { rec.release() }
        }
        return -1 to "none"
    }

    @SuppressLint("MissingPermission")
    private fun runCliDiagnostics() {
        runCatching { Looper.prepareMainLooper() }
        appContext = resolveSystemContext()
        println("DIAG_CTX pkg=${appContext?.opPackageName} uid=${Process.myUid()}")
        println("DIAG_PROBE=" + probeCapabilities())
        val client = EdgeNeuralTtsClient()
        val t0 = System.currentTimeMillis()
        val sample = "Haan ji namaste! Dev Sir abhi busy hain, main unki assistant bol rahi hoon."
        val mp3 = client.synthesizeMp3(sample)
        val t1 = System.currentTimeMillis()
        val pcm = mp3?.let { AndroidAudioDecoder.decodeAudioBytesTo48kStereoPcm(it) }
        val t2 = System.currentTimeMillis()
        println("DIAG_EDGE mp3Bytes=${mp3?.size ?: -1} synthMs=${t1 - t0} lastErr=${client.lastError} pcm48kBytes=${pcm?.size ?: -1} decodeMs=${t2 - t1}")
        rxCandidates.forEachIndexed { idx, cand ->
            val chMask = if (cand.stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
            val minBuf = AudioRecord.getMinBufferSize(cand.rateHz, chMask, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(16384)
            var detail = ""
            val rec = runCatching {
                val b = AudioRecord.Builder()
                    .setAudioSource(cand.source)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(cand.rateHz)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(chMask)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) appContext?.let { b.setContext(it) }
                b.build()
            }.onFailure { detail = "buildErr=${it.javaClass.simpleName}:${it.message}" }.getOrNull()
            if (rec != null) {
                val err = runCatching { rec.startRecording(); null }.exceptionOrNull()
                detail = "state=${rec.state} recState=${rec.recordingState} err=${err?.message}"
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val buf = ByteArray(1280)
                    val rd = rec.read(buf, 0, buf.size)
                    detail += " read=$rd"
                }
                runCatching { rec.release() }
            }
            println("DIAG_RX idx=$idx label=${cand.label} $detail")
        }
    }

    private fun bytesToInt(b: ByteArray): Int =
        ((b[0].toInt() and 0xFF) shl 24) or
            ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or
            (b[3].toInt() and 0xFF)
}
