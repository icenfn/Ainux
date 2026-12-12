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
import java.io.File
import java.io.InputStreamReader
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
 * A single long running shell process (one Linux instance) driven through pipes.
 *
 * Commands submitted in input-box mode are queued and executed strictly in order: while command
 * `a` is still running, `b` and `c` can already be appended to the queue. Every queued command is
 * written as one line together with a completion marker, so a program that takes over the terminal
 * (vim, top, ...) never receives the marker as input. The marker line and its echo are filtered
 * out of the output.
 *
 * Raw mode writes straight to stdin, which is what interactive programs need; the session also
 * switches to raw behaviour automatically while the alternate screen buffer is active.
 */
class TerminalSession(
    val instanceId: Long,
    val title: String,
    private val command: List<String>,
    private val env: Map<String, String>,
    private val workDir: File,
    private val scope: CoroutineScope,
    private val onCommandFinished: (String, Int, Long) -> Unit = { _, _, _ -> }
) {

    private val marker = "__AINUX_DONE__"
    private val ids = AtomicLong(1)
    private val pending = Channel<QueuedCommand>(Channel.UNLIMITED)
    private val cancelled = java.util.Collections.synchronizedSet(mutableSetOf<Long>())
    private val held = StringBuilder()

    val emulator = TerminalEmulator()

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

    private var process: Process? = null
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
        val builder = ProcessBuilder(command)
            .directory(workDir)
            .redirectErrorStream(true)
        builder.environment().putAll(env)
        val started = builder.start()
        process = started
        writer = BufferedWriter(OutputStreamWriter(started.outputStream))
        _running.value = true
        appendSystemLine("[Ainux] 会话已启动：$title")
        readerJob = scope.launch(Dispatchers.IO) { readLoop(started) }
        executorJob = scope.launch(Dispatchers.IO) { executeLoop() }
        publisherJob = scope.launch(Dispatchers.IO) { publishLoop() }
    }

    fun setRawMode(enabled: Boolean) {
        _rawMode.value = enabled
    }

    private suspend fun readLoop(process: Process) {
        runCatching {
            val reader = InputStreamReader(process.inputStream, Charsets.UTF_8)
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
        _running.value = false
        appendSystemLine("[Ainux] 会话已结束")
        currentDone?.complete(-1)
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
        runCatching {
            publishedRevision = emulator.revision
            _lines.value = emulator.lines()
        }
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

    /** Raw mode: writes straight to the shell stdin without queueing or completion markers. */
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
        publishedRevision = -1L
    }

    fun clear() {
        emulator.clear()
        publishedRevision = -1L
        _lines.value = emulator.lines()
    }

    fun plainText(): String = emulator.plainText()

    fun stop() {
        runCatching { synchronized(writeLock) { writer?.close() } }
        runCatching { process?.destroy() }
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
