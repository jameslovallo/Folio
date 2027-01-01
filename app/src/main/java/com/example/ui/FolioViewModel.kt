package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.FolioImageLoader
import com.example.data.FolioRepository
import com.example.data.local.CsvFormat
import com.example.data.local.StoryGraphCsvCodec
import com.example.data.local.UserPreferences
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.CsvImportResult
import com.example.data.model.LibraryFilter
import com.example.data.model.LibraryInsights
import com.example.data.model.ReadStatus
import com.example.data.model.SearchBookResult
import com.example.data.model.SearchFilter
import com.example.data.model.SortOption
import com.example.data.remote.ReadingServiceOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Locale

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Loading : SearchUiState
    data class Success(
        val results: List<SearchBookResult>,
        val query: String,
        val isSeriesMode: Boolean = false
    ) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

sealed interface ReadingServicesUiState {
    data object Idle : ReadingServicesUiState
    data object Loading : ReadingServicesUiState
    data class Loaded(val options: List<ReadingServiceOption>) : ReadingServicesUiState
}

data class LibraryUiState(
    val allBooks: List<BookEntity> = emptyList(),
    val filteredBooks: List<BookEntity> = emptyList(),
    val currentlyReading: List<BookEntity> = emptyList(),
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedMood: String? = null,
    val sortOption: SortOption = SortOption.RECENTLY_ADDED,
    val filterQuery: String = "",
    val insights: LibraryInsights = LibraryInsights(),
    val isImporting: Boolean = false
)

sealed interface UiEvent {
    data class Snackbar(val message: String, val undoBook: BookEntity? = null) : UiEvent
    data class CsvReadyToShare(val csvContent: String, val format: CsvFormat = CsvFormat.STORYGRAPH) : UiEvent
}

