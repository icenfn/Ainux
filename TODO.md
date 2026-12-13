# TODO

- [ ] **rootfs 校验**：补 sha256 清单，下载损坏时明确报错，而不是解压失败。
- [ ] **安装可取消**：给 `InstallState.Running` 增加取消通道，下载/解压中断不必杀进程。

## 终端 / Linux

- [ ] **PTY**：改用 JNI PTY 或 Termux `terminal-view`；当前管道模式跑不了 vim/top/less，Ctrl+C 只能靠 `sendControl` 发字符。
- [ ] **proot 启动**：验证 arm64 上 `filesDir/proot-root` 里的 proot/libtalloc 可执行、动态库路径正确。
- [ ] **rootfs 安装**：验证 Alpine 3.21.3 / Ubuntu jammy / noble 解压后能正常 `apk` / `apt`。
- [ ] **补齐发行版**：补 Fedora 可直接下载且验证过的 rootfs URL（Debian 已加入，Arch 已移除）。
- [ ] **终端体验**：字体、配色、文本选择与复制对齐 Termux。

## AI

- [ ] **恢复 `chatAsync`**：langchain4j-kotlin 在当前工具链下类型无法解析，暂用 core `ChatModel.chat`；升级 Kotlin/langchain4j 后复查。
- [ ] **对话能力**：工具循环目前最多 6 轮；补流式输出、token 统计、失败重试。
- [ ] **会话能力**：补插件 / 人格 / 会话隔离（AstrBot 级别），目前只有对话、置顶、删除、TTS。
- [ ] **TTS**：增加引擎可用性检测与语音选择。
- [ ] **Hugging Face**：没有模型列表接口（`ModelListKind.NONE`），只能手填模型 ID。

## MCP

- [ ] **SDK 验证**：官方 kotlin-sdk 0.9.0（Ktor CIO + Streamable HTTP）未真机确认端口监听、`initialize` 握手与 6 个工具调用。
- [ ] **会话复用**：每个连接都新建 `Server` 并重新注册工具；补会话复用与工具变更通知（`listChanged` 目前只声明为 true）。
- [ ] **传输方式**：只有 Streamable HTTP，缺 SSE 旧传输与 stdio。
- [ ] **工具退回**：提供商拒绝 `toolSpecifications` 时回退纯对话的逻辑未真机触发过。
- [ ] **弹窗验证**：删除自动启动开关 + 红色安全提示的改动未真机验证。

## USB

- [ ] **串口验证**：枚举、`requestPermission`、打开、读写、前台服务均未真机验证；驱动只覆盖 usb-serial-for-android 内置的 CDC / CP210x / FTDI / CH34x。
- [ ] **USB 网络 / 存储**：未实现 RNDIS/NCM 与 USB 存储挂载。
- [ ] **USB gadget 限制**：充电口无法变成完整 USB 口，需要 root 和内核 configfs 支持；普通设备做不到，当前只做 Host + 串口。

## 设置 / 数据 / UI

- [ ] **主题与深浅色**：`Activity.recreate()` 切换有闪烁，还会把 ViewPager2 重置到第 1 页、丢失抽屉状态。
- [ ] **备份 / 导出**：没有配置导出功能。
- [ ] **安全边距**：`edgeToEdge` 后所有页面的 top/bottom inset 未实测（刘海屏、手势/三键导航、横竖屏切换）。
- [ ] **商店导入菜单**：右上角菜单项禁用状态依赖 `InstallState`，安装过程中未点过。
- [ ] **错误日志页**：只修了 manifest 注册；目录读取、100 文件上限、20,000 字符截断未真机验证。
- [ ] **通知图标**：小图标由 SystemUI 加载，`@color/ainux_icon` 的 `-night` 限定符是否生效需真机确认。

## 工程

- [ ] **测试**：无 UI / instrumented 测试；现有 15 个单元测试覆盖终端队列、模型提供商映射等。
- [ ] **图标**：`bolt`、`dns` 未生成，相关引用已改用现有图标。