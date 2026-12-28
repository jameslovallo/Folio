package com.example.data.local

import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import java.util.Locale

enum class CsvFormat(val label: String, val defaultFileName: String) {
    STORYGRAPH("StoryGraph", "storygraph_folio_export.csv"),
    GOODREADS("Goodreads", "goodreads_folio_export.csv")
}

/**
 * RFC-4180 compliant codec supporting both the 23-column official StoryGraph CSV
 * schema and the standard Goodreads CSV export schema.
 */
object StoryGraphCsvCodec {

    val OFFICIAL_HEADERS = listOf(
        "Title",
        "Authors",
        "Contributors",
        "ISBN/UID",
        "Format",
        "Read Status",
        "Date Added",
        "Last Date Read",
        "Dates Read",
        "Read Count",
        "Moods",
        "Pace",
        "Character- or Plot-Driven?",
        "Strong Character Development?",
        "Loveable Characters?",
        "Diverse Characters?",
        "Flawed Characters?",
        "Star Rating",
        "Review",
        "Content Warnings",
        "Content Warning Description",
        "Tags",
        "Owned?"
    )

    val GOODREADS_HEADERS = listOf(
        "Book Id",
        "Title",
        "Author",
        "Author l-f",
        "Additional Authors",
        "ISBN",
        "ISBN13",
        "My Rating",
        "Average Rating",
        "Publisher",
        "Binding",
        "Number of Pages",
        "Year Published",
        "Original Publication Year",
        "Date Read",
        "Date Added",
        "Bookshelves",
        "Bookshelves with positions",
        "Exclusive Shelf",
        "My Review",
        "Spoiler",
        "Private Notes",
        "Read Count",
        "Owned Copies"
    )

    fun detectFormat(rawText: String): CsvFormat {
        val cleaned = rawText.removePrefix("\uFEFF")
        val headerRow = parseRfc4180(cleaned).firstOrNull() ?: return CsvFormat.STORYGRAPH
        val headers = headerRow.map { normalizeHeader(it) }.toSet()
        return if (
            "exclusive shelf" in headers ||
            "additional authors" in headers ||
            "my rating" in headers ||
            ("author" in headers && "authors" !in headers)
        ) {
            CsvFormat.GOODREADS
        } else {
            CsvFormat.STORYGRAPH
        }
    }

    fun parseCsv(rawText: String, formatHint: CsvFormat? = null): List<BookEntity> {
        val detected = detectFormat(rawText)
        val effectiveFormat = if (detected == CsvFormat.GOODREADS || formatHint == CsvFormat.GOODREADS) {
            if (detected == CsvFormat.GOODREADS) CsvFormat.GOODREADS else CsvFormat.STORYGRAPH
        } else {
            CsvFormat.STORYGRAPH
        }
        return when (effectiveFormat) {
            CsvFormat.GOODREADS -> parseGoodreadsCsv(rawText)
            CsvFormat.STORYGRAPH -> parseStoryGraphCsv(rawText)
        }
    }

    private fun parseStoryGraphCsv(rawText: String): List<BookEntity> {
        val cleaned = rawText.removePrefix("\uFEFF")
        val rows = parseRfc4180(cleaned)
        if (rows.isEmpty()) return emptyList()

        val headerRow = rows.first()
        val columnMap = headerRow.mapIndexed { index, name ->
            normalizeHeader(name) to index
        }.toMap()

        // Require at least a Title column to recognize a StoryGraph/library CSV
        if (!columnMap.containsKey("title")) return emptyList()

        fun List<String>.col(key: String): String {
            val idx = columnMap[normalizeHeader(key)] ?: return ""
            return getOrNull(idx)?.trim().orEmpty()
        }

        val now = System.currentTimeMillis()
        return rows.drop(1).mapNotNull { row ->
            val title = row.col("Title")
            if (title.isBlank()) return@mapNotNull null

            val ratingRaw = row.col("Star Rating")
            val parsedRating = ratingRaw.toDoubleOrNull()?.coerceIn(0.0, 5.0)
                ?.let { Math.round(it * 4.0) / 4.0 }

            val readCount = row.col("Read Count").toIntOrNull()?.coerceAtLeast(0)
                ?: if (ReadStatus.fromCsv(row.col("Read Status")) == ReadStatus.READ) 1 else 0

            val ownedRaw = row.col("Owned?").lowercase(Locale.US)
            val owned = ownedRaw == "yes" || ownedRaw == "true" || ownedRaw == "1"

            BookEntity(
                title = title,
                authors = row.col("Authors"),
                contributors = row.col("Contributors"),
                isbnUid = row.col("ISBN/UID"),
                format = BookFormat.fromCsv(row.col("Format")).csvValue,
                readStatus = ReadStatus.fromCsv(row.col("Read Status")).csvValue,
                dateAdded = row.col("Date Added"),
                lastDateRead = row.col("Last Date Read"),
                datesRead = row.col("Dates Read"),
                readCount = readCount,
                moods = row.col("Moods"),
                pace = row.col("Pace").lowercase(Locale.US),
                characterOrPlot = row.col("Character- or Plot-Driven?"),
                strongCharacterDevelopment = row.col("Strong Character Development?"),
                loveableCharacters = row.col("Loveable Characters?"),
                diverseCharacters = row.col("Diverse Characters?"),
                flawedCharacters = row.col("Flawed Characters?"),
                starRating = parsedRating,
                review = row.col("Review"),
                contentWarnings = row.col("Content Warnings"),
                contentWarningDescription = row.col("Content Warning Description"),
                tags = row.col("Tags"),
                owned = owned,
                updatedAt = now
            )
        }
    }

