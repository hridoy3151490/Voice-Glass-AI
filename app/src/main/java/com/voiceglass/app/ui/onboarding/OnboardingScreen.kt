package com.voiceglass.app.ui.onboarding

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voiceglass.app.ui.glass.LiquidGlassBackdrop
import com.voiceglass.app.ui.glass.LiquidGlassSurface
import com.voiceglass.app.ui.theme.GlassAccentEmerald
import com.voiceglass.app.ui.theme.GlassAccentTeal

@Composable
fun OnboardingScreen(
    hasMicPermission: Boolean,
    hasNotificationPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAppInfoForRestrictedSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassBackdrop(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "VoiceGlass-এ স্বাগতম",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = "Gboard বদলানো ছাড়াই যেকোনো অ্যাপে রিয়েল-টাইম বাংলা ও ইংরেজি ভয়েস-টু-টেক্সট লিখুন।",
                style = MaterialTheme.typography.bodyLarge
            )

            LiquidGlassSurface(
                tintAccent = GlassAccentTeal,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("গোপনীয়তা ও নিরাপত্তা", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "• মাইক চালুর ইন্ডিকেটর দেখালেই কেবল অডিও Google Gemini Live API-তে স্ট্রিম হয়।\n" +
                            "• অডিও কখনো ফোনে বা ক্লাউডে সেভ করা হয় না।\n" +
                            "• পাসওয়ার্ড ফিল্ড কখনো স্পর্শ করা হয় না।\n" +
                            "• আপনার API কী Android Keystore দিয়ে এনক্রিপ্টেড থাকে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Step 1: Microphone
            LiquidGlassSurface(
                tintAccent = if (hasMicPermission) GlassAccentEmerald else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "১. মাইক্রোফোন অনুমতি ${if (hasMicPermission) "✓" else ""}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("১৬ kHz রিয়েল-টাইম ভয়েস ক্যাপচারের জন্য প্রয়োজন।")
                    Button(
                        onClick = onRequestMicPermission,
                        enabled = !hasMicPermission,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (hasMicPermission) "অনুমতি দেওয়া হয়েছে" else "মাইক্রোফোন অনুমতি দিন")
                    }
                }
            }

            // Step 2: Notification (Android 13+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                LiquidGlassSurface(
                    tintAccent = if (hasNotificationPermission) GlassAccentEmerald else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "২. নোটিফিকেশন অনুমতি ${if (hasNotificationPermission) "✓" else ""}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text("মাইক চালু থাকলে লাইভ ইন্ডিকেটর ও বন্ধ করার বোতাম দেখাতে এটি লাগে।")
                        Button(
                            onClick = onRequestNotificationPermission,
                            enabled = !hasNotificationPermission,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (hasNotificationPermission) "অনুমতি দেওয়া হয়েছে" else "নোটিফিকেশন চালু করুন")
                        }
                    }
                }
            }

            // Step 3: Sideloaded APK "Restricted setting" + Accessibility
            LiquidGlassSurface(
                tintAccent = if (isAccessibilityEnabled) GlassAccentEmerald else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "৩. সীমাবদ্ধ সেটিংস ও অ্যাক্সেসিবিলিটি ${if (isAccessibilityEnabled) "✓" else ""}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "সরাসরি APK ইনস্টল করলে Android 13+ এ Accessibility চালু করার আগে 'Restricted setting' খুলতে হয়:\n" +
                            "১) নিচের 'App Info খুলুন' বাটনে চাপুন।\n" +
                            "২) উপরের ডানদিকে ⋮ মেনু → 'Allow restricted settings' (সীমাবদ্ধ সেটিংস অনুমতি দিন) চাপুন।\n" +
                            "৩) এরপর 'Accessibility সেটিংস' খুলে VoiceGlass চালু করুন।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenAppInfoForRestrictedSettings,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("App Info খুলুন")
                        }
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (isAccessibilityEnabled) "চালু আছে ✓" else "Accessibility সেটিংস")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onFinishOnboarding,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                Text("শুরু করুন (হোম স্ক্রিন)")
            }
        }
    }
}
