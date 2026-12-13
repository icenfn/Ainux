# Ainux

**把 Android 变成可编程的 Linux 工作台。** 一个应用内集成 proot Linux、终端、AI 助手、MCP 工具与 USB 串口，界面遵循 Material You。

![Platform](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?logo=kotlin&logoColor=white)
![Version](https://img.shields.io/badge/version-1.0.0-blue)
![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen)

> **项目状态**：1.0.0 初始版本，核心功能已完成；发布构建与真机验证仍在进行中。构建修复、设备测试与文档改进都欢迎参与。

---

## 目录

- [功能](#功能)
- [快速开始](#快速开始)
- [使用指南](#使用指南)
- [Linux 发行版](#linux-发行版)
- [AI 提供商](#ai-提供商)
- [MCP](#mcp)
- [项目结构](#项目结构)
- [技术栈](#技术栈)
- [权限](#权限)
- [安全说明](#安全说明)
- [已知限制与路线图](#已知限制与路线图)
- [参与贡献](#参与贡献)
- [许可证](#许可证)
- [致谢](#致谢)

## 功能

### Linux 与终端

- 通过 proot 在 Android 上运行完整 Linux 用户空间，无需 root。
- 内置 Linux 商店：下载、解压、安装 rootfs，支持进度通知、本地镜像导入和单实例运行。
- 纯 Kotlin ANSI 终端模拟器：SGR、256 色、alternate screen、滚动缓冲。
- 三种输入模式：命令队列（运行中可继续排队）、原生交互、自然语言转命令。
- 前台服务保持会话存活，支持停止、重启、文件管理与抽屉式会话切换。

### AI 助手

- 基于 langchain4j，支持 19 个已接入的模型提供商，包含 OpenAI Compatible、OpenAI Responses、Anthropic、Mistral、Ollama、LocalAI、Hugging Face 与智谱 GLM 等。
- 按提供商协议自动获取模型列表；Hugging Face 等无列表接口的服务支持手动填写模型 ID。
- 工具调用直接驱动终端与 Linux 管理能力：执行命令、列出/启动/停止 Linux、读取文件、查询状态。
- 对话历史、置顶、删除、自动朗读（TTS）。

### MCP

- 使用官方 `modelcontextprotocol/kotlin-sdk`，基于 Ktor CIO，提供 Streamable HTTP 传输。
- 同一份工具注册表同时供内置 AI 和外部 MCP 客户端使用。
- 默认随应用启动，端口与访问地址可在设置中管理。

### 其它

- Material You 主题系统：浅色/暗色/跟随系统，8 套主题色。
- USB 串口：设备枚举、授权、打开、读写与前台服务。
- 错误日志：进程级捕获、详情查看、复制、分享与清空。
- 开源许可页、文件管理、模型配置等独立页面。

## 快速开始

### 环境要求

| 项目 | 要求 |
| --- | --- |
| Android | 10（API 29）及以上 |
| 架构 | 推荐 arm64；多架构镜像的可用性取决于发行版 |
| 构建 | JDK 17、Android SDK 35、Gradle 8.14.3 |
| 构建工具 | AGP 8.13.2、Kotlin 2.2.21、KSP 2.2.21-2.0.5 |

### 安装

目前尚未提供经过 CI 验证的 release APK。构建通过后会在 [Releases](https://github.com/icenfn/Ainux/releases) 提供下载；也可以直接[从源码构建](#从源码构建)。

### 从源码构建

```bash
# 1. 准备 Android SDK 35
export ANDROID_HOME=/path/to/android-sdk
# 需要 platforms;android-35 与 build-tools;35.0.0

# 2. 使用 JDK 17
export JAVA_HOME=/path/to/jdk-17

# 3. 构建 release（R8 压缩 + 资源裁剪）
gradle :app:assembleRelease

# 产物
# app/build/outputs/apk/release/
```

仓库当前没有提交 Gradle Wrapper，请使用本地 Gradle 8.14.3，或先运行 `gradle wrapper` 生成。

也可以直接触发 GitHub Actions 的 **Android CI** 工作流（`.github/workflows/release.yml`）完成 release 构建、单元测试与 APK 上传，无需本地安装 Android SDK。

运行单元测试：

```bash
gradle :app:testReleaseUnitTest
```

### 签名

release 构建默认读取仓库根目录的 `keystore.properties`，也支持环境变量：

```bash
export AINUX_KEYSTORE=keystore/release.jks
export AINUX_STORE_PASSWORD=...
export AINUX_KEY_ALIAS=ainux
export AINUX_KEY_PASSWORD=...
gradle :app:assembleRelease
```

没有配置签名时，构建会产出未签名的 APK。

> 仓库中的 `keystore/release.jks` 是**公开的测试密钥**，仅用于本地构建与调试。不要用它给正式上架的应用签名，也不要把它当作生产密钥。

## 使用指南

### 终端

1. 首次打开时，点击 **安装…** 或右下角的 **Linux 商店**，选择发行版并安装。
2. 安装完成后点击 **运行…** 启动 Linux 会话。
3. 顶部应用栏提供抽屉、停止、重启与文件管理；抽屉中可切换已安装的 Linux。
4. 输入框支持三种模式：
   - **队列**：命令按顺序执行，运行中仍可继续排队。
   - **原生交互**：输入直接写入进程 stdin。
   - **自然语言**：把中文描述交给已启用的模型，转换成一条 shell 命令。

> 当前会话基于管道而不是 PTY，`vim`、`top`、`less` 等全屏交互程序无法正常工作。PTY 支持已列入路线图。

### AI

1. 打开 **设置 → AI → 模型配置**。
2. 点击右下角 **添加模型**，选择提供商，填写 Base URL 与 API Key。
3. 点击 **获取模型列表** 选择模型；不支持的提供商可手动填写模型 ID。
4. 启用配置后回到 **AI** 页开始对话。模型可以调用终端与 Linux 工具完成实际操作。

API Key 使用 Android Keystore 加密后保存在本机，不会写入日志或明文配置。

### MCP

在 **设置 → MCP** 中查看运行状态、端口和访问地址。默认端点为：

```
http://<设备IP>:8585/mcp
```

客户端配置示例：

```json
{
  "mcpServers": {
    "ainux": {
      "url": "http://<设备IP>:8585/mcp"
    }
  }
}
```

MCP 服务**没有鉴权**，并且默认监听 `0.0.0.0`。同一网络中的任何设备都可以调用工具执行命令。请只在可信网络中使用，不需要局域网访问时建议改为仅监听 `127.0.0.1`。

### USB 串口

在 **设置 → USB 串口** 中枚举设备、申请权限并打开串口。当前支持 usb-serial-for-android 内置的 CDC、CP210x、FTDI、CH34x 驱动。

## Linux 发行版

| 发行版 | 版本 | 包管理 |
| --- | --- | --- |
| Ubuntu | 24.04 / 22.04 / 20.04（minimal、core） | apt |
| Debian | 12 bookworm / 11 bullseye（nocloud） | apt |
| Alpine | 3.22.1 / 3.21.3（minirootfs） | apk |
| Void Linux | 20250202（ROOTFS） | xbps |

下载地址在开发时以 aarch64 验证；其它架构会在商店中提示“镜像地址未在当前架构上验证”。也可以从本地导入 rootfs 压缩包。

## AI 提供商

已接入 **19** 个提供商：

| 类别 | 提供商 |
| --- | --- |
| 原生模块 | Anthropic、Mistral AI、Ollama、LocalAI、Hugging Face、智谱 GLM |
| OpenAI Responses | OpenAI Responses |
| OpenAI 兼容 | OpenAI Compatible、DeepSeek、Moonshot、Groq、OpenRouter、Together AI、xAI、SiliconFlow、火山方舟、MiniMax、StepFun、DashScope 兼容模式 |

另有 13 个提供商在列表中展示但尚未接入（Gemini、Azure OpenAI、Vertex AI ×3、Amazon Bedrock、OCI GenAI、Cohere、Jlama、OpenAI 官方、百度千帆、ChatGLM、DashScope 原生）。它们会标注“（未接入）”，且无法保存，避免空实现误导。

所有提供商统一使用 OkHttp HTTP 客户端；`langchain4j-http-client-jdk` 在构建时被排除，因为 Android 不提供 `java.net.http`。

## MCP

- 传输：Streamable HTTP（`/mcp`）
- SDK：`io.modelcontextprotocol:kotlin-sdk-server:0.9.0`
- 运行时：Ktor CIO
- 默认端口：`8585`
- 工具：`run_command`、`list_linux`、`start_linux`、`stop_linux`、`read_file`、`linux_status`

## 项目结构

```text
app/src/main/java/com/ainux/
├── core/        ARouter 路由、系统栏适配、错误日志
├── data/        Room 实体与 DAO、设置仓库、加密偏好
├── linux/       发行版目录、rootfs 下载/解压、proot、安装状态
├── terminal/    ANSI 模拟器、会话管理、命令队列、前台服务
├── ai/          langchain4j 客户端、提供商配置、AI 仓库、TTS
├── mcp/         MCP 服务实现与工具注册表
├── usb/         USB 串口管理与前台服务
└── ui/          终端 / AI / 设置，以及商店、文件、模型、许可等页面
```

应用为单模块工程：`:app`。Room schema 导出在 `app/schemas/`。

## 技术栈

| 领域 | 方案 |
| --- | --- |
| UI | AndroidX、Material Components 1.12、ViewBinding、ViewPager2 |
| 数据 | Room 2.7.1（KSP）、EncryptedSharedPreferences |
| 路由 | Alibaba ARouter 1.5.2（kapt） |
| AI | langchain4j 1.25.0 / langchain4j-kotlin 1.25.0-beta35 |
| MCP | modelcontextprotocol/kotlin-sdk 0.9.0 + Ktor CIO 3.2.3 |
| 网络 | OkHttp 5.1.0（okhttp-android） |
| 解压 | Apache Commons Compress 1.27.1、XZ 1.10 |
| USB | mik3y/usb-serial-for-android 3.12.0 |
| 图标 | Google Material Design Icons（Apache-2.0） |

## 权限

`INTERNET`、`ACCESS_NETWORK_STATE`、`WAKE_LOCK`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`（Android 13+ 运行时申请）。`android.hardware.usb.host` 声明为 `required=false`。

rootfs 导入使用 SAF（`OpenDocument`），不申请存储权限；应用也不申请麦克风、通讯录、位置等与功能无关的权限。

## 安全说明

- **MCP 无鉴权**：默认绑定 `0.0.0.0:8585`，同网段设备可以执行 shell 命令。只应在可信网络使用。
- **API Key**：通过 EncryptedSharedPreferences + Android Keystore 加密保存。
- **签名密钥**：仓库包含公开测试密钥，方便本地构建；不要用于生产发布或其它应用。
- **rootfs**：当前尚未校验 sha256，下载损坏时可能表现为解压失败；校验清单已列入路线图。

## 已知限制与路线图

- [ ] 修复 CI 发布构建，产出可验证的 release APK。
- [ ] 真机验证 proot、rootfs 安装、MCP、USB 串口、TTS 与系统栏边距。
- [ ] 引入 PTY，支持 `vim`、`top`、`less` 与可靠的 Ctrl+C。
- [ ] 为 rootfs 增加 sha256 校验与可取消安装。
- [ ] AI 流式输出、token 统计、失败重试与更完整的会话能力。
- [ ] MCP 会话复用、SSE/stdio 传输与工具变更通知。
- [ ] 配置备份/导出，以及更完整的 UI 与 instrumented 测试。
- [ ] 补充 Gradle Wrapper 与持续集成缓存。

完整清单见 [TODO.md](TODO.md)，版本变更见 [CHANGELOG.md](CHANGELOG.md)。

## 参与贡献

欢迎提交 Issue 和 Pull Request：

1. Fork 仓库并从 `main` 创建分支。
2. 保持现有代码风格与包结构，提交前运行 `gradle :app:testReleaseUnitTest`。
3. UI 改动请附截图；新增 AI 提供商请同步更新 `ModelProvider` 与文档。
4. 不要在提交中包含私有 API Key 或生产签名材料。

特别需要帮助的方向：设备兼容性测试、PTY/JNI、rootfs 校验、MCP 客户端联调，以及文档与截图。

## 许可证

本项目尚未添加 `LICENSE` 文件。若希望以标准开源方式分发，建议先选择并添加许可证（例如 MIT 或 Apache-2.0），再更新本节与仓库元数据。

## 致谢

[Termux](https://termux.dev/) / proot、[Alibaba ARouter](https://github.com/alibaba/ARouter)、[AndroidX Room](https://developer.android.com/jetpack/androidx/releases/room)、[langchain4j](https://github.com/langchain4j/langchain4j)、[modelcontextprotocol/kotlin-sdk](https://github.com/modelcontextprotocol/kotlin-sdk)、[Ktor](https://ktor.io/)、[mik3y/usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android)、[OkHttp](https://square.github.io/okhttp/)、[Apache Commons Compress](https://commons.apache.org/proper/commons-compress/)、[Google Material Design Icons](https://fonts.google.com/icons)。
