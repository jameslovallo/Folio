@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Bundle
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.example.FolioApplication
import com.example.MainActivity
import com.example.data.LibraryFiles
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import com.example.data.model.pickResumeAudioTrack
import com.google.android.gms.cast.MediaQueueItem
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Background audiobook playback with a MediaLibrarySession (Android Auto,
 * lockscreen, notification, and headset controls), 15s/30s cross-track skip
 * steps, Cast handoff, background progress saving, and optional LoudnessEnhancer
 * volume boost.
 */
class PlaybackService : MediaLibraryService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Outlives onDestroy() so the final progress write and manifest sync finish cleanly.
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository get() = (application as FolioApplication).repository

    private var exoPlayer: ExoPlayer? = null
    private var castPlayer: CastPlayer? = null
    private var mediaSession: MediaLibrarySession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var boostEnabled = false

    private var activeMediaId: Long? = null
    private var activePositionMs: Long = 0L
    private var activeDurationMs: Long = 0L
    private var lastPersistedMediaId: Long? = null
    private var lastPersistedPositionMs: Long = -1L
    private var lastPersistedDurationMs: Long = -1L
    // Prevents an idle paused player from stamping a fresh timestamp over another device's progress.
    private var hasLocalPlaybackChange: Boolean = false

    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_BACK_MS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MS)
            .build()
        exoPlayer = exo

        val localPlayer = CrossTrackSeekPlayer(exo)

        // Local files are served over HTTP to the Cast device.
        val remote = RemoteCastPlayer.Builder(this)
            .setMediaItemConverter(CastMediaItemConverter())
            .build()
        val cast = CastPlayer.Builder(this)
            .setLocalPlayer(localPlayer)
            .setRemotePlayer(remote)
            .build()
        castPlayer = cast

        cast.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                applyBoost()
                if (playbackState == Player.STATE_ENDED) {
                    val finishedId = activeMediaId
                    val dur = cast.duration.takeIf { it > 0L } ?: activeDurationMs
                    if (finishedId != null && dur > 0L) {
                        persistProgress(finishedId, dur, dur, writeManifest = true)
                        hasLocalPlaybackChange = false
                        serviceScope.launch { repository.setLastAudioAttachment(0L) }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                applyBoost()
                snapshotCurrentProgress(cast)
                if (isPlaying) {
                    hasLocalPlaybackChange = true
                } else if (hasLocalPlaybackChange) {
                    val id = activeMediaId
                    if (id != null && (activePositionMs > 0L || activeDurationMs > 0L)) {
                        persistProgress(id, activePositionMs, activeDurationMs, writeManifest = true)
                        hasLocalPlaybackChange = false
                    }
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    snapshotCurrentProgress(cast)
                    val id = activeMediaId
                    if (id != null) {
                        hasLocalPlaybackChange = true
                        persistProgress(id, activePositionMs, activeDurationMs, writeManifest = false)
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previousId = activeMediaId
                val previousPos = activePositionMs
                val previousDur = activeDurationMs
                val shouldSavePrev = hasLocalPlaybackChange || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                if (previousId != null && previousId != mediaItem?.mediaId?.toLongOrNull() && shouldSavePrev) {
                    val savePos = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && previousDur > 0L) {
                        previousDur
                    } else {
                        previousPos
                    }
                    if (savePos > 0L || previousDur > 0L) {
                        persistProgress(
                            previousId,
                            savePos,
                            previousDur,
                            writeManifest = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                        )
                    }
                }
                snapshotCurrentProgress(cast)
            }
        })

        // Periodically write the lightweight per-device progress sidecar while playing
        // (including on Android Auto when the phone UI isn't open).
        serviceScope.launch {
            while (true) {
                delay(PROGRESS_SAVE_INTERVAL_MS)
                val player = castPlayer ?: continue
                if (player.isPlaying) {
                    hasLocalPlaybackChange = true
                    snapshotCurrentProgress(player)
                    val id = activeMediaId
                    if (id != null && (activePositionMs > 0L || activeDurationMs > 0L)) {
                        persistProgress(id, activePositionMs, activeDurationMs, writeManifest = false)
                    }
                }
            }
        }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val skipBackButton = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
            .setDisplayName("Skip back 15 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val skipForwardButton = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setDisplayName("Skip forward 30 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()

        val callback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(COMMAND_VOLUME_BOOST, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(commands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == COMMAND_VOLUME_BOOST) {
                    boostEnabled = args.getBoolean(EXTRA_BOOST_ENABLED, false)
                    applyBoost()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootItem = MediaItem.Builder()
                    .setMediaId(ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Folio")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (parentId != ROOT_ID) {
                    return Futures.immediateFuture(
                        LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                    )
                }
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    val items = withContext(Dispatchers.IO) {
                        loadBrowsableAudioBooks()
                    }
                    val safePageSize = pageSize.coerceAtLeast(1)
                    val from = (page.coerceAtLeast(0) * safePageSize).coerceAtMost(items.size)
                    val to = (from + safePageSize).coerceAtMost(items.size)
                    future.set(
                        LibraryResult.ofItemList(
                            ImmutableList.copyOf(items.subList(from, to)),
                            params
                        )
                    )
                }
                return future
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val future = SettableFuture.create<LibraryResult<MediaItem>>()
                serviceScope.launch {
                    val item = withContext(Dispatchers.IO) {
                        when {
                            mediaId.startsWith(BOOK_PREFIX) -> {
                                val bookId = mediaId.removePrefix(BOOK_PREFIX).toLongOrNull()
                                if (bookId != null) buildBrowsableBookItem(bookId) else null
                            }
                            else -> {
                                val attachmentId = mediaId.toLongOrNull()
                                if (attachmentId != null) {
                                    val att = repository.getAttachmentSnapshot(attachmentId)
                                    val book = att?.let { repository.getBookSnapshot(it.bookId) }
                                    if (att != null && book != null) buildTrackMediaItem(book, att) else null
                                } else {
                                    null
                                }
                            }
                        }
                    }
                    if (item != null) {
                        future.set(LibraryResult.ofItem(item, null))
                    } else {
                        future.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                    }
                }
                return future
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val single = mediaItems.singleOrNull()
                if (single != null && single.mediaId.startsWith(BOOK_PREFIX)) {
                    val bookId = single.mediaId.removePrefix(BOOK_PREFIX).toLongOrNull()
                        ?: return Futures.immediateFuture(
                            MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                        )
                    return resolveBookPlaylistFuture(bookId)
                }
                val hasUnresolvedBook = mediaItems.any {
                    it.localConfiguration == null && it.mediaId.startsWith(BOOK_PREFIX)
                }
                if (hasUnresolvedBook) {
                    val firstBookId = mediaItems.firstOrNull { it.mediaId.startsWith(BOOK_PREFIX) }
                        ?.mediaId?.removePrefix(BOOK_PREFIX)?.toLongOrNull()
                    if (firstBookId != null) return resolveBookPlaylistFuture(firstBookId)
                }
                return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                val needsResolve = mediaItems.any { it.localConfiguration == null }
                if (!needsResolve) {
                    return Futures.immediateFuture(mediaItems)
                }
                val future = SettableFuture.create<MutableList<MediaItem>>()
                serviceScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        mediaItems.flatMap { item ->
                            when {
                                item.localConfiguration != null -> listOf(item)
                                item.mediaId.startsWith(BOOK_PREFIX) -> {
                                    val bookId = item.mediaId.removePrefix(BOOK_PREFIX).toLongOrNull()
                                    bookId?.let { resolveBookTracks(it)?.first }.orEmpty()
                                }
                                else -> {
                                    val attId = item.mediaId.toLongOrNull()
                                    val att = attId?.let { repository.getAttachmentSnapshot(it) }
                                    val book = att?.let { repository.getBookSnapshot(it.bookId) }
                                    if (att != null && book != null) {
                                        listOfNotNull(buildTrackMediaItem(book, att))
                                    } else {
                                        emptyList()
                                    }
                                }
                            }
                        }.toMutableList()
                    }
                    future.set(resolved)
                }
                return future
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val prefs = repository.getUserPreferencesSnapshot()
                        val lastId = prefs.lastAudioAttachmentId.takeIf { it > 0L } ?: return@withContext null
                        val att = repository.getAttachmentSnapshot(lastId) ?: return@withContext null
                        val playlist = resolveBookTracks(att.bookId) ?: return@withContext null
                        val (items, startIdx, startPos) = playlist
                        val boost = prefs.isVolumeBoosted(att.bookId)
                        Triple(MediaSession.MediaItemsWithStartPosition(items, startIdx, startPos), boost, att.id)
                    }
                    if (result != null) {
                        boostEnabled = result.second
                        applyBoost()
                        future.set(result.first)
                    } else {
                        future.setException(IllegalStateException("No recent audiobook to resume"))
                    }
                }
                return future
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, cast, callback)
            .setSessionActivity(sessionActivityIntent)
            .setMediaButtonPreferences(listOf(skipBackButton, skipForwardButton))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    private fun resolveBookPlaylistFuture(bookId: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        serviceScope.launch {
            val result = withContext(Dispatchers.IO) {
                val resolved = resolveBookTracks(bookId) ?: return@withContext null
                val boost = repository.getUserPreferencesSnapshot().isVolumeBoosted(bookId)
                val startTrackId = resolved.first.getOrNull(resolved.second)?.mediaId?.toLongOrNull()
                Triple(resolved, boost, startTrackId)
            }
            if (result != null) {
                val (tracks, startIndex, startPos) = result.first
                boostEnabled = result.second
                applyBoost()
                result.third?.let { id -> serviceScope.launch { repository.setLastAudioAttachment(id) } }
                future.set(MediaSession.MediaItemsWithStartPosition(tracks, startIndex, startPos))
            } else {
                future.set(MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L))
            }
        }
        return future
    }

    private suspend fun loadBrowsableAudioBooks(): List<MediaItem> {
        val books = repository.getAllBooksSnapshot()
        val attachmentsByBook = repository.getAllAttachmentsSnapshot()
            .filter { it.isAudio && repository.attachmentFile(it).exists() }
            .groupBy { it.bookId }

        return books
            .filter { !attachmentsByBook[it.id].isNullOrEmpty() }
            .sortedWith(
                compareBy<BookEntity>(
                    { if (it.statusEnum == ReadStatus.CURRENTLY_READING) 0 else 1 },
                    { if (it.statusEnum == ReadStatus.CURRENTLY_READING) -it.updatedAt else 0L },
                    { it.title.lowercase() }
                )
            )
            .map { book ->
                val tracks = attachmentsByBook[book.id].orEmpty()
                buildBrowsableBookMediaItem(book, tracks)
            }
    }

    private suspend fun buildBrowsableBookItem(bookId: Long): MediaItem? {
        val book = repository.getBookSnapshot(bookId) ?: return null
        val tracks = repository.getAllAttachmentsSnapshot()
            .filter { it.bookId == bookId && it.isAudio && repository.attachmentFile(it).exists() }
        if (tracks.isEmpty()) return null
        return buildBrowsableBookMediaItem(book, tracks)
    }

    private fun buildBrowsableBookMediaItem(book: BookEntity, tracks: List<AttachmentEntity>): MediaItem {
        val sorted = tracks.sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
        val activeTrack = sorted.lastOrNull {
            it.positionMs > 0L && (it.durationMs <= 0L || it.positionMs < it.durationMs)
        }
        val subtitle = when {
            activeTrack != null -> {
                val mins = (activeTrack.positionMs / 60_000L).coerceAtLeast(1L)
                "Resume · $mins min in"
            }
            book.statusEnum == ReadStatus.CURRENTLY_READING -> "Currently Reading"
            sorted.size > 1 -> "${sorted.size} tracks"
            else -> "Audiobook"
        }
        val artworkUri = book.effectiveCoverUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val extras = Bundle().apply {
            putString(META_COVER_TITLE, book.title)
            putString(META_COVER_AUTHOR, book.primaryAuthor)
            putString(META_COVER_URL, book.effectiveCoverUrl)
        }
        return MediaItem.Builder()
            .setMediaId("$BOOK_PREFIX${book.id}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(book.title)
                    .setArtist(book.authors.ifBlank { book.primaryAuthor })
                    .setAlbumTitle(book.series.ifBlank { null })
                    .setSubtitle(subtitle)
                    .setArtworkUri(artworkUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private suspend fun resolveBookTracks(bookId: Long): Triple<List<MediaItem>, Int, Long>? {
        withTimeoutOrNull(1_500L) {
            runCatching { repository.pullProgressIfConfigured(force = true) }
        }
        val book = repository.getBookSnapshot(bookId) ?: return null
        val tracks = repository.getAllAttachmentsSnapshot()
            .filter { it.bookId == bookId && it.isAudio && repository.attachmentFile(it).exists() }
            .sortedWith(compareBy(LibraryFiles.naturalNameOrder) { it.displayName })
        if (tracks.isEmpty()) return null
        val resumeTrack = pickResumeAudioTrack(tracks) ?: tracks.first()
        val startIndex = tracks.indexOfFirst { it.id == resumeTrack.id }.coerceAtLeast(0)
        val items = tracks.mapNotNull { buildTrackMediaItem(book, it) }
        if (items.isEmpty()) return null
        return Triple(items, startIndex.coerceIn(0, items.lastIndex), resumeTrack.positionMs.coerceAtLeast(0L))
    }

    private fun buildTrackMediaItem(book: BookEntity, track: AttachmentEntity): MediaItem? {
        val trackFile = repository.attachmentFile(track)
        if (!trackFile.exists()) return null
        // Lets a Cast device stream this file over the local network.
        LocalMediaServer.register(track.id, trackFile)
        val subtitle = book.authors.takeIf { it.isNotBlank() } ?: book.primaryAuthor
        val artworkUri = book.effectiveCoverUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val extras = Bundle().apply {
            putString(META_COVER_TITLE, book.title)
            putString(META_COVER_AUTHOR, book.primaryAuthor)
            putString(META_COVER_URL, book.effectiveCoverUrl)
        }
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.fromFile(trackFile))
            .setMimeType(LibraryFiles.mimeForName(track.displayName, track.kind))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(book.title)
                    .setArtist(subtitle)
                    .setAlbumTitle(book.series.ifBlank { null })
                    .setArtworkUri(artworkUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun snapshotCurrentProgress(player: Player) {
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        activeMediaId = id
        activePositionMs = player.currentPosition.coerceAtLeast(0L)
        activeDurationMs = player.duration.takeIf { it > 0L } ?: activeDurationMs
    }

    private fun persistProgress(
        attachmentId: Long,
        positionMs: Long,
        durationMs: Long,
        writeManifest: Boolean
    ) {
        val sameTrack = lastPersistedMediaId == attachmentId
        val unchangedPos = kotlin.math.abs(positionMs - lastPersistedPositionMs) < 500L
        val unchangedDur = kotlin.math.abs(durationMs - lastPersistedDurationMs) < 500L
        if (sameTrack && unchangedPos && unchangedDur && !writeManifest) return
        if (sameTrack && unchangedPos && unchangedDur && !hasLocalPlaybackChange) return
        lastPersistedMediaId = attachmentId
        lastPersistedPositionMs = positionMs
        lastPersistedDurationMs = durationMs
        persistScope.launch {
            runCatching {
                repository.updateAudioProgress(attachmentId, positionMs, durationMs, writeManifest = writeManifest)
            }
        }
    }

    private fun applyBoost() {
        val exo = exoPlayer ?: return
        if (!boostEnabled) {
            releaseEnhancer()
            return
        }
        val sessionId = exo.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        runCatching {
            if (loudnessEnhancer == null) {
                loudnessEnhancer = LoudnessEnhancer(sessionId)
            }
            loudnessEnhancer?.setTargetGain(BOOST_GAIN_MB)
            loudnessEnhancer?.enabled = true
        }
    }

    private fun releaseEnhancer() {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
    }

    override fun onDestroy() {
        val player = castPlayer
        val wasPlaying = player?.isPlaying == true
        player?.let { snapshotCurrentProgress(it) }
        val finalId = activeMediaId
        // Only write a final save if actively playing or local playback actually changed,
        // so killing an idle paused service doesn't bump progressUpdatedAt over another device.
        if (finalId != null && (wasPlaying || hasLocalPlaybackChange) && (activePositionMs > 0L || activeDurationMs > 0L)) {
            persistProgress(finalId, activePositionMs, activeDurationMs, writeManifest = true)
        }
        releaseEnhancer()
        mediaSession?.release()
        mediaSession = null
        runCatching { castPlayer?.release() }
        castPlayer = null
        runCatching { exoPlayer?.release() }
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * Wraps ExoPlayer so -15s / +30s skip buttons seamlessly cross between
     * tracks of a multi-file audiobook on both Android Auto and the phone app.
     */
    private class CrossTrackSeekPlayer(player: Player) : ForwardingPlayer(player) {
        override fun getSeekBackIncrement(): Long = SEEK_BACK_MS

        override fun getSeekForwardIncrement(): Long = SEEK_FORWARD_MS

        override fun seekBack() {
            val target = currentPosition.coerceAtLeast(0L) - SEEK_BACK_MS
            if (target < 0L && hasPreviousMediaItem()) {
                seekTo(currentMediaItemIndex - 1, 0L)
            } else {
                seekTo(target.coerceAtLeast(0L))
            }
        }

        override fun seekForward() {
            val dur = duration.takeIf { it > 0L } ?: Long.MAX_VALUE
            val target = currentPosition.coerceAtLeast(0L) + SEEK_FORWARD_MS
            if (target > dur && hasNextMediaItem()) {
                seekTo(currentMediaItemIndex + 1, (target - dur).coerceAtLeast(0L))
            } else {
                seekTo(target.coerceAtMost(dur))
            }
        }
    }

    /**
     * Converts a local file item into a Cast queue item that points at the
     * local HTTP server, so the Cast device can stream the file.
     */
    private class CastMediaItemConverter : MediaItemConverter {
        private val fallback = DefaultMediaItemConverter()

        override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
            val id = mediaItem.mediaId.toLongOrNull()
            val castUrl = id?.let { LocalMediaServer.castUrl(it) }
            val target = if (castUrl != null) {
                mediaItem.buildUpon()
                    .setUri(castUrl)
                    .setMediaId(mediaItem.mediaId)
                    .build()
            } else {
                mediaItem
            }
            return fallback.toMediaQueueItem(target)
        }

        override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem =
            fallback.toMediaItem(mediaQueueItem)
    }

    companion object {
        const val ROOT_ID = "folio_root"
        const val BOOK_PREFIX = "book_"
        const val COMMAND_VOLUME_BOOST = "com.example.folio.volumeBoost"
        const val EXTRA_BOOST_ENABLED = "enabled"
        const val META_COVER_TITLE = "folio_cover_title"
        const val META_COVER_AUTHOR = "folio_cover_author"
        const val META_COVER_URL = "folio_cover_url"
        const val SEEK_BACK_MS = 15_000L
        const val SEEK_FORWARD_MS = 30_000L
        private const val PROGRESS_SAVE_INTERVAL_MS = 15_000L
        private const val BOOST_GAIN_MB = 800
    }
}
