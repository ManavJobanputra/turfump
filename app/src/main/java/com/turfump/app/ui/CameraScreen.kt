package com.turfump.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState

/** What a camera phone shows while it watches: preview, its role, and that it is seeing the ball. */
@Composable
fun CameraScreen(session: MatchSession, s: SessionState) {
    LockLandscape()
    val owner = LocalLifecycleOwner.current
    val preview = rememberPreviewView()
    LaunchedEffect(Unit) { session.startCamera(owner, preview) }
    Box(Modifier.fillMaxSize()) {
        PreviewBox(preview, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.TopStart).background(Color(0x99000000)).padding(8.dp)) {
            Text(s.myRole?.label ?: "", color = Color.White, style = MaterialTheme.typography.titleSmall)
            Text("${s.detectorName} · %.0f ball sightings/s".format(s.detectionsPerSecond), color = Color.White)
            s.syncUncertaintyUs?.let { Text("Clock sync ±$it µs", color = Color.White) }
            s.score?.let { Text("${it.current.runs}/${it.current.wickets} (${it.current.overs}) · ${it.banner}", color = Color.White) }
        }
    }
}
