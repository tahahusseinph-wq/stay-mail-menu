package com.meel.pos.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider

// Colours taken from the menu website
val Gold = Color(0xFFB68A4A)
val Iv = Color(0xFFF7F1E6)
val Ink = Color(0xFF2B2118)
val Mute = Color(0xFF8A7865)
val Wood = Color(0xFF5A3A22)

@Composable
fun MeelTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = Gold,
        onPrimary = Color.White,
        secondary = Wood,
        onSecondary = Color.White,
        background = Iv,
        onBackground = Ink,
        surface = Color.White,
        onSurface = Ink,
        surfaceVariant = Color(0xFFEFE5D3),
        onSurfaceVariant = Mute,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
