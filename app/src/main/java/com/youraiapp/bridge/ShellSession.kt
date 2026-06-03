package com.youraiapp.bridge

import java.io.*
import java.util.concurrent.TimeUnit

class ShellSession {

    private var process: Process? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null
    private var errorReader: BufferedReader? = null

    companion object {
        private const val PROMPT_MARKER = "___SHELL_READY___"
    }

    fun start(shellPath: String = "/bin/sh") {
        val pb = ProcessBuilder(shellPath, "-i")
        pb.redirectErrorStream(false)
        process = pb.start()

        writer = OutputStreamWriter(process!!.outputStream)
        reader = BufferedReader(InputStreamReader(process!!.inputStream))
        errorReader = BufferedReader(InputStreamReader(process!!.errorStream))
    }

    fun execute(command: String, timeoutMs: Long = 30_000): ShellResult {
        val wrt = writer ?: throw IllegalStateException("Session not started")
        val rdr = reader ?: throw IllegalStateException("Session not started")

        try {
            wrt.write("$command 2>&1\n")
            wrt.write("echo EXIT_CODE=\$?\n")
            wrt.flush()

            val output = StringBuilder()
            var exitCode = 0
            var timedOut = false
            val startTime = System.nanoTime()

            while (true) {
                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime)
                if (elapsed > timeoutMs) {
                    timedOut = true
                    break
                }

                if (!process!!.isAlive) break

                if (rdr.ready()) {
                    val line = rdr.readLine() ?: break
                    if (line.startsWith("EXIT_CODE=")) {
                        exitCode = line.removePrefix("EXIT_CODE=").trim().toIntOrNull() ?: -1
                        break
                    }
                    if (output.isNotEmpty()) output.append("\n")
                    output.append(line)
                } else {
                    Thread.sleep(50)
                }
            }

            return ShellResult(
                stdout = output.toString(),
                exitCode = if (timedOut) -1 else exitCode,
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
        try { errorReader?.close() } catch (_: Exception) {}
        process?.destroy()
    }
}
