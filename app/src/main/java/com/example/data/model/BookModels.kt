package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.net.URLEncoder

enum class ReadStatus(val csvValue: String, val label: String) {
    TO_READ("to-read", "To Read"),
    CURRENTLY_READING("currently-reading", "Reading"),
    READ("read", "Read"),
    DNF("did-not-finish", "DNF");

    companion object {
        fun fromCsv(raw: String): ReadStatus {
            return when (raw.trim().lowercase()) {
                "currently-reading", "currently reading", "reading" -> CURRENTLY_READING
                "read", "finished" -> READ
                "did-not-finish", "did not finish", "dnf" -> DNF
                else -> TO_READ
            }
        }
    }
}

enum class BookFormat(val csvValue: String, val label: String) {
    PRINT("print", "Print"),
    DIGITAL("digital", "Ebook"),
    AUDIO("audio", "Audio");

    companion object {
        fun fromCsv(raw: String): BookFormat {
            return when (raw.trim().lowercase()) {
                "digital", "ebook", "e-book", "kindle" -> DIGITAL
                "audio", "audiobook" -> AUDIO
                else -> PRINT
            }
        }
    }
}

enum class BookPace(val csvValue: String, val label: String) {
    SLOW("slow", "Slow"),
    MEDIUM("medium", "Medium"),
    FAST("fast", "Fast");

    companion object {
        fun fromCsv(raw: String): BookPace? {
            return when (raw.trim().lowercase()) {
                "slow" -> SLOW
                "medium" -> MEDIUM
                "fast" -> FAST
                else -> null
            }
        }
    }
}

enum class SortOption(val label: String) {
    RECENTLY_ADDED("Recently Added"),
    TITLE("Title (A–Z)"),
    AUTHOR("Author (A–Z)"),
    HIGHEST_RATED("Highest Rated"),
    LAST_READ("Last Read")
}

enum class SearchFilter(val label: String) {
    ALL("All"),
    TITLE("Title"),
    AUTHOR("Author"),
    ISBN("ISBN")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    READING("Reading"),
    TO_READ("To Read"),
    READ("Read"),
    DNF("DNF"),
    OWNED("Owned")
}

object StoryGraphMoods {
    val ALL = listOf(
        "adventurous",
        "challenging",
        "dark",
        "emotional",
        "funny",
        "hopeful",
        "informative",
        "inspiring",
        "lighthearted",
        "mysterious",
        "reflective",
        "relaxing",
        "sad",
        "tense"
    )
}

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val authors: String,
    val contributors: String = "",
    val isbnUid: String = "",
    val format: String = BookFormat.PRINT.csvValue,
    val readStatus: String = ReadStatus.TO_READ.csvValue,
    val dateAdded: String = "",
    val lastDateRead: String = "",
    val datesRead: String = "",
    val readCount: Int = 0,
    val moods: String = "",
    val pace: String = "",
    val characterOrPlot: String = "",
    val strongCharacterDevelopment: String = "",
    val loveableCharacters: String = "",
    val diverseCharacters: String = "",
    val flawedCharacters: String = "",
    val starRating: Double? = null,
    val review: String = "",
    val contentWarnings: String = "",
    val contentWarningDescription: String = "",
    val tags: String = "",
    val owned: Boolean = false,
    // App-enrichment metadata (preserved locally, ignored on StoryGraph CSV export)
    val coverUrl: String = "",
    val openLibraryKey: String = "",
    val description: String = "",
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val firstPublishYear: Int? = null,
    val series: String = "",
    val seriesId: String = "",
    val seriesOrder: Double? = null,
    val readerServiceName: String = "",
    val readerServiceFormat: String = "",
    val readerServiceUrl: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val hasReaderService: Boolean
        get() = readerServiceName.isNotBlank() && readerServiceUrl.isNotBlank()

    val statusEnum: ReadStatus get() = ReadStatus.fromCsv(readStatus)
    val formatEnum: BookFormat get() = BookFormat.fromCsv(format)
    val paceEnum: BookPace? get() = BookPace.fromCsv(pace)

    val moodList: List<String>
        get() = moods.split(",", ";")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    val tagList: List<String>
        get() = tags.split(",", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    val primaryAuthor: String
        get() = authors.split(",").firstOrNull()?.trim().orEmpty().ifEmpty { "Unknown Author" }

    val progressFraction: Float
        get() = if (pageCount > 0) (currentPage.toFloat() / pageCount.toFloat()).coerceIn(0f, 1f) else 0f

    val effectiveCoverUrl: String
        get() {
            val cleanIsbn = isbnUid.cleanIsbnOrNull()
            return when {
                coverUrl.isNotBlank() -> coverUrl
                cleanIsbn != null -> "https://covers.openlibrary.org/b/isbn/$cleanIsbn-L.jpg?default=false"
                else -> ""
            }
        }

    val storyGraphUrl: String
        get() {
            val term = when {
                isbnUid.isCleanIsbn() -> isbnUid.trim()
                else -> "$title $primaryAuthor".trim()
            }
            val encoded = URLEncoder.encode(term, "UTF-8")
            return "https://app.thestorygraph.com/browse?search_term=$encoded"
        }

    companion object {
        private fun String.cleanIsbnOrNull(): String? {
            val cleaned = trim().replace("-", "").replace(" ", "")
            return if ((cleaned.length == 10 || cleaned.length == 13) &&
                cleaned.all { it.isDigit() || it == 'X' || it == 'x' }
            ) cleaned else null
        }

        private fun String.isCleanIsbn(): Boolean = cleanIsbnOrNull() != null
    }
}

