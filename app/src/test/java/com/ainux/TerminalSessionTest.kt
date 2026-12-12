package com.ainux

import com.ainux.terminal.CommandState
import com.ainux.terminal.TerminalEmulator
import com.ainux.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Verifies the command queue: a running command does not block later ones from being queued. */
class TerminalSessionTest {

    private fun session(): TerminalSession = TerminalSession(
        instanceId = 1L,
        title = "test",
        command = listOf("sh"),
        env = emptyMap(),
        workDir = File(System.getProperty("java.io.tmpdir") ?: "."),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    )

    private suspend fun awaitIdle(session: TerminalSession) = withTimeout(15_000) {
        while (session.queue.value.any { it.state == CommandState.PENDING || it.state == CommandState.RUNNING }) {
            delay(25)
        }
    }

    @Test
    fun queuedCommandsRunInOrderAndMarkersAreStripped() = runBlocking {
        val session = session()
        session.start()
        session.submit("echo first")
        session.submit("sleep 0.2 && echo second")
        session.submit("echo third")
        assertEquals(3, session.queue.value.size)

        awaitIdle(session)
        val text = session.plainText()
        val first = text.indexOf("first")
        val second = text.indexOf("second")
        val third = text.indexOf("third")
        assertTrue("first/second/third must all be printed", first >= 0 && second >= 0 && third >= 0)
        assertTrue("commands must run in submission order", first < second && second < third)
        assertFalse("completion markers must never reach the UI", text.contains("__AINUX_DONE__"))
        assertTrue(session.queue.value.all { it.state == CommandState.DONE })
        session.stop()
    }

    @Test
    fun failingCommandIsReportedAsFailed() = runBlocking {
        val session = session()
        session.start()
        // A subshell keeps the session shell alive so the completion marker can report the code.
        session.submit("(exit 7)")
        awaitIdle(session)
        val queued = session.queue.value.single()
        assertEquals(CommandState.FAILED, queued.state)
        assertEquals(7, queued.exitCode)
        session.stop()
    }

    @Test
    fun exitingTheShellEndsTheSession() = runBlocking {
        val session = session()
        session.start()
        session.submit("exit 0")
        withTimeout(10_000) {
            while (session.running.value) delay(25)
        }
        assertFalse(session.running.value)
        session.stop()
    }

    @Test
    fun clearQueueDropsPendingCommandsOnly() = runBlocking {
        val session = session()
        session.start()
        session.submit("sleep 0.5 && echo running-one")
        session.submit("echo dropped-one")
        session.submit("echo dropped-two")
        // Wait until the first command is actually running, then drop the two waiting ones.
        withTimeout(10_000) {
            while (session.queue.value.none { it.state == CommandState.RUNNING }) delay(25)
        }
        session.clearQueue()
        assertEquals(1, session.queue.value.size)
        awaitIdle(session)
        val text = session.plainText()
        assertTrue(text.contains("running-one"))
        assertFalse(text.contains("dropped-one"))
        assertFalse(text.contains("dropped-two"))
        session.stop()
    }

    @Test
    fun rawModeWritesStraightToTheShell() = runBlocking {
        val session = session()
        session.start()
        session.setRawMode(true)
        session.sendRaw("echo raw-value")
        withTimeout(10_000) {
            while (!session.plainText().contains("raw-value")) delay(25)
        }
        assertTrue("raw input must not be queued", session.queue.value.isEmpty())
        session.stop()
    }
}

/**
 * The reader thread writes shell output while the publisher takes snapshots and the UI clears the
 * screen. Without the lock in [TerminalEmulator] these race on the row buffers.
 */
class TerminalEmulatorConcurrencyTest {

    @Test
    fun concurrentWriteAndSnapshotNeverThrows() {
        val emulator = TerminalEmulator(columns = 80, screenRows = 24, maxScrollback = 200)
        val failures = java.util.Collections.synchronizedList(mutableListOf<Throwable>())

        val writer = Thread {
            try {
                repeat(3000) {
                    emulator.write("line $it with some text and \u001B[31mcolour\u001B[0m\r\n")
                }
            } catch (error: Throwable) {
                failures.add(error)
            }
        }
        val reader = Thread {
            try {
                repeat(3000) { emulator.snapshot() }
            } catch (error: Throwable) {
                failures.add(error)
            }
        }
        val clearer = Thread {
            try {
                repeat(300) {
                    emulator.clear()
                    emulator.plainText()
                }
            } catch (error: Throwable) {
                failures.add(error)
            }
        }

        listOf(writer, reader, clearer).forEach { it.start() }
        listOf(writer, reader, clearer).forEach { it.join() }

        assertTrue("concurrent access must not throw: $failures", failures.isEmpty())
        assertTrue(emulator.revision > 0)
        assertTrue(emulator.plainText().isNotEmpty())
    }

    @Test
    fun rowsStayAlignedAfterEveryEditOperation() {
        val emulator = TerminalEmulator(columns = 20, screenRows = 5, maxScrollback = 5)
        // Insert, delete, truncate and overwrite far past the end of the row.
        emulator.write("abc")
        emulator.write("\u001B[10C")           // move right, past the end of the text
        emulator.write("X")                     // put() must pad both text and attributes
        emulator.write("\u001B[2P")             // delete two characters
        emulator.write("\u001B[2@")             // insert two blanks
        emulator.write("\u001B[1K")             // erase to start of line
        emulator.write("\u001B[2K")             // erase the whole line
        emulator.write("tail")
        val snapshot = emulator.snapshot()
        assertTrue(snapshot.second.isNotEmpty())
        assertTrue(emulator.plainText().contains("tail"))
    }
}
