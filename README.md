# Ainux 1.0.0

把安卓变成智能的全功能 Linux CLI。Material You 界面，底部 Tab 切换 **终端 / AI / 设置**。

- 包名：`com.ainux`，版本 `1.0.0`（versionCode 10000）
- 最低系统：Android 10（minSdk 29），目标 compileSdk / targetSdk 35
- 构建：AGP 8.7.3、Gradle 8.9、Kotlin 2.2.21、KSP 2.2.21-2.0.5、JDK 17
- 打包：只交付 **release** 构建，开启 R8（`isMinifyEnabled` + `isShrinkResources`）

## 交付状态（实测）

| 项目 | 结果 |
| --- | --- |
| `gradle assembleRelease` | **BUILD SUCCESSFUL in 4m 9s**（沙箱内 JDK 17 + Android SDK 35），R8 压缩与资源裁剪均执行 |
| 产物 | `app-release-unsigned.apk` 10,679,492 字节；用沙箱内临时生成的密钥签名后为 `Ainux-1.0.0-release.apk` 10,764,749 字节 |
| 签名 | 仓库不含任何密钥。交付的 APK 用一次性临时 keystore 签名（`CN=Ainux Temporary Build Key`），**不能用于正式发布**，请用你自己的 keystore 重新签名 |
| R8 结果 | 混淆映射在 `app/build/outputs/mapping/release/`；dex 内确认保留 `ARouter$$Group$${store,linux,model,license,files,usb}`、`ARouter$$Providers$$app`、`com.ainux.mcp.*`、`io.modelcontextprotocol.kotlin.sdk.*`、`io.ktor.server.cio.*` |
| 单元测试 | 9 个测试（命令队列顺序、失败退出码、哨兵剥离、原始模式、模型提供商映射、压缩格式识别） |
| Room schema | 导出到 `app/schemas/` |

**未在真机/模拟器上运行验证。** 沙箱没有 Android 设备，所有 UI 行为、proot 启动、rootfs 安装、USB 串口、MCP 端口监听、TTS 都属于“已实现、未实机验证”。

## 架构

```
:app   单模块应用（Kotlin，viewBinding）
```

`:app` 主要包：

| 包 | 内容 |
| --- | --- |
| `core/Routes.kt` | 全部 ARouter 路由常量 |
| `data/` | Room 实体、DAO、数据库；`SettingsRepository`（主题/字号/常亮/自然语言/TTS）；`SecurePrefs`（EncryptedSharedPreferences + Keystore 存 API Key） |
| `linux/` | 发行版目录（Alpine / Ubuntu）、`ArchiveExtractor`（tar/gz/xz、deb）、`ProotInstaller`、`RootfsInstaller`、`LinuxManager`（单实例运行状态） |
| `terminal/` | `TerminalSession`（进程管道 + 命令队列 + `__AINUX_DONE__` 退出码哨兵）、`SessionManager`（全局唯一会话）、`TerminalService`（前台服务） |
| `ai/` | `ModelProvider`、`LlmClient`、`AiRepository`（历史 + 工具调用循环，最多 6 轮）、`TtsManager` |
| `mcp/` | `McpHost` 抽象、`AinuxTools`（6 个工具，同时供内置 AI 与外部 MCP 客户端使用） |
| `usb/` | `UsbSerialManager`（枚举、授权、打开、读写）、`UsbSerialService`（前台服务） |
| `ui/` | 终端 / AI / 设置三个 Fragment，以及商店、Linux 设置、模型配置、许可、文件管理、USB 六个 Activity |

### 终端

- 未运行 Linux：居中显示 “Ainux” 与 “运行…”“安装…” 两个图标文字按钮。
- 运行中：应用栏（抽屉开关 + Linux 名称，右侧 停止 / 重启 / 文件管理）；抽屉展开时覆盖应用栏。
- 单实例：`LinuxManager.running` 与 `SessionManager.session` 都只保存一个实例。
- 输入模式三选一：**队列**（a 执行中可继续排 b、c，严格按顺序）、**原始**（直接写 stdin）、**自然语言**（调用已启用模型把中文描述转成一条命令）。
- 没有 PTY：会话基于管道，交互式程序（vim、top、Ctrl+C）不可用，详见 TODO。

### AI

- 应用栏：抽屉开关、对话名、TTS 自动朗读开关；抽屉覆盖应用栏，可新建对话，长按对话或消息可置顶 / 删除。
- 消息列表为左右气泡，工具调用结果单独标记；底部输入框为 AstrBot 风格。
- 模型通过 langchain4j 工具调用直接驱动 `AinuxTools` 的 6 个工具（执行命令、列出/启动/停止 Linux、读文件、查状态）。

