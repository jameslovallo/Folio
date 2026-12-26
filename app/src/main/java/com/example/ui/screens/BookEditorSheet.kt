package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FolioRepository
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.BookPace
import com.example.data.model.ReadStatus
import com.example.data.model.StoryGraphMoods
import com.example.ui.components.BookCoverArt
import com.example.ui.components.QuarterStarPicker
import com.example.ui.components.moodColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookEditorSheet(
    initialBook: BookEntity?,
    onDismiss: () -> Unit,
    onSave: (BookEntity) -> Unit,
    onDelete: ((BookEntity) -> Unit)?
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = initialBook == null

    var title by remember { mutableStateOf(initialBook?.title.orEmpty()) }
    var authors by remember { mutableStateOf(initialBook?.authors.orEmpty()) }
    var isbn by remember { mutableStateOf(initialBook?.isbnUid.orEmpty()) }
    var status by remember { mutableStateOf(initialBook?.statusEnum ?: ReadStatus.TO_READ) }
    var format by remember { mutableStateOf(initialBook?.formatEnum ?: BookFormat.PRINT) }
    var owned by remember { mutableStateOf(initialBook?.owned ?: false) }
    var rating by remember { mutableStateOf(initialBook?.starRating) }
    var pace by remember { mutableStateOf(initialBook?.paceEnum) }
    var selectedMoods by remember { mutableStateOf(initialBook?.moodList?.toSet() ?: emptySet()) }
    var pageCountText by remember { mutableStateOf(initialBook?.pageCount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var currentPageText by remember { mutableStateOf(initialBook?.currentPage?.takeIf { it > 0 }?.toString().orEmpty()) }
    var readCount by remember { mutableIntStateOf(initialBook?.readCount ?: 0) }
    var datesRead by remember { mutableStateOf(initialBook?.datesRead.orEmpty()) }
    var lastDateRead by remember { mutableStateOf(initialBook?.lastDateRead.orEmpty()) }
    var review by remember { mutableStateOf(initialBook?.review.orEmpty()) }
    var contentWarnings by remember { mutableStateOf(initialBook?.contentWarnings.orEmpty()) }
    var tags by remember { mutableStateOf(initialBook?.tagList ?: emptyList()) }
    var newTagInput by remember { mutableStateOf("") }
    var characterOrPlot by remember { mutableStateOf(initialBook?.characterOrPlot.orEmpty()) }
    var strongCharDev by remember { mutableStateOf(initialBook?.strongCharacterDevelopment.orEmpty()) }
    var loveableChars by remember { mutableStateOf(initialBook?.loveableCharacters.orEmpty()) }
    var diverseChars by remember { mutableStateOf(initialBook?.diverseCharacters.orEmpty()) }
    var flawedChars by remember { mutableStateOf(initialBook?.flawedCharacters.orEmpty()) }

    val canSave = title.trim().isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isNew) "Add Book" else "Edit Book",
                    style = MaterialTheme.typography.headlineMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isNew && onDelete != null && initialBook != null) {
                        IconButton(
                            onClick = { onDelete(initialBook) },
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
            }

            // Cover + core fields
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                BookCoverArt(
                    title = title.ifBlank { "New Book" },
                    author = authors,
                    coverUrl = initialBook?.effectiveCoverUrl.orEmpty(),
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .width(78.dp)
                        .height(116.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                        label = { Text("Authors") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_author_input")
                    )
                }
            }

            // Open in StoryGraph deep link
            if (!isNew && initialBook != null) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(initialBook.storyGraphUrl))
                            context.startActivity(intent)
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_open_storygraph_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_open_storygraph))
                }
            }

            // Read Status selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Read Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ReadStatus.entries.forEach { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = {
                                status = option
                                if (option == ReadStatus.READ && readCount == 0) {
                                    readCount = 1
                                    if (lastDateRead.isBlank()) lastDateRead = FolioRepository.todayIso()
                                }
                            },
                            label = { Text(option.label) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // Format & Owned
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Owned", style = MaterialTheme.typography.labelLarge)
                    Switch(checked = owned, onCheckedChange = { owned = it })
                }
            }

            // Reading Progress & ISBN
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPageText,
                    onValueChange = { currentPageText = it.filter(Char::isDigit) },
                    label = { Text("Current p.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pageCountText,
                    onValueChange = { pageCountText = it.filter(Char::isDigit) },
                    label = { Text("Total pp.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = isbn,
                    onValueChange = { isbn = it },
                    label = { Text("ISBN") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.4f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Quarter-Star Rating (signature StoryGraph feature)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Quarter-Star Rating", style = MaterialTheme.typography.titleSmall)
                QuarterStarPicker(rating = rating, onRatingChange = { rating = it })
            }

            // Moods
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Moods", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StoryGraphMoods.ALL.forEach { mood ->
                        val selected = selectedMoods.contains(mood)
                        val accent = moodColor(mood)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedMoods = if (selected) selectedMoods - mood else selectedMoods + mood
                            },
                            label = { Text(mood.replaceFirstChar { it.uppercase() }) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = accent
                            )
                        )
                    }
                }
            }

            // Pace
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pace", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BookPace.entries.forEach { option ->
                        FilterChip(
                            selected = pace == option,
                            onClick = { pace = if (pace == option) null else option },
                            label = { Text(option.label) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // StoryGraph Character & Plot Questions
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("StoryGraph Characteristics", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Character", "Plot", "A mix").forEach { choice ->
                        FilterChip(
                            selected = characterOrPlot.equals(choice, ignoreCase = true),
                            onClick = { characterOrPlot = if (characterOrPlot.equals(choice, ignoreCase = true)) "" else choice },
                            label = { Text(choice) },
                            shape = CircleShape
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    YesNoChip("Strong dev", strongCharDev) { strongCharDev = it }
                    YesNoChip("Loveable", loveableChars) { loveableChars = it }
                    YesNoChip("Diverse", diverseChars) { diverseChars = it }
                    YesNoChip("Flawed", flawedChars) { flawedChars = it }
                }
            }

            // Read count & Dates
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Read Count", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalIconButton(onClick = { readCount = (readCount - 1).coerceAtLeast(0) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease read count", modifier = Modifier.size(18.dp))
                    }
                    Text(readCount.toString(), style = MaterialTheme.typography.titleMedium)
                    FilledTonalIconButton(onClick = { readCount++ }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase read count", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = lastDateRead,
                    onValueChange = { lastDateRead = it },
                    label = { Text("Last date read") },
                    placeholder = { Text("yyyy/MM/dd") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = datesRead,
                    onValueChange = { datesRead = it },
                    label = { Text("Dates read") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            // Review
            OutlinedTextField(
                value = review,
                onValueChange = { review = it },
                label = { Text("Review & reading notes") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_review_input")
            )

            // Content warnings
            OutlinedTextField(
                value = contentWarnings,
                onValueChange = { contentWarnings = it },
                label = { Text("Content warnings") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Tags
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tags", style = MaterialTheme.typography.titleSmall)
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { tags = tags - tag },
                                label = { Text(tag) },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove $tag", modifier = Modifier.size(16.dp))
                                },
                                shape = CircleShape
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        placeholder = { Text("Add a tag (e.g. favorites)") },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            val trimmed = newTagInput.trim()
                            if (trimmed.isNotEmpty() && !tags.contains(trimmed)) {
                                tags = tags + trimmed
                                newTagInput = ""
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }
            }

            if (!initialBook?.description.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Synopsis", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = initialBook?.description.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    val totalPages = pageCountText.toIntOrNull() ?: 0
                    val current = (currentPageText.toIntOrNull() ?: 0).let {
                        if (totalPages > 0) it.coerceIn(0, totalPages) else it
                    }
                    val saved = (initialBook ?: BookEntity(title = title.trim(), authors = authors.trim())).copy(
                        title = title.trim(),
                        authors = authors.trim(),
                        isbnUid = isbn.trim(),
                        readStatus = status.csvValue,
                        format = format.csvValue,
                        owned = owned,
                        starRating = rating,
                        pace = pace?.csvValue.orEmpty(),
                        moods = selectedMoods.sorted().joinToString(", "),
                        pageCount = totalPages,
                        currentPage = current,
                        readCount = readCount,
                        lastDateRead = lastDateRead.trim(),
                        datesRead = datesRead.trim(),
                        review = review.trim(),
                        contentWarnings = contentWarnings.trim(),
                        tags = tags.joinToString(", "),
                        characterOrPlot = characterOrPlot,
                        strongCharacterDevelopment = strongCharDev,
                        loveableCharacters = loveableChars,
                        diverseCharacters = diverseChars,
                        flawedCharacters = flawedChars,
                        updatedAt = System.currentTimeMillis()
                    )
                    onSave(saved)
                },
                enabled = canSave,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("editor_save_button")
            ) {
                Text(if (isNew) "Add to Library" else "Save Changes")
            }
        }
    }
}

@Composable
private fun YesNoChip(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    val isYes = value.equals("Yes", ignoreCase = true)
    FilterChip(
        selected = isYes,
        onClick = { onChange(if (isYes) "" else "Yes") },
        label = { Text(label) },
        shape = CircleShape
    )
}
