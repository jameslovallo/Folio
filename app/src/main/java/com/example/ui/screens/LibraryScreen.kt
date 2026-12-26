package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import com.example.ui.components.BookCoverArt
import java.util.Locale

private data class ShelfGroup(
    val key: String,
    val label: String,
    val isSeries: Boolean,
    val earliestYear: Int?,
    val books: List<BookEntity>
)

private data class AuthorSection(
    val key: String,
    val author: String,
    val shelves: List<ShelfGroup>
)

@Composable
fun LibraryScreen(
    books: List<BookEntity>,
    onBookClick: (BookEntity) -> Unit,
    onCoverLoadFailed: (BookEntity) -> Unit,
    onAddManualBook: () -> Unit,
    onImportCsv: () -> Unit,
    onNavigateToDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val readingBooks = remember(books) {
        books
            .filter { it.statusEnum == ReadStatus.CURRENTLY_READING }
            .sortedByDescending { it.updatedAt }
    }
    val toReadAuthors = remember(books) {
        groupByAuthorWithUniqueSeriesShelves(books.filter { it.statusEnum == ReadStatus.TO_READ })
    }
    val readAuthors = remember(books) {
        groupByAuthorWithUniqueSeriesShelves(books.filter { it.statusEnum == ReadStatus.READ })
    }

    val primaryShelfTint = MaterialTheme.colorScheme.primaryContainer
    val secondaryShelfTint = MaterialTheme.colorScheme.secondaryContainer
    val tertiaryShelfTint = MaterialTheme.colorScheme.tertiaryContainer

    BoxWithConstraints(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val coverWidth = if (maxWidth >= 600.dp) 120.dp else 104.dp
        val coverHeight = coverWidth * 1.5f

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            item(key = "header") {
                Text(
                    text = "Folio",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = 18.dp,
                        bottom = 12.dp
                    )
                )
            }

            if (books.isEmpty()) {
                item(key = "empty_library") {
                    EmptyLibraryCard(
                        onImportCsv = onImportCsv,
                        onNavigateToDiscover = onNavigateToDiscover,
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
                            topPadding = 4.dp
                        )
                    }
                    item(key = "shelf_reading") {
                        ScrollingBookshelf(
                            books = readingBooks,
                            coverWidth = coverWidth,
                            coverHeight = coverHeight,
                            shelfTint = primaryShelfTint,
                            label = null,
                            isSeries = false,
                            showProgress = true,
                            showSeriesOrderBadge = false,
                            onBookClick = onBookClick,
                            onCoverLoadFailed = onCoverLoadFailed,
                            modifier = Modifier.padding(bottom = 20.dp)
                        )
                    }
                }

                // 2. To Read: grouped by Author (A–Z); each series strictly has ONE horizontal scrolling shelf in release order
                if (toReadAuthors.isNotEmpty()) {
                    item(key = "section_to_read_header") {
                        SectionHeading(
                            title = "To Read",
                            topPadding = if (readingBooks.isEmpty()) 4.dp else 14.dp
                        )
                    }
                    toReadAuthors.forEach { section ->
                        item(key = "to_read_author_${section.key}") {
                            AuthorHeading(author = section.author)
                        }
                        items(
                            items = section.shelves,
                            key = { shelf -> "to_read_shelf_${section.key}_${shelf.key}" }
                        ) { shelf ->
                            ScrollingBookshelf(
                                books = shelf.books,
                                coverWidth = coverWidth,
                                coverHeight = coverHeight,
                                shelfTint = secondaryShelfTint,
                                label = shelf.formattedLabel,
                                isSeries = shelf.isSeries,
                                showProgress = false,
                                showSeriesOrderBadge = shelf.isSeries,
                                onBookClick = onBookClick,
                                onCoverLoadFailed = onCoverLoadFailed,
                                modifier = Modifier.padding(bottom = 18.dp)
                            )
                        }
                    }
                }

                // 3. Read: same Author -> unique release-ordered scrolling series shelf layout
                if (readAuthors.isNotEmpty()) {
                    item(key = "section_read_header") {
                        SectionHeading(
                            title = "Read",
                            topPadding = if (readingBooks.isEmpty() && toReadAuthors.isEmpty()) 4.dp else 14.dp
                        )
                    }
                    readAuthors.forEach { section ->
                        item(key = "read_author_${section.key}") {
                            AuthorHeading(author = section.author)
                        }
                        items(
                            items = section.shelves,
                            key = { shelf -> "read_shelf_${section.key}_${shelf.key}" }
                        ) { shelf ->
                            ScrollingBookshelf(
                                books = shelf.books,
                                coverWidth = coverWidth,
                                coverHeight = coverHeight,
                                shelfTint = tertiaryShelfTint,
                                label = shelf.formattedLabel,
                                isSeries = shelf.isSeries,
                                showProgress = false,
                                showSeriesOrderBadge = shelf.isSeries,
                                onBookClick = onBookClick,
                                onCoverLoadFailed = onCoverLoadFailed,
                                modifier = Modifier.padding(bottom = 18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ShelfGroup.formattedLabel: String
    get() = if (isSeries && earliestYear != null) "$label · $earliestYear" else label

/**
 * Guarantees every series appears on strictly ONE horizontal scrolling shelf within a section,
 * even if books in that series have different authors or slightly different series formatting.
 * Books on each shelf are sorted strictly in release order (earliest publish year first,
 * then seriesOrder, then title).
 */
private fun groupByAuthorWithUniqueSeriesShelves(books: List<BookEntity>): List<AuthorSection> {
    if (books.isEmpty()) return emptyList()

    val seriesBooks = books.filter { it.series.isNotBlank() || it.seriesId.isNotBlank() }
    val standaloneBooks = books.filter { it.series.isBlank() && it.seriesId.isBlank() }

    // Bridge normalized series names to seriesIds so tagged & untagged entries merge into one shelf
    val nameToSeriesId = mutableMapOf<String, String>()
    seriesBooks.forEach { book ->
        val normName = normalizeSeriesKey(book.series)
        val cleanId = book.seriesId.trim().uppercase(Locale.US)
        if (normName.isNotEmpty() && cleanId.isNotEmpty() && normName !in nameToSeriesId) {
            nameToSeriesId[normName] = cleanId
        }
    }

    val shelvesByAuthor = mutableMapOf<String, MutableList<ShelfGroup>>()
    val authorDisplayNames = mutableMapOf<String, String>()

    // 1. Build exactly one shelf per unique series across the entire section
    val groupedSeries = seriesBooks.groupBy { book ->
        val cleanId = book.seriesId.trim().uppercase(Locale.US)
        val normName = normalizeSeriesKey(book.series)
        when {
            cleanId.isNotEmpty() -> "series_id:$cleanId"
            normName in nameToSeriesId -> "series_id:${nameToSeriesId[normName]}"
            normName.isNotEmpty() -> "series_name:$normName"
            else -> "series_raw:${book.series.trim().lowercase(Locale.US)}"
        }
    }

    groupedSeries.forEach { (seriesKey, groupBooks) ->
        // Assign the single series shelf under its primary (most frequent) author
        val ownerKey = groupBooks
            .groupingBy { it.primaryAuthor.trim().lowercase(Locale.US) }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .first()
            .key

        val ownerDisplay = groupBooks
            .firstOrNull { it.primaryAuthor.trim().lowercase(Locale.US) == ownerKey }
            ?.primaryAuthor?.trim()
            ?: groupBooks.first().primaryAuthor.trim()
        authorDisplayNames.putIfAbsent(ownerKey, ownerDisplay)

        val displaySeriesLabel = groupBooks
            .map { it.series.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length })
            .firstOrNull()?.key ?: "Series"

        val earliestYear = groupBooks.mapNotNull { it.firstPublishYear }.minOrNull()
        val releaseOrdered = groupBooks.sortedWith(
            compareBy<BookEntity>(
                { it.firstPublishYear ?: Int.MAX_VALUE },
                { it.seriesOrder ?: Double.MAX_VALUE },
                { it.title.lowercase(Locale.US) }
            )
        )

        shelvesByAuthor.getOrPut(ownerKey) { mutableListOf() }.add(
            ShelfGroup(
                key = seriesKey,
                label = displaySeriesLabel,
                isSeries = true,
                earliestYear = earliestYear,
                books = releaseOrdered
            )
        )
    }

    // 2. Group standalones per author onto one Standalone shelf in release order
    standaloneBooks
        .groupBy { it.primaryAuthor.trim().lowercase(Locale.US) }
        .forEach { (authorKey, groupBooks) ->
            authorDisplayNames.putIfAbsent(authorKey, groupBooks.first().primaryAuthor.trim())
            val releaseOrdered = groupBooks.sortedWith(
                compareBy<BookEntity>(
                    { it.firstPublishYear ?: Int.MAX_VALUE },
                    { it.title.lowercase(Locale.US) }
                )
            )
            shelvesByAuthor.getOrPut(authorKey) { mutableListOf() }.add(
                ShelfGroup(
                    key = "standalone",
                    label = "Standalone",
                    isSeries = false,
                    earliestYear = null,
                    books = releaseOrdered
                )
            )
        }

    // 3. Sort authors A–Z; within each author sort series shelves by earliest release year, Standalone last
    return shelvesByAuthor.entries
        .sortedBy { it.key }
        .map { (authorKey, shelves) ->
            val orderedShelves = shelves.sortedWith(
                compareBy<ShelfGroup>(
                    { if (it.isSeries) 0 else 1 },
                    { it.earliestYear ?: Int.MAX_VALUE },
                    { it.label.lowercase(Locale.US) }
                )
            )
            AuthorSection(
                key = authorKey,
                author = authorDisplayNames[authorKey].orEmpty().ifBlank { "Unknown Author" },
                shelves = orderedShelves
            )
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

@Composable
private fun SectionHeading(
    title: String,
    topPadding: Dp
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = topPadding,
            bottom = 12.dp
        )
    )
}

@Composable
private fun AuthorHeading(author: String) {
    Text(
        text = author,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = 10.dp,
            bottom = 10.dp
        )
    )
}

@Composable
private fun ScrollingBookshelf(
    books: List<BookEntity>,
    coverWidth: Dp,
    coverHeight: Dp,
    shelfTint: Color,
    label: String?,
    isSeries: Boolean,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onBookClick: (BookEntity) -> Unit,
    onCoverLoadFailed: (BookEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val outlineSubtle = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        // Horizontal scrolling row of pure book covers resting directly on the shelf plank
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            items(items = books, key = { it.id }) { book ->
                ShelfBookCell(
                    book = book,
                    showProgress = showProgress,
                    showSeriesOrderBadge = showSeriesOrderBadge,
                    onClick = { onBookClick(book) },
                    onCoverLoadFailed = { onCoverLoadFailed(book) },
                    modifier = Modifier
                        .width(coverWidth)
                        .height(coverHeight)
                )
            }
        }

        // Subtle Monet-tinted bookshelf plank with beveled highlight and soft drop shadow
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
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
                size = Size(
                    (size.width - 16.dp.toPx()).coerceAtLeast(0f),
                    size.height - plankHeight + 1.dp.toPx()
                ),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        shelfTint.copy(alpha = 0.58f),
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

        // Shelf text label BELOW the plank (never below individual books)
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (isSeries) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 2.dp
                )
            )
        }
    }
}

@Composable
private fun ShelfBookCell(
    book: BookEntity,
    showProgress: Boolean,
    showSeriesOrderBadge: Boolean,
    onClick: () -> Unit,
    onCoverLoadFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverShape = RoundedCornerShape(
        topStart = 8.dp,
        topEnd = 8.dp,
        bottomStart = 3.dp,
        bottomEnd = 3.dp
    )
    Box(
        modifier = modifier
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
            onImageError = onCoverLoadFailed,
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
