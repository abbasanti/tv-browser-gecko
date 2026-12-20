package com.tvbrowser.app

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

/**
 * Servidor HTTP mínimo que corre dentro de la app de la TV.
 * Desde el celular (en la misma wifi) se abre la dirección que muestra la TV,
 * se pega un link o una búsqueda y se manda a la TV con [onLink].
 *
 * Todas las rutas exigen el código de acceso [token] (parámetro "k") para que otra
 * persona conectada a la misma wifi no pueda mandar links a la TV.
 */
class LinkServer(
    private val token: String,
    private val onLink: (String) -> Unit
) {

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var running = false

    private val executor = Executors.newCachedThreadPool()

    var port: Int = -1
        private set

    /** Intenta abrir el puerto preferido y, si está ocupado, los 9 siguientes. */
    fun start(preferredPort: Int = 8080): Boolean {
        if (running) return true
        for (candidate in preferredPort..preferredPort + 9) {
            try {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(candidate))
                serverSocket = socket
                port = candidate
                break
            } catch (_: IOException) {
                // probar el siguiente puerto
            }
        }
        val socket = serverSocket ?: return false
        running = true
        Thread({
            while (running) {
                try {
                    val client = socket.accept()
                    executor.execute { handle(client) }
                } catch (_: IOException) {
                    // el socket se cerró al detener el servidor
                }
            }
        }, "LinkServer").start()
        return true
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
        port = -1
        executor.shutdownNow()
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 5000
                val input = BufferedInputStream(socket.getInputStream())

                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val target = parts[1]

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                    }
                }

                var body = ""
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                if (contentLength in 1..8192) {
                    val buffer = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(buffer, read, contentLength - read)
                        if (n < 0) break
                        read += n
                    }
                    body = String(buffer, 0, read, Charsets.UTF_8)
                }

                val question = target.indexOf('?')
                val path = if (question >= 0) target.substring(0, question) else target
                val params = mutableMapOf<String, String>()
                if (question >= 0) params.putAll(parseParams(target.substring(question + 1)))
                if (body.isNotEmpty()) params.putAll(parseParams(body))

                val out = socket.getOutputStream()

                if (params["k"] != token) {
                    respond(out, 403, simplePage("Código incorrecto", "Escaneá de nuevo el código QR que aparece en la TV."))
                    return
                }

                when (path) {
                    "/" -> respond(out, 200, formPage())
                    "/open" -> {
                        val url = params["url"]?.trim().orEmpty()
                        if (url.isEmpty()) {
                            respond(out, 400, simplePage("Falta el link", "Escribí o pegá un link o una búsqueda.", backLink = true))
                        } else {
                            onLink(url)
                            respond(out, 200, simplePage("Enviado a la TV ✓", "Ya debería estar abriéndose en la tele.", backLink = true))
                        }
                    }
                    else -> respond(out, 404, simplePage("No encontrado", ""))
                }
            } catch (_: Exception) {
                // conexión cortada o petición mal formada: se ignora
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (buffer.size() < 8192) {
            val b = input.read()
            if (b < 0) return if (buffer.size() == 0) null else buffer.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
        }
        return buffer.toString("UTF-8")
    }

    private fun parseParams(raw: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        raw.split("&").forEach { pair ->
            if (pair.isEmpty()) return@forEach
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val value = if (eq >= 0) pair.substring(eq + 1) else ""
            try {
                result[URLDecoder.decode(key, "UTF-8")] = URLDecoder.decode(value, "UTF-8")
            } catch (_: IllegalArgumentException) {
            }
        }
        return result
    }

    private fun respond(out: java.io.OutputStream, status: Int, html: String) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun pageShell(content: String): String = """
        <!DOCTYPE html>
        <html lang="es">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Enviar a la TV</title>
        <style>
          body { margin: 0; padding: 24px; background: #121212; color: #fff;
                 font-family: system-ui, sans-serif; }
          h1 { font-size: 22px; margin: 0 0 8px; }
          p { color: #9E9EA7; margin: 0 0 20px; }
          input[type=text] { width: 100%; box-sizing: border-box; padding: 14px; font-size: 16px;
                 border-radius: 10px; border: 1px solid #3a3a44; background: #1E1E24; color: #fff; }
          button, a.btn { display: inline-block; margin-top: 16px; padding: 14px 20px; font-size: 16px;
                 border: 0; border-radius: 10px; background: #3B82F6; color: #fff; text-decoration: none; }
        </style>
        </head>
        <body>
        $content
        </body>
        </html>
    """.trimIndent()

    private fun formPage(): String = pageShell(
        """
        <h1>Enviar a la TV</h1>
        <p>Pegá un link o escribí una búsqueda y se abre en una pestaña nueva.</p>
        <form action="/open" method="get">
          <input type="hidden" name="k" value="$token">
          <input type="text" name="url" placeholder="https://... o lo que quieras buscar"
                 autocapitalize="off" autocorrect="off" autofocus>
          <button type="submit">Enviar a la TV</button>
        </form>
        """.trimIndent()
    )

    private fun simplePage(title: String, message: String, backLink: Boolean = false): String {
        val back = if (backLink) """<a class="btn" href="/?k=$token">Enviar otro</a>""" else ""
        return pageShell("<h1>$title</h1><p>$message</p>$back")
    }

    companion object {
        /** Dirección IPv4 local de la TV (wifi o cable), o null si no hay red. */
        fun findLocalIp(): String? {
            return try {
                NetworkInterface.getNetworkInterfaces()?.toList()
                    ?.filter { it.isUp && !it.isLoopback }
                    ?.flatMap { it.inetAddresses.toList() }
                    ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                    ?.hostAddress
            } catch (_: Exception) {
                null
            }
        }
    }
}