### MCP

- 使用官方 **modelcontextprotocol/kotlin-sdk 0.9.0**，服务端跑在 Ktor CIO 上，传输方式是 Streamable HTTP，端点 `http://<设备IP>:8080/mcp`。
- 在「设置 > AI > 启动 MCP 服务」中手动开启，绑定 `0.0.0.0:8080`；release 构建同样可用（之前的 kaeawc SDK 只能在 debug 跑，已整体替换）。
- 6 个工具与内置 AI 共用同一份注册表：`run_command`、`list_linux`、`start_linux`、`stop_linux`、`read_file`、`linux_status`。

## 依赖与偏差

| 需求 | 实际使用 | 说明 |
| --- | --- | --- |
| Alibaba ARouter | `com.alibaba:arouter-api:1.5.2` + kapt `arouter-compiler:1.5.2` | 按要求使用，`enableJetifier=true` |
| Room | `androidx.room:room-runtime/room-ktx:2.7.1` + KSP `room-compiler:2.7.1` | 按要求使用 |
| langchain4j-kotlin | `dev.langchain4j:langchain4j-kotlin:1.25.0-beta35` + `langchain4j-core:1.25.0` + `langchain4j-open-ai:1.25.0` | **部分偏差**：请求用其 `chatRequest { }` DSL 构建；其 `chatAsync` 扩展在本工具链下返回值的 `aiMessage()` 无法解析（编译错误 `Unresolved reference 'aiMessage'`），因此执行改用 core 的 `ChatModel.chat(request)` |
| MCP SDK | `io.modelcontextprotocol:kotlin-sdk-server:0.9.0` + `io.ktor:ktor-server-cio:3.2.3` | 按本次要求改用官方 kotlin-sdk；旧的 kaeawc/android-mcp-sdk（Java 23 字节码、仅 debug 可用）与 `:mcp-bridge` 隔离模块已删除。0.9.0 由 Kotlin 2.2.21 编译，因此工程从 Kotlin 2.1.21 升到 2.2.21（KSP 同步升到 2.2.21-2.0.5）。注意：AGP 8.7.3 自带的 R8 解析 Kotlin 2.2 元数据时会打印警告，构建仍通过 |
| USB 串口 | `com.github.mik3y:usb-serial-for-android:3.12.0` | USB Host + 串口可用；USB gadget 见 TODO |
| HTTP | `com.squareup.okhttp3:okhttp-android:5.1.0` | 全局排除 `okhttp-jvm`（与 `okhttp-android` 类重复）；5.5.1 要求 compileSdk 37，故降到 5.1.0 |
| 解压 | `commons-compress:1.27.1`、`org.tukaani:xz:1.10` | 不依赖宿主 tar/dpkg |
| 图标 | Google Material Design Icons（Apache-2.0） | 下载 24px SVG 转换为 VectorDrawable，共 44 个 |

模型规范支持：OpenAI Compatible、OpenAI Responses（`OpenAiResponsesChatModel`）、Zhipu、DeepSeek（后两者走 OpenAI 兼容 baseUrl）。模型列表通过 `GET {baseUrl}/models` 获取。

## 构建

```bash
export ANDROID_HOME=/path/to/android-sdk   # 需要 platforms;android-35、build-tools;35.0.0
export JAVA_HOME=/path/to/jdk-17
gradle assembleRelease        # R8 + 资源裁剪，产物 app/build/outputs/apk/release/
gradle testReleaseUnitTest    # 单元测试
```

release 签名（可选）：在工程根目录放 `keystore.properties`（已 git-ignore），或设置环境变量 `AINUX_KEYSTORE` / `AINUX_STORE_PASSWORD` / `AINUX_KEY_ALIAS` / `AINUX_KEY_PASSWORD`。没有配置时产出 `app-release-unsigned.apk`。

仓库里没有 Gradle Wrapper（沙箱内 services.gradle.org 不可达），请使用本地 Gradle 8.9。

## 权限

`INTERNET`、`ACCESS_NETWORK_STATE`、`WAKE_LOCK`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS`（Android 13+ 运行时申请）。`usb.host` 声明为 `required=false`。rootfs 导入使用 SAF（`OpenDocument`），不申请存储权限。没有申请麦克风、通讯录、位置等与功能无关的权限。

## 致谢

Termux / proot、Alibaba ARouter、AndroidX Room、langchain4j、modelcontextprotocol/kotlin-sdk、Ktor、mik3y/usb-serial-for-android、OkHttp、Apache Commons Compress、Google Material Design Icons。
