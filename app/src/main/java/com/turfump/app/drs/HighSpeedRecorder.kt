package com.turfump.app.drs

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Range
import android.util.Size
import android.view.Surface
import java.io.File

/** One finished high-speed segment and the elapsed-realtime span it covers. */
data class Segment(val file: File, val startNanos: Long, val endNanos: Long, val fps: Int)

/**
 * The DRS phone's rolling recorder. In constrained high-speed mode Android sends frames straight
 * to the encoder, so nothing is analysed live: video is written in short segments, the last few
 * are kept, and a clip is analysed only when someone asks for a review.
 */
class HighSpeedRecorder(
    private val context: Context,
    private val segmentMs: Long = 10_000,
    private val keepSegments: Int = 3,
) {
    private val thread = HandlerThread("drs").apply { start() }
    private val handler = Handler(thread.looper)
    private val manager = context.getSystemService(CameraManager::class.java)
    private var device: CameraDevice? = null
    private var session: CameraConstrainedHighSpeedCaptureSession? = null
    private var recorder: MediaRecorder? = null
    private var current: Pair<File, Long>? = null
    private val segments = ArrayDeque<Segment>()
    @Volatile private var running = false

    var fps: Int = 0
        private set
    private var size: Size = Size(1280, 720)
    private var cameraId: String = ""

    /** Picks the back camera's best high-speed mode (240 then 120 fps). False if the phone has none. */
    fun configure(): Boolean {
        for (id in manager.cameraIdList) {
            val ch = manager.getCameraCharacteristics(id)
            if (ch.get(CameraCharacteristics.LENS_FACING) != CameraMetadata.LENS_FACING_BACK) continue
            val caps = ch.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: continue
            if (CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO !in caps) continue
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: continue
            val options = map.highSpeedVideoSizes.flatMap { s -> map.getHighSpeedVideoFpsRangesFor(s).filter { it.lower == it.upper }.map { s to it.upper } }
            val best = options.filter { it.second <= 240 }.sortedWith(compareByDescending<Pair<Size, Int>> { it.second }.thenByDescending { it.first.width }).firstOrNull() ?: continue
            cameraId = id
            size = best.first
            fps = best.second
            return true
        }
        return false
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (fps == 0 && !configure()) error("no high-speed video on this phone")
        running = true
        manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) { device = camera; startSegment() }
            override fun onDisconnected(camera: CameraDevice) { camera.close(); running = false }
            override fun onError(camera: CameraDevice, error: Int) { camera.close(); running = false }
        }, handler)
    }

    private fun newRecorder(file: File): MediaRecorder =
        (if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setVideoSize(size.width, size.height)
            setVideoFrameRate(fps)
            setCaptureRate(fps.toDouble())
            setVideoEncodingBitRate(size.width * size.height * fps / 8)
            setOutputFile(file)
            prepare()
        }

    private fun startSegment() {
        val cam = device ?: return
        val file = File(context.cacheDir, "drs_${System.currentTimeMillis()}.mp4")
        val rec = newRecorder(file)
        recorder = rec
        val surface: Surface = rec.surface
        @Suppress("DEPRECATION")
        cam.createConstrainedHighSpeedCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                val hs = s as CameraConstrainedHighSpeedCaptureSession
                session = hs
                val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                    addTarget(surface)
                    set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
                    set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ)
                }.build()
                hs.setRepeatingBurst(hs.createHighSpeedRequestList(req), null, handler)
                rec.start()
                current = file to SystemClock.elapsedRealtimeNanos()
                handler.postDelayed({ rotate() }, segmentMs)
            }

            override fun onConfigureFailed(s: CameraCaptureSession) { running = false }
        }, handler)
    }

    private fun rotate() {
        finishSegment()
        if (running) startSegment()
    }

    private fun finishSegment() {
        val (file, start) = current ?: return
        runCatching { session?.stopRepeating(); session?.close() }
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null
        session = null
        current = null
        synchronized(segments) {
            segments.addLast(Segment(file, start, SystemClock.elapsedRealtimeNanos(), fps))
            while (segments.size > keepSegments) segments.removeFirst().file.delete()
        }
    }

    /** Finished segments overlapping [from, to] on the local clock; closes the live one first. */
    fun segmentsFor(fromNanos: Long, toNanos: Long): List<Segment> {
        if (current?.second?.let { it < toNanos } == true) handler.post { rotate() }
        Thread.sleep(300)
        return synchronized(segments) { segments.filter { it.endNanos >= fromNanos && it.startNanos <= toNanos } }
    }

    fun stop() {
        running = false
        handler.post {
            finishSegment()
            device?.close()
            device = null
        }
    }
}
