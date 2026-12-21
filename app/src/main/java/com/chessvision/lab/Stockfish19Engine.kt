package com.chessvision.lab

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.max

internal data class Stockfish19SearchResult(
    val bestMove: String,
    val centipawns: Int?,
    val mateIn: Int?,
    val depth: Int
)

internal object Stockfish19UciParser {
    data class Info(val centipawns: Int?, val mateIn: Int?, val depth: Int)

    fun parseInfo(line: String): Info? {
        if (!line.startsWith("info ")) return null
        val depth = Regex("""\\bdepth (\\d+)\\b""").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val cp = Regex("""\\bscore cp (-?\\d+)\\b""").find(line)?.groupValues?.get(1)?.toIntOrNull()
        val mate = Regex("""\\bscore mate (-?\\d+)\\b""").find(line)?.groupValues?.get(1)?.toIntOrNull()
        if (cp == null && mate == null) return null
        return Info(cp, mate, depth)
    }
}

/**
 * Stockfish 19 UCI process runner.
 *
 * The official Android ARM64 universal executable is packaged as
 * lib/arm64-v8a/libstockfish.so and launched as a child process. The official
 * SF19 NNUE file is kept in the engine working directory.
 */
internal class Stockfish19Engine(context: Context) : Closeable {
    private val app = context.applicationContext
    private val outputLines = LinkedBlockingQueue<String>()
    @Volatile private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerThread: Thread? = null
    private var executable: File? = null

    suspend fun start() = withContext(Dispatchers.IO) { startBlocking() }

    suspend fun search(fen: String, moveTimeMs: Int): Stockfish19SearchResult =
        withContext(Dispatchers.IO) { searchBlocking(fen, moveTimeMs) }

