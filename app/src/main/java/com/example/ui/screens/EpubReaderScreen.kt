package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Simple EPUB text reader with a page-curl turn animation: drag or tap the
 * left/right edges to turn pages; the current page curls around its spine edge.
 */
@Composable
fun EpubReaderScreen(
    title: String,
    pages: List<String>,
    initialPage: Int,
    onPageChanged: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safePages = if (pages.isEmpty()) listOf("This EPUB has no readable text.") else pages
    var page by remember { mutableStateOf(initialPage.coerceIn(0, safePages.lastIndex)) }
    val scope = rememberCoroutineScope()
    val curl = remember { Animatable(0f) }

    BackHandler(onBack = onClose)

    fun turnForward() {
        if (page >= safePages.lastIndex || curl.isRunning || curl.value > 0f) return
        scope.launch {
            curl.animateTo(1f, tween(durationMillis = 380))
            page += 1
            curl.snapTo(0f)
            onPageChanged(page)
        }
    }

    fun turnBackward() {
        if (page <= 0 || curl.isRunning) return
        scope.launch {
            page -= 1
            onPageChanged(page)
            curl.snapTo(1f)
            curl.animateTo(0f, tween(durationMillis = 380))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("epub_reader")
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("epub_reader_close")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close reader"
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = "${page + 1} / ${safePages.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .pointerInput(safePages.size, page) {
                        var dragTotal = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragTotal = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragTotal += dragAmount
                            },
                            onDragEnd = {
                                when {
                                    dragTotal < -80f && page < safePages.lastIndex -> turnForward()
                                    dragTotal > 80f && page > 0 -> turnBackward()
                                }
                            }
                        )
                    }
                    .pointerInput(safePages.size, page) {
                        detectTapGestures { offset ->
                            when {
                                offset.x > size.width * 0.65f -> turnForward()
                                offset.x < size.width * 0.25f -> turnBackward()
                            }
                        }
                    }
            ) {
                val curlingForward = curl.value > 0f
                val baseIndex = if (curlingForward && page < safePages.lastIndex) page + 1 else page
                ReaderPage(text = safePages[baseIndex], modifier = Modifier.fillMaxSize())

                if (curlingForward) {
                    ReaderPage(
                        text = safePages[page],
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationY = -165f * curl.value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                cameraDistance = 14f * density
                            }
                            .drawWithContent {
                                drawContent()
                                drawRect(Color.Black.copy(alpha = 0.30f * curl.value))
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderPage(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 29.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
