package com.ainux

import com.ainux.terminal.CommandState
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
        val lines = session.lines.value
        val first = lines.indexOfFirst { it.contains("first") }
        val second = lines.indexOfFirst { it.contains("second") }
        val third = lines.indexOfFirst { it.contains("third") }
        assertTrue("first/second/third must all be printed", first >= 0 && second >= 0 && third >= 0)
        assertTrue("commands must run in submission order", first < second && second < third)
        assertFalse("completion markers must never reach the UI", lines.any { it.contains("__AINUX_DONE__") })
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
    fun runAndCaptureReturnsOnlyItsOwnOutput() = runBlocking {
        val session = session()
        session.start()
        val output = session.runAndCapture("echo captured-value", timeoutMs = 10_000)
        assertTrue(output.contains("captured-value"))
        session.stop()
    }

    @Test
    fun rawModeWritesStraightToTheShell() = runBlocking {
        val session = session()
        session.start()
        session.sendRaw("echo raw-value", echo = true)
        withTimeout(10_000) {
            while (session.lines.value.none { it.contains("raw-value") }) delay(25)
        }
        assertTrue(session.queue.value.isEmpty())
        session.stop()
    }
}
