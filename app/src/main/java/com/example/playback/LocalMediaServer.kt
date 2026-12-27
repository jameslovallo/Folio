package com.example.playback

import com.example.data.LibraryFiles
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Small HTTP server on the local network. A Cast device cannot read app files,
 * so the app serves its audio files over HTTP to the Cast device. It supports
 * Range requests so the receiver can seek.
 */
object LocalMediaServer {
    private val files = ConcurrentHashMap<Long, File>()
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var port: Int = 0

    /** Remembers the file for an attachment and makes sure the server runs. */
    fun register(id: Long, file: File) {
        files[id] = file
        ensureStarted()
    }

    /**
     * Returns a URL that a Cast device on the same network can open, or null
     * when no local network address is available.
     */
    fun castUrl(id: Long): String? {
        val file = files[id] ?: return null
        if (!file.exists()) return null
        ensureStarted()
        val currentPort = port
        if (currentPort <= 0) return null
        val host = findLanAddress() ?: return null
        return "http://$host:$currentPort/audio/$id"
    }

    @Synchronized
    private fun ensureStarted() {
        if (serverSocket?.isClosed == false) return
        val socket = runCatching {
            ServerSocket(0, 32, InetAddress.getByName("0.0.0.0"))
        }.getOrNull() ?: return
        serverSocket = socket
        port = socket.localPort
        Thread({
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                executor.execute { runCatching { handle(client) } }
            }
        }, "folio-media-server").apply { isDaemon = true }.start()
    }

    private fun findLanAddress(): String? {
        val candidates = mutableListOf<Pair<String, String>>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces() }.getOrNull() ?: return null
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
            val name = iface.name.lowercase()
            for (addr in iface.inetAddresses) {
                if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                val text = addr.hostAddress ?: continue
                candidates.add(name to text)
            }
        }
        val preferred = candidates.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("eth")
        }
        val nonCellular = candidates.firstOrNull { (name, _) ->
            val n = name.lowercase()
            !n.startsWith("rmnet") && !n.startsWith("ccmni") && !n.startsWith("pdp") && !n.startsWith("tun")
        }
        return (preferred ?: nonCellular)?.second
    }

    private fun handle(client: Socket) {
        client.soTimeout = 15_000
        val input = BufferedInputStream(client.getInputStream())
        val output = BufferedOutputStream(client.getOutputStream())
        try {
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase() ?: return
            val path = parts.getOrNull(1)?.substringBefore('?') ?: return

            var rangeHeader: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                if (line.lowercase().startsWith("range:")) {
                    rangeHeader = line.substringAfter(":").trim()
                }
            }

            val id = path.removePrefix("/audio/").toLongOrNull()
            val file = id?.let { files[it] }
            if (file == null || !file.exists()) {
                output.write(
                    "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        .toByteArray()
                )
                output.flush()
                return
            }

            val total = file.length()
            val mime = LibraryFiles.mimeForName(file.name)
            var start = 0L
            var end = total - 1
            var partial = false
            val range = rangeHeader
            if (range != null && range.startsWith("bytes=")) {
                partial = true
                val spec = range.removePrefix("bytes=").substringBefore(",").trim()
                val from = spec.substringBefore("-").toLongOrNull()
                val to = spec.substringAfter("-", "").toLongOrNull()
                if (from != null) {
                    start = from
                    end = if (to != null) minOf(to, total - 1) else total - 1
                } else if (to != null) {
                    start = maxOf(0L, total - to)
                    end = total - 1
                }
                if (total <= 0L || start < 0L || start >= total || end < start) {
                    output.write(
                        ("HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$total\r\n" +
                            "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray()
                    )
                    output.flush()
                    return
                }
            }
            val length = if (total <= 0L) 0L else end - start + 1
            val headers = buildString {
                append("HTTP/1.1 ")
                append(if (partial) "206 Partial Content" else "200 OK")
                append("\r\n")
                append("Content-Type: ").append(mime).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: ").append(length).append("\r\n")
                if (partial) {
                    append("Content-Range: bytes ")
                        .append(start).append("-").append(end)
                        .append("/").append(total).append("\r\n")
                }
                append("Connection: close\r\n\r\n")
            }
            output.write(headers.toByteArray())
            if (method != "HEAD" && length > 0L) {
                RandomAccessFile(file, "r").use { raf ->
                    raf.seek(start)
                    val buffer = ByteArray(64 * 1024)
                    var remaining = length
                    while (remaining > 0L) {
                        val read = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        remaining -= read
                    }
                }
            }
            output.flush()
        } finally {
            runCatching { output.close() }
            runCatching { client.close() }
        }
    }

    private fun readLine(input: InputStream): String? {
        val builder = StringBuilder()
        while (true) {
            val value = input.read()
            if (value == -1) return if (builder.isEmpty()) null else builder.toString()
            if (value == '\n'.code) return builder.toString().trimEnd('\r')
            if (builder.length > 8192) return null
            builder.append(value.toChar())
        }
    }
}
