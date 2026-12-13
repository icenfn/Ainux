package com.ainux.terminal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicLong

enum class CommandState { PENDING, RUNNING, DONE, FAILED }

data class QueuedCommand(
    val id: Long,
    val command: String,
    val state: CommandState = CommandState.PENDING,
    val exitCode: Int? = null
)

/**
 * A single long running shell process (one Linux instance) driven through a pseudo terminal.
 *
 * The child is started by `ainux_pty.c` with `forkpty`, so it has a real tty: interactive programs,
 * line editing, Ctrl+C and job control all behave normally. When the native library is unavailable
 * (JVM tests, an ABI without a bundled proot) the session falls back to plain pipes.
 *
 * Commands submitted in input-box mode are queued and executed strictly in order: while command
 * `a` is still running, `b` and `c` can already be appended to the queue. Every queued command is
 * written as one line together with a completion marker, so a program that takes over the terminal
 * (vim, top, ...) never receives the marker as input. The marker line and its echo are filtered
 * out of the output.
 *
 * Raw mode writes straight to the pty, which is what interactive programs need; the session also
 * switches to raw behaviour automatically while the alternate screen buffer is active.
 */
class TerminalSession(
    val instanceId: Long,
    val title: String,
    private val command: List<String>,
    private val env: Map<String, String>,
    private val workDir: File,
    private val scope: CoroutineScope,
    private val rows: Int = 40,
    private val columns: Int = 100,
    private val onCommandFinished: (String, Int, Long) -> Unit = { _, _, _ -> }
) {

    private val marker = "__AINUX_DONE__"
    private val ids = AtomicLong(1)
    private val pending = Channel<QueuedCommand>(Channel.UNLIMITED)
    private val cancelled = java.util.Collections.synchronizedSet(mutableSetOf<Long>())
    private val held = StringBuilder()

    val emulator = TerminalEmulator(columns = columns, screenRows = rows)

    private val _lines = MutableStateFlow<List<TerminalLine>>(emptyList())
    val lines: StateFlow<List<TerminalLine>> = _lines.asStateFlow()

    private val _queue = MutableStateFlow<List<QueuedCommand>>(emptyList())
    val queue: StateFlow<List<QueuedCommand>> = _queue.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _rawMode = MutableStateFlow(false)
    val rawMode: StateFlow<Boolean> = _rawMode.asStateFlow()

    /** True while keystrokes must go straight to the program (raw mode or alternate screen). */
    val interactive: StateFlow<Boolean> = combine(_rawMode, emulator.altScreen) { raw, alt -> raw || alt }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var backend: SessionBackend? = null
    private var writer: BufferedWriter? = null

    /** Serialises writes to the shell stdin: the queue, raw mode and keystrokes all write. */
    private val writeLock = Any()

    private var readerJob: Job? = null
    private var executorJob: Job? = null
    private var publisherJob: Job? = null

    @Volatile
    private var currentDone: CompletableDeferred<Int>? = null

    @Volatile
    private var publishedRevision = -1L

    fun start() {
        if (_running.value) return
        val started = openBackend()
        backend = started
        writer = BufferedWriter(OutputStreamWriter(started.stdin, Charsets.UTF_8))
        _running.value = true
        appendSystemLine("[Ainux] 会话已启动：$title")
        if (started is PipeBackend) {
            appendSystemLine("[Ainux] 原生 PTY 不可用，已回退到管道模式（交互程序不可用）")
        }
        readerJob = scope.launch(Dispatchers.IO) { readLoop(started) }
        executorJob = scope.launch(Dispatchers.IO) { executeLoop() }
        publisherJob = scope.launch(Dispatchers.IO) { publishLoop() }
    }

    /**
     * Prefers the native pty. Pipes are only a fallback: proot still runs, but programs that need a
     * terminal (vim, top, ssh, ...) misbehave.
     */
    private fun openBackend(): SessionBackend {
        NativePty.open(command, env, workDir.absolutePath, rows, columns)?.let { return PtyBackend(it) }
        val builder = ProcessBuilder(command)
            .directory(workDir)
            .redirectErrorStream(true)
        builder.environment().putAll(env)
        return PipeBackend(builder.start())
    }

    fun setRawMode(enabled: Boolean) {
        _rawMode.value = enabled
    }

    fun resize(rows: Int, columns: Int) {
        (backend as? PtyBackend)?.resize(rows, columns)
    }

    private suspend fun readLoop(backend: SessionBackend) {
        runCatching {
            val reader = InputStreamReader(backend.stdout, Charsets.UTF_8)
            val buffer = CharArray(8192)
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                consume(String(buffer, 0, read))
            }
        }
        if (held.isNotEmpty()) {
            emulator.write(held.toString())
            held.setLength(0)
        }
        val code = runCatching { backend.waitFor() }.getOrDefault(-1)
        val wasRunning = _running.compareAndSet(expect = true, update = false)
        if (wasRunning) appendSystemLine("[Ainux] 会话已结束（退出码 $code）")
        currentDone?.complete(code)
        runCatching { backend.close() }
    }

    /**
     * Feeds output into the emulator while filtering the completion marker. Complete lines are
     * scanned directly; a trailing fragment is only held back when it could still become a marker.
     */
    private fun consume(chunk: String) {
        val text = if (held.isEmpty()) chunk else held.toString() + chunk
        held.setLength(0)
        val lastBreak = text.lastIndexOf('\n')
        val complete = if (lastBreak >= 0) text.substring(0, lastBreak + 1) else ""
        val partial = if (lastBreak >= 0) text.substring(lastBreak + 1) else text
        if (complete.isNotEmpty()) complete.dropLast(1).split('\n').forEach { handleLine(it) }
        if (partial.isNotEmpty()) {
            if (couldBeMarker(partial)) held.append(partial) else emulator.write(partial)
        }
    }

    private fun couldBeMarker(fragment: String): Boolean {
        if (fragment.contains(marker)) return true
        for (length in 4..marker.length) {
            if (fragment.endsWith(marker.substring(0, length))) return true
        }
        return false
    }

    private fun handleLine(rawLine: String) {
        val line = rawLine.trimEnd('\r')
        val index = line.indexOf(marker)
        if (index < 0) {
            emulator.write(line + "\n")
            return
        }
        val suffix = line.substring(index + marker.length).trim()
        val code = suffix.toIntOrNull()
        if (code != null) {
            // Real completion: keep whatever the program printed before the marker.
            val prefix = line.substring(0, index)
            if (prefix.isNotEmpty()) emulator.write(prefix)
            val done = currentDone
            currentDone = null
            done?.complete(code)
        } else {
            // Echo of the line we wrote: keep the prompt and the command, drop the marker part.
            val prefix = line.substring(0, index).removeSuffix("; echo ").removeSuffix("; echo")
            if (prefix.isNotBlank()) emulator.write(prefix + "\n")
        }
    }

    private suspend fun publishLoop() {
        while (_running.value) {
            // A snapshot failure must never kill the publisher, otherwise the screen freezes.
            runCatching {
                val (revision, snapshot) = emulator.snapshot()
                if (revision != publishedRevision) {
                    publishedRevision = revision
                    _lines.value = snapshot
                }
            }
            delay(70)
        }
        runCatching { publishSnapshot() }
    }

    private fun publishSnapshot() {
        publishedRevision = emulator.revision
        _lines.value = emulator.lines()
    }

    private suspend fun executeLoop() {
        for (queued in pending) {
            if (cancelled.contains(queued.id)) continue
            // Never type the next queued command into an interactive program.
            while (emulator.altScreen.value) delay(120)
            updateState(queued.id) { it.copy(state = CommandState.RUNNING) }
            val startedAt = System.currentTimeMillis()
            val done = CompletableDeferred<Int>()
            currentDone = done
            writeLine(queued.command)
            val code = done.await()
            updateState(queued.id) {
                it.copy(state = if (code == 0) CommandState.DONE else CommandState.FAILED, exitCode = code)
            }
            onCommandFinished(queued.command, code, System.currentTimeMillis() - startedAt)
        }
    }

    private fun writeLine(command: String) {
        val trimmed = command.trimEnd()
        val single = !trimmed.contains('\n') &&
            !trimmed.endsWith("#") &&
            !trimmed.endsWith("\\") &&
            !trimmed.endsWith("&")
        val line = if (single) {
            "${trimmed.trimEnd(';')}; echo $marker\$?"
        } else {
            "$trimmed\necho $marker\$?"
        }
        runCatching {
            synchronized(writeLock) {
                writer?.apply {
                    write(line)
                    write("\n")
                    flush()
                }
            }
        }
    }

    /** Appends a command to the queue; it runs as soon as the previous one finishes. */
    fun submit(command: String) {
        if (command.isBlank()) return
        if (_rawMode.value || emulator.altScreen.value) {
            sendRaw(command)
            return
        }
        val queued = QueuedCommand(ids.getAndIncrement(), command)
        _queue.update { it + queued }
        pending.trySend(queued)
    }

    /** Drops every command that has not started yet; the running one is left alone. */
    fun clearQueue() {
        val ids = _queue.value.filter { it.state == CommandState.PENDING }.map { it.id }
        cancelled.addAll(ids)
        _queue.update { list -> list.filter { it.state != CommandState.PENDING } }
    }

    /** Raw mode: writes straight to the pty without queueing or completion markers. */
    fun sendRaw(text: String) {
        runCatching {
            synchronized(writeLock) {
                writer?.apply {
                    write(text)
                    write("\n")
                    flush()
                }
            }
        }
    }

    /** Sends a single keystroke (control characters, arrows, ...) without a newline. */
    fun sendKey(text: String) {
        runCatching {
            synchronized(writeLock) {
                writer?.apply {
                    write(text)
                    flush()
                }
            }
        }
    }

    fun appendSystemLine(message: String) {
        emulator.write("\u001B[0m$message\r\n")
        runCatching { publishSnapshot() }
    }

    fun clear() {
        emulator.clear()
        publishedRevision = -1L
        _lines.value = emulator.lines()
    }

    fun plainText(): String = emulator.plainText()

    fun stop() {
        val current = backend ?: return
        runCatching { synchronized(writeLock) { writer?.close() } }
        runCatching { current.terminate() }
        runCatching { current.close() }
        readerJob?.cancel()
        executorJob?.cancel()
        publisherJob?.cancel()
        pending.close()
        _running.value = false
        currentDone?.complete(-1)
        appendSystemLine("[Ainux] 会话已停止")
    }

    private fun updateState(id: Long, transform: (QueuedCommand) -> QueuedCommand) {
        _queue.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }
}

