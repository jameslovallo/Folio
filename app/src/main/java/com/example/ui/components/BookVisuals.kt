package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.FolioImageLoader
import com.example.data.model.ReadStatus
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.LocalFolioChartColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BookCoverArt(
    title: String,
    author: String,
    coverUrl: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    onImageError: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    if (coverUrl.isNotBlank()) {
        val context = LocalContext.current
        val request = remember(coverUrl, context) {
            ImageRequest.Builder(context)
                .data(coverUrl)
                .memoryCacheKey(coverUrl)
                .diskCacheKey(coverUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .size(FolioImageLoader.COVER_TARGET_WIDTH_PX, FolioImageLoader.COVER_TARGET_HEIGHT_PX)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
            contentDescription = "$title cover",
            contentScale = ContentScale.Crop,
            onError = if (onImageError != null) { _ -> onImageError() } else null,
            modifier = modifier
                .clip(shape)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape),
            loading = {
                GeneratedBookCover(title = title, author = author, modifier = Modifier.fillMaxSize())
            },
            error = {
                GeneratedBookCover(title = title, author = author, modifier = Modifier.fillMaxSize())
            }
        )
    } else {
        GeneratedBookCover(
            title = title,
            author = author,
            modifier = modifier.clip(shape)
        )
    }
}

/**
 * Large player cover. Keeps the cover image's own aspect ratio and shows the
 * generated cover while loading or when no cover URL exists.
 */
@Composable
fun PlayerBookCover(
    title: String,
    author: String,
    coverUrl: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    onImageError: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    var aspectRatio by remember(coverUrl) { mutableStateOf(2f / 3f) }
    if (coverUrl.isNotBlank()) {
        val context = LocalContext.current
        val request = remember(coverUrl, context) {
            ImageRequest.Builder(context)
                .data(coverUrl)
                .memoryCacheKey(coverUrl)
                .diskCacheKey(coverUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .size(FolioImageLoader.COVER_TARGET_WIDTH_PX, FolioImageLoader.COVER_TARGET_HEIGHT_PX)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
            contentDescription = "$title cover",
            contentScale = ContentScale.Fit,
            onSuccess = { state ->
                val intrinsic = state.painter.intrinsicSize
                if (intrinsic.width.isFinite() && intrinsic.height.isFinite() &&
                    intrinsic.width > 0f && intrinsic.height > 0f
                ) {
                    aspectRatio = (intrinsic.width / intrinsic.height).coerceIn(0.45f, 1.8f)
                }
            },
            onError = if (onImageError != null) { _ -> onImageError() } else null,
            modifier = modifier
                .aspectRatio(aspectRatio)
                .clip(shape)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape),
            loading = {
                GeneratedBookCover(title = title, author = author, modifier = Modifier.fillMaxSize())
            },
            error = {
                GeneratedBookCover(title = title, author = author, modifier = Modifier.fillMaxSize())
            }
        )
    } else {
        GeneratedBookCover(
            title = title,
            author = author,
            modifier = modifier
                .aspectRatio(2f / 3f)
                .clip(shape)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
        )
    }
}

