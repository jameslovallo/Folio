package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.RatingPill
import com.example.ui.components.StatusBadge
import com.example.ui.components.moodColor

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

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item(key = "header") {
                LibraryHeader(
                    totalBooks = state.allBooks.size,
                    readCount = state.insights.readCount,
                    readingCount = state.insights.readingCount,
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
                // Currently Reading Expressive Hero Carousel
                if (state.currentlyReading.isNotEmpty() && state.selectedFilter == LibraryFilter.ALL && state.filterQuery.isBlank() && state.selectedMood == null) {
                    item(key = "currently_reading_header") {
                        Text(
                            text = "Currently Reading",
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp)
                        )
                    }
                    item(key = "currently_reading_carousel") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(state.currentlyReading, key = { "reading_${it.id}" }) { book ->
                                CurrentlyReadingHeroCard(
                                    book = book,
                                    onClick = { onBookClick(book) },
                                    onAddTenPages = { onIncrementProgress(book, 10) },
                                    onFinish = { onMarkFinished(book) }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }

                // Inline filter search field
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
                    Spacer(Modifier.height(10.dp))
                }

                // Status Filter Pills
                item(key = "status_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LibraryFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                LibraryFilter.ALL -> state.insights.totalBooks
                                LibraryFilter.READING -> state.insights.readingCount
                                LibraryFilter.TO_READ -> state.insights.toReadCount
                                LibraryFilter.READ -> state.insights.readCount
                                LibraryFilter.DNF -> state.insights.dnfCount
                                LibraryFilter.OWNED -> state.insights.ownedCount
                            }
                            FilterChip(
                                selected = state.selectedFilter == filter,
                                onClick = { onSelectFilter(filter) },
                                label = { Text("${filter.label} · $count") },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                // Active Mood Filter Badge
                item(key = "mood_filter_pill") {
                    AnimatedVisibility(
                        visible = state.selectedMood != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val mood = state.selectedMood.orEmpty()
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = true,
                                onClick = onClearMoodFilter,
                                label = { Text("Mood: ${mood.replaceFirstChar { it.uppercase() }}") },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear mood filter", modifier = Modifier.size(16.dp))
                                },
                                shape = CircleShape
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (state.filteredBooks.isEmpty()) {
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
                                text = "No books match these filters",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onSelectFilter(LibraryFilter.ALL)
                                    onClearMoodFilter()
                                    onFilterQueryChange("")
                                },
                                shape = CircleShape
                            ) {
                                Text("Reset filters")
                            }
                        }
                    }
                } else {
                    items(state.filteredBooks, key = { it.id }) { book ->
                        LibraryBookCard(
                            book = book,
                            onClick = { onBookClick(book) },
                            modifier = Modifier
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                                .animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryHeader(
    totalBooks: Int,
    readCount: Int,
    readingCount: Int,
    sortOption: SortOption,
    sortMenuExpanded: Boolean,
    onToggleSortMenu: () -> Unit,
    onDismissSortMenu: () -> Unit,
    onSelectSort: (SortOption) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.hero_kicker),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Folio",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (totalBooks > 0) {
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
        if (totalBooks > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$totalBooks books · $readCount read · $readingCount reading",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

@Composable
private fun CurrentlyReadingHeroCard(
    book: BookEntity,
    onClick: () -> Unit,
    onAddTenPages: () -> Unit,
    onFinish: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .width(308.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
            .testTag("reading_hero_card_${book.id}"),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    BookCoverArt(
                        title = book.title,
                        author = book.primaryAuthor,
                        coverUrl = book.effectiveCoverUrl,
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .width(72.dp)
                            .height(106.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusBadge(status = ReadStatus.CURRENTLY_READING)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = book.primaryAuthor,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = book.formatEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f)
                        )
                    }
                }

                if (book.pageCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExpressiveWavyProgressBar(
                            progress = book.progressFraction,
                            activeColor = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Page ${book.currentPage} of ${book.pageCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "${(book.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (book.pageCount > 0 && book.currentPage < book.pageCount) {
                        FilledTonalButton(
                            onClick = onAddTenPages,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+10 pages", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onFinish,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Finish", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryBookCard(
    book: BookEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("library_book_card_${book.id}"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            BookCoverArt(
                title = book.title,
                author = book.primaryAuthor,
                coverUrl = book.effectiveCoverUrl,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .width(66.dp)
                    .height(98.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusBadge(status = book.statusEnum)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (book.owned) {
                            Icon(
                                imageVector = Icons.Rounded.Inventory2,
                                contentDescription = "Owned",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        book.starRating?.takeIf { it > 0.0 }?.let { RatingPill(rating = it) }
                    }
                }

                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = buildString {
                        append(book.primaryAuthor)
                        book.firstPublishYear?.let { append(" · $it") }
                        append(" · ${book.formatEnum.label}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (book.moodList.isNotEmpty() || book.paceEnum != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        book.moodList.take(3).forEach { mood ->
                            val c = moodColor(mood)
                            Surface(
                                shape = CircleShape,
                                color = c.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = mood.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        book.paceEnum?.let { pace ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = "${pace.label} pace",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (book.statusEnum == ReadStatus.CURRENTLY_READING && book.pageCount > 0) {
                    ExpressiveWavyProgressBar(
                        progress = book.progressFraction,
                        animateWave = false,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}
