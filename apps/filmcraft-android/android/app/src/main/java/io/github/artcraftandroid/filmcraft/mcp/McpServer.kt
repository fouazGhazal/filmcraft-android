package io.github.artcraftandroid.filmcraft.mcp

import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread

/** A small HTTP server for MCP, on this phone only (127.0.0.1) and behind a secret token. */
object McpServer {
    const val PORT = 8765
    private const val LIMIT = 1_000_000

    /** Called after a command ran, so an open editor can show the change. */
    @Volatile var onCommand: (() -> Unit)? = null

    @Volatile var token: String? = null
        private set
    private var socket: ServerSocket? = null

    fun newToken(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    @Synchronized
    fun start(secret: String, protocol: McpProtocol): String {
        token?.let { return it }
        val server = ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"))
        socket = server
        token = secret
        thread(isDaemon = true, name = "mcp") {
            while (!server.isClosed) {
                runCatching { server.accept().use { serve(it, secret, protocol) } }
            }
        }
        return secret
    }

    @Synchronized
    fun stop() {
        socket?.close()
        socket = null
        token = null
    }

    private fun serve(client: Socket, secret: String, protocol: McpProtocol) {
        client.soTimeout = 10_000
        val input = BufferedInputStream(client.getInputStream())
        var headerBytes = 0
        fun line(): String {
            val s = StringBuilder()
            while (true) {
                val c = input.read()
                require(c >= 0 && ++headerBytes < 16_384)
                if (c == '\n'.code) return s.toString().trimEnd('\r')
                s.append(c.toChar())
            }
        }
        fun reply(status: String, body: String = "") {
            val bytes = body.toByteArray()
            val out = client.getOutputStream()
            out.write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(bytes)
            out.flush()
        }
        val start = line()
        val headers = HashMap<String, String>()
        while (true) {
            val h = line()
            if (h.isEmpty()) break
            headers[h.substringBefore(':').lowercase()] = h.substringAfter(':').trim()
        }
        // browsers send Origin: web pages get nothing
        val inPath = start.startsWith("POST /mcp/$secret ")
        if (headers["origin"] != null || (!inPath && headers["authorization"] != "Bearer $secret")) return reply("401 Unauthorized")
        if (!inPath && !start.startsWith("POST /mcp ")) return reply("405 Method Not Allowed")
        val length = headers["content-length"]?.toIntOrNull() ?: return reply("411 Length Required")
        if (length !in 0..LIMIT) return reply("413 Payload Too Large")
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            require(n > 0)
            read += n
        }
        val answer = protocol.handle(String(body))
        if (answer == null) reply("202 Accepted") else reply("200 OK", answer)
    }
}
