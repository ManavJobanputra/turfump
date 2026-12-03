package com.turfump.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.sqrt

/**
 * Finds sharp transients (bat on ball, ball on stumps) in short audio frames: energy jumping well
 * above a slowly tracked noise floor. Pure logic so it can be tested off-device.
 */
class OnsetDetector(
    private val sampleRate: Int = 48_000,
    private val ratio: Double = 6.0,
    private val minRms: Double = 0.02,
    private val refractoryMs: Int = 120,
) {
    private var floor = 0.005
    private var lastSpikeSample = Long.MIN_VALUE / 2
    private var samplesSeen = 0L

    /** Returns sample offsets (from the stream start) of onsets found in [pcm] (normalised -1..1). */
    fun process(pcm: FloatArray, hop: Int = 240): List<Pair<Long, Double>> {
        val spikes = ArrayList<Pair<Long, Double>>()
        var i = 0
        while (i + hop <= pcm.size) {
            var sum = 0.0
            for (k in i until i + hop) sum += pcm[k] * pcm[k]
            val rms = sqrt(sum / hop)
            val at = samplesSeen + i
            if (rms > minRms && rms > floor * ratio && at - lastSpikeSample > refractoryMs * sampleRate / 1000) {
                spikes += at to rms
                lastSpikeSample = at
            }
            floor = 0.995 * floor + 0.005 * rms
            i += hop
        }
        samplesSeen += pcm.size
        return spikes
    }
}

/** Reads the microphone and reports spike times on the local elapsed-realtime clock. */
class AudioSpikeListener(private val onSpike: (tNanos: Long, strength: Double) -> Unit) {
    private val rate = 48_000
    @Volatile private var running = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        running = true
        thread = Thread({
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
            val rec = AudioRecord(MediaRecorder.AudioSource.UNPROCESSED, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT, minBuf * 4)
            val buf = FloatArray(rate / 50) // 20 ms
            val detector = OnsetDetector(rate)
            rec.startRecording()
            var startNanos = -1L
            while (running) {
                val n = rec.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                if (n <= 0) continue
                // The last sample of this buffer was captured roughly now; anchor the stream to the clock once.
                if (startNanos < 0) startNanos = SystemClock.elapsedRealtimeNanos() - (n * 1_000_000_000L / rate)
                for ((sample, strength) in detector.process(buf.copyOf(n))) {
                    onSpike(startNanos + sample * 1_000_000_000L / rate, strength)
                }
            }
            rec.stop()
            rec.release()
        }, "audio-spikes").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
    }
}
