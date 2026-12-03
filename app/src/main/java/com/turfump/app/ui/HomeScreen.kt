package com.turfump.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.turfump.app.session.MatchSession
import kotlinx.coroutines.launch

/** Create a match (this phone becomes the hub), join one by QR, or try the demo. */
@Composable
fun HomeScreen(session: MatchSession) {
    var teamA by remember { mutableStateOf("") }
    var teamB by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (scanning) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Point at the QR on the hub phone", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            QrScanner(onFound = { uri ->
                scanning = false
                scope.launch { session.join(uri) }
            }, modifier = Modifier.fillMaxWidth().weight(1f))
            OutlinedButton(onClick = { scanning = false }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("TurfUmp", style = MaterialTheme.typography.displaySmall)
        Text("AI umpire for box and underarm cricket", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(teamA, { teamA = it }, label = { Text("Batting first") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(teamB, { teamB = it }, label = { Text("Bowling first") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = { session.createMatch(teamA, teamB) }, modifier = Modifier.fillMaxWidth()) { Text("Create match on this phone") }
        OutlinedButton(onClick = { scanning = true }, modifier = Modifier.fillMaxWidth()) { Text("Join a match (scan QR)") }
        OutlinedButton(onClick = { session.startDemo() }, modifier = Modifier.fillMaxWidth()) { Text("Try demo (no turf needed)") }
    }
}