data class SearchBookResult(
    val key: String,
    val title: String,
    val authors: String,
    val firstPublishYear: Int?,
    val isbn: String,
    val coverId: Int?,
    val pageCount: Int,
    val subjects: List<String>,
    val description: String = "",
    val series: String = "",
    val seriesId: String = "",
    val seriesOrder: Double? = null,
    val directCoverUrl: String = ""
) {
    val coverUrl: String
        get() {
            if (directCoverUrl.isNotBlank()) return directCoverUrl
            val cleanIsbn = isbn.trim().replace("-", "").replace(" ", "")
            return when {
                coverId != null -> "https://covers.openlibrary.org/b/id/$coverId-L.jpg?default=false"
                cleanIsbn.isNotBlank() -> "https://covers.openlibrary.org/b/isbn/$cleanIsbn-L.jpg?default=false"
                else -> ""
            }
        }

    val largeCoverUrl: String
        get() {
            if (directCoverUrl.isNotBlank()) return directCoverUrl
            val cleanIsbn = isbn.trim().replace("-", "").replace(" ", "")
            return when {
                coverId != null -> "https://covers.openlibrary.org/b/id/$coverId-L.jpg?default=false"
                cleanIsbn.isNotBlank() -> "https://covers.openlibrary.org/b/isbn/$cleanIsbn-L.jpg?default=false"
                else -> ""
            }
        }

    fun toBookEntity(
        status: ReadStatus = ReadStatus.TO_READ,
        format: BookFormat = BookFormat.PRINT,
        owned: Boolean = false,
        dateAdded: String
    ): BookEntity = BookEntity(
        title = title,
        authors = authors,
        isbnUid = isbn,
        format = format.csvValue,
        readStatus = status.csvValue,
        dateAdded = dateAdded,
        readCount = if (status == ReadStatus.READ) 1 else 0,
        lastDateRead = if (status == ReadStatus.READ) dateAdded else "",
        owned = owned,
        coverUrl = coverUrl,
        openLibraryKey = key,
        description = description,
        pageCount = pageCount,
        currentPage = if (status == ReadStatus.READ && pageCount > 0) pageCount else 0,
        firstPublishYear = firstPublishYear,
        series = series,
        seriesId = seriesId,
        seriesOrder = seriesOrder,
        updatedAt = System.currentTimeMillis()
    )
}

data class CsvImportResult(
    val importedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val errorMessage: String? = null
)

data class MoodStat(val mood: String, val count: Int, val fraction: Float)
data class RatingBucket(val label: String, val min: Double, val max: Double, val count: Int)

data class LibraryInsights(
    val totalBooks: Int = 0,
    val readCount: Int = 0,
    val readingCount: Int = 0,
    val toReadCount: Int = 0,
    val dnfCount: Int = 0,
    val ownedCount: Int = 0,
    val ratedCount: Int = 0,
    val averageRating: Double = 0.0,
    val pagesRead: Int = 0,
    val moodStats: List<MoodStat> = emptyList(),
    val paceCounts: Map<BookPace, Int> = emptyMap(),
    val formatCounts: Map<BookFormat, Int> = emptyMap(),
    val ratingBuckets: List<RatingBucket> = emptyList()
)
