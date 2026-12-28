package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CsvFormat
import com.example.data.local.UserPreferences
import com.example.data.model.CsvImportResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private fun formatSyncDate(timestamp: Long): String =
    SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(Date(timestamp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryGraphSyncScreen(
    bookCount: Int,
    isImporting: Boolean,
    lastImportResult: CsvImportResult?,
    preferences: UserPreferences,
    onImportCsvFile: () -> Unit,
    onImportGoodreadsCsv: () -> Unit,
    onPasteCsvImport: (String) -> Unit,
    onExportCsvFile: (CsvFormat) -> Unit,
    onShareCsv: (CsvFormat) -> Unit,
    onDismissImportResult: () -> Unit,
    localTreeUri: String,
    lastLibrarySync: Long,
    isSyncing: Boolean,
    syncProgress: Float?,
    onPickLocalFolder: () -> Unit,
    onPushLibrary: () -> Unit,
    onPullLibrary: () -> Unit,
    onClearLibrary: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    var showPasteDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var pastedCsv by remember { mutableStateOf("") }
    var exportFormat by remember { mutableStateOf(CsvFormat.STORYGRAPH) }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "sync_header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("sync_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Text(
                        text = "Sync Your Library",
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            if (lastImportResult != null) {
                item(key = "import_summary") {
                    val isError = lastImportResult.errorMessage != null
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isError) "Import issue" else "Import complete",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = lastImportResult.errorMessage
                                        ?: "${lastImportResult.importedCount} added · ${lastImportResult.updatedCount} updated · ${lastImportResult.skippedCount} skipped",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            TextButton(onClick = onDismissImportResult) {
                                Text("OK")
                            }
                        }
                    }
                }
            }

            // Local folder sync with a clear current state
            item(key = "library_sync_card") {
                val hasFolder = localTreeUri.isNotBlank()
                val statusTitle = when {
                    isSyncing -> "Syncing…"
                    !hasFolder -> "Not connected"
                    lastLibrarySync > 0L -> "Synced"
                    else -> "Not synced yet"
                }
                val statusDetail = when {
                    isSyncing -> "Updating your local folder."
                    !hasFolder -> "Choose a folder to save your library."
                    lastLibrarySync > 0L -> "Last sync: ${formatSyncDate(lastLibrarySync)}"
                    else -> "Folder selected. Tap Sync now to save your library."
                }
                val statusDot = when {
                    isSyncing -> MaterialTheme.colorScheme.tertiary
                    !hasFolder -> MaterialTheme.colorScheme.outline
                    lastLibrarySync > 0L -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.tertiary
                }
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Library Sync", style = MaterialTheme.typography.titleLarge)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("sync_status")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(statusDot)
                            )
                            Text(text = statusTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isSyncing) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val progress = syncProgress
                                if (progress != null) {
                                    LinearProgressIndicator(
                                        progress = { progress.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sync_progress")
                                    )
                                    Text(
                                        text = "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}% transferred",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sync_progress")
                                    )
                                }
                            }
                        }
                        if (hasFolder) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onPushLibrary,
                                    enabled = !isSyncing,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sync_push_button")
                                ) {
                                    Text("Sync now")
                                }
                                FilledTonalButton(
                                    onClick = onPullLibrary,
                                    enabled = !isSyncing,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sync_pull_button")
                                ) {
                                    Text("Restore")
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onPickLocalFolder,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_pick_local_folder")
                        ) {
                            Text(if (hasFolder) "Change folder" else "Choose folder")
                        }
                    }
                }
            }

            // StoryGraph & Goodreads CSV import and export
            item(key = "sync_actions") {
                val lastImport = preferences.lastSyncTimestamp
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Import & Export", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (lastImport > 0L) {
                                "Last import: ${formatSyncDate(lastImport)}"
                            } else {
                                "No CSV imported yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (lastImport > 0L) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (isImporting) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Button(
                            onClick = onImportCsvFile,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sync_import_file_button")
                        ) {
                            Text(stringResource(R.string.action_import_csv))
                        }
                        FilledTonalButton(
                            onClick = onImportGoodreadsCsv,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sync_import_goodreads_button")
                        ) {
                            Text(stringResource(R.string.action_import_goodreads))
                        }
                        TextButton(
                            onClick = { showPasteDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_paste_csv_button")
                        ) {
                            Text(stringResource(R.string.action_paste_csv))
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Text(
                            text = "Export Library",
                            style = MaterialTheme.typography.titleSmall
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_export_format_selector")
                        ) {
                            CsvFormat.entries.forEachIndexed { index, format ->
                                SegmentedButton(
                                    selected = exportFormat == format,
                                    onClick = { exportFormat = format },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = CsvFormat.entries.size
                                    ),
                                    modifier = Modifier.testTag("export_format_${format.name.lowercase()}")
                                ) {
                                    Text(format.label)
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { onExportCsvFile(exportFormat) },
                                enabled = bookCount > 0,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_export_file_button")
                            ) {
                                Text("Save CSV")
                            }
                            OutlinedButton(
                                onClick = { onShareCsv(exportFormat) },
                                enabled = bookCount > 0,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_share_csv_button")
                            ) {
                                Text("Share")
                            }
                        }
                        TextButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://app.thestorygraph.com/user-export")
                                    )
                                    context.startActivity(intent)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("storygraph_export_web_button")
                        ) {
                            Text(stringResource(R.string.action_storygraph_export_page))
                        }
                    }
                }
            }

            // Local library info and clear action
            if (bookCount > 0) {
                item(key = "maintenance_card") {
                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$bookCount books on this device",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { showClearDialog = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Clear library")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste StoryGraph or Goodreads CSV") },
            text = {
                OutlinedTextField(
                    value = pastedCsv,
                    onValueChange = { pastedCsv = it },
                    placeholder = { Text("Paste CSV header and rows…") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_csv_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val content = pastedCsv
                        showPasteDialog = false
                        pastedCsv = ""
                        onPasteCsvImport(content)
                    },
                    enabled = pastedCsv.isNotBlank()
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear local library?") },
            text = { Text("This removes all $bookCount books stored in Folio on this device. Your StoryGraph account is never affected.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearLibrary()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear Library")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