    private fun startBlocking() {
        if (process?.isAlive == true) return
        check(Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) {
            "Esta compilación de Chess Vision V9 requiere Android ARM64."
        }

        val home = File(app.filesDir, ENGINE_DIRECTORY).apply { mkdirs() }
        check(home.isDirectory) { "No se pudo preparar el directorio del motor." }

        val command = File(home, ENGINE_FILE)
        val expectedEngineHash = app.assets.open("$ENGINE_DIRECTORY/$ENGINE_HASH_FILE")
            .bufferedReader().use { it.readText().trim() }
        check(Regex("[0-9a-f]{64}").matches(expectedEngineHash)) {
            "El hash del ejecutable de Stockfish 19 no es válido."
        }
        if (!command.isFile || sha256(command) != expectedEngineHash) {
            val tempEngine = File(home, "$ENGINE_FILE.tmp")
            app.assets.open("$ENGINE_DIRECTORY/$ENGINE_FILE").use { input ->
                tempEngine.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            }
            check(tempEngine.length() > 1024 && sha256(tempEngine) == expectedEngineHash) {
                tempEngine.delete()
                "El ejecutable de Stockfish 19 no superó la verificación SHA-256."
            }
            check(tempEngine.setExecutable(true, true) || tempEngine.canExecute()) {
                tempEngine.delete()
                "Android no permitió preparar el ejecutable de Stockfish 19."
            }
            check(tempEngine.renameTo(command)) {
                tempEngine.delete()
                "No se pudo instalar el ejecutable de Stockfish 19."
            }
        }
        check(command.canExecute() || command.setExecutable(true, true)) {
            "Android no permitió ejecutar Stockfish 19."
        }

        val network = File(home, NETWORK_FILE)
        if (!network.isFile || network.length() != NETWORK_BYTES ||
            sha256(network) != NETWORK_SHA256
        ) {
            val temp = File(home, "$NETWORK_FILE.tmp")
            app.assets.open("$ENGINE_DIRECTORY/$NETWORK_FILE").use { input ->
                temp.outputStream().use { output -> input.copyTo(output, 1024 * 1024) }
            }
            check(temp.length() == NETWORK_BYTES && sha256(temp) == NETWORK_SHA256) {
                temp.delete()
                "La red neuronal de Stockfish 19 no superó la verificación SHA-256."
            }
            check(temp.renameTo(network)) { temp.delete(); "No se pudo instalar la red neuronal." }
        }

        executable = command

        val child = ProcessBuilder(command.absolutePath)
            .directory(home)
            .redirectErrorStream(true)
            .start()
        process = child
        writer = BufferedWriter(OutputStreamWriter(child.outputStream, StandardCharsets.UTF_8))

        readerThread = Thread({
            try {
                BufferedReader(InputStreamReader(child.inputStream, StandardCharsets.UTF_8)).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        outputLines.offer(line)
                    }
                }
            } catch (_: Exception) {
                // The process state and UCI timeout provide the actionable failure.
            } finally {
                outputLines.offer(END_OF_STREAM)
            }
        }, "ChessVision-Stockfish19-stdout").apply {
            isDaemon = true
            start()
        }

        send("uci")
        val handshake = awaitToken("uciok", START_TIMEOUT_MS)
        val engineId = handshake.firstOrNull { it.startsWith("id name ") }.orEmpty()
        check(engineId.contains("Stockfish 19", ignoreCase = true)) {
            "El ejecutable cargado no se identificó como Stockfish 19: ${engineId.ifBlank { "sin identificación" }}"
        }

        send("setoption name Threads value 1")
        send("setoption name Hash value 32")
        send("setoption name MultiPV value 1")
        send("setoption name Ponder value false")
        send("setoption name UCI_LimitStrength value false")
        send("setoption name EvalFile value $NETWORK_FILE")
        send("isready")
        awaitToken("readyok", START_TIMEOUT_MS)
        send("ucinewgame")
        send("isready")
        awaitToken("readyok", START_TIMEOUT_MS)
    }

    private fun searchBlocking(fen: String, moveTimeMs: Int): Stockfish19SearchResult {
        check(process?.isAlive == true) { "Stockfish 19 no está iniciado." }
        require(fen.isNotBlank() && !fen.contains('\n') && !fen.contains('\r')) { "FEN inválido." }
        val duration = moveTimeMs.coerceIn(100, 5000)
        send("position fen $fen")
        send("go movetime $duration")

        var bestMove: String? = null
        var latestInfo: Stockfish19UciParser.Info? = null
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(duration.toLong() + SEARCH_GRACE_MS)
        while (System.nanoTime() < deadline) {
            val remaining = max(1L, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()))
            val line = outputLines.poll(remaining, TimeUnit.MILLISECONDS)
                ?: break
            if (line == END_OF_STREAM) throw IllegalStateException("Stockfish 19 cerró el proceso durante el análisis.")
            if (line.startsWith("info ")) {
                Stockfish19UciParser.parseInfo(line)?.let { parsed ->
                    if (latestInfo == null || parsed.depth >= latestInfo!!.depth) latestInfo = parsed
                }
            } else if (line.startsWith("bestmove ")) {
                bestMove = line.substringAfter("bestmove ").substringBefore(' ').trim()
                break
            }
        }

        check(!bestMove.isNullOrBlank()) {
            send("stop")
            "Stockfish 19 no devolvió una jugada dentro del tiempo de búsqueda."
        }
        val info = latestInfo
        return Stockfish19SearchResult(
            bestMove = bestMove!!,
            centipawns = info?.centipawns,
            mateIn = info?.mateIn,
            depth = info?.depth ?: 0
        )
    }

    private fun send(command: String) {
        val out = writer ?: error("Canal UCI no inicializado.")
        out.write(command)
        out.newLine()
        out.flush()
    }

    private fun awaitToken(token: String, timeoutMs: Long): List<String> {
        val seen = ArrayList<String>()
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (System.nanoTime() < deadline) {
            val remaining = max(1L, TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()))
            val line = outputLines.poll(remaining, TimeUnit.MILLISECONDS)
                ?: break
            if (line == END_OF_STREAM) throw IllegalStateException("Stockfish 19 terminó durante la inicialización.")
            seen += line
            if (line.trim() == token) return seen
        }
        throw IllegalStateException("Tiempo de espera agotado esperando $token en Stockfish 19.")
    }

    override fun close() {
        val child = process
        process = null
        try {
            writer?.apply {
                write("quit")
                newLine()
                flush()
                close()
            }
        } catch (_: Exception) {
        }
        writer = null
        if (child != null) {
            try {
                if (!child.waitFor(1500, TimeUnit.MILLISECONDS)) child.destroyForcibly()
            } catch (_: Exception) {
                child.destroyForcibly()
            }
        }
        readerThread?.interrupt()
        readerThread = null
        executable = null
        outputLines.clear()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val ENGINE_FILE = "stockfish"
        const val ENGINE_HASH_FILE = "stockfish.sha256"
        const val ENGINE_DIRECTORY = "stockfish19"
        const val NETWORK_FILE = "nn-1a298aa575a0.nnue"
        const val NETWORK_BYTES = 98_511_183L
        const val NETWORK_SHA256 = "1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2"
        const val START_TIMEOUT_MS = 30_000L
        const val SEARCH_GRACE_MS = 12_000L
        const val END_OF_STREAM = "\u0000<stockfish-eof>"
    }
}
