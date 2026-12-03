package com.turfump.app.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.turfump.core.geom.Intrinsics
import java.util.concurrent.Executors

/**
 * Binds the back camera for umpiring: 1080p analysis at 60 fps where supported, 50 Hz anti-banding
 * for Indian floodlights, and focus fixed at the hyperfocal distance so nets in front of the lens
 * don't pull focus. Each frame reaches [onFrame] with a timestamp on the elapsed-realtime clock.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraController(private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var timestampIsRealtime = true

    /** Intrinsics for the analysis stream, known once bound. */
    var intrinsics: Intrinsics? = null
        private set

    @SuppressLint("UnsafeOptInUsageError")
    fun bind(owner: LifecycleOwner, preview: PreviewView?, fps: Int = 60, onFrame: (YuvFrame) -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            provider = p
            val selector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1920, 1080), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
            val analysisBuilder = ImageAnalysis.Builder()
                .setResolutionSelector(selector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            Camera2Interop.Extender(analysisBuilder)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
            val analysis = analysisBuilder.build()
            analysis.setAnalyzer(executor) { image -> image.use { onFrame(copy(it)) } }

            val useCases = buildList {
                add(analysis)
                if (preview != null) add(Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider })
            }
            p.unbindAll()
            val camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, *useCases.toTypedArray())
            val info = Camera2CameraInfo.from(camera.cameraInfo)
            timestampIsRealtime = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
                CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
            val hyperfocal = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE) ?: 0f
            val focal = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val sensor = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val res = analysis.resolutionInfo?.resolution
            if (focal != null && sensor != null && res != null) {
                intrinsics = Intrinsics.fromPhysical(focal.toDouble(), sensor.width.toDouble(), sensor.height.toDouble(), res.width, res.height)
            }
            if (hyperfocal > 0f) {
                androidx.camera.camera2.interop.Camera2CameraControl.from(camera.cameraControl).captureRequestOptions =
                    androidx.camera.camera2.interop.CaptureRequestOptions.Builder()
                        .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                        .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, hyperfocal)
                        .build()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun copy(image: ImageProxy): YuvFrame {
        val (y, u, v) = image.planes
        fun bytes(p: ImageProxy.PlaneProxy): ByteArray {
            val b = p.buffer
            b.rewind()
            return ByteArray(b.remaining()).also { b.get(it) }
        }
        val ts = image.imageInfo.timestamp
        // Sensor timestamps are either elapsed-realtime based or monotonic (System.nanoTime) based.
        val realtime = if (timestampIsRealtime) ts else ts + (SystemClock.elapsedRealtimeNanos() - System.nanoTime())
        return YuvFrame(image.width, image.height, bytes(y), y.rowStride, bytes(u), bytes(v), u.rowStride, u.pixelStride, realtime)
    }

    fun unbind() {
        provider?.unbindAll()
    }

    fun shutdown() {
        unbind()
        executor.shutdown()
    }
}
