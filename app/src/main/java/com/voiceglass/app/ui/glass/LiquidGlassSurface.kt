package com.voiceglass.app.ui.glass

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.voiceglass.app.ui.theme.GlassAccentMint
import com.voiceglass.app.ui.theme.GlassAccentTeal
import com.voiceglass.app.ui.theme.LocalGlassPreferences

/**
 * Liquid Glass container:
 * - Supports Clear (0f) <-> Tinted (1f) transparency slider
 * - Uses frosted translucent gradients, top-left specular rim highlight, and large rounded corners
 * - Automatically switches to a solid tinted fallback when reducedTransparency is enabled
 *   or hardware blur is unavailable (API < 31).
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    tintAccent: Color? = null,
    elevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val prefs = LocalGlassPreferences.current
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useSolidFallback = prefs.reducedTransparency || !blurSupported

    val targetAlpha = if (useSolidFallback) {
        0.92f
    } else {
        // Clear = 0.32, Tinted = 0.84
        0.32f + (prefs.transparency * 0.52f)
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (prefs.reducedMotion) snap() else spring(stiffness = 380f),
        label = "glassAlpha"
    )

    val baseColor = if (prefs.isDark) Color(0xFF0F1D32) else Color(0xFFF6FAFF)
    val accentMix = tintAccent ?: if (prefs.isDark) GlassAccentTeal else Color(0xFFDBEAFE)
    val accentWeight = if (tintAccent != null) {
        0.18f + prefs.transparency * 0.22f
    } else {
        prefs.transparency * 0.16f
    }

    val blendedStart = lerpColor(baseColor, accentMix, accentWeight).copy(alpha = animatedAlpha)
    val blendedEnd = lerpColor(baseColor, accentMix, accentWeight * 0.6f)
        .copy(alpha = (animatedAlpha * 0.86f).coerceIn(0.25f, 0.96f))

    val rimTop = if (prefs.isDark) {
        Color.White.copy(alpha = if (useSolidFallback) 0.24f else 0.42f)
    } else {
        Color.White.copy(alpha = if (useSolidFallback) 0.72f else 0.88f)
    }
    val rimBottom = if (prefs.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color(0xFF93C5FD).copy(alpha = 0.28f)
    }

    val innerSheen = if (prefs.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.32f)
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (useSolidFallback) 4.dp else elevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.20f)
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(blendedStart, blendedEnd),
                    start = Offset.Zero,
                    end = Offset(600f, 600f)
                )
            )
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(innerSheen, Color.Transparent),
                    startY = 0f,
                    endY = 180f
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.linearGradient(
                    colors = listOf(rimTop, rimBottom),
                    start = Offset.Zero,
                    end = Offset(500f, 500f)
                ),
                shape = shape
            ),
        content = content
    )
}

/**
 * Ambient soft-focus backdrop behind in-app screens so the Liquid Glass cards
 * visibly refract color and respond to the Clear <-> Tinted slider.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val prefs = LocalGlassPreferences.current
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val bgTop = if (prefs.isDark) Color(0xFF06101E) else Color(0xFFE7F2FF)
    val bgBottom = if (prefs.isDark) Color(0xFF0B172A) else Color(0xFFF4F9FB)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
    ) {
        if (!prefs.reducedTransparency) {
            val orbModifier = if (blurSupported) Modifier.fillMaxSize().blur(46.dp) else Modifier.fillMaxSize()
            Canvas(modifier = orbModifier) {
                val orbAlpha = if (prefs.isDark) 0.28f else 0.34f
                drawCircle(
                    color = GlassAccentTeal.copy(alpha = orbAlpha),
                    radius = size.width * 0.44f,
                    center = Offset(size.width * 0.18f, size.height * 0.16f)
                )
                drawCircle(
                    color = GlassAccentMint.copy(alpha = orbAlpha * 0.85f),
                    radius = size.width * 0.38f,
                    center = Offset(size.width * 0.85f, size.height * 0.42f)
                )
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = orbAlpha * 0.75f),
                    radius = size.width * 0.42f,
                    center = Offset(size.width * 0.35f, size.height * 0.84f)
                )
            }
        }
        content()
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}