class FolioViewModel(
    private val repository: FolioRepository
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(LibraryFilter.ALL)
    private val selectedMood = MutableStateFlow<String?>(null)
    private val sortOption = MutableStateFlow(SortOption.RECENTLY_ADDED)
    private val filterQuery = MutableStateFlow("")
    private val isImporting = MutableStateFlow(false)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.ALL)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _previewDescription = MutableStateFlow("")
    val previewDescription: StateFlow<String> = _previewDescription.asStateFlow()

    private val _isLoadingDescription = MutableStateFlow(false)
    val isLoadingDescription: StateFlow<Boolean> = _isLoadingDescription.asStateFlow()

    private val _lastImportResult = MutableStateFlow<CsvImportResult?>(null)
    val lastImportResult: StateFlow<CsvImportResult?> = _lastImportResult.asStateFlow()

    private val _matchSearchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val matchSearchState: StateFlow<SearchUiState> = _matchSearchState.asStateFlow()

    private val _readingServicesState = MutableStateFlow<ReadingServicesUiState>(ReadingServicesUiState.Idle)
    val readingServicesState: StateFlow<ReadingServicesUiState> = _readingServicesState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private val _restoreAttachment = MutableStateFlow<AttachmentEntity?>(null)
    val restoreAttachment: StateFlow<AttachmentEntity?> = _restoreAttachment.asStateFlow()

    private var searchJob: Job? = null
    private var matchSearchJob: Job? = null
    private var coverEnrichJob: Job? = null
    private val attemptedCoverIds = mutableSetOf<Long>()
    private val failedCoverRetryIds = mutableSetOf<Long>()
    @Volatile private var latestBooks: List<BookEntity> = emptyList()

    val userPreferences: StateFlow<UserPreferences> = repository.userPreferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences()
    )

    val allAttachments: StateFlow<List<AttachmentEntity>> = repository.allAttachments.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgress = MutableStateFlow<Float?>(null)
    val syncProgress: StateFlow<Float?> = _syncProgress.asStateFlow()

    private val _isAttachingFiles = MutableStateFlow(false)
    val isAttachingFiles: StateFlow<Boolean> = _isAttachingFiles.asStateFlow()

    private val _attachProgress = MutableStateFlow<Float?>(null)
    val attachProgress: StateFlow<Float?> = _attachProgress.asStateFlow()

    init {
        // Restore the last open ebook or audiobook immediately without waiting on SAF I/O.
        viewModelScope.launch {
            val prefs = repository.userPreferences.first()
            val attachments = repository.allAttachments.first()
            val epub = prefs.lastEpubAttachmentId
                .takeIf { it > 0L }
                ?.let { id -> attachments.firstOrNull { it.id == id && it.isEpub } }
            if (epub != null) {
                _restoreAttachment.value = epub
            } else {
                val audio = prefs.lastAudioAttachmentId
                    .takeIf { it > 0L }
                    ?.let { id -> attachments.firstOrNull { it.id == id && it.isAudio } }
                if (audio != null) {
                    _restoreAttachment.value = audio
                }
            }
            // Check remote progress in the background so cold start stays instant.
            runCatching { repository.pullProgressIfConfigured(force = true) }
        }
        viewModelScope.launch {
            repository.allBooks.collect { books ->
                latestBooks = books
                val prioritized = sortBooksForAboveTheFold(books)
                FolioImageLoader.prefetchCovers(
                    urls = prioritized.map { it.effectiveCoverUrl },
                    maxCount = 80
                )
                scheduleCoverEnrichment()
            }
        }
    }

    private fun sortBooksForAboveTheFold(books: List<BookEntity>): List<BookEntity> =
        books.sortedWith(
            compareBy<BookEntity>(
                {
                    when (it.statusEnum) {
                        ReadStatus.CURRENTLY_READING -> 0
                        ReadStatus.TO_READ -> 1
                        ReadStatus.READ -> 2
                        ReadStatus.DNF -> 3
                    }
                },
                { if (it.statusEnum == ReadStatus.CURRENTLY_READING) -it.updatedAt else 0L },
                { if (it.statusEnum != ReadStatus.CURRENTLY_READING) it.primaryAuthor.trim().lowercase(Locale.US) else "" },
                { it.firstPublishYear ?: Int.MAX_VALUE },
                { it.title.lowercase(Locale.US) }
            )
        )

    private fun scheduleCoverEnrichment() {
        if (coverEnrichJob?.isActive == true) return
        coverEnrichJob = viewModelScope.launch {
            while (true) {
                val pending = sortBooksForAboveTheFold(latestBooks)
                    .filter {
                        it.id != 0L &&
                            it.id !in attemptedCoverIds &&
                            (it.coverUrl.isBlank() || it.series.isBlank() || it.seriesOrder == null || it.firstPublishYear == null)
                    }
                if (pending.isEmpty()) break

                // Aggressively load above-the-fold books first (4 parallel, no delay)
                val aboveTheFold = pending.take(16)
                aboveTheFold.forEach { attemptedCoverIds.add(it.id) }
                val fastGate = Semaphore(4)
                coroutineScope {
                    aboveTheFold.map { book ->
                        async {
                            fastGate.withPermit {
                                val updated = repository.enrichBookMetadata(
                                    book = book,
                                    allowWikidataFallback = true
                                )
                                if (!updated && book.effectiveCoverUrl.isNotBlank()) {
                                    FolioImageLoader.prefetchCovers(listOf(book.effectiveCoverUrl), maxCount = 1)
                                }
                            }
                        }
                    }.awaitAll()
                }

                // Stream remaining below-the-fold books gently in parallel (2 concurrent)
                val rest = pending.drop(16)
                if (rest.isNotEmpty()) {
                    rest.forEach { attemptedCoverIds.add(it.id) }
                    val slowGate = Semaphore(2)
                    coroutineScope {
                        rest.map { book ->
                            async {
                                slowGate.withPermit {
                                    repository.enrichBookMetadata(
                                        book = book,
                                        allowWikidataFallback = true
                                    )
                                    delay(80)
                                }
                            }
                        }.awaitAll()
                    }
                }
            }
        }
    }

    fun onCoverLoadFailed(book: BookEntity) {
        if (book.id == 0L || !failedCoverRetryIds.add(book.id)) return
        viewModelScope.launch {
            repository.enrichBookMetadata(
                book = book.copy(coverUrl = ""),
                forceReplaceCover = true,
                allowWikidataFallback = true
            )
        }
    }

    val libraryState: StateFlow<LibraryUiState> = combine(
        repository.allBooks,
        selectedFilter,
        selectedMood,
        sortOption,
        combine(filterQuery, isImporting) { q, imp -> q to imp }
    ) { books, filter, mood, sort, queryAndImp ->
        val (query, importing) = queryAndImp
        val trimmedQuery = query.trim().lowercase(Locale.US)

        val filtered = books.filter { book ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.READING -> book.statusEnum == ReadStatus.CURRENTLY_READING
                LibraryFilter.TO_READ -> book.statusEnum == ReadStatus.TO_READ
                LibraryFilter.READ -> book.statusEnum == ReadStatus.READ
                LibraryFilter.DNF -> book.statusEnum == ReadStatus.DNF
                LibraryFilter.OWNED -> book.owned
            }
            val matchesMood = mood == null || book.moodList.contains(mood.lowercase(Locale.US))
            val matchesQuery = trimmedQuery.isEmpty() ||
                book.title.lowercase(Locale.US).contains(trimmedQuery) ||
                book.authors.lowercase(Locale.US).contains(trimmedQuery) ||
                book.tags.lowercase(Locale.US).contains(trimmedQuery) ||
                book.moods.lowercase(Locale.US).contains(trimmedQuery) ||
                book.isbnUid.lowercase(Locale.US).contains(trimmedQuery)

            matchesFilter && matchesMood && matchesQuery
        }.let { list ->
            when (sort) {
                SortOption.RECENTLY_ADDED -> list.sortedByDescending { it.updatedAt }
                SortOption.TITLE -> list.sortedBy { it.title.lowercase(Locale.US) }
                SortOption.AUTHOR -> list.sortedBy { it.primaryAuthor.lowercase(Locale.US) }
                SortOption.HIGHEST_RATED -> list.sortedByDescending { it.starRating ?: -1.0 }
                SortOption.LAST_READ -> list.sortedByDescending { it.lastDateRead.ifBlank { "0000" } }
            }
        }

        LibraryUiState(
            allBooks = books,
            filteredBooks = filtered,
            currentlyReading = books.filter { it.statusEnum == ReadStatus.CURRENTLY_READING },
            selectedFilter = filter,
            selectedMood = mood,
            sortOption = sort,
            filterQuery = query,
            insights = repository.computeInsights(books),
            isImporting = importing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = LibraryUiState()
    )

    fun setLibraryFilter(filter: LibraryFilter) {
        selectedFilter.value = filter
    }

    fun setMoodFilter(mood: String?) {
        selectedMood.value = mood
    }

    fun setSortOption(option: SortOption) {
        sortOption.value = option
    }

    fun setFilterQuery(query: String) {
        filterQuery.value = query
    }

    fun saveBook(book: BookEntity, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch {
            val savedId = repository.saveBook(book)
            if (savedId != 0L && (book.coverUrl.isBlank() || book.series.isBlank() || book.seriesOrder == null)) {
                attemptedCoverIds.remove(savedId)
                repository.enrichBookMetadata(book.copy(id = savedId), allowWikidataFallback = true)
            }
            _events.emit(UiEvent.Snackbar("Saved \"${book.title}\""))
            onSaved?.invoke()
        }
    }

    fun onBookOpened(book: BookEntity) {
        if (book.id == 0L) return
        viewModelScope.launch {
            repository.markBookOpened(book.id)
            if (book.coverUrl.isBlank() || book.series.isBlank() || book.seriesOrder == null) {
                repository.enrichBookMetadata(book, allowWikidataFallback = true)
            }
        }
    }

    fun searchMatchCandidates(query: String) {
        val trimmed = query.trim()
        matchSearchJob?.cancel()
        if (trimmed.isEmpty()) {
            _matchSearchState.value = SearchUiState.Idle
            return
        }
        matchSearchJob = viewModelScope.launch {
            _matchSearchState.value = SearchUiState.Loading
            val result = repository.searchMatchCandidates(trimmed)
            _matchSearchState.value = result.fold(
                onSuccess = { list -> SearchUiState.Success(list, trimmed) },
                onFailure = { err ->
                    SearchUiState.Error(
                        err.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Couldn't load matches. Check your connection and try again."
                    )
                }
            )
        }
    }

    fun clearMatchSearch() {
        matchSearchJob?.cancel()
        _matchSearchState.value = SearchUiState.Idle
    }

    fun applyMatchToBook(book: BookEntity, match: SearchBookResult) {
        viewModelScope.launch {
            val updated = repository.applyMatchToBook(book, match)
            if (updated != null && updated.effectiveCoverUrl.isNotBlank()) {
                FolioImageLoader.prefetchCovers(listOf(updated.effectiveCoverUrl), maxCount = 1)
            }
            if (updated != null) {
                val label = if (updated.series.isNotBlank()) {
                    val ord = updated.seriesOrder?.let { n ->
                        if (n % 1.0 == 0.0) " #${n.toInt()}" else " #$n"
                    }.orEmpty()
                    "${updated.series}$ord"
                } else {
                    "Standalone"
                }
                _events.emit(UiEvent.Snackbar("Updated match ($label)"))
            }
        }
    }

    fun updateBookSeriesManual(book: BookEntity, seriesName: String, seriesOrder: Double?) {
        viewModelScope.launch {
            val updated = repository.updateBookSeriesManual(book, seriesName, seriesOrder)
            if (updated != null) {
                val msg = if (updated.series.isBlank()) {
                    "Moved \"${updated.title}\" to Standalone"
                } else {
                    val ord = updated.seriesOrder?.let { n ->
                        if (n % 1.0 == 0.0) " #${n.toInt()}" else " #$n"
                    }.orEmpty()
                    "Saved series: ${updated.series}$ord"
                }
                _events.emit(UiEvent.Snackbar(msg))
            }
        }
    }

    fun matchSeriesToTarget(sourceBooks: List<BookEntity>, targetSeries: String, targetSeriesId: String) {
        viewModelScope.launch {
            val moved = repository.matchSeriesToTarget(sourceBooks, targetSeries, targetSeriesId)
            val target = targetSeries.trim()
            val message = if (moved > 0) {
                "Matched $moved ${if (moved == 1) "book" else "books"} to \"$target\""
            } else {
                "Series already matched to \"$target\""
            }
            _events.emit(UiEvent.Snackbar(message))
        }
    }

    fun updateReadingStatus(book: BookEntity, newStatus: ReadStatus) {
        if (book.statusEnum == newStatus) return
        viewModelScope.launch {
            val updated = book.copy(
                readStatus = newStatus.csvValue,
                currentPage = if (newStatus == ReadStatus.READ && book.pageCount > 0) book.pageCount else book.currentPage,
                readCount = if (newStatus == ReadStatus.READ) book.readCount.coerceAtLeast(1) else book.readCount,
                lastDateRead = if (newStatus == ReadStatus.READ && book.lastDateRead.isBlank()) FolioRepository.todayIso() else book.lastDateRead,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveBook(updated)
            repository.syncFilesForBook(book.id)
        }
    }

    fun loadReadingServices(book: BookEntity) {
        viewModelScope.launch {
            _readingServicesState.value = ReadingServicesUiState.Loading
            val options = runCatching { repository.findReadingServices(book) }.getOrDefault(emptyList())
            _readingServicesState.value = ReadingServicesUiState.Loaded(options)
        }
    }

    fun connectReaderService(book: BookEntity, option: ReadingServiceOption) {
        viewModelScope.launch {
            repository.updateBookReaderService(
                book = book,
                serviceName = option.serviceName,
                serviceFormat = option.format.label,
                serviceUrl = option.url
            )
        }
    }

    fun clearReaderService(book: BookEntity) {
        viewModelScope.launch {
            repository.updateBookReaderService(book, "", "", "")
        }
    }

    fun lookupSeriesForBook(book: BookEntity, onComplete: (seriesName: String, seriesId: String) -> Unit) {
        if (book.series.isNotBlank() && book.seriesId.isNotBlank()) {
            onComplete(book.series, book.seriesId)
            return
        }
        viewModelScope.launch {
            val (name, id) = repository.lookupAndSaveSeriesInfo(book)
            onComplete(name, id)
        }
    }

    fun incrementProgress(book: BookEntity, deltaPages: Int) {
        if (book.pageCount <= 0) return
        val next = (book.currentPage + deltaPages).coerceIn(0, book.pageCount)
        val finished = next >= book.pageCount
        viewModelScope.launch {
            val updated = book.copy(
                currentPage = next,
                readStatus = if (finished) ReadStatus.READ.csvValue else book.readStatus,
                readCount = if (finished && book.readCount == 0) 1 else book.readCount,
                lastDateRead = if (finished) FolioRepository.todayIso() else book.lastDateRead,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveBook(updated)
            if (finished) {
                repository.syncFilesForBook(book.id)
                _events.emit(UiEvent.Snackbar("Finished \"${book.title}\"!"))
            }
        }
    }

    fun markFinished(book: BookEntity) {
        viewModelScope.launch {
            val updated = book.copy(
                readStatus = ReadStatus.READ.csvValue,
                currentPage = if (book.pageCount > 0) book.pageCount else book.currentPage,
                readCount = book.readCount.coerceAtLeast(1),
                lastDateRead = FolioRepository.todayIso(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveBook(updated)
            repository.syncFilesForBook(book.id)
            _events.emit(UiEvent.Snackbar("Moved \"${book.title}\" to Read"))
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            repository.deleteBook(book)
            _events.emit(UiEvent.Snackbar("Removed \"${book.title}\"", undoBook = book))
        }
    }

    fun restoreBook(book: BookEntity) {
        viewModelScope.launch {
            repository.saveBook(book.copy(id = 0L))
        }
    }

    fun clearLibrary() {
        viewModelScope.launch {
            repository.clearLibrary()
            _events.emit(UiEvent.Snackbar("Library cleared"))
        }
    }

    // StoryGraph & Goodreads CSV Import / Export
    fun importCsvText(rawCsv: String, formatHint: CsvFormat? = null) {
        viewModelScope.launch {
            val detected = StoryGraphCsvCodec.detectFormat(rawCsv)
            val label = if (detected == CsvFormat.GOODREADS || formatHint == CsvFormat.GOODREADS && detected == CsvFormat.GOODREADS) {
                "Goodreads CSV"
            } else {
                "StoryGraph CSV"
            }
            isImporting.value = true
            val result = repository.importStoryGraphCsv(rawCsv, formatHint)
            isImporting.value = false
            _lastImportResult.value = result
            val msg = result.errorMessage ?: buildString {
                append("Imported ${result.importedCount} new")
                if (result.updatedCount > 0) append(", updated ${result.updatedCount}")
                append(" from $label")
            }
            _events.emit(UiEvent.Snackbar(msg))
        }
    }

    fun dismissImportResult() {
        _lastImportResult.value = null
    }

    suspend fun generateExportCsv(format: CsvFormat = CsvFormat.STORYGRAPH): String =
        repository.exportCsv(format)

    fun shareExportCsv(format: CsvFormat = CsvFormat.STORYGRAPH) {
        viewModelScope.launch {
            val csv = repository.exportCsv(format)
            _events.emit(UiEvent.CsvReadyToShare(csv, format))
        }
    }

    // Live Open Library Search
    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        searchJob?.cancel()
        if (newQuery.trim().length < 2) {
            if (newQuery.isBlank()) _searchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            delay(450)
            executeSearch(newQuery)
        }
    }

    fun setSearchFilter(filter: SearchFilter) {
        _searchFilter.value = filter
        if (_searchQuery.value.trim().length >= 2) {
            submitSearch()
        }
    }

    fun searchDiscover(query: String, filter: SearchFilter) {
        _searchFilter.value = filter
        _searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(query)
        }
    }

    fun searchSeries(seriesName: String, seriesId: String, authorHint: String) {
        _searchFilter.value = SearchFilter.ALL
        _searchQuery.value = seriesName
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading
            val result = repository.loadSeriesBooksInReadingOrder(seriesName, seriesId, authorHint)
            _searchState.value = result.fold(
                onSuccess = { list ->
                    SearchUiState.Success(
                        results = list,
                        query = seriesName,
                        isSeriesMode = true
                    )
                },
                onFailure = { error ->
                    SearchUiState.Error(
                        error.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Couldn't load reading order for \"$seriesName\"."
                    )
                }
            )
        }
    }

    fun submitSearch(explicitQuery: String? = null) {
        val target = explicitQuery ?: _searchQuery.value
        if (explicitQuery != null) _searchQuery.value = explicitQuery
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(target)
        }
    }

    private suspend fun executeSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchState.value = SearchUiState.Idle
            return
        }
        _searchState.value = SearchUiState.Loading
        val result = repository.searchOpenLibrary(trimmed, _searchFilter.value)
        _searchState.value = result.fold(
            onSuccess = { list -> SearchUiState.Success(list, trimmed) },
            onFailure = { error ->
                SearchUiState.Error(
                    error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Couldn't reach Open Library. Check your connection and retry."
                )
            }
        )
    }

    fun lookupBookDescription(book: BookEntity, onComplete: () -> Unit = {}) {
        if (book.description.isNotBlank()) {
            onComplete()
            return
        }
        viewModelScope.launch {
            runCatching { repository.fetchBookDescription(book) }
            onComplete()
        }
    }

    fun loadWorkDescription(workKey: String) {
        _previewDescription.value = ""
        if (workKey.isBlank()) return
        viewModelScope.launch {
            _isLoadingDescription.value = true
            _previewDescription.value = repository.fetchWorkDescription(workKey)
            _isLoadingDescription.value = false
        }
    }

    fun addSearchResult(
        result: SearchBookResult,
        status: ReadStatus,
        format: BookFormat,
        owned: Boolean
    ) {
        viewModelScope.launch {
            val enriched = result.copy(description = result.description.ifBlank { _previewDescription.value })
            repository.addSearchResult(enriched, status, format, owned)
            val synced = runCatching { repository.syncManifestIfConfigured() }.getOrDefault(false)
            val msg = if (synced) {
                "Added \"${result.title}\" to ${status.label} and synced"
            } else {
                "Added \"${result.title}\" to ${status.label}"
            }
            _events.emit(UiEvent.Snackbar(msg))
        }
    }

    // Attached files, reader & player progress
    fun attachFiles(book: BookEntity, uris: List<Uri>) {
        viewModelScope.launch {
            _isAttachingFiles.value = true
            _attachProgress.value = 0f
            val added = runCatching {
                repository.addAttachments(book, null, uris) { progress ->
                    _attachProgress.value = progress
                }
            }.getOrElse { emptyList() }
            _isAttachingFiles.value = false
            _attachProgress.value = null
            val message = when {
                added.isEmpty() -> "Could not load those files"
                added.size == 1 -> "Loaded \"${added.first().displayName}\""
                else -> "Loaded ${added.size} files"
            }
            _events.emit(UiEvent.Snackbar(message))
        }
    }

    fun removeAttachment(attachment: AttachmentEntity) {
        viewModelScope.launch {
            repository.removeAttachment(attachment)
            _events.emit(UiEvent.Snackbar("Removed \"${attachment.displayName}\""))
        }
    }

    fun attachmentFile(attachment: AttachmentEntity): File = repository.attachmentFile(attachment)

    suspend fun ensureAttachmentCached(attachment: AttachmentEntity): Boolean =
        repository.ensureAttachmentCached(attachment)

    suspend fun pullProgressIfConfigured(force: Boolean = false): Boolean =
        repository.pullProgressIfConfigured(force = force)

    suspend fun getAttachmentsForBookSnapshot(bookId: Long): List<AttachmentEntity> =
        repository.getAttachmentsForBookSnapshot(bookId)

    fun updateAudioProgress(
        attachmentId: Long,
        positionMs: Long,
        durationMs: Long,
        writeManifest: Boolean = false
    ) {
        viewModelScope.launch {
            repository.updateAudioProgress(attachmentId, positionMs, durationMs, writeManifest = writeManifest)
        }
    }

    fun updateEpubPage(attachmentId: Long, page: Int) {
        viewModelScope.launch {
            repository.updateEpubPage(attachmentId, page)
        }
    }

    fun setLastAudioAttachment(attachmentId: Long) {
        viewModelScope.launch {
            repository.setLastAudioAttachment(attachmentId)
        }
    }

    fun setLastEpubAttachment(attachmentId: Long) {
        viewModelScope.launch {
            repository.setLastEpubAttachment(attachmentId)
        }
    }

    fun setBookVolumeBoost(bookId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repository.setBookVolumeBoost(bookId, enabled)
        }
    }

    fun consumeRestoreAttachment() {
        _restoreAttachment.value = null
    }

    // Library folder sync
    fun setLocalSyncFolder(treeUri: String) {
        viewModelScope.launch {
            repository.setLocalSyncFolder(treeUri)
            _events.emit(UiEvent.Snackbar(if (treeUri.isBlank()) "Local sync folder cleared" else "Local sync folder set"))
        }
    }

    fun setLocalSyncFolderAndPull(treeUri: String) {
        viewModelScope.launch {
            repository.setLocalSyncFolder(treeUri)
            if (treeUri.isBlank()) return@launch
            _isSyncing.value = true
            _syncProgress.value = 0f
            val result = runCatching {
                repository.pullLibraryFromFolder { progress -> _syncProgress.value = progress }
            }.getOrNull()
            _isSyncing.value = false
            _syncProgress.value = null
            _events.emit(UiEvent.Snackbar(result?.message ?: "Restore failed"))
        }
    }

    fun pushLibrary() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncProgress.value = 0f
            val result = runCatching {
                repository.pushLibraryToFolder { progress -> _syncProgress.value = progress }
            }.getOrNull()
            _isSyncing.value = false
            _syncProgress.value = null
            _events.emit(UiEvent.Snackbar(result?.message ?: "Sync failed"))
        }
    }

    fun pullLibrary() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncProgress.value = 0f
            val result = runCatching {
                repository.pullLibraryFromFolder { progress -> _syncProgress.value = progress }
            }.getOrNull()
            _isSyncing.value = false
            _syncProgress.value = null
            _events.emit(UiEvent.Snackbar(result?.message ?: "Restore failed"))
        }
    }

    class Factory(private val repository: FolioRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FolioViewModel(repository) as T
        }
    }
}
