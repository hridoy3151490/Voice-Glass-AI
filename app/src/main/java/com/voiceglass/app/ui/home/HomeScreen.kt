package com.voiceglass.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceglass.app.core.model.VoiceUiState
import com.voiceglass.app.ui.glass.FloatingVoiceOverlay
import com.voiceglass.app.ui.glass.LiquidGlassSurface
import com.voiceglass.app.ui.theme.GlassAccentCoral
import com.voiceglass.app.ui.theme.GlassAccentEmerald
import com.voiceglass.app.ui.theme.GlassAccentTeal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    hasMicPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    onRequestMicPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onReopenOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val testBoxText by viewModel.testBoxText.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshApiKeyStatus()
    }

    val allReady = hasApiKey && hasMicPermission && isAccessibilityEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "VoiceGlass",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            OutlinedButton(
                onClick = onReopenOnboarding,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("সেটআপ গাইড")
            }
        }

        LiquidGlassSurface(
            tintAccent = if (allReady) GlassAccentEmerald else GlassAccentTeal,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (allReady) "সব প্রস্তুত ✓ Gboard-এর সাথে ব্যবহারযোগ্য" else "প্রস্তুতি স্ট্যাটাস",
                    style = MaterialTheme.typography.titleMedium
                )
                Text("API কী: ${if (hasApiKey) "সংরক্ষিত (Keystore এনক্রিপ্টেড)" else "দেওয়া হয়নি"}")
                Text("মাইক্রোফোন অনুমতি: ${if (hasMicPermission) "সক্রিয়" else "প্রয়োজন"}")
                Text("ফ্লোটিং ওভারলে (Accessibility): ${if (isAccessibilityEnabled) "সক্রিয়" else "বন্ধ"}")
                Text("ভাষা: ${settings.language.labelBn} • মোড: ${settings.mode.labelBn}")

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasApiKey) {
                        Button(
                            onClick = onNavigateToSettings,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("API কী দিন") }
                    }
                    if (!hasMicPermission) {
                        OutlinedButton(
                            onClick = onRequestMicPermission,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("মাইক অনুমতি") }
                    }
                    if (!isAccessibilityEnabled) {
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Accessibility চালু") }
                    }
                }
            }
        }

        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("ইন-অ্যাপ টেস্ট টেক্সট বক্স", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = testBoxText,
                    onValueChange = viewModel::onTestBoxChange,
                    placeholder = { Text("এখানে বাংলা বা মিশ্র বাংলা-ইংরেজি ডিক্টেশন টেস্ট করুন…") },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )

                val interim = when (val s = voiceState) {
                    is VoiceUiState.Listening -> s.interimText
                    is VoiceUiState.Processing -> s.interimText
                    else -> ""
                }
                if (interim.isNotBlank()) {
                    Text(
                        text = "প্রিভিউ: $interim",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (voiceState is VoiceUiState.Error) {
                    Text(
                        text = (voiceState as VoiceUiState.Error).messageBn,
                        color = GlassAccentCoral
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Interactive Liquid Glass mic pill right inside Home to test tap / long-press PTT / swipe cancel!
                    Box {
                        FloatingVoiceOverlay(
                            uiState = voiceState,
                            onTap = {
                                if (!hasMicPermission) onRequestMicPermission() else viewModel.toggleInAppMic()
                            },
                            onLongPressStart = {
                                if (!hasMicPermission) onRequestMicPermission() else viewModel.startPushToTalk()
                            },
                            onLongPressRelease = { viewModel.stopListening() },
                            onSwipeCancel = { viewModel.cancelListening() },
                            onDragDelta = { _, _ -> },
                            onDragEnd = {}
                        )
                    }

                    OutlinedButton(
                        onClick = viewModel::clearTestBox,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("মুছুন")
                    }
                }

                Text(
                    text = "টিপস: ট্যাপ = শুরু/বন্ধ, ধরে রাখলে = পুশ-টু-টক, চলার সময় সোয়াইপ = বাতিল।",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
