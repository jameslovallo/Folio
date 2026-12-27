package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import java.net.URLEncoder

private val SearchShelfCoverWidth = 84.dp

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
    val plantIndex = Math.floorMod(book.id.hashCode(), shelfPlantDrawables.size)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("local_search_result_${book.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchShelfCoverWidth * 1.5f)
        ) {
            BookCoverArt(
                title = book.title,
                author = book.primaryAuthor,
                coverUrl = book.effectiveCoverUrl,
                cornerRadius = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 26.dp)
                    .width(SearchShelfCoverWidth)
            )
            ShelfPlant(
                plantIndex = plantIndex,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp)
                    .size(84.dp)
            )
        }
        ShelfPlank(shelfTint = shelfTint)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val author = book.authors.ifBlank { "Unknown Author" }
            val orderText = book.seriesOrder?.let { n ->
                if (n % 1.0 == 0.0) " · #${n.toInt()}" else " · #$n"
            }.orEmpty()
            val labelText = buildAnnotatedString {
                if (book.series.isNotBlank()) {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append(book.series)
                        if (orderText.isNotEmpty()) append(orderText)
                    }
                    withStyle(SpanStyle(color = metaColor)) {
                        append("  \u2022  ")
                    }
                }
                withStyle(SpanStyle(color = metaColor)) {
                    append(author)
                }
            }
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(
                book.statusEnum.label,
                book.firstPublishYear?.toString(),
                book.pageCount.takeIf { it > 0 }?.let { "$it pp." },
                book.isbnUid.takeIf { it.isNotBlank() }?.let { "ISBN $it" }
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start
        ) {
            StackedActionButton(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                label = "Open",
                onClick = onClick,
                modifier = Modifier.testTag("local_search_result_open_${book.id}")
            )
        }
    }
}

@Composable
fun OnlineSearchResultCard(
    result: SearchBookResult,
    inLibrary: Boolean,
    showSeriesOrder: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shelfTint = MaterialTheme.colorScheme.secondaryContainer
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val plantIndex = Math.floorMod(result.key.hashCode(), shelfPlantDrawables.size)
    val resultTag = result.key.substringAfterLast('/')
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("search_result_$resultTag")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchShelfCoverWidth * 1.5f)
        ) {
            BookCoverArt(
                title = result.title,
                author = result.authors,
                coverUrl = result.coverUrl,
                cornerRadius = 3.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 26.dp)
                    .width(SearchShelfCoverWidth)
            )
            ShelfPlant(
                plantIndex = plantIndex,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp)
                    .size(84.dp)
            )
        }
        ShelfPlank(shelfTint = shelfTint)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val orderLabel = if (showSeriesOrder && result.seriesOrder != null) {
                if (result.seriesOrder % 1.0 == 0.0) {
                    "Book #${result.seriesOrder.toInt()}"
                } else {
                    "Book #${result.seriesOrder}"
                }
            } else {
                null
            }
            val labelText = buildAnnotatedString {
                if (orderLabel != null) {
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                        append(orderLabel)
                    }
                    if (result.authors.isNotBlank()) {
                        withStyle(SpanStyle(color = metaColor)) {
                            append("  \u2022  ")
                        }
                    }
                }
                if (result.authors.isNotBlank()) {
                    withStyle(SpanStyle(color = metaColor)) {
                        append(result.authors)
                    }
                }
            }
            if (labelText.isNotEmpty()) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val meta = listOfNotNull(
                result.firstPublishYear?.toString(),
                result.pageCount.takeIf { it > 0 }?.let { "$it pp." },
                result.isbn.takeIf { it.isNotBlank() }?.let { "ISBN $it" }
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start
        ) {
            StackedActionButton(
                icon = if (inLibrary) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                label = if (inLibrary) "In Library" else "Add",
                onClick = onClick,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("search_result_add_$resultTag")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchBookPreviewSheet(
    book: SearchBookResult,
    description: String,
    isLoadingDescription: Boolean,
    onDismiss: () -> Unit,
    onAdd: (ReadStatus, BookFormat, Boolean) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var status by remember { mutableStateOf(ReadStatus.TO_READ) }
    var format by remember { mutableStateOf(BookFormat.PRINT) }
    var owned by remember { mutableStateOf(false) }
    val shelfTint = MaterialTheme.colorScheme.secondaryContainer
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    val previewCoverWidth = 100.dp
    val plantIndex = Math.floorMod(book.key.hashCode(), shelfPlantDrawables.size)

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
            // Shelf header: book on the shelf plank, labels below.
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewCoverWidth * 1.5f)
                ) {
                    BookCoverArt(
                        title = book.title,
                        author = book.authors,
                        coverUrl = book.largeCoverUrl,
                        cornerRadius = 3.dp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 26.dp)
                            .width(previewCoverWidth)
                    )
                    ShelfPlant(
                        plantIndex = plantIndex,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 24.dp)
                            .size(84.dp)
                    )
                }
                ShelfPlank(shelfTint = shelfTint)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.authors.isNotBlank()) {
                        Text(
                            text = book.authors,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val meta = listOfNotNull(
                        book.firstPublishYear?.let { "First published $it" },
                        book.pageCount.takeIf { it > 0 }?.let { "$it pages" },
                        book.isbn.takeIf { it.isNotBlank() }?.let { "ISBN $it" }
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = metaColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isLoadingDescription) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (description.isNotBlank()) {
                    MarkdownText(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = metaColor
                    )
                }

                if (book.subjects.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        book.subjects.take(5).forEach { subject ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = subject,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add to Shelf", style = MaterialTheme.typography.titleSmall)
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BookFormat.entries.forEach { option ->
                            FilterChip(
                                selected = format == option,
                                onClick = { format = option },
                                label = { Text(option.label) },
                                shape = CircleShape
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Owned", style = MaterialTheme.typography.labelLarge)
                        Switch(checked = owned, onCheckedChange = { owned = it })
                    }
                }
            }

            // Stacked icon + label actions below the shelf content.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                StackedActionButton(
                    icon = Icons.Rounded.Add,
                    label = "Add to ${status.label}",
                    onClick = { onAdd(status, format, owned) },
                    tint = MaterialTheme.colorScheme.primary,
                    labelMaxLines = 2,
                    modifier = Modifier.testTag("preview_add_to_library_button")
                )
                StackedActionButton(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = stringResource(R.string.action_open_storygraph),
                    onClick = {
                        val term = if (book.isbn.isNotBlank()) book.isbn else "${book.title} ${book.authors}"
                        val url = "https://app.thestorygraph.com/browse?search_term=${URLEncoder.encode(term, "UTF-8")}"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    tint = metaColor,
                    labelMaxLines = 2,
                    modifier = Modifier.testTag("preview_open_storygraph_button")
                )
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
