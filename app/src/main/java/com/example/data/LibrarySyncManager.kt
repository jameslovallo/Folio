package com.example.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.AttachmentDao
import com.example.data.local.BookDao
import com.example.data.local.UserPreferences
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Syncs the library database (as folio-library.json) and all attached book
 * files to a local SAF folder, using the Author/Series/Title file layout
 * from [LibraryFiles].
 */
class LibrarySyncManager(
    private val context: Context,
    private val bookDao: BookDao,
    private val attachmentDao: AttachmentDao
) {
    data class SyncResult(val success: Boolean, val message: String)

    private val manifestMutex = Mutex()

    suspend fun push(
        preferences: UserPreferences,
        onProgress: (Float) -> Unit = {}
    ): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Choose a local sync folder first")
            val books = bookDao.getAllBooksSnapshot()
            val attachments = attachmentDao.getAllSnapshot()
            writeLocalBytes(tree, listOf(MANIFEST_NAME), payload(books, attachments).toString().toByteArray(Charsets.UTF_8))
            val files = attachments.mapNotNull { attachment ->
                LibraryFiles.fileFor(context, attachment.relativePath).takeIf { it.exists() }?.let { attachment to it }
            }
            val totalBytes = files.sumOf { it.second.length().coerceAtLeast(0L) }
            var copiedBytes = 0L
            onProgress(0f)
            var uploadedFiles = 0
            for ((attachment, file) in files) {
                file.inputStream().use { input ->
                    openLocalOutput(tree, attachment.relativePath.split('/')).use { output ->
                        copyWithProgress(input, output) { delta ->
                            copiedBytes += delta
                            if (totalBytes > 0L) {
                                onProgress((copiedBytes.toFloat() / totalBytes).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                uploadedFiles++
            }
            onProgress(1f)
            SyncResult(true, "Synced ${books.size} books and $uploadedFiles files to local folder")
        }.getOrElse { error ->
            SyncResult(false, error.localizedMessage ?: "Sync failed")
        }
    }

    suspend fun pull(
        preferences: UserPreferences,
        onProgress: (Float) -> Unit = {}
    ): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Choose a local sync folder first")
            val doc = findLocalFile(tree, listOf(MANIFEST_NAME)) ?: return@runCatching SyncResult(false, "No library backup found in the local folder")
            val raw = readLocalBytes(doc)
            val root = JSONObject(String(raw, Charsets.UTF_8))
            val booksArray = root.optJSONArray("books") ?: JSONArray()
            val attachmentsArray = root.optJSONArray("attachments") ?: JSONArray()

            val idMap = mutableMapOf<Long, Long>()
            var booksChanged = 0
            for (i in 0 until booksArray.length()) {
                val obj = booksArray.optJSONObject(i) ?: continue
                val incoming = bookFromJson(obj)
                if (incoming.title.isBlank()) continue
                val existing = (if (incoming.id != 0L) bookDao.getBookById(incoming.id) else null)
                    ?: (if (incoming.isbnUid.isNotBlank()) bookDao.findByIsbn(incoming.isbnUid) else null)
                    ?: bookDao.findByTitleAndAuthors(incoming.title, incoming.authors)
                val savedId = if (existing != null) {
                    bookDao.updateBook(
                        incoming.copy(
                            id = existing.id,
                            coverUrl = incoming.coverUrl.ifBlank { existing.coverUrl },
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    existing.id
                } else {
                    bookDao.insertBook(incoming.copy(id = 0L))
                }
                if (incoming.id != 0L) idMap[incoming.id] = savedId
                booksChanged++
            }

            // Collect the files that must be copied first, so total copy progress is known.
            val toApply = mutableListOf<Pair<AttachmentEntity, Long>>()
            val pendingRestores = mutableListOf<Pair<DocumentFile, File>>()
            for (i in 0 until attachmentsArray.length()) {
                val obj = attachmentsArray.optJSONObject(i) ?: continue
                val incoming = attachmentFromJson(obj)
                val mappedBookId = idMap[incoming.bookId] ?: continue
                if (incoming.relativePath.isBlank()) continue
                toApply.add(incoming to mappedBookId)
                val restoring = LibraryFiles.fileFor(context, incoming.relativePath)
                if (!restoring.exists()) {
                    val localDoc = findLocalFile(tree, incoming.relativePath.split('/'))
                    if (localDoc != null) pendingRestores.add(localDoc to restoring)
                }
            }
            val totalBytes = pendingRestores.sumOf { it.first.length().coerceAtLeast(0L) }
            var copiedBytes = 0L
            onProgress(0f)
            var filesRestored = 0
            for ((localDoc, restoring) in pendingRestores) {
                val restored = copyLocalToFile(localDoc, restoring) { delta ->
                    copiedBytes += delta
                    if (totalBytes > 0L) {
                        onProgress((copiedBytes.toFloat() / totalBytes).coerceIn(0f, 1f))
                    }
                } ?: false
                if (restored) {
                    filesRestored++
                } else {
                    copiedBytes += localDoc.length().coerceAtLeast(0L)
                }
            }
            onProgress(1f)

            for ((incoming, mappedBookId) in toApply) {
                val existing = attachmentDao.findByBookAndName(mappedBookId, incoming.displayName)
                if (existing != null) {
                    // Keep whichever device saved playback progress most recently.
                    val takeIncomingProgress = incoming.progressUpdatedAt >= existing.progressUpdatedAt
                    attachmentDao.update(
                        existing.copy(
                            kind = incoming.kind,
                            relativePath = incoming.relativePath,
                            mimeType = incoming.mimeType,
                            positionMs = if (takeIncomingProgress) incoming.positionMs else existing.positionMs,
                            durationMs = if (takeIncomingProgress) incoming.durationMs else existing.durationMs,
                            epubPage = if (takeIncomingProgress) incoming.epubPage else existing.epubPage,
                            progressUpdatedAt = if (takeIncomingProgress) {
                                incoming.progressUpdatedAt
                            } else {
                                existing.progressUpdatedAt
                            }
                        )
                    )
                } else {
                    attachmentDao.insert(incoming.copy(id = 0L, bookId = mappedBookId))
                }
            }
            SyncResult(true, "Restored $booksChanged books and $filesRestored files from folder")
        }.getOrElse { error ->
            SyncResult(false, error.localizedMessage ?: "Restore failed")
        }
    }

    /** Writes only the library manifest so progress changes reach the sync folder. */
    suspend fun pushManifest(preferences: UserPreferences): Boolean = withContext(Dispatchers.IO) {
        manifestMutex.withLock {
            runCatching {
                val tree = localTree(preferences) ?: return@runCatching false
                val books = bookDao.getAllBooksSnapshot()
                val attachments = attachmentDao.getAllSnapshot()
                writeLocalBytes(
                    tree,
                    listOf(MANIFEST_NAME),
                    payload(books, attachments).toString().toByteArray(Charsets.UTF_8)
                )
                true
            }.getOrDefault(false)
        }
    }

    private fun localTree(preferences: UserPreferences): DocumentFile? {
        if (preferences.localTreeUri.isBlank()) return null
        return treeFor(preferences.localTreeUri)
    }

    private fun treeFor(treeUri: String): DocumentFile? {
        return runCatching {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(treeUri)) ?: return null
            if (tree.exists()) tree else null
        }.getOrNull()
    }

    private fun openLocalOutput(root: DocumentFile, segments: List<String>): java.io.OutputStream {
        if (segments.isEmpty()) throw IllegalStateException("Invalid file path")
        var dir = root
        for (segment in segments.dropLast(1)) {
            val existing = dir.findFile(segment)
            dir = if (existing != null && existing.isDirectory) {
                existing
            } else {
                dir.createDirectory(segment) ?: throw IllegalStateException("Could not create folder $segment")
            }
        }
        val fileName = segments.last()
        val doc = dir.findFile(fileName) ?: dir.createFile("application/octet-stream", fileName)
            ?: throw IllegalStateException("Could not create file $fileName")
        return context.contentResolver.openOutputStream(doc.uri, "wt")
            ?: throw IllegalStateException("Could not open $fileName for writing")
    }

    private fun writeLocalBytes(root: DocumentFile, segments: List<String>, bytes: ByteArray) {
        openLocalOutput(root, segments).use { it.write(bytes) }
    }

    private fun copyLocalToFile(
        doc: DocumentFile,
        dest: File,
        onChunk: (Long) -> Unit = {}
    ): Boolean {
        val input = context.contentResolver.openInputStream(doc.uri) ?: return false
        input.use { src ->
            dest.parentFile?.mkdirs()
            dest.outputStream().use { dst -> copyWithProgress(src, dst, onChunk) }
        }
        return true
    }

    private fun copyWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        onChunk: (Long) -> Unit
    ) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            onChunk(read.toLong())
        }
        output.flush()
    }

    private fun findLocalFile(root: DocumentFile, segments: List<String>): DocumentFile? {
        var dir = root
        for (segment in segments.dropLast(1)) {
            dir = dir.findFile(segment)?.takeIf { it.isDirectory } ?: return null
        }
        return dir.findFile(segments.last())?.takeIf { it.isFile }
    }

    private fun readLocalBytes(doc: DocumentFile): ByteArray {
        return context.contentResolver.openInputStream(doc.uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read ${doc.name}")
    }

    private fun payload(books: List<BookEntity>, attachments: List<AttachmentEntity>): JSONObject {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val booksArray = JSONArray()
        books.forEach { booksArray.put(bookToJson(it)) }
        root.put("books", booksArray)
        val attachmentsArray = JSONArray()
        attachments.forEach { attachmentsArray.put(attachmentToJson(it)) }
        root.put("attachments", attachmentsArray)
        return root
    }

    private fun bookToJson(book: BookEntity): JSONObject = JSONObject().apply {
        put("id", book.id)
        put("title", book.title)
        put("authors", book.authors)
        put("contributors", book.contributors)
        put("isbnUid", book.isbnUid)
        put("format", book.format)
        put("readStatus", book.readStatus)
        put("dateAdded", book.dateAdded)
        put("lastDateRead", book.lastDateRead)
        put("datesRead", book.datesRead)
        put("readCount", book.readCount)
        put("moods", book.moods)
        put("pace", book.pace)
        put("characterOrPlot", book.characterOrPlot)
        put("strongCharacterDevelopment", book.strongCharacterDevelopment)
        put("loveableCharacters", book.loveableCharacters)
        put("diverseCharacters", book.diverseCharacters)
        put("flawedCharacters", book.flawedCharacters)
        if (book.starRating != null) put("starRating", book.starRating) else put("starRating", JSONObject.NULL)
        put("review", book.review)
        put("contentWarnings", book.contentWarnings)
        put("contentWarningDescription", book.contentWarningDescription)
        put("tags", book.tags)
        put("owned", book.owned)
        put("coverUrl", book.coverUrl)
        put("openLibraryKey", book.openLibraryKey)
        put("description", book.description)
        put("pageCount", book.pageCount)
        put("currentPage", book.currentPage)
        if (book.firstPublishYear != null) put("firstPublishYear", book.firstPublishYear) else put("firstPublishYear", JSONObject.NULL)
        put("series", book.series)
        put("seriesId", book.seriesId)
        if (book.seriesOrder != null) put("seriesOrder", book.seriesOrder) else put("seriesOrder", JSONObject.NULL)
        put("updatedAt", book.updatedAt)
    }

    private fun bookFromJson(obj: JSONObject): BookEntity {
        val rating = if (obj.isNull("starRating")) null else obj.optDouble("starRating").takeIf { !it.isNaN() }
        val year = if (obj.isNull("firstPublishYear")) null else obj.optInt("firstPublishYear", -1).takeIf { it >= 0 }
        val order = if (obj.isNull("seriesOrder")) null else obj.optDouble("seriesOrder").takeIf { !it.isNaN() }
        return BookEntity(
            id = obj.optLong("id", 0L),
            title = obj.optString("title", ""),
            authors = obj.optString("authors", ""),
            contributors = obj.optString("contributors", ""),
            isbnUid = obj.optString("isbnUid", ""),
            format = obj.optString("format", "print"),
            readStatus = obj.optString("readStatus", "to-read"),
            dateAdded = obj.optString("dateAdded", ""),
            lastDateRead = obj.optString("lastDateRead", ""),
            datesRead = obj.optString("datesRead", ""),
            readCount = obj.optInt("readCount", 0),
            moods = obj.optString("moods", ""),
            pace = obj.optString("pace", ""),
            characterOrPlot = obj.optString("characterOrPlot", ""),
            strongCharacterDevelopment = obj.optString("strongCharacterDevelopment", ""),
            loveableCharacters = obj.optString("loveableCharacters", ""),
            diverseCharacters = obj.optString("diverseCharacters", ""),
            flawedCharacters = obj.optString("flawedCharacters", ""),
            starRating = rating,
            review = obj.optString("review", ""),
            contentWarnings = obj.optString("contentWarnings", ""),
            contentWarningDescription = obj.optString("contentWarningDescription", ""),
            tags = obj.optString("tags", ""),
            owned = obj.optBoolean("owned", false),
            coverUrl = obj.optString("coverUrl", ""),
            openLibraryKey = obj.optString("openLibraryKey", ""),
            description = obj.optString("description", ""),
            pageCount = obj.optInt("pageCount", 0),
            currentPage = obj.optInt("currentPage", 0),
            firstPublishYear = year,
            series = obj.optString("series", ""),
            seriesId = obj.optString("seriesId", ""),
            seriesOrder = order,
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun attachmentToJson(attachment: AttachmentEntity): JSONObject = JSONObject().apply {
        put("id", attachment.id)
        put("bookId", attachment.bookId)
        put("kind", attachment.kind)
        put("displayName", attachment.displayName)
        put("relativePath", attachment.relativePath)
        put("mimeType", attachment.mimeType)
        put("positionMs", attachment.positionMs)
        put("durationMs", attachment.durationMs)
        put("epubPage", attachment.epubPage)
        put("addedAt", attachment.addedAt)
        put("progressUpdatedAt", attachment.progressUpdatedAt)
    }

    private fun attachmentFromJson(obj: JSONObject): AttachmentEntity = AttachmentEntity(
        id = obj.optLong("id", 0L),
        bookId = obj.optLong("bookId", 0L),
        kind = obj.optString("kind", "epub"),
        displayName = obj.optString("displayName", ""),
        relativePath = obj.optString("relativePath", ""),
        mimeType = obj.optString("mimeType", ""),
        positionMs = obj.optLong("positionMs", 0L),
        durationMs = obj.optLong("durationMs", 0L),
        epubPage = obj.optInt("epubPage", 0),
        addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
        progressUpdatedAt = obj.optLong("progressUpdatedAt", 0L)
    )

    companion object {
        const val MANIFEST_NAME = "folio-library.json"
    }
}
