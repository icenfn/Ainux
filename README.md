# Ainux 1.0.3

把安卓变成智能的全功能 Linux CLI。Material You 界面，底部 Tab 切换 **终端 / AI / 设置**。

- 包名：`com.ainux`，版本 `1.0.3`（versionCode 10003）

> ⚠️ **1.0.3 尚未通过编译验证**：本次没有产出 release APK。构建环境反复重置，`assembleRelease` 每次都中断在依赖下载或资源处理阶段，`compileReleaseKotlin` 从未跑完。1.0.3 的 7 项改动代码已全部落盘，但可能需要按编译器报错微调（重点是 6 个新 langchain4j 提供商模块的 builder 调用）。1.0.2 的 APK 是构建通过并已签名的。
- 最低系统：Android 10（minSdk 29），目标 compileSdk / targetSdk 35
- 构建：AGP 8.7.3、Gradle 8.9、Kotlin 2.2.21、KSP 2.2.21-2.0.5、JDK 17
- 打包：只交付 **release** 构建，开启 R8（`isMinifyEnabled` + `isShrinkResources`）

## 1.0.3 变更（7 项）

1. **模型配置页列出 langchain4j 的全部提供商**：`ModelProvider` 从 4 条扩到 32 条，其中 **19 个已接入**——`OpenAiChatModel`（OpenAI Compatible + DeepSeek / Moonshot / Groq / OpenRouter / Together / xAI / SiliconFlow / 火山引擎 / MiniMax / 阶跃星辰 / 百炼兼容共 11 个预设）、`OpenAiResponsesChatModel`、Anthropic、Mistral AI、Ollama、LocalAI、Hugging Face、智谱 GLM（原生 `ZhipuAiChatModel`）；**13 个未接入**（Gemini、Azure OpenAI、Vertex AI ×3、Bedrock、OCI GenAI、Cohere、Jlama、OpenAI 官方、千帆、ChatGLM、百炼原生）在下拉里标注“（未接入）”并禁止保存，不做空实现。模型列表按协议分四种端点：OpenAI `GET {baseUrl}/models`、Anthropic `GET {baseUrl}/v1/models`（`x-api-key` + `anthropic-version`）、Ollama `GET {root}/api/tags`、智谱 `GET {root}/api/paas/v4/models`；Hugging Face 没有列表接口，改为手动填写。配置名称默认填入提供商名称（切换提供商时同步更新，除非用户改过）；API Key 标签按提供商显示（`Access Token` / `API Key`），Ollama 与 LocalAI 这类本地服务不再强制填 Key。模型输入框改为 `MaterialAutoCompleteTextView`，既能下拉选择也能手输。
2. **Linux 商店移除 Arch Linux**：`Distro.kt` 只保留 Alpine 与 Ubuntu 两条已验证过 rootfs 下载地址的发行版。
3. **终端并发崩溃（表现为运行 Linux 时 timeout）**：`TerminalEmulator` 的行缓冲与属性数组在读写线程之间没有同步，并发时 `IndexOutOfBoundsException` 会打断会话，表现成命令超时。现在 `write / lines / plainText / clear` 全部在锁内执行，新增原子 `snapshot(): Pair<Long, List<TerminalLine>>` 与 `@Volatile revision`，`Row.sync()` 自愈属性数组长度；`TerminalSession` 的发布循环改为按 revision 去重并用 `runCatching` 包住，写入路径统一走 `writeLock`。
4. **浅色 / 暗色模式无法实时切换**：`MainActivity` 的 `configChanges` 包含 `uiMode`，系统切深浅色时 Activity 不会重建，主题不跟着变。已移除 `uiMode`，并在主题模式弹窗的回调里显式 `recreate()`。
5. **设置 > MCP 弹窗**：删除“自动启动”开关（应用启动时仍会自动拉起服务），并加上红色安全提示——MCP 无鉴权，监听 `0.0.0.0:8585` 时同网段设备都能执行 shell 命令。
6. **错误日志页**：移除级别识别（`ErrorEntry.level`、列表里的级别 chip、详情里的级别行），详情弹窗的“复制 / 分享 / 删除”三个文字按钮改为图标按钮。
7. **暗色主题下图标仍是黑色**：通知小图标由 SystemUI 加载，解析不到主题属性，因此新增 `values/colors_icons.xml` 与 `values-night/colors_icons.xml`（`ainux_icon`），44 个矢量图标改用 `@color/ainux_icon`。

## 1.0.2 变更（5 个缺陷修复）

