package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
import com.example.ui.components.ShelfPlank
import com.example.ui.components.shelfPlantDrawables
import java.util.Locale

internal data class ShelfGroup(
    val key: String,
    val title: String,
    val authorSummary: String?,
    val isSeries: Boolean,
    val books: List<BookEntity>
)

private data class HeaderSectionSpec(
    val key: String,
    val title: String,
    val itemIndex: Int,
    val topPaddingPx: Int
)

private data class HeaderTitleTransition(
    val outgoingTitle: String,
    val incomingTitle: String,
    val progress: Float,
    val rawTextTopPx: Int,
    val collapseProgress: Float = 0f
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
    onSearchBookClick: (BookEntity) -> Unit,
    onBookStatusChange: (BookEntity, ReadStatus) -> Unit,
    onMatchSeries: (books: List<BookEntity>, targetSeries: String, targetSeriesId: String) -> Unit,
    onCoverLoadFailed: (BookEntity) -> Unit,
    onImportLocalFolder: () -> Unit,
    onImportStoryGraphCsv: () -> Unit,
    onImportGoodreadsCsv: () -> Unit,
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

    val existingIsbns = remember(books) {
        books.mapNotNull { it.isbnUid.takeIf { i -> i.isNotBlank() }?.lowercase(Locale.US) }.toSet()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val coverWidth = if (maxWidth >= 600.dp) 120.dp else 104.dp
        val density = LocalDensity.current
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val libraryListState = rememberLazyListState()
        val searchListState = rememberLazyListState()
        val expandedHeaderHeight = 72.dp
        val collapsedHeaderHeight = 56.dp
        val expandedHeaderHeightPx = with(density) { expandedHeaderHeight.roundToPx() }
        val collapsedHeaderHeightPx = with(density) { collapsedHeaderHeight.roundToPx() }
        val headingLineHeightPx = with(density) { MaterialTheme.typography.headlineMedium.lineHeight.roundToPx() }

        val readingTopPad = 20.dp
        val nextSectionTopPad = 14.dp
        val firstSectionTopPad = 4.dp
        val readingTopPadPx = with(density) { readingTopPad.roundToPx() }
        val nextSectionTopPadPx = with(density) { nextSectionTopPad.roundToPx() }
        val firstSectionTopPadPx = with(density) { firstSectionTopPad.roundToPx() }

        val headerSections = remember(
            readingBooks.isNotEmpty(),
            toReadShelves.size,
            readShelves.size,
            readingTopPadPx,
            nextSectionTopPadPx,
            firstSectionTopPadPx
        ) {
            buildList {
                var idx = 0
                if (readingBooks.isNotEmpty()) {
                    add(HeaderSectionSpec("section_reading_header", "Reading", idx, readingTopPadPx))
                    idx += 2
                }
                if (toReadShelves.isNotEmpty()) {
                    val pad = if (readingBooks.isEmpty()) firstSectionTopPadPx else nextSectionTopPadPx
                    add(HeaderSectionSpec("section_to_read_header", "To Read", idx, pad))
                    idx += 1 + toReadShelves.size
                }
                if (readShelves.isNotEmpty()) {
                    val pad = if (readingBooks.isEmpty() && toReadShelves.isEmpty()) firstSectionTopPadPx else nextSectionTopPadPx
                    add(HeaderSectionSpec("section_read_header", "Read", idx, pad))
                }
            }
        }

        val headerTransition by remember(headerSections, collapsedHeaderHeightPx, headingLineHeightPx) {
            derivedStateOf {
                val visibleByKey = libraryListState.layoutInfo.visibleItemsInfo.associateBy { it.key }
                val firstIdx = libraryListState.firstVisibleItemIndex
                val collapsedCenteredTop = ((collapsedHeaderHeightPx - headingLineHeightPx) / 2).coerceAtLeast(0)
                val pushDistance = (collapsedHeaderHeightPx - collapsedCenteredTop).coerceAtLeast(1)

                var activePos = -1
                var activeTextTop = Int.MIN_VALUE
                for (i in headerSections.indices) {
                    val spec = headerSections[i]
                    val visible = visibleByKey[spec.key]
                    if (visible != null) {
                        val textTop = visible.offset + spec.topPaddingPx
                        if (textTop <= 0) {
                            activePos = i
                            activeTextTop = textTop
                        }
                    } else if (spec.itemIndex < firstIdx) {
                        activePos = i
                        activeTextTop = Int.MIN_VALUE
                    }
                }

                if (activePos < 0) {
                    HeaderTitleTransition(
                        outgoingTitle = "Folio",
                        incomingTitle = "Folio",
                        progress = 1f,
                        rawTextTopPx = Int.MAX_VALUE,
                        collapseProgress = 0f
                    )
                } else {
                    val prev = if (activePos == 0) "Folio" else headerSections[activePos - 1].title
                    val curr = headerSections[activePos].title
                    val progress = if (activeTextTop == Int.MIN_VALUE) {
                        1f
                    } else {
                        ((-activeTextTop).toFloat() / pushDistance.toFloat()).coerceIn(0f, 1f)
                    }
                    HeaderTitleTransition(
                        outgoingTitle = prev,
                        incomingTitle = curr,
                        progress = progress,
                        rawTextTopPx = activeTextTop,
                        collapseProgress = if (activePos == 0) progress else 1f
                    )
                }
            }
        }

        val showHeaderDivider by remember(isSearchActive, books.isEmpty()) {
            derivedStateOf {
                if (isSearchActive) {
                    searchListState.firstVisibleItemIndex > 0 || searchListState.firstVisibleItemScrollOffset > 0
                } else if (books.isEmpty()) {
                    false
                } else {
                    val scrolled = libraryListState.firstVisibleItemIndex > 0 || libraryListState.firstVisibleItemScrollOffset > 0
                    val straddling = headerTransition.rawTextTopPx in (-headingLineHeightPx)..0
                    scrolled && !straddling
                }
            }
        }
        val dividerAlpha by animateFloatAsState(
            targetValue = if (showHeaderDivider) 0.45f else 0f,
            label = "library_header_divider"
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
        ) {
            LibraryFixedHeader(
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                transition = if (books.isEmpty()) {
                    HeaderTitleTransition("Folio", "Folio", 1f, Int.MAX_VALUE, collapseProgress = 0f)
                } else {
                    headerTransition
                },
                collapsedHeaderHeight = collapsedHeaderHeight,
                expandedHeaderHeightPx = expandedHeaderHeightPx,
                collapsedHeaderHeightPx = collapsedHeaderHeightPx,
                headingLineHeightPx = headingLineHeightPx,
                focusRequester = focusRequester,
                onSearchQueryChange = onSearchQueryChange,
                onSubmitSearch = {
                    focusManager.clearFocus()
                    onSubmitSearch(null)
                },
                onCloseSearch = {
                    focusManager.clearFocus()
                    onCloseSearch()
                },
                onOpenSearch = onOpenSearch,
                onOpenAccount = onOpenAccount,
                dividerAlpha = dividerAlpha
            )

            if (!isSearchActive && books.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp)
                        .padding(bottom = 32.dp + navBarBottom),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyLibraryContent(
                        onImportLocalFolder = onImportLocalFolder,
                        onImportStoryGraphCsv = onImportStoryGraphCsv,
                        onImportGoodreadsCsv = onImportGoodreadsCsv,
                        modifier = Modifier.widthIn(max = 420.dp)
                    )
                }
            } else if (isSearchActive) {
                LazyColumn(
                    state = searchListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp + navBarBottom)
                ) {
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
                                    onSearchBookClick(book)
                                },
                                onLongClick = {
                                    focusManager.clearFocus()
                                    onSearchBookClick(book)
                                },
                                modifier = Modifier.padding(vertical = 6.dp)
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
                                    OnlineSearchResultCard(
                                        result = result,
                                        showSeriesOrder = searchState.isSeriesMode,
                                        onClick = {
                                            focusManager.clearFocus()
                                            previewBook = result
                                        },
                                        modifier = Modifier.padding(vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }
            } else {
                LazyColumn(
                    state = libraryListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    // Extra bottom padding lets the last shelf scroll clear of the
                    // system drag handle while content still draws behind it.
                    contentPadding = PaddingValues(bottom = 104.dp + navBarBottom)
                ) {
                    // 1. Reading: all current reads combined on a single scrolling shelf, sorted by recently opened
                    if (readingBooks.isNotEmpty()) {
                        item(key = "section_reading_header") {
                            SectionHeading(
                                title = "Reading",
                                topPadding = readingTopPad
                            )
                        }
                    item(key = "shelf_reading") {
                        ScrollingBookshelf(
                            books = readingBooks,
                            coverWidth = coverWidth,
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
        val selectedNormTitle = selected.title.trim().lowercase(Locale.US)
        val selectedNormAuthor = selected.authors.substringBefore(',').trim().lowercase(Locale.US)
        val existingBook = books.firstOrNull { book ->
            book.openLibraryKey.isNotBlank() && book.openLibraryKey == selected.key
        } ?: if (selected.isbn.isNotBlank() && existingIsbns.contains(selected.isbn.lowercase(Locale.US))) {
            books.firstOrNull { book ->
                book.isbnUid.isNotBlank() && book.isbnUid.lowercase(Locale.US) == selected.isbn.lowercase(Locale.US)
            }
        } else {
            null
        } ?: books.firstOrNull { book ->
            selectedNormTitle.isNotBlank() &&
                book.title.trim().lowercase(Locale.US) == selectedNormTitle &&
                (selectedNormAuthor.isBlank() ||
                    book.primaryAuthor.trim().lowercase(Locale.US) == selectedNormAuthor ||
                    book.authors.trim().lowercase(Locale.US) == selected.authors.trim().lowercase(Locale.US))
        }
        SearchBookPreviewSheet(
            book = selected,
            description = previewDescription,
            isLoadingDescription = isLoadingDescription,
            existingBook = existingBook,
            onDismiss = { previewBook = null },
            onStatusChange = onBookStatusChange,
            onAdd = { status, format, owned ->
                onAddSearchResult(selected, status, format, owned)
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
private fun LibraryFixedHeader(
    isSearchActive: Boolean,
    searchQuery: String,
    transition: HeaderTitleTransition,
    collapsedHeaderHeight: Dp,
    expandedHeaderHeightPx: Int,
    collapsedHeaderHeightPx: Int,
    headingLineHeightPx: Int,
    focusRequester: FocusRequester,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    dividerAlpha: Float
) {
    val density = LocalDensity.current
    val currentHeaderHeightPx = (
        expandedHeaderHeightPx + (collapsedHeaderHeightPx - expandedHeaderHeightPx) * transition.collapseProgress
    ).coerceAtLeast(collapsedHeaderHeightPx.toFloat())
    val currentHeaderHeight = with(density) { currentHeaderHeightPx.toDp() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedContent(
            targetState = isSearchActive,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "library_header"
        ) { searching ->
            if (searching) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = collapsedHeaderHeight)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = {
                            IconButton(
                                onClick = onCloseSearch,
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
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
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
                        .height(currentHeaderHeight)
                        .padding(start = 20.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(currentHeaderHeight)
                            .clipToBounds(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val isTransitioning = transition.progress < 1f &&
                            transition.outgoingTitle != transition.incomingTitle

                        if (isTransitioning) {
                            HeaderTitleLabel(
                                title = transition.outgoingTitle,
                                modifier = Modifier.graphicsLayer {
                                    translationY = -transition.progress * currentHeaderHeightPx
                                }
                            )
                        }
                        HeaderTitleLabel(
                            title = transition.incomingTitle,
                            modifier = Modifier.graphicsLayer {
                                if (isTransitioning) {
                                    val centeredTop = ((currentHeaderHeightPx - headingLineHeightPx) / 2f).coerceAtLeast(0f)
                                    val rawTop = transition.rawTextTopPx
                                    translationY = if (rawTop == Int.MIN_VALUE) {
                                        0f
                                    } else {
                                        (currentHeaderHeightPx + rawTop.toFloat() - centeredTop).coerceAtLeast(0f)
                                    }
                                } else {
                                    translationY = 0f
                                }
                            }
                        )
                    }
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
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha)
        )
    }
}

@Composable
private fun HeaderTitleLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    val isBrand = title == "Folio"
    Text(
        text = title,
        style = if (isBrand) {
            MaterialTheme.typography.displayMedium
        } else {
            MaterialTheme.typography.headlineMedium
        },
        fontWeight = if (isBrand) null else FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun SectionHeading(
    title: String,
    topPadding: Dp
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Medium,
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
    // Minimum shelf height for the standard 2:3 book shape. Rows with taller
    // covers grow to fit them, and rows with shorter covers keep this height.
    val shelfBookHeight = coverWidth * 1.5f
    val shelfScrollState = rememberScrollState()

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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = shelfBookHeight)
                    .horizontalScroll(shelfScrollState)
                    .padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(bookGap),
                verticalAlignment = Alignment.Bottom
            ) {
                books.forEach { book ->
                    ShelfBookCell(
                        book = book,
                        showProgress = showProgress,
                        showSeriesOrderBadge = showSeriesOrderBadge,
                        onClick = { onBookClick(book) },
                        onLongClick = { onBookLongClick(book) },
                        onCoverLoadFailed = { onCoverLoadFailed(book) },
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

        ShelfPlank()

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
                        .combinedClickable(onClick = {}, onLongClick = onSeriesLongClick)
                        .padding(start = 26.dp, end = 24.dp, top = 4.dp, bottom = 6.dp)
                        .testTag("series_shelf_label")
                } else {
                    Modifier.padding(
                        start = 26.dp,
                        end = 24.dp,
                        top = 4.dp,
                        bottom = 6.dp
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
    modifier: Modifier = Modifier
) {
    val coverShape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier,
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
    // Balanced neutral mid-gray fill with high-contrast label and crisp outline
    // so the ribbon reads cleanly over dark, light, and brightly colored covers.
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ribbonFill = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.onSurface,
        if (isDarkSurface) 0.30f else 0.70f
    )
    val ribbonContent = if (isDarkSurface) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.surface
    }
    val ribbonOutline = ribbonContent.copy(alpha = 0.75f)
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .shadow(
                elevation = 3.dp,
                shape = BookmarkRibbonShape,
                ambientColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                spotColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.50f)
            )
            .clip(BookmarkRibbonShape)
            .background(ribbonFill)
            .drawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                val notchDepth = (h * 0.24f).coerceAtMost(w * 0.42f)
                val strokeWidth = 1.dp.toPx()
                val inset = strokeWidth / 2f
                val outlinePath = Path().apply {
                    moveTo(inset, 0f)
                    lineTo(inset, h - inset)
                    lineTo(w / 2f, h - notchDepth - inset)
                    lineTo(w - inset, h - inset)
                    lineTo(w - inset, 0f)
                }
                drawPath(
                    path = outlinePath,
                    color = ribbonOutline,
                    style = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Butt,
                        join = StrokeJoin.Miter
                    )
                )
            }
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
private fun EmptyLibraryContent(
    onImportLocalFolder: () -> Unit,
    onImportStoryGraphCsv: () -> Unit,
    onImportGoodreadsCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_library)
    } else {
        null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = R.drawable.img_empty_library,
            contentDescription = "Sunlit bookshelf illustration",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(24.dp))
        )
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.empty_library_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_library_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onImportLocalFolder,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("empty_import_folder_button")
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_import_folder))
        }
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(
            onClick = onImportStoryGraphCsv,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("empty_import_csv_button")
        ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_import_csv))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onImportGoodreadsCsv,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("empty_import_goodreads_button")
        ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_import_goodreads))
        }
    }
}
