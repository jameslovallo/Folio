package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.local.AttachmentDao
import com.example.data.local.BookDao
import com.example.data.local.CsvFormat
import com.example.data.local.PreferencesRepository
import com.example.data.local.StoryGraphCsvCodec
import com.example.data.local.UserPreferences
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.BookPace
import com.example.data.model.CsvImportResult
import com.example.data.model.LibraryInsights
import com.example.data.model.MoodStat
import com.example.data.model.RatingBucket
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import com.example.data.model.SearchFilter
import com.example.data.remote.CoverResolver
import com.example.data.remote.OpenLibraryClient
import com.example.data.remote.OpenLibraryService
import com.example.data.remote.ReadingServiceOption
import com.example.data.remote.ReadingServiceResolver
import com.example.data.remote.WikidataSeriesClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FolioRepository(
    private val bookDao: BookDao,
    private val preferencesRepository: PreferencesRepository,
    private val attachmentDao: AttachmentDao,
    appContext: Context,
    private val openLibraryService: OpenLibraryService = OpenLibraryClient.service
) {
    private val filesContext: Context = appContext.applicationContext
    private val syncManager = LibrarySyncManager(filesContext, bookDao, attachmentDao)

    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()
    val userPreferences: Flow<UserPreferences> = preferencesRepository.userPreferences
    val allAttachments: Flow<List<AttachmentEntity>> = attachmentDao.observeAll()

    fun observeBook(id: Long): Flow<BookEntity?> = bookDao.observeBookById(id)

    suspend fun getAllBooksSnapshot(): List<BookEntity> = bookDao.getAllBooksSnapshot()

    suspend fun getBookSnapshot(id: Long): BookEntity? = bookDao.getBookById(id)

    suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity> = attachmentDao.getAllSnapshot()

    suspend fun getAttachmentSnapshot(id: Long): AttachmentEntity? = attachmentDao.getById(id)

    suspend fun getUserPreferencesSnapshot(): UserPreferences = userPreferences.first()

    suspend fun saveBook(book: BookEntity): Long {
        val stamped = book.copy(
            dateAdded = book.dateAdded.ifBlank { todayIso() },
            updatedAt = System.currentTimeMillis()
        )
        return if (stamped.id == 0L) {
            bookDao.insertBook(stamped)
        } else {
            bookDao.updateBook(stamped)
            stamped.id
        }
    }

    suspend fun deleteBook(book: BookEntity) {
        bookDao.deleteBook(book)
        attachmentDao.deleteForBook(book.id)
    }

    suspend fun clearLibrary() {
        bookDao.deleteAll()
    }

    // Attachments, reader & playback progress
    suspend fun addAttachment(
        book: BookEntity,
        requestedKind: String?,
        uri: Uri,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): AttachmentEntity? = withContext(Dispatchers.IO) {
        if (book.id == 0L) return@withContext null
        val imported = LibraryFiles.importFromUri(filesContext, uri, book, requestedKind, onProgress)
            ?: return@withContext null
        val (relativePath, displayName, kind) = imported
        val entity = AttachmentEntity(
            bookId = book.id,
            kind = kind,
            displayName = displayName,
            relativePath = relativePath,
            mimeType = LibraryFiles.mimeForName(displayName, kind),
            addedAt = System.currentTimeMillis()
        )
        val id = attachmentDao.insert(entity)
        entity.copy(id = id)
    }

    /** Copies several picked files into the library and reports one combined progress value from 0 to 1. */
    suspend fun addAttachments(
        book: BookEntity,
        requestedKind: String?,
        uris: List<Uri>,
        onProgress: (Float) -> Unit = {}
    ): List<AttachmentEntity> = withContext(Dispatchers.IO) {
        if (book.id == 0L) return@withContext emptyList()
        val sizes = uris.map { LibraryFiles.sizeFor(filesContext, it) }
        val totalBytes = sizes.sum()
        var completedBytes = 0L
        val added = mutableListOf<AttachmentEntity>()
        onProgress(0f)
        uris.forEachIndexed { index, uri ->
            val imported = runCatching {
                LibraryFiles.importFromUri(filesContext, uri, book, requestedKind) { copied, _ ->
                    if (totalBytes > 0L) {
                        onProgress(((completedBytes + copied).toFloat() / totalBytes).coerceIn(0f, 1f))
                    }
                }
            }.getOrNull()
            if (imported != null) {
                val (relativePath, displayName, kind) = imported
                val entity = AttachmentEntity(
                    bookId = book.id,
                    kind = kind,
                    displayName = displayName,
                    relativePath = relativePath,
                    mimeType = LibraryFiles.mimeForName(displayName, kind),
                    addedAt = System.currentTimeMillis()
                )
                val id = attachmentDao.insert(entity)
                added.add(entity.copy(id = id))
            }
            completedBytes += sizes[index]
            if (totalBytes > 0L) {
                onProgress((completedBytes.toFloat() / totalBytes).coerceIn(0f, 1f))
            }
        }
        onProgress(1f)
        added
    }

    suspend fun addAudioFolder(
        book: BookEntity,
        treeUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): List<AttachmentEntity> = withContext(Dispatchers.IO) {
        if (book.id == 0L) return@withContext emptyList()
        val imported = LibraryFiles.importAudioFolder(filesContext, treeUri, book) { copied, total ->
            if (total > 0L) onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
        }
        val added = mutableListOf<AttachmentEntity>()
        for ((relativePath, displayName, kind) in imported) {
            val entity = AttachmentEntity(
                bookId = book.id,
                kind = kind,
                displayName = displayName,
                relativePath = relativePath,
                mimeType = LibraryFiles.mimeForName(displayName, kind),
                addedAt = System.currentTimeMillis()
            )
            val id = attachmentDao.insert(entity)
            added.add(entity.copy(id = id))
        }
        onProgress(1f)
        added
    }

    suspend fun removeAttachment(attachment: AttachmentEntity) {
        attachmentDao.delete(attachment)
        val file = LibraryFiles.fileFor(filesContext, attachment.relativePath)
        if (file.exists()) runCatching { file.delete() }
    }

    fun attachmentFile(attachment: AttachmentEntity): File =
        LibraryFiles.fileFor(filesContext, attachment.relativePath)

    suspend fun updateAudioProgress(
        attachmentId: Long,
        positionMs: Long,
        durationMs: Long,
        writeManifest: Boolean = false
    ) {
        withContext(Dispatchers.IO) {
            attachmentDao.updateAudioProgress(attachmentId, positionMs, durationMs, System.currentTimeMillis())
            val prefs = preferencesRepository.userPreferences.first()
            if (prefs.localTreeUri.isBlank()) return@withContext
            if (writeManifest) {
                // Full manifest write (on pause/stop/collapse) also updates the per-device sidecar.
                syncManager.pushManifest(prefs)
            } else {
                // Periodic playback tick: write only the tiny per-device sidecar (~5ms, zero stutter).
                syncManager.pushProgress(prefs)
            }
        }
    }

    suspend fun updateEpubPage(attachmentId: Long, page: Int) {
        withContext(Dispatchers.IO) {
            attachmentDao.updateEpubPage(attachmentId, page, System.currentTimeMillis())
            val prefs = preferencesRepository.userPreferences.first()
            if (prefs.localTreeUri.isNotBlank()) {
                syncManager.pushProgress(prefs)
            }
        }
    }

    suspend fun syncManifestIfConfigured(): Boolean {
        val prefs = preferencesRepository.userPreferences.first()
        if (prefs.localTreeUri.isBlank()) return false
        val synced = syncManager.pushManifest(prefs)
        if (synced) preferencesRepository.setLastLibrarySync(System.currentTimeMillis())
        return synced
    }

    suspend fun pullProgressIfConfigured(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.userPreferences.first()
        if (prefs.localTreeUri.isBlank()) return@withContext false
        val updated = syncManager.pullProgress(prefs, force = force)
        if (updated) preferencesRepository.setLastLibrarySync(System.currentTimeMillis())
        updated
    }

    suspend fun getAttachmentsForBookSnapshot(bookId: Long): List<AttachmentEntity> =
        withContext(Dispatchers.IO) {
            attachmentDao.getAllSnapshot().filter { it.bookId == bookId }
        }

    private suspend fun pushManifestIfConfigured() {
        syncManifestIfConfigured()
    }

    suspend fun setLastAudioAttachment(attachmentId: Long) {
        preferencesRepository.setLastAudioAttachment(attachmentId)
    }

    suspend fun setLastEpubAttachment(attachmentId: Long) {
        preferencesRepository.setLastEpubAttachment(attachmentId)
    }

    suspend fun setBookVolumeBoost(bookId: Long, enabled: Boolean) {
        preferencesRepository.setBookVolumeBoost(bookId, enabled)
    }

    // Library folder sync
    suspend fun setLocalSyncFolder(treeUri: String) {
        preferencesRepository.setLocalSyncFolder(treeUri)
    }

    suspend fun pushLibraryToFolder(
        onProgress: (Float) -> Unit = {}
    ): LibrarySyncManager.SyncResult {
        val prefs = preferencesRepository.userPreferences.first()
        val result = syncManager.push(prefs, onProgress)
        if (result.success) preferencesRepository.setLastLibrarySync(System.currentTimeMillis())
        return result
    }

    suspend fun pullLibraryFromFolder(
        onProgress: (Float) -> Unit = {}
    ): LibrarySyncManager.SyncResult {
        val prefs = preferencesRepository.userPreferences.first()
        val result = syncManager.pull(prefs, onProgress)
        if (result.success) preferencesRepository.setLastLibrarySync(System.currentTimeMillis())
        return result
    }

    suspend fun syncFilesForBook(bookId: Long) {
        val prefs = preferencesRepository.userPreferences.first()
        if (prefs.localTreeUri.isNotBlank()) {
            syncManager.syncFilesForBook(prefs, bookId)
        }
    }

    suspend fun ensureAttachmentCached(attachment: AttachmentEntity): Boolean {
        val prefs = preferencesRepository.userPreferences.first()
        return syncManager.ensureAttachmentCached(prefs, attachment)
    }

    suspend fun findReadingServices(book: BookEntity): List<ReadingServiceOption> =
        ReadingServiceResolver.findOptions(book)

    suspend fun updateBookReaderService(
        book: BookEntity,
        serviceName: String,
        serviceFormat: String,
        serviceUrl: String
    ): BookEntity? = withContext(Dispatchers.IO) {
        val current = bookDao.getBookById(book.id) ?: return@withContext null
        val updated = current.copy(
            readerServiceName = serviceName.trim(),
            readerServiceFormat = serviceFormat.trim(),
            readerServiceUrl = serviceUrl.trim(),
            updatedAt = System.currentTimeMillis()
        )
        bookDao.updateBook(updated)
        syncManifestIfConfigured()
        updated
    }

    suspend fun markBookOpened(bookId: Long) {
        if (bookId != 0L) {
            bookDao.touchUpdatedAt(bookId, System.currentTimeMillis())
        }
    }

    suspend fun importStoryGraphCsv(rawCsv: String, formatHint: CsvFormat? = null): CsvImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = StoryGraphCsvCodec.parseCsv(rawCsv, formatHint)
            if (parsed.isEmpty()) {
                return@withContext CsvImportResult(
                    importedCount = 0,
                    updatedCount = 0,
                    skippedCount = 0,
                    errorMessage = "No valid books found. Ensure the file is a StoryGraph or Goodreads CSV export with a Title column."
                )
            }

            var imported = 0
            var updated = 0
            var skipped = 0

            for (incoming in parsed) {
                if (incoming.title.isBlank()) {
                    skipped++
                    continue
                }
                val existing = when {
                    incoming.isbnUid.isNotBlank() -> bookDao.findByIsbn(incoming.isbnUid)
                    else -> null
                } ?: bookDao.findByTitleAndAuthors(incoming.title, incoming.authors)

                if (existing != null) {
                    val merged = incoming.copy(
                        id = existing.id,
                        coverUrl = existing.coverUrl,
                        openLibraryKey = existing.openLibraryKey,
                        description = existing.description,
                        pageCount = if (existing.pageCount > 0) existing.pageCount else incoming.pageCount,
                        currentPage = existing.currentPage,
                        firstPublishYear = existing.firstPublishYear ?: incoming.firstPublishYear,
                        series = existing.series,
                        seriesId = existing.seriesId,
                        seriesOrder = existing.seriesOrder,
                        updatedAt = System.currentTimeMillis()
                    )
                    bookDao.updateBook(merged)
                    updated++
                } else {
                    bookDao.insertBook(incoming)
                    imported++
                }
            }

            preferencesRepository.setLastSyncTimestamp(System.currentTimeMillis())
            CsvImportResult(
                importedCount = imported,
                updatedCount = updated,
                skippedCount = skipped
            )
        }.getOrElse { error ->
            CsvImportResult(
                importedCount = 0,
                updatedCount = 0,
                skippedCount = 0,
                errorMessage = error.localizedMessage ?: "Failed to parse CSV file."
            )
        }
    }

    suspend fun exportStoryGraphCsv(): String = exportCsv(CsvFormat.STORYGRAPH)

    suspend fun exportCsv(format: CsvFormat): String = withContext(Dispatchers.IO) {
        val books = bookDao.getAllBooksSnapshot()
        StoryGraphCsvCodec.exportCsv(books, format)
    }

    suspend fun searchOpenLibrary(
        query: String,
        filter: SearchFilter
    ): Result<List<SearchBookResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()

            val response = when (filter) {
                SearchFilter.ALL -> openLibraryService.searchBooks(query = trimmed)
                SearchFilter.TITLE -> openLibraryService.searchBooks(title = trimmed)
                SearchFilter.AUTHOR -> openLibraryService.searchBooks(author = trimmed)
                SearchFilter.ISBN -> openLibraryService.searchBooks(isbn = trimmed.replace("-", ""))
            }
            val olResults = response.docs
                .filter { it.title.isNotBlank() }
                .map { it.toSearchBookResult() }
            val extraResults = runCatching {
                CoverResolver.searchExtraSources(trimmed, filter)
            }.getOrDefault(emptyList())
            mergeSearchResults(olResults, extraResults)
        }
    }

    private fun searchDedupeTitle(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun isDuplicateSearchResult(existing: SearchBookResult, candidate: SearchBookResult): Boolean {
        val existingIsbn = existing.isbn.trim()
        val candidateIsbn = candidate.isbn.trim()
        if (existingIsbn.isNotBlank() && candidateIsbn.isNotBlank() && existingIsbn == candidateIsbn) return true
        val existingTitle = searchDedupeTitle(existing.title)
        val candidateTitle = searchDedupeTitle(candidate.title)
        if (existingTitle.isBlank() || existingTitle != candidateTitle) return false
        val existingAuthor = searchDedupeTitle(existing.authors.substringBefore(','))
        val candidateAuthor = searchDedupeTitle(candidate.authors.substringBefore(','))
        return existingAuthor.isBlank() || candidateAuthor.isBlank() ||
            existingAuthor == candidateAuthor || existingAuthor.contains(candidateAuthor) || candidateAuthor.contains(existingAuthor)
    }

    private fun mergeSearchResults(
        primary: List<SearchBookResult>,
        extra: List<SearchBookResult>
    ): List<SearchBookResult> {
        val merged = primary.toMutableList()
        for (candidate in extra) {
            if (merged.none { isDuplicateSearchResult(it, candidate) }) {
                merged.add(candidate)
            }
        }
        return merged.take(60)
    }

    suspend fun fetchWorkDescription(workKey: String): String = withContext(Dispatchers.IO) {
        val workId = workKey.removePrefix("/works/").trim()
        if (workId.isEmpty() || workId.contains('/')) return@withContext ""
        runCatching {
            val payload = openLibraryService.getWorkDetails(workId)
            OpenLibraryClient.extractDescription(payload)
        }.getOrDefault("")
    }

    /**
     * Finds a description for a book that has none, from Open Library, and
     * saves it on the book row so it stays available offline.
     */
    suspend fun fetchBookDescription(book: BookEntity): String = withContext(Dispatchers.IO) {
        if (book.description.isNotBlank()) return@withContext book.description
        var workKey = book.openLibraryKey.trim()
        if (!workKey.startsWith("/works/")) workKey = ""
        if (workKey.isBlank()) {
            workKey = runCatching {
                val isbn = book.isbnUid.trim().replace("-", "").replace(" ", "")
                val docs = if (isbn.length >= 10) {
                    openLibraryService.searchBooks(isbn = isbn).docs
                } else {
                    openLibraryService.searchBooks(
                        title = book.title,
                        author = book.primaryAuthor.takeIf { it != "Unknown Author" }
                    ).docs
                }
                val workDocs = docs.filter { it.key.startsWith("/works/") }
                val target = searchDedupeTitle(book.title)
                val exact = workDocs.firstOrNull {
                    val docTitle = searchDedupeTitle(it.title)
                    docTitle.isNotBlank() && (docTitle == target || docTitle.startsWith(target) || target.startsWith(docTitle))
                }
                (exact ?: workDocs.firstOrNull())?.key.orEmpty()
            }.getOrDefault("")
        }
        var fetched = if (workKey.isNotBlank()) fetchWorkDescription(workKey) else ""
        if (fetched.isBlank()) {
            // Open Library has no description for many new and best-selling books.
            fetched = runCatching {
                CoverResolver.fetchDescription(book.title, book.primaryAuthor, book.isbnUid)
            }.getOrDefault("")
        }
        if (fetched.isNotBlank()) {
            runCatching {
                bookDao.getBookById(book.id)?.let { current ->
                    if (current.description.isBlank()) {
                        bookDao.updateBook(current.copy(description = fetched))
                    }
                }
            }
        }
        fetched
    }

    suspend fun addSearchResult(
        result: SearchBookResult,
        status: ReadStatus,
        format: BookFormat,
        owned: Boolean
    ): Long {
        val existing = when {
            result.isbn.isNotBlank() -> bookDao.findByIsbn(result.isbn)
            else -> null
        } ?: bookDao.findByTitleAndAuthors(result.title, result.authors)

        val entity = if (existing != null) {
            existing.copy(
                readStatus = status.csvValue,
                format = format.csvValue,
                owned = owned,
                coverUrl = existing.coverUrl.ifBlank { result.coverUrl },
                openLibraryKey = existing.openLibraryKey.ifBlank { result.key },
                description = existing.description.ifBlank { result.description },
                pageCount = if (existing.pageCount > 0) existing.pageCount else result.pageCount,
                firstPublishYear = existing.firstPublishYear ?: result.firstPublishYear,
                series = existing.series.ifBlank { result.series },
                seriesId = existing.seriesId.ifBlank { result.seriesId },
                seriesOrder = existing.seriesOrder ?: result.seriesOrder,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            result.toBookEntity(
                status = status,
                format = format,
                owned = owned,
                dateAdded = todayIso()
            )
        }
        return saveBook(entity)
    }

    /**
     * Resolves a book's series title + Wikidata entity ID, checking Room cache first,
     * then Wikidata Action API (P179), then Open Library `series:` subject fallback.
     */
    suspend fun lookupAndSaveSeriesInfo(book: BookEntity): Pair<String, String> = withContext(Dispatchers.IO) {
        if (book.series.isNotBlank() && book.seriesId.isNotBlank()) {
            return@withContext book.series to book.seriesId
        }

        // 0. Check Goodreads public catalog first for authoritative series name + #N ordinal
        val grMatch = if (book.series.isBlank() || book.seriesOrder == null) {
            runCatching {
                com.example.data.remote.SeriesCatalogClient.resolveFromGoodreads(
                    title = book.title,
                    author = book.primaryAuthor,
                    isbnRaw = book.isbnUid
                )
            }.getOrNull()
        } else null

        // 1. Try Wikidata Action API for series QID (needed for reading-order Discover lookup)
        val wikidata = runCatching {
            WikidataSeriesClient.resolveSeries(
                title = book.title,
                author = book.primaryAuthor.takeIf { it != "Unknown Author" }.orEmpty()
            )
        }.getOrNull()

        // 0b. Check Wikipedia chronological franchise novel list (handles multi-author series like Halo)
        val franchiseMatch = if (book.series.isBlank() || book.seriesOrder == null) {
            runCatching {
                com.example.data.remote.SeriesCatalogClient.resolveFromFranchiseList(book.title)
            }.getOrNull()
        } else null

        var seriesName = book.series
            .ifBlank { grMatch?.series.orEmpty() }
            .ifBlank { franchiseMatch?.series.orEmpty() }
            .ifBlank { wikidata?.seriesName.orEmpty() }
        val seriesId = wikidata?.seriesId.orEmpty().ifBlank { book.seriesId }
        val seriesOrder = book.seriesOrder ?: grMatch?.seriesOrder ?: franchiseMatch?.order ?: wikidata?.seriesOrder

        // 2. Fallback to Wikipedia Infobox
        if (seriesName.isBlank()) {
            seriesName = runCatching {
                com.example.data.remote.SeriesCatalogClient.resolveSeriesFromWikipedia(book.title)
            }.getOrDefault("")
        }

        // 3. Fallback to Open Library subject:"series:..." if still missing
        if (seriesName.isBlank()) {
            seriesName = runCatching {
                val query = book.isbnUid.takeIf { it.isNotBlank() }
                val response = if (query != null) {
                    openLibraryService.searchBooks(isbn = query.replace("-", ""), limit = 3)
                } else {
                    openLibraryService.searchBooks(
                        title = book.title,
                        author = book.primaryAuthor.takeIf { it != "Unknown Author" },
                        limit = 5
                    )
                }
                response.docs
                    .map { it.toSearchBookResult() }
                    .firstOrNull { it.series.isNotBlank() }
                    ?.series
                    .orEmpty()
            }.getOrDefault("")
        }

        val resolvedCover = grMatch?.coverUrl.orEmpty()
        val resolvedPages = grMatch?.pageCount ?: 0

        if ((seriesName.isNotBlank() || seriesId.isNotBlank() || seriesOrder != null || resolvedCover.isNotBlank()) && book.id != 0L) {
            val current = bookDao.getBookById(book.id)
            if (current != null) {
                bookDao.updateBook(
                    current.copy(
                        series = current.series.ifBlank { seriesName },
                        seriesId = current.seriesId.ifBlank { seriesId },
                        seriesOrder = current.seriesOrder ?: seriesOrder,
                        coverUrl = current.coverUrl.ifBlank { resolvedCover },
                        pageCount = if (current.pageCount > 0) current.pageCount else resolvedPages
                    )
                )
            }
        }
        seriesName to seriesId
    }

    /**
     * Resolves a missing (or broken) book cover plus blank metadata (year, page count, key, series)
     * across multiple public APIs without altering `updatedAt`, so Reading order stays strictly sorted
     * by recently opened.
     */
    suspend fun enrichBookMetadata(
        book: BookEntity,
        forceReplaceCover: Boolean = false,
        allowWikidataFallback: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (book.id == 0L) return@withContext false
        val needsAnything = forceReplaceCover ||
            book.coverUrl.isBlank() ||
            book.series.isBlank() ||
            book.seriesOrder == null ||
            book.firstPublishYear == null ||
            book.pageCount <= 0
        if (!needsAnything) return@withContext false

        val resolved = CoverResolver.resolve(
            title = book.title,
            author = book.primaryAuthor,
            isbnRaw = book.isbnUid,
            openLibraryService = openLibraryService,
            existingCoverUrl = if (forceReplaceCover) "" else book.coverUrl,
            existingSeries = book.series,
            existingSeriesOrder = book.seriesOrder,
            existingYear = book.firstPublishYear,
            existingPages = book.pageCount,
            existingOlKey = book.openLibraryKey,
            allowWikidataFallback = allowWikidataFallback
        )

        val current = bookDao.getBookById(book.id) ?: return@withContext false
        val newCover = if (forceReplaceCover && resolved.coverUrl.isNotBlank()) {
            resolved.coverUrl
        } else {
            current.coverUrl.ifBlank { resolved.coverUrl }
        }
        val newKey = current.openLibraryKey.ifBlank { resolved.openLibraryKey }
        val newYear = current.firstPublishYear ?: resolved.firstPublishYear
        val newPages = if (current.pageCount > 0) current.pageCount else resolved.pageCount
        val newSeries = current.series.ifBlank { resolved.series }
        val newSeriesId = current.seriesId.ifBlank { resolved.seriesId }
        val newSeriesOrder = current.seriesOrder ?: resolved.seriesOrder

        if (newCover != current.coverUrl ||
            newKey != current.openLibraryKey ||
            newYear != current.firstPublishYear ||
            newPages != current.pageCount ||
            newSeries != current.series ||
            newSeriesId != current.seriesId ||
            newSeriesOrder != current.seriesOrder
        ) {
            bookDao.updateBook(
                current.copy(
                    coverUrl = newCover,
                    openLibraryKey = newKey,
                    firstPublishYear = newYear,
                    pageCount = newPages,
                    series = newSeries,
                    seriesId = newSeriesId,
                    seriesOrder = newSeriesOrder
                )
            )
            true
        } else {
            false
        }
    }

    /**
     * Searches both Goodreads public catalog (for series + #N order + sharp covers) and Open Library
     * (for earliest publish year + openLibraryKey) to let the user pick a better match for a book.
     */
    suspend fun searchMatchCandidates(query: String): Result<List<SearchBookResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()

            val grResults = runCatching {
                com.example.data.remote.SeriesCatalogClient.searchGoodreadsCandidates(trimmed, limit = 10)
                    .mapIndexed { idx, item ->
                        SearchBookResult(
                            key = "goodreads_match_$idx:${item.title}:${item.author}",
                            title = item.title,
                            authors = item.author.ifBlank { "Unknown Author" },
                            firstPublishYear = null,
                            isbn = "",
                            coverId = null,
                            pageCount = item.pageCount,
                            subjects = emptyList(),
                            series = item.series,
                            seriesId = "",
                            seriesOrder = item.seriesOrder,
                            directCoverUrl = item.coverUrl
                        )
                    }
            }.getOrDefault(emptyList())

            val olResults = runCatching {
                openLibraryService.searchBooks(query = trimmed, limit = 10)
                    .docs
                    .filter { it.title.isNotBlank() }
                    .map { it.toSearchBookResult() }
            }.getOrDefault(emptyList())

            val extraResults = runCatching {
                CoverResolver.searchExtraSources(trimmed, SearchFilter.ALL)
            }.getOrDefault(emptyList())

            mergeSearchResults(grResults + olResults, extraResults)
        }
    }

    suspend fun applyMatchToBook(book: BookEntity, match: SearchBookResult): BookEntity? = withContext(Dispatchers.IO) {
        val current = bookDao.getBookById(book.id) ?: return@withContext null
        val isOpenLibKey = match.key.startsWith("/works/")
        val updated = current.copy(
            coverUrl = match.coverUrl.ifBlank { current.coverUrl },
            series = match.series.trim(),
            seriesId = match.seriesId.trim(),
            seriesOrder = match.seriesOrder,
            firstPublishYear = match.firstPublishYear ?: current.firstPublishYear,
            pageCount = if (match.pageCount > 0) match.pageCount else current.pageCount,
            openLibraryKey = if (isOpenLibKey) match.key else current.openLibraryKey,
            isbnUid = current.isbnUid.ifBlank { match.isbn },
            description = current.description.ifBlank { match.description }
        )
        bookDao.updateBook(updated)
        updated
    }

    suspend fun updateBookSeriesManual(
        book: BookEntity,
        seriesName: String,
        seriesOrder: Double?
    ): BookEntity? = withContext(Dispatchers.IO) {
        val current = bookDao.getBookById(book.id) ?: return@withContext null
        val cleanSeries = seriesName.trim()
        val seriesChanged = !cleanSeries.equals(current.series.trim(), ignoreCase = true)
        val updated = current.copy(
            series = cleanSeries,
            seriesId = when {
                cleanSeries.isBlank() -> ""
                seriesChanged -> ""
                else -> current.seriesId
            },
            seriesOrder = if (cleanSeries.isBlank()) null else seriesOrder
        )
        bookDao.updateBook(updated)
        updated
    }

    /** Moves several books into one target series, keeping each book's own order number. */
    suspend fun matchSeriesToTarget(
        sourceBooks: List<BookEntity>,
        targetSeries: String,
        targetSeriesId: String
    ): Int = withContext(Dispatchers.IO) {
        val cleanTarget = targetSeries.trim()
        val cleanTargetId = targetSeriesId.trim()
        if (cleanTarget.isEmpty() || sourceBooks.isEmpty()) return@withContext 0
        var moved = 0
        sourceBooks.forEach { book ->
            val current = bookDao.getBookById(book.id) ?: return@forEach
            if (current.series.trim().equals(cleanTarget, ignoreCase = true) &&
                current.seriesId.trim() == cleanTargetId
            ) {
                return@forEach
            }
            bookDao.updateBook(
                current.copy(
                    series = cleanTarget,
                    seriesId = cleanTargetId,
                    updatedAt = System.currentTimeMillis()
                )
            )
            moved++
        }
        moved
    }

    /**
     * Fetches books in a series ordered by reading sequence:
     * 1) Wikidata P527 parts sorted by P1545 ordinal / publication year, batch-enriched in 1 Open Library query.
     * 2) Fallback to Open Library search sorted chronologically by first_publish_year ascending.
     */
    suspend fun loadSeriesBooksInReadingOrder(
        seriesName: String,
        seriesId: String,
        authorHint: String
    ): Result<List<SearchBookResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveSeriesId = seriesId.ifBlank {
                if (seriesName.isNotBlank()) {
                    WikidataSeriesClient.resolveSeries(seriesName, authorHint)?.seriesId.orEmpty()
                } else ""
            }

            if (effectiveSeriesId.isNotBlank()) {
                val parts = WikidataSeriesClient.fetchSeriesParts(effectiveSeriesId)
                if (parts.isNotEmpty()) {
                    val olKeys = parts.mapNotNull { part ->
                        part.openLibraryWorkId.takeIf { it.isNotBlank() }?.let { "/works/$it" }
                    }
                    val enrichedByKey = if (olKeys.isNotEmpty()) {
                        runCatching {
                            val batchQuery = olKeys.take(25).joinToString(" OR ") { "key:$it" }
                            openLibraryService.searchBooks(
                                query = batchQuery,
                                limit = olKeys.size.coerceAtLeast(10)
                            ).docs.associateBy { it.key }
                        }.getOrDefault(emptyMap())
                    } else {
                        emptyMap()
                    }

                    val mapped = parts.mapIndexed { idx, part ->
                        val workKey = part.openLibraryWorkId.takeIf { it.isNotBlank() }?.let { "/works/$it" }.orEmpty()
                        val olDoc = enrichedByKey[workKey]?.toSearchBookResult()
                        val displayOrder = part.order ?: (idx + 1).toDouble()

                        SearchBookResult(
                            key = olDoc?.key ?: workKey.ifBlank { "/wikidata/${part.wikidataId}" },
                            title = part.title.ifBlank { olDoc?.title.orEmpty() },
                            authors = olDoc?.authors?.takeIf { it.isNotBlank() && it != "Unknown Author" }
                                ?: authorHint.ifBlank { "Unknown Author" },
                            firstPublishYear = part.publishYear ?: olDoc?.firstPublishYear,
                            isbn = olDoc?.isbn.orEmpty(),
                            coverId = olDoc?.coverId,
                            pageCount = olDoc?.pageCount ?: 0,
                            subjects = olDoc?.subjects.orEmpty(),
                            series = seriesName,
                            seriesId = effectiveSeriesId,
                            seriesOrder = displayOrder
                        )
                    }
                    if (mapped.isNotEmpty()) return@runCatching mapped
                }
            }

            // Fallback: Open Library series/title search sorted chronologically by publication year
            val cleanAuthor = authorHint.takeIf { it != "Unknown Author" }.orEmpty()
            val olFallback = openLibraryService.searchBooks(
                query = seriesName,
                author = cleanAuthor.ifBlank { null },
                limit = 25
            ).docs
                .filter { it.title.isNotBlank() && it.firstPublishYear != null }
                .distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }
                .sortedBy { it.firstPublishYear ?: Int.MAX_VALUE }
                .mapIndexed { idx, doc ->
                    doc.toSearchBookResult().copy(
                        series = seriesName,
                        seriesId = effectiveSeriesId,
                        seriesOrder = (idx + 1).toDouble()
                    )
                }

            olFallback
        }
    }

    fun computeInsights(books: List<BookEntity>): LibraryInsights {
        if (books.isEmpty()) return LibraryInsights()

        val readBooks = books.filter { it.statusEnum == ReadStatus.READ }
        val ratedBooks = books.mapNotNull { it.starRating }.filter { it > 0.0 }
        val avgRating = if (ratedBooks.isNotEmpty()) ratedBooks.average() else 0.0

        val moodCounter = mutableMapOf<String, Int>()
        books.forEach { book ->
            book.moodList.forEach { mood ->
                moodCounter[mood] = (moodCounter[mood] ?: 0) + 1
            }
        }
        val maxMood = moodCounter.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val moodStats = moodCounter.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { (mood, count) -> MoodStat(mood, count, count.toFloat() / maxMood.toFloat()) }

        val paceCounts = books.mapNotNull { it.paceEnum }.groupingBy { it }.eachCount()
        val formatCounts = books.groupingBy { it.formatEnum }.eachCount()

        val buckets = listOf(
            RatingBucket("1–1.75", 0.25, 1.99, ratedBooks.count { it in 0.25..1.99 }),
            RatingBucket("2–2.75", 2.0, 2.99, ratedBooks.count { it in 2.0..2.99 }),
            RatingBucket("3–3.75", 3.0, 3.99, ratedBooks.count { it in 3.0..3.99 }),
            RatingBucket("4–4.75", 4.0, 4.99, ratedBooks.count { it in 4.0..4.99 }),
            RatingBucket("5.0", 5.0, 5.0, ratedBooks.count { it == 5.0 })
        )

        val pagesRead = readBooks.sumOf { it.pageCount } +
            books.filter { it.statusEnum == ReadStatus.CURRENTLY_READING }.sumOf { it.currentPage }

        return LibraryInsights(
            totalBooks = books.size,
            readCount = readBooks.size,
            readingCount = books.count { it.statusEnum == ReadStatus.CURRENTLY_READING },
            toReadCount = books.count { it.statusEnum == ReadStatus.TO_READ },
            dnfCount = books.count { it.statusEnum == ReadStatus.DNF },
            ownedCount = books.count { it.owned },
            ratedCount = ratedBooks.size,
            averageRating = avgRating,
            pagesRead = pagesRead,
            moodStats = moodStats,
            paceCounts = paceCounts,
            formatCounts = formatCounts,
            ratingBuckets = buckets
        )
    }

    companion object {
        fun todayIso(): String =
            SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date())
    }
}
