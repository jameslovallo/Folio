package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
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
    val shelfTint = MaterialTheme.colorScheme.secondaryContainer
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
        ShelfPlank(shelfTint = shelfTint)
    }
}

@Composable
fun OnlineSearchResultCard(
    result: SearchBookResult,
    showSeriesOrder: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shelfTint = MaterialTheme.colorScheme.secondaryContainer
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
        ShelfPlank(shelfTint = shelfTint)
    }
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
    val shelfTint = MaterialTheme.colorScheme.secondaryContainer
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val shelfCoverWidth = 96.dp
    val currentStatus = existingBook?.statusEnum ?: ReadStatus.TO_READ
    val orderText = book.seriesOrder?.let { seriesOrderLabel(it) }.orEmpty()
    val countsText = buildAnnotatedString {
        val hasOrder = orderText.isNotEmpty()
        val hasPages = book.pageCount > 0
        if (hasOrder) append(orderText)
        if (hasOrder && hasPages) append("  \u2022  ")
        if (hasPages) append("${book.pageCount} pages")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Same header layout as the library detail sheet: cover left, text beside, shelf below.
            Box(modifier = Modifier.fillMaxWidth()) {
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
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 28.dp)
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
                            if (book.authors.isNotBlank()) {
                                Text(
                                    text = book.authors,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = metaColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    ShelfPlank(shelfTint = shelfTint)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 20.dp)
                        .testTag("preview_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }

            // Single horizontal option: change the library state (or add with a state).
            var statusMenuExpanded by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Top
            ) {
                Box {
                    PreviewStatusButton(
                        status = currentStatus,
                        onClick = { statusMenuExpanded = true },
                        modifier = Modifier.testTag("preview_status_button")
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
                                    if (existingBook != null) {
                                        onStatusChange(existingBook, option)
                                    } else {
                                        onAdd(option, BookFormat.PRINT, false)
                                    }
                                }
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
    }
}

@Composable
private fun PreviewStatusButton(
    status: ReadStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
            imageVector = when (status) {
                ReadStatus.CURRENTLY_READING -> Icons.AutoMirrored.Rounded.MenuBook
                ReadStatus.READ -> Icons.Rounded.CheckCircle
                ReadStatus.TO_READ -> Icons.Rounded.Bookmark
                ReadStatus.DNF -> Icons.Rounded.Close
            },
            contentDescription = null,
            tint = LocalContentColor.current,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}