/** The byte streams a [TerminalSession] talks to; implemented by a pty or by pipe fallback. */
private interface SessionBackend : Closeable {
    val stdin: OutputStream
    val stdout: InputStream
    fun waitFor(): Int
    fun terminate()
}

private class PtyBackend(private val pty: NativePty) : SessionBackend {

    override val stdout: InputStream = object : InputStream() {
        private val single = ByteArray(1)

        override fun read(): Int {
            val count = pty.read(single, 0, 1)
            return if (count <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            while (true) {
                val count = pty.read(buffer, offset, length)
                if (count == NativePty.READ_TIMEOUT) {
                    if (!pty.isOpen) return -1
                    continue
                }
                return if (count <= 0) -1 else count
            }
        }
    }

    override val stdin: OutputStream = object : OutputStream() {
        override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            var written = 0
            while (written < length) {
                val count = pty.write(buffer, offset + written, length - written)
                if (count <= 0) break
                written += count
            }
        }
    }

    fun resize(rows: Int, columns: Int) = pty.resize(rows, columns)

    override fun waitFor(): Int = pty.waitFor()

    override fun terminate() = pty.terminate()

    override fun close() = pty.close()
}

private class PipeBackend(private val process: Process) : SessionBackend {
    override val stdin: OutputStream = process.outputStream
    override val stdout: InputStream = process.inputStream
    override fun waitFor(): Int = process.waitFor()
    override fun terminate() {
        runCatching { process.destroy() }
    }

    override fun close() {
        runCatching { process.destroyForcibly() }
    }
}
