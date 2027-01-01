package com.myenglishcoach.ai.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.math.abs

interface Recorder {
    /** Enregistre jusqu'à [stop] ou [maxSeconds]. Renvoie false si le micro n'a rien capté. */
    suspend fun record(file: File, maxSeconds: Int = 20, onLevel: (Float) -> Unit): Boolean
    fun stop()
    suspend fun play(file: File)
}

/** WAV PCM 16 kHz mono : le format attendu par le moteur phonétique. */
class WavRecorder : Recorder {
    @Volatile private var stopRequested = false

    override fun stop() {
        stopRequested = true
    }

    @SuppressLint("MissingPermission") // L'écran demande la permission avant d'appeler.
    override suspend fun record(file: File, maxSeconds: Int, onLevel: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        stopRequested = false
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return@withContext false
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext false
        }
        val pcm = ByteArrayOutputStream()
        val chunk = ShortArray(RATE / 10)
        var peak = 0
        try {
            recorder.startRecording()
            while (currentCoroutineContext().isActive && !stopRequested && pcm.size() < RATE * 2 * maxSeconds) {
                val n = recorder.read(chunk, 0, chunk.size)
                if (n <= 0) break
                val bytes = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                var loudest = 0
                for (i in 0 until n) {
                    bytes.putShort(chunk[i])
                    loudest = maxOf(loudest, abs(chunk[i].toInt()))
                }
                pcm.write(bytes.array())
                peak = maxOf(peak, loudest)
                onLevel((loudest / 12000f).coerceIn(0f, 1f))
            }
        } finally {
            withContext(NonCancellable) {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }
        if (peak < SILENCE_PEAK) return@withContext false
        file.writeBytes(wav(pcm.toByteArray()))
        true
    }

    override suspend fun play(file: File) = suspendCancellableCoroutine { cont ->
        val player = MediaPlayer()
        fun done() {
            runCatching { player.release() }
            if (cont.isActive) cont.resume(Unit)
        }
        cont.invokeOnCancellation { runCatching { player.release() } }
        player.setOnCompletionListener { done() }
        player.setOnErrorListener { _, _, _ -> done(); true }
        try {
            player.setDataSource(file.path)
            player.prepare()
            player.start()
        } catch (e: Exception) {
            done()
        }
    }

    companion object {
        const val RATE = 16000
        private const val SILENCE_PEAK = 500

        internal fun wav(pcm: ByteArray): ByteArray {
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVE".toByteArray())
            header.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            header.putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            header.put("data".toByteArray()).putInt(pcm.size)
            return header.array() + pcm
        }
    }
}
