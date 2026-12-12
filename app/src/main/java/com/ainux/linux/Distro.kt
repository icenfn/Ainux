package com.ainux.linux

/** A root filesystem image that can be downloaded and unpacked. */
data class DistroVersion(
    val label: String,
    val imageUrl: String,
    /** gz | xz */
    val compression: String,
    /** true when the URL was verified with an HTTP HEAD request while developing Ainux. */
    val verified: Boolean
)

enum class SettingKind { TEXT, BOOLEAN, SELECT }

data class DistroSettingField(
    val key: String,
    val label: String,
    val kind: SettingKind,
    val defaultValue: String,
    val options: List<String> = emptyList()
)

data class Distro(
    val id: String,
    val name: String,
    val summary: String,
    val versions: List<DistroVersion>,
    val loginShell: String,
    val extraSettings: List<DistroSettingField>
)

/** Settings every distro understands. */
val COMMON_SETTINGS: List<DistroSettingField> = listOf(
    DistroSettingField("startup_command", "启动命令", SettingKind.TEXT, ""),
    DistroSettingField("env_vars", "环境变量（每行 KEY=VALUE）", SettingKind.TEXT, ""),
    DistroSettingField("bind_sdcard", "挂载 /sdcard", SettingKind.BOOLEAN, "false"),
    DistroSettingField("keep_alive", "后台保活", SettingKind.BOOLEAN, "true")
)

object DistroCatalog {

    /** Termux/proot style architecture names. */
    fun arch(): String = when (val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a") {
        "arm64-v8a" -> "aarch64"
        "armeabi-v7a" -> "arm"
        "x86_64" -> "x86_64"
        "x86" -> "i686"
        else -> abi
    }

    fun distros(): List<Distro> {
        val arch = arch()
        val ubuntuArch = when (arch) {
            "aarch64" -> "arm64"
            "arm" -> "armhf"
            "x86_64" -> "amd64"
            else -> "i386"
        }
        val alpineDir = when (arch) {
            "aarch64" -> "aarch64"
            "arm" -> "armv7"
            "x86_64" -> "x86_64"
            else -> "x86"
        }
        return listOf(
            Distro(
                id = "ubuntu",
                name = "Ubuntu",
                summary = "通用发行版，apt 软件源，适合日常命令行与开发",
                versions = listOf(
                    DistroVersion(
                        "24.04 LTS (noble)",
                        "https://cloud-images.ubuntu.com/minimal/releases/noble/release/ubuntu-24.04-minimal-cloudimg-$ubuntuArch-root.tar.xz",
                        "xz",
                        arch == "aarch64"
                    ),
                    DistroVersion(
                        "22.04 LTS (jammy)",
                        "https://partner-images.canonical.com/core/jammy/current/ubuntu-jammy-core-cloudimg-$ubuntuArch-root.tar.gz",
                        "gz",
                        arch == "aarch64"
                    )
                ),
                loginShell = "/bin/bash",
                extraSettings = listOf(
                    DistroSettingField(
                        "apt_mirror", "apt 镜像源", SettingKind.SELECT, "http://archive.ubuntu.com/ubuntu",
                        listOf(
                            "http://archive.ubuntu.com/ubuntu",
                            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu",
                            "https://mirrors.aliyun.com/ubuntu"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/bash", listOf("/bin/bash", "/bin/sh", "/bin/zsh"))
                )
            ),
            Distro(
                id = "alpine",
                name = "Alpine",
                summary = "极小体积，apk 包管理，musl libc",
                versions = listOf(
                    DistroVersion(
                        "3.21",
                        "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/$alpineDir/alpine-minirootfs-3.21.3-$alpineDir.tar.gz",
                        "gz",
                        arch == "aarch64"
                    )
                ),
                loginShell = "/bin/sh",
                extraSettings = listOf(
                    DistroSettingField(
                        "apk_mirror", "apk 镜像源", SettingKind.SELECT, "https://dl-cdn.alpinelinux.org/alpine",
                        listOf(
                            "https://dl-cdn.alpinelinux.org/alpine",
                            "https://mirrors.tuna.tsinghua.edu.cn/alpine",
                            "https://mirrors.aliyun.com/alpine"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/sh", listOf("/bin/sh", "/bin/bash", "/bin/zsh"))
                )
            )
        )
    }

    fun byId(id: String): Distro? = distros().firstOrNull { it.id == id }
}
