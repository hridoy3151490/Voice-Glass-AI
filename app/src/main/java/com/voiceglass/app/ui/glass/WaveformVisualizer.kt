package com.voiceglass.app.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.voiceglass.app.ui.theme.LocalGlassPreferences

@Composable
fun WaveformVisualizer(
    amplitude: Float,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val prefs = LocalGlassPreferences.current
    val multipliers = listOf(0.45f, 0.85f, 1.0f, 0.72f, 0.50f)

    Row(
        modifier = modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        multipliers.forEachIndexed { idx, weight ->
            val targetHeightFraction = if (prefs.reducedMotion) {
                0.35f + (weight * 0.35f)
            } else {
                (0.22f + amplitude * weight * 0.78f).coerceIn(0.20f, 1f)
            }
            val animatedFrac by animateFloatAsState(
                targetValue = targetHeightFraction,
                animationSpec = if (prefs.reducedMotion) {
                    snap()
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                },
                label = "waveBar$idx"
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height((22f * animatedFrac).dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}