    fun parseGoodreadsCsv(rawText: String): List<BookEntity> {
        val cleaned = rawText.removePrefix("\uFEFF")
        val rows = parseRfc4180(cleaned)
        if (rows.isEmpty()) return emptyList()

        val headerRow = rows.first()
        val columnMap = headerRow.mapIndexed { index, name ->
            normalizeHeader(name) to index
        }.toMap()

        if (!columnMap.containsKey("title")) return emptyList()

        fun List<String>.col(key: String): String {
            val idx = columnMap[normalizeHeader(key)] ?: return ""
            return getOrNull(idx)?.trim().orEmpty()
        }

        val exclusiveShelfNames = setOf("read", "currently-reading", "to-read", "dnf", "did-not-finish", "abandoned")
        val now = System.currentTimeMillis()
        return rows.drop(1).mapNotNull { row ->
            val title = row.col("Title")
            if (title.isBlank()) return@mapNotNull null

            val primaryAuthor = row.col("Author")
            val additionalAuthors = row.col("Additional Authors")
            val authors = buildList {
                if (primaryAuthor.isNotBlank()) add(primaryAuthor)
                additionalAuthors.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals(primaryAuthor, ignoreCase = true) }
                    .forEach { add(it) }
            }.joinToString(", ")

            val isbn13 = cleanGoodreadsIsbn(row.col("ISBN13"))
            val isbn10 = cleanGoodreadsIsbn(row.col("ISBN"))
            val isbn = isbn13.ifBlank { isbn10 }

            val ratingRaw = row.col("My Rating").toDoubleOrNull() ?: 0.0
            val parsedRating = if (ratingRaw > 0.0) ratingRaw.coerceIn(0.0, 5.0) else null

            val exclusiveShelf = row.col("Exclusive Shelf").lowercase(Locale.US)
            val bookshelvesRaw = row.col("Bookshelves")
            val status = when {
                exclusiveShelf == "read" -> ReadStatus.READ
                exclusiveShelf == "currently-reading" -> ReadStatus.CURRENTLY_READING
                exclusiveShelf == "to-read" -> ReadStatus.TO_READ
                exclusiveShelf in setOf("dnf", "did-not-finish", "abandoned") -> ReadStatus.DNF
                bookshelvesRaw.contains("did-not-finish", ignoreCase = true) ||
                    bookshelvesRaw.contains("dnf", ignoreCase = true) -> ReadStatus.DNF
                else -> ReadStatus.fromCsv(exclusiveShelf)
            }

            val binding = row.col("Binding").lowercase(Locale.US)
            val format = when {
                binding.contains("audio") || binding.contains("audible") || binding.contains("mp3") -> BookFormat.AUDIO
                binding.contains("kindle") || binding.contains("ebook") || binding.contains("epub") || binding.contains("nook") -> BookFormat.DIGITAL
                else -> BookFormat.PRINT
            }

            val pageCount = row.col("Number of Pages").toIntOrNull()?.coerceAtLeast(0) ?: 0
            val publishYear = row.col("Original Publication Year").toIntOrNull()
                ?: row.col("Year Published").toIntOrNull()

            val readCount = row.col("Read Count").toIntOrNull()?.coerceAtLeast(0)
                ?: if (status == ReadStatus.READ) 1 else 0

            val owned = (row.col("Owned Copies").toIntOrNull() ?: 0) > 0
            val tags = bookshelvesRaw
                .split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() && it.lowercase(Locale.US) !in exclusiveShelfNames }
                .joinToString(", ")

