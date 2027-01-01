package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.AttachmentDao
import com.example.data.local.BookDao
import com.example.data.local.UserPreferences
import com.example.data.model.AttachmentEntity
import com.example.data.model.BookEntity
import com.example.data.model.ReadStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Syncs the library database (as folio-library.json), lightweight per-device
 * playback progress sidecars (folio-progress-<deviceId>.json), and attached
 * book files to a local SAF folder using the layout from [LibraryFiles].
 *
 * Writing progress to a per-device sidecar avoids cross-device write conflicts
 * and avoids rewriting the entire library manifest during playback.
 */
class LibrarySyncManager(
    private val context: Context,
    private val bookDao: BookDao,
    private val attachmentDao: AttachmentDao
) {
    data class SyncResult(val success: Boolean, val message: String)

    private data class RootEntry(
        val documentId: String,
        val name: String,
        val lastModified: Long,
        val size: Long,
        val uri: Uri
    )

    private data class ProgressEntry(
        val bookTitle: String,
        val bookAuthors: String,
        val bookIsbnUid: String,
        val displayName: String,
        val relativePath: String,
        val kind: String,
        val positionMs: Long,
        val durationMs: Long,
        val epubPage: Int,
        val progressUpdatedAt: Long
    )

    private val manifestMutex = Mutex()
    private val progressWriteMutex = Mutex()
    private val progressPullMutex = Mutex()
    private val prefs by lazy {
        context.getSharedPreferences(SYNC_META_PREFS, Context.MODE_PRIVATE)
    }

    private val deviceId: String by lazy {
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) {
            existing
        } else {
            val generated = UUID.randomUUID().toString().replace("-", "").take(10)
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            generated
        }
    }

    private val ownProgressFileName: String
        get() = "$PROGRESS_PREFIX$deviceId$PROGRESS_SUFFIX"

    // Caches keyed by treeUri to avoid slow DocumentFile.findFile() scans on every save/check.
    private var cachedTreeUri: String = ""
    private var cachedOwnProgressUri: Uri? = null
    private val cachedRemoteSignatures = mutableMapOf<String, String>()

    @Volatile
    private var lastPullCompletedAtMs: Long = 0L

    @Volatile
    private var inFlightPull: CompletableDeferred<Boolean>? = null

    private fun ensureCacheMatchesTree(treeUri: String) {
        if (cachedTreeUri != treeUri) {
            cachedTreeUri = treeUri
            cachedOwnProgressUri = null
            cachedRemoteSignatures.clear()
            lastPullCompletedAtMs = 0L
        }
    }

    suspend fun push(
        preferences: UserPreferences,
        onProgress: (Float) -> Unit = {}
    ): SyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val treeUriStr = preferences.localTreeUri
            val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Choose a local sync folder first")
            ensureCacheMatchesTree(treeUriStr)
            // Merge any newer progress from sidecars and existing manifest before writing.
            manifestMutex.withLock {
                mergeRemoteProgressLocked(treeUriStr, force = true)
                val books = bookDao.getAllBooksSnapshot()
                val attachments = attachmentDao.getAllSnapshot()
                writeLocalBytes(tree, listOf(MANIFEST_NAME), payload(books, attachments).toString().toByteArray(Charsets.UTF_8))
                writeOwnProgressFile(treeUriStr, tree, books, attachments)
            }
            val books = bookDao.getAllBooksSnapshot()
            val attachments = attachmentDao.getAllSnapshot()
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
            // After uploading, keep only Reading books' files cached internally.
            // Files in the sync folder are never deleted.
            val readingBookIds = books
                .filter { it.statusEnum == ReadStatus.CURRENTLY_READING }
                .map { it.id }
                .toSet()
            pruneNonReadingLocalCache(tree, attachments, readingBookIds)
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
            val treeUriStr = preferences.localTreeUri
            val tree = localTree(preferences) ?: return@runCatching SyncResult(false, "Choose a local sync folder first")
            ensureCacheMatchesTree(treeUriStr)
            val entries = listRootEntries(Uri.parse(treeUriStr))
            val manifestEntry = entries.firstOrNull { it.name == MANIFEST_NAME }
                ?: return@runCatching SyncResult(false, "No library backup found in the local folder")
            val raw = readUriBytes(manifestEntry.uri)
            val root = JSONObject(String(raw, Charsets.UTF_8))
            val booksArray = root.optJSONArray("books") ?: JSONArray()
            val attachmentsArray = root.optJSONArray("attachments") ?: JSONArray()

            val idMap = mutableMapOf<Long, Long>()
            val readingBookIds = mutableSetOf<Long>()
            var booksChanged = 0
            for (i in 0 until booksArray.length()) {
                val obj = booksArray.optJSONObject(i) ?: continue
                val incoming = bookFromJson(obj)
                if (incoming.title.isBlank()) continue
                val existing = findMatchingBookDb(incoming)
                val savedId = if (existing != null) {
                    bookDao.updateBook(
                        incoming.copy(
                            id = existing.id,
                            coverUrl = incoming.coverUrl.ifBlank { existing.coverUrl },
                            readerServiceName = incoming.readerServiceName.ifBlank { existing.readerServiceName },
                            readerServiceFormat = incoming.readerServiceFormat.ifBlank { existing.readerServiceFormat },
                            readerServiceUrl = incoming.readerServiceUrl.ifBlank { existing.readerServiceUrl },
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    existing.id
                } else {
                    bookDao.insertBook(incoming.copy(id = 0L))
                }
                if (incoming.id != 0L) idMap[incoming.id] = savedId
                if (incoming.statusEnum == ReadStatus.CURRENTLY_READING) {
                    readingBookIds.add(savedId)
                }
                booksChanged++
            }

            // Collect attachment rows for all books, but only download files to
            // internal storage for books currently in the Reading state.
            val toApply = mutableListOf<Pair<AttachmentEntity, Long>>()
            val pendingRestores = mutableListOf<Pair<DocumentFile, File>>()
            for (i in 0 until attachmentsArray.length()) {
                val obj = attachmentsArray.optJSONObject(i) ?: continue
                val incoming = attachmentFromJson(obj)
                val mappedBookId = idMap[incoming.bookId] ?: continue
                if (incoming.relativePath.isBlank()) continue
                toApply.add(incoming to mappedBookId)
                if (mappedBookId in readingBookIds) {
                    val restoring = LibraryFiles.fileFor(context, incoming.relativePath)
                    if (!restoring.exists()) {
                        val localDoc = findLocalFile(tree, incoming.relativePath.split('/'))
                        if (localDoc != null) pendingRestores.add(localDoc to restoring)
                    }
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
                    val takeIncomingProgress = shouldTakeIncomingProgress(
                        incoming.progressUpdatedAt,
                        incoming.positionMs,
                        incoming.epubPage,
                        existing
                    )
                    attachmentDao.update(
                        existing.copy(
                            kind = incoming.kind,
                            relativePath = incoming.relativePath,
                            mimeType = incoming.mimeType,
                            positionMs = if (takeIncomingProgress) incoming.positionMs else existing.positionMs,
                            durationMs = if (takeIncomingProgress && incoming.durationMs > 0L) incoming.durationMs else existing.durationMs,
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

            // Also merge any newer per-device progress sidecars.
            mergeRemoteProgressLocked(treeUriStr, force = true)

            // Remove internal cached copies for non-Reading books only when
            // they are safely present in the sync folder.
            val allAttachments = attachmentDao.getAllSnapshot()
            val allReadingIds = bookDao.getAllBooksSnapshot()
                .filter { it.statusEnum == ReadStatus.CURRENTLY_READING }
                .map { it.id }
                .toSet()
            pruneNonReadingLocalCache(tree, allAttachments, allReadingIds)

            SyncResult(true, "Restored $booksChanged books and $filesRestored reading files from folder")
        }.getOrElse { error ->
            SyncResult(false, error.localizedMessage ?: "Restore failed")
        }
    }

    /**
     * Syncs a single book's local cache when its reading status changes.
     */
    suspend fun syncFilesForBook(preferences: UserPreferences, bookId: Long) = withContext(Dispatchers.IO) {
        manifestMutex.withLock {
            runCatching {
                val treeUriStr = preferences.localTreeUri
                val tree = localTree(preferences) ?: return@runCatching
                ensureCacheMatchesTree(treeUriStr)
                val book = bookDao.getBookById(bookId) ?: return@runCatching
                val attachments = attachmentDao.getAllSnapshot().filter { it.bookId == bookId }
                if (attachments.isEmpty()) return@runCatching

                if (book.statusEnum == ReadStatus.CURRENTLY_READING) {
                    for (attachment in attachments) {
                        val dest = LibraryFiles.fileFor(context, attachment.relativePath)
                        if (!dest.exists()) {
                            val localDoc = findLocalFile(tree, attachment.relativePath.split('/'))
                            if (localDoc != null) copyLocalToFile(localDoc, dest)
                        }
                    }
                } else {
                    for (attachment in attachments) {
                        val localFile = LibraryFiles.fileFor(context, attachment.relativePath)
                        if (!localFile.exists()) continue
                        val existingInSync = findLocalFile(tree, attachment.relativePath.split('/'))
                        val backedUp = if (existingInSync != null) {
                            true
                        } else {
                            runCatching {
                                localFile.inputStream().use { input ->
                                    openLocalOutput(tree, attachment.relativePath.split('/')).use { output ->
                                        copyWithProgress(input, output) {}
                                    }
                                }
                                true
                            }.getOrDefault(false)
                        }
                        if (backedUp) {
                            runCatching { localFile.delete() }
                        }
                    }
                }

                mergeRemoteProgressLocked(treeUriStr, force = false)
                val books = bookDao.getAllBooksSnapshot()
                val allAttachments = attachmentDao.getAllSnapshot()
                writeLocalBytes(
                    tree,
                    listOf(MANIFEST_NAME),
                    payload(books, allAttachments).toString().toByteArray(Charsets.UTF_8)
                )
            }
        }
    }

    /** Downloads a single attachment from the sync folder into internal storage if missing. */
    suspend fun ensureAttachmentCached(
        preferences: UserPreferences,
        attachment: AttachmentEntity
    ): Boolean = withContext(Dispatchers.IO) {
        val dest = LibraryFiles.fileFor(context, attachment.relativePath)
        if (dest.exists()) return@withContext true
        val tree = localTree(preferences) ?: return@withContext false
        val localDoc = findLocalFile(tree, attachment.relativePath.split('/')) ?: return@withContext false
        runCatching { copyLocalToFile(localDoc, dest) }.getOrDefault(false)
    }

    private fun pruneNonReadingLocalCache(
        tree: DocumentFile,
        attachments: List<AttachmentEntity>,
        readingBookIds: Set<Long>
    ) {
        for (attachment in attachments) {
            if (attachment.bookId in readingBookIds) continue
            val localFile = LibraryFiles.fileFor(context, attachment.relativePath)
            if (!localFile.exists()) continue
            val backedUp = findLocalFile(tree, attachment.relativePath.split('/')) != null
            if (backedUp) {
                runCatching { localFile.delete() }
            }
        }
    }

    /**
     * Fast, conflict-free write of only this device's progress sidecar file
     * (folio-progress-<deviceId>.json). Does not scan directories after the
     * first write and never reads or rewrites folio-library.json.
     */
    suspend fun pushProgress(preferences: UserPreferences): Boolean = withContext(Dispatchers.IO) {
        val treeUriStr = preferences.localTreeUri
        if (treeUriStr.isBlank()) return@withContext false
        progressWriteMutex.withLock {
            runCatching {
                ensureCacheMatchesTree(treeUriStr)
                val tree = treeFor(treeUriStr) ?: return@runCatching false
                val books = bookDao.getAllBooksSnapshot()
                val attachments = attachmentDao.getAllSnapshot()
                writeOwnProgressFile(treeUriStr, tree, books, attachments)
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Lightweight pull that lists root files in a single DocumentsContract query,
     * skips unchanged files using lastModified+size signatures, and merges newer
     * playback/EPUB progress from other devices' sidecars and folio-library.json.
     *
     * Concurrent non-forced callers coalesce onto the in-flight read instead of
     * queueing redundant SAF calls.
     */
    suspend fun pullProgress(
        preferences: UserPreferences,
        force: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val treeUriStr = preferences.localTreeUri
        if (treeUriStr.isBlank()) return@withContext false
        ensureCacheMatchesTree(treeUriStr)

        if (!force) {
            val now = System.currentTimeMillis()
            if (now - lastPullCompletedAtMs < PULL_COOLDOWN_MS) {
                return@withContext false
            }
            inFlightPull?.let { existing ->
                return@withContext runCatching { existing.await() }.getOrDefault(false)
            }
        }

        val deferred = CompletableDeferred<Boolean>()
        val started = progressPullMutex.withLock {
            val existing = inFlightPull
            if (existing != null && !existing.isCompleted) {
                false
            } else {
                inFlightPull = deferred
                true
            }
        }
        if (!started) {
            return@withContext runCatching {
                inFlightPull?.await() ?: false
            }.getOrDefault(false)
        }

        try {
            val updated = runCatching {
                mergeRemoteProgressLocked(treeUriStr, force = force)
            }.getOrDefault(false)
            lastPullCompletedAtMs = System.currentTimeMillis()
            deferred.complete(updated)
            updated
        } catch (t: Throwable) {
            deferred.complete(false)
            false
        } finally {
            progressPullMutex.withLock {
                if (inFlightPull === deferred) {
                    inFlightPull = null
                }
            }
        }
    }

    /**
     * Merges newer progress from sidecars and existing manifest first, then writes
     * both this device's progress sidecar and folio-library.json.
     */
    suspend fun pushManifest(preferences: UserPreferences): Boolean = withContext(Dispatchers.IO) {
        val treeUriStr = preferences.localTreeUri
        if (treeUriStr.isBlank()) return@withContext false
        manifestMutex.withLock {
            runCatching {
                ensureCacheMatchesTree(treeUriStr)
                val tree = treeFor(treeUriStr) ?: return@runCatching false
                mergeRemoteProgressLocked(treeUriStr, force = false)
                val books = bookDao.getAllBooksSnapshot()
                val attachments = attachmentDao.getAllSnapshot()
                writeLocalBytes(
                    tree,
                    listOf(MANIFEST_NAME),
                    payload(books, attachments).toString().toByteArray(Charsets.UTF_8)
                )
                progressWriteMutex.withLock {
                    writeOwnProgressFile(treeUriStr, tree, books, attachments)
                }
                true
            }.getOrDefault(false)
        }
    }

    private fun writeOwnProgressFile(
        treeUriStr: String,
        tree: DocumentFile,
        books: List<BookEntity>,
        attachments: List<AttachmentEntity>
    ) {
        val bookById = books.associateBy { it.id }
        val entries = JSONArray()
        for (attachment in attachments) {
            if (attachment.progressUpdatedAt <= 0L && attachment.positionMs <= 0L && attachment.epubPage <= 0) {
                continue
            }
            val book = bookById[attachment.bookId] ?: continue
            entries.put(
                JSONObject().apply {
                    put("bookTitle", book.title)
                    put("bookAuthors", book.authors)
                    put("bookIsbnUid", book.isbnUid)
                    put("displayName", attachment.displayName)
                    put("relativePath", attachment.relativePath)
                    put("kind", attachment.kind)
                    put("positionMs", attachment.positionMs)
                    put("durationMs", attachment.durationMs)
                    put("epubPage", attachment.epubPage)
                    put("progressUpdatedAt", attachment.progressUpdatedAt)
                }
            )
        }
        val root = JSONObject().apply {
            put("version", 1)
            put("deviceId", deviceId)
            put("updatedAt", System.currentTimeMillis())
            put("entries", entries)
        }
        val bytes = root.toString().toByteArray(Charsets.UTF_8)

        val existingUri = cachedOwnProgressUri
        if (existingUri != null) {
            val wrote = runCatching {
                context.contentResolver.openOutputStream(existingUri, "wt")?.use { out ->
                    out.write(bytes)
                    out.flush()
                    true
                } ?: false
            }.getOrDefault(false)
            if (wrote) return
            cachedOwnProgressUri = null
        }

        // Cache the resolved/created URI so future saves require zero directory scans.
        val resolved = resolveOrCreateRootFile(Uri.parse(treeUriStr), tree, ownProgressFileName)
        cachedOwnProgressUri = resolved
        context.contentResolver.openOutputStream(resolved, "wt")?.use { out ->
            out.write(bytes)
            out.flush()
        } ?: throw IllegalStateException("Could not open $ownProgressFileName for writing")
    }

    private suspend fun mergeRemoteProgressLocked(treeUriStr: String, force: Boolean): Boolean {
        val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return false
        val rootEntries = listRootEntries(treeUri)
        if (rootEntries.isEmpty()) return false

        val candidateSidecars = rootEntries.filter {
            it.name.startsWith(PROGRESS_PREFIX) &&
                it.name.endsWith(PROGRESS_SUFFIX) &&
                it.name != ownProgressFileName
        }
        val manifestEntry = rootEntries.firstOrNull { it.name == MANIFEST_NAME }

        val incomingEntries = mutableListOf<ProgressEntry>()
        val pendingSignatures = mutableMapOf<String, String>()

        for (entry in candidateSidecars) {
            val sig = signatureFor(entry)
            if (!force && sig != null && cachedRemoteSignatures[entry.name] == sig) {
                continue
            }
            val parsed = readProgressSidecar(entry.uri) ?: continue
            incomingEntries.addAll(parsed)
            if (sig != null) pendingSignatures[entry.name] = sig
        }

        if (manifestEntry != null) {
            val sig = signatureFor(manifestEntry)
            if (force || sig == null || cachedRemoteSignatures[MANIFEST_NAME] != sig) {
                val parsed = readManifestProgress(manifestEntry.uri)
                if (parsed != null) {
                    incomingEntries.addAll(parsed)
                    if (sig != null) pendingSignatures[MANIFEST_NAME] = sig
                }
            }
        }

        if (incomingEntries.isEmpty()) {
            cachedRemoteSignatures.putAll(pendingSignatures)
            return false
        }

        // Build in-memory indices with just 2 Room queries total (instead of N*3 + M).
        val books = bookDao.getAllBooksSnapshot()
        val attachments = attachmentDao.getAllSnapshot()
        val bookIndex = BookIndex(books)
        val attachmentByBook = attachments.groupBy { it.bookId }

        val bestByAttachmentId = mutableMapOf<Long, ProgressEntry>()
        val currentById = attachments.associateBy { it.id }

        for (incoming in incomingEntries) {
            val book = bookIndex.find(incoming.bookIsbnUid, incoming.bookTitle, incoming.bookAuthors) ?: continue
            val candidates = attachmentByBook[book.id] ?: continue
            val existing = findMatchingAttachment(candidates, incoming.relativePath, incoming.displayName) ?: continue
            val prevBest = bestByAttachmentId[existing.id]
            val betterThanExisting = shouldTakeIncomingProgress(
                incoming.progressUpdatedAt,
                incoming.positionMs,
                incoming.epubPage,
                existing
            )
            val betterThanPrev = prevBest == null ||
                incoming.progressUpdatedAt > prevBest.progressUpdatedAt ||
                (incoming.progressUpdatedAt == prevBest.progressUpdatedAt &&
                    (incoming.positionMs > prevBest.positionMs || incoming.epubPage > prevBest.epubPage))
            if (betterThanExisting && betterThanPrev) {
                bestByAttachmentId[existing.id] = incoming
            }
        }

        var updatedAny = false
        for ((attachmentId, incoming) in bestByAttachmentId) {
            val existing = currentById[attachmentId] ?: continue
            val changed = incoming.positionMs != existing.positionMs ||
                (incoming.durationMs > 0L && incoming.durationMs != existing.durationMs) ||
                incoming.epubPage != existing.epubPage ||
                incoming.progressUpdatedAt != existing.progressUpdatedAt
            if (changed) {
                attachmentDao.update(
                    existing.copy(
                        positionMs = incoming.positionMs,
                        durationMs = if (incoming.durationMs > 0L) incoming.durationMs else existing.durationMs,
                        epubPage = incoming.epubPage,
                        progressUpdatedAt = incoming.progressUpdatedAt
                    )
                )
                updatedAny = true
            }
        }

        cachedRemoteSignatures.putAll(pendingSignatures)
        return updatedAny
    }

    private fun readProgressSidecar(uri: Uri): List<ProgressEntry>? {
        val raw = runCatching { readUriBytes(uri) }.getOrNull() ?: return null
        val root = runCatching { JSONObject(String(raw, Charsets.UTF_8)) }.getOrNull() ?: return null
        if (root.optString("deviceId", "") == deviceId) return emptyList()
        val array = root.optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<ProgressEntry>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val title = obj.optString("bookTitle", "")
            if (title.isBlank()) continue
            out.add(
                ProgressEntry(
                    bookTitle = title,
                    bookAuthors = obj.optString("bookAuthors", ""),
                    bookIsbnUid = obj.optString("bookIsbnUid", ""),
                    displayName = obj.optString("displayName", ""),
                    relativePath = obj.optString("relativePath", ""),
                    kind = obj.optString("kind", "audio"),
                    positionMs = obj.optLong("positionMs", 0L),
                    durationMs = obj.optLong("durationMs", 0L),
                    epubPage = obj.optInt("epubPage", 0),
                    progressUpdatedAt = obj.optLong("progressUpdatedAt", 0L)
                )
            )
        }
        return out
    }

    private fun readManifestProgress(uri: Uri): List<ProgressEntry>? {
        val raw = runCatching { readUriBytes(uri) }.getOrNull() ?: return null
        val root = runCatching { JSONObject(String(raw, Charsets.UTF_8)) }.getOrNull() ?: return null
        val booksArray = root.optJSONArray("books") ?: return emptyList()
        val attachmentsArray = root.optJSONArray("attachments") ?: return emptyList()

        val booksByManifestId = HashMap<Long, BookEntity>(booksArray.length())
        for (i in 0 until booksArray.length()) {
            val obj = booksArray.optJSONObject(i) ?: continue
            val incoming = bookFromJson(obj)
            if (incoming.title.isNotBlank() && incoming.id != 0L) {
                booksByManifestId[incoming.id] = incoming
            }
        }

        val out = ArrayList<ProgressEntry>(attachmentsArray.length())
        for (i in 0 until attachmentsArray.length()) {
            val obj = attachmentsArray.optJSONObject(i) ?: continue
            val att = attachmentFromJson(obj)
            if (att.progressUpdatedAt <= 0L && att.positionMs <= 0L && att.epubPage <= 0) continue
            val book = booksByManifestId[att.bookId] ?: continue
            out.add(
                ProgressEntry(
                    bookTitle = book.title,
                    bookAuthors = book.authors,
                    bookIsbnUid = book.isbnUid,
                    displayName = att.displayName,
                    relativePath = att.relativePath,
                    kind = att.kind,
                    positionMs = att.positionMs,
                    durationMs = att.durationMs,
                    epubPage = att.epubPage,
                    progressUpdatedAt = att.progressUpdatedAt
                )
            )
        }
        return out
    }

    private fun signatureFor(entry: RootEntry): String? =
        if (entry.lastModified > 0L || entry.size > 0L) "${entry.lastModified}:${entry.size}" else null

    private fun listRootEntries(treeUri: Uri): List<RootEntry> {
        return runCatching {
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_SIZE
            )
            val entries = mutableListOf<RootEntry>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
                    if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                    val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    entries.add(
                        RootEntry(
                            documentId = docId,
                            name = name,
                            lastModified = lastMod,
                            size = size,
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        )
                    )
                }
            }
            entries
        }.getOrElse { emptyList() }
    }

    private fun resolveOrCreateRootFile(treeUri: Uri, tree: DocumentFile, fileName: String): Uri {
        val existing = listRootEntries(treeUri).firstOrNull { it.name == fileName }
        if (existing != null) return existing.uri
        return tree.createFile("application/json", fileName)?.uri
            ?: tree.createFile("application/octet-stream", fileName)?.uri
            ?: throw IllegalStateException("Could not create file $fileName")
    }

    private class BookIndex(books: List<BookEntity>) {
        private val byIsbn = HashMap<String, BookEntity>()
        private val byTitleAuthor = HashMap<String, BookEntity>()
        private val byTitleUnique = HashMap<String, BookEntity?>()

        init {
            for (book in books) {
                val normIsbn = normalizeIsbn(book.isbnUid)
                if (normIsbn.isNotEmpty()) byIsbn[normIsbn] = book

                val normTitle = normalizeKey(book.title)
                val normAuthors = normalizeKey(book.authors)
                val normPrimary = normalizeKey(book.primaryAuthor)
                if (normTitle.isNotEmpty()) {
                    if (normAuthors.isNotEmpty()) byTitleAuthor["$normTitle|$normAuthors"] = book
                    if (normPrimary.isNotEmpty()) byTitleAuthor["$normTitle|$normPrimary"] = book
                    // Track title-only matches only when unambiguous (unique title in library).
                    byTitleUnique[normTitle] = if (normTitle in byTitleUnique) null else book
                }
            }
        }

        fun find(isbnUid: String, title: String, authors: String): BookEntity? {
            val normIsbn = normalizeIsbn(isbnUid)
            if (normIsbn.isNotEmpty()) {
                byIsbn[normIsbn]?.let { return it }
            }
            val normTitle = normalizeKey(title)
            if (normTitle.isEmpty()) return null
            val normAuthors = normalizeKey(authors)
            if (normAuthors.isNotEmpty()) {
                byTitleAuthor["$normTitle|$normAuthors"]?.let { return it }
                val primary = normalizeKey(authors.substringBefore(',').substringBefore(';'))
                if (primary.isNotEmpty()) {
                    byTitleAuthor["$normTitle|$primary"]?.let { return it }
                }
            }
            return byTitleUnique[normTitle]
        }
    }

    private fun findMatchingAttachment(
        candidates: List<AttachmentEntity>,
        relativePath: String,
        displayName: String
    ): AttachmentEntity? {
        if (relativePath.isNotBlank()) {
            val targetRel = relativePath.trim().lowercase(Locale.US)
            candidates.firstOrNull { it.relativePath.trim().lowercase(Locale.US) == targetRel }?.let { return it }
        }
        if (displayName.isNotBlank()) {
            val targetName = displayName.trim().lowercase(Locale.US)
            candidates.firstOrNull { it.displayName.trim().lowercase(Locale.US) == targetName }?.let { return it }
            val normTarget = normalizeKey(displayName)
            candidates.firstOrNull { normalizeKey(it.displayName) == normTarget }?.let { return it }
        }
        return null
    }

    private suspend fun findMatchingBookDb(incoming: BookEntity): BookEntity? {
        if (incoming.isbnUid.isNotBlank()) {
            bookDao.findByIsbn(incoming.isbnUid)?.let { return it }
        }
        val index = BookIndex(bookDao.getAllBooksSnapshot())
        index.find(incoming.isbnUid, incoming.title, incoming.authors)?.let { return it }
        if (incoming.id != 0L) {
            val byId = bookDao.getBookById(incoming.id)
            if (byId != null && byId.title.equals(incoming.title, ignoreCase = true)) {
                return byId
            }
        }
        return null
    }

    private fun shouldTakeIncomingProgress(
        incomingUpdatedAt: Long,
        incomingPositionMs: Long,
        incomingEpubPage: Int,
        existing: AttachmentEntity
    ): Boolean =
        when {
            incomingUpdatedAt > existing.progressUpdatedAt -> true
            incomingUpdatedAt < existing.progressUpdatedAt -> false
            incomingPositionMs > existing.positionMs -> true
            incomingEpubPage > existing.epubPage -> true
            else -> false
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

    private fun readUriBytes(uri: Uri): ByteArray {
        return context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read $uri")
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
        put("readerServiceName", book.readerServiceName)
        put("readerServiceFormat", book.readerServiceFormat)
        put("readerServiceUrl", book.readerServiceUrl)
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
            readerServiceName = obj.optString("readerServiceName", ""),
            readerServiceFormat = obj.optString("readerServiceFormat", ""),
            readerServiceUrl = obj.optString("readerServiceUrl", ""),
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
        private const val PROGRESS_PREFIX = "folio-progress-"
        private const val PROGRESS_SUFFIX = ".json"
        private const val SYNC_META_PREFS = "folio_sync_meta"
        private const val KEY_DEVICE_ID = "device_id"
        private const val PULL_COOLDOWN_MS = 2_000L

        private fun normalizeIsbn(raw: String): String =
            raw.lowercase(Locale.US).filter { it.isLetterOrDigit() }

        private fun normalizeKey(raw: String): String =
            raw.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
    }
}
