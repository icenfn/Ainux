package com.ainux.linux

import android.content.Context
import android.net.Uri
import com.ainux.core.diagnostics.ErrorLogStore
import com.ainux.core.diagnostics.LogLevel
import com.ainux.data.AinuxDatabase
import com.ainux.data.entity.CommandLogEntity
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.terminal.SessionManager
import com.ainux.terminal.TerminalService
import com.ainux.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

/** Owns installed Linux instances, the single running session and the offline batch channel. */
class LinuxManager private constructor(private val context: Context) {

    private val dao = AinuxDatabase.get(context).linuxDao()
    private val commandLogDao = AinuxDatabase.get(context).commandLogDao()
    private val proot = ProotInstaller(context)
    private val rootfs = RootfsInstaller(context)
    private val notifier = InstallNotifier(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val installed: Flow<List<LinuxInstanceEntity>> = dao.observeAll()

    private val _running = MutableStateFlow<LinuxInstanceEntity?>(null)
    val running: StateFlow<LinuxInstanceEntity?> = _running.asStateFlow()

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    fun prootInstalled(): Boolean = proot.isInstalled()

    fun clearInstallState() {
        _installState.value = InstallState.Idle
        notifier.cancel()
    }

    suspend fun ensureProot(onProgress: (InstallProgress) -> Unit = {}): Result<File> =
        proot.ensureInstalled { progress ->
            publish(progress, "proot")
            onProgress(progress)
        }

    suspend fun install(
        distro: Distro,
        version: DistroVersion,
        name: String,
        note: String,
        onProgress: (InstallProgress) -> Unit = {}
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val title = name.ifBlank { "${distro.name} ${version.label}" }
            publish(InstallProgress("准备中", -1, true), title)
            val id = dao.insert(
                LinuxInstanceEntity(
                    name = title,
                    note = note,
                    distroId = distro.id,
                    distroName = distro.name,
                    version = version.label,
                    imageUrl = version.imageUrl,
                    rootfsPath = ""
                )
            )
            val dir = rootfs.instanceDir(id)
            val result = rootfs.installFromUrl(version.imageUrl, version.compression, dir) { progress ->
                publish(progress, title)
                onProgress(progress)
            }
            result.getOrThrow()
            dao.update(dao.get(id)!!.copy(rootfsPath = dir.absolutePath))
            _installState.value = InstallState.Idle
            notifier.finished(title, "安装完成")
            id
        }.onFailure { failure(it, "安装 Linux") }
    }

