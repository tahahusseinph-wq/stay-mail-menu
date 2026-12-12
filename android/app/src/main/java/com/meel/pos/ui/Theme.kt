package com.meel.pos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.meel.pos.R

// Palette from the menu website (style.css variables)
val Iv = Color(0xFFF7F1E6)      // main background
val Iv2 = Color(0xFFEFE5D3)     // inset surfaces
val Gold = Color(0xFFB68A4A)
val Gold2 = Color(0xFFD8B77C)
val Ink = Color(0xFF2B2118)
val Mute = Color(0xFF8A7865)
val Wood = Color(0xFF5A3A22)

// Shadows used by the neumorphic surfaces
val ShadowDark = Color(0xFFC4B296)
val ShadowLight = Color(0xFFFFFFFF)

val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_bold, FontWeight.Bold),
)
val ElMessiri = FontFamily(Font(R.font.el_messiri_bold, FontWeight.Bold))
val ArefRuqaa = FontFamily(Font(R.font.aref_ruqaa_bold, FontWeight.Bold))

private val base = Typography()
private val typography = Typography(
    bodyLarge = base.bodyLarge.copy(fontFamily = Tajawal),
    bodyMedium = base.bodyMedium.copy(fontFamily = Tajawal),
    bodySmall = base.bodySmall.copy(fontFamily = Tajawal),
    labelLarge = base.labelLarge.copy(fontFamily = Tajawal, fontWeight = FontWeight.Bold),
    labelMedium = base.labelMedium.copy(fontFamily = Tajawal),
    labelSmall = base.labelSmall.copy(fontFamily = Tajawal),
    titleLarge = base.titleLarge.copy(fontFamily = ElMessiri),
    titleMedium = base.titleMedium.copy(fontFamily = ElMessiri),
    titleSmall = base.titleSmall.copy(fontFamily = ElMessiri),
    headlineSmall = base.headlineSmall.copy(fontFamily = ElMessiri),
)

@Composable
fun MeelTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = Gold,
        onPrimary = Color.White,
        secondary = Wood,
        onSecondary = Color.White,
        background = Iv,
        onBackground = Ink,
        surface = Iv,
        onSurface = Ink,
        surfaceVariant = Iv2,
        onSurfaceVariant = Mute,
        outline = Gold2,
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
