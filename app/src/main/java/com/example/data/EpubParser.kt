package com.example.data

import android.net.Uri
import android.util.Xml
import androidx.core.text.HtmlCompat
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.zip.ZipFile

/**
 * Lightweight EPUB reader: reads the OPF spine, strips XHTML into plain text
 * and splits it into readable pages.
 */
object EpubParser {
    private const val MAX_PAGE_CHARS = 1100

    fun parse(file: File): List<String> {
        return runCatching {
            ZipFile(file).use { zip ->
                val opfPath = findOpfPath(zip) ?: return@use emptyList()
                val opfXml = readEntry(zip, opfPath) ?: return@use emptyList()
                val baseDir = opfPath.substringBeforeLast('/', "")
                val manifest = mutableMapOf<String, String>()
                val spine = mutableListOf<String>()
                parseOpf(opfXml, manifest, spine)

                val pages = mutableListOf<String>()
                val docs = spine.mapNotNull { manifest[it] }
                    .map { resolvePath(baseDir, it) }
                    .filter { zip.getEntry(it) != null }
                for (doc in docs) {
                    val html = readEntry(zip, doc) ?: continue
                    val text = htmlToText(html)
                    if (text.isNotBlank()) pages.addAll(paginate(text))
                }
                if (pages.isNotEmpty()) return@use pages

                // Fallback: read every HTML/XHTML entry in archive order
                val fallbackPages = mutableListOf<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val lower = entry.name.lowercase()
                    if (!entry.isDirectory && (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))) {
                        val html = readEntry(zip, entry.name) ?: continue
                        fallbackPages.addAll(paginate(htmlToText(html)))
                    }
                }
                fallbackPages
            }
        }.getOrElse { emptyList() }
    }

    private fun findOpfPath(zip: ZipFile): String? {
        val xml = readEntry(zip, "META-INF/container.xml") ?: return null
        return runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(xml.reader())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name.substringAfter(':') == "rootfile") {
                    val path = parser.getAttributeValue(null, "full-path")
                    if (!path.isNullOrBlank()) return@runCatching path
                }
                event = parser.next()
            }
            null
        }.getOrNull()
    }

    private fun parseOpf(xml: String, manifest: MutableMap<String, String>, spine: MutableList<String>) {
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(xml.reader())
            var event = parser.eventType
            var inManifest = false
            var inSpine = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.substringAfter(':')) {
                            "manifest" -> inManifest = true
                            "spine" -> inSpine = true
                            "item" -> if (inManifest) {
                                val id = parser.getAttributeValue(null, "id")
                                val href = parser.getAttributeValue(null, "href")
                                if (!id.isNullOrBlank() && !href.isNullOrBlank()) manifest[id] = href
                            }
                            "itemref" -> if (inSpine) {
                                val idref = parser.getAttributeValue(null, "idref")
                                if (!idref.isNullOrBlank()) spine.add(idref)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                        "manifest" -> inManifest = false
                        "spine" -> inSpine = false
                    }
                }
                event = parser.next()
            }
        }
    }

    private fun readEntry(zip: ZipFile, path: String): String? {
        val clean = path.removePrefix("/")
        val entry = zip.getEntry(clean) ?: zip.getEntry(path) ?: return null
        return runCatching {
            zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private fun resolvePath(baseDir: String, href: String): String {
        val withoutFragment = href.substringBefore('#').substringBefore('?')
        val decoded = runCatching { Uri.decode(withoutFragment) }.getOrDefault(withoutFragment)
        val parts = (if (baseDir.isBlank()) decoded else "$baseDir/$decoded").split('/')
        val stack = ArrayDeque<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun htmlToText(html: String): String {
        val stripped = html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        val text = runCatching {
            HtmlCompat.fromHtml(stripped, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
        }.getOrElse { stripped.replace(Regex("<[^>]+>"), " ") }
        val lines = text.lines()
            .map { it.replace('\u00A0', ' ').trim() }
            .filter { it.isNotEmpty() }
        return lines.joinToString("\n\n")
    }

    private fun paginate(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val chunks = text.split(Regex("\\n\\s*\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap { para ->
                if (para.length <= MAX_PAGE_CHARS) {
                    listOf(para)
                } else {
                    para.split(Regex("(?<=[.!?])\\s+")).flatMap { sentence -> chunkLong(sentence, MAX_PAGE_CHARS) }
                }
            }

        val pages = mutableListOf<String>()
        val current = StringBuilder()
        for (chunk in chunks) {
            if (chunk.isBlank()) continue
            if (current.isNotEmpty() && current.length + chunk.length + 2 > MAX_PAGE_CHARS) {
                pages.add(current.toString().trim())
                current.clear()
            }
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(chunk.trim())
        }
        if (current.isNotBlank()) pages.add(current.toString().trim())
        return pages
    }

    private fun chunkLong(sentence: String, max: Int): List<String> {
        if (sentence.length <= max) return listOf(sentence)
        val result = mutableListOf<String>()
        var start = 0
        while (start < sentence.length) {
            var end = (start + max).coerceAtMost(sentence.length)
            if (end < sentence.length) {
                val space = sentence.lastIndexOf(' ', end)
                if (space > start + max / 2) end = space
            }
            val piece = sentence.substring(start, end).trim()
            if (piece.isNotEmpty()) result.add(piece)
            start = if (end <= start) start + max else end
        }
        return result
    }
}