1. **终端 / AI 侧边栏只剩遮罩层**：两个页面是 ViewPager2 里的滑动页，`DrawerLayout` 在这种容器里会只画出遮罩而面板不出现。改为自绘的 `ui/common/DrawerController.kt`——面板与遮罩是页面同级的兄弟 View（面板在应用栏之上），开关是一条明确的 `translationX` 动画，不再有"遮罩在、面板不在"的中间态。副作用：不再支持从屏幕左边缘拖拽打开（会和左右滑动切页冲突），打开只能用应用栏按钮，关闭用遮罩、返回手势或离开页面的动作。
2. **弹窗统一 MD3**：全仓 9 处 `androidx.appcompat.app.AlertDialog.Builder` 换成 `com.google.android.material.dialog.MaterialAlertDialogBuilder`（模型配置、AI 长按菜单、终端卸载确认、设置的主题模式/主题色/版本/关于、错误日志的清空与测试崩溃），与 BottomSheet 一起统一成 Material 3 的圆角、表面色和按钮。
3. **安全边距统一**：`MainActivity` 补上 `SystemBars.edgeToEdge`（之前只有商店等页面是沉浸式，终端/AI/设置不是，这是边距不一致的根因），并让 pager 消费底部 inset，避免页面在底部导航栏之上再垫一层；文件管理、USB、Linux 设置、许可、模型配置五个 Activity 全部补 `edgeToEdge` + 应用栏/列表 inset，错误日志页的应用栏改用 `applyToAppBar`；新增 `SystemBars.applyMargin`（FAB 用外边距而非内边距）和 `SystemBars.consumeBottom`。
4. **Linux 商店"本地导入"移到右上角**：删除底部 `btnImport`，改为 `MaterialToolbar` 菜单项 `action_import`（`menu/menu_store.xml`，`showAsAction="always"`），安装进行中仍然禁用。
5. **进入错误日志页闪退**：`ErrorLogActivity` 有 ARouter 路由 `/diagnostics/errorlog`，但 **没有在 `AndroidManifest.xml` 里注册**，跳转时抛 `ActivityNotFoundException`。已补 `<activity android:name=".ui.diagnostics.ErrorLogActivity" android:exported="false" />`。

## 1.0.1 变更

- **Material You 主题系统**：离线生成器 `tools/gen_theme.py` 按种子色推导 34 个 MDC 角色，产出 `values/colors.xml`、`values-night/colors.xml` 与 8 个 `ThemeOverlay.Ainux.*`（蓝/绿/紫/粉/红/橙/琥珀/青），外加卡片色属性 `ainuxCardColor`；`ThemeController` 负责模式（跟随系统/浅色/暗色）与主题色切换。
- **沉浸式系统栏**：`core/SystemBars.kt`（`edgeToEdge` / `apply` / `applyToAppBar`），终端、AI、设置、商店、错误日志页已接入；其余 Activity 见 TODO。
- **错误日志页**：`core/diagnostics/ErrorLogStore.kt` 进程级单例（`/diagnostics/errorlog`），详情用 BottomSheet，可复制/分享/清空/测试崩溃。
- **MCP**：公开无 token，默认端口 8585，应用启动时自动拉起；设置页用 BottomSheet 管理启停、端口、自启与地址列表。
- **Linux 商店重写**：安装进度卡片（阶段/百分比/日志）+ `InstallNotifier` 通知 + BottomSheet 安装表单；本地导入同样走进度回调。
- **终端重写**：纯 Kotlin ANSI 模拟器（`terminal/TerminalEmulator.kt`，SGR/256 色/alt screen/滚动）、命令队列（运行中可继续排队）、`script -qfc` 探测 PTY（失败回退管道）、交互模式与功能键、更多菜单（清屏/复制全部/分享/清空队列）。
- **设置页重写**：分组卡片 + 字号/MCP BottomSheet + 主题模式与主题色弹窗（左标签右色点）。
- **AI 页重写**：ChatGPT-web 风格——右侧用户气泡、左侧无气泡回答 + 头像、圆形输入框、"正在思考"行、回答下方复制/朗读按钮；抽屉保留新建对话与历史列表（长按置顶/删除）。
- **模型配置页**：新建入口改为右下角 FAB，"API 规范"改为"提供商"，名称留空时默认用提供商名。
- **开源许可页**：每条显示"许可证 · 用途"，点击仍跳转项目主页。

## 交付状态（实测）

