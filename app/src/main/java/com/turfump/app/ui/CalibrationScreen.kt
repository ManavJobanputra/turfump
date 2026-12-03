package com.turfump.app.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState
import com.turfump.core.geom.FloorCorrespondence
import com.turfump.core.geom.Vec2

/** Locks camera phones to landscape so the preview matches the sensor's image axes. */
@Composable
fun LockLandscape() {
    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

/** Maps a tap on a FIT_CENTER preview to analysis-image pixels. */
fun viewToImage(tap: Offset, view: IntSize, imageW: Int, imageH: Int): Vec2? {
    if (view.width == 0 || view.height == 0) return null
    val scale = minOf(view.width.toFloat() / imageW, view.height.toFloat() / imageH)
    val ox = (view.width - imageW * scale) / 2
    val oy = (view.height - imageH * scale) / 2
    val x = (tap.x - ox) / scale
    val y = (tap.y - oy) / scale
    return if (x in 0f..imageW.toFloat() && y in 0f..imageH.toFloat()) Vec2(x.toDouble(), y.toDouble()) else null
}

/**
 * Tap each landmark the screen names (stump bases and crease ends). Landmarks not in view can be
 * skipped; four or more spread across the frame are needed. The solver turns them into the
 * camera's position in the box.
 */
@Composable
fun CalibrationScreen(session: MatchSession, s: SessionState) {
    LockLandscape()
    val owner = LocalLifecycleOwner.current
    val preview = rememberPreviewView()
    val landmarks = remember(s.box) { s.box.landmarks() }
    val taps = remember { mutableStateListOf<Pair<Int, Offset>>() }
    var index by remember { mutableStateOf(0) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(Unit) { session.startCamera(owner, preview) }

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { size = it }) {
            PreviewBox(preview, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().pointerInput(index) {
                detectTapGestures { p -> if (index < landmarks.size) { taps += index to p; index++ } }
            }) {
                taps.forEach { (_, p) -> drawCircle(Color.Yellow, 14f, p); drawCircle(Color.Black, 4f, p) }
            }
        }
        Column(Modifier.width(240.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.myRole?.label ?: "", style = MaterialTheme.typography.titleSmall)
            if (index < landmarks.size) {
                Text("Tap: " + landmarks[index].name.replace('_', ' '), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { index++ }) { Text("Not in view, skip") }
            } else {
                Text("All points done")
            }
            OutlinedButton(onClick = { taps.clear(); index = 0 }) { Text("Start over") }
            Button(enabled = taps.size >= 4, onClick = {
                val k = s.box.landmarks()
                val (w, h) = session.analysisSize() ?: (1920 to 1080)
                val pts = taps.mapNotNull { (i, p) -> viewToImage(p, size, w, h)?.let { FloorCorrespondence(k[i].world, it) } }
                if (!session.submitCalibration(pts)) { taps.clear(); index = 0 }
            }) { Text("Calibrate (${taps.size} points)") }
            s.calibrationErrorPx?.let { Text("Last fit: %.1f px".format(it)) }
            s.syncUncertaintyUs?.let { Text("Clock sync: ±$it µs") }
        }
    }
}
