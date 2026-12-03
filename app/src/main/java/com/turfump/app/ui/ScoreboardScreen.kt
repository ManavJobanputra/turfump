package com.turfump.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turfump.app.session.Demo
import com.turfump.app.session.MatchSession
import com.turfump.app.session.SessionState
import com.turfump.core.engine.Extras
import com.turfump.core.engine.Verdict
import com.turfump.core.engine.Wicket
import com.turfump.core.engine.WicketKind

/** Big score readable across the box, the call banner, reviews and the human override. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreboardScreen(session: MatchSession, s: SessionState) {
    var overriding by remember { mutableStateOf(false) }
    val score = s.score
    val verdict = s.lastVerdict
    val bannerColor = when {
        score == null -> MaterialTheme.colorScheme.surfaceVariant
        score.banner.startsWith("OUT") -> CallRed
        score.banner.startsWith("CHECK") || score.banner.startsWith("REVIEW") -> CallAmber
        else -> TurfGreen
    }
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(score?.current?.battingTeam ?: s.teamA, style = MaterialTheme.typography.titleLarge)
        Text(
            score?.let { "${it.current.runs}/${it.current.wickets}" } ?: "0/0",
            fontSize = 96.sp, fontWeight = FontWeight.Black,
        )
        Text("Overs ${score?.current?.overs ?: "0.0"} of ${s.rules.overs}", style = MaterialTheme.typography.titleMedium)
        score?.target?.let { t ->
            Text("Target $t · need ${t - score.current.runs}" + (score.requiredRate?.let { " · RRR %.1f".format(it) } ?: ""), style = MaterialTheme.typography.titleMedium)
        }
        Text(
            score?.banner ?: "READY",
            color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().background(bannerColor).padding(12.dp),
        )
        verdict?.let { v ->
            Text(v.reason, style = MaterialTheme.typography.bodyLarge)
            val sure = v.verdict.decisions.filter { it.given }.minOfOrNull { it.confidence }
            sure?.let { Text("Confidence ${(it * 100).toInt()}%", style = MaterialTheme.typography.labelLarge) }
        }
        if (s.commentary.isNotBlank()) Text("🎙 ${s.commentary}", style = MaterialTheme.typography.bodyLarge)
        score?.manualCalls?.takeIf { it.isNotEmpty() }?.let { Text("Manual today: " + it.joinToString(), color = MaterialTheme.colorScheme.error) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { session.review(s.teamA) }, enabled = verdict != null) { Text("Review · ${s.teamA}") }
            OutlinedButton(onClick = { session.review(s.teamB) }, enabled = verdict != null) { Text("Review · ${s.teamB}") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { session.ballDead() }) { Text("Ball dead") }
            OutlinedButton(onClick = { overriding = true }, enabled = verdict != null) { Text("Override") }
        }
        if (s.message?.startsWith("Demo") == true) {
            Text("Demo deliveries", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                Demo.Kind.entries.forEach { k -> OutlinedButton(onClick = { session.demoDelivery(k) }) { Text(k.label, maxLines = 1) } }
            }
        }
    }
    if (overriding && verdict != null) OverrideDialog(verdict.verdict, onDismiss = { overriding = false }) { v, reason ->
        session.override(v, reason)
        overriding = false
    }
}

/** A human can always correct the machine; the reason is kept on the scorecard. */
@Composable
private fun OverrideDialog(current: Verdict, onDismiss: () -> Unit, onConfirm: (Verdict, String) -> Unit) {
    var runs by remember { mutableStateOf(current.batRuns.toString()) }
    var reason by remember { mutableStateOf("") }
    var out by remember { mutableStateOf(current.wicket != null) }
    var wide by remember { mutableStateOf(current.extras.wides > 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Override this ball") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(runs, { runs = it }, label = { Text("Bat runs") }, singleLine = true)
                Row { TextButton(onClick = { out = !out }) { Text(if (out) "Out ✓" else "Out") }; TextButton(onClick = { wide = !wide }) { Text(if (wide) "Wide ✓" else "Wide") } }
                OutlinedTextField(reason, { reason = it }, label = { Text("Reason (shown on scorecard)") })
            }
        },
        confirmButton = {
            Button(enabled = reason.isNotBlank(), onClick = {
                val v = current.copy(
                    batRuns = if (wide) 0 else runs.toIntOrNull() ?: 0,
                    extras = if (wide) Extras(wides = 1) else Extras(),
                    wicket = if (out) current.wicket ?: Wicket(WicketKind.CAUGHT) else null,
                    legal = !wide, deadBall = false, needsReview = false,
                )
                onConfirm(v, reason)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
