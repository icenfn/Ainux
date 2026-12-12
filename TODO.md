# TODO

按模块列出未完成项、阻塞原因与下一步。**所有条目都未在真机上验证**（沙箱无 Android 设备）。

## 终端 / Linux 运行时

- [ ] **proot 实际启动未验证**：`ProotInstaller` 从 Termux 源下载 `proot` 与 `libtalloc` deb 并解包到 `filesDir/proot-root`。需要在 arm64 真机上验证二进制可执行、动态库路径正确。
- [ ] **没有 PTY**：会话基于管道，无法运行 vim、top、less 等交互式程序，Ctrl+C 只能通过 `sendControl` 发送字符。下一步：引入 `libtermux`/JNI PTY 或 Termux 的 `terminal-view` 方案。
- [ ] **rootfs 安装未验证**：Alpine 3.21.3 aarch64、Ubuntu jammy core / noble minimal arm64 的 URL 已实测可下载，但解压后的 rootfs 能否在 proot 下正常 `apt`/`apk` 未验证。
- [ ] Debian / Fedora / Arch 发行版：未找到可直接下载且已验证的 rootfs URL，目录中暂缺。
- [ ] rootfs 安装没有校验（无 sha256 清单），下载损坏时只会解压失败。
- [ ] 命令队列不支持超时取消；`runAndCapture` 超时后命令仍在后台执行。
- [ ] 终端字体、配色、选择复制等 Termux 级别体验未做。

## AI

- [ ] `chatAsync`（langchain4j-kotlin）在本工具链下返回值类型无法解析，暂用 core `ChatModel.chat`；需在升级 Kotlin/langchain4j 后复查并恢复。
- [ ] 工具调用循环最多 6 轮，没有流式输出、没有 token 统计、没有请求失败重试。
- [ ] AstrBot 级别的插件/人格/会话隔离未做，仅保留对话、置顶、删除、TTS。
- [ ] TTS 使用系统 `TextToSpeech`，未做引擎可用性检测与语音选择。

## MCP

- [ ] MCP 服务未做鉴权，监听 `0.0.0.0:8080` 时同网段设备均可调用工具（可执行任意 shell 命令）。必须加 token 鉴权并默认只监听回环地址；SDK 的 `enableDnsRebindingProtection` / `allowedHosts` 目前保持默认关闭。
- [ ] 已换成官方 modelcontextprotocol/kotlin-sdk 0.9.0（Ktor CIO + Streamable HTTP），但**未在真机确认**端口监听、`initialize` 握手与 6 个工具的调用结果。
- [ ] 每个连接都会新建一个 `Server` 并重新注册工具，没有做会话复用与工具列表变更通知（`listChanged` 仅声明为 true）。
- [ ] 只实现了 Streamable HTTP，没有提供 SSE 旧传输，也没有 stdio 传输。

## USB

- [ ] **无法把充电口变成完整 USB 口**：Android 设备的 USB gadget 能力由内核与厂商决定，普通设备不能任意切换为 USB 从设备（网卡、存储、串口 gadget 需要 root 与特定内核配置，例如 configfs）。当前只实现了 **USB Host + 串口**（枚举、`UsbManager.requestPermission`、打开、读写、前台服务）。
- [ ] USB 串口未在真机验证；驱动探测只覆盖 usb-serial-for-android 内置的 CDC / CP210x / FTDI / CH34x 等。
- [ ] 没有实现 USB 网络（RNDIS/NCM）与 USB 存储挂载。

## 设置 / 数据

- [ ] Room 使用破坏性迁移（`fallbackToDestructiveMigration`），升级版本会清空数据；需要补正式 Migration。
- [ ] 主题色切换通过 `Activity.recreate()` 生效，切换时有闪烁。
- [ ] 没有备份/导出配置功能。

## 工程

- [ ] **R8 只做了构建验证，没有运行时验证**：release APK 未在真机或模拟器上启动过，ARouter 路由、Room、Ktor、MCP、langchain4j、usb-serial 的混淆规则都可能需要按崩溃日志补 `-keep`。映射文件见 `app/build/outputs/mapping/release/mapping.txt`。
- [ ] AGP 8.7.3 自带的 R8 解析 Kotlin 2.2 元数据时大量告警（构建通过）。升级到 AGP 8.9+（需 Gradle 8.11+）可消除。
- [ ] release 交付包用一次性临时 keystore 签名，正式发布前必须换成自己的密钥并重新签名。
- [ ] 没有 Gradle Wrapper（沙箱内 services.gradle.org 403）。发布前请补 `gradle wrapper`。
- [ ] 没有 UI 测试 / instrumented 测试；现有 9 个单元测试只覆盖终端队列、模型提供商映射与压缩格式识别。
- [ ] 没有 CI 配置；没有 release 签名配置（release 构建需自行提供 keystore，仓库内不含任何密钥）。
- [ ] 图标脚本尝试下载 48 个名字，其中 4 个未生成：`bolt`、`bug_report`、`dns`、`star`；相关引用已改用现有图标。
