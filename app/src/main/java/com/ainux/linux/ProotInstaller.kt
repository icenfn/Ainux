package com.ainux.linux

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Downloads the proot binary (and its libtalloc dependency) from the Termux package repository
 * and unpacks them into the app private storage. proot is the user-space chroot/pivot_root engine
 * that runs the Linux rootfs without root access.
 */
class ProotInstaller(private val context: Context) {

    private val http = OkHttpClient()

    val installRoot: File get() = File(context.filesDir, "proot-root")
    val prootBinary: File get() = File(installRoot, "usr/bin/proot")
    val libraryPath: String get() = File(installRoot, "usr/lib").absolutePath

    fun isInstalled(): Boolean = prootBinary.exists() && prootBinary.canExecute()

    suspend fun ensureInstalled(onProgress: (InstallProgress) -> Unit = {}): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (isInstalled()) return@runCatching prootBinary
            val arch = DistroCatalog.arch()
            val base = "https://packages.termux.dev/apt/termux-main"
            onProgress(InstallProgress("读取软件源索引", -1, true))
            val index = http.newCall(Request.Builder().url("$base/dists/stable/main/binary-$arch/Packages").build())
                .execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("软件源索引请求失败: ${resp.code}")
                    resp.body!!.string()
                }
            val prootDeb = filenameOf(index, "proot")
                ?: throw IllegalStateException("软件源中未找到 proot 包")
            val tallocDeb = filenameOf(index, "libtalloc")
                ?: throw IllegalStateException("软件源中未找到 libtalloc 包")

            for ((label, file) in listOf("proot" to prootDeb, "libtalloc" to tallocDeb)) {
                onProgress(InstallProgress("下载 $label", -1, true))
                val tmp = File(context.cacheDir, "${label}.deb")
                http.newCall(Request.Builder().url("$base/$file").build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("下载 $label 失败: ${resp.code}")
                    tmp.outputStream().use { out -> resp.body!!.byteStream().copyTo(out) }
                }
                onProgress(InstallProgress("解压 $label", -1, true))
                tmp.inputStream().use { ArchiveExtractor.extractDeb(it, installRoot) }
                tmp.delete()
            }
            prootBinary.setExecutable(true, false)
            if (!isInstalled()) throw IllegalStateException("proot 安装后不可执行")
            prootBinary
        }
    }

    private fun filenameOf(index: String, packageName: String): String? {
        var inPackage = false
        for (line in index.lineSequence()) {
            when {
                line.startsWith("Package: ") -> inPackage = line.removePrefix("Package: ").trim() == packageName
                inPackage && line.startsWith("Filename: ") -> return line.removePrefix("Filename: ").trim()
                line.isBlank() -> inPackage = false
            }
        }
        return null
    }
}
