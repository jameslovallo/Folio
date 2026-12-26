package com.example.data

import com.example.data.local.BookDao
import com.example.data.local.PreferencesRepository
import com.example.data.local.StoryGraphCsvCodec
import com.example.data.local.UserPreferences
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
import com.example.data.model.ThemeMode
import com.example.data.remote.OpenLibraryClient
import com.example.data.remote.OpenLibraryService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FolioRepository(
    private val bookDao: BookDao,
    private val preferencesRepository: PreferencesRepository,
    private val openLibraryService: OpenLibraryService = OpenLibraryClient.service
) {
    val allBooks: Flow<List<BookEntity>> = bookDao.observeAllBooks()
    val userPreferences: Flow<UserPreferences> = preferencesRepository.userPreferences

    fun observeBook(id: Long): Flow<BookEntity?> = bookDao.observeBookById(id)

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
    }

    suspend fun clearLibrary() {
        bookDao.deleteAll()
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        preferencesRepository.setDynamicColor(enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferencesRepository.setThemeMode(mode)
    }

    suspend fun importStoryGraphCsv(rawCsv: String): CsvImportResult = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = StoryGraphCsvCodec.parseCsv(rawCsv)
            if (parsed.isEmpty()) {
                return@withContext CsvImportResult(
                    importedCount = 0,
                    updatedCount = 0,
                    skippedCount = 0,
                    errorMessage = "No valid books found. Ensure the file is a StoryGraph CSV export with a Title column."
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
                        pageCount = existing.pageCount,
                        currentPage = existing.currentPage,
                        firstPublishYear = existing.firstPublishYear,
                        series = existing.series,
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

    suspend fun exportStoryGraphCsv(): String = withContext(Dispatchers.IO) {
        val books = bookDao.getAllBooksSnapshot()
        StoryGraphCsvCodec.exportCsv(books)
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
            response.docs
                .filter { it.title.isNotBlank() }
                .map { it.toSearchBookResult() }
        }
    }

    suspend fun fetchWorkDescription(workKey: String): String = withContext(Dispatchers.IO) {
        val workId = workKey.removePrefix("/works/").trim()
        if (workId.isEmpty() || workId.contains('/')) return@withContext ""
        runCatching {
            val payload = openLibraryService.getWorkDetails(workId)
            OpenLibraryClient.extractDescription(payload)
        }.getOrDefault("")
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

    suspend fun lookupAndSaveSeries(book: BookEntity): String = withContext(Dispatchers.IO) {
        if (book.series.isNotBlank()) return@withContext book.series
        val query = book.isbnUid.takeIf { it.isNotBlank() }
        val result = runCatching {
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

        if (result.isNotBlank() && book.id != 0L) {
            val current = bookDao.getBookById(book.id)
            if (current != null && current.series.isBlank()) {
                bookDao.updateBook(current.copy(series = result, updatedAt = System.currentTimeMillis()))
            }
        }
        result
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
