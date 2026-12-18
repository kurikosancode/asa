package com.asa.alarm.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.asa.alarm.anki.buildCardsFromFields
import com.asa.alarm.data.AnkiDeck
import com.asa.alarm.data.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AnkiImportDialog(
    existing: AnkiDeck?,
    vm: MainViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var mode by remember(existing) { mutableStateOf(existing?.mode ?: "TYPE") }
    var frontIdx by remember(existing) { mutableStateOf(existing?.frontField ?: 0) }
    var backIdx by remember(existing) { mutableStateOf(existing?.backField ?: 1) }
    var sourceText by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<List<com.asa.alarm.data.AnkiCard>>(emptyList()) }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                }.getOrNull() ?: return@launch
                withContext(Dispatchers.Main) {
                    sourceText = text
                    preview = buildCardsFromFields(text, frontIdx, backIdx)
                    if (name.isBlank()) {
                        name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.take(40) ?: "Anki deck"
                    }
                }
            }
        }
    }

    fun refreshPreview() {
        val text = sourceText ?: return
        preview = buildCardsFromFields(text, frontIdx, backIdx)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (existing == null) "Import Anki deck" else "Edit Anki deck") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Deck name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "TYPE", onClick = { mode = "TYPE" }, label = { Text("Type answer") })
                    FilterChip(selected = mode == "CHOICE", onClick = { mode = "CHOICE" }, label = { Text("Multiple choice") })
                }
                Spacer(Modifier.height(8.dp))
                Text("Front field: ${frontIdx + 1} · Back field: ${backIdx + 1}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { frontIdx = (frontIdx - 1).coerceAtLeast(0); refreshPreview() }) { Text("Front −") }
                    TextButton(onClick = { frontIdx = (frontIdx + 1).coerceAtMost(9); refreshPreview() }) { Text("Front +") }
                    TextButton(onClick = { backIdx = (backIdx - 1).coerceAtLeast(0); refreshPreview() }) { Text("Back −") }
                    TextButton(onClick = { backIdx = (backIdx + 1).coerceAtMost(9); refreshPreview() }) { Text("Back +") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    fileLauncher.launch(arrayOf("text/*", "application/json", "*/*"))
                }) { Text(if (sourceText == null) "Pick Anki export (.txt/.csv)" else "Re-pick file") }
                if (preview.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Preview (${preview.size} cards):", style = MaterialTheme.typography.bodySmall)
                    preview.take(3).forEach { c ->
                        Text("• ${c.front} → ${c.back}", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (sourceText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("No preview yet — tap Front/Back to adjust, or the fields might be empty.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "In Anki: File → Export → Plain text (.txt), then pick it here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && (sourceText != null || existing != null),
                onClick = {
                    val cards = if (sourceText != null) {
                        buildCardsFromFields(sourceText!!, frontIdx, backIdx)
                    } else existing?.cards.orEmpty()
                    vm.upsertAnkiDeck(
                        AnkiDeck(
                            id = existing?.id ?: newId(),
                            name = name.trim(),
                            frontField = frontIdx,
                            backField = backIdx,
                            mode = mode,
                            cards = cards
                        )
                    )
                    onClose()
                }
            ) { Text("Save deck") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Cancel") }
        }
    )
}
