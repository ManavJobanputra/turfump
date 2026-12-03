package com.turfump.app.ui

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/** A PreviewView the session's camera controller draws into. */
@Composable
fun rememberPreviewView(): PreviewView {
    val context = LocalContext.current
    return remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
}

@Composable
fun PreviewBox(view: PreviewView, modifier: Modifier = Modifier) {
    AndroidView(factory = { view }, modifier = modifier)
}

/** Standalone preview + QR analyzer for the join screen. */
@Composable
fun QrScanner(onFound: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = rememberPreviewView()
    DisposableEffect(Unit) {
        val exec = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val p = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(exec, QrAnalyzer(onFound))
            p.unbindAll()
            p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { future.get().unbindAll() }
            exec.shutdown()
        }
    }
    PreviewBox(view, modifier)
}
