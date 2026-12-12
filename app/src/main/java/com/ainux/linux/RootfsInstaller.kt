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
        onProgress: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val archive = File(context.cacheDir, "rootfs-${System.currentTimeMillis()}.tar")
            onProgress("下载镜像...")
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("镜像下载失败: ${resp.code}")
                archive.outputStream().use { out -> resp.body!!.byteStream().copyTo(out) }
            }
            onProgress("解压镜像...")
            archive.inputStream().use { ArchiveExtractor.extractTar(it, compression, targetDir) }
            archive.delete()
            Unit
        }
    }

    suspend fun installFromUri(
        uri: Uri,
        targetDir: File,
        onProgress: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val name = uri.lastPathSegment ?: "imported.tar"
            val compression = ArchiveExtractor.compressionOf(name)
            onProgress("导入镜像...")
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选文件")
            stream.use { ArchiveExtractor.extractTar(it, compression, targetDir) }
        }
    }
}
