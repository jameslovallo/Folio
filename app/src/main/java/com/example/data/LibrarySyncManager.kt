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
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Syncs the library database (as folio-library.json) and all attached book
 * files to a local SAF folder or a WebDAV folder, using the
 * Author/Series/Title file layout from [LibraryFiles].
 */
class LibrarySyncManager(
    private val context: Context,
    private val bookDao: BookDao,
    private val attachmentDao: AttachmentDao
) {
    data class SyncResult(val success: Boolean, val message: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    suspend fun push(preferences: UserPreferences): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            when (preferences.syncMode) {
                "local" -> {
                    val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Local sync folder is not available")
                    val books = bookDao.getAllBooksSnapshot()
                    val attachments = attachmentDao.getAllSnapshot()
                    writeLocalBytes(tree, listOf(MANIFEST_NAME), payload(books, attachments).toString().toByteArray(Charsets.UTF_8))
                    var uploadedFiles = 0
                    for (attachment in attachments) {
                        val file = LibraryFiles.fileFor(context, attachment.relativePath)
                        if (!file.exists()) continue
                        file.inputStream().use { input ->
                            openLocalOutput(tree, attachment.relativePath.split('/')).use { output ->
                                input.copyTo(output)
                            }
                        }
                        uploadedFiles++
                    }
                    SyncResult(true, "Synced ${books.size} books and $uploadedFiles files to local folder")
                }
                "remote" -> {
                    if (preferences.remoteUrl.isBlank()) {
                        return@runCatching SyncResult(false, "Remote folder is not configured")
                    }
                    val books = bookDao.getAllBooksSnapshot()
                    val attachments = attachmentDao.getAllSnapshot()
                    webdavPutBytes(preferences, MANIFEST_NAME, payload(books, attachments).toString().toByteArray(Charsets.UTF_8), "application/json")
                    var uploadedFiles = 0
                    for (attachment in attachments) {
                        val file = LibraryFiles.fileFor(context, attachment.relativePath)
                        if (!file.exists()) continue
                        webdavPutFile(
                            preferences,
                            attachment.relativePath,
                            file,
                            LibraryFiles.mimeForName(attachment.displayName, attachment.kind)
                        )
                        uploadedFiles++
                    }
                    SyncResult(true, "Synced ${books.size} books and $uploadedFiles files to remote folder")
                }
                else -> SyncResult(false, "Choose a local or remote sync folder first")
            }
        }.getOrElse { error ->
            SyncResult(false, error.localizedMessage ?: "Sync failed")
        }
    }

    suspend fun pull(preferences: UserPreferences): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val raw = when (preferences.syncMode) {
                "local" -> {
                    val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Local sync folder is not available")
                    val doc = findLocalFile(tree, listOf(MANIFEST_NAME)) ?: return@runCatching SyncResult(false, "No library backup found in the local folder")
                    readLocalBytes(doc)
                }
                "remote" -> {
                    if (preferences.remoteUrl.isBlank()) {
                        return@runCatching SyncResult(false, "Remote folder is not configured")
                    }
                                                webdavGetBytes(preferences, MANIFEST_NAME)
                }
                else -> return@runCatching SyncResult(false, "Choose a local or remote sync folder first")
            }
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

            var filesRestored = 0
            val tree = if (preferences.syncMode == "local") localTree(preferences) else null
            for (i in 0 until attachmentsArray.length()) {
                val obj = attachmentsArray.optJSONObject(i) ?: continue
                val incoming = attachmentFromJson(obj)
                val mappedBookId = idMap[incoming.bookId] ?: continue
                if (incoming.relativePath.isBlank()) continue
                val restoring = LibraryFiles.fileFor(context, incoming.relativePath)
                if (!restoring.exists()) {
                    val restored = if (preferences.syncMode == "local" && tree != null) {
                        findLocalFile(tree, incoming.relativePath.split('/'))?.let { copyLocalToFile(it, restoring) } ?: false
                    } else {
                        runCatching { webdavDownloadToFile(preferences, incoming.relativePath, restoring) }.getOrDefault(false)
                    }
                    if (restored) filesRestored++
                }
                val existing = attachmentDao.findByBookAndName(mappedBookId, incoming.displayName)
                if (existing != null) {
                    attachmentDao.update(
                        existing.copy(
                            kind = incoming.kind,
                            relativePath = incoming.relativePath,
                            mimeType = incoming.mimeType,
                            positionMs = incoming.positionMs,
                            durationMs = incoming.durationMs,
                            epubPage = incoming.epubPage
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

    private fun localTree(preferences: UserPreferences): DocumentFile? {
        if (preferences.localTreeUri.isBlank()) return null
        return runCatching {
            val tree = DocumentFile.fromTreeUri(context, Uri.parse(preferences.localTreeUri)) ?: return null
            if (tree.exists() && tree.canWrite()) tree else null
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

    private fun copyLocalToFile(doc: DocumentFile, dest: File): Boolean {
        val input = context.contentResolver.openInputStream(doc.uri) ?: return false
        input.use { src ->
            dest.parentFile?.mkdirs()
            dest.outputStream().use { dst -> src.copyTo(dst) }
        }
        return true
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

    private fun authHeader(preferences: UserPreferences): String? =
        if (preferences.remoteUser.isNotBlank()) {
            Credentials.basic(preferences.remoteUser, preferences.remotePass)
        } else null

    private fun remoteUrl(preferences: UserPreferences, relativePath: String): String {
        val encoded = relativePath.split('/').filter { it.isNotBlank() }.joinToString("/") { Uri.encode(it) }
        return preferences.remoteUrl.trim().trimEnd('/') + "/" + encoded
    }

    private fun ensureRemoteDirs(preferences: UserPreferences, directory: String) {
        if (directory.isBlank()) return
        val parts = directory.split('/').filter { it.isNotBlank() }
        var current = ""
        for (part in parts) {
            current = if (current.isEmpty()) part else "$current/$part"
            val request = Request.Builder()
                .url(remoteUrl(preferences, current) + "/")
                .method("MKCOL", null)
                .apply { authHeader(preferences)?.let { header("Authorization", it) } }
                .build()
            runCatching { client.newCall(request).execute().use { /* 201 created or 405 exists */ } }
        }
    }

    private fun webdavPutBytes(preferences: UserPreferences, relativePath: String, bytes: ByteArray, mime: String) {
        ensureRemoteDirs(preferences, relativePath.substringBeforeLast('/', ""))
        val request = Request.Builder()
            .url(remoteUrl(preferences, relativePath))
            .put(bytes.toRequestBody(mime.toMediaType()))
            .apply { authHeader(preferences)?.let { header("Authorization", it) } }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Remote upload failed (${response.code}) for $relativePath")
            }
        }
    }

    private fun webdavPutFile(preferences: UserPreferences, relativePath: String, file: File, mime: String) {
        ensureRemoteDirs(preferences, relativePath.substringBeforeLast('/', ""))
        val body = object : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength(): Long = file.length()
            override fun writeTo(sink: BufferedSink) {
                file.inputStream().use { input -> sink.writeAll(input.source()) }
            }
        }
        val request = Request.Builder()
            .url(remoteUrl(preferences, relativePath))
            .put(body)
            .apply { authHeader(preferences)?.let { header("Authorization", it) } }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Remote upload failed (${response.code}) for $relativePath")
            }
        }
    }

    private fun webdavDownloadToFile(preferences: UserPreferences, relativePath: String, dest: File): Boolean {
        val request = Request.Builder()
            .url(remoteUrl(preferences, relativePath))
            .get()
            .apply { authHeader(preferences)?.let { header("Authorization", it) } }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Remote download failed (${response.code}) for $relativePath")
            }
            val body = response.body ?: return true
            dest.parentFile?.mkdirs()
            body.byteStream().use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            return true
        }
    }

    private fun webdavGetBytes(preferences: UserPreferences, relativePath: String): ByteArray {
        val request = Request.Builder()
            .url(remoteUrl(preferences, relativePath))
            .get()
            .apply { authHeader(preferences)?.let { header("Authorization", it) } }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Remote download failed (${response.code}) for $relativePath")
            }
            return response.body?.bytes() ?: ByteArray(0)
        }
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
        addedAt = obj.optLong("addedAt", System.currentTimeMillis())
    )

    companion object {
        const val MANIFEST_NAME = "folio-library.json"
    }
}
