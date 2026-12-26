package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BookFormat
import com.example.data.model.BookPace
import com.example.data.model.LibraryFilter
import com.example.data.model.LibraryInsights
import com.example.data.model.MoodStat
import com.example.data.model.RatingBucket
import com.example.ui.components.formatQuarterStar
import com.example.ui.components.moodColor
import com.example.ui.theme.LocalFolioChartColors

@Composable
fun InsightsScreen(
    insights: LibraryInsights,
    onSelectFilterAndOpenLibrary: (LibraryFilter) -> Unit,
    onSelectMoodAndOpenLibrary: (String) -> Unit,
    onImportCsv: () -> Unit,
    onNavigateToDiscover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chart = LocalFolioChartColors.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "insights_header") {
                Column {
                    Text(
                        text = "READING ANALYTICS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Insights",
                        style = MaterialTheme.typography.displayMedium
                    )
                }
            }

            if (insights.totalBooks == 0) {
                item(key = "insights_empty") {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Charts light up as you read",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Import your StoryGraph CSV or add books to explore your mood, pace, format, and quarter-star rating patterns.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onImportCsv,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Import StoryGraph CSV")
                            }
                            FilledTonalButton(
                                onClick = onNavigateToDiscover,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Search Open Library")
                            }
                        }
                    }
                }
            } else {
                // Bento stat grid
                item(key = "bento_row_1") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatBentoCard(
                            label = "Read",
                            value = insights.readCount.toString(),
                            icon = Icons.Rounded.CheckCircle,
                            accent = chart.sage,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.READ) },
                            modifier = Modifier.weight(1f)
                        )
                        StatBentoCard(
                            label = "Reading",
                            value = insights.readingCount.toString(),
                            icon = Icons.Rounded.AutoStories,
                            accent = chart.amber,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.READING) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item(key = "bento_row_2") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatBentoCard(
                            label = "To Read",
                            value = insights.toReadCount.toString(),
                            icon = Icons.Rounded.Bookmark,
                            accent = chart.teal,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.TO_READ) },
                            modifier = Modifier.weight(1f)
                        )
                        StatBentoCard(
                            label = "Avg Rating",
                            value = if (insights.ratedCount > 0) formatQuarterStar(insights.averageRating) else "—",
                            icon = Icons.Rounded.Star,
                            accent = chart.starGold,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.ALL) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                item(key = "bento_row_3") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatBentoCard(
                            label = "Owned",
                            value = insights.ownedCount.toString(),
                            icon = Icons.Rounded.Inventory2,
                            accent = chart.plum,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.OWNED) },
                            modifier = Modifier.weight(1f)
                        )
                        StatBentoCard(
                            label = "Pages Tracked",
                            value = if (insights.pagesRead > 0) "%,d".format(insights.pagesRead) else "—",
                            icon = Icons.Rounded.AutoStories,
                            accent = chart.slate,
                            onClick = { onSelectFilterAndOpenLibrary(LibraryFilter.ALL) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Mood Breakdown Chart
                if (insights.moodStats.isNotEmpty()) {
                    item(key = "moods_chart") {
                        MoodBreakdownCard(
                            moods = insights.moodStats,
                            onMoodClick = onSelectMoodAndOpenLibrary
                        )
                    }
                }

                // Reading Pace Donut Chart
                if (insights.paceCounts.isNotEmpty()) {
                    item(key = "pace_chart") {
                        PaceDonutCard(paceCounts = insights.paceCounts)
                    }
                }

                // Format Split Bar
                if (insights.formatCounts.isNotEmpty()) {
                    item(key = "format_chart") {
                        FormatSplitCard(formatCounts = insights.formatCounts)
                    }
                }

                // Quarter-Star Rating Histogram
                if (insights.ratedCount > 0) {
                    item(key = "rating_histogram") {
                        RatingHistogramCard(
                            buckets = insights.ratingBuckets,
                            ratedCount = insights.ratedCount
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBentoCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        color = accent.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MoodBreakdownCard(
    moods: List<MoodStat>,
    onMoodClick: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text("Reading Moods", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Tap any mood to filter your library",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            moods.forEach { stat ->
                val color = moodColor(stat.mood)
                val animatedFraction by animateFloatAsState(
                    targetValue = stat.fraction,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 220f),
                    label = "mood_${stat.mood}"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onMoodClick(stat.mood) }
                        .padding(vertical = 4.dp)
                        .testTag("mood_bar_${stat.mood}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stat.mood.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "${stat.count}",
                            style = MaterialTheme.typography.labelMedium,
                            color = color
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedFraction.coerceAtLeast(0.05f))
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaceDonutCard(paceCounts: Map<BookPace, Int>) {
    val chart = LocalFolioChartColors.current
    val total = paceCounts.values.sum().coerceAtLeast(1)
    val ordered = listOf(
        BookPace.FAST to chart.coral,
        BookPace.MEDIUM to chart.amber,
        BookPace.SLOW to chart.teal
    ).filter { (paceCounts[it.first] ?: 0) > 0 }

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Pace Breakdown", style = MaterialTheme.typography.headlineSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 20.dp.toPx()
                        val diameter = size.minDimension - stroke
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        var startAngle = -90f
                        val gap = if (ordered.size > 1) 4f else 0f
                        ordered.forEach { (pace, color) ->
                            val count = paceCounts[pace] ?: 0
                            val sweep = ((count.toFloat() / total.toFloat()) * 360f) - gap
                            drawArc(
                                color = color,
                                startAngle = startAngle,
                                sweepAngle = sweep.coerceAtLeast(2f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = Size(diameter, diameter),
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            startAngle += sweep + gap
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(total.toString(), style = MaterialTheme.typography.headlineMedium)
                        Text("paced", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    ordered.forEach { (pace, color) ->
                        val count = paceCounts[pace] ?: 0
                        val pct = (count * 100f / total).toInt()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(pace.label, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(
                                text = "$count ($pct%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatSplitCard(formatCounts: Map<BookFormat, Int>) {
    val chart = LocalFolioChartColors.current
    val total = formatCounts.values.sum().coerceAtLeast(1)
    val items = listOf(
        BookFormat.PRINT to chart.teal,
        BookFormat.DIGITAL to chart.plum,
        BookFormat.AUDIO to chart.amber
    )

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Format Mix", style = MaterialTheme.typography.headlineSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items.forEach { (format, color) ->
                    val count = formatCounts[format] ?: 0
                    if (count > 0) {
                        Box(
                            modifier = Modifier
                                .weight(count.toFloat())
                                .fillMaxHeight()
                                .background(color)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                items.forEach { (format, color) ->
                    val count = formatCounts[format] ?: 0
                    val pct = (count * 100f / total).toInt()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Text("${format.label} $pct%", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingHistogramCard(
    buckets: List<RatingBucket>,
    ratedCount: Int
) {
    val gold = LocalFolioChartColors.current.starGold
    val maxBucket = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Star Ratings", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "$ratedCount rated",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                buckets.forEach { bucket ->
                    val heightFraction by animateFloatAsState(
                        targetValue = bucket.count.toFloat() / maxBucket.toFloat(),
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 200f),
                        label = "rating_${bucket.label}"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Bottom,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = bucket.count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .fillMaxHeight(heightFraction.coerceAtLeast(0.06f) * 0.72f)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                .background(if (bucket.count > 0) gold else gold.copy(alpha = 0.16f))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = bucket.label,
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
