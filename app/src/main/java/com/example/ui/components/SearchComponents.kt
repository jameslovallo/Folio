package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult

private val SearchShelfCoverWidth = 84.dp
private val SearchShelfTextBottomPadding = 10.dp
private val SearchShelfCoverGap = 16.dp

private fun seriesOrderLabel(order: Double): String =
    if (order % 1.0 == 0.0) "#${order.toInt()}" else "#$order"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LocalSearchResultCard(
    book: BookEntity,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val author = book.authors.ifBlank { "Unknown Author" }
    val orderText = book.seriesOrder?.let { seriesOrderLabel(it) }.orEmpty()
    val countsText = buildAnnotatedString {
        val hasOrder = orderText.isNotEmpty()
        val hasPages = book.pageCount > 0
        if (hasOrder) append(orderText)
        if (hasOrder && hasPages) append("  \u2022  ")
        if (hasPages) append("${book.pageCount} pages")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("local_search_result_${book.id}")
    ) {
        // Cover on the left, text beside it, bottom aligned with space above the shelf.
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
                modifier = Modifier.width(SearchShelfCoverWidth)
            )
            Spacer(Modifier.width(SearchShelfCoverGap))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = SearchShelfTextBottomPadding),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (book.series.isNotBlank()) {
                    Text(
                        text = book.series,
                        style = MaterialTheme.typography.labelLarge,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (countsText.isNotEmpty()) {
                    Text(
                        text = countsText,
                        style = MaterialTheme.typography.labelLarge,
                        color = metaColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = author,
                    style = MaterialTheme.typography.labelLarge,
                    color = metaColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        ShelfPlank()
    }
}

@Composable
fun OnlineSearchResultCard(
    result: SearchBookResult,
    showSeriesOrder: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val orderText = if (showSeriesOrder && result.seriesOrder != null) {
        seriesOrderLabel(result.seriesOrder)
    } else {
        ""
    }
    val countsText = buildAnnotatedString {
        val hasOrder = orderText.isNotEmpty()
        val hasPages = result.pageCount > 0
        if (hasOrder) append(orderText)
        if (hasOrder && hasPages) append("  \u2022  ")
        if (hasPages) append("${result.pageCount} pages")
    }
    val resultTag = result.key.substringAfterLast('/')

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("search_result_$resultTag")
    ) {
        // Cover on the left, text beside it, bottom aligned with space above the shelf.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 26.dp, end = 24.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            BookCoverArt(
                title = result.title,
                author = result.authors,
                coverUrl = result.coverUrl,
                cornerRadius = 3.dp,
                modifier = Modifier.width(SearchShelfCoverWidth)
            )
            Spacer(Modifier.width(SearchShelfCoverGap))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = SearchShelfTextBottomPadding),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (result.series.isNotBlank()) {
                    Text(
                        text = result.series,
                        style = MaterialTheme.typography.labelLarge,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (countsText.isNotEmpty()) {
                    Text(
                        text = countsText,
                        style = MaterialTheme.typography.labelLarge,
                        color = metaColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (result.authors.isNotBlank()) {
                    Text(
                        text = result.authors,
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalFixedFooter(
    onHeightChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val sheetBg = BottomSheetDefaults.ContainerColor
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to sheetBg.copy(alpha = 0f),
                    0.30f to sheetBg.copy(alpha = 0.94f),
                    1f to sheetBg
                )
            )
            .onSizeChanged { onHeightChanged(it.height) }
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchBookPreviewSheet(
    book: SearchBookResult,
    description: String,
    isLoadingDescription: Boolean,
    existingBook: BookEntity?,
    onDismiss: () -> Unit,
    onStatusChange: (BookEntity, ReadStatus) -> Unit,
    onAdd: (ReadStatus, BookFormat, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val shelfCoverWidth = 96.dp
    val orderText = book.seriesOrder?.let { seriesOrderLabel(it) }.orEmpty()
    val seriesLine = buildList {
        if (book.series.isNotBlank()) add(book.series)
        if (orderText.isNotEmpty()) add(orderText)
    }.joinToString(" ")
    var footerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val footerHeightDp = with(density) { footerHeightPx.toDp() }
    val isInLibrary = existingBook != null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .then(
                        if (!isInLibrary) {
                            Modifier.padding(bottom = if (footerHeightPx > 0) footerHeightDp + 12.dp else 104.dp)
                        } else {
                            Modifier
                                .navigationBarsPadding()
                                .padding(bottom = 24.dp)
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Same header layout as the library detail sheet: cover left, text beside, shelf below.
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 26.dp, end = 24.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        BookCoverArt(
                            title = book.title,
                            author = book.authors,
                            coverUrl = book.largeCoverUrl,
                            cornerRadius = 3.dp,
                            modifier = Modifier.width(shelfCoverWidth)
                        )
                        Spacer(Modifier.width(SearchShelfCoverGap))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = SearchShelfTextBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (seriesLine.isNotEmpty()) {
                                Text(
                                    text = seriesLine,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (book.authors.isNotBlank()) {
                                Text(
                                    text = book.authors,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = metaColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (book.pageCount > 0) {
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

                AnimatedVisibility(
                    visible = isInLibrary,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val libraryBook = existingBook
                    if (libraryBook != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            ReadStatus.entries.forEach { option ->
                                val isSelected = libraryBook.statusEnum == option
                                StackedActionButton(
                                    icon = when (option) {
                                        ReadStatus.CURRENTLY_READING -> Icons.AutoMirrored.Rounded.MenuBook
                                        ReadStatus.READ -> Icons.Rounded.CheckCircle
                                        ReadStatus.TO_READ -> Icons.Rounded.Bookmark
                                        ReadStatus.DNF -> Icons.Rounded.Close
                                    },
                                    label = option.label,
                                    onClick = { onStatusChange(libraryBook, option) },
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("preview_status_${option.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                if (isLoadingDescription) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    )
                } else if (description.isNotBlank()) {
                    MarkdownText(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = metaColor,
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

            androidx.compose.animation.AnimatedVisibility(
                visible = !isInLibrary,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ModalFixedFooter(onHeightChanged = { footerHeightPx = it }) {
                    Button(
                        onClick = { onAdd(ReadStatus.TO_READ, BookFormat.PRINT, false) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("preview_add_to_library_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Add to Library",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }
    }
}
