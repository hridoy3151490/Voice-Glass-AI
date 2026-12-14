package com.voiceglass.app.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.voiceglass.app.core.model.ThemePreference

@Immutable
data class GlassPreferences(
    val transparency: Float = 0.35f,
    val reducedMotion: Boolean = false,
    val reducedTransparency: Boolean = false,
    val isDark: Boolean = false
)

val LocalGlassPreferences = staticCompositionLocalOf { GlassPreferences() }

private val LightColorScheme = lightColorScheme(
    primary = GlassAccentTeal,
    secondary = GlassAccentMint,
    tertiary = GlassAccentEmerald,
    error = GlassAccentCoral,
    background = LightBgBottom,
    surface = LightBgTop,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    onBackground = LightTextPrimary,
    onSurface = LightTextPrimary,
    onSurfaceVariant = LightTextSecondary
)

private val DarkColorScheme = darkColorScheme(
    primary = GlassAccentTeal,
    secondary = GlassAccentMint,
    tertiary = GlassAccentEmerald,
    error = GlassAccentCoral,
    background = DarkBgBottom,
    surface = DarkBgTop,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    onBackground = DarkTextPrimary,
    onSurface = DarkTextPrimary,
    onSurfaceVariant = DarkTextSecondary
)

fun isSystemReduceMotionEnabled(context: Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
    return scale == 0f
}

@Composable
fun VoiceGlassTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    glassTransparency: Float = 0.35f,
    reducedMotion: Boolean = false,
    reducedTransparency: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    val context = LocalContext.current
    val effectiveReducedMotion = reducedMotion || isSystemReduceMotionEnabled(context)

    CompositionLocalProvider(
        LocalGlassPreferences provides GlassPreferences(
            transparency = glassTransparency,
            reducedMotion = effectiveReducedMotion,
            reducedTransparency = reducedTransparency,
            isDark = useDark
        )
    ) {
        MaterialTheme(
            colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
            typography = VoiceGlassTypography,
            content = content
        )
    }
}
