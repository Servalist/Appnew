package com.example.data.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

class InstantWebShareServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    private var latestHtml: String = "<html><body><h3>No game compiled yet</h3></body></html>"

    var port: Int = 0
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    fun updateHtml(html: String) {
        latestHtml = html
    }

    fun start(initialHtml: String): String {
        latestHtml = initialHtml
        if (isRunning) return currentLanUrl()

        val socket = runCatching { ServerSocket(8765) }
            .getOrElse { ServerSocket(0) }
        serverSocket = socket
        port = socket.localPort

        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client) }
                } catch (_: Exception) {
                    break
                }
            }
        }
        return currentLanUrl()
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        port = 0
    }

    fun currentLanUrl(): String {
        val ip = detectLocalIpv4() ?: "127.0.0.1"
        return "http://$ip:$port/"
    }

    fun currentLocalhostUrl(): String = "http://127.0.0.1:$port/"

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 4000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            // Drain HTTP request header lines
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            val bodyBytes = latestHtml.toByteArray(Charsets.UTF_8)
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/html; charset=utf-8\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
                append("Cache-Control: no-store\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = sock.getOutputStream()
            out.write(headers.toByteArray(Charsets.US_ASCII))
            out.write(bodyBytes)
            out.flush()
        }
    }

    private fun detectLocalIpv4(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
