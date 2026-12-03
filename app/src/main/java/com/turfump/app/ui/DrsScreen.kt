package com.turfump.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState

/**
 * The DRS phone records high-speed video in a rolling buffer and only analyses a clip on review.
 * The live preview is not available in high-speed mode, so it shows status instead.
 */
@Composable
fun DrsScreen(session: MatchSession, s: SessionState) {
    LockLandscape()
    var recording by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { recording = session.startDrs() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("DRS phone", style = MaterialTheme.typography.headlineSmall)
        Text(if (recording) "Recording high-speed video, keeping the last 30 seconds." else "Not recording")
        Text("Keep this phone behind the bowler, raised, out of the hitting arc.")
        s.lastVerdict?.let { Text("Last call: ${it.reason}") }
        s.syncUncertaintyUs?.let { Text("Clock sync ±$it µs") }
    }
}
