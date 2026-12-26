package com.example.data.local

import com.example.data.model.BookEntity
import com.example.data.model.BookFormat
import com.example.data.model.ReadStatus
import java.util.Locale

/**
 * RFC-4180 compliant codec matching the exact 23-column official StoryGraph CSV export schema.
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

    fun parseCsv(rawText: String): List<BookEntity> {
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