| 项目 | 结果 |
| --- | --- |
| `gradle :app:compileReleaseKotlin` | **BUILD SUCCESSFUL in 1m 28s**（1.0.2 五个缺陷修复） |
| `gradle :app:assembleRelease` | **BUILD SUCCESSFUL in 6m 25s**（沙箱内 JDK 17 + Android SDK 35，R8 压缩与资源裁剪均执行） |
| 产物 | `app-release.apk` **10,915,505 字节**，sha256 `2f69ccfe631d7c191e7c38c92b36aa9c2a07d82520aaf91e25bc1fadab233c96` |
| 签名 | 用**固定密钥** `Ainux-release.jks`（`CN=Ainux Release`，证书 SHA-256 `0c0f8b6e…757c8b36`）签名，v2 签名验证通过；仓库内不含密钥，`keystore.properties` 已在 `.gitignore` |
| 版本 | versionCode **10002** / versionName **1.0.2**，minSdk 29，targetSdk 35，compileSdk 35 |
| R8 结果 | 混淆映射在 `app/build/outputs/mapping/release/`；ARouter 路由表 7 条（store/linux/model/license/files/usb/diagnostics）编译期生成并保留 |
| 单元测试 | 9 个测试在 **1.0.0** 时通过；**1.0.1 / 1.0.2 未重跑** |
| Room schema | 导出到 `app/schemas/` |

**未在真机/模拟器上运行验证。** 沙箱没有 Android 设备，所有 UI 行为、proot 启动、rootfs 安装、USB 串口、MCP 端口监听、TTS、ANSI 模拟器都属于“已实现、未实机验证”。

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
| langchain4j-kotlin | `dev.langchain4j:langchain4j-kotlin:1.25.0-beta35` + `langchain4j-core:1.25.0` + `langchain4j-open-ai:1.25.0` |
| langchain4j 提供商模块 | `langchain4j-anthropic:1.25.0`、`langchain4j-mistral-ai:1.25.0`、`langchain4j-ollama:1.25.0`、`langchain4j-local-ai:1.25.0-beta35`、`langchain4j-hugging-face:1.25.0-beta35`、`langchain4j-community-zhipu-ai:1.25.0-beta35` | 1.0.3 新增，对应模型配置页的 6 个原生提供商；智谱模块额外带入 `io.jsonwebtoken:jjwt` 与 `com.google.guava:guava` | **部分偏差**：请求用其 `chatRequest { }` DSL 构建；其 `chatAsync` 扩展在本工具链下返回值的 `aiMessage()` 无法解析（编译错误 `Unresolved reference 'aiMessage'`），因此执行改用 core 的 `ChatModel.chat(request)` |
| MCP SDK | `io.modelcontextprotocol:kotlin-sdk-server:0.9.0` + `io.ktor:ktor-server-cio:3.2.3` | 按本次要求改用官方 kotlin-sdk；旧的 kaeawc/android-mcp-sdk（Java 23 字节码、仅 debug 可用）与 `:mcp-bridge` 隔离模块已删除。0.9.0 由 Kotlin 2.2.21 编译，因此工程从 Kotlin 2.1.21 升到 2.2.21（KSP 同步升到 2.2.21-2.0.5）。注意：AGP 8.7.3 自带的 R8 解析 Kotlin 2.2 元数据时会打印警告，构建仍通过 |
| USB 串口 | `com.github.mik3y:usb-serial-for-android:3.12.0` | USB Host + 串口可用；USB gadget 见 TODO |
| HTTP | `com.squareup.okhttp3:okhttp-android:5.1.0` | 全局排除 `okhttp-jvm`（与 `okhttp-android` 类重复）；5.5.1 要求 compileSdk 37，故降到 5.1.0 |
| 解压 | `commons-compress:1.27.1`、`org.tukaani:xz:1.10` | 不依赖宿主 tar/dpkg |
| 图标 | Google Material Design Icons（Apache-2.0） | 下载 24px SVG 转换为 VectorDrawable，共 44 个 |

模型规范支持：OpenAI Compatible、OpenAI Responses（`OpenAiResponsesChatModel`）、Anthropic、Mistral AI、Ollama、LocalAI、Hugging Face、智谱 GLM（原生模块），外加 11 个 OpenAI 兼容预设（DeepSeek、Moonshot、Groq、OpenRouter、Together、xAI、SiliconFlow、火山引擎、MiniMax、阶跃星辰、百炼兼容）。模型列表按协议分四种端点获取（见 1.0.3 变更第 1 条）；Hugging Face 无列表接口，需手动填写模型 ID。所有模块统一走 `langchain4j-http-client-okhttp`（`langchain4j-http-client-jdk` 全局排除，`java.net.http` 在 Android 上不存在）。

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

## 签名（随源码公开）

工程根目录自带 release 签名材料，`assembleRelease` 会直接用它签名，不需要再配环境变量：

- `Ainux-release.jks`（PKCS12 / RSA 4096，alias `ainux`，有效期 10000 天）
- `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`）

证书 SHA-256：`0C0F8B6E9DF767D671730F82E80A31D614C155F09A577E90F3FC9240757C8B36`

> 这把密钥按要求随源码公开。任何人拿到它都能签出与本应用相同签名的 APK，所以不要用它给其它正式应用签名；以后若要上架应用商店，建议另换一把私有密钥。
