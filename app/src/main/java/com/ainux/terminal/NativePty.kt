package com.ainux.terminal

import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A pseudo terminal created by `ainux_pty.c`. The child (proot + the distro shell) sees a real
 * tty, so line editing, job control and full-screen programs work; the app reads and writes the
 * master side.
 *
 * The native library is only built for arm64-v8a, and is absent from JVM unit tests, so callers
 * must check [available] and fall back to plain pipes when it is false.
 */
internal class NativePty private constructor(
    private val master: Int,
    val pid: Int
) : Closeable {

    private val open = AtomicBoolean(true)

    /** Serialises fd access with [close], so a blocked read can never touch a recycled fd. */
    private val ioLock = Any()

    val isOpen: Boolean get() = open.get()

    fun read(buffer: ByteArray, offset: Int, length: Int): Int = synchronized(ioLock) {
        if (open.get()) PtyJni.read(master, buffer, offset, length) else -1
    }

    fun write(buffer: ByteArray, offset: Int, length: Int): Int = synchronized(ioLock) {
        if (open.get()) PtyJni.write(master, buffer, offset, length) else -1
    }

    fun resize(rows: Int, cols: Int) {
        synchronized(ioLock) { if (open.get()) PtyJni.resize(master, rows, cols) }
    }

    /** Waits for the child; returns its exit code, or 128 + signal when it was killed. */
    fun waitFor(): Int = PtyJni.waitFor(pid)

    /**
     * Hangs up the whole process group. forkpty() makes the child a session leader, so the guest
     * shell and every program it started receive the signal too.
     */
    fun terminate() {
        if (!open.get()) return
        PtyJni.signal(pid, SIGNAL_HUP)
        PtyJni.signal(pid, SIGNAL_KILL)
    }

    override fun close() {
        synchronized(ioLock) {
            if (open.compareAndSet(true, false)) PtyJni.closeFd(master)
        }
        // Reap the child so repeated start/stop cycles do not accumulate zombies. terminate() has
        // already killed the whole group, so this returns immediately (ECHILD when reaped twice).
        runCatching { PtyJni.waitFor(pid) }
    }

    companion object {
        private const val SIGNAL_HUP = 1
        private const val SIGNAL_KILL = 9

        /** Matches AINUX_READ_TIMEOUT in ainux_pty.c: the 100 ms poll found no data. */
        const val READ_TIMEOUT = -2

        /** True when libainuxpty.so was packaged for this ABI and loaded successfully. */
        val available: Boolean = runCatching { System.loadLibrary("ainuxpty") }.isSuccess

        fun open(
            argv: List<String>,
            env: Map<String, String>,
            workDir: String,
            rows: Int,
            cols: Int
        ): NativePty? {
            if (!available || argv.isEmpty()) return null
            val envArray = env.map { (key, value) -> "$key=$value" }.toTypedArray()
            val result = runCatching {
                PtyJni.spawn(argv.toTypedArray(), envArray, workDir, rows, cols)
            }.getOrNull() ?: return null
            if (result.size < 2 || result[0] < 0 || result[1] <= 0) return null
            return NativePty(master = result[0], pid = result[1])
        }
    }
}

/**
 * The JNI entry points of `ainux_pty.c`. Kept as a separate object so the native symbol names stay
 * `Java_com_ainux_terminal_PtyJni_*`.
 */
private object PtyJni {

    external fun spawn(
        argv: Array<String>,
        env: Array<String>,
        workDir: String,
        rows: Int,
        cols: Int
    ): IntArray?

    external fun read(fd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    external fun write(fd: Int, buffer: ByteArray, offset: Int, length: Int): Int

    external fun resize(fd: Int, rows: Int, cols: Int)

    external fun waitFor(pid: Int): Int

    external fun signal(pid: Int, signal: Int)

    external fun closeFd(fd: Int)
}
