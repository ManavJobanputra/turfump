package com.turfump.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.turfump.app.session.Screen
import com.turfump.app.ui.CalibrationScreen
import com.turfump.app.ui.CameraScreen
import com.turfump.app.ui.DrsScreen
import com.turfump.app.ui.HomeScreen
import com.turfump.app.ui.LobbyScreen
import com.turfump.app.ui.RulesScreen
import com.turfump.app.ui.ScoreboardScreen
import com.turfump.app.ui.TurfUmpTheme

class MainActivity : ComponentActivity() {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        val session = (application as TurfUmpApp).session
        setContent {
            TurfUmpTheme {
                val s by session.state.collectAsState()
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(s.message) {
                    val m = s.message ?: return@LaunchedEffect
                    if (!m.startsWith("Demo")) { snack.showSnackbar(m); session.clearMessage() }
                }
                BackHandler(enabled = s.screen != Screen.HOME) { /* keep the match running; leave with the home button */ }
                Scaffold(snackbarHost = { SnackbarHost(snack) }) { pad ->
                    Surface(Modifier.fillMaxSize().padding(pad)) {
                        when (s.screen) {
                            Screen.HOME -> HomeScreen(session)
                            Screen.LOBBY -> LobbyScreen(session, s)
                            Screen.RULES -> RulesScreen(session, s)
                            Screen.CALIBRATE -> CalibrationScreen(session, s)
                            Screen.CAMERA -> CameraScreen(session, s)
                            Screen.SCOREBOARD -> ScoreboardScreen(session, s)
                            Screen.DRS -> DrsScreen(session, s)
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) (application as TurfUmpApp).session.stop()
        super.onDestroy()
    }
}
