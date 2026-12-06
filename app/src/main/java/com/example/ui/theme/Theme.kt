package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SpatialDarkColorScheme =
    darkColorScheme(
        primary = ElectricCyan,
        onPrimary = ObsidianVoid,
        primaryContainer = ElectricCyanDim,
        onPrimaryContainer = ChalkWhite,
        secondary = CoralVermilion,
        onSecondary = ObsidianVoid,
        tertiary = SolarAmber,
        onTertiary = ObsidianVoid,
        background = ObsidianVoid,
        onBackground = ChalkWhite,
        surface = StudioSurface,
        onSurface = ChalkWhite,
        surfaceVariant = StudioSurfaceElevated,
        onSurfaceVariant = MutedSlate,
        outline = StudioBorder,
        error = ErrorCrimson,
        onError = ObsidianVoid,
    )

private val SpatialShapes =
    Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
    )

@Composable
fun SpatialBrushTheme(content: @Composable () -> Unit) {
  MaterialTheme(
      colorScheme = SpatialDarkColorScheme,
      typography = SpatialTypography,
      shapes = SpatialShapes,
      content = content,
  )
}
