package com.youraiapp.bridge

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class ShellResult(
    val stdout: String,
    val stderr: String = "",
    val exitCode: Int = 0,
    val isTimeout: Boolean = false
)

class DebianSocket(private val socketFile: File) {

    private var socket: Socket? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null

    companion object {
        private const val CMD_END_MARKER = "___CMD_END___"
        private const val DEFAULT_TIMEOUT_MS = 30_000L
    }

    fun connect() {
        val localSocket = java.net.Socket()
        localSocket.connect(java.net.InetSocketAddress("localhost", getPort()), 10_000)
        localSocket.soTimeout = DEFAULT_TIMEOUT_MS.toInt()
        socket = localSocket
        writer = OutputStreamWriter(localSocket.getOutputStream())
        reader = BufferedReader(InputStreamReader(localSocket.getInputStream()))
    }

    fun sendCommand(command: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult {
        val sock = socket ?: throw IllegalStateException("Socket not connected")
        val wrt = writer ?: throw IllegalStateException("Writer not initialized")
        val rdr = reader ?: throw IllegalStateException("Reader not initialized")

        sock.soTimeout = timeoutMs.toInt()

        try {
            wrt.write("$command\n")
            wrt.write("echo $CMD_END_MARKER\n")
            wrt.flush()

            val output = StringBuilder()
            val startTime = System.nanoTime()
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

                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)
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

    private fun getPort(): Int {
        val portFile = File(socketFile.parentFile, "agent.port")
        return if (portFile.exists()) {
            portFile.readText().trim().toIntOrNull() ?: 7890
        } else {
            7890
        }
    }
}
