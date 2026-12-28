package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import com.example.data.remote.ReadingServiceOption
import com.example.data.remote.ServiceFormat
import com.example.ui.ReadingServicesUiState
import com.example.ui.SearchUiState
import com.example.ui.components.BookCoverArt
import com.example.ui.components.MarkdownText
import com.example.ui.components.ModalFixedFooter
import com.example.ui.components.ServiceAppIcon
import com.example.ui.components.ShelfPlank
import com.example.ui.components.serviceFormatFromLabel
import kotlin.math.roundToInt

private enum class BookSheetMode {
    DETAIL,
    FIND_MATCH,
    EDIT_SERIES,
    BOOK_FILES,
    WHERE_TO_READ
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookEditorSheet(
    initialBook: BookEntity?,
    attachments: List<AttachmentEntity>,
    isAttachingFiles: Boolean,
    attachProgress: Float?,
    matchSearchState: SearchUiState,
    readingServicesState: ReadingServicesUiState,
    libraryBooks: List<BookEntity>,
    onDismiss: () -> Unit,
    onStatusChange: (BookEntity, ReadStatus) -> Unit,
    onProgressChange: (BookEntity, Int) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onLookupDescription: (BookEntity, () -> Unit) -> Unit,
    onSearchMatchCandidates: (String) -> Unit,
    onClearMatchSearch: () -> Unit,
    onApplyMatch: (BookEntity, SearchBookResult) -> Unit,
    onSaveSeriesManual: (BookEntity, String, Double?) -> Unit,
    onMatchSeries: (books: List<BookEntity>, targetSeries: String, targetSeriesId: String) -> Unit,
    onExploreAuthor: (String) -> Unit,
    onExploreSeries: (seriesName: String, seriesId: String, authorHint: String) -> Unit,
    onAddManualBook: (BookEntity) -> Unit,
    onAttachFiles: (BookEntity) -> Unit,
    onRemoveAttachment: (AttachmentEntity) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onLoadReadingServices: (BookEntity) -> Unit,
    onConnectReaderService: (BookEntity, ReadingServiceOption) -> Unit,
    onClearReaderService: (BookEntity) -> Unit,
    onOpenReaderLink: (String) -> Unit,
    onDelete: ((BookEntity) -> Unit)?,
    restrictedActions: Boolean = false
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
                onAdd = onAddManualBook
            )
        } else {
            when (mode) {
                BookSheetMode.DETAIL -> BookDetailContent(
                    book = initialBook,
                    attachments = attachments,
                    libraryBooks = libraryBooks,
                    onMatchSeries = onMatchSeries,
                    onLookupSeries = onLookupSeries,
                    onLookupDescription = onLookupDescription,
                    onStatusChange = { status -> onStatusChange(initialBook, status) },
                    onOpenFindMatch = {
                        onSearchMatchCandidates(
                            listOf(initialBook.title, initialBook.primaryAuthor.takeIf { it != "Unknown Author" }.orEmpty())
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                        )
                        mode = BookSheetMode.FIND_MATCH
                    },
                    onOpenBookFiles = { mode = BookSheetMode.BOOK_FILES },
                    onOpenAttachment = onOpenAttachment,
                    onOpenWhereToRead = {
                        onLoadReadingServices(initialBook)
                        mode = BookSheetMode.WHERE_TO_READ
                    },
                    onOpenReaderLink = onOpenReaderLink,
                    onExploreAuthor = onExploreAuthor,
                    onExploreSeries = onExploreSeries,
                    onDelete = onDelete?.let { deleteFn -> { deleteFn(initialBook) } },
                    restrictedActions = restrictedActions
                )

                BookSheetMode.BOOK_FILES -> BookFilesContent(
                    book = initialBook,
                    attachments = attachments,
                    isAttachingFiles = isAttachingFiles,
                    attachProgress = attachProgress,
                    onAttachFiles = { onAttachFiles(initialBook) },
                    onRemoveAttachment = onRemoveAttachment,
                    onOpenAttachment = onOpenAttachment,
                    onBack = { mode = BookSheetMode.DETAIL }
                )

                BookSheetMode.WHERE_TO_READ -> WhereToReadContent(
                    book = initialBook,
                    state = readingServicesState,
                    onBack = { mode = BookSheetMode.DETAIL },
                    onSelectService = { option ->
                        onConnectReaderService(initialBook, option)
                        onOpenReaderLink(option.url)
                        mode = BookSheetMode.DETAIL
                    },
                    onClearService = {
                        onClearReaderService(initialBook)
                        mode = BookSheetMode.DETAIL
                    }
                )

                BookSheetMode.FIND_MATCH -> FindMatchContent(
                    book = initialBook,
                    searchState = matchSearchState,
                    onBack = {
                        onClearMatchSearch()
                        mode = BookSheetMode.DETAIL
                    },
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
                    onSave = { seriesName, seriesOrder ->
                        onSaveSeriesManual(initialBook, seriesName, seriesOrder)
                        mode = BookSheetMode.DETAIL
                    }
                )
            }
        }
    }
}

