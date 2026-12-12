package com.ainux.linux

import android.system.Os
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Tar / Debian package extraction on the JVM side so Ainux does not depend on a host `tar` or
 * `dpkg` binary. Symlinks, hardlinks and permission bits of root filesystems are preserved.
 */
object ArchiveExtractor {

    fun compressionOf(name: String): String = when {
        name.endsWith(".tar.gz") || name.endsWith(".tgz") || name.endsWith(".gz") -> "gz"
        name.endsWith(".tar.xz") || name.endsWith(".txz") || name.endsWith(".xz") -> "xz"
        else -> "none"
    }

    private fun wrap(input: InputStream, compression: String): InputStream {
        val buffered = BufferedInputStream(input)
        return when (compression) {
            "gz" -> GzipCompressorInputStream(buffered)
            "xz" -> XZCompressorInputStream(buffered)
            else -> buffered
        }
    }

    /** Extracts a (optionally compressed) tar stream into [targetDir]. */
    fun extractTar(
        input: InputStream,
        compression: String,
        targetDir: File,
        onBytes: (Long) -> Unit = {},
        onEntry: (String) -> Unit = {}
    ) {
        if (!targetDir.exists()) targetDir.mkdirs()
        val root = targetDir.canonicalFile
        var copied = 0L
        TarArchiveInputStream(wrap(input, compression)).use { tar ->
            var entry: TarArchiveEntry? = tar.nextEntry
            while (entry != null) {
                val target = File(root, entry.name).canonicalFile
                onEntry(entry.name)
                if (!target.path.startsWith(root.path)) throw IllegalStateException("tar entry escapes root: ${entry.name}")
                when {
                    entry.isDirectory -> target.mkdirs()
                    entry.isSymbolicLink -> {
                        target.parentFile?.mkdirs()
                        if (target.exists() || isSymlink(target)) target.delete()
                        Os.symlink(entry.linkName, target.absolutePath)
                    }
                    entry.isLink -> {
                        target.parentFile?.mkdirs()
                        val source = File(root, entry.linkName)
                        if (source.exists()) source.copyTo(target, overwrite = true) else target.createNewFile()
                    }
                    else -> {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { out -> tar.copyTo(out) }
                        copied += entry.size.coerceAtLeast(0)
                        onBytes(copied)
                        if (entry.mode != 0) runCatching { Os.chmod(target.absolutePath, entry.mode and 0xFFF) }
                    }
                }
                entry = tar.nextEntry
            }
        }
    }

    private fun isSymlink(file: File): Boolean = runCatching { Os.lstat(file.absolutePath).st_mode and 0xF000 == 0xA000 }.getOrDefault(false)

    /** Extracts the `data.tar.*` payload of a Debian package into [targetDir]. */
    fun extractDeb(input: InputStream, targetDir: File) {
        if (!targetDir.exists()) targetDir.mkdirs()
        ArArchiveInputStream(BufferedInputStream(input)).use { ar ->
            var entry = ar.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name.startsWith("data.tar")) {
                    extractTar(ar, compressionOf(name), targetDir)
                    return
                }
                entry = ar.nextEntry
            }
        }
        throw IllegalStateException("data.tar payload not found in package")
    }
}
