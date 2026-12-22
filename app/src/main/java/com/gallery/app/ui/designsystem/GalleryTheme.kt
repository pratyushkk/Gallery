package com.gallery.app.ui.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val OneUiDarkColorScheme = darkColorScheme(
    primary = GalleryColors.Primary,
    onPrimary = GalleryColors.OnPrimary,
    primaryContainer = GalleryColors.SurfaceContainerHigh,
    onPrimaryContainer = GalleryColors.OnSurface,
    secondary = GalleryColors.TextSecondary,
    onSecondary = GalleryColors.OnBackground,
    secondaryContainer = GalleryColors.SurfaceContainer,
    onSecondaryContainer = GalleryColors.OnSurface,
    background = GalleryColors.Background,
    onBackground = GalleryColors.OnBackground,
    surface = GalleryColors.Surface,
    onSurface = GalleryColors.OnSurface,
    surfaceVariant = GalleryColors.SurfaceContainer,
    onSurfaceVariant = GalleryColors.TextSecondary,
    outline = GalleryColors.Outline,
    outlineVariant = GalleryColors.OutlineVariant,
    surfaceContainerLowest = GalleryColors.Background,
    surfaceContainerLow = GalleryColors.SurfaceLevel1,
    surfaceContainer = GalleryColors.SurfaceContainer,
    surfaceContainerHigh = GalleryColors.SurfaceContainerHigh,
    surfaceContainerHighest = GalleryColors.SurfaceContainerHighest,
    error = GalleryColors.DestructiveRed,
    onError = GalleryColors.OnPrimary
)

private val OneUiLightColorScheme = lightColorScheme(
    primary = GalleryColors.Primary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EDFF),
    onPrimaryContainer = Color(0xFF0A1D3B),
    secondary = Color(0xFF5A5D66),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECEDF1),
    onSecondaryContainer = Color(0xFF1A1B20),
    background = Color(0xFFF6F7FA),
    onBackground = Color(0xFF111216),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111216),
    surfaceVariant = Color(0xFFECEDF1),
    onSurfaceVariant = Color(0xFF5A5D66),
    outline = Color(0xFFC8CBD4),
    outlineVariant = Color(0xFFE0E2E8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F7FA),
    surfaceContainer = Color(0xFFEEF0F4),
    surfaceContainerHigh = Color(0xFFE6E8EE),
    surfaceContainerHighest = Color(0xFFDDE0E8),
    error = GalleryColors.DestructiveRed,
    onError = Color.White
)

@Composable
fun GalleryTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) OneUiDarkColorScheme else OneUiLightColorScheme
    CompositionLocalProvider(
        LocalGalleryColors provides GalleryColors,
        LocalGalleryDimensions provides GalleryDimensions,
        LocalGalleryTypography provides GalleryTypography,
        LocalGalleryShapes provides GalleryShapes
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
