package com.turfump.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val TurfGreen = Color(0xFF1B7F3A)
val CallRed = Color(0xFFD32F2F)
val CallAmber = Color(0xFFF9A825)

@Composable
fun TurfUmpTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF6FD08C), secondary = CallAmber, error = Color(0xFFFF8A80))
    } else {
        lightColorScheme(primary = TurfGreen, secondary = CallAmber, error = CallRed)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