    suspend fun importLocal(
        uri: Uri,
        name: String,
        note: String,
        onProgress: (InstallProgress) -> Unit = {}
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val title = name.ifBlank { "本地镜像" }
            publish(InstallProgress("准备中", -1, true), title)
            val id = dao.insert(
                LinuxInstanceEntity(
                    name = title,
                    note = note,
                    distroId = "custom",
                    distroName = "自定义",
                    version = "本地导入",
                    imageUrl = uri.toString(),
                    rootfsPath = ""
                )
            )
            val dir = rootfs.instanceDir(id)
            rootfs.installFromUri(uri, dir) { progress ->
                publish(progress, title)
                onProgress(progress)
            }.getOrThrow()
            dao.update(dao.get(id)!!.copy(rootfsPath = dir.absolutePath))
            _installState.value = InstallState.Idle
            notifier.finished(title, "导入完成")
            id
        }.onFailure { failure(it, "导入本地镜像") }
    }

    private fun publish(progress: InstallProgress, title: String) {
        _installState.value = InstallState.Running(progress)
        notifier.update(title, progress)
    }

    private fun failure(error: Throwable, scene: String) {
        val message = error.message ?: "未知错误"
        _installState.value = InstallState.Failed(message)
        notifier.finished(scene, "失败：$message")
        ErrorLogStore.log(context, LogLevel.Error, scene, message, error)
    }

    suspend fun uninstall(instance: LinuxInstanceEntity) = withContext(Dispatchers.IO) {
        if (_running.value?.id == instance.id) stop()
        runCatching { File(instance.rootfsPath).deleteRecursively() }
        dao.deleteById(instance.id)
    }

    suspend fun updateSettings(instance: LinuxInstanceEntity, common: String, distroSettings: String) =
        withContext(Dispatchers.IO) { dao.update(instance.copy(commonSettings = common, distroSettings = distroSettings)) }

    suspend fun rename(instance: LinuxInstanceEntity, name: String, note: String) =
        withContext(Dispatchers.IO) { dao.update(instance.copy(name = name, note = note)) }

    suspend fun start(instance: LinuxInstanceEntity): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (_running.value != null) throw IllegalStateException("已有 Linux 实例在运行")
            if (instance.rootfsPath.isBlank()) throw IllegalStateException("该实例尚未安装完成")
            val prootBinary = proot.ensureInstalled { publish(it, instance.name) }.getOrThrow()
            val common = settingsOf(instance.commonSettings)
            val distroSettings = settingsOf(instance.distroSettings)
            val shell = distroSettings["default_shell"]?.takeIf { it.isNotBlank() }
                ?: DistroCatalog.byId(instance.distroId)?.loginShell
                ?: "/bin/sh"
            val env = mapOf(
                "LD_LIBRARY_PATH" to proot.libraryPath,
                "PROOT_TMP_DIR" to context.cacheDir.absolutePath,
                "HOME" to context.filesDir.absolutePath
            )

            // Interactive programs need a pty. proot itself cannot allocate one for the app, so the
            // rootfs' own util-linux `script` is used to create one inside the container. When the
            // rootfs has no usable `script` the plain pipe mode is kept.
            val usePty = hasScript(instance.rootfsPath)
            var session = newSession(instance, prootBinary, common, shell, env, usePty)
            session.start()
            if (usePty) {
                delay(1_200)
                if (!session.running.value) {
                    session.stop()
                    session = newSession(instance, prootBinary, common, shell, env, usePty = false)
                    session.start()
                    session.appendSystemLine("[Ainux] 未检测到可用的 script，已回退到管道模式（交互程序不可用）")
                }
            }
            SessionManager.set(session)
            _running.value = instance
            dao.update(instance.copy(lastStartedAt = System.currentTimeMillis()))
            TerminalService.start(context)

            common["startup_command"]?.takeIf { it.isNotBlank() }?.let { session.submit(it) }
            _installState.value = InstallState.Idle
        }.onFailure {
            _installState.value = InstallState.Idle
            ErrorLogStore.log(context, LogLevel.Error, "启动 Linux", it.message ?: "启动失败", it)
        }
    }

    private fun newSession(
        instance: LinuxInstanceEntity,
        prootBinary: File,
        common: Map<String, String>,
        shell: String,
        env: Map<String, String>,
        usePty: Boolean
    ): TerminalSession {
        val inner = if (usePty) {
            listOf("script", "-qfc", "stty rows $TERMINAL_ROWS cols $TERMINAL_COLUMNS; exec $shell -i", "/dev/null")
        } else {
            listOf(shell)
        }
        return TerminalSession(
            instanceId = instance.id,
            title = instance.name,
            command = buildCommand(prootBinary, instance, common, inner),
            env = env,
            workDir = context.filesDir,
            scope = scope,
            onCommandFinished = { cmd, code, duration ->
                scope.launch {
                    commandLogDao.insert(
                        CommandLogEntity(instanceId = instance.id, command = cmd, exitCode = code, durationMs = duration)
                    )
                }
            }
        )
    }

    fun stop() {
        SessionManager.current()?.stop()
        SessionManager.set(null)
        _running.value = null
        TerminalService.stop(context)
    }

    suspend fun restart(): Result<Unit> = withContext(Dispatchers.IO) {
        val current = _running.value ?: return@withContext Result.failure(IllegalStateException("没有正在运行的实例"))
        stop()
        start(current)
    }

    /**
     * Runs a one-shot command inside [instance] without touching the interactive session. This is
     * the channel used by the MCP tools and by the AI page, so it works even when nothing is
     * running in the terminal tab.
     */
    suspend fun runBatch(
        instance: LinuxInstanceEntity,
        command: String,
        timeoutMs: Long = 20_000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (instance.rootfsPath.isBlank()) throw IllegalStateException("该实例尚未安装完成")
            val prootBinary = proot.ensureInstalled { publish(it, instance.name) }.getOrThrow()
            val common = settingsOf(instance.commonSettings)
            val argv = buildCommand(prootBinary, instance, common, listOf("/bin/sh", "-c", command))
            val process = ProcessBuilder(argv)
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["LD_LIBRARY_PATH"] = proot.libraryPath
                    environment()["PROOT_TMP_DIR"] = context.cacheDir.absolutePath
                    environment()["HOME"] = context.filesDir.absolutePath
                }
                .start()
            val output = withTimeoutOrNull(timeoutMs) {
                val reader = async(Dispatchers.IO) { readBounded(process) }
                process.waitFor()
                reader.await()
            }
            if (output == null) {
                process.destroyForcibly()
                "[Ainux] 命令超时（${timeoutMs / 1000}s），已终止"
            } else {
                output
            }
        }
    }

    private fun readBounded(process: Process): String {
        val builder = StringBuilder()
        process.inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4096)
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                if (builder.length < MAX_BATCH_OUTPUT) builder.appendRange(buffer, 0, read)
            }
        }
        val text = builder.toString()
        return if (text.length >= MAX_BATCH_OUTPUT) text + "\n[Ainux] 输出过长，已截断" else text
    }

    private fun hasScript(rootfsPath: String): Boolean =
        File(rootfsPath, "usr/bin/script").exists() || File(rootfsPath, "bin/script").exists()

    private fun buildCommand(
        prootBinary: File,
        instance: LinuxInstanceEntity,
        common: Map<String, String>,
        inner: List<String>
    ): List<String> {
        val command = mutableListOf(prootBinary.absolutePath, "-0", "-r", instance.rootfsPath)
        command += listOf("-b", "/dev", "-b", "/proc", "-b", "/sys")
        if (common["bind_sdcard"] == "true") command += listOf("-b", "/sdcard")
        command += listOf("-w", "/root", "/usr/bin/env", "-i")
        command += listOf("HOME=/root", "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
        command += listOf("TERM=xterm-256color", "LANG=C.UTF-8")
        common["env_vars"]?.lineSequence()?.map { it.trim() }?.filter { it.contains('=') }?.forEach { command += it }
        command += inner
        return command
    }

    companion object {
        const val TERMINAL_ROWS = 40
        const val TERMINAL_COLUMNS = 100
        private const val MAX_BATCH_OUTPUT = 64 * 1024

        @Volatile
        private var instance: LinuxManager? = null

        fun get(context: Context): LinuxManager =
            instance ?: synchronized(this) {
                instance ?: LinuxManager(context.applicationContext).also { instance = it }
            }

        fun settingsOf(json: String): MutableMap<String, String> {
            val result = mutableMapOf<String, String>()
            runCatching {
                val obj = JSONObject(json.ifBlank { "{}" })
                obj.keys().forEach { key -> result[key] = obj.optString(key) }
            }
            return result
        }

        fun toJson(settings: Map<String, String>): String = JSONObject(settings as Map<*, *>).toString()
    }
}
