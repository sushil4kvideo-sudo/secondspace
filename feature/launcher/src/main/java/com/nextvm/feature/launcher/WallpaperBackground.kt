package com.nextvm.feature.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.nextvm.core.model.WallpaperPreset

/**
 * Full-bleed virtual smartphone wallpaper renderer.
 * Supports optional app-module drawable resources for photographic/artwork presets
 * and polished multi-stop gradients for all presets.
 */
@Composable
fun WallpaperBackground(
    preset: WallpaperPreset,
    wallpaperDrawables: Map<WallpaperPreset, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val drawableRes = wallpaperDrawables[preset]
    Box(modifier = modifier.fillMaxSize()) {
        if (drawableRes != null) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle dark scrim for guaranteed icon & label contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x55000000),
                                Color(0x22000000),
                                Color(0x66000000)
                            )
                        )
                    )
            )
        } else {
            val colors = wallpaperGradientColors(preset)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(colors = colors))
            )
            // Soft atmospheric radial glow for depth
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                wallpaperAccentGlow(preset).copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

fun wallpaperGradientColors(preset: WallpaperPreset): List<Color> = when (preset) {
    WallpaperPreset.AURORA -> listOf(Color(0xFF0B1026), Color(0xFF13294B), Color(0xFF0F3D5E), Color(0xFF1C1B3A))
    WallpaperPreset.HORIZON -> listOf(Color(0xFF141126), Color(0xFF2D1E3E), Color(0xFF5A314A), Color(0xFF1A1F33))
    WallpaperPreset.OCEAN_GLASS -> listOf(Color(0xFF071A2E), Color(0xFF0C3552), Color(0xFF13607E), Color(0xFF092338))
    WallpaperPreset.SUNSET_SILK -> listOf(Color(0xFF2A142C), Color(0xFF6B2A3E), Color(0xFFB34E46), Color(0xFF2E1A36))
    WallpaperPreset.OBSIDIAN -> listOf(Color(0xFF0E1014), Color(0xFF181C24), Color(0xFF202530), Color(0xFF0C0E12))
    WallpaperPreset.MINT_BREEZE -> listOf(Color(0xFF0D2624), Color(0xFF164742), Color(0xFF1F6A5F), Color(0xFF0F2B2A))
}

private fun wallpaperAccentGlow(preset: WallpaperPreset): Color = when (preset) {
    WallpaperPreset.AURORA -> Color(0xFF38BDF8)
    WallpaperPreset.HORIZON -> Color(0xFFF472B6)
    WallpaperPreset.OCEAN_GLASS -> Color(0xFF22D3EE)
    WallpaperPreset.SUNSET_SILK -> Color(0xFFFB923C)
    WallpaperPreset.OBSIDIAN -> Color(0xFF60A5FA)
    WallpaperPreset.MINT_BREEZE -> Color(0xFF34D399)
}
