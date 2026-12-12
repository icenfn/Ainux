package com.ainux.terminal

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.File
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
 * `a` is still running, `b` and `c` can already be appended to the queue. A marker echo after
 * each command reports its exit code back to the app.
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
    private val buffer = ArrayList<String>()
    private val maxLines = 3000

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    private val _queue = MutableStateFlow<List<QueuedCommand>>(emptyList())
    val queue: StateFlow<List<QueuedCommand>> = _queue.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var readerJob: Job? = null
    private var executorJob: Job? = null
    private var currentId: Long? = null
    private var currentDone: CompletableDeferred<Int>? = null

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
        appendLine("[Ainux] 会话已启动：$title")
        readerJob = scope.launch(Dispatchers.IO) { readLoop(started) }
        executorJob = scope.launch(Dispatchers.IO) { executeLoop() }
    }

    private suspend fun readLoop(process: Process) {
        runCatching {
            process.inputStream.bufferedReader().forEachLine { line ->
                val index = line.indexOf(marker)
                if (index >= 0) {
                    val code = line.substring(index + marker.length).trim().toIntOrNull() ?: 0
                    val done = currentDone
                    currentDone = null
                    done?.complete(code)
                } else {
                    appendLine(line)
                }
            }
        }
        _running.value = false
        appendLine("[Ainux] 会话已结束")
        currentDone?.complete(-1)
    }

    private suspend fun executeLoop() {
        for (queued in pending) {
            currentId = queued.id
            updateState(queued.id) { it.copy(state = CommandState.RUNNING) }
            val startedAt = System.currentTimeMillis()
            val done = CompletableDeferred<Int>()
            currentDone = done
            appendLine("\$ ${queued.command}")
            runCatching {
                writer?.apply {
                    write(queued.command)
                    write("\n")
                    write("echo $marker\$?\n")
                    flush()
                }
            }
            val code = done.await()
            updateState(queued.id) {
                it.copy(state = if (code == 0) CommandState.DONE else CommandState.FAILED, exitCode = code)
            }
            onCommandFinished(queued.command, code, System.currentTimeMillis() - startedAt)
            currentId = null
        }
    }

    /** Appends a command to the queue; it runs as soon as the previous one finishes. */
    fun submit(command: String) {
        val queued = QueuedCommand(ids.getAndIncrement(), command)
        _queue.update { it + queued }
        pending.trySend(queued)
    }

    /**
     * Queues [command], waits until it finishes and returns everything the shell printed while it
     * was running. Used by the built-in MCP tools and by the AI page.
     */
    suspend fun runAndCapture(command: String, timeoutMs: Long = 30_000): String {
        val startIndex = buffer.size
        val queued = QueuedCommand(ids.getAndIncrement(), command)
        _queue.update { it + queued }
        pending.send(queued)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val state = _queue.value.firstOrNull { it.id == queued.id }?.state
            if (state == CommandState.DONE || state == CommandState.FAILED) break
            delay(50)
        }
        return buffer.drop(startIndex).joinToString("\n")
    }

    /** Raw mode: writes straight to the shell stdin without queueing or completion markers. */
    fun sendRaw(text: String, echo: Boolean = false) {
        if (echo) appendLine("> $text")
        runCatching {
            writer?.apply {
                write(text)
                write("\n")
                flush()
            }
        }
    }

    fun sendControl(char: Char) {
        runCatching {
            writer?.apply {
                write(char.code)
                flush()
            }
        }
    }

    fun clear() {
        buffer.clear()
        _lines.value = emptyList()
    }

    fun stop() {
        runCatching { writer?.close() }
        runCatching { process?.destroy() }
        readerJob?.cancel()
        executorJob?.cancel()
        pending.close()
        _running.value = false
        currentDone?.complete(-1)
        appendLine("[Ainux] 会话已停止")
    }

    private fun updateState(id: Long, transform: (QueuedCommand) -> QueuedCommand) {
        _queue.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    private fun appendLine(line: String) {
        buffer.add(line)
        if (buffer.size > maxLines) buffer.subList(0, buffer.size - maxLines).clear()
        _lines.value = ArrayList(buffer)
    }
}
