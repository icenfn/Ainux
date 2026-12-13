package com.ainux.linux

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** Downloads or imports a root filesystem archive and unpacks it into an instance directory. */
class RootfsInstaller(private val context: Context) {

    private val http = OkHttpClient()

    fun instanceDir(instanceId: Long): File = File(File(context.filesDir, "linux"), "instance-$instanceId")

    suspend fun installFromUrl(
        url: String,
        compression: String,
        targetDir: File,
        onProgress: (InstallProgress) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val archive = File(context.cacheDir, "rootfs-${System.currentTimeMillis()}.tar")
            onProgress(InstallProgress("下载镜像", 0, false))
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("镜像下载失败: HTTP ${resp.code}")
                val body = resp.body ?: throw IllegalStateException("镜像响应为空")
                val total = body.contentLength()
                var copied = 0L
                body.byteStream().use { input ->
                    archive.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            copied += read
                            val percent = if (total > 0) ((copied * 100) / total).toInt() else -1
                            onProgress(
                                InstallProgress(
                                    "下载镜像",
                                    percent,
                                    total <= 0,
                                    "${formatBytes(copied)}${if (total > 0) " / ${formatBytes(total)}" else ""}"
                                )
                            )
                        }
                    }
                }
            }
            onProgress(InstallProgress("解压镜像", -1, true))
            archive.inputStream().use { input ->
                ArchiveExtractor.extractTar(input, compression, targetDir) { name ->
                    onProgress(InstallProgress("解压镜像", -1, true, name))
                }
            }
            archive.delete()
            onProgress(InstallProgress("完成", 100, false))
        }
    }

    suspend fun installFromUri(
        uri: Uri,
        targetDir: File,
        onProgress: (InstallProgress) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val name = uri.lastPathSegment ?: "imported.tar"
            val compression = ArchiveExtractor.compressionOf(name)
            onProgress(InstallProgress("导入镜像", -1, true, name))
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选文件")
            stream.use { input ->
                ArchiveExtractor.extractTar(input, compression, targetDir) { entry ->
                    onProgress(InstallProgress("导入镜像", -1, true, entry))
                }
            }
            onProgress(InstallProgress("完成", 100, false))
        }
    }

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes >= 1L shl 30 -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1L shl 20).toDouble())
            bytes >= 1L shl 10 -> String.format(java.util.Locale.US, "%.0f KB", bytes / (1L shl 10).toDouble())
            else -> "$bytes B"
        }
    }
}
