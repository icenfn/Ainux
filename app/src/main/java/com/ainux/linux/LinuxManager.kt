package com.ainux.linux

import android.content.Context
import android.net.Uri
import com.ainux.data.AinuxDatabase
import com.ainux.data.entity.CommandLogEntity
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.terminal.SessionManager
import com.ainux.terminal.TerminalService
import com.ainux.terminal.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

sealed class InstallState {
    data object Idle : InstallState()
    data class Running(val message: String) : InstallState()
    data class Failed(val message: String) : InstallState()
}

/** Owns installed Linux instances and the single running session. */
class LinuxManager private constructor(private val context: Context) {

    private val dao = AinuxDatabase.get(context).linuxDao()
    private val commandLogDao = AinuxDatabase.get(context).commandLogDao()
    private val proot = ProotInstaller(context)
    private val rootfs = RootfsInstaller(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val installed: Flow<List<LinuxInstanceEntity>> = dao.observeAll()

    private val _running = MutableStateFlow<LinuxInstanceEntity?>(null)
    val running: StateFlow<LinuxInstanceEntity?> = _running.asStateFlow()

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    fun prootInstalled(): Boolean = proot.isInstalled()

    suspend fun ensureProot(onProgress: (String) -> Unit = {}): Result<File> = proot.ensureInstalled(onProgress)

    suspend fun install(
        distro: Distro,
        version: DistroVersion,
        name: String,
        note: String,
        onProgress: (String) -> Unit = {}
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            _installState.value = InstallState.Running("准备中...")
            val id = dao.insert(
                LinuxInstanceEntity(
                    name = name.ifBlank { "${distro.name} ${version.label}" },
                    note = note,
                    distroId = distro.id,
                    distroName = distro.name,
                    version = version.label,
                    imageUrl = version.imageUrl,
                    rootfsPath = ""
                )
            )
            val dir = rootfs.instanceDir(id)
            rootfs.installFromUrl(version.imageUrl, version.compression, dir, onProgress).getOrThrow()
            val entity = dao.get(id)!!
            dao.update(entity.copy(rootfsPath = dir.absolutePath))
            _installState.value = InstallState.Idle
            id
        }.onFailure { _installState.value = InstallState.Failed(it.message ?: "安装失败") }
    }

    suspend fun importLocal(uri: Uri, name: String, note: String): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            _installState.value = InstallState.Running("导入中...")
            val id = dao.insert(
                LinuxInstanceEntity(
                    name = name.ifBlank { "本地镜像" },
                    note = note,
                    distroId = "custom",
                    distroName = "自定义",
                    version = "本地导入",
                    imageUrl = uri.toString(),
                    rootfsPath = ""
                )
            )
            val dir = rootfs.instanceDir(id)
            rootfs.installFromUri(uri, dir) { _installState.value = InstallState.Running(it) }.getOrThrow()
            dao.update(dao.get(id)!!.copy(rootfsPath = dir.absolutePath))
            _installState.value = InstallState.Idle
            id
        }.onFailure { _installState.value = InstallState.Failed(it.message ?: "导入失败") }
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
            val prootBinary = proot.ensureInstalled { _installState.value = InstallState.Running(it) }.getOrThrow()
            val common = settingsOf(instance.commonSettings)
            val distroSettings = settingsOf(instance.distroSettings)
            val shell = distroSettings["default_shell"]?.takeIf { it.isNotBlank() }
                ?: DistroCatalog.byId(instance.distroId)?.loginShell
                ?: "/bin/sh"

            val command = buildCommand(prootBinary, instance, common, shell)
            val session = TerminalSession(
                instanceId = instance.id,
                title = instance.name,
                command = command,
                env = mapOf(
                    "LD_LIBRARY_PATH" to proot.libraryPath,
                    "PROOT_TMP_DIR" to context.cacheDir.absolutePath,
                    "HOME" to context.filesDir.absolutePath
                ),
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
            session.start()
            SessionManager.set(session)
            _running.value = instance
            dao.update(instance.copy(lastStartedAt = System.currentTimeMillis()))
            TerminalService.start(context)

            common["startup_command"]?.takeIf { it.isNotBlank() }?.let { session.submit(it) }
            _installState.value = InstallState.Idle
        }.onFailure { _installState.value = InstallState.Idle }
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

    private fun buildCommand(
        prootBinary: File,
        instance: LinuxInstanceEntity,
        common: Map<String, String>,
        shell: String
    ): List<String> {
        val command = mutableListOf(prootBinary.absolutePath, "-0", "-r", instance.rootfsPath)
        command += listOf("-b", "/dev", "-b", "/proc", "-b", "/sys")
        if (common["bind_sdcard"] == "true") command += listOf("-b", "/sdcard")
        command += listOf("-w", "/root", "/usr/bin/env", "-i")
        command += listOf("HOME=/root", "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
        command += listOf("TERM=xterm-256color", "LANG=C.UTF-8")
        common["env_vars"]?.lineSequence()?.map { it.trim() }?.filter { it.contains('=') }?.forEach { command += it }
        command += shell
        return command
    }

    companion object {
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
