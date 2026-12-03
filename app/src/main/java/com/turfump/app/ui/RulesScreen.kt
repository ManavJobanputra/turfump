package com.turfump.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState
import com.turfump.core.rules.Presets
import kotlinx.coroutines.launch

/** Roles, box measurements and the house-rule card both captains approve before the toss. */
@Composable
fun RulesScreen(session: MatchSession, s: SessionState) {
    var text by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf("mumbai_box") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (s.ruleCard.isEmpty()) session.usePreset(preset) }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Roles", style = MaterialTheme.typography.titleMedium)
        s.roles.forEach { (id, role) ->
            val name = s.devices.firstOrNull { it.deviceId == id }?.model ?: id
            Text("• ${role.label}: $name")
        }
        s.reducedModeNote?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Text("Box measurements (m)", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Pitch", s.box.pitchLengthM, Modifier.weight(1f)) { session.updateBox(s.box.copy(pitchLengthM = it)) }
            NumberField("Wide line", s.box.wideHalfWidthM, Modifier.weight(1f)) { session.updateBox(s.box.copy(wideHalfWidthM = it)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Half width", s.box.halfWidthM, Modifier.weight(1f)) { session.updateBox(s.box.copy(halfWidthM = it)) }
            NumberField("Underarm line", s.box.underarmLineM ?: 0.0, Modifier.weight(1f)) { session.updateBox(s.box.copy(underarmLineM = it.takeIf { v -> v > 0 })) }
        }

        Text("House rules", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (name in Presets.ALL.keys) FilterChip(selected = preset == name, onClick = { preset = name; session.usePreset(name) }, label = { Text(name.replace('_', ' ')) })
        }
        OutlinedTextField(
            text, { text = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Type or say your rules, e.g. \"one tip one hand out, net se catch not out, 5 over\"") },
        )
        OutlinedButton(enabled = text.isNotBlank() && !busy, onClick = { busy = true; scope.launch { session.parseRules(text, preset); busy = false } }) {
            Text(if (busy) "Reading rules…" else "Apply to rule card")
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Rule card" + if (s.ruleSource.isNotEmpty()) " (${s.ruleSource})" else "", style = MaterialTheme.typography.titleSmall)
                s.ruleCard.forEach { Text("• $it") }
                if (s.unrecognisedRules.isNotEmpty()) Text("Not understood: " + s.unrecognisedRules.joinToString("; "), color = MaterialTheme.colorScheme.error)
            }
        }
        for (team in listOf(s.teamA, s.teamB)) {
            val ok = team in s.captainsApproved
            Button(enabled = !ok, onClick = { session.approve(team) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (ok) "$team captain approved ✓" else "$team captain: approve rules")
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: Double, modifier: Modifier, onChange: (Double) -> Unit) {
    var t by remember(value) { mutableStateOf(if (value == 0.0) "" else value.toString()) }
    OutlinedTextField(
        t, { t = it; it.toDoubleOrNull()?.let(onChange) ?: if (it.isEmpty()) onChange(0.0) else Unit },
        label = { Text(label) }, modifier = modifier, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
