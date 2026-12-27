package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

// Fixed plant order: shelves cycle through this list from top to bottom.
internal val shelfPlantDrawables = listOf(
    R.drawable.plant_echeveria,
    R.drawable.plant_aloe,
    R.drawable.plant_cactus,
    R.drawable.plant_jade,
    R.drawable.plant_pearls,
    R.drawable.plant_haworthia,
    R.drawable.plant_prickly_pear,
    R.drawable.plant_burros_tail,
    R.drawable.plant_panda,
    R.drawable.plant_snake,
    R.drawable.plant_paddle,
    R.drawable.plant_moon_cactus
)

@Composable
fun ShelfPlant(
    plantIndex: Int,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(
            shelfPlantDrawables[Math.floorMod(plantIndex, shelfPlantDrawables.size)]
        ),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

/**
 * The library shelf plank: a tinted rounded board with a top highlight and a
 * soft shadow that extends below the 16dp layout slot without changing spacing.
 */
@Composable
fun ShelfPlank(
    modifier: Modifier = Modifier,
    shelfTint: Color = MaterialTheme.colorScheme.secondaryContainer
) {
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceHighest = MaterialTheme.colorScheme.surfaceContainerHighest
    val surfaceLowest = MaterialTheme.colorScheme.surfaceContainerLowest
    val outlineSubtle = MaterialTheme.colorScheme.outlineVariant
    // In dark theme the plank shares the series-order ribbon surface tone and
    // is lit from above with a small top-to-bottom gradient and soft highlight.
    val darkShelf = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val ribbonSurface = MaterialTheme.colorScheme.primaryContainer
    // Light shelves use a darker, more saturated tonal color derived from the
    // shelf tint hue so they keep the theme palette.
    val lightHsl = shelfTint.toHsl()
    val lightHue = lightHsl[0]
    val lightSat = (lightHsl[1] * 0.78f).coerceIn(0.45f, 0.68f)
    val shelfTopColor =
        if (darkShelf) lerp(ribbonSurface, surfaceHighest, 0.22f)
        else Color.hsl(lightHue, lightSat, 0.64f)
    val shelfBottomColor =
        if (darkShelf) lerp(ribbonSurface, surfaceHigh, 0.18f)
        else Color.hsl(lightHue, lightSat, 0.51f)
    val shelfHighlightColor =
        if (darkShelf) lerp(ribbonSurface, Color.White, 0.18f)
        else Color.hsl(lightHue, lightSat * 0.65f, 0.80f)
    val shelfEdgeColor =
        if (darkShelf) surfaceLowest.copy(alpha = 0.55f)
        else Color.hsl(lightHue, lightSat, 0.38f).copy(alpha = 0.75f)
    val shelfShadowColor = outlineSubtle.copy(alpha = 0.28f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(20.dp)
    ) {
        // Taller canvas draws the shadow past the 20dp layout slot without
        // changing spacing.
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .requiredHeight(32.dp)
                .align(Alignment.TopStart)
        ) {
            val plankTop = 4.dp.toPx()
            val plankHeight = 9.dp.toPx()
            val plankBottom = plankTop + plankHeight
            val radius = 4.dp.toPx()
            val highlightHeight = 2.5.dp.toPx()

            // Soft shadow sits strictly below the plank and fades out below
            // the shelf without taking layout space.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        shelfShadowColor,
                        Color.Transparent
                    ),
                    startY = plankBottom,
                    endY = size.height
                ),
                topLeft = Offset(8.dp.toPx(), plankBottom),
                size = Size(
                    (size.width - 16.dp.toPx()).coerceAtLeast(0f),
                    (size.height - plankBottom).coerceAtLeast(0f)
                )
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        shelfTopColor,
                        shelfBottomColor
                    ),
                    startY = plankTop,
                    endY = plankBottom
                ),
                topLeft = Offset(0f, plankTop),
                size = Size(size.width, plankHeight),
                cornerRadius = CornerRadius(radius, radius)
            )

            // Highlight band clipped to the plank shape so its top corners
            // follow the same radius.
            val plankPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = plankTop,
                        right = size.width,
                        bottom = plankBottom,
                        cornerRadius = CornerRadius(radius, radius)
                    )
                )
            }
            clipPath(plankPath) {
                // Top band with rounded top corners and square bottom corners.
                drawRect(
                    color = shelfHighlightColor,
                    topLeft = Offset(0f, plankTop),
                    size = Size(size.width, highlightHeight)
                )
            }

            // The dark shelf has no bottom edge line so its base stays solid.
            if (!darkShelf) {
                drawLine(
                    color = shelfEdgeColor,
                    start = Offset(radius, plankTop + 0.8.dp.toPx()),
                    end = Offset(size.width - radius, plankTop + 0.8.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
    }
}

private fun Color.toHsl(): FloatArray {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    val d = max - min
    val s = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return floatArrayOf(h, s.coerceIn(0f, 1f), l)
}

/** Stacked icon + label action used under shelves and in the book detail sheet. */
@Composable
fun StackedActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    labelMaxLines: Int = 1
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
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = labelMaxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
