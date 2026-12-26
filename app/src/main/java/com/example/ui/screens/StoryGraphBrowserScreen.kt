package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val STORYGRAPH_EXPORT_URL = "https://app.thestorygraph.com/user-export"
private const val MAX_CSV_BYTES = 25L * 1024L * 1024L // 25 MB safety cap
private const val MAX_REDIRECT_HOPS = 5

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StoryGraphBrowserScreen(
    onCsvDownloaded: (String) -> Unit,
    onSyncError: (String) -> Unit,
    onSessionCleared: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var pageHost by remember { mutableStateOf("app.thestorygraph.com") }
    var isLoading by remember { mutableStateOf(true) }
    var isDownloadingCsv by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }

    val downloadClient = remember {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("sg_browser_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                    }
                },
                title = {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Secure HTTPS",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = pageHost,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.reload() },
                        modifier = Modifier.testTag("sg_browser_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload page")
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Browser options")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Go to Export Page") },
                                onClick = {
                                    menuExpanded = false
                                    webViewRef?.loadUrl(STORYGRAPH_EXPORT_URL)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sign Out & Clear Cookies") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    clearStoryGraphBrowserSession(webViewRef)
                                    onSessionCleared()
                                }
                            )
                        }
                    }
                }
            )

            // Concise step-by-step sync guidance bar
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = if (isDownloadingCsv) {
                            "Downloading and importing your StoryGraph CSV…"
                        } else {
                            "Sign in directly on StoryGraph, generate your export, then tap Download — Folio syncs the CSV automatically."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            AnimatedVisibility(visible = isLoading || isDownloadingCsv) {
                if (isDownloadingCsv) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { (loadProgress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            builtInZoomControls = false
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                        }

                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return true
                                val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
                                if (scheme != "https") {
                                    // Block http, javascript, file, content, and data schemes
                                    return true
                                }
                                return !isAllowedStoryGraphHost(uri.host)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                loadProgress = 15
                                url?.let { raw ->
                                    Uri.parse(raw).host?.let { pageHost = it }
                                }
                                canGoBack = view?.canGoBack() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                loadProgress = 100
                                url?.let { raw ->
                                    Uri.parse(raw).host?.let { pageHost = it }
                                }
                                canGoBack = view?.canGoBack() == true
                            }
                        }

                        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                            val uri = runCatching { Uri.parse(url) }.getOrNull()
                            val scheme = uri?.scheme?.lowercase(Locale.US).orEmpty()
                            val host = uri?.host.orEmpty()
                            val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType).lowercase(Locale.US)
                            val looksLikeCsv = guessedName.endsWith(".csv") ||
                                mimeType.orEmpty().contains("csv", ignoreCase = true) ||
                                url.contains("export", ignoreCase = true)

                            if (scheme != "https" || !isAllowedStoryGraphHost(host)) {
                                onSyncError("Blocked download from an unexpected address.")
                                return@setDownloadListener
                            }
                            if (!looksLikeCsv) {
                                onSyncError("Please tap the CSV export download link on StoryGraph.")
                                return@setDownloadListener
                            }

                            isDownloadingCsv = true
                            scope.launch {
                                val result = fetchStoryGraphCsv(
                                    client = downloadClient,
                                    initialUrl = url,
                                    userAgent = userAgent.orEmpty()
                                )
                                isDownloadingCsv = false
                                result.fold(
                                    onSuccess = { csvText ->
                                        onCsvDownloaded(csvText)
                                    },
                                    onFailure = { error ->
                                        onSyncError(
                                            error.localizedMessage?.takeIf { it.isNotBlank() }
                                                ?: "Could not download the CSV export. Try downloading in your browser and importing the file."
                                        )
                                    }
                                )
                            }
                        }

                        loadUrl(STORYGRAPH_EXPORT_URL)
                    }
                }
            )
        }
    }
}

private fun isAllowedStoryGraphHost(host: String?): Boolean {
    if (host.isNullOrBlank()) return false
    val normalized = host.lowercase(Locale.US)
    return normalized == "thestorygraph.com" || normalized.endsWith(".thestorygraph.com")
}

private suspend fun fetchStoryGraphCsv(
    client: OkHttpClient,
    initialUrl: String,
    userAgent: String
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        var currentUrl = initialUrl
        var hops = 0

        while (hops < MAX_REDIRECT_HOPS) {
            val uri = Uri.parse(currentUrl)
            if (uri.scheme?.lowercase(Locale.US) != "https") {
                throw IOException("Only HTTPS downloads are allowed.")
            }
            val requestBuilder = Request.Builder()
                .url(currentUrl)
                .get()
            if (userAgent.isNotBlank()) {
                requestBuilder.header("User-Agent", userAgent)
            }
            // Only attach StoryGraph session cookies to first-party StoryGraph hosts;
            // never forward them to third-party storage/CDN redirects.
            if (isAllowedStoryGraphHost(uri.host)) {
                val cookie = CookieManager.getInstance().getCookie(currentUrl)
                if (!cookie.isNullOrBlank()) {
                    requestBuilder.header("Cookie", cookie)
                }
            }

            val response = client.newCall(requestBuilder.build()).execute()
            response.use { res ->
                if (res.code in setOf(301, 302, 303, 307, 308)) {
                    val location = res.header("Location")
                        ?: throw IOException("Download redirect had no destination.")
                    val resolved = res.request.url.resolve(location)?.toString()
                        ?: throw IOException("Invalid download redirect URL.")
                    currentUrl = resolved
                    hops++
                } else {
                    if (!res.isSuccessful) {
                        throw IOException("StoryGraph returned HTTP ${res.code}.")
                    }
                    val body = res.body ?: throw IOException("Empty download response.")
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_CSV_BYTES) {
                        throw IOException("Export file is larger than 25 MB.")
                    }
                    val bytes = readCappedBytes(body.byteStream(), MAX_CSV_BYTES)
                    val text = bytes.toString(Charsets.UTF_8)
                    if (!text.contains("Title", ignoreCase = true)) {
                        throw IOException("Downloaded file does not look like a StoryGraph CSV export.")
                    }
                    return@runCatching text
                }
            }
        }
        throw IOException("Too many redirects while downloading export.")
    }
}

private fun readCappedBytes(stream: java.io.InputStream, maxBytes: Long): ByteArray {
    val buffer = ByteArray(8192)
    val output = java.io.ByteArrayOutputStream()
    var total = 0L
    while (true) {
        val read = stream.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
            throw IOException("Export file is larger than 25 MB.")
        }
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

fun clearStoryGraphBrowserSession(webView: WebView? = null) {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
    webView?.clearCache(true)
    webView?.clearHistory()
    webView?.loadUrl(STORYGRAPH_EXPORT_URL)
}
