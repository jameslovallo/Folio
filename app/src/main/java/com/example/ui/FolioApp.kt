package com.example.ui

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.EpubParser
import com.example.data.LibraryFiles
import com.example.data.local.CsvFormat
import com.example.data.model.AttachmentEntity
import com.example.data.model.SearchFilter
import com.example.data.model.pickResumeAudioTrack
import com.example.playback.LocalMediaServer
import com.example.playback.PlaybackService
import com.example.ui.components.FullPlayerOverlay
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.BookEditorSheet
import com.example.ui.screens.EpubReaderScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StoryGraphSyncScreen
import com.example.ui.screens.formatSeriesAuthors
import com.example.ui.screens.groupBySeriesShelves
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val META_COVER_TITLE = PlaybackService.META_COVER_TITLE
private const val META_COVER_AUTHOR = PlaybackService.META_COVER_AUTHOR
private const val META_COVER_URL = PlaybackService.META_COVER_URL

@Composable
fun FolioApp(viewModel: FolioViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val allAttachments by viewModel.allAttachments.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val isAttachingFiles by viewModel.isAttachingFiles.collectAsStateWithLifecycle()
    val attachProgress by viewModel.attachProgress.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val previewDescription by viewModel.previewDescription.collectAsStateWithLifecycle()
    val isLoadingDescription by viewModel.isLoadingDescription.collectAsStateWithLifecycle()
    val lastImportResult by viewModel.lastImportResult.collectAsStateWithLifecycle()
    val matchSearchState by viewModel.matchSearchState.collectAsStateWithLifecycle()
    val readingServicesState by viewModel.readingServicesState.collectAsStateWithLifecycle()
    val restoreAttachment by viewModel.restoreAttachment.collectAsStateWithLifecycle()

    var showAccount by rememberSaveable { mutableStateOf(false) }
    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var editorVisible by remember { mutableStateOf(false) }
    var editingBookId by remember { mutableStateOf<Long?>(null) }
    var detailFromSearch by remember { mutableStateOf(false) }
    val activeEditingBook = remember(editingBookId, libraryState.allBooks) {
        editingBookId?.let { id -> libraryState.allBooks.find { it.id == id } }
    }
    val editingAttachments = remember(allAttachments, editingBookId) {
        editingBookId?.let { id -> allAttachments.filter { it.bookId == id } }.orEmpty()
    }

    // Reader state
    var epubReaderAttachment by remember { mutableStateOf<AttachmentEntity?>(null) }
    var epubReaderPages by remember { mutableStateOf<List<String>>(emptyList()) }
    var epubReaderTitle by remember { mutableStateOf("") }

    // Player state
    val sessionToken = remember {
        SessionToken(context, ComponentName(context, PlaybackService::class.java))
    }
    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    var nowPlayingAttachmentId by remember { mutableStateOf<Long?>(null) }
    var currentAudioTitle by remember { mutableStateOf("") }
    var currentAudioSubtitle by remember { mutableStateOf("") }
    var currentAudioCoverTitle by remember { mutableStateOf("") }
    var currentAudioCoverAuthor by remember { mutableStateOf("") }
    var currentAudioCoverUrl by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var boostEnabled by remember { mutableStateOf(false) }
    var currentAudioBookId by remember { mutableStateOf<Long?>(null) }
    var showFullPlayer by remember { mutableStateOf(false) }
    // The system back gesture closes the now playing screen before the app.
    BackHandler(enabled = showFullPlayer) { showFullPlayer = false }

    DisposableEffect(Unit) {
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                runCatching { mediaController = future.get() }
            },
            ContextCompat.getMainExecutor(context)
        )
        onDispose {
            runCatching { mediaController?.release() }
            runCatching { MediaController.releaseFuture(future) }
        }
    }

    var lastPolledMediaId by remember { mutableStateOf<Long?>(null) }
    var lastObservedPlaybackPositionMs by remember { mutableStateOf(0L) }
    var hasMovedSinceOpen by remember { mutableStateOf(false) }

    LaunchedEffect(mediaController) {
        val controller = mediaController ?: return@LaunchedEffect
        while (true) {
            val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()
            val playing = controller.isPlaying
            val pos = controller.currentPosition.coerceAtLeast(0L)
            val dur = controller.duration.takeIf { it > 0L } ?: 0L
            if (isPlaying != playing) isPlaying = playing
            if (positionMs != pos) positionMs = pos
            if (dur > 0L && durationMs != dur) durationMs = dur
            if (playing && kotlin.math.abs(pos - lastObservedPlaybackPositionMs) > 500L) {
                hasMovedSinceOpen = true
            }
            if (mediaId != null && mediaId != lastPolledMediaId) {
                lastPolledMediaId = mediaId
                lastObservedPlaybackPositionMs = pos
                // Read the book details from the player session so they survive
                // activity or composable state changes while audio keeps playing.
                val metadata = controller.currentMediaItem?.mediaMetadata
                val metaTitle = metadata?.title?.toString().orEmpty()
                if (metaTitle.isNotEmpty()) {
                    currentAudioTitle = metaTitle
                    currentAudioSubtitle = metadata?.artist?.toString().orEmpty()
                    currentAudioCoverTitle = metadata?.extras?.getString(META_COVER_TITLE)
                        ?.takeIf { it.isNotBlank() } ?: metaTitle
                    currentAudioCoverAuthor = metadata?.extras?.getString(META_COVER_AUTHOR)
                        .orEmpty()
                    currentAudioCoverUrl = metadata?.extras?.getString(META_COVER_URL).orEmpty()
                }
                nowPlayingAttachmentId = mediaId
                val liveBookId = allAttachments.firstOrNull { it.id == mediaId }?.bookId
                if (liveBookId != null && liveBookId != currentAudioBookId) {
                    currentAudioBookId = liveBookId
                    val savedBoost = viewModel.userPreferences.value.isVolumeBoosted(liveBookId)
                    if (savedBoost != boostEnabled) {
                        boostEnabled = savedBoost
                        val args = Bundle().apply {
                            putBoolean(PlaybackService.EXTRA_BOOST_ENABLED, savedBoost)
                        }
                        controller.sendCustomCommand(
                            SessionCommand(PlaybackService.COMMAND_VOLUME_BOOST, Bundle.EMPTY),
                            args
                        )
                    }
                }
            }
            delay(500)
        }
    }

    fun setVolumeBoost(enabled: Boolean, persist: Boolean = true) {
        boostEnabled = enabled
        val args = Bundle().apply { putBoolean(PlaybackService.EXTRA_BOOST_ENABLED, enabled) }
        mediaController?.sendCustomCommand(
            SessionCommand(PlaybackService.COMMAND_VOLUME_BOOST, Bundle.EMPTY),
            args
        )
        if (persist) {
            currentAudioBookId?.let { bookId -> viewModel.setBookVolumeBoost(bookId, enabled) }
        }
    }

    fun startAudio(
        attachment: AttachmentEntity,
        autoPlay: Boolean = true,
        freshTracks: List<AttachmentEntity>? = null
    ) {
        val controller = mediaController
        val file = viewModel.attachmentFile(attachment)
        if (controller == null || !file.exists()) {
            scope.launch {
                snackbarHostState.showSnackbar("Could not open ${attachment.displayName}")
            }
            return
        }
        // All audio files attached to the same book play as one continuous book,
        // in natural file name order.
        val sourceTracks = freshTracks ?: allAttachments
        val tracks = sourceTracks
            .filter { it.bookId == attachment.bookId && it.isAudio }
            .sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
            .filter { viewModel.attachmentFile(it).exists() }
            .ifEmpty { listOf(attachment) }
        val startIndex = tracks.indexOfFirst { it.id == attachment.id }.coerceAtLeast(0)
        val startTrack = tracks[startIndex]
        val book = libraryState.allBooks.find { it.id == attachment.bookId }
        val title = book?.title ?: attachment.displayName
        val subtitle = book?.authors?.takeIf { it.isNotBlank() } ?: book?.primaryAuthor.orEmpty()
        val items = tracks.map { track ->
            val trackFile = viewModel.attachmentFile(track)
            // Lets a Cast device stream this file over the local network.
            LocalMediaServer.register(track.id, trackFile)
            val extras = Bundle().apply {
                putString(META_COVER_TITLE, title)
                putString(META_COVER_AUTHOR, book?.primaryAuthor.orEmpty())
                putString(META_COVER_URL, book?.effectiveCoverUrl.orEmpty())
            }
            val artworkUri = book?.effectiveCoverUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(Uri.fromFile(trackFile))
                .setMimeType(LibraryFiles.mimeForName(track.displayName, track.kind))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(subtitle)
                        .setAlbumTitle(book?.series?.ifBlank { null })
                        .setArtworkUri(artworkUri)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                        .setExtras(extras)
                        .build()
                )
                .build()
        }
        controller.setMediaItems(items, startIndex, startTrack.positionMs.coerceAtLeast(0L))
        controller.prepare()
        if (autoPlay) controller.play()
        currentAudioTitle = title
        currentAudioSubtitle = subtitle
        currentAudioCoverTitle = title
        currentAudioCoverAuthor = book?.primaryAuthor.orEmpty()
        currentAudioCoverUrl = book?.effectiveCoverUrl.orEmpty()
        nowPlayingAttachmentId = startTrack.id
        lastPolledMediaId = startTrack.id
        lastObservedPlaybackPositionMs = startTrack.positionMs.coerceAtLeast(0L)
        hasMovedSinceOpen = false
        positionMs = startTrack.positionMs
        durationMs = startTrack.durationMs
        showFullPlayer = true
        currentAudioBookId = attachment.bookId
        setVolumeBoost(viewModel.userPreferences.value.isVolumeBoosted(attachment.bookId), persist = false)
        viewModel.setLastAudioAttachment(attachment.id)
    }

    fun resumeAudioAttachment(
        bookId: Long,
        sourceTracks: List<AttachmentEntity> = allAttachments
    ): AttachmentEntity? {
        val tracks = sourceTracks
            .filter { it.bookId == bookId && it.isAudio }
            .sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
        return pickResumeAudioTrack(tracks)
    }

    fun seekWithinBook(deltaMs: Long) {
        val controller = mediaController ?: return
        if (deltaMs < 0L) {
            controller.seekBack()
        } else {
            controller.seekForward()
        }
        hasMovedSinceOpen = true
        positionMs = controller.currentPosition.coerceAtLeast(0L)
    }

    fun formatSyncTimestamp(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%d:%02d", minutes, seconds)
        }
    }

    suspend fun applyRemoteProgressIfNewer(bookId: Long, showPromptIfPlaying: Boolean) {
        val controller = mediaController ?: return
        val freshTracks = viewModel.getAttachmentsForBookSnapshot(bookId)
            .filter { it.isAudio }
            .sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
        val target = pickResumeAudioTrack(freshTracks) ?: return
        val currentId = controller.currentMediaItem?.mediaId?.toLongOrNull()
        val currentPos = controller.currentPosition.coerceAtLeast(0L)
        val targetPos = target.positionMs.coerceAtLeast(0L)
        val delta = kotlin.math.abs(targetPos - currentPos)
        val differs = target.id != currentId || delta > 2_000L
        if (!differs) return
        val targetIndex = (0 until controller.mediaItemCount)
            .firstOrNull { controller.getMediaItemAt(it).mediaId == target.id.toString() }
            ?: return
        if (!controller.isPlaying) {
            controller.seekTo(targetIndex, targetPos)
            nowPlayingAttachmentId = target.id
            lastPolledMediaId = target.id
            lastObservedPlaybackPositionMs = targetPos
            positionMs = targetPos
            if (target.durationMs > 0L) durationMs = target.durationMs
        } else if (showPromptIfPlaying && (target.id != currentId || delta > 10_000L)) {
            val res = snackbarHostState.showSnackbar(
                message = "Newer position synced (${formatSyncTimestamp(targetPos)})",
                actionLabel = "Jump",
                duration = SnackbarDuration.Long
            )
            if (res == SnackbarResult.ActionPerformed) {
                controller.seekTo(targetIndex, targetPos)
                nowPlayingAttachmentId = target.id
                lastPolledMediaId = target.id
                lastObservedPlaybackPositionMs = targetPos
                positionMs = targetPos
                if (target.durationMs > 0L) durationMs = target.durationMs
            }
        }
    }

    fun openAttachment(attachment: AttachmentEntity, resumeAudio: Boolean = false, autoPlay: Boolean = true) {
        editorVisible = false
        editingBookId = null
        if (attachment.isAudio) {
            // Paint Now Playing immediately with local metadata so opening never blocks on SAF.
            val book = libraryState.allBooks.find { it.id == attachment.bookId }
            currentAudioTitle = book?.title ?: attachment.displayName
            currentAudioSubtitle = book?.authors?.takeIf { it.isNotBlank() } ?: book?.primaryAuthor.orEmpty()
            currentAudioCoverTitle = currentAudioTitle
            currentAudioCoverAuthor = book?.primaryAuthor.orEmpty()
            currentAudioCoverUrl = book?.effectiveCoverUrl.orEmpty()
            currentAudioBookId = attachment.bookId
            nowPlayingAttachmentId = attachment.id
            positionMs = attachment.positionMs
            durationMs = attachment.durationMs
            showFullPlayer = true

            scope.launch {
                // Fast check for remote progress before starting playback when user taps Play,
                // capped at 400ms so slow cloud folders never stall the player.
                val finishedQuickPull = if (autoPlay) {
                    withTimeoutOrNull(400L) {
                        runCatching { viewModel.pullProgressIfConfigured(force = true) }.getOrDefault(false)
                    } != null
                } else {
                    false
                }
                val freshTracks = viewModel.getAttachmentsForBookSnapshot(attachment.bookId)
                    .filter { it.isAudio }
                    .sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
                val freshSelected = freshTracks.firstOrNull { it.id == attachment.id } ?: attachment
                val target = if (resumeAudio) {
                    pickResumeAudioTrack(freshTracks) ?: freshSelected
                } else {
                    freshSelected
                }
                if (viewModel.attachmentFile(target).exists()) {
                    startAudio(target, autoPlay, freshTracks)
                } else {
                    snackbarHostState.showSnackbar("Loading ${target.displayName}…", duration = SnackbarDuration.Short)
                    val cached = viewModel.ensureAttachmentCached(target)
                    if (cached) {
                        startAudio(target, autoPlay, freshTracks)
                    } else {
                        showFullPlayer = false
                        snackbarHostState.showSnackbar("Could not find ${target.displayName} in sync folder")
                        return@launch
                    }
                }
                if (!finishedQuickPull) {
                    val updated = runCatching { viewModel.pullProgressIfConfigured(force = true) }.getOrDefault(false)
                    if (updated) {
                        applyRemoteProgressIfNewer(attachment.bookId, showPromptIfPlaying = autoPlay)
                    }
                }
            }
        } else {
            val book = libraryState.allBooks.find { it.id == attachment.bookId }
            val title = book?.title ?: attachment.displayName
            scope.launch {
                val file = viewModel.attachmentFile(attachment)
                if (!file.exists()) {
                    snackbarHostState.showSnackbar("Loading ${attachment.displayName}…", duration = SnackbarDuration.Short)
                    val cached = viewModel.ensureAttachmentCached(attachment)
                    if (!cached) {
                        snackbarHostState.showSnackbar("Could not find ${attachment.displayName} in sync folder")
                        return@launch
                    }
                }
                val pages = withContext(Dispatchers.IO) {
                    EpubParser.parse(file)
                }
                if (pages.isEmpty()) {
                    snackbarHostState.showSnackbar("Could not read ${attachment.displayName}")
                } else {
                    epubReaderTitle = title
                    epubReaderPages = pages
                    epubReaderAttachment = attachment
                    viewModel.setLastEpubAttachment(attachment.id)
                }
            }
        }
    }

    // Restore the last open ebook or audiobook after the app starts.
    LaunchedEffect(restoreAttachment, mediaController) {
        val attachment = restoreAttachment ?: return@LaunchedEffect
        if (attachment.isAudio && mediaController == null) return@LaunchedEffect
        viewModel.consumeRestoreAttachment()
        // Restore the player paused at the saved position; do not start playback.
        openAttachment(attachment, resumeAudio = true, autoPlay = false)
    }

    // Pull newer playback progress from the sync folder when returning to the app.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mediaController, currentAudioBookId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val controller = mediaController
                if (controller?.isPlaying == true) return@LifecycleEventObserver
                scope.launch {
                    val updated = runCatching { viewModel.pullProgressIfConfigured(force = true) }.getOrDefault(false)
                    if (!updated || controller == null || controller.isPlaying) return@launch
                    val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()
                    val bookId = currentAudioBookId
                        ?: mediaId?.let { id -> allAttachments.firstOrNull { it.id == id }?.bookId }
                        ?: return@launch
                    applyRemoteProgressIfNewer(bookId, showPromptIfPlaying = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Zero-permission SAF launchers for StoryGraph / Goodreads CSV import & export
    var pendingImportFormat by remember { mutableStateOf<CsvFormat?>(null) }
    var pendingExportFormat by remember { mutableStateOf(CsvFormat.STORYGRAPH) }
    var pendingPullAfterFolderPick by remember { mutableStateOf(false) }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val hint = pendingImportFormat
        pendingImportFormat = null
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!content.isNullOrBlank()) {
                    viewModel.importCsvText(content, hint)
                } else {
                    snackbarHostState.showSnackbar("Could not read selected CSV file.")
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val format = pendingExportFormat
        if (uri != null) {
            scope.launch {
                val csv = viewModel.generateExportCsv(format)
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                        true
                    }.getOrDefault(false)
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Exported ${format.label} CSV successfully" else "Failed to save CSV file"
                )
            }
        }
    }

    // Attach book files (EPUB / audiobook) from device storage
    var pendingAttachBookId by remember { mutableStateOf<Long?>(null) }
    val attachFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val bookId = pendingAttachBookId
        pendingAttachBookId = null
        if (uris.isNotEmpty() && bookId != null) {
            val book = libraryState.allBooks.find { it.id == bookId }
            if (book != null) viewModel.attachFiles(book, uris)
        }
    }

    val localFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val shouldPull = pendingPullAfterFolderPick
        pendingPullAfterFolderPick = false
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            if (shouldPull) {
                viewModel.setLocalSyncFolderAndPull(uri.toString())
            } else {
                viewModel.setLocalSyncFolder(uri.toString())
            }
        }
    }

    val launchImport = { format: CsvFormat ->
        pendingImportFormat = format
        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
    }
    val launchExport = { format: CsvFormat ->
        pendingExportFormat = format
        exportCsvLauncher.launch(format.defaultFileName)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = if (event.undoBook != null) "Undo" else null,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed && event.undoBook != null) {
                        viewModel.restoreBook(event.undoBook)
                    }
                }
                is UiEvent.CsvReadyToShare -> {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, "${event.format.label} Library Export")
                        putExtra(Intent.EXTRA_TEXT, event.csvContent)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(sendIntent, "Share ${event.format.label} CSV"))
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            // Only reserve the status bar. Content draws behind the bottom
            // gesture area so it can extend below the drag handle.
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = showAccount,
                    transitionSpec = {
                        if (targetState) {
                            // Account page slides in from the right.
                            (slideInHorizontally { width -> width } + fadeIn()) togetherWith
                                (slideOutHorizontally { width -> -width / 4 } + fadeOut())
                        } else {
                            (slideInHorizontally { width -> -width / 4 } + fadeIn()) togetherWith
                                (slideOutHorizontally { width -> width } + fadeOut())
                        }
                    },
                    label = "page_content"
                ) { account ->
                    if (account) {
                        StoryGraphSyncScreen(
                            bookCount = libraryState.allBooks.size,
                            isImporting = libraryState.isImporting,
                            lastImportResult = lastImportResult,
                            preferences = preferences,
                            onImportCsvFile = { launchImport(CsvFormat.STORYGRAPH) },
                            onImportGoodreadsCsv = { launchImport(CsvFormat.GOODREADS) },
                            onPasteCsvImport = { raw -> viewModel.importCsvText(raw, null) },
                            onExportCsvFile = launchExport,
                            onShareCsv = viewModel::shareExportCsv,
                            onDismissImportResult = viewModel::dismissImportResult,
                            localTreeUri = preferences.localTreeUri,
                            lastLibrarySync = preferences.lastLibrarySync,
                            isSyncing = isSyncing,
                            syncProgress = syncProgress,
                            onPickLocalFolder = {
                                pendingPullAfterFolderPick = false
                                localFolderLauncher.launch(null)
                            },
                            onPushLibrary = viewModel::pushLibrary,
                            onPullLibrary = viewModel::pullLibrary,
                            onClearLibrary = viewModel::clearLibrary,
                            onClose = { showAccount = false }
                        )
                    } else {
                        AnimatedContent(
                            targetState = isSearchActive,
                            transitionSpec = {
                                if (targetState) {
                                    // Search slides in from the right.
                                    (slideInHorizontally { width -> width } + fadeIn()) togetherWith fadeOut()
                                } else {
                                    fadeIn() togetherWith (slideOutHorizontally { width -> width } + fadeOut())
                                }
                            },
                            label = "search_content"
                        ) { searching ->
                        LibraryScreen(
                            books = libraryState.allBooks,
                            isSearchActive = searching,
                            searchQuery = searchQuery,
                            searchState = searchState,
                            previewDescription = previewDescription,
                            isLoadingDescription = isLoadingDescription,
                            onOpenSearch = { isSearchActive = true },
                            onOpenAccount = { showAccount = true },
                            onCloseSearch = {
                                isSearchActive = false
                                viewModel.onSearchQueryChange("")
                                viewModel.setSearchFilter(SearchFilter.ALL)
                            },
                            onSearchQueryChange = viewModel::onSearchQueryChange,
                            onSubmitSearch = viewModel::submitSearch,
                            onLoadWorkDescription = viewModel::loadWorkDescription,
                            onAddSearchResult = viewModel::addSearchResult,
                            onBookClick = { book ->
                                viewModel.onBookOpened(book)
                                val attachment = allAttachments.firstOrNull { it.bookId == book.id }
                                if (attachment != null) {
                                    openAttachment(attachment, resumeAudio = true)
                                } else {
                                    detailFromSearch = false
                                    editingBookId = book.id
                                    editorVisible = true
                                }
                            },
                            onBookLongClick = { book ->
                                detailFromSearch = false
                                editingBookId = book.id
                                editorVisible = true
                            },
                            onSearchBookClick = { book ->
                                viewModel.onBookOpened(book)
                                detailFromSearch = true
                                editingBookId = book.id
                                editorVisible = true
                            },
                            onBookStatusChange = { book, status ->
                                viewModel.updateReadingStatus(book, status)
                            },
                            onCoverLoadFailed = viewModel::onCoverLoadFailed,
                            onImportLocalFolder = {
                                pendingPullAfterFolderPick = true
                                localFolderLauncher.launch(null)
                            },
                            onImportStoryGraphCsv = { launchImport(CsvFormat.STORYGRAPH) },
                            onImportGoodreadsCsv = { launchImport(CsvFormat.GOODREADS) }
                        )
                        }
                    }
                }

                // Bottom session bar for the current audiobook. It belongs to the
                // main library screen, so it must not show over other screens.
                if (nowPlayingAttachmentId != null && !showFullPlayer && epubReaderAttachment == null && !showAccount && !isSearchActive) {
                    val miniSeriesLabel = remember(libraryState.allBooks, currentAudioBookId) {
                        val book = libraryState.allBooks.firstOrNull { it.id == currentAudioBookId }
                        if (book == null) {
                            "" to ""
                        } else {
                            val shelf = groupBySeriesShelves(listOf(book), libraryState.allBooks)
                                .firstOrNull { it.isSeries }
                            if (shelf != null) {
                                shelf.title to formatSeriesAuthors(listOf(book)).orEmpty()
                            } else {
                                "" to formatSeriesAuthors(listOf(book)).orEmpty()
                            }
                        }
                    }
                    MiniPlayerBar(
                        title = currentAudioTitle,
                        subtitle = currentAudioSubtitle,
                        seriesTitle = miniSeriesLabel.first,
                        authorLabel = miniSeriesLabel.second,
                        coverTitle = currentAudioCoverTitle,
                        coverAuthor = currentAudioCoverAuthor,
                        coverUrl = currentAudioCoverUrl,
                        isPlaying = isPlaying,
                        progress = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f,
                        onTogglePlay = {
                            val controller = mediaController
                            if (controller != null) {
                                if (controller.isPlaying) controller.pause() else controller.play()
                            }
                        },
                        onExpand = { showFullPlayer = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    )
                }
            }
        }

        // Expanded full player; slides up from the bottom
        AnimatedVisibility(
            visible = showFullPlayer && nowPlayingAttachmentId != null,
            enter = slideInVertically(initialOffsetY = { height -> height }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { height -> height }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            FullPlayerOverlay(
                title = currentAudioTitle,
                subtitle = currentAudioSubtitle,
                coverTitle = currentAudioCoverTitle,
                coverAuthor = currentAudioCoverAuthor,
                coverUrl = currentAudioCoverUrl,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                boostEnabled = boostEnabled,
                onTogglePlay = {
                    val controller = mediaController
                    if (controller != null) {
                        if (controller.isPlaying) controller.pause() else controller.play()
                    }
                },
                onSeekBack = { seekWithinBook(-15_000L) },
                onSeekForward = { seekWithinBook(30_000L) },
                onSeekTo = { target ->
                    mediaController?.seekTo(target.coerceAtLeast(0L))
                    hasMovedSinceOpen = true
                },
                onToggleBoost = { setVolumeBoost(!boostEnabled) },
                onCollapse = {
                    val controller = mediaController
                    val id = nowPlayingAttachmentId
                    if (controller != null && id != null && hasMovedSinceOpen) {
                        viewModel.updateAudioProgress(
                            id,
                            controller.currentPosition.coerceAtLeast(0L),
                            controller.duration.takeIf { it > 0L } ?: durationMs,
                            writeManifest = true
                        )
                        hasMovedSinceOpen = false
                    }
                    showFullPlayer = false
                }
            )
        }

        // EPUB reader
        epubReaderAttachment?.let { attachment ->
            key(attachment.id) {
                EpubReaderScreen(
                    title = epubReaderTitle,
                    pages = epubReaderPages,
                    initialPage = attachment.epubPage,
                    onPageChanged = { page -> viewModel.updateEpubPage(attachment.id, page) },
                    onClose = {
                        viewModel.setLastEpubAttachment(0L)
                        epubReaderAttachment = null
                    }
                )
            }
        }
    }

    if (editorVisible) {
        BookEditorSheet(
            initialBook = activeEditingBook,
            attachments = editingAttachments,
            isAttachingFiles = isAttachingFiles,
            attachProgress = attachProgress,
            matchSearchState = matchSearchState,
            readingServicesState = readingServicesState,
            libraryBooks = libraryState.allBooks,
            onDismiss = {
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
                detailFromSearch = false
            },
            onStatusChange = { book, status ->
                viewModel.updateReadingStatus(book, status)
            },
            onProgressChange = { book, delta ->
                viewModel.incrementProgress(book, delta)
            },
            onLookupSeries = { book, onComplete -> viewModel.lookupSeriesForBook(book, onComplete) },
            onLookupDescription = { book, onComplete -> viewModel.lookupBookDescription(book, onComplete) },
            onSearchMatchCandidates = viewModel::searchMatchCandidates,
            onClearMatchSearch = viewModel::clearMatchSearch,
            onApplyMatch = { book, match ->
                viewModel.applyMatchToBook(book, match)
            },
            onSaveSeriesManual = { book, seriesName, seriesOrder ->
                viewModel.updateBookSeriesManual(book, seriesName, seriesOrder)
            },
            onMatchSeries = { books, targetSeries, targetSeriesId ->
                viewModel.matchSeriesToTarget(books, targetSeries, targetSeriesId)
            },
            onExploreAuthor = { author ->
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
                showAccount = false
                isSearchActive = true
                viewModel.searchDiscover(author, SearchFilter.AUTHOR)
            },
            onExploreSeries = { seriesName, seriesId, authorHint ->
                viewModel.clearMatchSearch()
                editorVisible = false
                editingBookId = null
                showAccount = false
                isSearchActive = true
                viewModel.searchSeries(seriesName, seriesId, authorHint)
            },
            onAddManualBook = { newBook ->
                viewModel.saveBook(newBook) {
                    editorVisible = false
                    editingBookId = null
                }
            },
            onAttachFiles = { book ->
                pendingAttachBookId = book.id
                attachFilesLauncher.launch(arrayOf("*/*"))
            },
            onRemoveAttachment = { attachment -> viewModel.removeAttachment(attachment) },
            onOpenAttachment = { attachment -> openAttachment(attachment, resumeAudio = true) },
            onLoadReadingServices = viewModel::loadReadingServices,
            onConnectReaderService = viewModel::connectReaderService,
            onClearReaderService = viewModel::clearReaderService,
            onOpenReaderLink = { url ->
                val opened = runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (!opened) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Couldn't open link")
                    }
                }
            },
            onDelete = if (activeEditingBook != null) {
                { target ->
                    viewModel.clearMatchSearch()
                    viewModel.deleteBook(target)
                    editorVisible = false
                    editingBookId = null
                }
            } else {
                null
            },
            restrictedActions = detailFromSearch
        )
    }
}
