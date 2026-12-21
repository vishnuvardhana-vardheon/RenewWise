package com.vardheon.renewwise

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Brand {
    val Blue = Color(0xFF1565C0)
    val BlueDeep = Color(0xFF0B3D91)
    val BlueSoft = Color(0xFFE3EDFB)
    val Surface = Color(0xFFF3F6FB)
    val Valid = Color(0xFF2E7D32)
    val Soon = Color(0xFFE65100)
    val Expired = Color(0xFFC62828)
    val Muted = Color(0xFF5F6B7A)

    // Lighter versions of the status colours for dark backgrounds, so text keeps enough contrast.
    val ValidDark = Color(0xFF81C784)
    val SoonDark = Color(0xFFFFB74D)
    val ExpiredDark = Color(0xFFEF9A9A)
}

private val LightScheme = lightColorScheme(
    primary = Brand.Blue,
    onPrimary = Color.White,
    primaryContainer = Brand.BlueSoft,
    onPrimaryContainer = Brand.BlueDeep,
    secondary = Brand.Valid,
    tertiary = Brand.Soon,
    error = Brand.Expired,
    background = Brand.Surface,
    surface = Color.White,
    surfaceVariant = Color(0xFFE9EEF7),
    onSurfaceVariant = Brand.Muted,
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF0B2A5B),
    primaryContainer = Color(0xFF1F3A66),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Brand.ValidDark,
    tertiary = Brand.SoonDark,
    error = Brand.ExpiredDark,
    background = Color(0xFF0F141B),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF1A212B),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF2A3340),
    onSurfaceVariant = Color(0xFFA7B3C4),
    surfaceContainerHigh = Color(0xFF232C38),
    surfaceContainerHighest = Color(0xFF2A3340),
)

@Composable
fun RenewWiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme, content = content)
}

/** Colour for a status. Null means the vehicle has no documents yet. */
@Composable
fun Status?.color(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        Status.EXPIRED -> if (dark) Brand.ExpiredDark else Brand.Expired
        Status.DUE_SOON -> if (dark) Brand.SoonDark else Brand.Soon
        Status.OK -> if (dark) Brand.ValidDark else Brand.Valid
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
