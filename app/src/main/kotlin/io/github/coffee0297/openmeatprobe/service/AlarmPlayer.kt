package io.github.coffee0297.openmeatprobe.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlin.math.PI
import kotlin.math.sin

/**
 * Vibrates and plays a generated two-tone beep (no bundled sound) on the alarm stream. Looping alarms repeat until [stop]; the others
 * play once. Vibration does not depend on the sound: it starts first, and when the tone cannot be played the phone's own alarm
 * ringtone takes over. The three steps are open so a test can make the audio path fail.
 */
open class AlarmPlayer(private val context: Context) {
    private var track: AudioTrack? = null
    private var ringtone: Ringtone? = null
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    }

    fun start(loop: Boolean) {
        stop()
        try { vibrate(loop) } catch (e: RuntimeException) { Log.w(TAG, "vibration failed", e) }
        try {
            playTone(loop)
        } catch (e: RuntimeException) {
            Log.w(TAG, "the tone could not be played, using the alarm ringtone", e)
            stopTrack()
            try { playRingtone(loop) } catch (e2: RuntimeException) { Log.w(TAG, "the alarm ringtone failed too", e2) }
        }
    }

    fun stop() {
        stopTrack()
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
    }

    private fun stopTrack() {
        track?.let { runCatching { it.stop() }; runCatching { it.release() } }
        track = null
    }

    protected open fun playTone(loop: Boolean) {
        val pcm = pattern()
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        track = t // from here stop() releases it, whatever fails below
        t.write(pcm, 0, pcm.size)
        if (loop) t.setLoopPoints(0, pcm.size, -1)
        t.play()
    }

    protected open fun playRingtone(loop: Boolean) {
        val r = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) ?: return
        r.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        if (Build.VERSION.SDK_INT >= 28) r.isLooping = loop
        ringtone = r
        r.play()
    }

    protected open fun vibrate(loop: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val timings = if (loop) longArrayOf(0, 400, 100, 400, 100, 400, 500) else longArrayOf(0, 200)
        @Suppress("DEPRECATION")
        v.vibrate(
            VibrationEffect.createWaveform(timings, if (loop) 0 else -1),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    /** 1.5 s: 880 Hz for 0.22 s, 1175 Hz for 0.22 s starting at 0.28 s, then silence. */
    private fun pattern(): ShortArray {
        val out = ShortArray((RATE * 1.5).toInt())
        fun tone(startS: Double, freq: Double) {
            val from = (startS * RATE).toInt(); val n = (0.22 * RATE).toInt()
            for (i in 0 until n) {
                val env = minOf(1.0, i / (0.02 * RATE), (n - i) / (0.02 * RATE))
                out[from + i] = (sin(2 * PI * freq * i / RATE) * env * 0.6 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        tone(0.0, 880.0); tone(0.28, 1175.0)
        return out
    }

    private companion object { const val RATE = 22050; const val TAG = "AlarmPlayer" }
}
