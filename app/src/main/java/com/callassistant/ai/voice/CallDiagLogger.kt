package com.callassistant.ai.voice

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent lightweight ring log (`files/last_call_diag.log`) alongside `Log.i`
 * so TX/RX audio & TTS telemetry never gets lost when system logcat rolls over.
 */
object CallDiagLogger {
    private val lock = Any()
    @Volatile
    private var logFile: File? = null

    fun init(context: Context) {
        logFile = File(context.applicationContext.filesDir, "last_call_diag.log")
    }

    fun log(tag: String, message: String) {
        Log.i(tag, message)
        val file = logFile ?: return
        val ts = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        synchronized(lock) {
            runCatching {
                if (file.exists() && file.length() > 48 * 1024) {
                    val tail = file.readLines().takeLast(120).joinToString("\n")
                    file.writeText(if (tail.isEmpty()) "" else "$tail\n")
                }
                file.appendText("$ts $tag: $message\n")
            }
        }
    }
}
