package com.voiceglass.app.ui.glass

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voiceglass.app.core.model.VoiceUiState
import com.voiceglass.app.ui.theme.GlassAccentAmber
import com.voiceglass.app.ui.theme.GlassAccentCoral
import com.voiceglass.app.ui.theme.GlassAccentEmerald
import com.voiceglass.app.ui.theme.GlassAccentTeal
import com.voiceglass.app.ui.theme.LocalGlassPreferences
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Floating Liquid Glass voice button/capsule positioned just above Gboard:
 * - Idle: 58dp frosted glass orb (>=48dp touch target)
 * - Listening: expanded glass capsule with live waveform + interim transcript preview
 * - Processing / Done / Error: distinct tinted glass states
 * - Unified gesture arena: Tap = start/stop, Long-press = push-to-talk,
 *   Swipe = cancel while listening, Drag = reposition while idle.
 */
@Composable
fun FloatingVoiceOverlay(
    uiState: VoiceUiState,
    onTap: () -> Unit,
    onLongPressStart: () -> Unit,
    onLongPressRelease: () -> Unit,
    onSwipeCancel: () -> Unit,
    onDragDelta: (Int, Int) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = LocalGlassPreferences.current
    val haptics = LocalHapticFeedback.current
    val swipeCancelThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }

    val currentUiState by rememberUpdatedState(uiState)
    val tapCallback by rememberUpdatedState(onTap)
    val longPressStartCallback by rememberUpdatedState(onLongPressStart)
    val longPressReleaseCallback by rememberUpdatedState(onLongPressRelease)
    val swipeCancelCallback by rememberUpdatedState(onSwipeCancel)
    val dragDeltaCallback by rememberUpdatedState(onDragDelta)
    val dragEndCallback by rememberUpdatedState(onDragEnd)

    val accentTint: Color? = when (uiState) {
        VoiceUiState.Idle -> null
        is VoiceUiState.Listening -> if (uiState.isReconnecting) GlassAccentAmber else GlassAccentTeal
        is VoiceUiState.Processing -> GlassAccentTeal
        is VoiceUiState.Done -> GlassAccentEmerald
        is VoiceUiState.Error -> GlassAccentCoral
    }

    val shape = if (uiState is VoiceUiState.Idle) CircleShape else RoundedCornerShape(30.dp)
    val contentColor = if (prefs.isDark) Color.White else Color(0xFF0F172A)

    val accessibilityStateDesc = when (uiState) {
        VoiceUiState.Idle -> "নিষ্ক্রিয়। শুরু করতে ট্যাপ করুন বা ধরে রাখুন।"
        is VoiceUiState.Listening -> if (uiState.interimText.isNotBlank()) {
            "শুনছে: ${uiState.interimText}"
        } else {
            "শুনছে। বন্ধ করতে ট্যাপ করুন, বাতিল করতে সোয়াইপ করুন।"
        }
        is VoiceUiState.Processing -> "প্রসেস হচ্ছে"
        is VoiceUiState.Done -> "লেখা যুক্ত হয়েছে"
        is VoiceUiState.Error -> uiState.messageBn
    }

    val animModifier = if (prefs.reducedMotion) {
        Modifier
    } else {
        Modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = 0.74f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    LiquidGlassSurface(
        shape = shape,
        tintAccent = accentTint,
        modifier = modifier
            .then(animModifier)
            .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
            .widthIn(max = 310.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "VoiceGlass ভয়েস ইনপুট বোতাম"
                stateDescription = accessibilityStateDesc
                liveRegion = LiveRegionMode.Polite
            }
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressMs = viewConfiguration.longPressTimeoutMillis

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val downTime = System.currentTimeMillis()
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragging = false
                    var longPressed = false
                    var cancelledBySwipe = false
                    val startedIdle = currentUiState is VoiceUiState.Idle

                    while (true) {
                        val event = if (!longPressed && !dragging && startedIdle) {
                            val remaining = longPressMs - (System.currentTimeMillis() - downTime)
                            if (remaining <= 0L) {
                                null
                            } else {
                                withTimeoutOrNull(remaining) {
                                    awaitPointerEvent(PointerEventPass.Main)
                                }
                            }
                        } else {
                            awaitPointerEvent(PointerEventPass.Main)
                        }

                        if (event == null) {
                            if (!longPressed && !dragging && startedIdle) {
                                longPressed = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                longPressStartCallback()
                            }
                            continue
                        }

                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null || !change.pressed) {
                            change?.consume()
                            break
                        }

                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y
                        val distance = hypot(totalDx, totalDy)

                        if (!longPressed && !dragging && startedIdle &&
                            distance <= touchSlop &&
                            System.currentTimeMillis() - downTime >= longPressMs
                        ) {
                            longPressed = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            longPressStartCallback()
                        }

                        if (!longPressed && distance > touchSlop) {
                            dragging = true
                            change.consume()
                            if (startedIdle) {
                                dragDeltaCallback(delta.x.roundToInt(), delta.y.roundToInt())
                            } else if (currentUiState is VoiceUiState.Listening &&
                                distance >= swipeCancelThresholdPx &&
                                !cancelledBySwipe
                            ) {
                                cancelledBySwipe = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                swipeCancelCallback()
                            }
                        } else if (longPressed && distance >= swipeCancelThresholdPx && !cancelledBySwipe) {
                            cancelledBySwipe = true
                            change.consume()
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            swipeCancelCallback()
                        }
                    }

                    if (!cancelledBySwipe) {
                        when {
                            longPressed -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                longPressReleaseCallback()
                            }
                            dragging && startedIdle -> {
                                dragEndCallback()
                            }
                            !dragging -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                tapCallback()
                            }
                        }
                    }
                }
            }
    ) {
        when (uiState) {
            VoiceUiState.Idle -> {
                Box(
                    modifier = Modifier.size(58.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassMicIcon(tint = contentColor, size = 26.dp)
                }
            }

            is VoiceUiState.Listening -> {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    WaveformVisualizer(
                        amplitude = uiState.amplitude,
                        barColor = if (uiState.isReconnecting) GlassAccentAmber else GlassAccentTeal
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = when {
                                uiState.isReconnecting -> "পুনঃসংযোগ হচ্ছে…"
                                uiState.interimText.isNotBlank() -> uiState.interimText
                                uiState.isPushToTalk -> "কথা বলুন (ছাড়লে থামবে)…"
                                else -> "শুনছে… (সোয়াইপ = বাতিল)"
                            },
                            color = contentColor,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier.size(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassStopIcon(tint = GlassAccentCoral, size = 18.dp)
                    }
                }
            }

            is VoiceUiState.Processing -> {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WaveformVisualizer(amplitude = 0.2f, barColor = GlassAccentTeal)
                    Text(
                        text = uiState.interimText.ifBlank { "প্রসেস হচ্ছে…" },
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            is VoiceUiState.Done -> {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassCheckIcon(tint = GlassAccentEmerald, size = 20.dp)
                    Text(
                        text = "যুক্ত হয়েছে",
                        color = contentColor,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            is VoiceUiState.Error -> {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = uiState.messageBn,
                        color = contentColor,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
