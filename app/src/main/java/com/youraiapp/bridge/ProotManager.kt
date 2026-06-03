package com.youraiapp.bridge

import android.content.Context
import android.system.Os
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

data class ProotStatus(
    val isRunning: Boolean = false,
    val pid: Int = -1,
    val message: String = ""
)

class ProotManager(private val context: Context) {

    private var process: Process? = null
    private var socket: DebianSocket? = null
    private var idleJob: Job? = null
    private var monitorJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _status = MutableStateFlow(ProotStatus())
    val status: StateFlow<ProotStatus> = _status.asStateFlow()

    companion object {
        private const val ROOTFS_DIR = "debian"
        private const val SOCKET_NAME = "agent.sock"
        private const val PROOT_BINARY = "libproot.so"
        private const val MAX_IDLE_MINUTES = 5L
    }

    private val rootfsDir: File get() = context.filesDir.resolve(ROOTFS_DIR)
    private val socketFile: File get() = context.filesDir.resolve(SOCKET_NAME)

    suspend fun start() {
        withContext(Dispatchers.IO) {
            if (process?.isAlive == true) return@withContext

            ensureRootfsExtracted()
            val prootBinary = extractProotBinary()

            socketFile.delete()

            val debianDir = rootfsDir.absolutePath
            val cmd = listOfNotNull(
                prootBinary.absolutePath,
                "-r", debianDir,
                "-b", "/system",
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", context.filesDir.absolutePath + "/host:/host",
                "-w", "/root",
                "/bin/sh", "-c",
                buildDaemonCommand()
            )

            val pb = ProcessBuilder(cmd)
                .directory(rootfsDir)
                .redirectErrorStream(true)

            val env = pb.environment()
            env["HOME"] = "/root"
            env["TERM"] = "xterm-256color"
            env["PATH"] = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"

            process = pb.start()

            val pid = getPid(process!!)
            _status.value = ProotStatus(isRunning = true, pid = pid, message = "Debian environment started")

            socket = DebianSocket(socketFile)
            socket!!.connect()

            startMonitor()
            resetIdleTimer()
        }
    }

    suspend fun executeCommand(command: String, timeoutMs: Long = 30_000): ShellResult {
        ensureRunning()
        resetIdleTimer()
        return socket!!.sendCommand(command, timeoutMs)
    }

    suspend fun stop() {
        idleJob?.cancel()
        monitorJob?.cancel()
        socket?.close()
        process?.destroy()
        process?.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
        process?.destroyForcibly()
        _status.value = ProotStatus(isRunning = false, message = "Stopped")
    }

    private fun ensureRunning() {
        if (process?.isAlive != true) {
            throw IllegalStateException("Debian environment is not running. Call start() first.")
        }
    }

    private fun resetIdleTimer() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(MAX_IDLE_MINUTES * 60_000)
            if (_status.value.isRunning) {
                stop()
                _status.value = ProotStatus(message = "Idle timeout - environment shut down")
            }
        }
    }

    private fun startMonitor() {
        monitorJob = scope.launch {
            process?.let { proc ->
                val reader = proc.inputStream.bufferedReader()
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isNotEmpty()) {
                        _status.value = _status.value.copy(message = line)
                    }
                }
                _status.value = ProotStatus(isRunning = false, message = "Process exited")
            }
        }
    }

    private fun ensureRootfsExtracted() {
        if (rootfsDir.exists() && rootfsDir.listFiles()?.isNotEmpty() == true) return

        rootfsDir.mkdirs()

        context.assets.open("debian_rootfs.tar.gz").use { input ->
            GZIPInputStream(input).use { gzip ->
                val tarFile = File(context.cacheDir, "debian_rootfs.tar")
                FileOutputStream(tarFile).use { output ->
                    gzip.copyTo(output)
                }
                extractTar(tarFile, rootfsDir)
                tarFile.delete()
            }
        }
    }

    private fun extractTar(tarFile: File, destDir: File) {
        val pb = ProcessBuilder(
            "tar", "xf", tarFile.absolutePath, "-C", destDir.absolutePath
        )
        pb.redirectErrorStream(true)
        val proc = pb.start()
        proc.waitFor()
        if (proc.exitValue() != 0) {
            throw RuntimeException("Failed to extract rootfs: exit code ${proc.exitValue()}")
        }
    }

    private fun extractProotBinary(): File {
        val abi = getAbi()
        val dest = File(context.filesDir, PROOT_BINARY)
        if (dest.exists()) return dest

        context.assets.open("proot_$abi").use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
        dest.setExecutable(true)
        return dest
    }

    private fun buildDaemonCommand(): String {
        return """
            |if ! command -v socat >/dev/null 2>&1; then
            |  echo 'socat not found, using direct shell'
            |  while true; do
            |    read -r cmd
            |    eval "$cmd" 2>&1
            |    echo "___CMD_END___"
            |  done
            |else
            |  socat UNIX-LISTEN:$SOCKET_NAME,fork EXEC:/bin/sh,pty,stderr
            |fi
        """.trimMargin()
    }

    private fun getAbi(): String {
        val osArch = System.getProperty("os.arch") ?: "arm64"
        return when {
            osArch.contains("aarch64") || osArch.contains("arm64") -> "aarch64"
            osArch.contains("x86_64") || osArch.contains("amd64") -> "x86_64"
            osArch.contains("arm") -> "arm"
            else -> "aarch64"
        }
    }

    private fun getPid(process: Process): Int {
        return try {
            val pidField = process::class.java.getDeclaredField("pid")
            pidField.isAccessible = true
            pidField.getInt(process)
        } catch (e: Exception) {
            -1
        }
    }
}
