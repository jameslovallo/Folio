package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.remote.PlayStoreIconResolver
import com.example.data.remote.ServiceFormat

private data class ServiceIconSpec(
    val packageNames: List<String> = emptyList(),
    val faviconDomain: String? = null
)

private fun resolveServiceIconSpec(serviceName: String): ServiceIconSpec {
    val key = serviceName.trim().lowercase()
    return when {
        key.contains("play books") -> ServiceIconSpec(
            packageNames = listOf("com.google.android.apps.books")
        )
        key.contains("google books") -> ServiceIconSpec(
            packageNames = listOf("com.google.android.apps.books")
        )
        key.contains("kindle") -> ServiceIconSpec(
            packageNames = listOf("com.amazon.kindle"),
            faviconDomain = "read.amazon.com"
        )
        key.contains("kobo") -> ServiceIconSpec(
            packageNames = listOf("com.kobobooks.android"),
            faviconDomain = "kobo.com"
        )
        key.contains("libby") -> ServiceIconSpec(
            packageNames = listOf("com.overdrive.mobile.android.libby"),
            faviconDomain = "libbyapp.com"
        )
        key.contains("open library") -> ServiceIconSpec(
            faviconDomain = "openlibrary.org"
        )
        key.contains("audible") -> ServiceIconSpec(
            packageNames = listOf("com.audible.application"),
            faviconDomain = "audible.com"
        )
        key.contains("spotify") -> ServiceIconSpec(
            packageNames = listOf("com.spotify.music"),
            faviconDomain = "open.spotify.com"
        )
        key.contains("libro") -> ServiceIconSpec(
            packageNames = listOf("fm.libro.librofm"),
            faviconDomain = "libro.fm"
        )
        key.contains("bookshop") -> ServiceIconSpec(
            faviconDomain = "bookshop.org"
        )
        key.contains("barnes") || key.contains("nook") -> ServiceIconSpec(
            packageNames = listOf("bn.ereader"),
            faviconDomain = "barnesandnoble.com"
        )
        key.contains("amazon") -> ServiceIconSpec(
            packageNames = listOf("com.amazon.mShop.android.shopping", "com.amazon.kindle"),
            faviconDomain = "amazon.com"
        )
        key.contains("local library") || key.contains("worldcat") -> ServiceIconSpec(
            faviconDomain = "worldcat.org"
        )
        else -> ServiceIconSpec()
    }
}

private fun loadInstalledAppIcon(
    context: Context,
    packageNames: List<String>,
    sizePx: Int
): ImageBitmap? {
    val pm = context.packageManager
    for (pkg in packageNames) {
        val drawable = runCatching { pm.getApplicationIcon(pkg) }.getOrNull() ?: continue
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is AdaptiveIconDrawable) {
            val bitmap = runCatching {
                val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                // AdaptiveIconDrawable layers are 108dp with a 72dp visible safe zone (1.5x ratio).
                // Drawing both layers scaled to 1.5x fills the square container without any OS mask
                // so every icon shares the exact same RoundedCornerShape clip.
                val extra = (sizePx * 0.25f).toInt()
                drawable.background?.let { bg ->
                    bg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                    bg.draw(canvas)
                }
                drawable.foreground?.let { fg ->
                    fg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                    fg.draw(canvas)
                }
                out
            }.getOrNull()
            if (bitmap != null) return bitmap.asImageBitmap()
        }
        val bitmap = runCatching {
            drawable.toBitmap(width = sizePx, height = sizePx)
        }.getOrNull()
        if (bitmap != null) return bitmap.asImageBitmap()
    }
    return null
}

fun serviceFormatFromLabel(label: String): ServiceFormat =
    ServiceFormat.entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) }
        ?: ServiceFormat.EBOOK

/**
 * Displays the authentic app icon for a reading/listening service:
 * 1) Uses the installed Android app's launcher icon (full-bleed) when present.
 * 2) Fetches and caches the official icon from the app's Google Play Store listing.
 * 3) Falls back to the service's web icon (for services without a Play Store listing).
 * 4) Falls back to a Material format icon if offline or unavailable.
 */
@Composable
fun ServiceAppIcon(
    serviceName: String,
    format: ServiceFormat,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    fallbackTint: Color = LocalContentColor.current,
    fallbackContainerColor: Color? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx().coerceAtLeast(32) }
    val spec = remember(serviceName) { resolveServiceIconSpec(serviceName) }
    val installedIcon = remember(serviceName, sizePx) {
        if (spec.packageNames.isEmpty()) null else loadInstalledAppIcon(context, spec.packageNames, sizePx)
    }
    val playPackage = spec.packageNames.firstOrNull()
    val playIconState by produceState<Pair<String?, Boolean>>(
        initialValue = if (installedIcon == null && playPackage != null) {
            val cached = PlayStoreIconResolver.getCachedIconUrl(context, playPackage)
            cached to (cached != null)
        } else {
            null to true
        },
        key1 = playPackage,
        key2 = installedIcon != null
    ) {
        if (installedIcon == null && playPackage != null && value.first == null) {
            val resolved = PlayStoreIconResolver.resolveIconUrl(context, playPackage)
            value = resolved to true
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    val formatIcon = when (format) {
        ServiceFormat.EBOOK -> Icons.AutoMirrored.Rounded.MenuBook
        ServiceFormat.AUDIOBOOK -> Icons.Rounded.Headphones
        ServiceFormat.PRINT -> Icons.Rounded.AutoStories
    }
    val iconInset = if (size >= 36.dp) 10.dp else 2.dp

    val fallbackContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (fallbackContainerColor != null) {
                        Modifier.background(fallbackContainerColor)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = formatIcon,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size((size - iconInset * 2).coerceAtLeast(16.dp))
            )
        }
    }

    val (playStoreIconUrl, playStoreLookupDone) = playIconState
    val remoteIconUrl = when {
        playStoreIconUrl != null -> playStoreIconUrl
        playStoreLookupDone && spec.faviconDomain != null ->
            "https://www.google.com/s2/favicons?domain=${spec.faviconDomain}&sz=128"
        else -> null
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            installedIcon != null -> {
                Image(
                    bitmap = installedIcon,
                    contentDescription = serviceName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            remoteIconUrl != null -> {
                val request = remember(remoteIconUrl) {
                    ImageRequest.Builder(context)
                        .data(remoteIconUrl)
                        .crossfade(true)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = serviceName,
                    contentScale = ContentScale.Crop,
                    loading = { fallbackContent() },
                    error = { fallbackContent() },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                )
            }
            else -> fallbackContent()
        }
    }
}