            val dateRead = row.col("Date Read")
            BookEntity(
                title = title,
                authors = authors,
                isbnUid = isbn,
                format = format.csvValue,
                readStatus = status.csvValue,
                dateAdded = row.col("Date Added"),
                lastDateRead = dateRead,
                datesRead = dateRead,
                readCount = readCount,
                starRating = parsedRating,
                review = row.col("My Review"),
                tags = tags,
                owned = owned,
                pageCount = pageCount,
                firstPublishYear = publishYear,
                updatedAt = now
            )
        }
    }

    private fun cleanGoodreadsIsbn(raw: String): String =
        raw.trim()
            .removePrefix("=")
            .trim('"')
            .trim()

    fun exportCsv(books: List<BookEntity>, format: CsvFormat): String = when (format) {
        CsvFormat.STORYGRAPH -> exportCsv(books)
        CsvFormat.GOODREADS -> exportGoodreadsCsv(books)
    }

    fun exportCsv(books: List<BookEntity>): String {
        val sb = StringBuilder()
        sb.appendLine(OFFICIAL_HEADERS.joinToString(",") { escapeCsv(it) })
        for (book in books) {
            val ratingFormatted = book.starRating?.let { value ->
                if (value % 1.0 == 0.0) String.format(Locale.US, "%.1f", value)
                else String.format(Locale.US, "%.2f", value).trimEnd('0')
            }.orEmpty()

            val fields = listOf(
                book.title,
                book.authors,
                book.contributors,
                book.isbnUid,
                book.formatEnum.csvValue,
                book.statusEnum.csvValue,
                book.dateAdded,
                book.lastDateRead,
                book.datesRead,
                book.readCount.toString(),
                book.moods,
                book.pace,
                book.characterOrPlot,
                book.strongCharacterDevelopment,
                book.loveableCharacters,
                book.diverseCharacters,
                book.flawedCharacters,
                ratingFormatted,
                book.review,
                book.contentWarnings,
                book.contentWarningDescription,
                book.tags,
                if (book.owned) "Yes" else "No"
            )
            sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun exportGoodreadsCsv(books: List<BookEntity>): String {
        val sb = StringBuilder()
        sb.appendLine(GOODREADS_HEADERS.joinToString(",") { escapeCsv(it) })
        for (book in books) {
            val authorParts = book.authors.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val primaryAuthor = authorParts.firstOrNull().orEmpty()
            val additionalAuthors = authorParts.drop(1).joinToString(", ")

            val digits = book.isbnUid.replace("-", "").replace(" ", "")
            val isbn10 = if (digits.length == 10) "=\"$digits\"" else ""
            val isbn13 = if (digits.length == 13) "=\"$digits\"" else ""

            val myRating = book.starRating?.let { Math.round(it).toInt().coerceIn(0, 5) } ?: 0
            val binding = when (book.formatEnum) {
                BookFormat.AUDIO -> "Audiobook"
                BookFormat.DIGITAL -> "Kindle Edition"
                BookFormat.PRINT -> "Paperback"
            }
            val exclusiveShelf = when (book.statusEnum) {
                ReadStatus.READ -> "read"
                ReadStatus.CURRENTLY_READING -> "currently-reading"
                ReadStatus.TO_READ -> "to-read"
                ReadStatus.DNF -> "did-not-finish"
            }
            val bookshelves = buildList {
                if (book.statusEnum == ReadStatus.DNF) add("did-not-finish")
                book.tags.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals(exclusiveShelf, ignoreCase = true) }
                    .forEach { add(it) }
            }.joinToString(", ")

            val fields = listOf(
                "",
                book.title,
                primaryAuthor,
                "",
                additionalAuthors,
                isbn10,
                isbn13,
                myRating.toString(),
                "",
                "",
                binding,
                book.pageCount.takeIf { it > 0 }?.toString().orEmpty(),
                book.firstPublishYear?.toString().orEmpty(),
                book.firstPublishYear?.toString().orEmpty(),
                book.lastDateRead,
                book.dateAdded,
                bookshelves,
                "",
                exclusiveShelf,
                book.review,
                "",
                "",
                book.readCount.toString(),
                if (book.owned) "1" else "0"
            )
            sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseRfc4180(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    // Handle CRLF cleanly
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }

        return rows
    }
}