@Composable
private fun BookDetailContent(
    book: BookEntity,
    attachments: List<AttachmentEntity>,
    libraryBooks: List<BookEntity>,
    onMatchSeries: (books: List<BookEntity>, targetSeries: String, targetSeriesId: String) -> Unit,
    onOpenFindMatch: () -> Unit,
    onOpenBookFiles: () -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onOpenWhereToRead: () -> Unit,
    onOpenReaderLink: (String) -> Unit,
    onLookupSeries: (BookEntity, (String, String) -> Unit) -> Unit,
    onLookupDescription: (BookEntity, () -> Unit) -> Unit,
    onStatusChange: (ReadStatus) -> Unit,
    onExploreAuthor: (String) -> Unit,
    onExploreSeries: (String, String, String) -> Unit,
    onDelete: (() -> Unit)?,
    restrictedActions: Boolean
) {
    var resolvedSeriesName by remember(book.id, book.series) { mutableStateOf(book.series) }
    var resolvedSeriesId by remember(book.id, book.seriesId) { mutableStateOf(book.seriesId) }
    var matchSeriesKey by remember(book.id) { mutableStateOf<String?>(null) }
    val libraryShelves = remember(libraryBooks) { groupBySeriesShelves(libraryBooks) }
    var isResolvingSeries by remember(book.id) { mutableStateOf(book.series.isBlank() || book.seriesId.isBlank()) }
    var isLoadingDescription by remember(book.id) { mutableStateOf(book.description.isBlank()) }

    LaunchedEffect(book.id) {
        if (book.description.isBlank()) {
            isLoadingDescription = true
            onLookupDescription(book) { isLoadingDescription = false }
        } else {
            isLoadingDescription = false
        }
    }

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
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val shelfCoverWidth = 96.dp
    val authorLine = book.authors.ifBlank { book.primaryAuthor }
    val canSearchAuthor = book.primaryAuthor.isNotBlank() && book.primaryAuthor != "Unknown Author"
    val orderText = book.seriesOrder?.let { n ->
        if (n % 1.0 == 0.0) "#${n.toInt()}" else "#$n"
    }.orEmpty()

    var footerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val footerHeightDp = with(density) { footerHeightPx.toDp() }
    val primaryAttachment = remember(attachments) {
        attachments.firstOrNull {
            it.isAudio && it.positionMs > 0L && (it.durationMs <= 0L || it.positionMs < it.durationMs)
        } ?: attachments.firstOrNull()
    }
    val initialFooterEstimate = if (primaryAttachment == null && book.hasReaderService) 144.dp else 104.dp

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = if (footerHeightPx > 0) footerHeightDp + 12.dp else initialFooterEstimate),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: cover on the left, text beside it, bottom aligned with space above the shelf.
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 26.dp, end = 24.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                BookCoverArt(
                    title = book.title,
                    author = book.primaryAuthor,
                    coverUrl = book.effectiveCoverUrl,
                    cornerRadius = 3.dp,
                    modifier = Modifier
                        .width(shelfCoverWidth)
                        .clip(RoundedCornerShape(3.dp))
                        .then(
                            if (restrictedActions) {
                                Modifier
                            } else {
                                Modifier
                                    .clickable(onClick = onOpenFindMatch)
                                    .testTag("detail_cover_button")
                            }
                        )
                )
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    val hasSeries = effectiveSeries.isNotBlank()
                    val hasOrder = orderText.isNotEmpty()
                    val hasPages = book.pageCount > 0
                    val seriesLine = buildList {
                        if (hasSeries) add(effectiveSeries)
                        if (hasOrder) add(orderText)
                    }.joinToString(" ")
                    if (seriesLine.isNotEmpty()) {
                        Text(
                            text = seriesLine,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (hasSeries) {
                                val matchShelfKey = libraryShelves
                                    .firstOrNull { shelf -> shelf.isSeries && shelf.books.any { it.id == book.id } }
                                    ?.key
                                when {
                                    restrictedActions -> Modifier
                                        .clickable { onExploreSeries(effectiveSeries, effectiveSeriesId, book.primaryAuthor) }
                                        .testTag("detail_series_button")
                                    matchShelfKey != null -> Modifier
                                        .clickable { matchSeriesKey = matchShelfKey }
                                        .testTag("detail_series_button")
                                    else -> Modifier
                                }
                            } else {
                                Modifier
                            }
                        )
                    } else if (isResolvingSeries) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        )
                    }
                    if (authorLine.isNotBlank()) {
                        Text(
                            text = authorLine,
                            style = MaterialTheme.typography.labelLarge,
                            color = metaColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (canSearchAuthor) {
                                Modifier
                                    .clickable { onExploreAuthor(book.primaryAuthor) }
                                    .testTag("detail_author_button")
                            } else {
                                Modifier
                            }
                        )
                    }
                    if (hasPages) {
                        Text(
                            text = "${book.pageCount} pages",
                            style = MaterialTheme.typography.labelLarge,
                            color = metaColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            ShelfPlank()
        }

        // Stacked icon + label buttons below the shelf.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = if (restrictedActions) Arrangement.Center else Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top
        ) {
            var statusMenuExpanded by remember { mutableStateOf(false) }
            val currentStatus = book.statusEnum
            Box {
                DetailToolbarButton(
                    icon = when (currentStatus) {
                        ReadStatus.CURRENTLY_READING -> Icons.AutoMirrored.Rounded.MenuBook
                        ReadStatus.READ -> Icons.Rounded.CheckCircle
                        ReadStatus.TO_READ -> Icons.Rounded.Bookmark
                        ReadStatus.DNF -> Icons.Rounded.Close
                    },
                    label = currentStatus.label,
                    onClick = { statusMenuExpanded = true },
                    modifier = Modifier.testTag("detail_status_button")
                )
                DropdownMenu(
                    expanded = statusMenuExpanded,
                    onDismissRequest = { statusMenuExpanded = false }
                ) {
                    ReadStatus.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                statusMenuExpanded = false
                                onStatusChange(option)
                            }
                        )
                    }
                }
            }
            if (!restrictedActions) {
                DetailToolbarButton(
                    icon = Icons.Rounded.FindReplace,
                    label = "Fix Match",
                    onClick = onOpenFindMatch,
                    modifier = Modifier.testTag("find_better_match_button")
                )
                DetailToolbarButton(
                    icon = Icons.Rounded.AttachFile,
                    label = "Book Files",
                    onClick = onOpenBookFiles,
                    modifier = Modifier.testTag("detail_book_files_button")
                )
                if (onDelete != null) {
                    DetailToolbarButton(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete",
                        onClick = onDelete,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("editor_delete_button")
                    )
                }
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        // Description
        if (book.description.isNotBlank()) {
            MarkdownText(
                text = book.description,
                style = MaterialTheme.typography.bodyMedium,
                color = metaColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )
        } else if (isLoadingDescription) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )
        } else {
            Text(
                text = "No description available.",
                style = MaterialTheme.typography.bodyMedium,
                color = metaColor,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
        }

        ModalFixedFooter(
            onHeightChanged = { footerHeightPx = it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            when {
                primaryAttachment != null -> {
                    val isAudio = primaryAttachment.isAudio
                    Button(
                        onClick = { onOpenAttachment(primaryAttachment) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_open_local_button")
                    ) {
                        Icon(
                            imageVector = if (isAudio) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isAudio) "Listen in Folio" else "Read in Folio",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                book.hasReaderService -> {
                    val isAudio = book.readerServiceFormat.equals("Audiobook", ignoreCase = true)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Button(
                            onClick = { onOpenReaderLink(book.readerServiceUrl) },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("detail_open_service_button")
                        ) {
                            ServiceAppIcon(
                                serviceName = book.readerServiceName,
                                format = serviceFormatFromLabel(book.readerServiceFormat),
                                size = 24.dp,
                                cornerRadius = 6.dp,
                                fallbackTint = LocalContentColor.current
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isAudio) "Listen on ${book.readerServiceName}" else "Read on ${book.readerServiceName}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        TextButton(
                            onClick = onOpenWhereToRead,
                            modifier = Modifier.testTag("detail_change_service_button")
                        ) {
                            Text("Change where to read")
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onOpenWhereToRead,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detail_choose_service_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Choose where to read",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    matchSeriesKey?.let { sourceKey ->
        val sourceShelf = libraryShelves.firstOrNull { it.key == sourceKey }
        val targetShelves = libraryShelves.filter { it.isSeries && it.key != sourceKey }
        MatchSeriesSheet(
            sourceTitle = sourceShelf?.title ?: "Series",
            sourceCount = sourceShelf?.books?.size ?: 0,
            targets = targetShelves,
            onDismiss = { matchSeriesKey = null },
            onPick = { target ->
                val sourceBooks = sourceShelf?.books.orEmpty()
                val targetId = target.books
                    .firstOrNull { it.seriesId.isNotBlank() }
                    ?.seriesId
                    .orEmpty()
                onMatchSeries(sourceBooks, target.title, targetId)
                matchSeriesKey = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchSeriesSheet(
    sourceTitle: String,
    sourceCount: Int,
    targets: List<ShelfGroup>,
    onDismiss: () -> Unit,
    onPick: (ShelfGroup) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("match_series_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Match Series",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = if (sourceCount > 0) {
                    val countLabel = if (sourceCount == 1) "1 book" else "$sourceCount books"
                    "Pick the series to move \"$sourceTitle\" ($countLabel) into. Reading order numbers stay the same."
                } else {
                    "Pick the series to move \"$sourceTitle\" into."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (targets.isEmpty()) {
                Text(
                    text = "No other series in your library yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = targets,
                        key = { it.key }
                    ) { target ->
                        val count = target.books.size
                        val countLabel = if (count == 1) "1 book" else "$count books"
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPick(target) }
                                .testTag("match_series_target_${target.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = target.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = countLabel,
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
    }
}

@Composable
private fun WhereToReadContent(
    book: BookEntity,
    state: ReadingServicesUiState,
    onBack: () -> Unit,
    onSelectService: (ReadingServiceOption) -> Unit,
    onClearService: () -> Unit
) {
    var selectedFormat by remember(book.id) { mutableStateOf<ServiceFormat?>(null) }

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
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("where_to_read_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Where to Read",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = listOf(book.title, book.primaryAuthor.takeIf { it != "Unknown Author" }.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFormat == null,
                onClick = { selectedFormat = null },
                label = { Text("All") },
                shape = CircleShape,
                modifier = Modifier.testTag("service_filter_all")
            )
            ServiceFormat.entries.forEach { format ->
                FilterChip(
                    selected = selectedFormat == format,
                    onClick = { selectedFormat = format },
                    label = { Text(format.label) },
                    shape = CircleShape,
                    modifier = Modifier.testTag("service_filter_${format.name.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                ReadingServicesUiState.Idle,
                ReadingServicesUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Finding print & digital options…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is ReadingServicesUiState.Loaded -> {
                    val visibleOptions = state.options.filter {
                        selectedFormat == null || it.format == selectedFormat
                    }
                    if (visibleOptions.isEmpty()) {
                        Text(
                            text = "No matching services for this format.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        visibleOptions.forEach { option ->
                            val isConnected = book.hasReaderService && book.readerServiceUrl == option.url
                            ReadingServiceOptionRow(
                                option = option,
                                isConnected = isConnected,
                                onClick = { onSelectService(option) }
                            )
                        }
                    }
                }
            }
        }

        if (book.hasReaderService) {
            TextButton(
                onClick = onClearService,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("clear_service_button")
            ) {
                Text(
                    text = "Remove connected service",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun ReadingServiceOptionRow(
    option: ReadingServiceOption,
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (isConnected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val border = if (isConnected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("service_option_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ServiceAppIcon(
                serviceName = option.serviceName,
                format = option.format,
                size = 40.dp,
                cornerRadius = 12.dp,
                fallbackTint = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = option.serviceName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = option.format.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (option.isDirectMatch) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Direct",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (isConnected) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = if (isConnected) "Connected" else "Open ${option.serviceName}",
                tint = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DetailToolbarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun BookFilesContent(
    book: BookEntity,
    attachments: List<AttachmentEntity>,
    isAttachingFiles: Boolean,
    attachProgress: Float?,
    onAttachFiles: () -> Unit,
    onRemoveAttachment: (AttachmentEntity) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("files_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Book Files",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isAttachingFiles) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("files_copy_loading")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Copying files…",
                        style = MaterialTheme.typography.titleSmall
                    )
                    val progress = attachProgress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_copy_progress")
                        )
                        Text(
                            text = "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_copy_progress")
                        )
                    }
                }
            }
        }

        if (attachments.isEmpty()) {
            Text(
                text = "Load EPUB or audiobook files. Files are stored by author, series, and title in your library folder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilledTonalButton(
                onClick = onAttachFiles,
                enabled = !isAttachingFiles,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("attach_files_button")
            ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Load Files", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
    }
}

@Composable
private fun FindMatchContent(
    book: BookEntity,
    searchState: SearchUiState,
    onBack: () -> Unit,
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("match_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Find a Better Match",
                style = MaterialTheme.typography.titleLarge
            )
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
                modifier = Modifier.width(46.dp)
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
                    candidate.pageCount.takeIf { it > 0 }?.let { "$it pages" }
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("series_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Edit Series",
                style = MaterialTheme.typography.titleLarge
            )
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
        Text(text = "Add Book", style = MaterialTheme.typography.headlineMedium)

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
