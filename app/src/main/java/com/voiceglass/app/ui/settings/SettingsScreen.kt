package com.voiceglass.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.ThemePreference
import com.voiceglass.app.core.model.TranscriptionMode
import com.voiceglass.app.core.security.VocabularyValidator
import com.voiceglass.app.ui.glass.LiquidGlassSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val apiKeyMasked by viewModel.apiKeyMasked.collectAsStateWithLifecycle()
    val vocabStatus by viewModel.vocabStatusMessage.collectAsStateWithLifecycle()

    var keyInput by remember { mutableStateOf("") }
    var vocabInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "সেটিংস",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() }
        )

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gemini API কী (Android Keystore এনক্রিপ্টেড)", style = MaterialTheme.typography.titleMedium)
                if (hasApiKey) {
                    Text("সংরক্ষিত কী: $apiKeyMasked", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("আপনার Gemini API কী লিখুন") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.saveApiKey(keyInput)
                            keyInput = ""
                        },
                        enabled = keyInput.isNotBlank(),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("সংরক্ষণ করুন") }
                    if (hasApiKey) {
                        OutlinedButton(
                            onClick = viewModel::clearApiKey,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("মুছুন") }
                    }
                }
            }
        }

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ভাষা", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeechLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { viewModel.setLanguage(lang) },
                            label = { Text(lang.labelBn) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ডিক্টেশন মোড", style = MaterialTheme.typography.titleMedium)
                TranscriptionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.mode == mode,
                        onClick = { viewModel.setMode(mode) },
                        label = { Text(mode.labelBn) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    Text(mode.descriptionBn, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "কাস্টম শব্দকোষ (${settings.customVocabulary.size} / ${VocabularyValidator.MAX_TERMS})",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = vocabInput,
                    onValueChange = { vocabInput = it },
                    label = { Text("নাম বা টেক শব্দ (কমা বা নতুন লাইনে)") },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                vocabStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.addVocabularyTerms(vocabInput)
                            vocabInput = ""
                        },
                        enabled = vocabInput.isNotBlank(),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("যোগ করুন") }
                    if (settings.customVocabulary.isNotEmpty()) {
                        OutlinedButton(
                            onClick = viewModel::clearVocabulary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("সব মুছুন") }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    settings.customVocabulary.take(30).forEach { term ->
                        AssistChip(
                            onClick = { viewModel.removeVocabularyTerm(term) },
                            label = { Text("$term ×") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Liquid Glass লুক ও অ্যাক্সেসিবিলিটি", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("স্বচ্ছ (Clear)", style = MaterialTheme.typography.labelMedium)
                    Text("টিন্টেড (Tinted)", style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = settings.glassTransparency,
                    onValueChange = viewModel::setGlassTransparency
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = settings.themePreference == pref,
                            onClick = { viewModel.setThemePreference(pref) },
                            label = { Text(pref.labelBn) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("অ্যানিমেশন কমান (Reduced Motion)", modifier = Modifier.weight(1f))
                    Switch(checked = settings.reducedMotion, onCheckedChange = viewModel::setReducedMotion)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("স্বচ্ছতা কমান (Reduced Transparency)", modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.reducedTransparency,
                        onCheckedChange = viewModel::setReducedTransparency
                    )
                }
            }
        }
    }
}