@Composable
fun GeneratedBookCover(
    title: String,
    author: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalFolioChartColors.current.coverPalette
    val baseColor = palette[abs(title.hashCode()) % palette.size]
    val highlight = Color.White.copy(alpha = 0.14f)
    val shadow = Color.Black.copy(alpha = 0.24f)

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(baseColor, baseColor.copy(alpha = 0.85f), shadow),
                    start = Offset.Zero,
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                )
            )
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        // Subtle editorial spine highlight bar on left edge
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(2.dp)
                .fillMaxSize()
                .background(highlight)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title.ifBlank { "Untitled" },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFFAF7F2)
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = author.ifBlank { "" },
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color(0xFFFAF7F2).copy(alpha = 0.78f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ExpressiveWavyProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    animateWave: Boolean = true
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 260f),
        label = "progress"
    )
    val phase = if (animateWave && animatedProgress > 0f && animatedProgress < 1f) {
        val infinite = rememberInfiniteTransition(label = "wave")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        ).value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val strokeWidth = 4.dp.toPx()
        val centerY = size.height / 2f
        val endX = size.width * animatedProgress
        val amplitude = if (animatedProgress > 0.02f) 3.dp.toPx() else 0f
        val wavelength = 24.dp.toPx()

        // Track line
        drawLine(
            color = trackColor,
            start = Offset(endX.coerceAtLeast(strokeWidth), centerY),
            end = Offset(size.width, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Wavy active progress path
        if (endX > 1f) {
            val path = Path()
            var x = 0f
            val step = 2f
            while (x <= endX) {
                val y = centerY + sin((x / wavelength) * 2f * PI.toFloat() - phase) * amplitude
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += step
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Endpoint pill dot
            drawCircle(
                color = activeColor,
                radius = 4.5.dp.toPx(),
                center = Offset(
                    endX,
                    centerY + sin((endX / wavelength) * 2f * PI.toFloat() - phase) * amplitude
                )
            )
        }
    }
}

@Composable
fun StatusBadge(
    status: ReadStatus,
    modifier: Modifier = Modifier
) {
    val chart = LocalFolioChartColors.current
    val (container, content, icon) = when (status) {
        ReadStatus.CURRENTLY_READING -> Triple(
            chart.amber.copy(alpha = 0.16f),
            chart.amber,
            Icons.Rounded.AutoStories
        )
        ReadStatus.READ -> Triple(
            chart.sage.copy(alpha = 0.16f),
            chart.sage,
            Icons.Rounded.CheckCircle
        )
        ReadStatus.TO_READ -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.Bookmark
        )
        ReadStatus.DNF -> Triple(
            chart.coral.copy(alpha = 0.16f),
            chart.coral,
            Icons.Rounded.Close
        )
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = content
            )
        }
    }
}

@Composable
fun RatingPill(
    rating: Double,
    modifier: Modifier = Modifier
) {
    val gold = LocalFolioChartColors.current.starGold
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = gold.copy(alpha = 0.15f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = gold,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = formatQuarterStar(rating),
                style = MaterialTheme.typography.labelSmall,
                color = gold
            )
        }
    }
}

/**
 * Interactive quarter-star rating control matching The StoryGraph's 0.25-star precision.
 */
@Composable
fun QuarterStarPicker(
    rating: Double?,
    onRatingChange: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val gold = LocalFolioChartColors.current.starGold
    val current = rating ?: 0.0

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (i in 1..5) {
                    val icon = when {
                        current >= i -> Icons.Rounded.Star
                        current >= i - 0.5 -> Icons.Rounded.StarHalf
                        else -> Icons.Rounded.StarOutline
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (current >= i - 0.75) gold else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (current > 0.0) "${formatQuarterStar(current)} / 5" else "Unrated",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (current > 0.0) gold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(
                    onClick = {
                        val next = (current - 0.25).coerceAtLeast(0.0)
                        onRatingChange(if (next == 0.0) null else next)
                    },
                    modifier = Modifier.testTag("rating_minus_quarter")
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease rating by 0.25", modifier = Modifier.size(18.dp))
                }
                FilledTonalIconButton(
                    onClick = {
                        val next = (current + 0.25).coerceAtMost(5.0)
                        onRatingChange(next)
                    },
                    modifier = Modifier.testTag("rating_plus_quarter")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase rating by 0.25", modifier = Modifier.size(18.dp))
                }
            }
        }
        Slider(
            value = current.toFloat(),
            onValueChange = { raw ->
                val snapped = (raw * 4f).roundToInt() / 4.0
                onRatingChange(if (snapped <= 0.0) null else snapped.coerceAtMost(5.0))
            },
            valueRange = 0f..5f,
            steps = 19, // 20 intervals of 0.25
            colors = SliderDefaults.colors(
                thumbColor = gold,
                activeTrackColor = gold,
                inactiveTrackColor = gold.copy(alpha = 0.2f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rating_slider")
        )
    }
}

@Composable
fun moodColor(mood: String): Color {
    val chart = LocalFolioChartColors.current
    return when (mood.lowercase(Locale.US)) {
        "adventurous", "inspiring", "hopeful" -> chart.teal
        "funny", "lighthearted", "relaxing" -> chart.amber
        "emotional", "sad", "reflective" -> chart.plum
        "informative", "challenging" -> chart.sage
        "tense", "dark" -> chart.coral
        else -> chart.slate
    }
}

fun formatQuarterStar(value: Double): String {
    val snapped = (value * 4.0).roundToInt() / 4.0
    return when {
        snapped % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", snapped)
        (snapped * 2.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1f", snapped)
        else -> String.format(Locale.US, "%.2f", snapped)
    }
}
