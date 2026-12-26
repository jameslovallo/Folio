package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AttachmentEntity
import com.example.data.model.AttachmentKinds
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import com.example.ui.SearchUiState
import com.example.ui.components.BookCoverArt
import com.example.ui.components.ExpressiveWavyProgressBar

private enum class BookSheetMode {
    DETAIL,
    FIND_MATCH,
    EDIT_SERIES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookEditorSheet(
    initialBook: BookEntity?,
    attachments: List<AttachmentEntity>,
    matchSearchState: SearchUiState,
    onDismiss: () -> Unit,
    onStatusChange: (BookEntity, ReadStatus) -> Unit,
    onProgressChange: (BookEntity, Int) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onSearchMatchCandidates: (String) -> Unit,
    onClearMatchSearch: () -> Unit,
    onApplyMatch: (BookEntity, SearchBookResult) -> Unit,
    onSaveSeriesManual: (BookEntity, String, Double?) -> Unit,
    onExploreAuthor: (String) -> Unit,
    onExploreSeries: (seriesName: String, seriesId: String, authorHint: String) -> Unit,
    onAddManualBook: (BookEntity) -> Unit,
    onAttachFile: (BookEntity, String) -> Unit,
    onAttachAudioFolder: (BookEntity) -> Unit,
    onRemoveAttachment: (AttachmentEntity) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onDelete: ((BookEntity) -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember(initialBook?.id) { mutableStateOf(BookSheetMode.DETAIL) }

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
            when (mode) {
                BookSheetMode.DETAIL -> BookDetailContent(
                    book = initialBook,
                    attachments = attachments,
                    onAttachEpub = { onAttachFile(initialBook, AttachmentKinds.EPUB) },
                    onAttachAudio = { onAttachFile(initialBook, AttachmentKinds.AUDIO) },
                    onAttachAudioFolder = { onAttachAudioFolder(initialBook) },
                    onRemoveAttachment = onRemoveAttachment,
                    onOpenAttachment = onOpenAttachment,
                    onDismiss = onDismiss,
                    onStatusChange = { status -> onStatusChange(initialBook, status) },
                    onProgressChange = { delta -> onProgressChange(initialBook, delta) },
                    onLookupSeries = onLookupSeries,
                    onOpenFindMatch = {
                        onSearchMatchCandidates(
                            listOf(initialBook.title, initialBook.primaryAuthor.takeIf { it != "Unknown Author" }.orEmpty())
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                        )
                        mode = BookSheetMode.FIND_MATCH
                    },
                    onOpenEditSeries = { mode = BookSheetMode.EDIT_SERIES },
                    onExploreAuthor = onExploreAuthor,
                    onExploreSeries = onExploreSeries,
                    onDelete = onDelete?.let { deleteFn -> { deleteFn(initialBook) } }
                )

                BookSheetMode.FIND_MATCH -> FindMatchContent(
                    book = initialBook,
                    searchState = matchSearchState,
                    onBack = {
                        onClearMatchSearch()
                        mode = BookSheetMode.DETAIL
                    },
                    onDismiss = onDismiss,
                    onSearch = onSearchMatchCandidates,
                    onPickMatch = { match ->
                        onApplyMatch(initialBook, match)
                        onClearMatchSearch()
                        mode = BookSheetMode.DETAIL
                    }
                )

                BookSheetMode.EDIT_SERIES -> EditSeriesContent(
                    book = initialBook,
                    onBack = { mode = BookSheetMode.DETAIL },
                    onDismiss = onDismiss,
                    onSave = { seriesName, seriesOrder ->
                        onSaveSeriesManual(initialBook, seriesName, seriesOrder)
                        mode = BookSheetMode.DETAIL
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookDetailContent(
    book: BookEntity,
    attachments: List<AttachmentEntity>,
    onAttachEpub: () -> Unit,
    onAttachAudio: () -> Unit,
    onAttachAudioFolder: () -> Unit,
    onRemoveAttachment: (AttachmentEntity) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onDismiss: () -> Unit,
    onStatusChange: (ReadStatus) -> Unit,
    onProgressChange: (Int) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onOpenFindMatch: () -> Unit,
    onOpenEditSeries: () -> Unit,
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
                val seriesBadge = buildString {
                    if (effectiveSeries.isNotBlank()) {
                        append(effectiveSeries)
                        book.seriesOrder?.let { n ->
                            append(if (n % 1.0 == 0.0) " · #${n.toInt()}" else " · #$n")
                        }
                    }
                }
                if (seriesBadge.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = seriesBadge,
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

        // Fix Match & Manual Series Controls
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Series & Match",
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenFindMatch,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("find_better_match_button")
                ) {
                    Icon(Icons.Rounded.FindReplace, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Find Match", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenEditSeries,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_series_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit Series", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Attached files: EPUB and audiobook files
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = "Book Files", style = MaterialTheme.typography.titleSmall)
            if (attachments.isEmpty()) {
                Text(
                    text = "Attach an EPUB or audiobook file. Files are stored by author, series, and title in your library folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                attachments.forEach { attachment ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (attachment.isAudio) {
                                    Icons.Rounded.Headphones
                                } else {
                                    Icons.AutoMirrored.Rounded.MenuBook
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = attachment.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val progressLabel = if (attachment.isAudio) {
                                    if (attachment.positionMs > 0L) {
                                        "Audiobook · ${(attachment.positionMs / 60000L).coerceAtLeast(1L)} min in"
                                    } else {
                                        "Audiobook"
                                    }
                                } else {
                                    if (attachment.epubPage > 0) "EPUB · page ${attachment.epubPage + 1}" else "EPUB"
                                }
                                Text(
                                    text = progressLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { onOpenAttachment(attachment) }) {
                                Text(if (attachment.isAudio) "Play" else "Read")
                            }
                            IconButton(onClick = { onRemoveAttachment(attachment) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove file",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onAttachEpub,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("attach_epub_button")
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Attach EPUB", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onAttachAudio,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("attach_audio_button")
                ) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Attach Audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                onClick = onAttachAudioFolder,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("attach_audio_folder_button")
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Attach Audio Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Search links: Author & Series (real API-resolved series only!)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Explore More",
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

@Composable
private fun FindMatchContent(
    book: BookEntity,
    searchState: SearchUiState,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onPickMatch: (SearchBookResult) -> Unit
) {
    var query by remember(book.id) {
        mutableStateOf(
            listOf(book.title, book.primaryAuthor.takeIf { it != "Unknown Author" }.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("match_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Find a Better Match",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Title, author, or ISBN") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("match_search_input")
            )
            FilledTonalButton(
                onClick = { onSearch(query) },
                enabled = query.trim().isNotEmpty(),
                shape = CircleShape,
                modifier = Modifier
                    .height(52.dp)
                    .testTag("match_search_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search matches")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (searchState) {
                SearchUiState.Idle -> {
                    Text(
                        text = "Search by title, author, or ISBN to pick the right cover, series, and reading order.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }

                SearchUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                is SearchUiState.Error -> {
                    Text(
                        text = searchState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }

                is SearchUiState.Success -> {
                    if (searchState.results.isEmpty()) {
                        Text(
                            text = "No matching editions found. Try a shorter title or ISBN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        searchState.results.forEachIndexed { idx, candidate ->
                            MatchCandidateRow(
                                candidate = candidate,
                                onClick = { onPickMatch(candidate) },
                                modifier = Modifier.testTag("match_candidate_$idx")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchCandidateRow(
    candidate: SearchBookResult,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverArt(
                title = candidate.title,
                author = candidate.authors,
                coverUrl = candidate.coverUrl,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .width(46.dp)
                    .height(68.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = candidate.authors.ifBlank { "Unknown Author" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val seriesText = if (candidate.series.isNotBlank()) {
                    val ord = candidate.seriesOrder?.let { n ->
                        if (n % 1.0 == 0.0) " · #${n.toInt()}" else " · #$n"
                    }.orEmpty()
                    "${candidate.series}$ord"
                } else {
                    "Standalone"
                }
                val extra = listOfNotNull(
                    candidate.firstPublishYear?.toString(),
                    candidate.pageCount.takeIf { it > 0 }?.let { "$it pp." }
                ).joinToString(" · ")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (candidate.series.isNotBlank()) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    ) {
                        Text(
                            text = seriesText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (candidate.series.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (extra.isNotEmpty()) {
                        Text(
                            text = extra,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSeriesContent(
    book: BookEntity,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (seriesName: String, seriesOrder: Double?) -> Unit
) {
    var seriesName by remember(book.id, book.series) { mutableStateOf(book.series) }
    var orderText by remember(book.id, book.seriesOrder) {
        mutableStateOf(
            book.seriesOrder?.let { n ->
                if (n % 1.0 == 0.0) n.toInt().toString() else n.toString()
            }.orEmpty()
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("series_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Edit Series",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        Text(
            text = book.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        OutlinedTextField(
            value = seriesName,
            onValueChange = { seriesName = it },
            label = { Text("Series Name (blank = Standalone)") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("series_name_input")
        )

        OutlinedTextField(
            value = orderText,
            onValueChange = { input ->
                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                    orderText = input
                }
            },
            label = { Text("Book # in Series (e.g., 1, 2.5)") },
            singleLine = true,
            enabled = seriesName.isNotBlank(),
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("series_order_input")
        )

        if (book.series.isNotBlank() || seriesName.isNotBlank()) {
            TextButton(
                onClick = {
                    seriesName = ""
                    orderText = ""
                },
                modifier = Modifier.testTag("clear_series_button")
            ) {
                Text("Mark as Standalone")
            }
        }

        Button(
            onClick = {
                val parsedOrder = if (seriesName.isBlank()) null else orderText.trim().toDoubleOrNull()
                onSave(seriesName.trim(), parsedOrder)
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_series_button")
        ) {
            Text("Save Series")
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
