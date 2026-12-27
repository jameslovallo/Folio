package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import com.example.ui.SearchUiState
import com.example.ui.components.BookCoverArt
import com.example.ui.components.LocalSearchResultCard
import com.example.ui.components.OnlineSearchResultCard
import com.example.ui.components.SearchBookPreviewSheet
import java.util.Locale

internal data class ShelfGroup(
    val key: String,
    val title: String,
    val authorSummary: String?,
    val isSeries: Boolean,
    val books: List<BookEntity>
)

// Fixed plant order: shelves cycle through this list from top to bottom.
private val shelfPlantDrawables = listOf(
    R.drawable.plant_echeveria,
    R.drawable.plant_aloe,
    R.drawable.plant_cactus,
    R.drawable.plant_jade,
    R.drawable.plant_pearls,
    R.drawable.plant_haworthia,
    R.drawable.plant_prickly_pear,
    R.drawable.plant_burros_tail,
    R.drawable.plant_panda,
    R.drawable.plant_snake,
    R.drawable.plant_paddle,
    R.drawable.plant_moon_cactus
)

@Composable
fun LibraryScreen(
    books: List<BookEntity>,
    isSearchActive: Boolean,
    searchQuery: String,
    searchState: SearchUiState,
    previewDescription: String,
    isLoadingDescription: Boolean,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onLoadWorkDescription: (String) -> Unit,
    onAddSearchResult: (SearchBookResult, ReadStatus, BookFormat, Boolean) -> Unit,
    onBookClick: (BookEntity) -> Unit,
    onBookLongClick: (BookEntity) -> Unit,
    onMatchSeries: (books: List<BookEntity>, targetSeries: String, targetSeriesId: String) -> Unit,
    onCoverLoadFailed: (BookEntity) -> Unit,
    onAddManualBook: () -> Unit,
    onImportCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var previewBook by remember { mutableStateOf<SearchBookResult?>(null) }
    var matchSeriesKey by remember { mutableStateOf<String?>(null) }
    val allLibraryShelves = remember(books) {
        groupBySeriesShelves(books = books, libraryContext = books)
    }

    BackHandler(enabled = isSearchActive) {
        focusManager.clearFocus()
        onCloseSearch()
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive && searchQuery.isBlank()) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val readingBooks = remember(books) {
        books
            .filter { it.statusEnum == ReadStatus.CURRENTLY_READING }
            .sortedByDescending { it.updatedAt }
    }
    val toReadShelves = remember(books) {
        groupBySeriesShelves(
            books = books.filter { it.statusEnum == ReadStatus.TO_READ },
            libraryContext = books
        )
    }
    val readShelves = remember(books) {
        groupBySeriesShelves(
            books = books.filter { it.statusEnum == ReadStatus.READ },
            libraryContext = books
        )
    }
    // Plants follow one fixed sequence down the page, restarting after the last one.
    val shelfPlantIndices = remember(readingBooks, toReadShelves, readShelves) {
        val shelfKeys = buildList {
            if (readingBooks.isNotEmpty()) add("shelf_reading")
            toReadShelves.forEach { add("to_read_${it.key}") }
            readShelves.forEach { add("read_${it.key}") }
        }
        shelfKeys.withIndex().associate { (index, key) ->
            key to (index % shelfPlantDrawables.size)
        }
    }

    val localSearchResults = remember(books, searchQuery, isSearchActive) {
        if (!isSearchActive || searchQuery.isBlank()) {
            emptyList()
        } else {
            filterLocalSearchBooks(books, searchQuery)
        }
    }

    val existingKeys = remember(books) {
        books.mapNotNull { it.openLibraryKey.takeIf { k -> k.isNotBlank() } }.toSet()
    }
    val existingIsbns = remember(books) {
        books.mapNotNull { it.isbnUid.takeIf { i -> i.isNotBlank() }?.lowercase(Locale.US) }.toSet()
    }

    val unifiedShelfTint = MaterialTheme.colorScheme.secondaryContainer

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val coverWidth = if (maxWidth >= 600.dp) 120.dp else 104.dp

        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            // Extra bottom padding lets the last shelf scroll clear of the
            // system drag handle while content still draws behind it.
            contentPadding = PaddingValues(bottom = 104.dp + navBarBottom)
        ) {
            item(key = "header") {
                AnimatedContent(
                    targetState = isSearchActive,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "library_header"
                ) { searching ->
                    if (searching) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text(stringResource(R.string.search_hint)) },
                                leadingIcon = {
                                    IconButton(
                                        onClick = {
                                            focusManager.clearFocus()
                                            onCloseSearch()
                                        },
                                        modifier = Modifier.testTag("library_search_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.cd_back)
                                        )
                                    }
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { onSearchQueryChange("") },
                                            modifier = Modifier.testTag("library_search_clear_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.cd_clear_search)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = CircleShape,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        focusManager.clearFocus()
                                        onSubmitSearch(null)
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("library_search_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 20.dp,
                                    end = 12.dp,
                                    top = 18.dp,
                                    bottom = 12.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Folio",
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onOpenSearch,
                                    modifier = Modifier.testTag("library_search_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.action_search_books),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = onOpenAccount,
                                    modifier = Modifier.testTag("library_account_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountCircle,
                                        contentDescription = "Account and StoryGraph",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isSearchActive) {
                if (searchQuery.isBlank() && searchState is SearchUiState.Idle) {
                    item(key = "search_idle_hint") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Search your library or online",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Find books on your shelves first, then browse Open Library by title, author, series, or ISBN.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    // 1. Local library results FIRST
                    if (localSearchResults.isNotEmpty()) {
                        item(key = "local_results_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "In Your Library",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${localSearchResults.size} ${if (localSearchResults.size == 1) "book" else "books"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(
                            items = localSearchResults,
                            key = { "local_${it.id}" }
                        ) { book ->
                            LocalSearchResultCard(
                                book = book,
                                onClick = {
                                    focusManager.clearFocus()
                                    onBookClick(book)
                                },
                                onLongClick = {
                                    focusManager.clearFocus()
                                    onBookLongClick(book)
                                },
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // 2. API / Online results SECOND
                    item(key = "online_results_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = if (localSearchResults.isNotEmpty()) 16.dp else 6.dp,
                                    bottom = 6.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val heading = if (searchState is SearchUiState.Success && searchState.isSeriesMode) {
                                "${searchState.query} · Reading Order"
                            } else {
                                "Online Results"
                            }
                            Text(
                                text = heading,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (searchState is SearchUiState.Success && searchState.results.isNotEmpty()) {
                                Text(
                                    text = "${searchState.results.size} ${if (searchState.results.size == 1) "result" else "results"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    when (searchState) {
                        SearchUiState.Idle -> {
                            item(key = "online_typing_hint") {
                                Text(
                                    text = "Type at least 2 characters to search online.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                                )
                            }
                        }

                        SearchUiState.Loading -> {
                            item(key = "online_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 20.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Searching Open Library…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        is SearchUiState.Error -> {
                            item(key = "online_error") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = searchState.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { onSubmitSearch(null) },
                                            shape = CircleShape
                                        ) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }

                        is SearchUiState.Success -> {
                            if (searchState.results.isEmpty()) {
                                item(key = "online_no_results") {
                                    Text(
                                        text = if (localSearchResults.isEmpty()) {
                                            "No local or online results for \"${searchState.query}\"."
                                        } else {
                                            "No additional online results for \"${searchState.query}\"."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                                    )
                                }
                            } else {
                                items(
                                    items = searchState.results,
                                    key = { "online_${it.key}_${it.isbn}_${it.seriesOrder}_${it.title}" }
                                ) { result ->
                                    val inLibrary = existingKeys.contains(result.key) ||
                                        (result.isbn.isNotBlank() && existingIsbns.contains(result.isbn.lowercase(Locale.US)))
                                    OnlineSearchResultCard(
                                        result = result,
                                        inLibrary = inLibrary,
                                        showSeriesOrder = searchState.isSeriesMode,
                                        onClick = {
                                            focusManager.clearFocus()
                                            previewBook = result
                                        },
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (books.isEmpty()) {
                item(key = "empty_library") {
                    EmptyLibraryCard(
                        onImportCsv = onImportCsv,
                        onOpenSearch = onOpenSearch,
                        onAddManualBook = onAddManualBook,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
            } else {
                // 1. Reading: all current reads combined on a single scrolling shelf, sorted by recently opened
                if (readingBooks.isNotEmpty()) {
                    item(key = "section_reading_header") {
                        SectionHeading(
                            title = "Reading",
                            topPadding = 20.dp
                        )
                    }
                    item(key = "shelf_reading") {
                        ScrollingBookshelf(
                            books = readingBooks,
                            coverWidth = coverWidth,
                            shelfTint = unifiedShelfTint,
                            title = null,
                            authorSummary = null,
                            isSeries = false,
                            showProgress = true,
                            showSeriesOrderBadge = false,
                            plantIndex = shelfPlantIndices["shelf_reading"] ?: 0,
                            onBookClick = onBookClick,
                            onBookLongClick = onBookLongClick,
                            onCoverLoadFailed = onCoverLoadFailed,
                            modifier = Modifier.padding(bottom = 30.dp)
                        )
                    }
                }

                // 2. To Read: grouped directly by series (alphabetically), Standalone shelf last
                if (toReadShelves.isNotEmpty()) {
                    item(key = "section_to_read_header") {
                        SectionHeading(
                            title = "To Read",
                            topPadding = if (readingBooks.isEmpty()) 4.dp else 14.dp
                        )
                    }
                    items(
                        items = toReadShelves,
                        key = { shelf -> "to_read_shelf_${shelf.key}" }
                    ) { shelf ->
                        ScrollingBookshelf(
                            books = shelf.books,
                            coverWidth = coverWidth,
                            shelfTint = unifiedShelfTint,
                            title = shelf.title,
                            authorSummary = shelf.authorSummary,
                            isSeries = shelf.isSeries,
                            showProgress = false,
                            showSeriesOrderBadge = shelf.isSeries,
                            plantIndex = shelfPlantIndices["to_read_${shelf.key}"] ?: 0,
                            onBookClick = onBookClick,
                            onBookLongClick = onBookLongClick,
                            onSeriesLongClick = if (shelf.isSeries) {
                                { matchSeriesKey = shelf.key }
                            } else {
                                null
                            },
                            onCoverLoadFailed = onCoverLoadFailed,
                            modifier = Modifier.padding(bottom = 30.dp)
                        )
                    }
                }

                // 3. Read: same series-first scrolling shelf layout
                if (readShelves.isNotEmpty()) {
                    item(key = "section_read_header") {
                        SectionHeading(
                            title = "Read",
                            topPadding = if (readingBooks.isEmpty() && toReadShelves.isEmpty()) 4.dp else 14.dp
                        )
                    }
                    items(
                        items = readShelves,
                        key = { shelf -> "read_shelf_${shelf.key}" }
                    ) { shelf ->
                        ScrollingBookshelf(
                            books = shelf.books,
                            coverWidth = coverWidth,
                            shelfTint = unifiedShelfTint,
                            title = shelf.title,
                            authorSummary = shelf.authorSummary,
                            isSeries = shelf.isSeries,
                            showProgress = false,
                            showSeriesOrderBadge = shelf.isSeries,
                            plantIndex = shelfPlantIndices["read_${shelf.key}"] ?: 0,
                            onBookClick = onBookClick,
                            onBookLongClick = onBookLongClick,
                            onSeriesLongClick = if (shelf.isSeries) {
                                { matchSeriesKey = shelf.key }
                            } else {
                                null
                            },
                            onCoverLoadFailed = onCoverLoadFailed,
                            modifier = Modifier.padding(bottom = 30.dp)
                        )
                    }
                }
            }
        }
    }

    matchSeriesKey?.let { sourceKey ->
        val sourceShelf = allLibraryShelves.firstOrNull { it.key == sourceKey }
        val targetShelves = allLibraryShelves.filter { it.isSeries && it.key != sourceKey }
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

    previewBook?.let { selected ->
        LaunchedEffect(selected.key) {
            onLoadWorkDescription(selected.key)
        }
        SearchBookPreviewSheet(
            book = selected,
            description = previewDescription,
            isLoadingDescription = isLoadingDescription,
            onDismiss = { previewBook = null },
            onAdd = { status, format, owned ->
                onAddSearchResult(selected, status, format, owned)
                previewBook = null
            }
        )
    }
}

internal fun filterLocalSearchBooks(books: List<BookEntity>, query: String): List<BookEntity> {
    val q = query.trim().lowercase(Locale.US)
    if (q.isEmpty()) return emptyList()
    return books.filter { book ->
        book.title.lowercase(Locale.US).contains(q) ||
            book.authors.lowercase(Locale.US).contains(q) ||
            book.series.lowercase(Locale.US).contains(q) ||
            book.isbnUid.lowercase(Locale.US).contains(q) ||
            book.tags.lowercase(Locale.US).contains(q) ||
            book.moods.lowercase(Locale.US).contains(q)
    }.sortedWith(
        compareBy<BookEntity>(
            {
                when {
                    it.title.lowercase(Locale.US).startsWith(q) -> 0
                    it.series.lowercase(Locale.US).startsWith(q) -> 1
                    it.authors.lowercase(Locale.US).contains(q) -> 2
                    else -> 3
                }
            },
            { it.seriesOrder ?: Double.MAX_VALUE },
            { it.firstPublishYear ?: Int.MAX_VALUE },
            { it.title.lowercase(Locale.US) }
        )
    )
}

/**
 * Groups books strictly by series (one horizontal scrolling shelf per unique series per section),
 * sorted alphabetically by series title (ignoring leading articles). Standalone books sit on one
 * trailing "Standalone" shelf sorted by author, release year, then title.
 */
internal fun groupBySeriesShelves(
    books: List<BookEntity>,
    libraryContext: List<BookEntity> = books
): List<ShelfGroup> {
    if (books.isEmpty()) return emptyList()

    // Identify parent series & franchise colon prefixes across the full library (e.g. "Halo" across 35 "Halo: ..." books)
    val knownParentSeries = linkedMapOf<String, String>()
    libraryContext.forEach { b ->
        val s = b.series.trim()
        if (s.isNotEmpty() && !s.contains(':')) {
            val norm = normalizeSeriesKey(s)
            if (norm.isNotEmpty()) {
                knownParentSeries.putIfAbsent(norm, s)
            }
        }
    }

    val colonPrefixCounts = mutableMapOf<String, MutableList<String>>()
    libraryContext.forEach { b ->
        val prefix = extractLibraryFranchisePrefix(b.title) ?: return@forEach
        val norm = normalizeSeriesKey(prefix)
        if (norm.isNotEmpty()) {
            colonPrefixCounts.getOrPut(norm) { mutableListOf() }.add(prefix)
        }
    }
    colonPrefixCounts.forEach { (norm, rawPrefixes) ->
        if (rawPrefixes.size >= 3 && norm !in knownParentSeries) {
            knownParentSeries[norm] = rawPrefixes
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }?.key
                ?: rawPrefixes.first()
        }
    }

    fun resolveEffectiveSeries(book: BookEntity): Pair<String, String> {
        val rawSeries = book.series.trim()
        val rawId = book.seriesId.trim()
        if (rawSeries.isNotEmpty()) {
            // Collapse sub-series like "Halo: The Forerunner Saga" -> "Halo" when "Halo" is a known parent series
            val seriesPrefix = extractLibraryFranchisePrefix(rawSeries)
            val normPrefix = seriesPrefix?.let { normalizeSeriesKey(it) }
            if (normPrefix != null && normPrefix in knownParentSeries) {
                return knownParentSeries[normPrefix]!! to ""
            }
            return rawSeries to rawId
        }
        if (rawId.isNotEmpty()) {
            return rawSeries to rawId
        }
        // Group untagged franchise titles like "Halo: Fractures" or "Halo: Parasite's Wake" into their parent shelf
        val titlePrefix = extractLibraryFranchisePrefix(book.title)
        val normTitlePrefix = titlePrefix?.let { normalizeSeriesKey(it) }
        if (normTitlePrefix != null && normTitlePrefix in knownParentSeries) {
            return knownParentSeries[normTitlePrefix]!! to ""
        }
        return "" to ""
    }

    val resolvedPairs = books.map { book -> book to resolveEffectiveSeries(book) }
    val seriesEntries = resolvedPairs.filter { (_, pair) -> pair.first.isNotBlank() || pair.second.isNotBlank() }
    val standaloneBooks = resolvedPairs.filter { (_, pair) -> pair.first.isBlank() && pair.second.isBlank() }.map { it.first }

    // Bridge seriesIds to their normalized names so entries that only have an id
    // still join the shelf with the same series name.
    val idToNormName = mutableMapOf<String, String>()
    seriesEntries.forEach { (_, pair) ->
        val normName = normalizeSeriesKey(pair.first)
        val cleanId = pair.second.trim().uppercase(Locale.US)
        if (normName.isNotEmpty() && cleanId.isNotEmpty()) {
            idToNormName.putIfAbsent(cleanId, normName)
        }
    }

    // Group by the normalized series name, not by seriesId. Books in one series
    // sometimes have different ids (or none), and that must not split the shelf.
    val groupedSeries = seriesEntries.groupBy { (_, pair) ->
        val cleanId = pair.second.trim().uppercase(Locale.US)
        val normName = normalizeSeriesKey(pair.first)
        when {
            normName.isNotEmpty() -> "series_name:$normName"
            cleanId.isNotEmpty() -> "series_name:${idToNormName[cleanId] ?: cleanId}"
            else -> "series_raw:${pair.first.trim().lowercase(Locale.US)}"
        }
    }

    val shelves = mutableListOf<ShelfGroup>()

    groupedSeries.forEach { (seriesKey, entries) ->
        val groupBooks = entries.map { it.first }
        val displaySeriesLabel = entries
            .map { it.second.first.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .firstOrNull()?.key ?: "Series"

        val orderedBooks = groupBooks.sortedWith(
            compareBy<BookEntity>(
                { it.seriesOrder ?: Double.MAX_VALUE },
                { it.firstPublishYear ?: Int.MAX_VALUE },
                { it.title.lowercase(Locale.US) }
            )
        )

        shelves.add(
            ShelfGroup(
                key = seriesKey,
                title = displaySeriesLabel,
                authorSummary = formatSeriesAuthors(orderedBooks),
                isSeries = true,
                books = orderedBooks
            )
        )
    }

    shelves.sortBy { normalizeSortTitle(it.title) }

    if (standaloneBooks.isNotEmpty()) {
        val orderedStandalones = standaloneBooks.sortedWith(
            compareBy<BookEntity>(
                { it.primaryAuthor.trim().lowercase(Locale.US) },
                { it.firstPublishYear ?: Int.MAX_VALUE },
                { it.title.lowercase(Locale.US) }
            )
        )
        shelves.add(
            ShelfGroup(
                key = "standalone",
                title = "Standalone",
                authorSummary = null,
                isSeries = false,
                books = orderedStandalones
            )
        )
    }

    return shelves
}

/**
 * Formats author attribution for a series shelf:
 * - 1 distinct author -> that author's name (e.g. "Brandon Sanderson")
 * - 2 distinct authors -> both listed (e.g. "Brandon Sanderson, Janci Patterson")
 * - 3+ distinct authors -> "Various"
 */
internal fun formatSeriesAuthors(books: List<BookEntity>): String? {
    val distinctByLower = linkedMapOf<String, String>()
    books.forEach { book ->
        book.authors
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("Unknown Author", ignoreCase = true) }
            .forEach { author ->
                val key = author.lowercase(Locale.US)
                distinctByLower.putIfAbsent(key, author)
            }
    }
    val authors = distinctByLower.values.toList()
    return when {
        authors.isEmpty() -> null
        authors.size == 1 -> authors[0]
        authors.size == 2 -> "${authors[0]}, ${authors[1]}"
        else -> "Various"
    }
}

private fun normalizeSeriesKey(raw: String): String =
    raw.trim()
        .lowercase(Locale.US)
        .replace(Regex("\\s*[;,(]?\\s*(book|vol\\.?|volume|#)\\s*\\d+.*$"), "")
        .replace(Regex("^(the|a|an)\\s+"), "")
        .replace(Regex("[^a-z0-9\\s]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

private val LIBRARY_IGNORED_PREFIXES = setOf(
    "the", "a", "an", "part", "book", "vol", "volume", "chapter", "guide", "study"
)

private fun extractLibraryFranchisePrefix(raw: String): String? {
    val colonIdx = raw.indexOf(':')
    if (colonIdx <= 0) return null
    val prefix = raw.substring(0, colonIdx).trim()
    val words = prefix.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (prefix.length < 3 || words.isEmpty() || words.size > 3) return null
    if (prefix.lowercase(Locale.US) in LIBRARY_IGNORED_PREFIXES) return null
    return prefix
}

private fun normalizeSortTitle(raw: String): String =
    raw.trim()
        .lowercase(Locale.US)
        .replace(Regex("^(the|a|an)\\s+"), "")
        .trim()

@Composable
private fun SectionHeading(
    title: String,
    topPadding: Dp
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = topPadding,
            bottom = 24.dp
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ScrollingBookshelf(
    books: List<BookEntity>,
    coverWidth: Dp,
    shelfTint: Color,
    title: String?,
    authorSummary: String?,
    isSeries: Boolean,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onBookClick: (BookEntity) -> Unit,
    onBookLongClick: (BookEntity) -> Unit,
    onCoverLoadFailed: (BookEntity) -> Unit,
    onSeriesLongClick: (() -> Unit)? = null,
    plantIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val outlineSubtle = MaterialTheme.colorScheme.outlineVariant
    // In dark theme the plank shares the series-order ribbon surface tone and
    // is lit from above with a small top-to-bottom gradient and soft highlight.
    val darkShelf = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ribbonSurface = MaterialTheme.colorScheme.primaryContainer
    val shelfTopColor =
        if (darkShelf) lerp(ribbonSurface, surfaceHighest, 0.22f) else shelfTint.copy(alpha = 0.58f)
    val shelfBottomColor =
        if (darkShelf) lerp(ribbonSurface, surfaceHigh, 0.18f) else surfaceHigh
    val shelfHighlightColor =
        if (darkShelf) lerp(ribbonSurface, Color.White, 0.18f) else surfaceHighest.copy(alpha = 0.65f)
    val shelfEdgeColor = surfaceLowest.copy(alpha = 0.55f)
    val shelfShadowColor = outlineSubtle.copy(alpha = 0.28f)
    // One fixed shelf height for every shelf (2:3 book shape) so shelves
    // never move while a row scrolls past covers with other aspect ratios.
    val shelfBookHeight = coverWidth * 1.5f

    Column(modifier = modifier.fillMaxWidth()) {
        // Horizontal scrolling row of pure book covers extending to screen edges while keeping initial offset (16.dp + 10.dp)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val horizontalPadding = 26.dp
            val bookGap = 12.dp
            val plantSize = 84.dp
            val plantGap = 16.dp
            val plantEndPadding = 24.dp
            val booksWidth = horizontalPadding * 2 +
                coverWidth * books.size +
                bookGap * (books.size - 1).coerceAtLeast(0)
            val showPlant = books.size in 1..2 &&
                (maxWidth - booksWidth) >= (plantSize + plantGap + plantEndPadding)

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(shelfBookHeight),
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(bookGap),
                verticalAlignment = Alignment.Bottom
            ) {
                items(items = books, key = { it.id }) { book ->
                    ShelfBookCell(
                        book = book,
                        showProgress = showProgress,
                        showSeriesOrderBadge = showSeriesOrderBadge,
                        onClick = { onBookClick(book) },
                        onLongClick = { onBookLongClick(book) },
                        onCoverLoadFailed = { onCoverLoadFailed(book) },
                        // Width and slot height are fixed; the cover fits inside the slot.
                        shelfHeight = shelfBookHeight,
                        modifier = Modifier.width(coverWidth)
                    )
                }
            }

            if (showPlant) {
                Image(
                    painter = painterResource(shelfPlantDrawables[plantIndex]),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = plantEndPadding)
                        .size(plantSize)
                        .testTag("shelf_plant")
                )
            }
        }

        // Subtle Monet-tinted bookshelf plank with beveled highlight and soft drop shadow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(16.dp)
        ) {
            // Taller canvas draws the shadow past the 16dp layout slot without
            // changing spacing.
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .requiredHeight(28.dp)
                    .align(Alignment.TopStart)
            ) {
                val plankHeight = 9.dp.toPx()
                val radius = 4.dp.toPx()
                val highlightHeight = 2.5.dp.toPx()

                // Soft shadow sits strictly below the plank and fades out below
                // the shelf without taking layout space.
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            shelfShadowColor,
                            Color.Transparent
                        ),
                        startY = plankHeight,
                        endY = size.height
                    ),
                    topLeft = Offset(8.dp.toPx(), plankHeight),
                    size = Size(
                        (size.width - 16.dp.toPx()).coerceAtLeast(0f),
                        (size.height - plankHeight).coerceAtLeast(0f)
                    )
                )

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            shelfTopColor,
                            shelfBottomColor
                        ),
                        startY = 0f,
                        endY = plankHeight
                    ),
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, plankHeight),
                    cornerRadius = CornerRadius(radius, radius)
                )

                // Highlight band clipped to the plank shape so its top corners
                // follow the same radius.
                val plankPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = plankHeight,
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    )
                }
                clipPath(plankPath) {
                    // Top band with rounded top corners and square bottom corners.
                    drawRect(
                        color = shelfHighlightColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width, highlightHeight)
                    )
                }

                // The dark shelf has no bottom edge line so its base stays solid.
                if (!darkShelf) {
                    drawLine(
                        color = shelfEdgeColor,
                        start = Offset(radius, 0.8.dp.toPx()),
                        end = Offset(size.width - radius, 0.8.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
        }

        // Shelf text label BELOW the plank (never below individual books)
        if (!title.isNullOrBlank()) {
            val titleColor = if (isSeries) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val metaColor = MaterialTheme.colorScheme.onSurfaceVariant

            val labelText = buildAnnotatedString {
                withStyle(SpanStyle(color = titleColor)) {
                    append(title)
                }
                if (!authorSummary.isNullOrBlank()) {
                    // The separator takes the trailing (author) color.
                    withStyle(SpanStyle(color = metaColor)) {
                        append("  \u2022  ")
                        append(authorSummary)
                    }
                }
            }

            Text(
                text = labelText,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onSeriesLongClick != null) {
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = {}, onLongClick = onSeriesLongClick)
                        .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 6.dp)
                        .testTag("series_shelf_label")
                } else {
                    Modifier.padding(
                        start = 24.dp,
                        end = 24.dp,
                        top = 2.dp
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfBookCell(
    book: BookEntity,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCoverLoadFailed: () -> Unit,
    shelfHeight: Dp,
    modifier: Modifier = Modifier
) {
    val coverShape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier.height(shelfHeight),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .clip(coverShape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .testTag("library_book_card_${book.id}")
        ) {
            BookCoverArt(
                title = book.title,
                author = book.primaryAuthor,
                coverUrl = book.effectiveCoverUrl,
                cornerRadius = 0.dp,
                onImageError = onCoverLoadFailed,
                modifier = Modifier.fillMaxWidth()
            )
            if (showSeriesOrderBadge && book.seriesOrder != null) {
                SeriesBookmarkRibbon(
                    seriesOrder = book.seriesOrder,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 7.dp)
                )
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
}

private val BookmarkRibbonShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val notchDepth = (h * 0.24f).coerceAtMost(w * 0.42f)
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h)
    lineTo(w / 2f, h - notchDepth)
    lineTo(0f, h)
    close()
}

@Composable
private fun SeriesBookmarkRibbon(
    seriesOrder: Double,
    modifier: Modifier = Modifier
) {
    val label = if (seriesOrder % 1.0 == 0.0) {
        seriesOrder.toInt().toString()
    } else {
        seriesOrder.toString()
    }
    // Saturated container surface with its matching content color, no border.
    val ribbonFill = MaterialTheme.colorScheme.primaryContainer
    val ribbonContent = MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .shadow(
                elevation = 3.dp,
                shape = BookmarkRibbonShape,
                ambientColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f),
                spotColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.40f)
            )
            .clip(BookmarkRibbonShape)
            .background(ribbonFill)
            .widthIn(min = 24.dp)
            .padding(start = 5.dp, end = 5.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = ribbonContent,
            maxLines = 1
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
private fun EmptyLibraryCard(
    onImportCsv: () -> Unit,
    onOpenSearch: () -> Unit,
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
                onClick = onOpenSearch,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("empty_search_button")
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
