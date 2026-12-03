package com.turfump.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState

/** Hub shows the QR and who has joined; joined phones wait for their role. */
@Composable
fun LobbyScreen(session: MatchSession, s: SessionState) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!s.isHub) {
            Text("Joined match ${s.matchCode}", style = MaterialTheme.typography.titleLarge)
            Text("Waiting for the hub to assign roles…")
            s.syncUncertaintyUs?.let { Text("Clock sync: ±$it µs") }
            return@Column
        }
        Text("Scan to join · ${s.matchCode}", style = MaterialTheme.typography.titleLarge)
        QrImage(s.joinUri, Modifier.size(260.dp))
        Text("${s.devices.size} phone(s) in. Six is ideal; three works in reduced mode.")
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(s.devices) { d ->
                ListItem(
                    headlineContent = { Text(d.model + if (d.deviceId == s.myDeviceId) " (this phone)" else "") },
                    supportingContent = { Text("%.0f fps detector · high-speed %s".format(d.benchmarkFps, if (d.highSpeedFps > 0) "${d.highSpeedFps} fps" else "no")) },
                )
            }
        }
        Button(onClick = { session.assignRoles() }, enabled = s.devices.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Assign roles") }
    }
}
