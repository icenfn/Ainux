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
    val extraSettings: List<DistroSettingField>,
    /** false when no usable image exists for the current architecture. */
    val available: Boolean = versions.isNotEmpty()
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
        val verified = arch == "aarch64"
        val debianArch = when (arch) {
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
        val voidArch = arch
        val shell = listOf("/bin/bash", "/bin/sh", "/bin/zsh")

        return listOf(
            Distro(
                id = "ubuntu",
                name = "Ubuntu",
                summary = "通用发行版，apt 软件源，适合日常命令行与开发",
                loginShell = "/bin/bash",
                versions = listOf(
                    DistroVersion(
                        "24.04 LTS · minimal (noble)",
                        "https://cloud-images.ubuntu.com/minimal/releases/noble/release/ubuntu-24.04-minimal-cloudimg-$debianArch-root.tar.xz",
                        "xz",
                        verified
                    ),
                    DistroVersion(
                        "22.04 LTS · minimal (jammy)",
                        "https://cloud-images.ubuntu.com/minimal/releases/jammy/release/ubuntu-22.04-minimal-cloudimg-$debianArch-root.tar.xz",
                        "xz",
                        verified
                    ),
                    DistroVersion(
                        "20.04 LTS · minimal (focal)",
                        "https://cloud-images.ubuntu.com/minimal/releases/focal/release/ubuntu-20.04-minimal-cloudimg-$debianArch-root.tar.xz",
                        "xz",
                        verified
                    ),
                    DistroVersion(
                        "24.04 LTS · core (noble)",
                        "https://partner-images.canonical.com/core/noble/current/ubuntu-noble-core-cloudimg-$debianArch-root.tar.gz",
                        "gz",
                        verified
                    ),
                    DistroVersion(
                        "22.04 LTS · core (jammy)",
                        "https://partner-images.canonical.com/core/jammy/current/ubuntu-jammy-core-cloudimg-$debianArch-root.tar.gz",
                        "gz",
                        verified
                    )
                ),
                extraSettings = listOf(
                    DistroSettingField(
                        "apt_mirror", "apt 镜像源", SettingKind.SELECT, "http://archive.ubuntu.com/ubuntu",
                        listOf(
                            "http://archive.ubuntu.com/ubuntu",
                            "https://mirrors.tuna.tsinghua.edu.cn/ubuntu",
                            "https://mirrors.aliyun.com/ubuntu"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/bash", shell)
                )
            ),
            Distro(
                id = "debian",
                name = "Debian",
                summary = "稳定为先，apt 软件源，nocloud 镜像开箱即用",
                loginShell = "/bin/bash",
                versions = listOf(
                    DistroVersion(
                        "12 (bookworm) · nocloud",
                        "https://cloud.debian.org/images/cloud/bookworm/latest/debian-12-nocloud-$debianArch.tar.xz",
                        "xz",
                        verified
                    ),
                    DistroVersion(
                        "11 (bullseye) · nocloud",
                        "https://cloud.debian.org/images/cloud/bullseye/latest/debian-11-nocloud-$debianArch.tar.xz",
                        "xz",
                        verified
                    )
                ),
                extraSettings = listOf(
                    DistroSettingField(
                        "apt_mirror", "apt 镜像源", SettingKind.SELECT, "http://deb.debian.org/debian",
                        listOf(
                            "http://deb.debian.org/debian",
                            "https://mirrors.tuna.tsinghua.edu.cn/debian",
                            "https://mirrors.aliyun.com/debian"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/bash", shell)
                )
            ),
            Distro(
                id = "alpine",
                name = "Alpine",
                summary = "极小体积，apk 包管理，musl libc",
                loginShell = "/bin/sh",
                versions = listOf(
                    DistroVersion(
                        "3.22.1 · minirootfs",
                        "https://dl-cdn.alpinelinux.org/alpine/v3.22/releases/$alpineDir/alpine-minirootfs-3.22.1-$alpineDir.tar.gz",
                        "gz",
                        verified
                    ),
                    DistroVersion(
                        "3.21.3 · minirootfs",
                        "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/$alpineDir/alpine-minirootfs-3.21.3-$alpineDir.tar.gz",
                        "gz",
                        verified
                    )
                ),
                extraSettings = listOf(
                    DistroSettingField(
                        "apk_mirror", "apk 镜像源", SettingKind.SELECT, "https://dl-cdn.alpinelinux.org/alpine",
                        listOf(
                            "https://dl-cdn.alpinelinux.org/alpine",
                            "https://mirrors.tuna.tsinghua.edu.cn/alpine",
                            "https://mirrors.aliyun.com/alpine"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/sh", shell)
                )
            ),
            Distro(
                id = "void",
                name = "Void Linux",
                summary = "runit 初始化，xbps 包管理，滚动更新",
                loginShell = "/bin/sh",
                versions = listOf(
                    DistroVersion(
                        "20250202 · ROOTFS",
                        "https://repo-default.voidlinux.org/live/current/void-$voidArch-ROOTFS-20250202.tar.xz",
                        "xz",
                        verified
                    )
                ),
                extraSettings = listOf(
                    DistroSettingField(
                        "xbps_mirror", "xbps 镜像源", SettingKind.SELECT, "https://repo-default.voidlinux.org",
                        listOf(
                            "https://repo-default.voidlinux.org",
                            "https://mirrors.tuna.tsinghua.edu.cn/voidlinux",
                            "https://mirrors.aliyun.com/voidlinux"
                        )
                    ),
                    DistroSettingField("default_shell", "默认 shell", SettingKind.SELECT, "/bin/sh", shell)
                )
            )
        )
    }

    fun byId(id: String): Distro? = distros().firstOrNull { it.id == id }
}
