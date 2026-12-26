package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.AttachmentKinds
import com.example.data.model.BookEntity
import java.io.File

/**
 * Attached book files live in app storage under:
 *   library/<Author>/<Series|Standalone>/<Title>/<file>
 * The same tree is uploaded to a sync folder (local SAF folder or WebDAV).
 */
object LibraryFiles {
    fun root(context: Context): File = File(context.filesDir, "library").apply { mkdirs() }

    fun sanitize(segment: String, fallback: String): String {
        val cleaned = segment.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim('.', ' ')
            .take(80)
        return cleaned.ifBlank { fallback }
    }

    fun relativePath(book: BookEntity, fileName: String): String {
        val author = sanitize(book.primaryAuthor, "Unknown Author")
        val series = sanitize(book.series.ifBlank { "Standalone" }, "Standalone")
        val title = sanitize(book.title, "Untitled")
        val name = sanitize(fileName, "file")
        return "$author/$series/$title/$name"
    }

    fun fileFor(context: Context, relativePath: String): File = File(root(context), relativePath)

    fun displayNameFor(context: Context, uri: Uri, fallback: String): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun mimeFor(context: Context, uri: Uri, kind: String, name: String): String {
        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverMime.isNullOrBlank()) return resolverMime
        return mimeForName(name, kind)
    }

    fun mimeForName(name: String, kind: String? = null): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".epub") -> "application/epub+zip"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".m4b") || lower.endsWith(".m4a") || lower.endsWith(".aac") -> "audio/mp4"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".wav") -> "audio/wav"
            kind == AttachmentKinds.EPUB -> "application/epub+zip"
            kind == AttachmentKinds.AUDIO -> "audio/mpeg"
            else -> "application/octet-stream"
        }
    }

    fun kindFor(name: String, requestedKind: String?): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".epub") -> AttachmentKinds.EPUB
            lower.endsWith(".mp3") || lower.endsWith(".m4b") || lower.endsWith(".m4a") ||
                lower.endsWith(".aac") || lower.endsWith(".ogg") || lower.endsWith(".opus") ||
                lower.endsWith(".flac") || lower.endsWith(".wav") -> AttachmentKinds.AUDIO
            requestedKind == AttachmentKinds.AUDIO -> AttachmentKinds.AUDIO
            else -> AttachmentKinds.EPUB
        }
    }

    fun uniqueRelativePath(context: Context, book: BookEntity, fileName: String): String {
        var candidate = relativePath(book, fileName)
        if (!fileFor(context, candidate).exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 2
        while (counter < 200) {
            candidate = relativePath(book, "$base ($counter)$ext")
            if (!fileFor(context, candidate).exists()) return candidate
            counter++
        }
        return relativePath(book, "$base-${System.currentTimeMillis()}$ext")
    }

    fun isAudioName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".m4b") || lower.endsWith(".m4a") ||
            lower.endsWith(".aac") || lower.endsWith(".ogg") || lower.endsWith(".opus") ||
            lower.endsWith(".flac") || lower.endsWith(".wav")
    }

    /** Sorts file names in natural order, so track 2 comes before track 10. */
    val naturalNameOrder: Comparator<String> = Comparator { a, b -> naturalCompareNames(a, b) }

    private fun naturalCompareNames(a: String, b: String): Int {
        val aParts = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val bParts = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        val count = minOf(aParts.size, bParts.size)
        for (i in 0 until count) {
            val x = aParts[i]
            val y = bParts[i]
            val cmp = if (x[0].isDigit() && y[0].isDigit()) {
                (x.toLongOrNull() ?: 0L).compareTo(y.toLongOrNull() ?: 0L)
            } else {
                x.lowercase().compareTo(y.lowercase())
            }
            if (cmp != 0) return cmp
        }
        if (aParts.size != bParts.size) return aParts.size.compareTo(bParts.size)
        return a.compareTo(b)
    }

    /** Copies every audio file in a picked folder into the book's title folder. */
    fun importAudioFolder(
        context: Context,
        treeUri: Uri,
        book: BookEntity
    ): List<Triple<String, String, String>> {
        val tree = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return emptyList()
        val audioDocs = tree.listFiles()
            .filter { doc -> doc.isFile && (doc.name?.let { isAudioName(it) } == true) }
            .sortedWith(compareBy(naturalNameOrder) { it.name ?: "" })
        val imported = mutableListOf<Triple<String, String, String>>()
        for (doc in audioDocs) {
            val name = doc.name ?: continue
            val relPath = uniqueRelativePath(context, book, name)
            val dest = fileFor(context, relPath)
            val ok = runCatching {
                dest.parentFile?.mkdirs()
                val input = context.contentResolver.openInputStream(doc.uri) ?: return@runCatching false
                input.use { src -> dest.outputStream().use { dst -> src.copyTo(dst) } }
                true
            }.getOrDefault(false)
            if (ok) imported.add(Triple(relPath, name, AttachmentKinds.AUDIO))
        }
        return imported
    }

    /** Copies the picked document into the library folder tree. Returns (relativePath, displayName, kind). */
    fun importFromUri(
        context: Context,
        uri: Uri,
        book: BookEntity,
        requestedKind: String?
    ): Triple<String, String, String>? {
        val fallbackName = if (requestedKind == AttachmentKinds.AUDIO) "audiobook" else "book.epub"
        val displayName = displayNameFor(context, uri, fallbackName)
        val kind = kindFor(displayName, requestedKind)
        val relPath = uniqueRelativePath(context, book, displayName)
        val dest = fileFor(context, relPath)
        return runCatching {
            dest.parentFile?.mkdirs()
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            stream.use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
            Triple(relPath, displayName, kind)
        }.getOrNull()
    }
}
