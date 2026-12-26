package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import com.example.ui.components.BookCoverArt
import com.example.ui.components.ExpressiveWavyProgressBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookEditorSheet(
    initialBook: BookEntity?,
    onDismiss: () -> Unit,
    onStatusChange: (BookEntity, ReadStatus) -> Unit,
    onProgressChange: (BookEntity, Int) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onExploreAuthor: (String) -> Unit,
    onExploreSeries: (seriesName: String, seriesId: String, authorHint: String) -> Unit,
    onAddManualBook: (BookEntity) -> Unit,
    onDelete: ((BookEntity) -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        if (initialBook == null) {
            QuickAddBookContent(
                onDismiss = onDismiss,
                onAdd = onAddManualBook
            )
        } else {
            BookDetailContent(
                book = initialBook,
                onDismiss = onDismiss,
                onStatusChange = { status -> onStatusChange(initialBook, status) },
                onProgressChange = { delta -> onProgressChange(initialBook, delta) },
                onLookupSeries = onLookupSeries,
                onExploreAuthor = onExploreAuthor,
                onExploreSeries = onExploreSeries,
                onDelete = onDelete?.let { deleteFn -> { deleteFn(initialBook) } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookDetailContent(
    book: BookEntity,
    onDismiss: () -> Unit,
    onStatusChange: (ReadStatus) -> Unit,
    onProgressChange: (Int) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onExploreAuthor: (String) -> Unit,
    onExploreSeries: (String, String, String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var resolvedSeriesName by remember(book.id, book.series) { mutableStateOf(book.series) }
    var resolvedSeriesId by remember(book.id, book.seriesId) { mutableStateOf(book.seriesId) }
    var isResolvingSeries by remember(book.id) { mutableStateOf(book.series.isBlank() || book.seriesId.isBlank()) }

    LaunchedEffect(book.id) {
        if (book.series.isBlank() || book.seriesId.isBlank()) {
            isResolvingSeries = true
            onLookupSeries(book) { name, id ->
                if (name.isNotBlank()) resolvedSeriesName = name
                if (id.isNotBlank()) resolvedSeriesId = id
                isResolvingSeries = false
            }
        } else {
            isResolvingSeries = false
        }
    }

    val effectiveSeries = book.series.ifBlank { resolvedSeriesName }
    val effectiveSeriesId = book.seriesId.ifBlank { resolvedSeriesId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("editor_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_book),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        // Cover + Title + Author
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            BookCoverArt(
                title = book.title,
                author = book.primaryAuthor,
                coverUrl = book.effectiveCoverUrl,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.authors.ifBlank { book.primaryAuthor },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (effectiveSeries.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = effectiveSeries,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val meta = listOfNotNull(
                    book.firstPublishYear?.toString(),
                    book.pageCount.takeIf { it > 0 }?.let { "$it pp." }
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Instant-save Reading State Selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Reading Status",
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReadStatus.entries.forEach { option ->
                    val selected = book.statusEnum == option
                    FilterChip(
                        selected = selected,
                        onClick = { onStatusChange(option) },
                        label = { Text(option.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("status_chip_${option.name.lowercase()}")
                    )
                }
            }
        }

        // Progress shortcut when currently reading with page count
        if (book.statusEnum == ReadStatus.CURRENTLY_READING && book.pageCount > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveWavyProgressBar(progress = book.progressFraction)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Page ${book.currentPage} of ${book.pageCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onProgressChange(-10) },
                            enabled = book.currentPage > 0,
                            shape = CircleShape
                        ) {
                            Text("-10p")
                        }
                        FilledTonalButton(
                            onClick = { onProgressChange(10) },
                            enabled = book.currentPage < book.pageCount,
                            shape = CircleShape
                        ) {
                            Text("+10p")
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Discover links: Author & Series (real API-resolved series only!)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Explore in Discover",
                style = MaterialTheme.typography.titleSmall
            )
            if (book.primaryAuthor.isNotBlank() && book.primaryAuthor != "Unknown Author") {
                FilledTonalButton(
                    onClick = { onExploreAuthor(book.primaryAuthor) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_more_by_author_button")
                ) {
                    Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "More by ${book.primaryAuthor}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (effectiveSeries.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        onExploreSeries(effectiveSeries, effectiveSeriesId, book.primaryAuthor)
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_more_in_series_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "More from $effectiveSeries",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else if (isResolvingSeries) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                )
            }
        }

        if (book.description.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Synopsis", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = book.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAddBookContent(
    onDismiss: () -> Unit,
    onAdd: (BookEntity) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var authors by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(ReadStatus.TO_READ) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Add Book", style = MaterialTheme.typography.headlineMedium)
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title *") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_title_input")
        )
        OutlinedTextField(
            value = authors,
            onValueChange = { authors = it },
            label = { Text("Author") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_author_input")
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Reading Status", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReadStatus.entries.forEach { option ->
                    FilterChip(
                        selected = status == option,
                        onClick = { status = option },
                        label = { Text(option.label) },
                        shape = CircleShape
                    )
                }
            }
        }

        Button(
            onClick = {
                onAdd(
                    BookEntity(
                        title = title.trim(),
                        authors = authors.trim(),
                        readStatus = status.csvValue,
                        readCount = if (status == ReadStatus.READ) 1 else 0,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            },
            enabled = title.trim().isNotEmpty(),
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("editor_save_button")
        ) {
            Text("Add to Library")
        }
    }
}
