package com.ainux.linux

import android.content.Context
import java.io.File

/**
 * Locates the proot runtime that ships inside the APK.
 *
 * Android 10+ only allows `execve()` from the app's native library directory, and that directory is
 * populated at install time from `jniLibs`. proot is therefore packaged as `libproot.so`, its ELF
 * loader as `libprootloader.so` and the two shared dependencies as `libtalloc.so` and
 * `libandroid-shmem.so` (see `jniLibs/arm64-v8a/README.md`).
 *
 * Nothing is downloaded at runtime: the only supported ABI is arm64-v8a, matching the bundled
 * binaries.
 */
class ProotRuntime(private val context: Context) {

    private val nativeDir: File get() = File(context.applicationInfo.nativeLibraryDir)

    val prootBinary: File get() = File(nativeDir, "libproot.so")
    val loader: File get() = File(nativeDir, "libprootloader.so")
    val libraryPath: String get() = nativeDir.absolutePath

    private val tmpDir: File get() = File(context.cacheDir, "proot").apply { runCatching { mkdirs() } }

    fun isAvailable(): Boolean = prootBinary.isFile && loader.isFile

    fun requireBinary(): Result<File> = runCatching {
        if (!isAvailable()) {
            throw IllegalStateException("当前设备不受支持：Ainux 仅内置了 arm64-v8a 的 proot")
        }
        prootBinary
    }

    /** Environment for the host proot process; the guest environment is set by [LinuxManager]. */
    fun environment(): Map<String, String> = mapOf(
        "LD_LIBRARY_PATH" to libraryPath,
        "PROOT_LOADER" to loader.absolutePath,
        "PROOT_TMP_DIR" to tmpDir.absolutePath,
        "HOME" to context.filesDir.absolutePath
    )
}
