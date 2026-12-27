package dev.davide.explorer.net

import dev.davide.explorer.data.FileOps
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * A tiny HTTP/1.1 server so a laptop on the same Wi-Fi can browse, download from
 * and upload to the phone. Written on raw sockets rather than pulling in a
 * dependency — it only needs four routes.
 *
 * Every URL is prefixed with a random per-session [token]. Anything without it
 * gets a 403, so simply being on the same network is not enough to read the
 * phone's storage.
 */
class WebServer(
    private val rootDir: File,
    val port: Int = 8080,
) {
    val token: String = buildString { repeat(8) { append(Random.nextInt(16).toString(16)) } }

    private var serverSocket: ServerSocket? = null
    private val workers = Executors.newCachedThreadPool()
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        val socket = ServerSocket(port)
        serverSocket = socket
        workers.execute {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    break // socket closed by stop()
                }
                workers.execute { runCatching { handle(client) }; runCatching { client.close() } }
            }
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        workers.shutdownNow()
    }

    // ---- request handling ---------------------------------------------------

    private fun handle(client: Socket) {
        val input = client.getInputStream().buffered()
        val output = BufferedOutputStream(client.getOutputStream())

        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(' ')
        if (parts.size < 2) return
        val method = parts[0]
        val target = parts[1]

        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.take(colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }

        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "")

        // Token gate: every real route lives under /<token>/.
        if (!path.startsWith("/$token")) {
            respondText(output, 403, "Forbidden", "Missing or invalid access token.")
            return
        }
        val route = path.removePrefix("/$token").ifEmpty { "/" }
        val params = parseQuery(query)

        when {
            method == "GET" && (route == "/" || route == "/list") ->
                respondListing(output, resolve(params["path"]))

            method == "GET" && route == "/dl" ->
                respondFile(output, resolve(params["path"]))

            method == "POST" && route == "/up" ->
                respondUpload(output, input, headers, resolve(params["path"]))

            else -> respondText(output, 404, "Not Found", "No such page.")
        }
    }

    /** Confines every request to [rootDir]; ".." can never climb out. */
    private fun resolve(raw: String?): File {
        val candidate = if (raw.isNullOrEmpty()) rootDir else File(rootDir, raw)
        val root = rootDir.canonicalPath
        val resolved = try { candidate.canonicalPath } catch (e: Exception) { return rootDir }
        return if (resolved == root || resolved.startsWith("$root/")) File(resolved) else rootDir
    }

    private fun relative(file: File): String =
        file.absolutePath.removePrefix(rootDir.absolutePath).trimStart('/')

    // ---- responses ----------------------------------------------------------

    private fun respondListing(output: OutputStream, dir: File) {
        if (!dir.isDirectory) {
            respondText(output, 404, "Not Found", "That folder is gone.")
            return
        }
        val children = (dir.listFiles() ?: emptyArray())
            .filterNot { it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }
                .thenBy { it.name.lowercase() })

        val html = buildString {
            append(pageHeader(dir))
            append("<table>")
            if (relative(dir).isNotEmpty()) {
                val parent = relative(dir.parentFile ?: rootDir)
                append("<tr><td class=\"i\">&#8617;</td><td colspan=\"2\">")
                append("<a href=\"${link("/list", parent)}\">.. parent folder</a></td></tr>")
            }
            children.forEach { child ->
                val rel = relative(child)
                if (child.isDirectory) {
                    append("<tr><td class=\"i dir\">&#9679;</td><td>")
                    append("<a href=\"${link("/list", rel)}\">${escape(child.name)}</a>")
                    append("</td><td class=\"s\">folder</td></tr>")
                } else {
                    append("<tr><td class=\"i file\">&#9679;</td><td>")
                    append("<a href=\"${link("/dl", rel)}\">${escape(child.name)}</a>")
                    append("</td><td class=\"s\">${FileOps.formatSize(child.length())}</td></tr>")
                }
            }
            append("</table>")
            append(uploadForm(relative(dir)))
            append("</div></body>")
        }
        respondText(output, 200, "OK", html, "text/html; charset=utf-8")
    }

    private fun respondFile(output: OutputStream, file: File) {
        if (!file.isFile) {
            respondText(output, 404, "Not Found", "That file is gone.")
            return
        }
        writeStatus(output, 200, "OK")
        writeHeader(output, "Content-Type", "application/octet-stream")
        writeHeader(output, "Content-Length", file.length().toString())
        writeHeader(
            output,
            "Content-Disposition",
            "attachment; filename=\"${file.name.replace("\"", "")}\"",
        )
        writeHeader(output, "Connection", "close")
        output.write("\r\n".toByteArray())
        file.inputStream().use { it.copyTo(output) }
        output.flush()
    }

    /**
     * Buffers the body to a temp file and then locates the multipart boundaries by
     * byte search. Slower than a streaming state machine, but far easier to get
     * right, and a LAN transfer is disk-bound anyway.
     */
    private fun respondUpload(
        output: OutputStream,
        input: InputStream,
        headers: Map<String, String>,
        destDir: File,
    ) {
        val contentType = headers["content-type"].orEmpty()
        val boundary = contentType.substringAfter("boundary=", "").trim('"')
        val length = headers["content-length"]?.toLongOrNull() ?: 0L
        if (boundary.isEmpty() || length <= 0) {
            respondText(output, 400, "Bad Request", "Malformed upload.")
            return
        }

        val temp = File.createTempFile("upload", null)
        try {
            temp.outputStream().use { sink ->
                val buffer = ByteArray(64 * 1024)
                var remaining = length
                while (remaining > 0) {
                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (read <= 0) break
                    sink.write(buffer, 0, read)
                    remaining -= read
                }
            }
            val body = temp.readBytes()
            val delimiter = "--$boundary".toByteArray()
            val headerEnd = "\r\n\r\n".toByteArray()

            var saved = 0
            var cursor = indexOf(body, delimiter, 0)
            while (cursor >= 0) {
                val partStart = cursor + delimiter.size
                val next = indexOf(body, delimiter, partStart)
                if (next < 0) break

                val headEnd = indexOf(body, headerEnd, partStart)
                if (headEnd in 0 until next) {
                    val partHeaders = String(body, partStart, headEnd - partStart)
                    val filename = Regex("filename=\"([^\"]*)\"")
                        .find(partHeaders)?.groupValues?.get(1).orEmpty()
                    if (filename.isNotEmpty()) {
                        val dataStart = headEnd + headerEnd.size
                        val dataEnd = next - 2 // trailing CRLF before the delimiter
                        if (dataEnd > dataStart) {
                            val safeName = File(filename).name // strip any client-side path
                            val target = FileOps.uniqueTarget(destDir, safeName)
                            target.outputStream().use { it.write(body, dataStart, dataEnd - dataStart) }
                            saved++
                        }
                    }
                }
                cursor = next
            }
            if (saved > 0) respondListing(output, destDir)
            else respondText(output, 400, "Bad Request", "No file found in that upload.")
        } catch (e: Exception) {
            respondText(output, 500, "Server Error", escape(e.message ?: "Upload failed"))
        } finally {
            temp.delete()
        }
    }

    // ---- plumbing -----------------------------------------------------------

    private fun respondText(
        output: OutputStream,
        code: Int,
        reason: String,
        body: String,
        contentType: String = "text/html; charset=utf-8",
    ) {
        val bytes = (if (contentType.startsWith("text/html") && !body.startsWith("<"))
            "${pageHeader(null)}<p>$body</p></div></body>" else body).toByteArray()
        writeStatus(output, code, reason)
        writeHeader(output, "Content-Type", contentType)
        writeHeader(output, "Content-Length", bytes.size.toString())
        writeHeader(output, "Connection", "close")
        output.write("\r\n".toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun writeStatus(output: OutputStream, code: Int, reason: String) {
        output.write("HTTP/1.1 $code $reason\r\n".toByteArray())
    }

    private fun writeHeader(output: OutputStream, name: String, value: String) {
        output.write("$name: $value\r\n".toByteArray())
    }

    private fun readLine(input: InputStream): String? {
        val builder = StringBuilder()
        while (true) {
            val byte = input.read()
            if (byte == -1) return if (builder.isEmpty()) null else builder.toString()
            if (byte == '\n'.code) return builder.toString().removeSuffix("\r")
            builder.append(byte.toChar())
        }
    }

    private fun parseQuery(query: String): Map<String, String> = query
        .split('&')
        .filter { it.contains('=') }
        .associate {
            val key = it.substringBefore('=')
            val value = URLDecoder.decode(it.substringAfter('='), "UTF-8")
            key to value
        }

    private fun link(route: String, path: String): String =
        "/$token$route?path=${URLEncoder.encode(path, "UTF-8")}"

    private fun escape(text: String): String = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int): Int {
        outer@ for (i in from..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }

    private fun pageHeader(dir: File?): String {
        val where = if (dir == null) "" else "/" + relative(dir)
        return """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Explorer</title><style>
            *{box-sizing:border-box}
            body{margin:0;background:#0f1216;color:#e6e9ef;
                 font:15px/1.5 -apple-system,Segoe UI,Roboto,sans-serif}
            .w{max-width:920px;margin:0 auto;padding:28px 20px 60px}
            h1{font-size:20px;margin:0 0 2px}
            .p{color:#8b97a8;font-size:13px;margin:0 0 22px;word-break:break-all}
            table{width:100%;border-collapse:collapse}
            td{padding:11px 8px;border-bottom:1px solid #1e242c}
            td.i{width:18px;font-size:11px}
            .dir{color:#f6bf4f}.file{color:#4c8dff}
            td.s{text-align:right;color:#8b97a8;font-size:13px;white-space:nowrap}
            a{color:#e6e9ef;text-decoration:none}
            a:hover{color:#4c8dff;text-decoration:underline}
            form{margin-top:26px;padding:18px;border:1px dashed #2b333d;border-radius:12px}
            button{background:#4c8dff;color:#fff;border:0;border-radius:8px;
                   padding:9px 18px;font-size:14px;cursor:pointer;margin-left:8px}
            </style></head><body><div class="w">
            <h1>Explorer</h1><p class="p">$where</p>
        """.trimIndent()
    }

    private fun uploadForm(path: String): String = """
        <form method="post" enctype="multipart/form-data"
              action="${link("/up", path)}">
          <input type="file" name="f" multiple>
          <button type="submit">Upload here</button>
        </form>
    """.trimIndent()

    companion object {
        /**
         * The phone's LAN address, or null when it is on neither Wi-Fi nor a hotspot.
         *
         * Cellular interfaces also carry a site-local 10.x address on many carriers,
         * and nothing on the local network can reach that one — so rank by interface
         * name rather than taking the first site-local hit.
         */
        fun localAddress(): String? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { iface ->
                    iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .filter { it.isSiteLocalAddress }
                        .mapNotNull { address -> address.hostAddress?.let { iface.name to it } }
                }
                .minByOrNull { rankInterface(it.first) }
                ?.takeIf { rankInterface(it.first) < CELLULAR_RANK }
                ?.second
        } catch (e: Exception) {
            null
        }

        private const val CELLULAR_RANK = 9

        private fun rankInterface(name: String): Int = when {
            name.startsWith("wlan") -> 0   // joined a Wi-Fi network
            name.startsWith("ap") -> 1     // this phone is the hotspot
            name.startsWith("eth") -> 2    // USB/Ethernet adapter
            name.startsWith("rmnet") || name.startsWith("ccmni") -> CELLULAR_RANK
            else -> 5
        }
    }
}
