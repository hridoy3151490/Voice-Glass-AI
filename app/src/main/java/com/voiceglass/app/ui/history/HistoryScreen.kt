package com.voiceglass.app.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceglass.app.ui.glass.LiquidGlassSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    modifier: Modifier = Modifier
) {
    val historyEnabled by viewModel.historyEnabled.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showConfirmDelete by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text("সব ইতিহাস মুছবেন?") },
            text = { Text("ফোনে সংরক্ষিত সব ডিক্টেশন টেক্সট স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllHistory()
                        showConfirmDelete = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("সব মুছুন") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirmDelete = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("বাতিল") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "ইতিহাস (শুধুমাত্র লোকাল)",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() }
        )

        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ইতিহাস সংরক্ষণ (ডিফল্ট: বন্ধ)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "চালু করলে কেবল আপনার ফোনেই লেখা জমা থাকবে।",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Switch(
                    checked = historyEnabled,
                    onCheckedChange = viewModel::setHistoryEnabled
                )
            }
        }

        if (entries.isNotEmpty()) {
            OutlinedButton(
                onClick = { showConfirmDelete = true },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("সব মুছুন (${entries.size})")
            }
        }

        if (entries.isEmpty()) {
            Text(
                text = if (historyEnabled) "এখনো কোনো ইতিহাস জমা হয়নি।" else "ইতিহাস বন্ধ আছে।",
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(entries, key = { it.id }) { item ->
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(item.text, style = MaterialTheme.typography.bodyLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${item.languageId} • ${dateFormatter.format(Date(item.timestampMs))}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("VoiceGlass", item.text))
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("কপি")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
