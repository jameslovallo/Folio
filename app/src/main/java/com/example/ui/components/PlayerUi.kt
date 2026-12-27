package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.media3.cast.MediaRouteButton
import androidx.media3.common.util.UnstableApi
import com.example.R
import kotlinx.coroutines.delay
import java.util.Locale

fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
fun MiniPlayerBar(
    title: String,
    subtitle: String,
    seriesTitle: String = "",
    authorLabel: String = "",
    coverTitle: String,
    coverAuthor: String,
    coverUrl: String,
    isPlaying: Boolean,
    progress: Float,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onExpand,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_player_bar"),
        shape = RectangleShape,
        // Same explicit container color as the full player so the bar never
        // changes tone between the restored player and the mini player.
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerBookCover(
                    title = coverTitle.ifBlank { title },
                    author = coverAuthor,
                    coverUrl = coverUrl,
                    cornerRadius = 6.dp,
                    // Same width as the play button, so the art is larger.
                    modifier = Modifier.width(48.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Same label format as the shelves: series · authors.
                    val metaLabel = authorLabel.ifBlank { subtitle }
                    val shelfLabel = buildAnnotatedString {
                        if (seriesTitle.isNotBlank()) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                append(seriesTitle)
                            }
                        }
                        if (metaLabel.isNotBlank()) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                if (seriesTitle.isNotBlank()) append(" \u2022 ")
                                append(metaLabel)
                            }
                        }
                    }
                    if (shelfLabel.isNotEmpty()) {
                        Text(
                            text = shelfLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Progress indicator floats inside the text container, below the text.
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                    )
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.testTag("mini_player_play")) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SkipButton(
    seconds: Int,
    forward: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = LocalContentColor.current
    IconButton(
        onClick = onClick,
        modifier = modifier.size(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(38.dp)) {
                val strokeWidth = 2.4.dp.toPx()
                val radius = (size.minDimension - strokeWidth) / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val startAngle = if (forward) -30f else 210f
                val sweepAngle = if (forward) 300f else -300f
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                val dir = if (forward) 1f else -1f
                val topY = cy - radius
                val head = strokeWidth * 1.7f
                val arrow = Path().apply {
                    moveTo(cx + dir * head * 1.2f, topY + strokeWidth * 0.2f)
                    lineTo(cx - dir * head * 0.5f, topY - head * 0.95f)
                    lineTo(cx - dir * head * 0.5f, topY + head * 1.15f)
                    close()
                }
                drawPath(arrow, color)
            }
            Text(
                text = seconds.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun FullPlayerOverlay(
    title: String,
    subtitle: String,
    coverTitle: String,
    coverAuthor: String,
    coverUrl: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    boostEnabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleBoost: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var seeking by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    // Bumped on every touch of the slider so the idle timer restarts.
    var inputTick by remember { mutableStateOf(0) }
    LaunchedEffect(seeking, dragging, inputTick) {
        if (seeking && !dragging) {
            delay(3_000L)
            seeking = false
        }
    }
    // Circle while paused, rounded square while playing.
    val playCornerRadius by animateDpAsState(
        targetValue = if (isPlaying) 20.dp else 34.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f),
        label = "play_button_shape"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onCollapse, modifier = Modifier.testTag("full_player_collapse")) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize player")
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(48.dp))
            }

            Spacer(Modifier.weight(0.6f))
            PlayerBookCover(
                title = coverTitle.ifBlank { title },
                author = coverAuthor,
                coverUrl = coverUrl,
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .testTag("full_player_cover")
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(Modifier.weight(0.5f))

            val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            // Read-only bar until tapped; the tap opens the slider for seeking
            // and it returns to read-only after 3 seconds without input.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(
                    targetState = seeking,
                    animationSpec = tween(durationMillis = 220),
                    label = "seek_mode"
                ) { editing ->
                    if (editing) {
                        val sliderValue = if (dragging) dragValue else progress
                        Slider(
                            value = sliderValue,
                            onValueChange = {
                                dragging = true
                                dragValue = it
                                inputTick++
                            },
                            onValueChangeFinished = {
                                dragging = false
                                onSeekTo((dragValue * safeDuration).toLong())
                                inputTick++
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("full_player_slider")
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClickLabel = "Seek") {
                                    seeking = true
                                    inputTick++
                                }
                                .testTag("full_player_progress"),
                            contentAlignment = Alignment.Center
                        ) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatPlayerTime(positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatPlayerTime(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onToggleBoost,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("full_player_boost")
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (boostEnabled) {
                                R.drawable.ic_sound_detection_loud_sound_filled
                            } else {
                                R.drawable.ic_sound_detection_loud_sound
                            }
                        ),
                        contentDescription = if (boostEnabled) "Volume boost on" else "Volume boost off",
                        modifier = Modifier.size(24.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
                ) {
                    SkipButton(
                        seconds = 15,
                        forward = false,
                        contentDescription = "Skip back 15 seconds",
                        onClick = onSeekBack,
                        modifier = Modifier.testTag("full_player_back_15")
                    )
                    FilledIconButton(
                        onClick = onTogglePlay,
                        shape = RoundedCornerShape(playCornerRadius),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("full_player_play")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    SkipButton(
                        seconds = 30,
                        forward = true,
                        contentDescription = "Skip forward 30 seconds",
                        onClick = onSeekForward,
                        modifier = Modifier.testTag("full_player_forward_30")
                    )
                }
                MediaRouteButton(
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("full_player_cast")
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
