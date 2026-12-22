package io.github.coffee0297.openmeatprobe.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.sin

/**
 * Plays a generated two-tone beep (no bundled sound) on the alarm stream and vibrates.
 * Looping alarms repeat until [stop]; the others play once.
 */
class AlarmPlayer(private val context: Context) {
    private var track: AudioTrack? = null
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    }

    /** A device that cannot play the sound must not stop the service from posting its notifications: the failure is swallowed. */
    fun start(loop: Boolean) {
        stop()
        try { play(loop) } catch (e: RuntimeException) { stop() }
    }

    private fun play(loop: Boolean) {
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
        t.write(pcm, 0, pcm.size)
        if (loop) t.setLoopPoints(0, pcm.size, -1)
        t.play()
        track = t
        vibrate(loop)
    }

    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
        vibrator?.cancel()
    }

    private fun vibrate(loop: Boolean) {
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

    private companion object { const val RATE = 22050 }
}
