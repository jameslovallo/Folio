package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.LibraryFilter
import com.example.data.model.ReadStatus
import com.example.data.model.SortOption
import com.example.ui.LibraryUiState
import com.example.ui.components.BookCoverArt
import java.util.Locale

private data class SeriesShelfGroup(
    val key: String,
    val label: String?,
    val isSeries: Boolean,
    val earliestYear: Int?,
    val books: List<BookEntity>
)

private data class AuthorShelfGroup(
    val author: String,
    val subGroups: List<SeriesShelfGroup>
)

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onSelectFilter: (LibraryFilter) -> Unit,
    onClearMoodFilter: () -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onFilterQueryChange: (String) -> Unit,
    onBookClick: (BookEntity) -> Unit,
    onIncrementProgress: (BookEntity, Int) -> Unit,
    onMarkFinished: (BookEntity) -> Unit,
    onAddManualBook: () -> Unit,
    onImportCsv: () -> Unit,
    onNavigateToDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val query = state.filterQuery.trim().lowercase(Locale.US)
    val matchingBooks = remember(state.allBooks, query) {
        state.allBooks.filter { book ->
            query.isEmpty() ||
                book.title.lowercase(Locale.US).contains(query) ||
                book.authors.lowercase(Locale.US).contains(query) ||
                book.series.lowercase(Locale.US).contains(query)
        }
    }

    val readingBooks = remember(matchingBooks, state.sortOption) {
        matchingBooks
            .filter { it.statusEnum == ReadStatus.CURRENTLY_READING }
            .let { list ->
                when (state.sortOption) {
                    SortOption.RECENTLY_ADDED -> list.sortedByDescending { it.updatedAt }
                    SortOption.TITLE -> list.sortedBy { it.title.lowercase(Locale.US) }
                    SortOption.AUTHOR -> list.sortedBy { it.primaryAuthor.lowercase(Locale.US) }
                    SortOption.HIGHEST_RATED -> list.sortedByDescending { it.starRating ?: -1.0 }
                    SortOption.LAST_READ -> list.sortedByDescending { it.lastDateRead.ifBlank { "0000" } }
                }
            }
    }

    val toReadGroups = remember(matchingBooks) {
        groupByAuthorThenSeries(matchingBooks.filter { it.statusEnum == ReadStatus.TO_READ })
    }
    val readGroups = remember(matchingBooks) {
        groupByAuthorThenSeries(matchingBooks.filter { it.statusEnum == ReadStatus.READ })
    }

    val hasAnyVisible = readingBooks.isNotEmpty() || toReadGroups.isNotEmpty() || readGroups.isNotEmpty()

    val primaryShelfTint = MaterialTheme.colorScheme.primaryContainer
    val secondaryShelfTint = MaterialTheme.colorScheme.secondaryContainer
    val tertiaryShelfTint = MaterialTheme.colorScheme.tertiaryContainer

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val columns = when {
            maxWidth >= 760.dp -> 5
            maxWidth >= 520.dp -> 4
            else -> 3
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item(key = "header") {
                LibraryHeader(
                    hasBooks = state.allBooks.isNotEmpty(),
                    sortOption = state.sortOption,
                    sortMenuExpanded = sortMenuExpanded,
                    onToggleSortMenu = { sortMenuExpanded = !sortMenuExpanded },
                    onDismissSortMenu = { sortMenuExpanded = false },
                    onSelectSort = {
                        onSelectSort(it)
                        sortMenuExpanded = false
                    }
                )
            }

            if (state.allBooks.isEmpty()) {
                item(key = "empty_library") {
                    EmptyLibraryCard(
                        onImportCsv = onImportCsv,
                        onNavigateToDiscover = onNavigateToDiscover,
                        onAddManualBook = onAddManualBook,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
            } else {
                item(key = "filter_bar") {
                    OutlinedTextField(
                        value = state.filterQuery,
                        onValueChange = onFilterQueryChange,
                        placeholder = { Text(stringResource(R.string.library_filter_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.filterQuery.isNotEmpty()) {
                                IconButton(onClick = { onFilterQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .testTag("library_filter_input")
                    )
                    Spacer(Modifier.height(16.dp))
                }

                if (!hasAnyVisible) {
                    item(key = "no_matches") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "No books match your search",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (state.filterQuery.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onFilterQueryChange("") },
                                    shape = CircleShape
                                ) {
                                    Text("Clear search")
                                }
                            }
                        }
                    }
                } else {
                    // 1. Reading (ungrouped, top priority)
                    if (readingBooks.isNotEmpty()) {
                        item(key = "section_header_reading") {
                            Text(
                                text = "Reading",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 4.dp,
                                    bottom = 12.dp
                                )
                            )
                        }
                        val rows = readingBooks.chunked(columns)
                        itemsIndexed(
                            items = rows,
                            key = { idx, _ -> "shelf_reading_$idx" }
                        ) { _, rowBooks ->
                            BookshelfGridRow(
                                books = rowBooks,
                                columns = columns,
                                shelfTint = primaryShelfTint,
                                showProgress = true,
                                showSeriesOrderBadge = false,
                                onBookClick = onBookClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = 18.dp)
                            )
                        }
                    }

                    // 2. To Read (Author A-Z -> Series by release date -> Reading order)
                    if (toReadGroups.isNotEmpty()) {
                        item(key = "section_header_to_read") {
                            Text(
                                text = "To Read",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = if (readingBooks.isEmpty()) 4.dp else 16.dp,
                                    bottom = 6.dp
                                )
                            )
                        }
                        toReadGroups.forEach { authorGroup ->
                            item(key = "to_read_author_${authorGroup.author}") {
                                AuthorGroupLabel(author = authorGroup.author)
                            }
                            authorGroup.subGroups.forEach { subGroup ->
                                if (subGroup.label != null) {
                                    item(key = "to_read_sub_${authorGroup.author}_${subGroup.key}") {
                                        SeriesGroupLabel(
                                            label = subGroup.label,
                                            year = subGroup.earliestYear,
                                            isSeries = subGroup.isSeries
                                        )
                                    }
                                }
                                val rows = subGroup.books.chunked(columns)
                                itemsIndexed(
                                    items = rows,
                                    key = { idx, _ -> "shelf_to_read_${authorGroup.author}_${subGroup.key}_$idx" }
                                ) { _, rowBooks ->
                                    BookshelfGridRow(
                                        books = rowBooks,
                                        columns = columns,
                                        shelfTint = secondaryShelfTint,
                                        showProgress = false,
                                        showSeriesOrderBadge = subGroup.isSeries,
                                        onBookClick = onBookClick,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 3. Read (Author A-Z -> Series by release date -> Reading order)
                    if (readGroups.isNotEmpty()) {
                        item(key = "section_header_read") {
                            Text(
                                text = "Read",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = if (readingBooks.isEmpty() && toReadGroups.isEmpty()) 4.dp else 16.dp,
                                    bottom = 6.dp
                                )
                            )
                        }
                        readGroups.forEach { authorGroup ->
                            item(key = "read_author_${authorGroup.author}") {
                                AuthorGroupLabel(author = authorGroup.author)
                            }
                            authorGroup.subGroups.forEach { subGroup ->
                                if (subGroup.label != null) {
                                    item(key = "read_sub_${authorGroup.author}_${subGroup.key}") {
                                        SeriesGroupLabel(
                                            label = subGroup.label,
                                            year = subGroup.earliestYear,
                                            isSeries = subGroup.isSeries
                                        )
                                    }
                                }
                                val rows = subGroup.books.chunked(columns)
                                itemsIndexed(
                                    items = rows,
                                    key = { idx, _ -> "shelf_read_${authorGroup.author}_${subGroup.key}_$idx" }
                                ) { _, rowBooks ->
                                    BookshelfGridRow(
                                        books = rowBooks,
                                        columns = columns,
                                        shelfTint = tertiaryShelfTint,
                                        showProgress = false,
                                        showSeriesOrderBadge = subGroup.isSeries,
                                        onBookClick = onBookClick,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun groupByAuthorThenSeries(books: List<BookEntity>): List<AuthorShelfGroup> {
    if (books.isEmpty()) return emptyList()

    return books
        .groupBy { it.primaryAuthor }
        .entries
        .sortedBy { it.key.lowercase(Locale.US) }
        .map { (author, authorBooks) ->
            val hasAnySeries = authorBooks.any { it.series.isNotBlank() }

            val subGroups = authorBooks
                .groupBy { it.series.trim().lowercase(Locale.US) }
                .entries
                .map { (seriesKey, groupBooks) ->
                    val isSeries = seriesKey.isNotEmpty()
                    val displayName = if (isSeries) {
                        groupBooks.first().series.trim()
                    } else if (hasAnySeries) {
                        "Standalone"
                    } else {
                        null
                    }
                    val earliestYear = groupBooks.mapNotNull { it.firstPublishYear }.minOrNull()
                    val orderedBooks = groupBooks.sortedWith(
                        compareBy<BookEntity>(
                            { if (isSeries) (it.seriesOrder ?: Double.MAX_VALUE) else Double.MAX_VALUE },
                            { it.firstPublishYear ?: Int.MAX_VALUE },
                            { it.title.lowercase(Locale.US) }
                        )
                    )
                    SeriesShelfGroup(
                        key = seriesKey.ifEmpty { "standalone" },
                        label = displayName,
                        isSeries = isSeries,
                        earliestYear = if (isSeries) earliestYear else null,
                        books = orderedBooks
                    )
                }
                .sortedWith(
                    compareBy<SeriesShelfGroup>(
                        { if (it.isSeries) 0 else 1 },
                        { it.earliestYear ?: Int.MAX_VALUE },
                        { it.label.orEmpty().lowercase(Locale.US) }
                    )
                )

            AuthorShelfGroup(author = author, subGroups = subGroups)
        }
}

@Composable
private fun AuthorGroupLabel(author: String) {
    Text(
        text = author,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)
    )
}

@Composable
private fun SeriesGroupLabel(
    label: String,
    year: Int?,
    isSeries: Boolean
) {
    val text = if (year != null) "$label · $year" else label
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (isSeries) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 8.dp)
    )
}

@Composable
private fun BookshelfGridRow(
    books: List<BookEntity>,
    columns: Int,
    shelfTint: Color,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onBookClick: (BookEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val outlineSubtle = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier) {
        // Strict equal-width row of book covers resting right on the shelf
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            for (slot in 0 until columns) {
                val book = books.getOrNull(slot)
                if (book != null) {
                    ShelfBookCell(
                        book = book,
                        showProgress = showProgress,
                        showSeriesOrderBadge = showSeriesOrderBadge,
                        onClick = { onBookClick(book) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Subtle Monet-tinted bookshelf plank with gentle top bevel and soft shadow
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
        ) {
            val plankHeight = 9.dp.toPx()
            val radius = 5.dp.toPx()

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        outlineSubtle.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = plankHeight - 1.dp.toPx(),
                    endY = size.height
                ),
                topLeft = Offset(8.dp.toPx(), plankHeight - 1.dp.toPx()),
                size = Size((size.width - 16.dp.toPx()).coerceAtLeast(0f), size.height - plankHeight + 1.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        shelfTint.copy(alpha = 0.55f),
                        surfaceHigh
                    ),
                    startY = 0f,
                    endY = plankHeight
                ),
                topLeft = Offset(0f, 0f),
                size = Size(size.width, plankHeight),
                cornerRadius = CornerRadius(radius, radius)
            )

            drawRoundRect(
                color = surfaceHighest.copy(alpha = 0.65f),
                topLeft = Offset(1.dp.toPx(), plankHeight - 2.5.dp.toPx()),
                size = Size((size.width - 2.dp.toPx()).coerceAtLeast(0f), 2.5.dp.toPx()),
                cornerRadius = CornerRadius(radius, radius)
            )

            drawLine(
                color = surfaceLowest.copy(alpha = 0.55f),
                start = Offset(radius, 0.8.dp.toPx()),
                end = Offset(size.width - radius, 0.8.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Strict matching row of concise 1-line book titles underneath the shelf
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            for (slot in 0 until columns) {
                val book = books.getOrNull(slot)
                if (book != null) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ShelfBookCell(
    book: BookEntity,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .shadow(
                elevation = 4.dp,
                shape = coverShape,
                ambientColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.25f),
                spotColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.30f)
            )
            .clip(coverShape)
            .clickable(onClick = onClick)
            .testTag("library_book_card_${book.id}")
    ) {
        BookCoverArt(
            title = book.title,
            author = book.primaryAuthor,
            coverUrl = book.effectiveCoverUrl,
            cornerRadius = 0.dp,
            modifier = Modifier.fillMaxSize()
        )
        if (showSeriesOrderBadge && book.seriesOrder != null) {
            val badgeText = if (book.seriesOrder % 1.0 == 0.0) {
                "#${book.seriesOrder.toInt()}"
            } else {
                "#${book.seriesOrder}"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        if (showProgress && book.pageCount > 0 && book.currentPage > 0) {
            LinearProgressIndicator(
                progress = { book.progressFraction },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
            )
        }
    }
}

@Composable
private fun LibraryHeader(
    hasBooks: Boolean,
    sortOption: SortOption,
    sortMenuExpanded: Boolean,
    onToggleSortMenu: () -> Unit,
    onDismissSortMenu: () -> Unit,
    onSelectSort: (SortOption) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Folio",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (hasBooks) {
            Box {
                IconButton(
                    onClick = onToggleSortMenu,
                    modifier = Modifier.testTag("sort_books_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = stringResource(R.string.cd_sort_books)
                    )
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = onDismissSortMenu
                ) {
                    SortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            leadingIcon = {
                                if (option == sortOption) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            },
                            onClick = { onSelectSort(option) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    onImportCsv: () -> Unit,
    onNavigateToDiscover: () -> Unit,
    onAddManualBook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_library)
    } else {
        null
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_empty_library,
                contentDescription = "Sunlit bookshelf illustration",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.empty_library_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_library_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onImportCsv,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_import_csv_button")
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_import_csv))
            }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onNavigateToDiscover,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_discover_button")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_search_books))
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onAddManualBook,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_add_manual_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_add_manual))
            }
        }
    }
}
