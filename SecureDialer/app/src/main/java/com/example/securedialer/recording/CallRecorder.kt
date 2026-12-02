package com.example.securedialer.recording

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.example.securedialer.settings.RecordingSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One MediaRecorder session. On stock Android the call's far-end audio (VOICE_CALL) is reserved for
 * system apps, so sources are tried in order and the first one that starts wins; in practice that is
 * the microphone (the other person is only audible on speakerphone).
 */
class CallRecorder(context: Context) {

    private val ctx = context.applicationContext
    private val storage = RecordingStorage(ctx)

    private var recorder: MediaRecorder? = null
    private var output: RecordingOutput? = null

    val isRecording: Boolean get() = recorder != null

    /** Returns true if recording started. Never throws. */
    fun start(settings: RecordingSettings, number: String?): Boolean {
        if (recorder != null) return true
        val base = fileBase(number)
        for (source in SOURCES) {
            val out = storage.open(settings, base) ?: return false
            val r = newRecorder()
            try {
                r.setAudioSource(source)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioEncodingBitRate(64_000)
                r.setAudioSamplingRate(44_100)
                r.setOutputFile(out.fd.fileDescriptor)
                r.prepare()
                r.start()
                recorder = r
                output = out
                return true
            } catch (e: Exception) {
                runCatching { r.release() }
                out.abort() // try the next source with a fresh file
            }
        }
        return false
    }

    /** Stops and finalizes the file. A recording that is too short to be valid is discarded. */
    fun stop() {
        val r = recorder ?: return
        val out = output
        recorder = null
        output = null
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            false
        }
        runCatching { r.release() }
        if (ok) out?.finish() else out?.abort()
    }

    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(ctx)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

    // Digits only: the number never needs escaping and can't inject path characters.
    private fun fileBase(number: String?): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val digits = number.orEmpty().filter { it in '0'..'9' }.takeLast(15)
        return if (digits.isEmpty()) "Call_$stamp" else "Call_${stamp}_$digits"
    }

    private companion object {
        val SOURCES = intArrayOf(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC,
        )
    }
}
