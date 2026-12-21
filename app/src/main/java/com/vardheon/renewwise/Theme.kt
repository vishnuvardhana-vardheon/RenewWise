package com.vardheon.renewwise

import androidx.compose.material3.MaterialTheme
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
}

private val Scheme = lightColorScheme(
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

@Composable
fun RenewWiseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}

/** Colour for a status. Null means the vehicle has no documents yet. */
fun Status?.color(): Color = when (this) {
    Status.EXPIRED -> Brand.Expired
    Status.DUE_SOON -> Brand.Soon
    Status.OK -> Brand.Valid
    null -> Brand.Muted
}
