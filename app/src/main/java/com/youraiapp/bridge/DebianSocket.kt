package com.youraiapp.bridge

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class ShellResult(
    val stdout: String,
    val stderr: String = "",
    val exitCode: Int = 0,
    val isTimeout: Boolean = false
)

class DebianSocket {

    private var socket: Socket? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null

    companion object {
        private const val CMD_END_MARKER = "___CMD_END___"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val DEFAULT_TIMEOUT_MS = 30_000L
    }

    fun connect(host: String = "localhost", port: Int = 7890) {
        val sock = Socket()
        sock.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        sock.soTimeout = DEFAULT_TIMEOUT_MS.toInt()
        socket = sock
        writer = OutputStreamWriter(sock.getOutputStream())
        reader = BufferedReader(InputStreamReader(sock.getInputStream()))
    }

    fun sendCommand(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult {
        val sock = socket ?: return ShellResult(
            stderr = "Socket not connected", exitCode = 1
        )
        val wrt = writer ?: return ShellResult(
            stderr = "Writer not initialized", exitCode = 1
        )
        val rdr = reader ?: return ShellResult(
            stderr = "Reader not initialized", exitCode = 1
        )

        sock.soTimeout = timeoutMs.toInt()

        try {
            wrt.write("$command\n")
            wrt.write("echo $CMD_END_MARKER\n")
            wrt.flush()

            val output = StringBuilder()
            var timedOut = false
            var line: String?

            while (true) {
                try {
                    line = rdr.readLine()
                } catch (e: SocketTimeoutException) {
                    timedOut = true
                    break
                }

                if (line == null) break
                if (line == CMD_END_MARKER) break
                if (output.isNotEmpty()) output.append("\n")
                output.append(line)

                val elapsed = TimeUnit.NANOSECONDS.toMillis(
                    System.nanoTime() - (sock.let { 0L })
                )
                if (elapsed > timeoutMs) {
                    timedOut = true
                    break
                }
            }

            return ShellResult(
                stdout = output.toString(),
                exitCode = if (timedOut) -1 else 0,
                isTimeout = timedOut
            )
        } catch (e: Exception) {
            return ShellResult(
                stdout = "",
                stderr = e.message ?: "Unknown error",
                exitCode = 1
            )
        }
    }

    fun close() {
        try { writer?.close() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
    }
}
